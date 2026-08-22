package com.eastern.ui.store;

import com.eastern.Eastern;
import com.eastern.store.BundleManager;
import com.eastern.store.StoreApi;
import com.eastern.store.StoreBundle;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Eastern 开端商店（内置开端器）—— OneConfig 风格 Skia GUI。
 * <p>
 * 布局（OneConfig 同规格 1280x800 圆角20）：
 * - 顶栏 72：标题 + 服务器地址 + 刷新/关闭按钮
 * - 侧栏 244：分类过滤（All / Configs / Resources）+ 统计
 * - 内容区 1056x728：双列卡片 512x150 滚动流
 * - 卡片：类型徽章 + 名称/版本/作者 + 描述两行 + 下载量 + 安装按钮 + 进度条
 * <p>
 * 渲染入口：Eastern.onRenderSkia() → renderSkia(Canvas)（物理像素坐标）。
 */
public class EasternStoreScreen extends Screen implements IMinecraft {

    /* ===== OneConfig 配色（与 OneConfigStyleGuiScreen 同源） ===== */
    private static final int GRAY_900 = 0x99232D32;
    private static final int GRAY_850 = 0xFF151719;
    private static final int GRAY_800 = 0xC411171C;
    private static final int GRAY_800_95 = 0xB3151C22;
    private static final int GRAY_700 = 0xFF222326;
    private static final int GRAY_600 = 0xFF2A2C30;
    private static final int GRAY_500 = 0xFF313338;
    private static final int GRAY_400 = 0xFF373B45;
    private static final int GRAY_300 = 0xFF494F5C;
    private static final int WHITE_50 = 0x80FFFFFF;
    private static final int WHITE_60 = 0x99FFFFFF;
    private static final int WHITE_80 = 0xCCFFFFFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int PRIMARY = 0xFF1967FF;
    private static final int GREEN = 0xFF2ECC71;
    private static final int RED = 0xFFE74C3C;

    /* ===== 布局常量 ===== */
    private static final float WIN_W = 1280f, WIN_H = 800f;
    private static final float SIDEBAR_W = 244f, SPLIT_X = 224f, HEADER_H = 72f;
    private static final float CONTENT_W = 1056f, CONTENT_H = 728f;
    private static final float CARD_W = 512f, CARD_H = 150f;
    private static final float CARD_STEP_X = 528f, CARD_STEP_Y = 166f;
    private static final float PAD = 16f;

    /* ===== 分类 ===== */
    private static final String[] CATEGORIES = {"All", "Configs", "Resources"};

    /* ===== 状态 ===== */
    private enum Phase { LOADING, READY, ERROR }

    private final Animation openAnimation = new Animation(Easings.EXPO_OUT, 350);
    private volatile boolean closing = false;

    private final AtomicReference<Phase> phase = new AtomicReference<>(Phase.LOADING);
    private volatile String errorMessage = "";
    private final CopyOnWriteArrayList<StoreBundle> bundles = new CopyOnWriteArrayList<>();
    /** 页面导航：0=账号(网易) 1=服务器 2=商店；商店内子分类沿用 selectedCategory */
    private volatile int navPage = 0;
    private volatile int selectedCategory = 0;

    // ===== 网易开端页状态 =====
    private static final String[] NAV_PAGES = {"网易账号", "服务器", "商店"};
    private static final int PAGE_ACCOUNT = 0, PAGE_SERVERS = 1, PAGE_STORE = 2;

    /** 自绘输入框（账号页表单） */
    private static class TextField {
        String text = "";
        String placeholder;
        boolean password;

        TextField(String placeholder, boolean password) {
            this.placeholder = placeholder;
            this.password = password;
        }

        String display() {
            return password ? "*".repeat(text.length()) : text;
        }
    }

    private final TextField userField = new TextField("4399 账号 / 邮箱", false);
    private final TextField passField = new TextField("密码", true);
    private final TextField captchaField = new TextField("验证码", false);
    private final TextField userIdField = new TextField("UserId", false);
    private final TextField tokenField = new TextField("Token", false);
    private int focusedField = -1;   // 0..4 输入框焦点

    private volatile String loginStatus = "";      // 登录状态文本
    private volatile boolean loginBusy = false;
    // ===== 内置 4399 登录（NeteaseSession.login4399，链路已 1:1 移植 Fantnel，无需外部程序） =====
    private volatile String captchaId = null;      // 当前验证码 session（下载与提交必须是同一个 id）
    private volatile byte[] captchaImage = null;   // 验证码图片字节
    private volatile boolean captchaLoading = false;
    private volatile String captchaError = "";
    private Image captchaSkiaImg = null;           // 解码缓存（仅渲染线程）
    private byte[] captchaSkiaSrc = null;

    // ===== Fantnel 服务模式（借助 Fantnel 做登录+认证+代理，Eastern 只负责连接） =====
    private volatile boolean fantnelChecking = false;
    private volatile String fantnelStatus = "";
    private final CopyOnWriteArrayList<com.eastern.netease.FantnelService.FantnelAccount> fantnelAccounts
            = new CopyOnWriteArrayList<>();
    private volatile com.eastern.netease.FantnelService.FantnelAccount fantnelCurrent = null;
    private volatile boolean fantnelListBusy = false;

    // Fantnel 登录验证码流程（select 前必须先 verify 验证码）
    private volatile byte[] fantnelCaptchaImg = null;
    private volatile String fantnelCaptchaOcr = "";
    private volatile boolean fantnelCaptchaLoading = false;
    private volatile Integer fantnelPendingLoginId = null; // 验证码确认后要登录的账号 id
    private volatile boolean fantnelLoginBusy = false;
    private Image fantnelCaptchaSkia = null;
    private byte[] fantnelCaptchaSkiaSrc = null;

    // Fantnel 服务器列表 + 最近启动的代理
    private final CopyOnWriteArrayList<com.eastern.netease.FantnelService.FantnelServer> fantnelServers
            = new CopyOnWriteArrayList<>();
    private volatile boolean fantnelServersBusy = false;
    private volatile String fantnelServersError = "";
    private volatile com.eastern.netease.FantnelService.RunningProxy fantnelLastProxy = null;

    // ===== 本地直连模式后备（不依赖 Fantnel 服务时使用） =====
    private volatile boolean serversBusy = false;
    private volatile String serversError = "";
    private final CopyOnWriteArrayList<com.eastern.netease.X19ApiClient.NetGameItem> servers
            = new CopyOnWriteArrayList<>();
    private String copiedNotice = "";
    private long copiedAt = 0;

    /** 每个卡片的下载状态（bundle id → 状态） */
    private final java.util.concurrent.ConcurrentHashMap<String, CardState> cardStates
            = new java.util.concurrent.ConcurrentHashMap<>();

    private static class CardState {
        volatile String status = "";       // "" 空闲 / "downloading" / "installing" / "done" / "error"
        volatile float progress = 0f;
        volatile String message = "";
        volatile long doneAt = 0;          // done 时间戳（短暂显示"已安装"后回落）
    }

    /** 点击命中区 */
    private record HitZone(Rect rect, int kind, int index) {
        boolean contains(double x, double y) {
            return x >= rect.getLeft() && x <= rect.getRight()
                    && y >= rect.getTop() && y <= rect.getBottom();
        }
    }

    private static final int HIT_CLOSE = 1, HIT_REFRESH = 2, HIT_CATEGORY = 3, HIT_INSTALL = 4,
            HIT_NAV = 5, HIT_FIELD = 6, HIT_LOGIN = 7, HIT_IMPORT = 8, HIT_LOGOUT = 9,
            HIT_SERVER = 10, HIT_SERVERS_REFRESH = 11, HIT_CAPTCHA_REFRESH = 12,
            HIT_FANTNEL_DETECT = 13, HIT_FANTNEL_LOGIN = 14, HIT_FANTNEL_ADD = 15,
            HIT_FANTNEL_CONFIRM = 16, HIT_FANTNEL_CANCEL = 17, HIT_FANTNEL_PROXY_CLOSE = 18;
    private final List<HitZone> hits = new ArrayList<>();

    private float scroll = 0f, scrollTarget = 0f;
    private float winX, winY, uiScale = 1f;
    private long lastFrameTime = System.currentTimeMillis();
    private float spinnerAngle = 0f;

    public EasternStoreScreen() {
        super(Text.literal("Eastern Launcher"));
        // 登录态加载与 SessionProvider 注入已移至 Eastern.init()（全局单次）
    }

    @Override
    protected void init() {
        if (openAnimation.getValue() < 0.01f && !closing) {
            openAnimation.setValue(0f);
            openAnimation.animate(1f);
        }
        SkiaRenderer.updateSize(mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight());
        refresh(false);
        // 检测 Fantnel 服务（检测成功自动拉取账号 + 服务器列表）
        detectFantnel();
        // 内置模式：已登录拉服务器列表，未登录预取验证码
        if (!com.eastern.netease.FantnelService.isRunning()) {
            if (com.eastern.netease.NeteaseSession.isLoggedIn() && servers.isEmpty()) {
                refreshServers();
            } else if (!com.eastern.netease.NeteaseSession.isLoggedIn()
                    && captchaId == null && !captchaLoading) {
                fetchCaptcha();
            }
        }
    }

    /* ===== Fantnel 服务模式 ===== */

    /** 检测 Fantnel 服务；成功后拉取账号列表 + 当前账号 + 服务器列表。 */
    private void detectFantnel() {
        if (fantnelChecking) return;
        fantnelChecking = true;
        fantnelStatus = "检测中...";
        com.eastern.netease.FantnelService.detect()
                .thenAccept(port -> {
                    fantnelChecking = false;
                    if (port > 0) {
                        fantnelStatus = "";
                        refreshFantnelAccounts();
                        refreshFantnelServers();
                    } else {
                        fantnelStatus = "未检测到 Fantnel 服务（请先启动 Fantnel）";
                    }
                })
                .exceptionally(e -> {
                    fantnelChecking = false;
                    fantnelStatus = "检测失败: " + unwrapMessage(e);
                    return null;
                });
    }

    /** 拉取 Fantnel 账号列表 + 当前登录账号。 */
    private void refreshFantnelAccounts() {
        if (!com.eastern.netease.FantnelService.isRunning()) return;
        fantnelListBusy = true;
        com.eastern.netease.FantnelService.getAccounts()
                .thenAccept(list -> {
                    fantnelAccounts.clear();
                    fantnelAccounts.addAll(list);
                    fantnelListBusy = false;
                })
                .exceptionally(e -> {
                    fantnelListBusy = false;
                    fantnelStatus = "账号列表拉取失败: " + unwrapMessage(e);
                    return null;
                });
        com.eastern.netease.FantnelService.getCurrentAccount()
                .thenAccept(acc -> fantnelCurrent = acc)
                .exceptionally(e -> {
                    fantnelCurrent = null;
                    return null;
                });
    }

    /** 拉取 Fantnel 服务器列表。 */
    private void refreshFantnelServers() {
        if (!com.eastern.netease.FantnelService.isRunning()) return;
        fantnelServersBusy = true;
        fantnelServersError = "";
        com.eastern.netease.FantnelService.getServers(0, 50)
                .thenAccept(list -> {
                    fantnelServers.clear();
                    fantnelServers.addAll(list);
                    fantnelServersBusy = false;
                })
                .exceptionally(e -> {
                    fantnelServersError = unwrapMessage(e);
                    fantnelServersBusy = false;
                    return null;
                });
    }

    /** 拉取 Fantnel 登录验证码（图片 + OCR 预填）。 */
    private void fetchFantnelCaptcha() {
        if (!com.eastern.netease.FantnelService.isRunning()) return;
        fantnelCaptchaLoading = true;
        com.eastern.netease.FantnelService.fetchCaptchaImage()
                .thenAccept(bytes -> {
                    fantnelCaptchaImg = bytes;
                    captchaField.text = "";
                    fantnelCaptchaLoading = false;
                    // Fantnel 内置 OCR，预填验证码（用户可修改）
                    com.eastern.netease.FantnelService.fetchCaptchaContent()
                            .thenAccept(ocr -> {
                                fantnelCaptchaOcr = ocr == null ? "" : ocr;
                                if (!fantnelCaptchaOcr.isEmpty() && captchaField.text.isEmpty()) {
                                    captchaField.text = fantnelCaptchaOcr;
                                }
                            })
                            .exceptionally(e -> {
                                fantnelCaptchaOcr = "";
                                return null;
                            });
                })
                .exceptionally(e -> {
                    fantnelCaptchaImg = null;
                    fantnelCaptchaLoading = false;
                    fantnelStatus = "验证码获取失败: " + unwrapMessage(e);
                    return null;
                });
    }

    /** 点击账号"登录"：拉验证码进入确认流程（select 前必须先 verify）。 */
    private void startFantnelLogin(int accountId) {
        fantnelPendingLoginId = accountId;
        captchaField.text = "";
        fetchFantnelCaptcha();
    }

    /** 确认验证码 → verify → select 登录（Fantnel 内部完成 4399 密码登录）。 */
    private void confirmFantnelLogin() {
        Integer id = fantnelPendingLoginId;
        if (id == null || fantnelLoginBusy) return;
        if (captchaField.text.isEmpty()) {
            fantnelStatus = "请输入图片中的验证码";
            return;
        }
        fantnelLoginBusy = true;
        fantnelStatus = "登录中...";
        com.eastern.netease.FantnelService.verifyCaptcha(captchaField.text.trim())
                .thenCompose(v -> com.eastern.netease.FantnelService.selectAccount(id))
                .thenAccept(v -> {
                    fantnelLoginBusy = false;
                    fantnelPendingLoginId = null;
                    fantnelCaptchaImg = null;
                    fantnelCaptchaOcr = "";
                    captchaField.text = "";
                    fantnelStatus = "✓ 登录成功";
                    refreshFantnelAccounts();
                    refreshFantnelServers();
                })
                .exceptionally(e -> {
                    fantnelLoginBusy = false;
                    fantnelStatus = "✗ " + unwrapMessage(e);
                    // 验证码已被消费，换新图重输
                    captchaField.text = "";
                    fetchFantnelCaptcha();
                    return null;
                });
    }

    /** 添加 4399 账号到 Fantnel（保存后用"登录"按钮触发验证码登录）。 */
    private void addFantnelAccount() {
        if (userField.text.isEmpty() || passField.text.isEmpty()) {
            fantnelStatus = "请输入 4399 账号和密码";
            return;
        }
        fantnelLoginBusy = true;
        fantnelStatus = "保存账号中...";
        com.eastern.netease.FantnelService.saveAccount(
                        userField.text.trim(), passField.text, "4399", userField.text.trim())
                .thenAccept(v -> {
                    fantnelLoginBusy = false;
                    userField.text = "";
                    passField.text = "";
                    fantnelStatus = "✓ 账号已添加，点击列表中的「登录」开始登录";
                    refreshFantnelAccounts();
                })
                .exceptionally(e -> {
                    fantnelLoginBusy = false;
                    fantnelStatus = "✗ " + unwrapMessage(e);
                    return null;
                });
    }

    /** 通过 Fantnel 进服：角色 → launch（Fantnel 建代理+认证）→ 直连本地端口。 */
    private void joinServerFantnel(int index) {
        if (index < 0 || index >= fantnelServers.size()) return;
        var server = fantnelServers.get(index);
        copiedNotice = "正在通过 Fantnel 连接 " + server.displayName() + " ...";
        copiedAt = System.currentTimeMillis();

        com.eastern.netease.FantnelService.getCharacters(server.entity_id)
                .thenCompose(characters -> {
                    if (characters == null || characters.isEmpty()) {
                        throw new RuntimeException("该服务器没有角色（先在 Fantnel 里创建角色）");
                    }
                    String roleName = characters.get(0).name;
                    copiedNotice = "正在启动代理（可能需要下载模组）...";
                    copiedAt = System.currentTimeMillis();
                    return com.eastern.netease.FantnelService.launchProxy(server.entity_id, roleName)
                            .thenApply(proxy -> new Object[]{roleName, proxy});
                })
                .thenCompose(arr -> {
                    String roleName = (String) arr[0];
                    var proxy = (com.eastern.netease.FantnelService.RunningProxy) arr[1];
                    fantnelLastProxy = proxy;
                    // 当前账号 userId → 网易 roleUuid（等价 fantnel --uuid 启动参数）
                    return com.eastern.netease.FantnelService.getCurrentAccount()
                            .thenApply(acc -> new Object[]{roleName, proxy, acc});
                })
                .thenAccept(arr -> mc.execute(() -> {
                    String roleName = (String) arr[0];
                    var proxy = (com.eastern.netease.FantnelService.RunningProxy) arr[1];
                    var acc = (com.eastern.netease.FantnelService.FantnelAccount) arr[2];
                    String roleUuid = null;
                    if (acc != null && acc.userId != null) {
                        try {
                            roleUuid = com.eastern.netease.crypto.Skip32Cipher.generateRoleUuid(
                                    proxy.nick_name != null ? proxy.nick_name : roleName,
                                    Integer.parseInt(acc.userId));
                        } catch (Exception ignored) {
                        }
                    }
                    copiedNotice = "✓ 正在进入 " + proxy.server_name
                            + "（角色: " + (proxy.nick_name != null ? proxy.nick_name : roleName) + "）";
                    copiedAt = System.currentTimeMillis();
                    String host = proxy.local_address == null || proxy.local_address.isEmpty()
                            ? "127.0.0.1" : proxy.local_address;
                    com.eastern.netease.JoinGameFlow.connectTo(
                            proxy.server_name != null ? proxy.server_name : server.displayName(),
                            proxy.nick_name != null ? proxy.nick_name : roleName,
                            roleUuid, host, proxy.local_port, this);
                }))
                .exceptionally(e -> {
                    copiedNotice = "进入失败: " + unwrapMessage(e);
                    copiedAt = System.currentTimeMillis();
                    return null;
                });
    }

    /** 拉取新验证码图（异步；下载图片即注册 4399 session，CaptchaSolver = Fantnel Pt4399 1:1）。 */
    private void fetchCaptcha() {
        captchaLoading = true;
        captchaError = "";
        CompletableFuture.supplyAsync(() -> com.eastern.netease.CaptchaSolver.fetch())
                .thenAccept(c -> {
                    if (c != null) {
                        captchaId = c.id;
                        captchaImage = c.image;
                    } else {
                        captchaId = null;
                        captchaImage = null;
                        captchaError = "获取失败";
                    }
                    captchaLoading = false;
                })
                .exceptionally(e -> {
                    captchaId = null;
                    captchaImage = null;
                    captchaError = "获取失败";
                    captchaLoading = false;
                    Eastern.logger.warn("[Store] fetch captcha error: {}", unwrapMessage(e));
                    return null;
                });
    }

    /** 拉取网易服务器列表（需登录态） */
    private void refreshServers() {
        serversBusy = true;
        serversError = "";
        com.eastern.netease.X19ApiClient.fetchServerList(0, 100)
                .thenAccept(list -> {
                    servers.clear();
                    servers.addAll(list);
                    serversBusy = false;
                })
                .exceptionally(e -> {
                    serversError = e.getMessage() == null ? "拉取失败" : e.getMessage();
                    serversBusy = false;
                    return null;
                });
    }

    /** 拉取列表（异步） */
    private void refresh(boolean force) {
        if (!force && !bundles.isEmpty()) return;
        phase.set(Phase.LOADING);
        StoreApi.fetchList()
                .thenAccept(list -> {
                    bundles.clear();
                    bundles.addAll(list);
                    phase.set(Phase.READY);
                })
                .exceptionally(e -> {
                    errorMessage = e.getMessage() == null ? "连接失败" : e.getMessage();
                    phase.set(Phase.ERROR);
                    return null;
                });
    }

    /* ===== 生命周期 ===== */

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if (closing && !openAnimation.isRunning() && openAnimation.getValue() <= 0.01f) {
            super.close();
        }
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            openAnimation.animate(0f);
        }
    }

    @Override
    public void removed() {
        if (captchaSkiaImg != null) {
            captchaSkiaImg.close();
            captchaSkiaImg = null;
            captchaSkiaSrc = null;
        }
        if (fantnelCaptchaSkia != null) {
            fantnelCaptchaSkia.close();
            fantnelCaptchaSkia = null;
            fantnelCaptchaSkiaSrc = null;
        }
        super.removed();
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean shouldCloseOnEsc() {
        close();
        return false;
    }

    /* ===== 渲染主入口（物理像素） ===== */

    public void renderSkia(Canvas canvas) {
        float progress = openAnimation.getValue();
        if (progress <= 0.001f && closing) return;

        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - lastFrameTime) / 1000f);
        lastFrameTime = now;
        spinnerAngle += dt * 360f;

        // 滚动平滑
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 14f);

        float sw = mc.getWindow().getFramebufferWidth();
        float sh = mc.getWindow().getFramebufferHeight();
        float mcScale = (float) mc.getWindow().getScaleFactor();
        double mx = mc.mouse.getX() / mcScale;
        double my = mc.mouse.getY() / mcScale;

        // 背景模糊 + 暗化
        canvas.save();
        canvas.resetMatrix();
        Surface surface = SkiaRenderer.getSurface();
        if (surface != null) {
            BlurUtil.drawBlurredBackbuffer(canvas, surface.getWidth(), surface.getHeight(), 8f, 1f);
        }
        SkiaRenderer.drawRect(canvas, 0f, 0f, sw, sh, 0x50000000);
        canvas.restore();

        // 缩放（OneConfig getScaleFactor 同款）
        uiScale = Math.min(sw / 1920f, sh / 1080f);
        if (uiScale < 1f) uiScale = Math.min(Math.min(1f, sw / WIN_W), Math.min(1f, sh / WIN_H));
        uiScale = (float) (Math.floor(uiScale / 0.05f) * 0.05f);

        float alpha = Math.min(1f, progress * 10f);
        float winScale = 0.9f + 0.1f * progress;
        float total = uiScale * winScale;

        winX = sw / 2f;
        winY = sh / 2f;

        canvas.save();
        canvas.translate(winX, winY);
        canvas.scale(total, total);
        canvas.translate(-WIN_W / 2f, -WIN_H / 2f);
        if (alpha < 1f) {
            try (Paint alphaPaint = new Paint().setAlphaf(alpha)) {
                canvas.saveLayer(Rect.makeWH(WIN_W, WIN_H), alphaPaint);
            }
        }

        double dmx = toDesignX(mx);
        double dmy = toDesignY(my);

        hits.clear();

        // 面板：侧栏 + 内容（无缝对接，避免 alpha 叠加补丁）
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(0, 0, SPLIT_X, WIN_H));
        SkiaRenderer.drawRRect(canvas, 0, 0, SIDEBAR_W, WIN_H, 20f, GRAY_800_95);
        canvas.restore();
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(SPLIT_X, 0, WIN_W - SPLIT_X, WIN_H));
        SkiaRenderer.drawRRect(canvas, SPLIT_X - 20f, 0, CONTENT_W + 20f, WIN_H, 20f, GRAY_800);
        canvas.restore();
        SkiaRenderer.drawRect(canvas, SPLIT_X - 0.5f, 0, 1f, WIN_H, GRAY_700);
        SkiaRenderer.drawRect(canvas, SPLIT_X, HEADER_H - 0.5f, WIN_W - SPLIT_X, 1f, GRAY_700);

        drawHeader(canvas, dmx, dmy);
        drawSidebar(canvas, dmx, dmy);
        drawContent(canvas, dmx, dmy, now);

        if (alpha < 1f) canvas.restore();
        canvas.restore();
    }

    /* ===== 顶栏 ===== */

    private void drawHeader(Canvas canvas, double dmx, double dmy) {
        Font logoF = SkiaFontManager.getMedium(20f);
        Font subF = SkiaFontManager.getRegular(12f);
        Font iconF = SkiaFontManager.getIcon(18f);

        if (logoF != null) {
            SkiaRenderer.drawString(canvas, "EASTERN Store", 36f, 46f, logoF, WHITE);
        }
        if (subF != null) {
            String url = StoreApi.getServerUrl();
            float urlW = SkiaRenderer.getStringWidth(url, subF);
            SkiaRenderer.drawString(canvas, url, WIN_W - 36f - 200f - urlW, 46f, subF, WHITE_60);
        }

        // 刷新按钮（顶栏右侧，Material Icons refresh = \ue5d5）
        float refreshX = WIN_W - 36f - 40f;
        drawHeaderIconBtn(canvas, refreshX, 16f, 40f, 40f, "\ue5d5",
                dmx, dmy, HIT_REFRESH, 0);

        // 关闭按钮
        float closeX = WIN_W - 36f - 40f - 48f;
        drawHeaderIconBtn(canvas, closeX, 16f, 40f, 40f, Icon.CLOSE, dmx, dmy, HIT_CLOSE, 0);
    }

    private void drawHeaderIconBtn(Canvas canvas, float x, float y, float w, float h,
                                   String icon, double dmx, double dmy, int kind, int index) {
        boolean hover = dmx >= x && dmx <= x + w && dmy >= y && dmy <= y + h;
        SkiaRenderer.drawRRect(canvas, x, y, w, h, 10f, hover ? GRAY_500 : GRAY_600);
        Font iconF = SkiaFontManager.getIcon(16f);
        if (iconF != null) {
            float cap = iconF.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, icon, x + w / 2f - 8f, y + h / 2f + cap / 2f, iconF, WHITE_80);
        }
        hits.add(new HitZone(Rect.makeXYWH(x, y, w, h), kind, index));
    }

    /* ===== 侧栏 ===== */

    private void drawSidebar(Canvas canvas, double dmx, double dmy) {
        Font sectionF = SkiaFontManager.getMedium(11f);
        Font itemF = SkiaFontManager.getMedium(14f);
        Font statF = SkiaFontManager.getRegular(11f);

        if (sectionF != null) {
            SkiaRenderer.drawString(canvas, "NAVIGATION", 27f, 142f, sectionF, WHITE_50);
        }

        // 页面导航（网易账号 / 服务器 / 商店）
        for (int i = 0; i < NAV_PAGES.length; i++) {
            float y = 152f + i * 36f;
            boolean selected = navPage == i;
            boolean hover = dmx >= 16f && dmx <= 16f + 192f && dmy >= y && dmy <= y + 36f;

            if (selected) {
                SkiaRenderer.drawRRect(canvas, 16f, y, 192f, 36f, 12f, PRIMARY);
            } else if (hover) {
                SkiaRenderer.drawRRect(canvas, 16f, y, 192f, 36f, 12f, GRAY_500);
            }

            if (itemF != null) {
                float cap = itemF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, NAV_PAGES[i], 16f + 16f, y + 18f + cap / 2f,
                        itemF, selected ? WHITE : WHITE_80);
                // 角标
                String badge = null;
                if (i == PAGE_ACCOUNT) {
                    if (com.eastern.netease.FantnelService.isRunning()) {
                        badge = fantnelCurrent != null && fantnelCurrent.loggedIn() ? "✓" : "!";
                    } else {
                        badge = com.eastern.netease.NeteaseSession.isLoggedIn() ? "✓" : "!";
                    }
                } else if (i == PAGE_SERVERS) {
                    badge = String.valueOf(com.eastern.netease.FantnelService.isRunning()
                            ? fantnelServers.size() : servers.size());
                } else if (i == PAGE_STORE) {
                    badge = String.valueOf(bundles.size());
                }
                if (badge != null) {
                    float bw = SkiaRenderer.getStringWidth(badge, itemF);
                    float bx = 16f + 192f - 12f - bw - 12f;
                    SkiaRenderer.drawRRect(canvas, bx, y + 10f, bw + 16f, 16f, 8f,
                            selected ? 0x33FFFFFF : GRAY_600);
                    SkiaRenderer.drawString(canvas, badge, bx + 8f, y + 18f + cap / 2f - 4f,
                            itemF, WHITE_60);
                }
            }
            hits.add(new HitZone(Rect.makeXYWH(16f, y, 192f, 36f), HIT_NAV, i));
        }

        // 商店子分类（仅商店页显示）
        if (navPage == PAGE_STORE && sectionF != null) {
            SkiaRenderer.drawString(canvas, "CATEGORY", 27f, 290f, sectionF, WHITE_50);
            for (int i = 0; i < CATEGORIES.length; i++) {
                float y = 300f + i * 32f;
                boolean selected = selectedCategory == i;
                boolean hover = dmx >= 16f && dmx <= 16f + 192f && dmy >= y && dmy <= y + 32f;
                if (selected) {
                    SkiaRenderer.drawRRect(canvas, 16f, y, 192f, 32f, 10f, 0x331967FF);
                } else if (hover) {
                    SkiaRenderer.drawRRect(canvas, 16f, y, 192f, 32f, 10f, GRAY_500);
                }
                if (itemF != null) {
                    float cap = itemF.getMetrics().getCapHeight();
                    SkiaRenderer.drawString(canvas, CATEGORIES[i], 16f + 16f, y + 16f + cap / 2f,
                            itemF, selected ? WHITE : WHITE_80);
                }
                hits.add(new HitZone(Rect.makeXYWH(16f, y, 192f, 32f), HIT_CATEGORY, i));
            }
        }

        // 底部状态
        if (statF != null) {
            String accountLine;
            if (com.eastern.netease.NeteaseSession.isLoggedIn()) {
                var st = com.eastern.netease.NeteaseSession.get();
                accountLine = "网易: " + (st.username == null || st.username.isEmpty()
                        ? st.userId : st.username);
            } else {
                accountLine = "网易: 未登录";
            }
            SkiaRenderer.drawString(canvas, accountLine, 27f, WIN_H - 60f, statF, WHITE_60);
            SkiaRenderer.drawString(canvas, StoreApi.getServerUrl(), 27f, WIN_H - 42f, statF, WHITE_50);
        }
    }

    private int countOfCategory(int cat) {
        return filtered().size();
    }

    private List<StoreBundle> filtered() {
        List<StoreBundle> out = new ArrayList<>();
        for (StoreBundle b : bundles) {
            if (selectedCategory == 0) out.add(b);
            else if (selectedCategory == 1 && !b.isResource()) out.add(b);
            else if (selectedCategory == 2 && b.isResource()) out.add(b);
        }
        return out;
    }

    /* ===== 内容区 ===== */

    private void drawContent(Canvas canvas, double dmx, double dmy, long now) {
        canvas.save();
        canvas.clipRect(Rect.makeXYWH(SPLIT_X, HEADER_H, CONTENT_W, CONTENT_H));

        switch (navPage) {
            case PAGE_ACCOUNT -> drawAccountPage(canvas, dmx, dmy, now);
            case PAGE_SERVERS -> drawServersPage(canvas, dmx, dmy, now);
            default -> {
                Phase p = phase.get();
                if (p == Phase.LOADING) {
                    drawLoading(canvas);
                } else if (p == Phase.ERROR) {
                    drawError(canvas, dmx, dmy);
                } else {
                    drawCardGrid(canvas, dmx, dmy, now);
                }
            }
        }

        canvas.restore();
    }

    /* ===== 网易账号页 ===== */

    private void drawAccountPage(Canvas canvas, double dmx, double dmy, long now) {
        Font titleF = SkiaFontManager.getMedium(22f);
        Font labelF = SkiaFontManager.getRegular(12f);
        Font fieldF = SkiaFontManager.getRegular(14f);
        Font btnF = SkiaFontManager.getMedium(14f);

        float x = SPLIT_X + 60f;
        float y = HEADER_H + 40f;

        if (titleF != null) {
            SkiaRenderer.drawString(canvas, "网易账号", x, y, titleF, WHITE);
        }
        y += 44f;

        boolean fantnel = com.eastern.netease.FantnelService.isRunning();

        // Fantnel 服务状态行 + 重新检测按钮（可选增强：检测到时接管账号管理，未检测到走内置登录）
        if (labelF != null) {
            float cap = labelF.getMetrics().getCapHeight();
            String state;
            int color;
            if (fantnelChecking) {
                state = "Fantnel 服务: 检测中...";
                color = WHITE_60;
            } else if (fantnel) {
                state = "Fantnel 服务: 已连接 (:" + com.eastern.netease.FantnelService.port() + ")";
                color = GREEN;
            } else {
                state = "内置模式（无需外部程序，直接下方登录）";
                color = WHITE_60;
            }
            SkiaRenderer.drawString(canvas, state, x, y + cap, labelF, color);
        }
        {
            float btnW = 96f, btnH = 28f;
            float bx = x + 520f - btnW, by = y - 6f;
            boolean hover = hover2(bx, by, btnW, btnH, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, bx, by, btnW, btnH, 8f, fantnelChecking ? GRAY_600 : (hover ? 0xFF2E7BFF : PRIMARY));
            if (btnF != null) {
                float cap = btnF.getMetrics().getCapHeight();
                String label = fantnelChecking ? "检测中" : "重新检测";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                SkiaRenderer.drawString(canvas, label, bx + btnW / 2f - lw / 2f,
                        by + btnH / 2f + cap / 2f, btnF, WHITE);
            }
            if (!fantnelChecking) {
                hits.add(new HitZone(Rect.makeXYWH(bx, by, btnW, btnH), HIT_FANTNEL_DETECT, 0));
            }
        }
        y += 40f;

        if (fantnel) {
            y = drawFantnelAccountPanel(canvas, dmx, dmy, x, y, labelF, fieldF, btnF);
        } else {
            // 本地后备模式（不依赖 Fantnel）：本地 4399 登录 + Token 导入
            y = drawLocalAccountPanel(canvas, dmx, dmy, x, y, labelF, fieldF, btnF);
        }

        // 状态行
        String status = fantnel ? fantnelStatus : loginStatus;
        if (labelF != null && status != null && !status.isEmpty()) {
            SkiaRenderer.drawString(canvas, status, x, y + 8f, labelF,
                    status.startsWith("✓") ? GREEN : RED);
        }
    }

    /** Fantnel 模式账号面板：验证码登录流程 / 账号列表 + 添加账号。 */
    private float drawFantnelAccountPanel(Canvas canvas, double dmx, double dmy,
                                          float x, float y, Font labelF, Font fieldF, Font btnF) {
        // 验证码登录流程（点"登录"后出现）
        if (fantnelPendingLoginId != null) {
            if (labelF != null) {
                SkiaRenderer.drawString(canvas, "输入验证码完成登录（点击图片可刷新）", x, y, labelF, WHITE_80);
            }
            y += 16f;
            y = drawFantnelCaptchaRow(canvas, x, y, dmx, dmy, fieldF, labelF);

            // 确认 / 取消
            float btnH = 42f;
            boolean confirmHover = !fantnelLoginBusy && hover2(x, y, 320f, btnH, dmx, dmy);
            int confirmColor = fantnelLoginBusy ? GRAY_600 : (confirmHover ? 0xFF2E7BFF : PRIMARY);
            SkiaRenderer.drawRRect(canvas, x, y, 320f, btnH, 10f, confirmColor);
            if (btnF != null) {
                float cap = btnF.getMetrics().getCapHeight();
                String label = fantnelLoginBusy ? "登录中..." : "确认登录";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                SkiaRenderer.drawString(canvas, label, x + 160f - lw / 2f,
                        y + btnH / 2f + cap / 2f, btnF, WHITE);
            }
            if (!fantnelLoginBusy) {
                hits.add(new HitZone(Rect.makeXYWH(x, y, 320f, btnH), HIT_FANTNEL_CONFIRM, 0));
            }

            float cx = x + 332f;
            boolean cancelHover = hover2(cx, y, 188f, btnH, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, cx, y, 188f, btnH, 10f, cancelHover ? GRAY_400 : GRAY_600);
            if (btnF != null) {
                float cap = btnF.getMetrics().getCapHeight();
                String label = "取消";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                SkiaRenderer.drawString(canvas, label, cx + 94f - lw / 2f,
                        y + btnH / 2f + cap / 2f, btnF, WHITE_80);
            }
            hits.add(new HitZone(Rect.makeXYWH(cx, y, 188f, btnH), HIT_FANTNEL_CANCEL, 0));
            return y + btnH + 24f;
        }

        // 当前登录账号
        if (labelF != null) {
            float cap = labelF.getMetrics().getCapHeight();
            String cur = fantnelCurrent != null
                    ? "当前账号: " + fantnelCurrent.display()
                    + (fantnelCurrent.loggedIn() ? "" : "（未登录）")
                    : "当前账号: 无（在下方列表点「登录」）";
            SkiaRenderer.drawString(canvas, cur, x, y + cap, labelF,
                    fantnelCurrent != null && fantnelCurrent.loggedIn() ? GREEN : WHITE_60);
        }
        y += 36f;

        // 账号列表
        if (labelF != null) {
            SkiaRenderer.drawString(canvas, "账号列表（" + fantnelAccounts.size() + "）", x, y, labelF, WHITE_80);
        }
        y += 12f;
        int maxRows = Math.min(fantnelAccounts.size(), 7);
        for (int i = 0; i < maxRows; i++) {
            var acc = fantnelAccounts.get(i);
            float rowH = 44f;
            boolean isCurrent = fantnelCurrent != null && fantnelCurrent.id == acc.id;
            SkiaRenderer.drawRRect(canvas, x, y, 520f, rowH, 10f, isCurrent ? 0x332ECC71 : GRAY_900);
            try (Paint border = new Paint()) {
                border.setAntiAlias(true);
                border.setColor(isCurrent ? 0x662ECC71 : GRAY_700);
                border.setMode(io.github.humbleui.skija.PaintMode.STROKE);
                border.setStrokeWidth(1f);
                canvas.drawRRect(RRect.makeXYWH(x, y, 520f, rowH, 10f), border);
            }
            if (labelF != null) {
                float cap = labelF.getMetrics().getCapHeight();
                String name = acc.display();
                String meta = (acc.type == null ? "" : acc.type)
                        + (acc.loggedIn() ? " · 已登录" : " · 未登录");
                SkiaRenderer.drawString(canvas, name, x + 16f, y + 18f, labelF, WHITE);
                SkiaRenderer.drawString(canvas, meta, x + 16f, y + 36f, labelF, WHITE_50);
            }
            // 登录按钮
            float btnW = 88f, btnH = 30f;
            float bx = x + 520f - btnW - 12f, by = y + (rowH - btnH) / 2f;
            boolean hover = !fantnelLoginBusy && hover2(bx, by, btnW, btnH, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, bx, by, btnW, btnH, 8f,
                    fantnelLoginBusy ? GRAY_600 : (hover ? 0xFF2E7BFF : PRIMARY));
            if (btnF != null) {
                float cap = btnF.getMetrics().getCapHeight();
                String label = isCurrent && acc.loggedIn() ? "重登" : "登录";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                SkiaRenderer.drawString(canvas, label, bx + btnW / 2f - lw / 2f,
                        by + btnH / 2f + cap / 2f, btnF, WHITE);
            }
            if (!fantnelLoginBusy) {
                hits.add(new HitZone(Rect.makeXYWH(bx, by, btnW, btnH), HIT_FANTNEL_LOGIN, acc.id));
            }
            y += rowH + 8f;
        }
        y += 12f;

        // 添加账号
        if (labelF != null) {
            SkiaRenderer.drawString(canvas, "添加 4399 账号（保存后点列表「登录」）", x, y, labelF, WHITE_80);
        }
        y += 16f;
        y = drawField(canvas, userField, 0, x, y, 520f, 40f, dmx, dmy, fieldF);
        y = drawField(canvas, passField, 1, x, y, 520f, 40f, dmx, dmy, fieldF);

        boolean canAdd = !userField.text.isEmpty() && !passField.text.isEmpty() && !fantnelLoginBusy;
        boolean addHover = canAdd && hover2(x, y, 520f, 42f, dmx, dmy);
        SkiaRenderer.drawRRect(canvas, x, y, 520f, 42f, 10f, canAdd ? (addHover ? 0xFF27AE60 : GREEN) : GRAY_600);
        if (btnF != null) {
            float cap = btnF.getMetrics().getCapHeight();
            String label = "添加账号";
            float lw = SkiaRenderer.getStringWidth(label, btnF);
            SkiaRenderer.drawString(canvas, label, x + 260f - lw / 2f,
                    y + 21f + cap / 2f, btnF, WHITE);
        }
        if (canAdd) {
            hits.add(new HitZone(Rect.makeXYWH(x, y, 520f, 42f), HIT_FANTNEL_ADD, 0));
        }
        return y + 42f + 24f;
    }

    /** 内置模式账号面板：Eastern 直接完成 4399 登录（链路 = Fantnel N4399 1:1 移植，无需外部程序）。 */
    private float drawLocalAccountPanel(Canvas canvas, double dmx, double dmy,
                                        float x, float y, Font labelF, Font fieldF, Font btnF) {
        boolean loggedIn = com.eastern.netease.NeteaseSession.isLoggedIn();

        if (loggedIn) {
            if (labelF != null) {
                SkiaRenderer.drawString(canvas, "已登录: "
                        + com.eastern.netease.NeteaseSession.get().userId, x, y + 4f, labelF, GREEN);
            }
            y += 32f;
        }

        // 内置 4399 账号密码登录（无需任何外部程序）
        if (labelF != null) {
            SkiaRenderer.drawString(canvas, "内置登录（4399 账号密码）", x, y, labelF, WHITE_80);
        }
        y += 16f;
        y = drawField(canvas, userField, 0, x, y, 520f, 40f, dmx, dmy, fieldF);
        y = drawField(canvas, passField, 1, x, y, 520f, 40f, dmx, dmy, fieldF);
        y = drawCaptchaRow(canvas, x, y, dmx, dmy, fieldF, labelF);

        // 登录按钮
        float btnW = 520f, btnH = 42f;
        boolean hover = dmx >= x && dmx <= x + btnW && dmy >= y && dmy <= y + btnH;
        int color = loginBusy ? GRAY_600 : (hover ? 0xFF2E7BFF : PRIMARY);
        SkiaRenderer.drawRRect(canvas, x, y, btnW, btnH, 10f, color);
        if (btnF != null) {
            float cap = btnF.getMetrics().getCapHeight();
            String label = loginBusy ? "登录中..." : "登录";
            float lw = SkiaRenderer.getStringWidth(label, btnF);
            SkiaRenderer.drawString(canvas, label, x + btnW / 2f - lw / 2f,
                    y + btnH / 2f + cap / 2f, btnF, WHITE);
        }
        if (!loginBusy) {
            hits.add(new HitZone(Rect.makeXYWH(x, y, btnW, btnH), HIT_LOGIN, 0));
        }
        y += btnH + 20f;

        // 分隔
        SkiaRenderer.drawRect(canvas, x, y, 520f, 1f, GRAY_700);
        y += 28f;

        // Token 手动导入（后备）
        if (labelF != null) {
            SkiaRenderer.drawString(canvas, "手动导入 Token（从其他开端工具提取）", x, y, labelF, WHITE_80);
        }
        y += 16f;
        y = drawField(canvas, userIdField, 2, x, y, 520f, 40f, dmx, dmy, fieldF);
        y = drawField(canvas, tokenField, 3, x, y, 520f, 40f, dmx, dmy, fieldF);

        boolean canImport = !userIdField.text.isEmpty() && !tokenField.text.isEmpty();
        int importColor = canImport ? (hover2(x, y, 520f, 42f, dmx, dmy) ? 0xFF27AE60 : GREEN) : GRAY_600;
        SkiaRenderer.drawRRect(canvas, x, y, 520f, 42f, 10f, importColor);
        if (btnF != null) {
            float cap = btnF.getMetrics().getCapHeight();
            String label = "导入";
            float lw = SkiaRenderer.getStringWidth(label, btnF);
            SkiaRenderer.drawString(canvas, label, x + 260f - lw / 2f,
                    y + 21f + cap / 2f, btnF, WHITE);
        }
        if (canImport) {
            hits.add(new HitZone(Rect.makeXYWH(x, y, 520f, 42f), HIT_IMPORT, 0));
        }
        return y + 42f + 24f;
    }

    /** 解码 Fantnel 验证码图片（字节变化时重新解码；仅渲染线程调用）。 */
    private Image fantnelCaptchaImage() {
        byte[] src = fantnelCaptchaImg;
        if (src == null || src.length == 0) return null;
        if (fantnelCaptchaSkia != null && fantnelCaptchaSkiaSrc == src) return fantnelCaptchaSkia;
        if (fantnelCaptchaSkia != null) {
            fantnelCaptchaSkia.close();
            fantnelCaptchaSkia = null;
        }
        try {
            fantnelCaptchaSkia = Image.makeFromEncoded(src);
            fantnelCaptchaSkiaSrc = src;
            return fantnelCaptchaSkia;
        } catch (Exception e) {
            Eastern.logger.warn("[Store] fantnel captcha decode failed: {}", e.getMessage());
            return null;
        }
    }

    /** Fantnel 登录验证码行：图片 140x44（点击刷新）+ 输入框。 */
    private float drawFantnelCaptchaRow(Canvas canvas, float x, float y, double dmx, double dmy,
                                        Font fieldF, Font labelF) {
        float rowH = 44f;
        float imgW = 140f;

        SkiaRenderer.drawRRect(canvas, x, y, imgW, rowH, 10f, GRAY_850);
        try (Paint border = new Paint()) {
            border.setAntiAlias(true);
            border.setColor(GRAY_700);
            border.setMode(io.github.humbleui.skija.PaintMode.STROKE);
            border.setStrokeWidth(1f);
            canvas.drawRRect(RRect.makeXYWH(x, y, imgW, rowH, 10f), border);
        }
        if (fantnelCaptchaLoading) {
            if (labelF != null) {
                String t = "加载中...";
                float tw = SkiaRenderer.getStringWidth(t, labelF);
                float cap = labelF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, t, x + imgW / 2f - tw / 2f,
                        y + rowH / 2f + cap / 2f, labelF, WHITE_50);
            }
        } else {
            Image img = fantnelCaptchaImage();
            if (img != null) {
                float scale = Math.min(imgW / img.getWidth(), rowH / img.getHeight());
                float dw = img.getWidth() * scale, dh = img.getHeight() * scale;
                try (Paint p = new Paint()) {
                    p.setAntiAlias(true);
                    canvas.drawImageRect(img,
                            Rect.makeWH(img.getWidth(), img.getHeight()),
                            Rect.makeXYWH(x + (imgW - dw) / 2f, y + (rowH - dh) / 2f, dw, dh),
                            SamplingMode.LINEAR, p, true);
                }
            } else if (labelF != null) {
                float cap = labelF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, "点击获取", x + 12f,
                        y + rowH / 2f + cap / 2f, labelF, WHITE_50);
            }
        }
        if (!fantnelCaptchaLoading) {
            hits.add(new HitZone(Rect.makeXYWH(x, y, imgW, rowH), HIT_CAPTCHA_REFRESH, 0));
        }

        // 验证码输入框
        drawField(canvas, captchaField, 4, x + imgW + 12f, y, 368f, rowH, dmx, dmy, fieldF);
        return y + rowH + 12f;
    }

    private boolean hover2(float x, float y, float w, float h, double dmx, double dmy) {
        return dmx >= x && dmx <= x + w && dmy >= y && dmy <= y + h;
    }

    /** 画一个输入框，返回下一个 y */
    private float drawField(Canvas canvas, TextField field, int index, float x, float y,
                            float w, float h, double dmx, double dmy, Font font) {
        boolean focused = focusedField == index;
        boolean hover = hover2(x, y, w, h, dmx, dmy);

        SkiaRenderer.drawRRect(canvas, x, y, w, h, 10f, GRAY_850);
        try (Paint border = new Paint()) {
            border.setAntiAlias(true);
            border.setColor(focused ? PRIMARY : GRAY_700);
            border.setMode(io.github.humbleui.skija.PaintMode.STROKE);
            border.setStrokeWidth(1f);
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, 10f), border);
        }

        if (font != null) {
            float cap = font.getMetrics().getCapHeight();
            String text = field.display();
            if (text.isEmpty()) {
                SkiaRenderer.drawString(canvas, field.placeholder, x + 16f, y + h / 2f + cap / 2f,
                        font, WHITE_50);
            } else {
                // 截断显示尾部
                String shown = text;
                while (shown.length() > 1 && SkiaRenderer.getStringWidth(shown, font) > w - 60f) {
                    shown = shown.substring(1);
                }
                SkiaRenderer.drawString(canvas, shown, x + 16f, y + h / 2f + cap / 2f, font, WHITE);
                if (focused) {
                    // 简化光标：末尾画竖线
                    float tw = SkiaRenderer.getStringWidth(shown, font);
                    SkiaRenderer.drawRect(canvas, x + 18f + tw, y + 10f, 1.5f, h - 20f, WHITE_80);
                }
            }
        }
        hits.add(new HitZone(Rect.makeXYWH(x, y, w, h), HIT_FIELD, index));
        return y + h + 12f;
    }

    /* ===== 内置登录验证码行（图片 + 输入框 + 换一张） ===== */

    /** 解码验证码图片（字节变化时重新解码；仅渲染线程调用） */
    private Image captchaImage() {
        byte[] src = captchaImage;
        if (src == null || src.length == 0) return null;
        if (captchaSkiaImg != null && captchaSkiaSrc == src) return captchaSkiaImg;
        if (captchaSkiaImg != null) {
            captchaSkiaImg.close();
            captchaSkiaImg = null;
        }
        try {
            captchaSkiaImg = Image.makeFromEncoded(src);
            captchaSkiaSrc = src;
            return captchaSkiaImg;
        } catch (Exception e) {
            Eastern.logger.warn("[Store] captcha decode failed: {}", e.getMessage());
            return null;
        }
    }

    /** 验证码行：图片 140x44 + 输入框 + 换一张按钮，返回下一个 y */
    private float drawCaptchaRow(Canvas canvas, float x, float y, double dmx, double dmy,
                                 Font fieldF, Font labelF) {
        float rowH = 44f;
        float imgW = 140f;

        // 1. 验证码图片框
        SkiaRenderer.drawRRect(canvas, x, y, imgW, rowH, 10f, GRAY_850);
        try (Paint border = new Paint()) {
            border.setAntiAlias(true);
            border.setColor(GRAY_700);
            border.setMode(io.github.humbleui.skija.PaintMode.STROKE);
            border.setStrokeWidth(1f);
            canvas.drawRRect(RRect.makeXYWH(x, y, imgW, rowH, 10f), border);
        }
        if (captchaLoading) {
            if (labelF != null) {
                String t = "加载中...";
                float tw = SkiaRenderer.getStringWidth(t, labelF);
                float cap = labelF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, t, x + imgW / 2f - tw / 2f,
                        y + rowH / 2f + cap / 2f, labelF, WHITE_50);
            }
        } else if (captchaError != null && !captchaError.isEmpty()) {
            if (labelF != null) {
                float cap = labelF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, captchaError, x + 12f,
                        y + rowH / 2f + cap / 2f, labelF, RED);
            }
        } else {
            Image img = captchaImage();
            if (img != null) {
                float scale = Math.min(imgW / img.getWidth(), rowH / img.getHeight());
                float dw = img.getWidth() * scale, dh = img.getHeight() * scale;
                try (Paint p = new Paint()) {
                    p.setAntiAlias(true);
                    canvas.drawImageRect(img,
                            Rect.makeWH(img.getWidth(), img.getHeight()),
                            Rect.makeXYWH(x + (imgW - dw) / 2f, y + (rowH - dh) / 2f, dw, dh),
                            SamplingMode.LINEAR, p, true);
                }
            } else if (labelF != null) {
                float cap = labelF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, "点 ↻ 获取", x + 12f,
                        y + rowH / 2f + cap / 2f, labelF, WHITE_50);
            }
        }

        // 2. 验证码输入框
        drawField(canvas, captchaField, 2, x + imgW + 12f, y, 316f, rowH, dmx, dmy, fieldF);

        // 3. 换一张按钮
        float rbX = x + imgW + 12f + 316f + 12f;
        float rbW = 40f;
        boolean rbHover = hover2(rbX, y, rbW, rowH, dmx, dmy);
        SkiaRenderer.drawRRect(canvas, rbX, y, rbW, rowH, 10f,
                captchaLoading ? GRAY_700 : (rbHover ? GRAY_500 : GRAY_600));
        Font iconF = SkiaFontManager.getIcon(16f);
        if (iconF != null) {
            float cap = iconF.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, "\ue5d5", rbX + rbW / 2f - 8f,
                    y + rowH / 2f + cap / 2f, iconF, WHITE_80);
        }
        if (!captchaLoading) {
            hits.add(new HitZone(Rect.makeXYWH(rbX, y, rbW, rowH), HIT_CAPTCHA_REFRESH, 0));
        }

        return y + rowH + 12f;
    }

    /* ===== 网易服务器页 ===== */

    private void drawServersPage(Canvas canvas, double dmx, double dmy, long now) {
        Font titleF = SkiaFontManager.getMedium(20f);
        Font nameF = SkiaFontManager.getMedium(15f);
        Font metaF = SkiaFontManager.getRegular(12f);
        Font btnF = SkiaFontManager.getMedium(13f);

        float contentX = SPLIT_X + PAD;
        float contentY = HEADER_H + PAD;

        boolean fantnel = com.eastern.netease.FantnelService.isRunning();

        if (!fantnel && !com.eastern.netease.NeteaseSession.isLoggedIn()) {
            if (titleF != null) {
                String t = "尚未登录";
                float tw = SkiaRenderer.getStringWidth(t, titleF);
                SkiaRenderer.drawString(canvas, t, contentX + CONTENT_W / 2f - tw / 2f,
                        contentY + 200f, titleF, WHITE_80);
                String t2 = "请到「网易账号」页用内置登录（4399 账号密码）";
                float tw2 = SkiaRenderer.getStringWidth(t2, metaF);
                float cap2 = metaF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, t2, contentX + CONTENT_W / 2f - tw2 / 2f,
                        contentY + 240f, metaF, WHITE_50);
            }
            return;
        }

        // 顶行：标题 + 刷新按钮
        if (titleF != null) {
            String title = fantnel
                    ? "网易服务器（Fantnel · " + fantnelServers.size() + "）"
                    : "网易服务器（" + servers.size() + "）";
            SkiaRenderer.drawString(canvas, title, contentX, contentY + 24f, titleF, WHITE);
        }
        boolean busy = fantnel ? fantnelServersBusy : serversBusy;
        float refreshW = 96f, refreshH = 34f;
        float rx = contentX + CONTENT_W - PAD - refreshW, ry = contentY;
        boolean rHover = hover2(rx, ry, refreshW, refreshH, dmx, dmy);
        SkiaRenderer.drawRRect(canvas, rx, ry, refreshW, refreshH, 10f,
                busy ? GRAY_600 : (rHover ? 0xFF2E7BFF : PRIMARY));
        if (btnF != null) {
            float cap = btnF.getMetrics().getCapHeight();
            String label = busy ? "加载中" : "刷新";
            float lw = SkiaRenderer.getStringWidth(label, btnF);
            SkiaRenderer.drawString(canvas, label, rx + refreshW / 2f - lw / 2f,
                    ry + refreshH / 2f + cap / 2f, btnF, WHITE);
        }
        if (!busy) {
            hits.add(new HitZone(Rect.makeXYWH(rx, ry, refreshW, refreshH), HIT_SERVERS_REFRESH, 0));
        }

        // 错误
        String error = fantnel ? fantnelServersError : serversError;
        if (error != null && !error.isEmpty() && metaF != null) {
            SkiaRenderer.drawString(canvas, error, contentX, contentY + 64f, metaF, RED);
        }

        // 列表行
        int count = fantnel ? fantnelServers.size() : servers.size();
        float listY = contentY + 56f - scroll;
        float rowH = 64f, rowGap = 10f;
        for (int i = 0; i < count; i++) {
            String displayName = fantnel ? fantnelServers.get(i).displayName() : servers.get(i).displayName();
            String online = fantnel ? fantnelServers.get(i).online() : servers.get(i).online();
            String version = fantnel ? fantnelServers.get(i).version : servers.get(i).version;

            float y = listY + i * (rowH + rowGap);
            if (y + rowH < HEADER_H || y > HEADER_H + CONTENT_H) continue;

            boolean hover = hover2(contentX, y, CONTENT_W - PAD * 2, rowH, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, contentX, y, CONTENT_W - PAD * 2, rowH, 12f,
                    hover ? GRAY_400 : GRAY_900);
            try (Paint border = new Paint()) {
                border.setAntiAlias(true);
                border.setColor(GRAY_700);
                border.setMode(io.github.humbleui.skija.PaintMode.STROKE);
                border.setStrokeWidth(1f);
                canvas.drawRRect(RRect.makeXYWH(contentX, y, CONTENT_W - PAD * 2, rowH, 12f), border);
            }

            if (nameF != null) {
                float cap = nameF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, displayName, contentX + 20f, y + 26f, nameF, WHITE);
            }
            if (metaF != null) {
                String meta = "在线: " + online
                        + (version != null && !version.isEmpty() ? "  ·  " + version : "");
                SkiaRenderer.drawString(canvas, meta, contentX + 20f, y + 48f, metaF, WHITE_60);
            }

            // 进入按钮
            float cpW = 120f, cpH = 32f;
            float cx = contentX + CONTENT_W - PAD * 2 - cpW - 16f, cy = y + (rowH - cpH) / 2f;
            boolean cpHover = hover2(cx, cy, cpW, cpH, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, cx, cy, cpW, cpH, 8f, cpHover ? 0xFF2E7BFF : PRIMARY);
            if (btnF != null) {
                float cap = btnF.getMetrics().getCapHeight();
                String label = "进入服务器";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                SkiaRenderer.drawString(canvas, label, cx + cpW / 2f - lw / 2f,
                        cy + cpH / 2f + cap / 2f, btnF, WHITE);
            }
            hits.add(new HitZone(Rect.makeXYWH(cx, cy, cpW, cpH), HIT_SERVER, i));
        }

        // 活跃代理状态条（本地模式）
        var active = com.eastern.netease.JoinGameFlow.activeProxy();
        if (active != null && metaF != null) {
            float cap = metaF.getMetrics().getCapHeight();
            String info = "● 本地代理运行中: 127.0.0.1:" + active.getConfig().getLocalPort()
                    + "（" + active.getConfig().getServerName() + " / " + active.getConfig().getNickName() + "）";
            float tw = SkiaRenderer.getStringWidth(info, metaF);
            SkiaRenderer.drawRRect(canvas, SPLIT_X + CONTENT_W / 2f - tw / 2f - 16f,
                    HEADER_H + CONTENT_H - 92f, tw + 32f, 28f, 10f, 0x332ECC71);
            SkiaRenderer.drawString(canvas, info, SPLIT_X + CONTENT_W / 2f - tw / 2f,
                    HEADER_H + CONTENT_H - 92f + 14f + cap / 2f, metaF, WHITE);

            // 断开按钮
            float dw = 88f, dh = 28f;
            float dx = SPLIT_X + CONTENT_W - PAD - dw, dy = HEADER_H + CONTENT_H - 92f;
            boolean dHover = hover2(dx, dy, dw, dh, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, dx, dy, dw, dh, 8f, dHover ? 0xFFC0392B : RED);
            String dl = "断开";
            float dlw = SkiaRenderer.getStringWidth(dl, metaF);
            SkiaRenderer.drawString(canvas, dl, dx + dw / 2f - dlw / 2f,
                    dy + dh / 2f + cap / 2f, metaF, WHITE);
            hits.add(new HitZone(Rect.makeXYWH(dx, dy, dw, dh), HIT_LOGOUT, 1));
        }

        // 活跃代理状态条（Fantnel 模式）
        var fproxy = fantnelLastProxy;
        if (fantnel && fproxy != null && metaF != null) {
            float cap = metaF.getMetrics().getCapHeight();
            String info = "● Fantnel 代理运行中: " + fproxy.local_address + ":" + fproxy.local_port
                    + "（" + fproxy.server_name + " / " + fproxy.nick_name + "）";
            float tw = SkiaRenderer.getStringWidth(info, metaF);
            SkiaRenderer.drawRRect(canvas, SPLIT_X + CONTENT_W / 2f - tw / 2f - 16f,
                    HEADER_H + CONTENT_H - 92f, tw + 32f, 28f, 10f, 0x332ECC71);
            SkiaRenderer.drawString(canvas, info, SPLIT_X + CONTENT_W / 2f - tw / 2f,
                    HEADER_H + CONTENT_H - 92f + 14f + cap / 2f, metaF, WHITE);

            // 关闭代理按钮
            float dw = 88f, dh = 28f;
            float dx = SPLIT_X + CONTENT_W - PAD - dw, dy = HEADER_H + CONTENT_H - 92f;
            boolean dHover = hover2(dx, dy, dw, dh, dmx, dmy);
            SkiaRenderer.drawRRect(canvas, dx, dy, dw, dh, 8f, dHover ? 0xFFC0392B : RED);
            String dl = "关闭代理";
            float dlw = SkiaRenderer.getStringWidth(dl, metaF);
            SkiaRenderer.drawString(canvas, dl, dx + dw / 2f - dlw / 2f,
                    dy + dh / 2f + cap / 2f, metaF, WHITE);
            hits.add(new HitZone(Rect.makeXYWH(dx, dy, dw, dh), HIT_FANTNEL_PROXY_CLOSE, 0));
        }

        // 操作提示
        if (!copiedNotice.isEmpty() && System.currentTimeMillis() - copiedAt < 5000L && metaF != null) {
            float cap = metaF.getMetrics().getCapHeight();
            float tw = SkiaRenderer.getStringWidth(copiedNotice, metaF);
            SkiaRenderer.drawRRect(canvas, SPLIT_X + CONTENT_W / 2f - tw / 2f - 16f,
                    HEADER_H + CONTENT_H - 56f, tw + 32f, 32f, 10f, GREEN);
            SkiaRenderer.drawString(canvas, copiedNotice, SPLIT_X + CONTENT_W / 2f - tw / 2f,
                    HEADER_H + CONTENT_H - 56f + 16f + cap / 2f, metaF, WHITE);
        }
    }

    private void drawLoading(Canvas canvas) {
        Font f = SkiaFontManager.getMedium(16f);
        if (f == null) return;
        float cap = f.getMetrics().getCapHeight();

        // 转圈
        float cx = SPLIT_X + CONTENT_W / 2f;
        float cy = HEADER_H + CONTENT_H / 2f - 20f;
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(PRIMARY);
            paint.setStrokeWidth(3f);
            paint.setMode(io.github.humbleui.skija.PaintMode.STROKE);
            float r = 18f;
            double a0 = Math.toRadians(spinnerAngle);
            double a1 = a0 + Math.PI * 1.3;
            float x0 = (float) (cx + r * Math.cos(a0)), y0 = (float) (cy + r * Math.sin(a0));
            float x1 = (float) (cx + r * Math.cos(a1)), y1 = (float) (cy + r * Math.sin(a1));
            canvas.drawLine(x0, y0, x1, y1, paint);
        }

        String text = "正在连接商店...";
        float tw = SkiaRenderer.getStringWidth(text, f);
        SkiaRenderer.drawString(canvas, text, cx - tw / 2f, cy + 50f + cap / 2f, f, WHITE_80);
    }

    private void drawError(Canvas canvas, double dmx, double dmy) {
        Font titleF = SkiaFontManager.getMedium(20f);
        Font msgF = SkiaFontManager.getRegular(14f);
        Font btnF = SkiaFontManager.getMedium(14f);
        float cx = SPLIT_X + CONTENT_W / 2f;

        if (titleF != null) {
            String t = "无法连接到商店服务器";
            float tw = SkiaRenderer.getStringWidth(t, titleF);
            float cap = titleF.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, t, cx - tw / 2f, HEADER_H + 300f, titleF, RED);
        }
        if (msgF != null) {
            float cap = msgF.getMetrics().getCapHeight();
            String m = errorMessage;
            float tw = SkiaRenderer.getStringWidth(m, msgF);
            SkiaRenderer.drawString(canvas, m, cx - tw / 2f, HEADER_H + 336f + cap / 2f, msgF, WHITE_60);

            // 重试按钮
            float bw = 160f, bh = 40f;
            float bx = cx - bw / 2f, by = HEADER_H + 380f;
            boolean hover = dmx >= bx && dmx <= bx + bw && dmy >= by && dmy <= by + bh;
            SkiaRenderer.drawRRect(canvas, bx, by, bw, bh, 10f, hover ? PRIMARY : GRAY_500);
            String rt = "重试";
            float rw = SkiaRenderer.getStringWidth(rt, btnF);
            float rcap = btnF.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, rt, cx - rw / 2f, by + bh / 2f + rcap / 2f, btnF, WHITE);
            hits.add(new HitZone(Rect.makeXYWH(bx, by, bw, bh), HIT_REFRESH, 0));
        }
    }

    private void drawCardGrid(Canvas canvas, double dmx, double dmy, long now) {
        List<StoreBundle> list = filtered();

        Font nameF = SkiaFontManager.getMedium(16f);
        Font metaF = SkiaFontManager.getRegular(12f);
        Font descF = SkiaFontManager.getRegular(12f);
        Font btnF = SkiaFontManager.getMedium(13f);
        Font badgeF = SkiaFontManager.getMedium(10f);
        Font iconF = SkiaFontManager.getIcon(22f);

        float contentBottom = HEADER_H + CONTENT_H - PAD;

        for (int i = 0; i < list.size(); i++) {
            StoreBundle b = list.get(i);
            int col = i % 2;
            int row = i / 2;
            float x = SPLIT_X + PAD + col * CARD_STEP_X;
            float y = HEADER_H + PAD + row * CARD_STEP_Y - scroll;

            // 裁剪可见区
            if (y + CARD_H < HEADER_H || y > contentBottom) continue;

            boolean hover = dmx >= x && dmx <= x + CARD_W && dmy >= y && dmy <= y + CARD_H;
            SkiaRenderer.drawRRect(canvas, x, y, CARD_W, CARD_H, 12f, hover ? GRAY_400 : GRAY_900);
            try (Paint outline = new Paint()) {
                outline.setAntiAlias(true);
                outline.setColor(GRAY_700);
                outline.setMode(io.github.humbleui.skija.PaintMode.STROKE);
                outline.setStrokeWidth(1f);
                canvas.drawRRect(RRect.makeXYWH(x, y, CARD_W, CARD_H, 12f), outline);
            }

            CardState state = cardStates.computeIfAbsent(b.getId(), k -> new CardState());
            // done 状态 2.5 秒后回落
            if ("done".equals(state.status) && now - state.doneAt > 2500L) {
                state.status = "";
            }

            float innerX = x + 20f;

            // 图标区：类型徽章底 + 图标
            float iconBox = 56f;
            float iconY = y + 20f;
            int badgeColor = b.isResource() ? 0x33E67E22 : 0x331967FF;
            SkiaRenderer.drawRRect(canvas, innerX, iconY, iconBox, iconBox, 12f, badgeColor);
            if (iconF != null) {
                String icon = b.isResource() ? Icon.PALETTE : Icon.DASHBOARD;
                float cap = iconF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, icon,
                        innerX + iconBox / 2f - 11f, iconY + iconBox / 2f + cap / 2f, iconF, WHITE_80);
            }

            // 名称 + 版本
            float textX = innerX + iconBox + 16f;
            float nameBase = y + 20f + (nameF != null ? nameF.getMetrics().getCapHeight() : 12f);
            if (nameF != null) {
                SkiaRenderer.drawString(canvas, b.getName(), textX, nameBase, nameF, WHITE);
                String ver = "v" + b.getVersion() + "  ·  " + b.getAuthor();
                float vw = SkiaRenderer.getStringWidth(ver, metaF);
                if (metaF != null) {
                    SkiaRenderer.drawString(canvas, ver,
                            textX + SkiaRenderer.getStringWidth(b.getName(), nameF) + 10f,
                            nameBase - (nameF.getMetrics().getCapHeight() - metaF.getMetrics().getCapHeight()), metaF, WHITE_60);
                }
            }

            // 描述两行截断
            if (descF != null) {
                String desc = b.getDescription() == null ? "" : b.getDescription();
                float descY = nameBase + 22f;
                drawTwoLineClipped(canvas, desc, textX, descY, CARD_W - (textX - x) - 120f, descF, WHITE_60);
            }

            // 下载量
            if (metaF != null) {
                float cap = metaF.getMetrics().getCapHeight();
                String dl = "↓ " + formatCount(b.getDownloads());
                SkiaRenderer.drawString(canvas, dl, innerX, y + CARD_H - 20f + cap / 2f - 6f, metaF, WHITE_50);
            }

            // 安装按钮 / 进度条
            float btnW = 104f, btnH = 36f;
            float btnX = x + CARD_W - btnW - 20f;
            float btnY = y + CARD_H - btnH - 18f;

            String status = state.status;
            if ("".equals(status)) {
                boolean installed = BundleManager.isInstalled(b);
                boolean btnHover = dmx >= btnX && dmx <= btnX + btnW && dmy >= btnY && dmy <= btnY + btnH;
                int btnColor = installed ? GRAY_600 : (btnHover ? 0xFF2E7BFF : PRIMARY);
                SkiaRenderer.drawRRect(canvas, btnX, btnY, btnW, btnH, 10f, btnColor);
                String label = installed ? "重装" : "安装";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                float lcap = btnF != null ? btnF.getMetrics().getCapHeight() : 10f;
                SkiaRenderer.drawString(canvas, label, btnX + btnW / 2f - lw / 2f,
                        btnY + btnH / 2f + lcap / 2f, btnF, WHITE);
                hits.add(new HitZone(Rect.makeXYWH(btnX, btnY, btnW, btnH), HIT_INSTALL, i));
            } else if ("downloading".equals(status) || "installing".equals(status)) {
                // 进度条
                float barW = btnW, barH = 8f;
                float barY = btnY + btnH / 2f - barH / 2f;
                SkiaRenderer.drawRRect(canvas, btnX, barY, barW, barH, 4f, GRAY_600);
                float pw = "downloading".equals(status)
                        ? Math.max(6f, barW * Math.min(1f, state.progress))
                        : barW;
                SkiaRenderer.drawRRect(canvas, btnX, barY, pw, barH, 4f, PRIMARY);
                String label = "installing".equals(status) ? "安装中" : String.format(Locale.CHINA, "%d%%",
                        (int) (state.progress * 100));
                float lw = SkiaRenderer.getStringWidth(label, metaF);
                float lcap = metaF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, label, btnX + barW / 2f - lw / 2f,
                        btnY - 6f + lcap / 2f, metaF, WHITE_60);
            } else if ("done".equals(status)) {
                SkiaRenderer.drawRRect(canvas, btnX, btnY, btnW, btnH, 10f, GREEN);
                String label = "已安装";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                float lcap = btnF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, label, btnX + btnW / 2f - lw / 2f,
                        btnY + btnH / 2f + lcap / 2f, btnF, WHITE);
            } else if ("error".equals(status)) {
                SkiaRenderer.drawRRect(canvas, btnX, btnY, btnW, btnH, 10f, RED);
                String label = "失败·重试";
                float lw = SkiaRenderer.getStringWidth(label, btnF);
                float lcap = btnF.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, label, btnX + btnW / 2f - lw / 2f,
                        btnY + btnH / 2f + lcap / 2f, btnF, WHITE);
                hits.add(new HitZone(Rect.makeXYWH(btnX, btnY, btnW, btnH), HIT_INSTALL, i));
            }
        }

        // 滚动条
        float maxScroll = Math.max(0f, ((list.size() + 1) / 2) * CARD_STEP_Y - CONTENT_H + PAD * 2);
        if (maxScroll > 0f) {
            float barH = Math.max(40f, CONTENT_H * CONTENT_H / (CONTENT_H + maxScroll));
            float barY = HEADER_H + (CONTENT_H - barH) * (scroll / maxScroll);
            SkiaRenderer.drawRRect(canvas, SPLIT_X + CONTENT_W - 6f, barY, 4f, barH, 2f, GRAY_400);
        }
    }

    /** 两行截断文本 */
    private void drawTwoLineClipped(Canvas canvas, String text, float x, float y, float maxW,
                                    Font font, int color) {
        if (font == null || text == null || text.isEmpty()) return;
        float cap = font.getMetrics().getCapHeight();

        String remaining = text;
        for (int line = 0; line < 2; line++) {
            if (remaining.isEmpty()) return;
            String fitted = fitText(remaining, maxW, font);
            boolean clippedLine = !fitted.equals(remaining);

            if (line == 1 && clippedLine && fitted.length() > 1) {
                fitted = fitted.substring(0, fitted.length() - 1) + "…";
            }
            SkiaRenderer.drawString(canvas, fitted, x, y + line * 18f + cap, font, color);
            remaining = remaining.substring(fitted.length());
        }
    }

    private String fitText(String text, float maxW, Font font) {
        if (SkiaRenderer.getStringWidth(text, font) <= maxW) return text;
        int lo = 0, hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (SkiaRenderer.getStringWidth(text.substring(0, mid), font) <= maxW) lo = mid;
            else hi = mid - 1;
        }
        return text.substring(0, lo);
    }

    private static String formatCount(long n) {
        if (n >= 10000) return String.format(Locale.CHINA, "%.1fw", n / 10000f);
        if (n >= 1000) return String.format(Locale.CHINA, "%.1fk", n / 1000f);
        return String.valueOf(n);
    }

    /* ===== 事件 ===== */

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        if (click.button() != 0) return super.mouseClicked(click, bl);

        double dmx = toDesignX(click.x());
        double dmy = toDesignY(click.y());

        // 后注册的先命中（弹层在上）
        for (int i = hits.size() - 1; i >= 0; i--) {
            HitZone zone = hits.get(i);
            if (!zone.contains(dmx, dmy)) continue;

            switch (zone.kind()) {
                case HIT_CLOSE -> {
                    close();
                    return true;
                }
                case HIT_REFRESH -> {
                    refresh(true);
                    return true;
                }
                case HIT_CATEGORY -> {
                    selectedCategory = zone.index();
                    scrollTarget = 0f;
                    scroll = 0f;
                    return true;
                }
                case HIT_INSTALL -> {
                    List<StoreBundle> list = filtered();
                    if (zone.index() < list.size()) {
                        startInstall(list.get(zone.index()));
                    }
                    return true;
                }
                case HIT_NAV -> {
                    if (navPage != zone.index()) {
                        navPage = zone.index();
                        scrollTarget = 0f;
                        scroll = 0f;
                        focusedField = -1;
                        boolean fantnel = com.eastern.netease.FantnelService.isRunning();
                        if (navPage == PAGE_SERVERS) {
                            if (fantnel && fantnelServers.isEmpty()) {
                                refreshFantnelServers();
                            } else if (!fantnel && servers.isEmpty()
                                    && com.eastern.netease.NeteaseSession.isLoggedIn()) {
                                refreshServers();
                            }
                        }
                        if (navPage == PAGE_ACCOUNT && !fantnel
                                && !com.eastern.netease.NeteaseSession.isLoggedIn()
                                && captchaId == null && !captchaLoading) {
                            fetchCaptcha();
                        }
                    }
                    return true;
                }
                case HIT_FIELD -> {
                    focusedField = zone.index();
                    return true;
                }
                case HIT_LOGIN -> {
                    doLogin();
                    return true;
                }
                case HIT_IMPORT -> {
                    doImport();
                    return true;
                }
                case HIT_LOGOUT -> {
                    if (zone.index() == 1) {
                        // 断开网易代理
                        com.eastern.netease.JoinGameFlow.disconnect();
                        copiedNotice = "已断开代理";
                        copiedAt = System.currentTimeMillis();
                    } else {
                        com.eastern.netease.JoinGameFlow.disconnect();
                        com.eastern.netease.NeteaseSession.logout();
                        servers.clear();
                        loginStatus = "";
                    }
                    return true;
                }
                case HIT_SERVERS_REFRESH -> {
                    if (com.eastern.netease.FantnelService.isRunning()) {
                        refreshFantnelServers();
                    } else {
                        refreshServers();
                    }
                    return true;
                }
                case HIT_CAPTCHA_REFRESH -> {
                    if (fantnelPendingLoginId != null) {
                        fetchFantnelCaptcha();
                    } else {
                        fetchCaptcha();
                    }
                    return true;
                }
                case HIT_SERVER -> {
                    if (com.eastern.netease.FantnelService.isRunning()) {
                        if (zone.index() < fantnelServers.size()) {
                            joinServerFantnel(zone.index());
                        }
                    } else if (zone.index() < servers.size()) {
                        joinServer(zone.index());
                    }
                    return true;
                }
                case HIT_FANTNEL_DETECT -> {
                    detectFantnel();
                    return true;
                }
                case HIT_FANTNEL_LOGIN -> {
                    startFantnelLogin(zone.index());
                    return true;
                }
                case HIT_FANTNEL_ADD -> {
                    addFantnelAccount();
                    return true;
                }
                case HIT_FANTNEL_CONFIRM -> {
                    confirmFantnelLogin();
                    return true;
                }
                case HIT_FANTNEL_CANCEL -> {
                    fantnelPendingLoginId = null;
                    fantnelCaptchaImg = null;
                    fantnelCaptchaOcr = "";
                    captchaField.text = "";
                    fantnelStatus = "";
                    return true;
                }
                case HIT_FANTNEL_PROXY_CLOSE -> {
                    var proxy = fantnelLastProxy;
                    if (proxy != null) {
                        com.eastern.netease.FantnelService.closeProxy(proxy.id)
                                .thenAccept(v -> {
                                    fantnelLastProxy = null;
                                    copiedNotice = "已关闭 Fantnel 代理";
                                    copiedAt = System.currentTimeMillis();
                                })
                                .exceptionally(e -> {
                                    copiedNotice = "关闭失败: " + unwrapMessage(e);
                                    copiedAt = System.currentTimeMillis();
                                    return null;
                                });
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(click, bl);
    }

    private void startInstall(StoreBundle bundle) {
        CardState state = cardStates.computeIfAbsent(bundle.getId(), k -> new CardState());
        if ("downloading".equals(state.status) || "installing".equals(state.status)) return;

        state.status = "downloading";
        state.progress = 0f;
        state.message = "";

        BundleManager.install(bundle,
                        progress -> {
                            state.progress = progress;
                            if (progress >= 1f) state.status = "installing";
                        },
                        statusText -> state.message = statusText == null ? "" : statusText)
                .thenAccept(ok -> {
                    state.status = "done";
                    state.doneAt = System.currentTimeMillis();
                    state.progress = 1f;
                })
                .exceptionally(e -> {
                    state.status = "error";
                    state.message = e.getMessage() == null ? "安装失败" : e.getMessage();
                    Eastern.logger.warn("Bundle install failed: {}", state.message);
                    return null;
                });
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        float maxScroll;
        if (navPage == PAGE_SERVERS) {
            int count = com.eastern.netease.FantnelService.isRunning() ? fantnelServers.size() : servers.size();
            maxScroll = Math.max(0f, count * 74f - CONTENT_H + PAD * 4);
        } else {
            List<StoreBundle> list = filtered();
            maxScroll = Math.max(0f, ((list.size() + 1) / 2) * CARD_STEP_Y - CONTENT_H + PAD * 2);
        }
        scrollTarget = Math.max(0f, Math.min(maxScroll, scrollTarget - (float) verticalAmount * 60f));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (focusedField >= 0) {
                focusedField = -1;
                return true;
            }
            close();
            return true;
        }
        // 输入框编辑
        if (focusedField >= 0) {
            TextField field = fieldOf(focusedField);
            if (input.key() == GLFW.GLFW_KEY_BACKSPACE && !field.text.isEmpty()) {
                field.text = field.text.substring(0, field.text.length() - 1);
                return true;
            }
            if (input.hasCtrl() && input.key() == GLFW.GLFW_KEY_V) {
                String clipboard = mc.keyboard.getClipboard();
                if (clipboard != null) {
                    String clean = clipboard.replaceAll("[\\p{Cntrl}§\r\n]", "");
                    if (field.text.length() + clean.length() <= 512) {
                        field.text += clean;
                    }
                }
                return true;
            }
            if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
                // 验证码框内回车 = 直接登录
                if (focusedField == 2 && navPage == PAGE_ACCOUNT) {
                    focusedField = -1;
                    if (fantnelPendingLoginId != null) {
                        confirmFantnelLogin();
                    } else if (!com.eastern.netease.NeteaseSession.isLoggedIn() && !loginBusy) {
                        doLogin();
                    }
                } else {
                    focusedField = -1;
                }
                return true;
            }
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input) {
        if (focusedField >= 0 && input.isValidChar()) {
            TextField field = fieldOf(focusedField);
            int codepoint = input.codepoint();
            if (!Character.isISOControl(codepoint) && codepoint != 167
                    && field.text.length() < 512) {
                field.text += input.asString();
            }
            return true;
        }
        return super.charTyped(input);
    }

    private TextField fieldOf(int index) {
        return switch (index) {
            case 0 -> userField;
            case 1 -> passField;
            case 2 -> captchaField;
            default -> userField;
        };
    }

    /* ===== 登录/导入/进服 ===== */

    /** 内置 4399 登录（NeteaseSession.login4399 = Fantnel N4399 链路 1:1，无需外部程序）。 */
    private void doLogin() {
        if (loginBusy) return;
        if (userField.text.isEmpty() || passField.text.isEmpty()) {
            loginStatus = "请输入账号和密码";
            return;
        }
        if (captchaId == null || captchaImage == null) {
            loginStatus = "验证码未加载，正在重新获取...";
            fetchCaptcha();
            return;
        }
        if (captchaField.text.isEmpty()) {
            loginStatus = "请输入图片中的验证码";
            return;
        }
        loginBusy = true;
        loginStatus = "登录中...";
        final String cid = captchaId;
        com.eastern.netease.NeteaseSession.login4399(
                        userField.text, passField.text, cid, captchaField.text.trim())
                .thenAccept(st -> {
                    loginBusy = false;
                    loginStatus = "✓ 登录成功: " + (st.username == null || st.username.isEmpty()
                            ? st.userId : st.username);
                    // 清理验证码
                    captchaId = null;
                    captchaImage = null;
                    captchaField.text = "";
                    refreshServers();
                })
                .exceptionally(e -> {
                    loginBusy = false;
                    loginStatus = "✗ " + unwrapMessage(e);
                    // 验证码已被消费（无论对错），换新图重输
                    captchaField.text = "";
                    fetchCaptcha();
                    return null;
                });
    }

    private void doImport() {
        if (userIdField.text.isEmpty() || tokenField.text.isEmpty()) return;
        com.eastern.netease.NeteaseSession.importToken(userIdField.text, tokenField.text, "");
        loginStatus = "✓ Token 导入成功";
        refreshServers();
    }

    /** 进入网易服务器：查详情/角色/地址 → 启动本地 MITM 代理 → 自动连接（一键进服） */
    private void joinServer(int index) {
        if (index < 0 || index >= servers.size()) return;
        var server = servers.get(index);
        copiedNotice = "正在连接 " + server.displayName() + " ...";
        copiedAt = System.currentTimeMillis();

        com.eastern.netease.JoinGameFlow.join(server)
                .thenAccept(result -> mc.execute(() -> {
                    if (result.success()) {
                        copiedNotice = "✓ 正在进入 " + result.serverName()
                                + "（角色: " + result.roleName() + " · " + result.gameVersion() + "）";
                        copiedAt = System.currentTimeMillis();
                        // 一键进服：session 替换 + ConnectScreen 直连本地代理
                        com.eastern.netease.JoinGameFlow.connect(result, this);
                    } else {
                        copiedNotice = "进入失败: " + result.message();
                        copiedAt = System.currentTimeMillis();
                    }
                }))
                .exceptionally(e -> {
                    copiedNotice = "进入失败: " + unwrapMessage(e);
                    copiedAt = System.currentTimeMillis();
                    return null;
                });
    }

    private static String unwrapMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    /* ===== 坐标变换 ===== */

    private double toDesignX(double mxScaled) {
        float total = uiScale * (0.9f + 0.1f * openAnimation.getValue());
        double mx = mxScaled * (float) mc.getWindow().getScaleFactor();
        return (mx - winX) / Math.max(0.0001f, total) + WIN_W / 2f;
    }

    private double toDesignY(double myScaled) {
        float total = uiScale * (0.9f + 0.1f * openAnimation.getValue());
        double my = myScaled * (float) mc.getWindow().getScaleFactor();
        return (my - winY) / Math.max(0.0001f, total) + WIN_H / 2f;
    }
}
