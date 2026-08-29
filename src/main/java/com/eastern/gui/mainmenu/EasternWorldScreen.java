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
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.world.level.storage.LevelSummary;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.eastern.util.UiMathUtil.easeOutCubic;

// 单人世界选择界面：Starain 视觉（与主菜单同源），世界列表 + 搜索 + 选择/进入/删除/新建
public class EasternWorldScreen extends Screen {

    private final MenuBackground background = MenuBackground.shared();

    private final List<LevelSummary> worlds = new CopyOnWriteArrayList<>();
    private final Map<String, Image> iconCache = new HashMap<>();
    private volatile boolean loading = true;
    private volatile String loadError = null;

    private int selectedIndex = -1;
    private String searchText = "";
    private boolean searchFocused = false;

    private float scroll = 0f, scrollTarget = 0f;
    private float enterAnim = 0f;
    private long openTime;
    private long lastFrameTime;
    private long lastClickTime = 0L;
    private int lastClickIndex = -1;

    // 删除二次确认状态
    private boolean deleteArmed = false;
    private long deleteArmedAt = 0L;

    // hover 渐变
    private final Map<Integer, Float> rowHover = new HashMap<>();
    private float backBtnHover, searchHoverP, playHover, createHover, deleteHover;

    // 每帧重建的点击区域
    private final List<Hit> hits = new ArrayList<>();
    private Rect backRect, searchRect, playRect, createRect, deleteRect;

    private record Hit(Rect rect, int id, int index) {
    }

    private static final int HIT_BACK = 1, HIT_SEARCH = 2, HIT_ROW = 3,
            HIT_PLAY = 4, HIT_CREATE = 5, HIT_DELETE = 6;

    public EasternWorldScreen() {
        super(Text.of("Eastern Singleplayer"));
    }

    @Override
    protected void init() {
        background.init();
        openTime = System.currentTimeMillis();
        lastFrameTime = openTime;
        loadWorlds();
    }

    private void loadWorlds() {
        loading = true;
        loadError = null;
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            var levelList = client.getLevelStorage().getLevelList();
            client.getLevelStorage().loadSummaries(levelList).thenAccept(summaries -> {
                List<LevelSummary> sorted = new ArrayList<>(summaries);
                sorted.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed());
                worlds.clear();
                worlds.addAll(sorted);
                loading = false;
                selectedIndex = -1;
                scrollTarget = 0f;
            }).exceptionally(e -> {
                loadError = e.getMessage() == null ? "读取存档失败" : e.getMessage();
                loading = false;
                Eastern.logger.error("[WorldScreen] load summaries failed", e);
                return null;
            });
        } catch (Exception e) {
            loadError = e.getMessage() == null ? "读取存档失败" : e.getMessage();
            loading = false;
            Eastern.logger.error("[WorldScreen] get level list failed", e);
        }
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

        float anim = Math.min(1f, (now - openTime) / 260f);
        float ease = easeOutCubic(anim);
        float alpha = ease;
        enterAnim = anim;

        // 背景（与主菜单同源：视差 + 暗化）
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
        boolean backHover = MenuUi.hit(backRect, mx, my);
        backBtnHover = MathUtil.lerp(dt * 12f, backBtnHover, backHover ? 1f : 0f);
        MenuUi.drawIconButton(canvas, background, backRect.getLeft(), backRect.getTop(), iconBtnSize,
                backBtnHover, StarainIcon.ARROW_BACK, alpha);
        hits.add(new Hit(backRect, HIT_BACK, 0));

        Font titleFont = MenuUi.medium(20f);
        if (titleFont != null) {
            float cap = titleFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, "Singleplayer",
                    backRect.getRight() + 16f * ui, py + headerH / 2f + cap / 2f,
                    titleFont, ColorUtils.applyAlpha(MenuUi.TEXT_PRIMARY, alpha));
        }

        float searchW = 210f * ui;
        float searchH = 34f * ui;
        searchRect = Rect.makeXYWH(px + pw - pad - searchW, py + (headerH - searchH) / 2f, searchW, searchH);
        boolean searchHover = MenuUi.hit(searchRect, mx, my);
        searchHoverP = MathUtil.lerp(dt * 12f, searchHoverP, searchHover ? 1f : 0f);
        boolean caret = (now / 500) % 2 == 0;
        MenuUi.drawTextField(canvas, searchRect.getLeft(), searchRect.getTop(), searchW, searchH,
                searchFocused ? 1f : 0f, searchHoverP, searchText, "Search...",
                searchFocused && caret, alpha);
        hits.add(new Hit(searchRect, HIT_SEARCH, 0));

        // ===== 列表区 =====
        float listTop = py + headerH;
        float footerH = 68f * ui;
        float listBottom = py + ph - footerH;
        float listX = px + pad;
        float listW = pw - pad * 2f;

        canvas.save();
        canvas.clipRect(Rect.makeXYWH(listX, listTop, listW, listBottom - listTop));
        drawWorldList(canvas, listX, listTop, listW, listBottom - listTop, mx, my, ui, alpha, dt);
        canvas.restore();

        // ===== 底部操作栏 =====
        drawFooter(canvas, px, py + ph - footerH, pw, footerH, mx, my, ui, alpha, dt, now);

        // 列表数状态
        Font statusFont = MenuUi.regular(12f);
        if (statusFont != null) {
            String status = loading ? "Loading worlds..."
                    : (loadError != null ? loadError : worlds.size() + (worlds.size() == 1 ? " world" : " worlds"));
            float cap = statusFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, status, px + pad, py + ph - footerH + 30f * ui + cap / 2f,
                    statusFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
        }

        // 滚动平滑
        scroll = MathUtil.lerp(dt * 14f, scroll, scrollTarget);
    }

    private List<LevelSummary> filtered() {
        if (searchText.isEmpty()) return worlds;
        String q = searchText.toLowerCase();
        List<LevelSummary> out = new ArrayList<>();
        for (LevelSummary s : worlds) {
            if (s.getDisplayName().toLowerCase().contains(q)
                    || s.getName().toLowerCase().contains(q)) {
                out.add(s);
            }
        }
        return out;
    }

    private void drawWorldList(Canvas canvas, float x, float top, float w, float h,
                               double mx, double my, float ui, float alpha, float dt) {
        Font nameFont = MenuUi.medium(14f);
        Font detailFont = MenuUi.regular(11f);
        if (nameFont == null || detailFont == null) return;

        List<LevelSummary> list = filtered();

        if (loading) {
            Font f = MenuUi.regular(13f);
            if (f != null) {
                String msg = "Loading worlds...";
                float cap = f.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, msg, x + w / 2f - f.measureTextWidth(msg) / 2f,
                        top + h / 2f + cap / 2f, f, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            }
            return;
        }

        if (list.isEmpty()) {
            String msg = searchText.isEmpty()
                    ? "No worlds yet - create one below"
                    : "No worlds match \"" + searchText + "\"";
            Font f = MenuUi.regular(13f);
            if (f != null) {
                float cap = f.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, msg, x + w / 2f - f.measureTextWidth(msg) / 2f,
                        top + h / 2f + cap / 2f, f, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));
            }
            return;
        }

        float rowH = 58f * ui;
        float gap = 6f * ui;
        float contentH = list.size() * rowH + (list.size() - 1) * gap;
        float maxScroll = Math.max(0f, contentH - h);
        scrollTarget = Math.min(scrollTarget, maxScroll);

        int accent = MenuUi.accent();
        for (int i = 0; i < list.size(); i++) {
            LevelSummary s = list.get(i);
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

            // 卡片底
            int bg;
            if (selected) {
                bg = ColorUtils.interpolate(ColorUtils.applyAlpha(accent, 0.10f),
                        ColorUtils.applyAlpha(accent, 0.16f), hp);
            } else {
                bg = ColorUtils.interpolate(0x33000000, ColorUtils.applyAlpha(accent, 0.13f), hp);
            }
            SkiaRenderer.drawRRect(canvas, x, ry, w, rowH, 10f,
                    ColorUtils.applyAlpha(bg, alpha));

            // 选中/悬停描边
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

            // 世界图标
            float iconSize = 38f * ui;
            float iconX = x + 12f * ui;
            float iconY = ry + (rowH - iconSize) / 2f;
            Image icon = worldIcon(s);
            canvas.save();
            canvas.clipRRect(RRect.makeXYWH(iconX, iconY, iconSize, iconSize, 7f), true);
            if (icon != null) {
                try (Paint p = new Paint()) {
                    p.setAlphaf(alpha);
                    canvas.drawImageRect(icon,
                            Rect.makeWH(icon.getWidth(), icon.getHeight()),
                            Rect.makeXYWH(iconX, iconY, iconSize, iconSize),
                            SamplingMode.LINEAR, p, true);
                }
            } else {
                SkiaRenderer.drawRect(canvas, iconX, iconY, iconSize, iconSize,
                        ColorUtils.applyAlpha(0xFF26304A, alpha));
                Font iconFont = StarainFonts.getIcon(16f);
                if (iconFont != null) {
                    SkiaRenderer.drawCenteredString(canvas, StarainIcon.PUBLIC,
                            iconX + iconSize / 2f, iconY + iconSize / 2f, iconFont,
                            ColorUtils.applyAlpha(MenuUi.TEXT_SECONDARY, alpha));
                }
            }
            canvas.restore();

            // 文本
            float textX = iconX + iconSize + 14f * ui;
            float nameCap = nameFont.getMetrics().getCapHeight();
            float detailCap = detailFont.getMetrics().getCapHeight();

            String name = truncate(s.getDisplayName(), nameFont, w - iconSize - 40f * ui);
            SkiaRenderer.drawString(canvas, name, textX, ry + rowH / 2f - 6f * ui + nameCap / 2f,
                    nameFont, ColorUtils.applyAlpha(MenuUi.TEXT_PRIMARY, alpha));

            String detail = worldDetail(s);
            SkiaRenderer.drawString(canvas, detail, textX, ry + rowH / 2f + 12f * ui + detailCap / 2f,
                    detailFont, ColorUtils.applyAlpha(MenuUi.TEXT_TERTIARY, alpha));

            hits.add(new Hit(rect, HIT_ROW, i));
        }
    }

    private String worldDetail(LevelSummary s) {
        String mode = s.getGameMode() != null ? s.getGameMode().name().toLowerCase() : "unknown";
        String cheats = s.hasCheats() ? " · Cheats" : "";
        String hard = s.isHardcore() ? " · Hardcore" : "";
        String ver = s.getVersion() != null ? s.getVersion().getString() : "?";
        String date = s.getLastPlayed() > 0
                ? LocalDateTime.ofInstant(Instant.ofEpochMilli(s.getLastPlayed()), ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
                : "—";
        return mode + " · " + ver + " · " + date + hard + cheats;
    }

    private Image worldIcon(LevelSummary s) {
        String key = s.getName();
        Image cached = iconCache.get(key);
        if (cached != null) return cached;
        try {
            Path path = s.getIconPath();
            if (path != null && Files.exists(path)) {
                Image img = Image.makeDeferredFromEncodedBytes(Files.readAllBytes(path));
                if (img != null) {
                    iconCache.put(key, img);
                    return img;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void drawFooter(Canvas canvas, float px, float py, float pw, float ph,
                            double mx, double my, float ui, float alpha, float dt, long now) {
        float btnH = 38f * ui;
        float btnW = 150f * ui;
        float pad = 18f * ui;
        float by = py + (ph - btnH) / 2f;

        LevelSummary selected = validSelection();

        // 从右到左：Play / Create / Delete
        float playX = px + pw - pad - btnW;
        float createX = playX - btnW - 10f * ui;
        float deleteX = createX - btnW - 10f * ui;

        playRect = Rect.makeXYWH(playX, by, btnW, btnH);
        createRect = Rect.makeXYWH(createX, by, btnW, btnH);
        deleteRect = Rect.makeXYWH(deleteX, by, btnW, btnH);

        boolean canPlay = selected != null && selected.isSelectable();

        boolean playHover = canPlay && MenuUi.hit(playRect, mx, my);
        this.playHover = MathUtil.lerp(dt * 12f, this.playHover, playHover ? 1f : 0f);
        MenuUi.drawButton(canvas, background, playX, by, btnW, btnH, this.playHover,
                canPlay, false, StarainIcon.PLAY_ARROW, "Play", canPlay ? alpha : alpha * 0.35f);
        hits.add(new Hit(playRect, HIT_PLAY, 0));

        boolean createHover = MenuUi.hit(createRect, mx, my);
        this.createHover = MathUtil.lerp(dt * 12f, this.createHover, createHover ? 1f : 0f);
        MenuUi.drawButton(canvas, background, createX, by, btnW, btnH, this.createHover,
                false, false, StarainIcon.ADD, "Create New", alpha);
        hits.add(new Hit(createRect, HIT_CREATE, 0));

        boolean canDelete = selected != null && selected.isDeletable();
        boolean deleteArmedNow = deleteArmed && now - deleteArmedAt < 2500L && canDelete;
        boolean deleteHover = canDelete && MenuUi.hit(deleteRect, mx, my);
        this.deleteHover = MathUtil.lerp(dt * 12f, this.deleteHover, deleteHover ? 1f : 0f);
        MenuUi.drawButton(canvas, background, deleteX, by, btnW, btnH, this.deleteHover,
                deleteArmedNow, true, StarainIcon.DELETE,
                deleteArmedNow ? "Confirm?" : "Delete", canDelete ? alpha : alpha * 0.35f);
        hits.add(new Hit(deleteRect, HIT_DELETE, 0));
    }

    private LevelSummary validSelection() {
        List<LevelSummary> list = filtered();
        if (selectedIndex < 0 || selectedIndex >= list.size()) return null;
        return list.get(selectedIndex);
    }

    private static String truncate(String s, Font font, float maxW) {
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
            // 从后往前（上层优先）
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (!MenuUi.hit(hit.rect(), mx, my)) continue;

                switch (hit.id()) {
                    case HIT_BACK -> {
                        backToMenu();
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
                            playSelected();
                        } else {
                            selectedIndex = idx;
                            deleteArmed = false;
                        }
                        lastClickTime = now;
                        lastClickIndex = idx;
                        searchFocused = false;
                        return true;
                    }
                    case HIT_PLAY -> {
                        playSelected();
                        return true;
                    }
                    case HIT_CREATE -> {
                        createWorld();
                        return true;
                    }
                    case HIT_DELETE -> {
                        deleteSelected();
                        return true;
                    }
                }
            }
            searchFocused = false;
        }
        return super.mouseClicked(click, bl);
    }

    private void playSelected() {
        LevelSummary s = validSelection();
        if (s == null || !s.isSelectable()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        client.createIntegratedServerLoader().start(s.getName(),
                () -> client.setScreen(new EasternWorldScreen()));
    }

    private void createWorld() {
        MinecraftClient client = MinecraftClient.getInstance();
        net.minecraft.client.gui.screen.world.CreateWorldScreen.show(client,
                () -> client.setScreen(new EasternWorldScreen()));
    }

    private void deleteSelected() {
        LevelSummary s = validSelection();
        if (s == null || !s.isDeletable()) return;

        long now = System.currentTimeMillis();
        if (!deleteArmed || now - deleteArmedAt >= 2500L) {
            // 第一次点击：武装确认
            deleteArmed = true;
            deleteArmedAt = now;
            return;
        }
        deleteArmed = false;

        MinecraftClient client = MinecraftClient.getInstance();
        try (var session = client.getLevelStorage().createSessionWithoutSymlinkCheck(s.getName())) {
            session.deleteSessionLock();
        } catch (Exception e) {
            Eastern.logger.error("[WorldScreen] Failed to delete world {}", s.getName(), e);
        }
        selectedIndex = -1;
        loadWorlds();
    }

    private void backToMenu() {
        MinecraftClient.getInstance().setScreen(new MainMenu());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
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
        if (searchFocused && input.codepoint() >= 32) {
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
            backToMenu();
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
        // 共享背景不在此释放（由 MainMenu 真正离开菜单系时统一 release）
        for (Image img : iconCache.values()) {
            if (img != null) img.close();
        }
        iconCache.clear();
        super.removed();
    }
}
