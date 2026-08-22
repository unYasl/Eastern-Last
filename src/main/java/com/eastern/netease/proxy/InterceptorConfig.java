package com.eastern.netease.proxy;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * 网易服务器代理配置（Nirvana InterceptorConfig 1:1 移植）。
 */
public class InterceptorConfig {

    private boolean rental;
    private int localPort;
    private String localAddress = "127.0.0.1";
    private String nickName;
    private String forwardAddress;
    private int forwardPort;
    private String serverName;
    private String serverVersion;
    private String modInfo;
    private String gameId;
    private String roleUuid; // 网易角色 UUID（Skip32Cipher.generateRoleUuid，LoginStart 替换用）
    private Consumer<String> onJoinServer; // certification 回调（Yggdrasil 认证）

    public boolean isRental() { return rental; }
    public void setRental(boolean rental) { this.rental = rental; }

    public int getLocalPort() { return localPort; }
    public void setLocalPort(int localPort) { this.localPort = localPort; }

    public String getLocalAddress() { return localAddress; }
    public void setLocalAddress(String localAddress) { this.localAddress = localAddress; }

    public String getNickName() { return nickName; }
    public void setNickName(String nickName) { this.nickName = nickName; }

    public String getForwardAddress() { return forwardAddress; }
    public void setForwardAddress(String forwardAddress) { this.forwardAddress = forwardAddress; }

    public int getForwardPort() { return forwardPort; }
    public void setForwardPort(int forwardPort) { this.forwardPort = forwardPort; }

    public String getServerName() { return serverName; }
    public void setServerName(String serverName) { this.serverName = serverName; }

    public String getServerVersion() { return serverVersion; }
    public void setServerVersion(String serverVersion) { this.serverVersion = serverVersion; }

    public String getModInfo() { return modInfo; }
    public void setModInfo(String modInfo) { this.modInfo = modInfo; }

    public String getGameId() { return gameId; }
    public void setGameId(String gameId) { this.gameId = gameId; }

    public String getRoleUuid() { return roleUuid; }
    public void setRoleUuid(String roleUuid) { this.roleUuid = roleUuid; }

    public Consumer<String> getOnJoinServer() { return onJoinServer; }
    public void setOnJoinServer(Consumer<String> onJoinServer) { this.onJoinServer = onJoinServer; }
}
