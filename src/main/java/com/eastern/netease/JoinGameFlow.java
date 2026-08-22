package com.eastern.netease;

import com.eastern.Eastern;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.WorldEvent;
import com.eastern.mixin.accessor.MinecraftClientAccessor;
import com.eastern.netease.crypto.Skip32Cipher;
import com.eastern.netease.proxy.InterceptorConfig;
import com.eastern.netease.proxy.NeteaseProxy;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.CookieStorage;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.session.Session;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 网易内置进服流程（EastSideNEL JoinGame 1:1 移植 + Eastern 自动连接扩展）。
 * <p>
 * 流程（全部数据从 X19 API 动态获取，不硬编码版本）：
 * 1. 服务器详情（item-details/get_v2）→ McVersionList[0] 版本 + 备用地址
 * 2. 服务器真实地址（item-address/get）
 * 3. 角色列表（game-character/query）取第一个角色
 * 4. 核心模组列表（认证用 modInfo）
 * 5. Md5Mapping 完整性证明（bootstrapMd5/datFileMd5）
 * 6. 启动本地 MITM 代理（握手 FML 标记/角色名与 UUID 替换/brand 伪装/加密握手 MITM）
 * 7. {@link #connect} 自动连接 127.0.0.1:{localPort}（玩家无需手动添加服务器）
 * <p>
 * 断线清理：世界卸载（WorldEvent world==null）且 5 秒内无新连接时自动关闭代理。
 */
public final class JoinGameFlow {

    /** CRC salt（EastSideNEL Backend.cs 实际使用值） */
    private static final String CRC_SALT = "18A43EEE9CA5A69277FCA28B984B8427";

    /** 世界卸载后等待重连的窗口（毫秒）：期间有新连接则保留代理 */
    private static final long DISCONNECT_GRACE_MS = 5000;

    private static final AtomicReference<NeteaseProxy> ACTIVE_PROXY = new AtomicReference<>();
    private static final AtomicBoolean CLEANUP_SCHEDULED = new AtomicBoolean(false);
    private static volatile long lastConnectionActivity = 0;

    /** 进服流程专用线程池（阻塞 IO：HTTP API + Yggdrasil TCP 认证 + 代理启动）。 */
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Eastern-Netease-Join");
        t.setDaemon(true);
        return t;
    });

    private JoinGameFlow() {
    }

    public record JoinResult(boolean success, String message, String localAddress, int localPort,
                             String serverName, String serverId, String roleName, String roleUuid,
                             String gameVersion) {

        static JoinResult fail(String message) {
            return new JoinResult(false, message, null, 0, null, null, null, null, null);
        }
    }

    /** 当前活跃代理（null=未连接）。 */
    public static NeteaseProxy activeProxy() {
        return ACTIVE_PROXY.get();
    }

    /** 断开当前代理。 */
    public static void disconnect() {
        NeteaseProxy proxy = ACTIVE_PROXY.getAndSet(null);
        if (proxy != null) {
            proxy.shutdown();
        }
    }

    /** 代理连接活动打点（NeteaseProxy 建立新连接时调用，抑制延迟清理）。 */
    public static void markConnectionActivity() {
        lastConnectionActivity = System.currentTimeMillis();
    }

    /**
     * 进入网易服务器（完整流程，版本/地址/角色全部动态获取）。
     *
     * @param server 服务器条目（来自 fetchServerList）
     */
    public static CompletableFuture<JoinResult> join(X19ApiClient.NetGameItem server) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (!NeteaseSession.isLoggedIn()) {
                    return JoinResult.fail("未登录网易账号");
                }
                var session = NeteaseSession.get();
                String serverId = server.entity_id;
                String serverName = server.displayName();

                // 1. 服务器详情：版本 + 备用地址
                X19ApiClient.ServerDetail detail = X19ApiClient.fetchServerDetail(serverId).join();
                String gameVersion = detail != null ? detail.firstVersion() : null;
                if (gameVersion == null || gameVersion.isEmpty()) {
                    return JoinResult.fail("获取服务器版本失败（详情无 mc_version_list）");
                }

                // 2. 真实地址（item-address/get 优先，失败回退详情里的 server_address）
                String host = null;
                int port = 0;
                try {
                    X19ApiClient.ServerAddress address = X19ApiClient.fetchServerAddress(serverId).join();
                    if (address != null) {
                        host = address.address();
                        port = address.port;
                    }
                } catch (Exception e) {
                    Eastern.logger.warn("[JoinGame] item-address/get failed: {}", e.getMessage());
                }
                if ((host == null || host.isEmpty() || port <= 0) && detail != null) {
                    if (detail.server_address != null && !detail.server_address.isEmpty()
                            && detail.server_port > 0) {
                        host = detail.server_address;
                        port = detail.server_port;
                    }
                }
                if (host == null || host.isEmpty()) {
                    return JoinResult.fail("获取服务器地址失败");
                }
                if (port <= 0) {
                    Eastern.logger.warn("[JoinGame] 服务器端口为 0，使用默认端口 25565");
                    port = 25565;
                }

                // 3. 角色列表（第一个角色）
                java.util.List<X19ApiClient.GameCharacter> characters =
                        X19ApiClient.fetchCharacters(serverId, session.userId).join();
                if (characters == null || characters.isEmpty()) {
                    return JoinResult.fail("该服务器没有角色（先在官方开端器创建角色）");
                }
                String roleName = characters.get(0).name;

                // 4. Md5 完整性
                if (!Md5Mapping.isSupported(gameVersion)) {
                    return JoinResult.fail("不支持的版本: " + gameVersion
                            + "（当前支持: " + String.join(", ", Md5Mapping.supportedVersions()) + "）");
                }
                Md5Mapping.Md5Pair md5 = Md5Mapping.get(gameVersion);

                // 5. X19 客户端版本（认证用，失败用 0.0.0 兜底）
                String x19Version;
                try {
                    x19Version = X19ApiClient.fetchLatestGameVersion().join();
                } catch (Exception e) {
                    x19Version = "0.0.0";
                }
                final String finalX19Version = x19Version;

                // 6. 核心模组（认证 modInfo；失败用空列表）
                String modInfo = X19ApiClient.fetchCoreModsJson(gameVersion, 2).join();

                // 7. 网易角色 UUID（LoginStart 替换 + session 替换，等价 fantnel --username/--uuid）
                int userId;
                try {
                    userId = Integer.parseInt(session.userId);
                } catch (NumberFormatException e) {
                    return JoinResult.fail("userId 无效: " + session.userId);
                }
                String roleUuid = Skip32Cipher.generateRoleUuid(roleName, userId);

                // 8. 关闭旧代理，启动新代理
                disconnect();
                InterceptorConfig config = new InterceptorConfig();
                config.setGameId(serverId);
                config.setServerName(serverName);
                config.setServerVersion(gameVersion);
                config.setNickName(roleName);
                config.setRoleUuid(roleUuid);
                config.setForwardAddress(host);
                config.setForwardPort(port);
                config.setModInfo(modInfo);
                config.setOnJoinServer(certification -> {
                    // Yggdrasil join（EastSideNEL JoinGame 的认证回调，同步阻塞）
                    YggdrasilClient.GameProfile profile = new YggdrasilClient.GameProfile(
                            serverId, gameVersion, md5.bootstrapMd5(), md5.datFileMd5(),
                            modInfo, userId, session.token);
                    YggdrasilClient.JoinResult result =
                            YggdrasilClient.joinServer(profile, certification, finalX19Version, CRC_SALT).join();
                    if (!result.success()) {
                        Eastern.logger.warn("[JoinGame] Yggdrasil auth failed: {}", result.message());
                        throw new RuntimeException("认证失败: " + result.message());
                    }
                    Eastern.logger.info("[JoinGame] Yggdrasil auth success");
                });

                NeteaseProxy proxy = NeteaseProxy.create(config);
                ACTIVE_PROXY.set(proxy);
                markConnectionActivity();

                return new JoinResult(true, "代理已启动", "127.0.0.1", proxy.getConfig().getLocalPort(),
                        serverName, serverId, roleName, roleUuid, gameVersion);
            } catch (Exception e) {
                Throwable t = e;
                while (t.getCause() != null && t.getCause() != t) t = t.getCause();
                return JoinResult.fail(t.getMessage() == null ? "进服失败" : t.getMessage());
            }
        }, EXECUTOR);
    }

    /**
     * 自动连接本地代理（一键进服的最后一步，必须在主线程调用）：
     * 1. 替换客户端 session 为网易角色（roleName + roleUuid，与 fantnel 启动参数等价）
     * 2. ConnectScreen.connect 直连 127.0.0.1:{localPort}
     */
    public static void connect(JoinResult result, Screen parent) {
        connectTo(result.serverName(), result.roleName(), result.roleUuid(),
                "127.0.0.1", result.localPort(), parent);
    }

    /**
     * 通用直连（本地代理或 Fantnel 代理）：
     * session 替换为网易角色 + ConnectScreen.connect 直连指定地址。
     *
     * @param roleUuid 32 位 hex（可为 null=不替换 UUID）
     */
    public static void connectTo(String serverName, String roleName, String roleUuid,
                                 String host, int port, Screen parent) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            // session 替换：游戏内显示网易角色身份（等价 fantnel --username/--uuid）
            try {
                UUID uuid = null;
                if (roleUuid != null && roleUuid.length() == 32) {
                    uuid = UUID.fromString(roleUuid.replaceFirst(
                            "(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
                } else if (roleName != null) {
                    // 离线 UUID 兜底
                    uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + roleName).getBytes(StandardCharsets.UTF_8));
                }
                if (roleName != null && uuid != null) {
                    Session session = new Session(roleName, uuid, "0",
                            Optional.empty(), Optional.empty());
                    ((MinecraftClientAccessor) client).setSession(session);
                    Eastern.logger.info("[JoinGame] session -> {} ({})", roleName, roleUuid);
                }
            } catch (Exception e) {
                Eastern.logger.warn("[JoinGame] session replace failed: {}", e.getMessage());
            }

            ServerInfo info = new ServerInfo(serverName == null ? "网易服务器" : serverName,
                    host + ":" + port, ServerInfo.ServerType.OTHER);
            CookieStorage cookies = new CookieStorage(java.util.Map.of(), java.util.Map.of(), false);
            ConnectScreen.connect(parent, client, new ServerAddress(host, port), info, false, cookies);
            Eastern.logger.info("[JoinGame] connecting to {}:{} ({})", host, port, serverName);
        });
    }

    /* ===== 断线自动清理 ===== */

    /** 世界卸载监听器（由 Eastern.init 注册）。 */
    public static final Object WORLD_LISTENER = new Object() {
        @EventTarget
        public void onWorldEvent(WorldEvent event) {
            if (event.getWorld() != null) return;
            if (ACTIVE_PROXY.get() == null) return;
            if (!CLEANUP_SCHEDULED.compareAndSet(false, true)) return;

            CompletableFuture.runAsync(() -> {
                try {
                    Thread.sleep(DISCONNECT_GRACE_MS);
                } catch (InterruptedException ignored) {
                }
                NeteaseProxy proxy = ACTIVE_PROXY.get();
                if (proxy == null || proxy == ACTIVE_PROXY.get()) {
                    // 等待窗口内没有新连接活动 → 关闭代理
                    if (proxy != null && System.currentTimeMillis() - lastConnectionActivity >= DISCONNECT_GRACE_MS
                            && !proxy.hasActiveConnections()) {
                        Eastern.logger.info("[JoinGame] world unloaded and no reconnection, shutting down proxy");
                        disconnect();
                    }
                }
                CLEANUP_SCHEDULED.set(false);
            }, EXECUTOR);
        }
    };
}
