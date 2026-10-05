package com.eastern.gui.mainmenu;

import com.eastern.Eastern;
import com.eastern.ui.staraingui.StarainFonts;
import com.eastern.ui.staraingui.StarainIcon;
import com.eastern.util.ColorUtils;
import com.eastern.util.MathUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.network.NetworkingBackend;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.eastern.util.UiMathUtil.easeOutCubic;

// 多人服务器界面：Starain 视觉（与主菜单同源），服务器列表 + ping + 加入/添加/直连/删除
public class EasternMultiplayerScreen extends Screen {

    private enum Mode {LIST, ADD, DIRECT}

    private final MenuBackground background = MenuBackground.shared();

    private ServerList serverList;
    // ping 回调在 IO 线程写、渲染线程读，用 COW 保证安全
    private final List<ServerInfo> servers = new CopyOnWriteArrayList<>();
    private final MultiplayerServerListPinger pinger = new MultiplayerServerListPinger();
    private final Map<String, Image> faviconCache = new HashMap<>();
    private volatile boolean loading = true;

    private Mode mode = Mode.LIST;
    private int selectedIndex = -1;
    private String searchText = "";
    private boolean searchFocused = false;

    // 表单（ADD: name+address / DIRECT: address）
    private final String[] formText = {"", ""};
    private int focusedField = -1; // 0=name, 1=address
    private static final int FIELD_NAME = 0, FIELD_ADDRESS = 1;

    private float scroll = 0f, scrollTarget = 0f;
    private float enterAnim = 0f;
    private long openTime;
    private long lastFrameTime;
    private long lastClickTime = 0L;
    private int lastClickIndex = -1;

    private boolean deleteArmed = false;
    private long deleteArmedAt = 0L;

    private final Map<Integer, Float> rowHover = new HashMap<>();
    private float backBtnHover, refreshBtnHover, searchHoverP, joinHover, addHover, directHover, deleteHover;
    private float formConfirmHover, formCancelHover;
    private float nameFieldHover, addressFieldHover;
    private float viaBtnHover;

    private final List<Hit> hits = new ArrayList<>();
    private Rect backRect, refreshRect, searchRect, joinRect, addRect, directRect, deleteRect;
    private Rect nameFieldRect, addressFieldRect, formConfirmRect, formCancelRect, viaBtnRect;

    private record Hit(Rect rect, int id, int index) {
    }

    private static final int HIT_BACK = 1, HIT_SEARCH = 2, HIT_ROW = 3,
            HIT_JOIN = 4, HIT_ADD = 5, HIT_DIRECT = 6, HIT_DELETE = 7,
            HIT_FIELD_NAME = 8, HIT_FIELD_ADDRESS = 9,
            HIT_FORM_CONFIRM = 10, HIT_FORM_CANCEL = 11, HIT_REFRESH = 12, HIT_VIA = 13;

    public EasternMultiplayerScreen() {
        super(Text.of("Eastern Multiplayer"));
    }

    @Override
    protected void init() {
        background.init();
        openTime = System.currentTimeMillis();
        lastFrameTime = openTime;

        if (serverList == null) {
            serverList = new ServerList(MinecraftClient.getInstance());
        }
        loadServers();
    }

    // 服务器加载 + ping 全部在后台线程：pinger.add 会做同步 DNS 解析（每个可能阻塞数秒），
    // 放主线程会导致整个客户端未响应（LiquidBounce 同样放 IO 线程池）
    private void loadServers() {
        loading = true;
        ServerList list = this.serverList;
        ClassLoader gameCl = EasternMultiplayerScreen.class.getClassLoader();
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            // commonPool 线程的 TCCL 不是 Knot 类加载器，
            // DNS 解析触发的 ServiceLoader（BlockList 等）会因此重复加载类导致 not a subtype → 进服报错
            Thread.currentThread().setContextClassLoader(gameCl);
            try {
                list.loadFile();
            } catch (Exception e) {
                Eastern.logger.error("[MultiplayerScreen] failed to load servers.dat", e);
            }
            List<ServerInfo> loaded = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                loaded.add(list.get(i));
            }
            servers.clear();
            servers.addAll(loaded);
            loading = false;
            pingAll();
        });
    }

    private void pingAll() {
        for (ServerInfo info : servers) {
            pingServer(info);
        }
    }

    private void pingServer(ServerInfo info) {
        try {
            pinger.add(info, () -> {
            }, () -> {
            }, NetworkingBackend.remote(true));
        } catch (Exception e) {
            Eastern.logger.warn("[MultiplayerScreen] ping failed for {}: {}", info.address, e.getMessage());
        }
    }

    // 刷新：取消旧 ping 后在后台线程重新 ping 全部（DNS 依旧不进主线程）
    private void refreshServers() {
        ClassLoader gameCl = EasternMultiplayerScreen.class.getClassLoader();
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            Thread.currentThread().setContextClassLoader(gameCl);
            try {
                pinger.cancel();
            } catch (Exception ignored) {
            }
            pingAll();
        });
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    public void renderSkia(Canvas canvas) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return;

        float w = client.getWindow().getFramebufferWidth();
        float h = client.getWindow().getFramebufferHeight();
        double mx = client.mouse.getX();
        double my = client.mouse.getY();

        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;

        pinger.tick();

        float anim = Math.min(1f, (now - openTime) / 260f);
        float ease = easeOutCubic(anim);
        float alpha = ease;
        enterAnim = anim;

        background.draw(canvas, w, h, mx, my, alpha);

        float ui = Math.max(0.65f, Math.min(1.8f, h / 1080f));
        float pw = Math.min(760f * ui, w - 64f * ui);
        float ph = Math.min(520f * ui, h - 64f * ui);
        float px = (w - pw) / 2f;
        float py = (h - ph) / 2f;

        hits.clear();

        // 入场：面板从 1.05 缩放浮现（中心缩放，配合主菜单 240ms 快速淡出形成连贯过渡）
        float panelScale = 1f + 0.05f * (1f - ease);
        canvas.save();
        canvas.translate(w / 2f, h / 2f);
        canvas.scale(panelScale, panelScale);
        canvas.translate(-w / 2f, -h / 2f);

        MenuUi.drawPanel(canvas, background, px, py, pw, ph, 16f);

        // ===== 头部 =====
        float pad = 18f * ui;
        float headerH = 56f * ui;
        float iconBtnSize = 36f * ui;
        backRect = Rect.makeXYWH(px + pad, py + (headerH - iconBtnSize) / 2f, iconBtnSize, iconBtnSize);
        backBtnHover = MathUtil.lerp(dt * 12f, backBtnHover,
                MenuUi.hit(backRect, mx, my) ? 1f : 0f);
        MenuUi.drawIconButton(canvas, background, backRect.getLeft(), backRect.getTop(), iconBtnSize,
                backBtnHover, StarainIcon.ARROW_BACK, alpha);
        hits.add(new Hit(backRect, HIT_BACK, 0));

        // 刷新按钮：重新 ping 全部服务器
        refreshRect = Rect.makeXYWH(backRect.getRight() + 8f * ui, backRect.getTop(), iconBtnSize, iconBtnSize);
        refreshBtnHover = MathUtil.lerp(dt * 12f, refreshBtnHover,
                MenuUi.hit(refreshRect, mx, my) ? 1f : 0f);
        MenuUi.drawIconButton(canvas, background, refreshRect.getLeft(), refreshRect.getTop(), iconBtnSize,
                refreshBtnHover, StarainIcon.REFRESH, alpha);
        hits.add(new Hit(refreshRect, HIT_REFRESH, 0));

        String title = mode == Mode.ADD ? "Add Server" : (mode == Mode.DIRECT ? "Direct Connect" : "Multiplayer");
        Font titleFont = MenuUi.medium(20f);
        if (titleFont != null) {
            float cap = titleFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, title,
                    refreshRect.getRight() + 16f * ui, py + headerH / 2f + cap / 2f,
                    titleFont, ColorUtils.applyAlpha(MenuUi.TEXT_PRIMARY, alpha));
        }

        viaBtnRect = Rect.makeXYWH(px + pw - pad - iconBtnSize, py + (headerH - iconBtnSize) / 2f,
                iconBtnSize, iconBtnSize);
        viaBtnHover = MathUtil.lerp(dt * 12f, viaBtnHover, MenuUi.hit(viaBtnRect, mx, my) ? 1f : 0f);
        MenuUi.drawIconButton(canvas, background, viaBtnRect.getLeft(), viaBtnRect.getTop(), iconBtnSize,
                viaBtnHover, StarainIcon.AUTO_AWESOME, alpha);
        hits.add(new Hit(viaBtnRect, HIT_VIA, 0));

        boolean formMode = mode != Mode.LIST;
        if (!formMode) {
            float searchW = 210f * ui;
            float searchH = 34f * ui;
            searchRect = Rect.makeXYWH(viaBtnRect.getLeft() - 8f * ui - searchW,
                    py + (headerH - searchH) / 2f, searchW, searchH);
            searchHoverP = MathUtil.lerp(dt * 12f, searchHoverP,
                    MenuUi.hit(searchRect, mx, my) ? 1f : 0f);
            boolean caret = (now / 500) % 2 == 0;
            MenuUi.drawTextField(canvas, searchRect.getLeft(), searchRect.getTop(), searchW, searchH,
                    searchFocused ? 1f : 0f, searchHoverP, searchText, "Search...",
                    searchFocused && caret, alpha);
            hits.add(new Hit(searchRect, HIT_SEARCH, 0));
        }

        // ===== 内容区 =====
        float listTop = py + headerH;
        float footerH = 68f * ui;
        float listBottom = py + ph - footerH;
        float listX = px + pad;
        float listW = pw - pad * 2f;

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(listX, listTop, listW, listBottom - listTop));
        if (formMode) {
            drawForm(canvas, listX, listTop, listW, listBottom - listTop, mx, my, ui, alpha, dt, now);
        } else {
            drawServerList(canvas, listX, listTop, listW, listBottom - listTop, mx, my, ui, alpha, dt);
        }
        canvas.restore();

        // ===== 底部操作栏 =====
        drawFooter(canvas, px, py + ph - footerH, pw, footerH, mx, my, ui, alpha, dt, now);

        // 状态文字
        Font statusFont = MenuUi.regular(12f);
        if (statusFont != null) {
            String status = formMode ? (mode == Mode.ADD ? "Add a new server" : "Connect directly without saving")
                    : (loading ? "Loading servers..."
                    : servers.size() + (servers.size() == 1 ? " server" : " servers"));
            float cap = statusFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, status, px + pad, py + ph - footerH + 30f * ui + cap / 2f,
                    statusFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
        }

        // 入场缩放层结束
        canvas.restore();

        // 滚动平滑
        scroll = MathUtil.lerp(dt * 14f, scroll, scrollTarget);
    }

    private List<ServerInfo> filtered() {
        if (searchText.isEmpty()) return servers;
        String q = searchText.toLowerCase();
        List<ServerInfo> out = new ArrayList<>();
        for (ServerInfo s : servers) {
            if (s.name.toLowerCase().contains(q) || s.address.toLowerCase().contains(q)) {
                out.add(s);
            }
        }
        return out;
    }

    private void drawServerList(Canvas canvas, float x, float top, float w, float h,
                                double mx, double my, float ui, float alpha, float dt) {
        Font nameFont = MenuUi.medium(14f);
        Font detailFont = MenuUi.regular(11f);
        if (nameFont == null || detailFont == null) return;

        if (loading) {
            String msg = "Loading servers...";
            float cap = detailFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, msg, x + w / 2f - detailFont.measureTextWidth(msg) / 2f,
                    top + h / 2f + cap / 2f, detailFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            return;
        }

        List<ServerInfo> list = filtered();

        if (list.isEmpty()) {
            String msg = searchText.isEmpty()
                    ? "No servers - add one below"
                    : "No servers match \"" + searchText + "\"";
            float cap = detailFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, msg, x + w / 2f - detailFont.measureTextWidth(msg) / 2f,
                    top + h / 2f + cap / 2f, detailFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            return;
        }

        float rowH = 58f * ui;
        float gap = 6f * ui;
        float contentH = list.size() * rowH + (list.size() - 1) * gap;
        float maxScroll = Math.max(0f, contentH - h);
        scrollTarget = Math.min(scrollTarget, maxScroll);

        int accent = MenuUi.accent();
        for (int i = 0; i < list.size(); i++) {
            ServerInfo s = list.get(i);
            float ry = top + i * (rowH + gap) - scroll;
            if (ry > top + h || ry + rowH < top) {
                rowHover.merge(i, 0f, (old, v) -> MathUtil.lerp(dt * 15f, old, 0f));
                continue;
            }

            Rect rect = Rect.makeXYWH(x, ry, w, rowH);
            boolean selected = (i == selectedIndex);
            boolean hover = MenuUi.hit(rect, mx, my) && alpha > 0.9f;
            float hp = rowHover.getOrDefault(i, 0f);
            hp = MathUtil.lerp(dt * 15f, hp, hover ? 1f : 0f);
            rowHover.put(i, hp);

            int bg;
            if (selected) {
                bg = ColorUtils.interpolate(ColorUtils.applyAlpha(accent, 0.10f),
                        ColorUtils.applyAlpha(accent, 0.16f), hp);
            } else {
                bg = ColorUtils.interpolate(0x33000000, ColorUtils.applyAlpha(accent, 0.13f), hp);
            }
            SkiaRenderer.drawRRect(canvas, x, ry, w, rowH, 10f, ColorUtils.applyAlpha(bg, alpha));

            float borderP = selected ? (0.55f + 0.15f * hp) : hp * 0.5f;
            if (borderP > 0.01f) {
                try (Paint stroke = new Paint()) {
                    stroke.setAntiAlias(true);
                    stroke.setMode(PaintMode.STROKE);
                    stroke.setStrokeWidth(1.2f);
                    stroke.setColor(ColorUtils.applyAlpha(selected ? accent : 0xFFFFFFFF,
                            Math.min(1f, borderP * alpha)));
                    canvas.drawRRect(RRect.makeXYWH(x + 0.6f, ry + 0.6f, w - 1.2f, rowH - 1.2f, 9.4f), stroke);
                }
            }

            // favicon
            float iconSize = 38f * ui;
            float iconX = x + 12f * ui;
            float iconY = ry + (rowH - iconSize) / 2f;
            Image favicon = favicon(s);
            canvas.save();
            canvas.clipRRect(RRect.makeXYWH(iconX, iconY, iconSize, iconSize, 7f), true);
            if (favicon != null) {
                try (Paint p = new Paint()) {
                    p.setAlphaf(alpha);
                    canvas.drawImageRect(favicon,
                            Rect.makeWH(favicon.getWidth(), favicon.getHeight()),
                            Rect.makeXYWH(iconX, iconY, iconSize, iconSize),
                            SamplingMode.LINEAR, p, true);
                }
            } else {
                SkiaRenderer.drawRect(canvas, iconX, iconY, iconSize, iconSize,
                        ColorUtils.applyAlpha(0xFF26304A, alpha));
                Font iconFont = StarainFonts.getIcon(16f);
                if (iconFont != null) {
                    SkiaRenderer.drawCenteredString(canvas, StarainIcon.DNS,
                            iconX + iconSize / 2f, iconY + iconSize / 2f, iconFont,
                            ColorUtils.applyAlpha(MenuUi.TEXT_SECONDARY, alpha));
                }
            }
            canvas.restore();

            float textX = iconX + iconSize + 14f * ui;
            float nameCap = nameFont.getMetrics().getCapHeight();
            float detailCap = detailFont.getMetrics().getCapHeight();

            String name = truncate(s.name, nameFont, w - iconSize - 150f * ui);
            SkiaRenderer.drawString(canvas, name, textX, ry + rowH / 2f - 6f * ui + nameCap / 2f,
                    nameFont, ColorUtils.applyAlpha(MenuUi.TEXT_PRIMARY, alpha));

            String address = truncate(s.address, detailFont, w - iconSize - 150f * ui);
            SkiaRenderer.drawString(canvas, address, textX, ry + rowH / 2f + 12f * ui + detailCap / 2f,
                    detailFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));

            // 右侧：ping + 玩家数
            String players = s.players != null ? s.players.online() + "/" + s.players.max() : "";
            if (!players.isEmpty()) {
                float pw2 = detailFont.measureTextWidth(players);
                SkiaRenderer.drawString(canvas, players, x + w - 16f * ui - pw2,
                        ry + rowH / 2f + 12f * ui + detailCap / 2f,
                        detailFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            }

            int dotColor = pingColor(s);
            String pingText = pingText(s);
            float pingW = detailFont.measureTextWidth(pingText);
            float dotX = x + w - 16f * ui - pingW - 10f * ui;
            float dotY = ry + rowH / 2f - 6f * ui;
            SkiaRenderer.drawCircle(canvas, dotX, dotY, 3f, ColorUtils.applyAlpha(dotColor, alpha));
            SkiaRenderer.drawString(canvas, pingText, dotX + 8f * ui,
                    ry + rowH / 2f - 6f * ui + detailCap / 2f,
                    detailFont, ColorUtils.applyAlpha(MenuUi.TEXT_SECONDARY, alpha));

            hits.add(new Hit(rect, HIT_ROW, i));
        }
    }

    private int pingColor(ServerInfo s) {
        if (s.ping > 0) {
            if (s.ping < 100) return 0xFF2ECC71;
            if (s.ping < 300) return 0xFFF1C40F;
            if (s.ping < 800) return 0xFFE67E22;
            return 0xFFE74C3C;
        }
        return switch (s.getStatus()) {
            case UNREACHABLE, INCOMPATIBLE -> 0xFFE74C3C;
            case PINGING -> 0xFF94A3B8;
            default -> 0xFF64748B;
        };
    }

    private String pingText(ServerInfo s) {
        return switch (s.getStatus()) {
            case UNREACHABLE -> "Offline";
            case INCOMPATIBLE -> "Incompatible";
            case PINGING -> "Pinging...";
            default -> s.ping > 0 ? s.ping + "ms" : "—";
        };
    }

    private Image favicon(ServerInfo s) {
        Image cached = faviconCache.get(s.address);
        if (cached != null) return cached;
        try {
            byte[] data = s.getFavicon();
            if (data != null && data.length > 0) {
                Image img = Image.makeDeferredFromEncodedBytes(data);
                faviconCache.put(s.address, img);
                return img;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    // ADD / DIRECT 表单
    private void drawForm(Canvas canvas, float x, float top, float w, float h,
                          double mx, double my, float ui, float alpha, float dt, long now) {
        Font labelFont = MenuUi.regular(12f);
        if (labelFont == null) return;

        float fieldH = 38f * ui;
        float fieldW = Math.min(420f * ui, w);
        float fx = x + (w - fieldW) / 2f;
        boolean isAdd = mode == Mode.ADD;
        float firstY = top + (isAdd ? 40f * ui : 70f * ui);

        boolean caret = (now / 500) % 2 == 0;
        float capL = labelFont.getMetrics().getCapHeight();

        if (isAdd) {
            // Name 字段
            SkiaRenderer.drawString(canvas, "Server Name", fx, firstY - 12f * ui + capL / 2f,
                    labelFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            nameFieldRect = Rect.makeXYWH(fx, firstY, fieldW, fieldH);
            nameFieldHover = MathUtil.lerp(dt * 12f, nameFieldHover,
                    MenuUi.hit(nameFieldRect, mx, my) ? 1f : 0f);
            MenuUi.drawTextField(canvas, fx, firstY, fieldW, fieldH,
                    focusedField == FIELD_NAME ? 1f : 0f, nameFieldHover,
                    formText[FIELD_NAME], "My Server", focusedField == FIELD_NAME && caret, alpha);
            hits.add(new Hit(nameFieldRect, HIT_FIELD_NAME, 0));
        } else {
            nameFieldRect = null;
        }

        // Address 字段
        float addrY = isAdd ? firstY + fieldH + 34f * ui : firstY;
        if (!isAdd) {
            SkiaRenderer.drawString(canvas, "Server Address", fx, addrY - 12f * ui + capL / 2f,
                    labelFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
        }
        addressFieldRect = Rect.makeXYWH(fx, addrY, fieldW, fieldH);
        addressFieldHover = MathUtil.lerp(dt * 12f, addressFieldHover,
                MenuUi.hit(addressFieldRect, mx, my) ? 1f : 0f);
        MenuUi.drawTextField(canvas, fx, addrY, fieldW, fieldH,
                focusedField == FIELD_ADDRESS ? 1f : 0f, addressFieldHover,
                formText[FIELD_ADDRESS], "play.example.com",
                focusedField == FIELD_ADDRESS && caret, alpha);
        hits.add(new Hit(addressFieldRect, HIT_FIELD_ADDRESS, 0));

        // 校验提示
        String addr = formText[FIELD_ADDRESS];
        if (!addr.isEmpty() && !ServerAddress.isValid(addr)) {
            String hint = "Invalid address";
            SkiaRenderer.drawString(canvas, hint, fx, addrY + fieldH + 14f * ui + capL / 2f,
                    labelFont, ColorUtils.applyAlpha(MenuUi.DANGER, alpha));
        }
    }

    private void drawFooter(Canvas canvas, float px, float py, float pw, float ph,
                            double mx, double my, float ui, float alpha, float dt, long now) {
        float btnH = 38f * ui;
        float btnW = 150f * ui;
        float pad = 18f * ui;
        float by = py + (ph - btnH) / 2f;

        if (mode != Mode.LIST) {
            // 表单模式：Cancel / Confirm(或 Join)
            float confirmX = px + pw - pad - btnW;
            float cancelX = confirmX - btnW - 10f * ui;

            boolean addrValid = ServerAddress.isValid(formText[FIELD_ADDRESS]);

            formConfirmRect = Rect.makeXYWH(confirmX, by, btnW, btnH);
            formCancelRect = Rect.makeXYWH(cancelX, by, btnW, btnH);

            boolean confirmHover = addrValid && MenuUi.hit(formConfirmRect, mx, my);
            formConfirmHover = MathUtil.lerp(dt * 12f, formConfirmHover, confirmHover ? 1f : 0f);
            String confirmLabel = mode == Mode.ADD ? "Add Server" : "Join";
            MenuUi.drawButton(canvas, background, confirmX, by, btnW, btnH, formConfirmHover,
                    addrValid, false, mode == Mode.ADD ? StarainIcon.ADD : StarainIcon.PLAY_ARROW,
                    confirmLabel, addrValid ? alpha : alpha * 0.35f);
            hits.add(new Hit(formConfirmRect, HIT_FORM_CONFIRM, 0));

            boolean cancelHover = MenuUi.hit(formCancelRect, mx, my);
            formCancelHover = MathUtil.lerp(dt * 12f, formCancelHover, cancelHover ? 1f : 0f);
            MenuUi.drawButton(canvas, background, cancelX, by, btnW, btnH, formCancelHover,
                    false, false, StarainIcon.CLOSE, "Cancel", alpha);
            hits.add(new Hit(formCancelRect, HIT_FORM_CANCEL, 0));
            return;
        }

        ServerInfo selected = validSelection();

        float joinX = px + pw - pad - btnW;
        float addX = joinX - btnW - 10f * ui;
        float directX = addX - btnW - 10f * ui;
        float deleteX = directX - btnW - 10f * ui;

        joinRect = Rect.makeXYWH(joinX, by, btnW, btnH);
        addRect = Rect.makeXYWH(addX, by, btnW, btnH);
        directRect = Rect.makeXYWH(directX, by, btnW, btnH);
        deleteRect = Rect.makeXYWH(deleteX, by, btnW, btnH);

        boolean canJoin = selected != null;

        joinHover = MathUtil.lerp(dt * 12f, joinHover, canJoin && MenuUi.hit(joinRect, mx, my) ? 1f : 0f);
        MenuUi.drawButton(canvas, background, joinX, by, btnW, btnH, joinHover,
                canJoin, false, StarainIcon.PLAY_ARROW, "Join", canJoin ? alpha : alpha * 0.35f);
        hits.add(new Hit(joinRect, HIT_JOIN, 0));

        addHover = MathUtil.lerp(dt * 12f, addHover, MenuUi.hit(addRect, mx, my) ? 1f : 0f);
        MenuUi.drawButton(canvas, background, addX, by, btnW, btnH, addHover,
                false, false, StarainIcon.ADD, "Add Server", alpha);
        hits.add(new Hit(addRect, HIT_ADD, 0));

        directHover = MathUtil.lerp(dt * 12f, directHover, MenuUi.hit(directRect, mx, my) ? 1f : 0f);
        MenuUi.drawButton(canvas, background, directX, by, btnW, btnH, directHover,
                false, false, StarainIcon.DNS, "Direct", alpha);
        hits.add(new Hit(directRect, HIT_DIRECT, 0));

        boolean canDelete = selected != null;
        boolean deleteArmedNow = deleteArmed && now - deleteArmedAt < 2500L && canDelete;
        deleteHover = MathUtil.lerp(dt * 12f, deleteHover, canDelete && MenuUi.hit(deleteRect, mx, my) ? 1f : 0f);
        MenuUi.drawButton(canvas, background, deleteX, by, btnW, btnH, deleteHover,
                deleteArmedNow, true, StarainIcon.DELETE,
                deleteArmedNow ? "Confirm?" : "Delete", canDelete ? alpha : alpha * 0.35f);
        hits.add(new Hit(deleteRect, HIT_DELETE, 0));
    }

    private ServerInfo validSelection() {
        List<ServerInfo> list = filtered();
        if (selectedIndex < 0 || selectedIndex >= list.size()) return null;
        return list.get(selectedIndex);
    }

    private static String truncate(String s, Font font, float maxW) {
        if (s == null || s.isEmpty()) return s;
        if (font.measureTextWidth(s) <= maxW) return s;
        while (s.length() > 1 && font.measureTextWidth(s + "...") > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    @Override
    public boolean mouseClicked(Click click, boolean bl) {
        double scale = MinecraftClient.getInstance().getWindow().getScaleFactor();
        double mx = click.x() * scale, my = click.y() * scale;

        if (click.button() == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (!MenuUi.hit(hit.rect(), mx, my)) continue;

                switch (hit.id()) {
                    case HIT_BACK -> {
                        if (mode != Mode.LIST) {
                            exitForm();
                        } else {
                            backToMenu();
                        }
                        return true;
                    }
                    case HIT_REFRESH -> {
                        refreshServers();
                        return true;
                    }
                    case HIT_VIA -> {
                        MinecraftClient.getInstance().setScreen(new EasternViaFabricPlusScreen());
                        return true;
                    }
                    case HIT_SEARCH -> {
                        searchFocused = true;
                        return true;
                    }
                    case HIT_ROW -> {
                        int idx = hit.index();
                        long now = System.currentTimeMillis();
                        if (idx == selectedIndex && now - lastClickTime < 400L && lastClickIndex == idx) {
                            joinSelected();
                        } else {
                            selectedIndex = idx;
                            deleteArmed = false;
                        }
                        lastClickTime = now;
                        lastClickIndex = idx;
                        searchFocused = false;
                        return true;
                    }
                    case HIT_JOIN -> {
                        joinSelected();
                        return true;
                    }
                    case HIT_ADD -> {
                        mode = Mode.ADD;
                        formText[FIELD_NAME] = "";
                        formText[FIELD_ADDRESS] = "";
                        focusedField = FIELD_NAME;
                        return true;
                    }
                    case HIT_DIRECT -> {
                        mode = Mode.DIRECT;
                        formText[FIELD_NAME] = "";
                        formText[FIELD_ADDRESS] = "";
                        focusedField = FIELD_ADDRESS;
                        return true;
                    }
                    case HIT_DELETE -> {
                        deleteSelected();
                        return true;
                    }
                    case HIT_FIELD_NAME -> {
                        focusedField = FIELD_NAME;
                        return true;
                    }
                    case HIT_FIELD_ADDRESS -> {
                        focusedField = FIELD_ADDRESS;
                        return true;
                    }
                    case HIT_FORM_CONFIRM -> {
                        submitForm();
                        return true;
                    }
                    case HIT_FORM_CANCEL -> {
                        exitForm();
                        return true;
                    }
                }
            }
            searchFocused = false;
            focusedField = -1;
        }
        return super.mouseClicked(click, bl);
    }

    private void joinSelected() {
        ServerInfo s = validSelection();
        if (s == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        ServerAddress address = ServerAddress.parse(s.address);
        ConnectScreen.connect(this, client, address, s, false,
                new net.minecraft.client.network.CookieStorage(java.util.Map.of(), java.util.Map.of(), false));
    }

    private void submitForm() {
        String addr = formText[FIELD_ADDRESS].trim();
        if (!ServerAddress.isValid(addr)) return;

        if (mode == Mode.ADD) {
            String name = formText[FIELD_NAME].trim();
            if (name.isEmpty()) name = addr;
            ServerInfo info = new ServerInfo(name, addr, ServerInfo.ServerType.OTHER);
            serverList.add(info, false);
            try {
                serverList.saveFile();
            } catch (Exception e) {
                Eastern.logger.error("[MultiplayerScreen] save servers.dat failed", e);
            }
            servers.add(info);
            pingServer(info);
            exitForm();
        } else {
            // Direct connect：不保存，直接连
            MinecraftClient client = MinecraftClient.getInstance();
            ServerInfo info = new ServerInfo("Direct", addr, ServerInfo.ServerType.OTHER);
            ServerAddress address = ServerAddress.parse(addr);
            ConnectScreen.connect(this, client, address, info, false,
                    new net.minecraft.client.network.CookieStorage(java.util.Map.of(), java.util.Map.of(), false));
        }
    }

    private void exitForm() {
        mode = Mode.LIST;
        focusedField = -1;
        formText[FIELD_NAME] = "";
        formText[FIELD_ADDRESS] = "";
    }

    private void deleteSelected() {
        ServerInfo s = validSelection();
        if (s == null) return;

        long now = System.currentTimeMillis();
        if (!deleteArmed || now - deleteArmedAt >= 2500L) {
            deleteArmed = true;
            deleteArmedAt = now;
            return;
        }
        deleteArmed = false;

        serverList.remove(s);
        try {
            serverList.saveFile();
        } catch (Exception e) {
            Eastern.logger.error("[MultiplayerScreen] save servers.dat failed", e);
        }
        servers.remove(s);
        selectedIndex = -1;
    }

    private void backToMenu() {
        MinecraftClient.getInstance().setScreen(new MainMenu());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mode != Mode.LIST) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        MinecraftClient client = MinecraftClient.getInstance();
        float ui = 1f;
        if (client != null && client.getWindow() != null) {
            ui = Math.max(0.65f, Math.min(1.8f, client.getWindow().getFramebufferHeight() / 1080f));
        }
        float rowH = 58f * ui + 6f * ui;
        scrollTarget = Math.max(0f, scrollTarget - (float) verticalAmount * rowH * 2f);
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (input.codepoint() < 32) return super.charTyped(input);

        if (mode != Mode.LIST && focusedField >= 0) {
            if (formText[focusedField].length() < 64) {
                formText[focusedField] += Character.toString(input.codepoint());
            }
            return true;
        }
        if (searchFocused) {
            searchText += Character.toString(input.codepoint());
            selectedIndex = -1;
            scrollTarget = 0f;
            return true;
        }
        return super.charTyped(input);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();

        if (mode != Mode.LIST && focusedField >= 0) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !formText[focusedField].isEmpty()) {
                formText[focusedField] = formText[focusedField].substring(0, formText[focusedField].length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_TAB) {
                focusedField = (mode == Mode.ADD)
                        ? (focusedField == FIELD_NAME ? FIELD_ADDRESS : FIELD_NAME)
                        : FIELD_ADDRESS;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                submitForm();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                exitForm();
                return true;
            }
            return true;
        }

        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !searchText.isEmpty()) {
                searchText = searchText.substring(0, searchText.length() - 1);
                selectedIndex = -1;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (!searchText.isEmpty()) {
                    searchText = "";
                    selectedIndex = -1;
                } else {
                    searchFocused = false;
                }
                return true;
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (mode != Mode.LIST) {
                exitForm();
            } else {
                backToMenu();
            }
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        pinger.cancel();
        // 共享背景不在此释放（由 MainMenu 真正离开菜单系时统一 release）
        for (Image img : faviconCache.values()) {
            if (img != null) img.close();
        }
        faviconCache.clear();
        super.removed();
    }
}
