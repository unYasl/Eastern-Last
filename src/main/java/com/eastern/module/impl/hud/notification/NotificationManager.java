package com.eastern.module.impl.hud.notification;

import com.eastern.module.impl.render.ClickGui;
import com.eastern.ui.oneconfig.OneConfigIcon;
import com.eastern.util.ColorUtils;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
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
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.RRect;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 通知渲染器 —— 多样式统一引擎（同一堆叠/动画状态机，外观按 mode 分支）：
 * <ul>
 *   <li>OneConfig（默认）：忠实移植 OneConfig DescriptionRenderer.drawDescription。
 *       原版绘制序列（单行 16px 文本分支，尺寸乘 0.75 适配）：
 *       外层 GRAY_700 r8 → 10% 提亮叠层 → 内层主体 → SVG 图标 → 16px MEDIUM 文字</li>
 *   <li>NavenAlpha：drawShadow + 圆角黑底 (0,0,0,100) + 12px 纯文字（来自 Eastern 项目）</li>
 *   <li>TangX 四式（来自 Eastern 项目，Xylitol 复刻）：
 *       Xylitol（黑底+底部 1px 进度条+彩色图标）/ Lettuce（彩色进度条整宽覆盖）/
 *       Naven（圆角彩色背景）/ Simple（黑底+左色条+material 图标）</li>
 * </ul>
 * 动画统一用 Beta 的 Epsilon 两段式（grow 宽度生长 + content 淡入），样式只换外观。
 */
public final class NotificationManager implements IMinecraft {

    private static final List<Notification> notifications = new CopyOnWriteArrayList<>();

    /* ===== OneConfig 原始颜色（internal/assets/Colors.java），玻璃化调整 ===== */
    private static final int GRAY_700 = 0x99222326;        // (34,35,38) 60% 更透的胶囊底色（叠在 backdrop blur 上）
    private static final int BORDER_LIGHT = 0x19CCCCCC;    // (204,204,204,25) 描边提亮叠层
    private static final int WHITE_80 = 0xCCFFFFFF;        // 图标/文字色
    private static final int DEFAULT_ACCENT = 0xFFBB86FC;  // 进度条兜底色（ClickGui 默认主题紫）
    private static final int SHADOW_COLOR = 0x66000000;    // 40% 黑投影

    /** 整体缩放：OneConfig 原始规格 16px 字/46px 高 → 12px 字/35px 高 */
    private static final float SCALE = 0.75f;

    private static final float FONT_SIZE = 16f * SCALE;    // 12
    private static final float INNER_H = 44f * SCALE;      // 33（内层主体高）
    private static final float OUTER_H = INNER_H + 2f;     // 35（含 1px 双层描边）
    private static final float RADIUS = 4f;                // 方中带圆角
    private static final float BAR_H = 2f;                 // 底部 KeepTime 时间条高
    private static final float BLUR_SIGMA = 14f;           // backdrop blur（半分辨率捕获，实际减半）
    private static final float SHADOW_BLUR = 6f;           // 投影模糊半径
    private static final float SHADOW_SPREAD = 2f;         // 投影外扩
    private static final float ICON_SIZE = 20f * SCALE;    // 15
    private static final float PAD = 16f * SCALE;          // 12（左/右/图标-文字间距）
    private static final float TEXT_X = 52f * SCALE;       // 39 = PAD + ICON + PAD
    private static final float EXTRA_W = 68f * SCALE;      // 51 = TEXT_X + PAD（右侧）
    private static final float GAP = 10f * SCALE;          // 堆叠间距（GuiNotifications: +10）
    private static final int MAX_VISIBLE = 5;              // 最多同时显示条数（防止堆到屏幕外）

    /* ===== Eastern 项目样式常量 ===== */
    private static final float NAVENALPHA_FONT = 12f;
    private static final float NAVENALPHA_H = NAVENALPHA_FONT * 1.5f;  // 18
    private static final float NAVENALPHA_RADIUS = NAVENALPHA_FONT / 4f; // 3（与 ArrayList 圆角一致）
    private static final float TANGX_FONT_SIZE = 14f;

    /* ===== Nitro 样式常量 ===== */
    /** Nitro GenericNotification 1:1：MISANS_BOLD/MISANS 18（×0.5 实际渲染） */
    private static final float NITRO_FONT = 18f * 0.5f;
    private static final float NITRO_RADIUS = 6f;
    private static final float NITRO_GAP = 5f;             // Nitro NotificationManager spacing = 5
    /** Nitro NotificationWidget 1:1：PAD_X 12 / PAD_Y 10 / ACCENT 3.5+7 / RADIUS 8 / MIN_WIDTH 170 */
    private static final float NITRO_CARD_PAD_X = 12f;
    private static final float NITRO_CARD_PAD_Y = 10f;
    private static final float NITRO_CARD_ACCENT_W = 3.5f;
    private static final float NITRO_CARD_ACCENT_GAP = 7f;
    private static final float NITRO_CARD_RADIUS = 8f;
    private static final float NITRO_CARD_MIN_WIDTH = 170f;

    /** Nitro 灵动岛（DynamicIsland 1:1，岛模式单例渲染） */
    private static final NitroDynamicIsland dynamicIsland = new NitroDynamicIsland();

    /** NitroCard 逐通知动画（Nitro Entry.anim：入场 CIRC_OUT 0.35s / 退场 QUAD_IN 0.25s） */
    private static final class CardAnim {
        final Animation anim = new Animation(Easings.CIRC_OUT, 350);
        boolean exiting;
    }

    private static final java.util.Map<Notification, CardAnim> cardAnims = new java.util.concurrent.ConcurrentHashMap<>();

    private NotificationManager() {}

    // ==================== Nitro 样式判定 ====================

    /** Nitro GenericNotification 样式（单行 title+message） */
    static boolean isNitroGeneric(String mode) {
        return "Nitro".equals(mode);
    }

    /** Nitro NotificationWidget 卡片样式 */
    static boolean isNitroCard(String mode) {
        return "NitroCard".equals(mode);
    }

    /** Nitro DynamicIsland 灵动岛样式（不参与堆叠，岛单例渲染） */
    static boolean isIsland(String mode) {
        return "DynamicIsland".equals(mode);
    }

    /** 灵动岛实例（NotificationModule 渲染入口） */
    public static NitroDynamicIsland island() {
        return dynamicIsland;
    }

    // ==================== HUD 模块材质设置（NotificationModule 的 Shadow/Blur） ====================

    private static NotificationModule hudModule() {
        try {
            return (NotificationModule) instance.getModuleManager().getModule(NotificationModule.class);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean shadowOn() {
        NotificationModule m = hudModule();
        return m == null || m.isShadowEnabled();
    }

    private static float shadowRadius() {
        NotificationModule m = hudModule();
        return m != null ? m.getShadowRadius() : SHADOW_BLUR;
    }

    private static boolean blurOn() {
        NotificationModule m = hudModule();
        return m == null || m.isBlurEnabled();
    }

    private static float blurRadius() {
        NotificationModule m = hudModule();
        return m != null ? m.getBlurRadius() : BLUR_SIGMA;
    }

    // ==================== NitroCard 设置（NotificationModule 的 Nitro 子设置） ====================

    private static float nitroCardFontSize() {
        NotificationModule m = hudModule();
        return m != null ? m.nitroCardFontSize.getValue() : 17f;
    }

    private static String nitroCardAnimStyle() {
        NotificationModule m = hudModule();
        return m != null ? m.nitroCardAnim.getValue() : "Fade";
    }

    private static boolean nitroCardBlurOn() {
        NotificationModule m = hudModule();
        return m == null || m.nitroCardBlur.getValue();
    }

    private static boolean nitroCardShadowOn() {
        NotificationModule m = hudModule();
        return m == null || m.nitroCardShadow.getValue();
    }

    private static boolean nitroCardBadgeOn() {
        NotificationModule m = hudModule();
        return m == null || m.nitroCardBadge.getValue();
    }

    /** NitroCard 逐通知动画：入场 CIRC_OUT 350ms 0→1；退场 QUAD_IN 250ms 1→0（Nitro Entry.anim） */
    private static CardAnim cardAnimOf(Notification n) {
        return cardAnims.computeIfAbsent(n, k -> {
            CardAnim ca = new CardAnim();
            ca.anim.setValue(0f);
            ca.anim.animate(1f);
            return ca;
        });
    }

    // ==================== 公共 API（签名保持兼容） ====================

    public static void post(NotificationType type, String message) {
        post(new Notification(type, null, message, 3000L));
    }

    public static void post(NotificationType type, String message, long maxAge) {
        post(new Notification(type, null, message, maxAge));
    }

    /** Nitro 样式带标题（GenericNotification "Warning"+消息 / 岛 title+subtitle 语义） */
    public static void post(NotificationType type, String title, String message, long maxAge) {
        post(new Notification(type, title, message, maxAge));
    }

    public static void post(Notification notification) {
        if (notification == null) return;
        // 灵动岛模式：全部转发进岛（Nitro NotificationManager.sendDefault → dynamicIsland.showNotification）
        NotificationModule m = hudModule();
        if (m != null && isIsland(m.notiMode.getValue())) {
            dynamicIsland.send(notification);
            return;
        }
        if (!notifications.contains(notification)) {
            notifications.add(notification);
        }
    }

    public static void clear() {
        notifications.clear();
    }

    public static int size() {
        return notifications.size();
    }

    // ==================== 样式辅助（OneConfig / NavenAlpha / TangX 四式） ====================

    /** TangX 样式（Xylitol/Lettuce/Naven/Simple）判定 */
    private static boolean isTangx(String mode) {
        return mode != null && !mode.equals("OneConfig") && !mode.equals("NavenAlpha");
    }

    /** 单条通知高度（堆叠占位，与绘制一致） */
    public static float itemHeight(String mode) {
        if ("NavenAlpha".equals(mode)) return NAVENALPHA_H;
        if (isNitroGeneric(mode)) {
            // Nitro: titleFont.getHeight() + 12（getHeight = capHeight 语义）
            Font t = SkiaFontManager.getFont("nitro-misans-bold", NITRO_FONT);
            return (t != null ? t.getMetrics().getCapHeight() : 9f) + 12f;
        }
        if (isNitroCard(mode)) {
            // Nitro: PAD_Y + titleH + (msgH + 3) + PAD_Y
            float fs = nitroCardFontSize() * 0.5f;
            Font t = SkiaFontManager.getFont("nitro-misans-bold", fs);
            Font m = SkiaFontManager.getFont("nitro-misans", Math.max(1f, fs - 1f));
            float titleH = t != null ? t.getMetrics().getCapHeight() : 9f;
            float msgH = m != null ? m.getMetrics().getCapHeight() + 3f : 9f;
            return NITRO_CARD_PAD_Y + titleH + msgH + NITRO_CARD_PAD_Y;
        }
        if (isTangx(mode)) {
            Font xy = SkiaFontManager.getXyFont(TANGX_FONT_SIZE);
            if (xy != null) return xy.getMetrics().getHeight() + 6f;
            return 22f;
        }
        return OUTER_H;
    }

    /** 堆叠间距（Eastern 样式用紧凑 2px，OneConfig 用原版 7.5，Nitro 用 Nitro spacing 5） */
    public static float itemGap(String mode) {
        if (isNitroGeneric(mode) || isNitroCard(mode)) return NITRO_GAP;
        return isTangx(mode) || "NavenAlpha".equals(mode) ? 2f : GAP;
    }

    /** 单条通知宽度（各样式自带 padding 公式，来自 Eastern 项目） */
    public static float notificationWidth(Notification n, Font font, String mode) {
        if (isNitroGeneric(mode)) {
            // Nitro GenericNotification: 10 + titleW + 3 + msgW
            Font t = SkiaFontManager.getFont("nitro-misans-bold", NITRO_FONT);
            Font m = SkiaFontManager.getFont("nitro-misans", NITRO_FONT);
            if (t != null && m != null) {
                return 10f + SkiaRenderer.getStringWidth(n.nitroTitle(), t)
                        + 3f + SkiaRenderer.getStringWidth(n.getMessage(), m);
            }
            return 110f;
        }
        if (isNitroCard(mode)) {
            // Nitro: max(MIN_WIDTH, PAD_X + ACCENT_W + ACCENT_GAP + max(titleW,msgW) + PAD_X)
            float fs = nitroCardFontSize() * 0.5f;
            Font t = SkiaFontManager.getFont("nitro-misans-bold", fs);
            Font m = SkiaFontManager.getFont("nitro-misans", Math.max(1f, fs - 1f));
            if (t != null && m != null) {
                float textW = Math.max(
                        SkiaRenderer.getStringWidth(n.nitroTitle(), t),
                        SkiaRenderer.getStringWidth(n.getMessage(), m));
                return Math.max(NITRO_CARD_MIN_WIDTH,
                        NITRO_CARD_PAD_X + NITRO_CARD_ACCENT_W + NITRO_CARD_ACCENT_GAP + textW + NITRO_CARD_PAD_X);
            }
            return NITRO_CARD_MIN_WIDTH;
        }
        if ("NavenAlpha".equals(mode)) {
            Font f = SkiaFontManager.getMedium(NAVENALPHA_FONT);
            if (f != null) return SkiaRenderer.getStringWidth(n.displayMessage(), f) + 12f;
            return 90f;
        }
        if (isTangx(mode)) {
            Font xyFont = SkiaFontManager.getXyFont(TANGX_FONT_SIZE);
            if (xyFont == null) return 90f;
            float textW = SkiaRenderer.getStringWidth(n.displayMessage(), xyFont);
            // Naven：无图标，纯文字 + 左右 padding
            if (mode.equals("Naven")) return textW + 12f;
            // Xylitol / Lettuce / Simple：图标 + 文字
            Font iconFont = mode.equals("Simple")
                    ? SkiaFontManager.getXyMaterial(TANGX_FONT_SIZE)
                    : SkiaFontManager.getXyIcon(TANGX_FONT_SIZE);
            if (iconFont != null) {
                String icon = mode.equals("Simple") ? "\uEBF8" : n.getType().getTangxIcon();
                float iconW = SkiaRenderer.getStringWidth(icon, iconFont);
                return 5f + iconW + 5f + textW + 5f;
            }
        }
        return SkiaRenderer.getStringWidth(n.displayMessage(), font) + EXTRA_W;
    }

    // ==================== 渲染（方向感知堆叠，样式参数化） ====================

    /** 兼容旧签名：默认 OneConfig 样式 */
    public static void render(Canvas canvas, float dragX, float dragY, float dragW, float dragH, float screenH) {
        render(canvas, dragX, dragY, dragW, dragH, screenH, "OneConfig");
    }

    /**
     * @param dragX   拖拽锚点 X（通知左边缘）
     * @param dragY   拖拽锚点 Y（上半屏=顶部起点，下半屏=底部起点）
     * @param screenH 屏幕高度（判断上下半屏）
     * @param mode    通知样式：OneConfig / NavenAlpha / Xylitol / Lettuce / Naven / Simple /
     *                Nitro（GenericNotification）/ NitroCard（NotificationWidget）/ DynamicIsland（岛由 Module 渲染）
     */
    public static void render(Canvas canvas, float dragX, float dragY, float dragW, float dragH,
                              float screenH, String mode) {
        // 灵动岛模式：不参与堆叠渲染（NotificationModule.onRender 单独调 island.render/renderContent）
        if (isIsland(mode)) return;
        if (notifications.isEmpty()) return;

        Font font = SkiaFontManager.getInterMedium(FONT_SIZE);
        if (font == null) return;

        boolean nitroGeneric = isNitroGeneric(mode);
        boolean nitroCard = isNitroCard(mode);
        boolean topToBottom = dragY < screenH / 2f;
        int theme = themeColor();
        float itemH = itemHeight(mode);
        float gap = itemGap(mode);

        // backdrop blur：整帧只捕获一次 backbuffer（glReadPixels 昂贵），各通知 clip 后复用
        // Nitro Generic 无 blur（Nitro 原版只有 DropShadow）；NitroCard 用自己的 Blur 开关
        boolean wantBlur = nitroGeneric ? false
                : nitroCard ? nitroCardBlurOn() : blurOn();
        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = wantBlur && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        List<Notification> toRemove = new ArrayList<>();
        float cursorY = dragY;
        int visibleStart = Math.max(0, notifications.size() - MAX_VISIBLE);
        int i = 0;

        for (Notification n : notifications) {
            // tick 推进退场生命周期；Nitro 系用 Nitro 自己的移除判定（LINEAR 450ms factor 收敛）
            boolean alive = n.tick();
            if (nitroGeneric || nitroCard) alive = !n.isNitroDone();
            if (!alive) {
                toRemove.add(n);
                i++;
                continue;
            }

            // Nitro 系动画值（Nitro 样式用自己的动画）：Generic = LINEAR 450 factor；Card = CIRC_OUT/QUAD_IN alpha
            float factor;
            if (nitroGeneric) {
                factor = n.getNitroFactor();
            } else if (nitroCard) {
                CardAnim ca = cardAnimOf(n);
                if (n.isClosing() && !ca.exiting) {
                    // Nitro Entry：expired 时 anim.animate(0, 0.25, QUAD_IN)
                    ca.exiting = true;
                    ca.anim.setDuration(250);
                    ca.anim.setEasing(Easings.QUAD_IN);
                    ca.anim.animate(0f);
                }
                factor = ca.anim.getValue();
            } else {
                factor = n.getGrow();
            }

            // 超出上限的旧通知：继续倒计时但不渲染不占位
            boolean visible = i >= visibleStart;
            if (!visible || factor <= 0.01f) {
                i++;
                continue;
            }

            float w = notificationWidth(n, font, mode);

            float x = dragX;
            float y = topToBottom ? cursorY : cursorY - itemH;

            if (nitroGeneric) {
                drawNitroGeneric(canvas, n, x, y, w, itemH, factor);
            } else if (nitroCard) {
                drawNitroCard(canvas, n, x, y, w, itemH, factor,
                        notifications.size() - i - 1, backdrop, fbW, fbH);
            } else {
                drawNotification(canvas, n, x, y, w, itemH, font, theme, backdrop, fbW, fbH, mode);
            }

            // Nitro 堆叠步进 = (h + 5) × factor（Nitro: offsetY += height * output 同款语义）
            float step = (itemH + gap) * factor;
            if (topToBottom) cursorY += step;
            else cursorY -= step;
            i++;
        }

        if (backdrop != null) backdrop.close();
        if (!toRemove.isEmpty()) {
            notifications.removeAll(toRemove);
            toRemove.forEach(cardAnims::remove);
        }
    }

    // ==================== 单条通知（按样式分发） ====================

    /** 每帧从 ClickGui 模块读 Theme Color（时间条颜色），与 ClickGUI 主题联动 */
    private static int themeColor() {
        try {
            ClickGui cg = instance.getModuleManager().getModule(ClickGui.class);
            return cg != null ? cg.getThemeColor() : DEFAULT_ACCENT;
        } catch (Throwable t) {
            return DEFAULT_ACCENT;
        }
    }

    private static void drawNotification(Canvas canvas, Notification n, float x, float y, float w, float itemH,
                                         Font font, int theme, Image backdrop, int fbW, int fbH, String mode) {
        if ("NavenAlpha".equals(mode)) {
            drawNavenAlpha(canvas, n, x, y, w, font);
            return;
        }
        if (isTangx(mode)) {
            drawTangxStyle(canvas, n, x, y, w, itemH, mode);
            return;
        }
        drawOneConfig(canvas, n, x, y, w, font, theme, backdrop, fbW, fbH);
    }

    // ==================== Nitro GenericNotification（1:1） ====================

    /**
     * Nitro GenericNotification.render 逐行移植：
     * - moveAnim LINEAR 450ms：矩形宽度 w×factor 从通知中心展开（rectX = 中心 - w×factor/2）
     * - RRect r=6，BG_COLOR + setAlphaf(factor×0.2)（极淡黑）+ DropShadow(0,0,7,7, SHADOW_COLOR)
     * - clip RRect 内：title（MISANS_BOLD 18，白 factor×0.8）+ message（MISANS 18，白 factor×0.6）
     * - 文字垂直居中（centreY - halfHeight，capHeight 语义），title x+5 / message x+3+titleW+5
     * - Nitro drawStringWithShadow → (+0.5,+0.5) 黑影（IFontRenderer shadow 语义）
     */
    private static void drawNitroGeneric(Canvas canvas, Notification n, float x, float y,
                                         float w, float itemH, float factor) {
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", NITRO_FONT);
        Font messageFont = SkiaFontManager.getFont("nitro-misans", NITRO_FONT);
        if (titleFont == null || messageFont == null) return;

        // 中心展开：rectX = x + w×(1-factor)/2（Nitro rectX = 中心 - w×factor×0.5 等价）
        float rectX = x + w * (1f - factor) / 2f;
        float rectW = w * factor;
        if (rectW <= 0.5f) return;
        io.github.humbleui.types.RRect rect = io.github.humbleui.types.RRect.makeXYWH(
                rectX, y, rectW, itemH, NITRO_RADIUS);

        // 背景：BG_COLOR，paint.setAlphaf(factor×0.2)（Nitro 覆盖式 alpha）+ DropShadow(7,7)
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(0x00000000);
            paint.setAlphaf(factor * 0.2f);
            paint.setImageFilter(ImageFilter.makeDropShadow(0, 0, 7, 7, 0xA0000000));
            canvas.drawRRect(rect, paint);
        }

        canvas.save();
        canvas.clipRRect(rect, ClipMode.INTERSECT, true);

        // 文字（clip 内）：title x+5 白 factor×0.8；message x+3+titleW+5 白 factor×0.6
        float centreY = y + itemH / 2f;
        String title = n.nitroTitle();
        String message = n.getMessage();
        float titleW = SkiaRenderer.getStringWidth(title, titleFont);

        int titleColor = ((int) (255f * factor * 0.8f) << 24) | 0xFFFFFF;
        int msgColor = ((int) (255f * factor * 0.6f) << 24) | 0xFFFFFF;
        int shadowColor = ((int) (255f * factor * 0.6f) << 24);

        float titleCapTop = centreY - titleFont.getMetrics().getCapHeight() / 2f;
        float titleBase = titleCapTop + titleFont.getMetrics().getCapHeight();
        // drawStringWithShadow：(+0.5,+0.5) 黑影 + 本体
        SkiaRenderer.drawString(canvas, title, x + 5f + 0.5f, titleBase + 0.5f, titleFont, shadowColor);
        SkiaRenderer.drawString(canvas, title, x + 5f, titleBase, titleFont, titleColor);

        float msgCapTop = centreY - messageFont.getMetrics().getCapHeight() / 2f;
        float msgBase = msgCapTop + messageFont.getMetrics().getCapHeight();
        float msgX = x + 3f + titleW + 5f;
        SkiaRenderer.drawString(canvas, message, msgX + 0.5f, msgBase + 0.5f, messageFont, shadowColor);
        SkiaRenderer.drawString(canvas, message, msgX, msgBase, messageFont, msgColor);

        canvas.restore();
    }

    // ==================== Nitro NotificationWidget 卡片（1:1 视觉，堆叠适配） ====================

    /**
     * Nitro NotificationWidget.render 逐行移植（单条 queue → Eastern 堆叠多条，视觉 1:1）：
     * - 动画（Nitro Entry.anim）：入场 CIRC_OUT 350ms / 退场 QUAD_IN 250ms（由 render 主循环驱动）
     * - Animation 样式（Nitro 设置）：Fade / Slide（左滑入 30px）/ Scale（中心缩放）
     * - 卡片：squircle r=8 BG_COLOR alpha×0.88；Shadow = DropShadowOnly(0,0,6,6)（全宽不裁剪）
     * - 左侧 accent 3.5px 圆角 1.75 类型色（Nitro Type.color）
     * - title（MISANS_BOLD fs 白 0.95）+ message（MISANS fs-1 灰(200,200,200) 0.82）
     * - Queue Badge：右下角 "+N" 圆角徽章（显示该通知后面排队的条数）
     */
    private static void drawNitroCard(Canvas canvas, Notification n, float x, float y,
                                      float w, float itemH, float alpha, int pendingCount,
                                      Image backdrop, int fbW, int fbH) {
        float fs = nitroCardFontSize() * 0.5f;
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", fs);
        Font messageFont = SkiaFontManager.getFont("nitro-misans", Math.max(1f, fs - 1f));
        if (titleFont == null || messageFont == null) return;
        if (alpha <= 0.01f) return;

        float cardW = w;
        float cardH = itemH;

        // 动画样式（Nitro Animation 设置：Fade / Slide / Scale）
        float renderW, renderX;
        switch (nitroCardAnimStyle()) {
            case "Slide" -> {
                renderW = cardW;
                renderX = x - (1f - alpha) * 30f;   // Nitro: posX - (1-alpha)*30（左侧滑入）
            }
            case "Scale" -> {
                renderW = cardW * alpha;
                renderX = x + (cardW - renderW) / 2f;   // Nitro: 中心缩放
            }
            default -> {
                renderW = cardW;
                renderX = x;
            }
        }

        // blur（Nitro: SkiaRenderEngine.blur(x, y, renderW, cardH, 5)）
        if (backdrop != null && fbW > 0 && fbH > 0) {
            canvas.save();
            canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(renderX, y, renderW, cardH), ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, 5f, alpha);
            canvas.restore();
        }

        // 卡片背景 squircle r=8 BG_COLOR alpha×0.88
        SkiaRenderer.drawSquircle(canvas, renderX, y, renderW, cardH, NITRO_CARD_RADIUS,
                SkiaRenderer.multiplyAlpha(0x78000000, alpha * 0.88f));

        // Shadow：DropShadowOnly(0,0,6,6)（Nitro 用全宽 cardW 画，避免 Scale 动画时投影被裁）
        if (nitroCardShadowOn()) {
            SkiaRenderer.drawSquircle(canvas, renderX, y, cardW, cardH, NITRO_CARD_RADIUS,
                    0, paint -> paint.setImageFilter(ImageFilter.makeDropShadowOnly(0, 0, 6, 6,
                            SkiaRenderer.multiplyAlpha(0xA0000000, alpha))));
        }

        // 左侧 accent：3.5 × (cardH - PAD_Y×2)，圆角 1.75，类型色
        float accentX = renderX + NITRO_CARD_PAD_X;
        float accentY = y + NITRO_CARD_PAD_Y;
        int typeColor = n.getType().getNitroColor().getRGB();
        SkiaRenderer.drawRRect(canvas, accentX, accentY, NITRO_CARD_ACCENT_W,
                cardH - NITRO_CARD_PAD_Y * 2f, NITRO_CARD_ACCENT_W / 2f,
                SkiaRenderer.multiplyAlpha(typeColor, alpha));

        // title（cap-top = y + PAD_Y → baseline += capHeight；白 0.95）
        float textX = accentX + NITRO_CARD_ACCENT_W + NITRO_CARD_ACCENT_GAP;
        float titleBase = y + NITRO_CARD_PAD_Y + titleFont.getMetrics().getCapHeight();
        SkiaRenderer.drawString(canvas, n.nitroTitle(), textX, titleBase, titleFont,
                ((int) (255f * alpha * 0.95f) << 24) | 0xFFFFFF);

        // message（cap-top = y + PAD_Y + titleH + 2；灰(200,200,200) 0.82）
        float msgCapTop = y + NITRO_CARD_PAD_Y + titleFont.getMetrics().getCapHeight() + 2f;
        float msgBase = msgCapTop + messageFont.getMetrics().getCapHeight();
        SkiaRenderer.drawString(canvas, n.getMessage(), textX, msgBase, messageFont,
                ((int) (255f * alpha * 0.82f) << 24) | 0xC8C8C8);

        // Queue Badge：右下角 "+N"（pendingCount = 该通知后面排队的条数）
        if (nitroCardBadgeOn() && pendingCount > 0) {
            String badgeText = "+" + pendingCount;
            float badgeW = SkiaRenderer.getStringWidth(badgeText, messageFont) + 8f;
            float badgeH = messageFont.getMetrics().getCapHeight() + 4f;
            float badgeX = renderX + cardW - badgeW - 6f;
            float badgeY = y + cardH - badgeH - 5f;

            SkiaRenderer.drawRRect(canvas, badgeX, badgeY, badgeW, badgeH, badgeH / 2f,
                    SkiaRenderer.multiplyAlpha(0x78000000, alpha * 0.72f));
            float badgeBase = badgeY + 2f + messageFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, badgeText,
                    badgeX + (badgeW - SkiaRenderer.getStringWidth(badgeText, messageFont)) / 2f,
                    badgeBase, messageFont,
                    ((int) (255f * alpha * 0.85f) << 24) | 0xAAAAAA);
        }
    }

    /**
     * OneConfig 样式 —— Epsilon 两段式绘制：
     * - drawW = w × grow：宽度生长（GROW 阶段只有 accent 色块）
     * - content：背景/图标/文字 alpha（CONTENT 阶段淡入），accent 块高 = BAR_H→INNER_H 反向收缩
     * - accent 宽 = drawW × keepProgress（KeepTime 细条与生长色块合一）
     */
    private static void drawOneConfig(Canvas canvas, Notification n, float x, float y, float w,
                                      Font font, int theme, Image backdrop, int fbW, int fbH) {
        float grow = n.getGrow();
        float content = n.getContent();
        float drawW = w * grow;
        if (drawW <= 0.5f) return;

        int bg = SkiaRenderer.multiplyAlpha(GRAY_700, content);
        int borderLight = SkiaRenderer.multiplyAlpha(BORDER_LIGHT, content);
        int white80 = SkiaRenderer.multiplyAlpha(WHITE_80, content);
        int accent = theme;

        // 0. 投影（宽度随 grow；可开关）
        if (shadowOn()) {
            drawShadow(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, grow);
        }

        // 0.5 backdrop blur（alpha 随 content —— 生长阶段是实心 accent 条，无需模糊；半径可调）
        if (backdrop != null && fbW > 0 && fbH > 0 && content > 0.01f) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius(), content);
            canvas.restore();
        }

        // 1~3. 胶囊底（alpha 随 content）
        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, bg);
        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, drawW + 2f, OUTER_H, RADIUS, borderLight);
        SkiaRenderer.drawRRect(canvas, x, y, drawW, INNER_H, RADIUS, bg);

        // 4. accent 块：底对齐，高 = BAR_H + (INNER_H-BAR_H)×(1-content)（Epsilon accent 收缩），
        //    宽 = drawW × keepProgress（KeepTime 时间条合一）
        float accentH = BAR_H + (INNER_H - BAR_H) * (1f - content);
        float barW = drawW * Math.min(n.getProgress(), 1f);
        if (barW > 0.5f) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x, y, drawW, INNER_H, RADIUS, ClipMode.INTERSECT);
            SkiaRenderer.drawRect(canvas, x, y + INNER_H - accentH, barW, accentH, accent);
            canvas.restore();
        }

        // 5~6. 内容（图标+文字，alpha 随 content，clip 到已生长宽度内）
        if (content > 0.01f) {
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x, y, drawW, INNER_H, RADIUS, ClipMode.INTERSECT);
            float cy = y + (INNER_H - BAR_H) / 2f;
            OneConfigIcon.draw(canvas, n.getType().getIcon(),
                    x + PAD, cy - ICON_SIZE / 2f, ICON_SIZE, ICON_SIZE, white80);
            SkiaRenderer.drawString(canvas, n.displayMessage(), x + TEXT_X,
                    cy + font.getMetrics().getCapHeight() / 2f, font, white80);
            canvas.restore();
        }
    }

    /**
     * NavenAlpha 样式（来自 Eastern 项目）：drawShadow + 圆角黑底 (0,0,0,100) + 12px 纯文字，
     * 圆角 = fontSize/4（与 ArrayList 视觉一致），alpha 随 Beta 的 content 动画。
     */
    private static void drawNavenAlpha(Canvas canvas, Notification n, float x, float y, float w, Font unused) {
        float alpha = n.getContent() * n.getGrow();
        if (alpha <= 0.01f) return;
        Font font = SkiaFontManager.getMedium(NAVENALPHA_FONT);
        if (font == null) return;

        if (shadowOn()) {
            drawShadow(canvas, x, y, w, NAVENALPHA_H, NAVENALPHA_RADIUS, alpha);
        }
        SkiaRenderer.drawRRect(canvas, x, y, w, NAVENALPHA_H, NAVENALPHA_RADIUS,
                ColorUtils.applyAlpha(0xFF000000, 100 / 255f * alpha));
        SkiaRenderer.drawString(canvas, n.displayMessage(), x + 6f,
                y + NAVENALPHA_H / 2f + font.getMetrics().getCapHeight() / 2f,
                font, ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
    }

    /**
     * TangX 四式（来自 Eastern 项目，Xylitol 复刻）。
     * 单行布局：高 = 字体高度 + 6；进度条用 Beta 的 KeepTime 剩余进度（1 - getProgress）；
     * alpha 随 Beta 的 grow/content 动画（宽度生长 + 淡入）。
     * 预览时 previewAlpha ≥ 0 / previewProgress ≥ 0 覆盖动画值（新通知动画为 0 会看不见）。
     */
    private static void drawTangxStyle(Canvas canvas, Notification n, float x, float y,
                                       float w, float itemH, String mode) {
        drawTangxStyle(canvas, n, x, y, w, itemH, mode, -1f, -1f);
    }

    private static void drawTangxStyle(Canvas canvas, Notification n, float x, float y,
                                       float w, float itemH, String mode,
                                       float previewAlpha, float previewProgress) {
        Font xyFont = SkiaFontManager.getXyFont(TANGX_FONT_SIZE);
        if (xyFont == null) return;

        float grow = previewAlpha >= 0f ? 1f : n.getGrow();
        float alpha = previewAlpha >= 0f ? previewAlpha : n.getContent() * grow;
        if (alpha <= 0.01f) return;
        float drawW = w * grow;
        float h = itemH;

        // KeepTime 消耗进度（0→1）：Beta getProgress 是剩余（1→0），反转即可
        float percentage = previewProgress >= 0f ? previewProgress : Math.min(1f, 1f - n.getProgress());
        String message = n.displayMessage();
        int typeColor = n.getType().getTangxColor().getRGB();
        String icon = n.getType().getTangxIcon();

        canvas.save();
        canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(x - 2f, y - 2f, drawW + 4f, h + 4f));

        switch (mode) {
            // ── Lettuce：黑色背景 + 彩色进度条覆盖整个宽度 + 图标 + 文字单行 ──
            case "Lettuce" -> {
                int bg = ColorUtils.applyAlpha(0xFF000000, 70 / 255f * alpha);
                int fill = ColorUtils.applyAlpha(ColorUtils.interpolate(0xFF000000, typeColor, 0.65f), alpha);
                SkiaRenderer.drawRect(canvas, x, y, drawW, h, bg);
                SkiaRenderer.drawRect(canvas, x, y, drawW * percentage, h, fill);
                drawTangxIcon(canvas, n, x, y, h, xyFont, icon, typeColor, alpha, false);
            }
            // ── Naven：圆角彩色背景 + 白色文字单行 ──
            case "Naven" -> {
                int color = ColorUtils.applyAlpha(typeColor, alpha);
                SkiaRenderer.drawRRect(canvas, x, y, drawW, h, 4f, color);
                // Skia drawString 的 y 是基线，字形居中 = 中心 - (ascent+descent)/2
                float textY = y + h / 2f - (xyFont.getMetrics().getAscent() + xyFont.getMetrics().getDescent()) / 2f;
                SkiaRenderer.drawString(canvas, message, x + 6f, textY, xyFont,
                        ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
            }
            // ── Simple：黑色背景 + 左侧色条 + material 图标 + 文字单行 ──
            case "Simple" -> {
                SkiaRenderer.drawRect(canvas, x, y, drawW, h, ColorUtils.applyAlpha(0xFF000000, 76 / 255f * alpha));
                SkiaRenderer.drawRect(canvas, x, y, 1f, h, ColorUtils.applyAlpha(typeColor, alpha));
                drawTangxIcon(canvas, n, x, y, h, xyFont, "\uEBF8", 0xFFFFFFFF, alpha, true);
            }
            // ── Xylitol（默认）：黑底 + 底部 1px 进度条 + 彩色图标 + 白字 ──
            default -> {
                SkiaRenderer.drawRect(canvas, x, y, drawW, h, ColorUtils.applyAlpha(0xFF000000, 100 / 255f * alpha));
                SkiaRenderer.drawRect(canvas, x, y + h - 1f, drawW * percentage, 1f,
                        ColorUtils.applyAlpha(typeColor, alpha));
                drawTangxIcon(canvas, n, x, y, h, xyFont, icon, typeColor, alpha, false);
            }
        }
        canvas.restore();
    }

    /** 图标 + 文字（TangX 公式：图标左侧垂直居中，文字在图标右侧垂直居中） */
    private static void drawTangxIcon(Canvas canvas, Notification n, float x, float y, float h,
                                      Font xyFont, String icon, int iconColor, float alpha,
                                      boolean material) {
        Font iconFont = material
                ? SkiaFontManager.getXyMaterial(TANGX_FONT_SIZE)
                : SkiaFontManager.getXyIcon(TANGX_FONT_SIZE);
        if (iconFont == null) return;

        // Skia drawString 的 y 是基线：字形区域 = [baseline+ascent, baseline+descent]
        // 垂直居中 = baseline = y + h/2 - (ascent + descent) / 2
        float iconX = x + 5f;
        float iconY = y + h / 2f - (iconFont.getMetrics().getAscent() + iconFont.getMetrics().getDescent()) / 2f;
        SkiaRenderer.drawString(canvas, icon, iconX, iconY, iconFont, ColorUtils.applyAlpha(iconColor, alpha));

        float textX = iconX + SkiaRenderer.getStringWidth(icon, iconFont) + 5f;
        float textY = y + h / 2f - (xyFont.getMetrics().getAscent() + xyFont.getMetrics().getDescent()) / 2f;
        SkiaRenderer.drawString(canvas, n.displayMessage(), textX, textY, xyFont,
                ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
    }

    /** 通知投影：黑色圆角矩形 + 高斯模糊，裁掉本体区域只留外扩光晕（半径可调） */
    private static void drawShadow(Canvas canvas, float x, float y, float w, float h, float r, float alpha) {
        int color = SkiaRenderer.multiplyAlpha(SHADOW_COLOR, alpha);
        float sb = shadowRadius();
        try (Paint paint = new Paint()) {
            paint.setColor(color);
            paint.setImageFilter(ImageFilter.makeBlur(sb, sb, FilterTileMode.DECAL));
            canvas.save();
            SkiaRenderer.clipRRect(canvas, x - SHADOW_SPREAD, y - SHADOW_SPREAD,
                    w + 2f * SHADOW_SPREAD, h + 2f * SHADOW_SPREAD, r + SHADOW_SPREAD, ClipMode.DIFFERENCE);
            canvas.drawRRect(RRect.makeXYWH(x - SHADOW_SPREAD, y - SHADOW_SPREAD,
                    w + 2f * SHADOW_SPREAD, h + 2f * SHADOW_SPREAD, r + SHADOW_SPREAD), paint);
            canvas.restore();
        }
    }

    // ==================== EditHUD 预览渲染 ====================

    /** EditHUD 预览框真实尺寸：与 renderPreview 画的内容严格一致，保证框完整圈住预览 */
    public static float previewWidth() {
        return previewWidth("OneConfig");
    }

    public static float previewWidth(String mode) {
        if (isIsland(mode)) return NitroDynamicIsland.previewWidth();
        Notification probe = new Notification(NotificationType.SUCCESS, "Module Enabled", 3000L);
        Font font = SkiaFontManager.getInterMedium(FONT_SIZE);
        if (font == null) return 120f;
        float w = Math.max(notificationWidth(probe, font, mode),
                notificationWidth(new Notification(NotificationType.ERROR, "Module Disabled", 3000L), font, mode));
        // NitroCard Slide 动画预览偏移余量（左滑入 30px）
        if (isNitroCard(mode) && "Slide".equals(nitroCardAnimStyle())) w += 30f;
        // +2f：OneConfig 胶囊 1px 双层描边外扩
        return Math.max(w, 110f) + ("OneConfig".equals(mode) ? 2f : 0f);
    }

    public static float previewHeight() {
        return previewHeight("OneConfig");
    }

    public static float previewHeight(String mode) {
        if (isIsland(mode)) return NitroDynamicIsland.previewHeight();
        // 两条通知 + 堆叠间距 + 上下各 5px 边距（同 renderPreview 布局）
        return 2f * itemHeight(mode) + itemGap(mode) + 10f;
    }

    /** 兼容旧签名 */
    public static void renderPreview(Canvas canvas, float x, float y, float w, float h, float alpha,
                                     boolean topToBottom, float scale) {
        renderPreview(canvas, x, y, w, h, alpha, topToBottom, scale, "OneConfig");
    }

    /** EditHUD 预览（与实际通知完全同款绘制，静态无动画；scale 与实际渲染同步） */
    public static void renderPreview(Canvas canvas, float x, float y, float w, float h, float alpha,
                                     boolean topToBottom, float scale, String mode) {
        // 灵动岛预览：静态岛（logo 条 + 展开胶囊）
        if (isIsland(mode)) {
            canvas.save();
            canvas.translate(x, y);
            canvas.scale(scale, scale);
            canvas.translate(-x, -y);
            NitroDynamicIsland.drawPreview(canvas, x, y + 5f, alpha);
            canvas.restore();
            return;
        }

        Font font = SkiaFontManager.getInterMedium(FONT_SIZE);
        if (font == null) return;

        float itemH = itemHeight(mode);
        float gap = itemGap(mode);

        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        canvas.translate(-x, -y);

        if (topToBottom) {
            drawPreview(canvas, x + 1f, y + 5, "Module Enabled", NotificationType.SUCCESS, alpha, font, itemH, mode);
            drawPreview(canvas, x + 1f, y + 5 + itemH + gap, "Module Disabled", NotificationType.ERROR, alpha * 0.7f, font, itemH, mode);
        } else {
            drawPreview(canvas, x + 1f, y + h - itemH - 5, "Module Enabled", NotificationType.SUCCESS, alpha, font, itemH, mode);
            drawPreview(canvas, x + 1f, y + h - 2 * itemH - gap - 5, "Module Disabled", NotificationType.ERROR, alpha * 0.7f, font, itemH, mode);
        }

        canvas.restore();
    }

    private static void drawPreview(Canvas canvas, float x, float y, String message, NotificationType type,
                                    float alpha, Font font, float itemH, String mode) {
        if (alpha <= 0.01f) return;

        // Nitro Generic：单行 title+message（静态 factor=1）
        if (isNitroGeneric(mode)) {
            Notification probe = new Notification(type, message, 3000L);
            drawNitroGeneric(canvas, probe, x, y, notificationWidth(probe, font, mode), itemH, 1f);
            return;
        }
        // NitroCard：卡片（静态 alpha；第二条 pending=1 演示 Queue Badge）
        if (isNitroCard(mode)) {
            Notification probe = new Notification(type, message, 3000L);
            int pending = type == NotificationType.ERROR ? 1 : 0;
            drawNitroCard(canvas, probe, x, y, notificationWidth(probe, font, mode), itemH, alpha, pending, null, 0, 0);
            return;
        }

        if ("NavenAlpha".equals(mode)) {
            Font f = SkiaFontManager.getMedium(NAVENALPHA_FONT);
            if (f == null) return;
            if (shadowOn()) {
                drawShadow(canvas, x, y, previewWidth(mode), NAVENALPHA_H, NAVENALPHA_RADIUS, alpha);
            }
            SkiaRenderer.drawRRect(canvas, x, y, previewWidth(mode), NAVENALPHA_H, NAVENALPHA_RADIUS,
                    ColorUtils.applyAlpha(0xFF000000, 100 / 255f * alpha));
            SkiaRenderer.drawString(canvas, message, x + 6f,
                    y + NAVENALPHA_H / 2f + f.getMetrics().getCapHeight() / 2f,
                    f, ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
            return;
        }
        if (isTangx(mode)) {
            // TangX 预览：满 alpha + 60% 进度（新通知动画值为 0 会看不见）
            Notification preview = new Notification(type, message, 3000L);
            drawTangxStyle(canvas, preview, x, y, notificationWidth(preview, font, mode), itemH, mode, alpha, 0.6f);
            return;
        }

        float w = Math.max(notificationWidth(new Notification(type, message, 3000L), font, mode), 110f);

        int bg = SkiaRenderer.multiplyAlpha(GRAY_700, alpha);
        int borderLight = SkiaRenderer.multiplyAlpha(BORDER_LIGHT, alpha);
        int white80 = SkiaRenderer.multiplyAlpha(WHITE_80, alpha);
        int accent = SkiaRenderer.multiplyAlpha(themeColor(), alpha);

        if (shadowOn()) {
            drawShadow(canvas, x - 1f, y - 1f, w + 2f, OUTER_H, RADIUS, alpha);
        }

        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, w + 2f, OUTER_H, RADIUS, bg);
        SkiaRenderer.drawRRect(canvas, x - 1f, y - 1f, w + 2f, OUTER_H, RADIUS, borderLight);
        SkiaRenderer.drawRRect(canvas, x, y, w, INNER_H, RADIUS, bg);

        // 时间条示意（60% 进度）
        canvas.save();
        SkiaRenderer.clipRRect(canvas, x, y, w, INNER_H, RADIUS, ClipMode.INTERSECT);
        SkiaRenderer.drawRect(canvas, x, y + INNER_H - BAR_H, w * 0.6f, BAR_H, accent);
        canvas.restore();

        float cy = y + (INNER_H - BAR_H) / 2f;
        OneConfigIcon.draw(canvas, type.getIcon(),
                x + PAD, cy - ICON_SIZE / 2f, ICON_SIZE, ICON_SIZE, white80);
        SkiaRenderer.drawString(canvas, message, x + TEXT_X,
                cy + font.getMetrics().getCapHeight() / 2f, font, white80);
    }
}
