package com.eastern.module.impl.hud.notification;

import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;

import java.util.PriorityQueue;

/**
 * Nitro DynamicIsland 灵动岛（Nitro 视觉基因 + Opal 架构优化版）。
 * <p>
 * 【Nitro 保留】
 * - 常驻 logo 条（"N | Release"，与 Watermark Russian logo 同构），通知展开时淡出
 * - CIRC_OUT 300ms 动画族、收起末段弹跳 ×1.15、通知切换弹跳
 * - 3000ms 自动收起 → 400ms 等待 → 优先级队列（ERROR 3 > WARNING 2 > INFO 1 > DEFAULT 0）
 * - 图标块（类型色 squircle r=11 + WILD_FONT "t" 闪电居中）
 * <p>
 * 【Opal 架构优化（用户许可：展开页重设计）】
 * - 统一行布局：所有通知行同尺寸（[图标22×22][title bold][subtitle 灰白]），行高 30 —— 修复"一条大一条小"
 * - 尺寸自适应：目标宽 = max(基础宽, 最长行宽)，目标高 = PAD + rows×行高 + PAD；
 *   width/height 独立动画平滑到目标（Opal 四动画模式，250~300ms），无需三态手动插值
 * - 溢出保护：同屏最多 5 行（MAX_ROWS），超出的模块开关通知直接丢弃 —— 修复"一直开关导致溢出"
 * - 背景：squircle r=13 + backdrop blur + 0x80090909 深灰半透明（Opal renderIslandBackground 配方，
 *   替换 Nitro 纯黑 50% 胶囊）+ 内容 scissor 裁剪（收起动画中行不溢出岛外）
 * <p>
 * 字号 ×0.5（SkiaFontRenderer 语义）；y 为 cap-top 语义 → baseline = capTop + capHeight；
 * 图标字体（元数据缺失）用 measureText 实测墨迹 bounds 居中。
 */
public final class NitroDynamicIsland {

    // ===== 尺寸常量 =====
    private static final float COLLAPSED_WIDTH = 80f;      // 收起动画中间态（Nitro）
    private static final float COLLAPSED_HEIGHT = 25f;
    private static final float BASE_WIDTH = 180f;          // 展开基础宽（Nitro EXPANDED_WIDTH）
    private static final float ISLAND_R = 13f;             // 岛圆角（Opal roundedRect r=13）
    private static final float PAD_Y = 6f;                 // 岛内上下 padding
    private static final float PAD_X = 8f;                 // 行左 padding
    private static final float ROW_H = 30f;                // 统一行高（图标 22 + 上下 4）
    private static final float ROW_ICON = 22f;             // 行图标块 22×22
    private static final float ROW_ICON_R = 11f;
    private static final float MAX_ROWS = 5f;              // 同屏最大行数（溢出保护）
    private static final float LOGO_H = 20f;               // 空闲态 logo 条高（Nitro 常驻态原版）
    private static final float LOGO_R = 6f;
    /** 自动收起延迟（Nitro 原版 3000ms；由 NotificationModule 的 Keep Time 设置驱动） */
    private long displayMs = 3000L;
    private static final long WAIT_MS = 400L;              // 收起完成后的队列等待

    // ===== 字号（Nitro ×0.5）=====
    private static final float LOGO_ICON_SIZE = 26f * 0.5f;   // NITRO_ICON 26
    private static final float MAIN_SIZE = 18f * 0.5f;        // MISANS 18
    private static final float TITLE_SIZE = 16f * 0.5f;       // MISANS_BOLD 16（行 title）
    private static final float SUBTITLE_SIZE = 16f * 0.5f;    // NUNITO_SANS 16（行 subtitle）
    private static final float WILD_SIZE = 18f * 0.5f;        // WILD_FONT 18（闪电）

    // ===== Opal 背景（renderIslandBackground 配方）=====
    private static final int ISLAND_BG = 0x80090909;       // Opal 深灰半透明 (9,9,9,128)

    // ===== 动画（Nitro CIRC_OUT 300ms 族 + Opal 四尺寸动画模式）=====
    private final Animation widthAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation heightAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation contentFadeAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation bounceAnimation = new Animation(Easings.CIRC_OUT, 300);
    private final Animation switchAnimation = new Animation(Easings.CIRC_OUT, 300);
    /** 行数动画（行数变化时高度平滑，目标即实际行数） */
    private final Animation heightAnim = new Animation(Easings.CIRC_OUT, 300);

    // ===== 队列状态机 =====
    private final PriorityQueue<Notification> notificationQueue = new PriorityQueue<>(
            (a, b) -> Integer.compare(getPriority(a.getType()), getPriority(b.getType())));
    /** 显示行（每条独立 keepTime，到时各自移除） */
    private final java.util.List<Notification> currentList = new java.util.ArrayList<>();
    /** 每行的加入时刻（与 currentList 同步索引；独立计时用） */
    private final java.util.List<Long> rowTimes = new java.util.ArrayList<>();
    private long displayTime;
    private boolean shouldExpand;
    private boolean isWaitingToExpand;
    private boolean isProcessingQueue;
    private boolean isSwitching;
    private long waitStartTime;

    // 渲染帧位置缓存
    private float x, y, width, height;

    /* ==================== 公共 API ==================== */

    /**
     * showNotification（独立计时机制）：
     * - 空闲：开组展开，该行独立计时
     * - 显示中：追加新行同屏（行数动画增长），新行自己的 keepTime；超 MAX_ROWS 丢弃
     * - 收起中：入优先级队列，收起完成后取队首开新组
     */
    public synchronized void send(Notification notification) {
        if (shouldExpand && !currentList.isEmpty()) {
            if (currentList.size() < MAX_ROWS) {
                currentList.add(notification);
                rowTimes.add(System.currentTimeMillis());
            }
            // 超过 MAX_ROWS：丢弃（模块开关通知不重要，防溢出）
        } else if (currentList.isEmpty() && notificationQueue.isEmpty()) {
            currentList.add(notification);
            rowTimes.add(System.currentTimeMillis());
            displayTime = System.currentTimeMillis();
            shouldExpand = true;
            isSwitching = false;
        } else {
            notificationQueue.offer(notification);
        }
    }

    /** 队列是否空闲（无显示行 + 无排队） */
    public synchronized boolean isIdle() {
        return currentList.isEmpty() && notificationQueue.isEmpty();
    }

    /** 设置显示时长（NotificationModule 的 Keep Time 设置，毫秒；每行独立计时用） */
    public synchronized void setDisplayMs(long displayMs) {
        this.displayMs = Math.max(100L, displayMs);
    }

    /* ==================== 状态机（每行独立 keepTime，到时移除） ==================== */

    private void updateAnimations() {
        long currentTime = System.currentTimeMillis();

        // ---- 独立计时：每行按自己的加入时刻判定过期，到时移除（高度动画平滑收缩）----
        for (int i = currentList.size() - 1; i >= 0; i--) {
            if (currentTime - rowTimes.get(i) > displayMs) {
                currentList.remove(i);
                rowTimes.remove(i);
            }
        }

        // ---- 组空且无排队：收起回 logo 条（Nitro 收起弹跳保留）----
        if (currentList.isEmpty() && notificationQueue.isEmpty()) {
            if (shouldExpand) {
                shouldExpand = false;   // 触发收起动画
            }
        } else {
            shouldExpand = true;        // 有行显示：保持展开（新行加入时高度动画增长）
            displayTime = currentTime;  // 供收起判定路径使用（组空后立即收起）
        }

        // 目标尺寸（Opal 四动画：宽高随剩余行数自适应；行移除时高度平滑收缩）
        float rows = Math.max(1, currentList.size());
        float targetW = shouldExpand ? Math.max(BASE_WIDTH, contentWidth()) : COLLAPSED_WIDTH;
        float targetH = shouldExpand ? PAD_Y * 2f + rows * ROW_H : COLLAPSED_HEIGHT;
        widthAnimation.animate(targetW);
        heightAnimation.animate(targetH);
        heightAnim.animate(rows);
        contentFadeAnimation.animate(shouldExpand ? 1f : 0f);
        bounceAnimation.animate(!shouldExpand && widthAnimation.getValue() < COLLAPSED_WIDTH + 15f ? 1f : 0f);
        switchAnimation.animate(!currentList.isEmpty() ? 1f : 0f);

        // 收起末段：等 400ms → 队列有货取队首开新组（Nitro WAIT_MS 结构保留）
        if (!shouldExpand && widthAnimation.getValue() < COLLAPSED_WIDTH + 15f) {
            if (!isProcessingQueue) {
                if (!isWaitingToExpand) {
                    isWaitingToExpand = true;
                    waitStartTime = System.currentTimeMillis();
                } else if (System.currentTimeMillis() - waitStartTime > WAIT_MS) {
                    isWaitingToExpand = false;
                    if (!notificationQueue.isEmpty()) {
                        processQueue();
                    }
                }
            }
        }
    }

    /** processQueue：取优先级最高的队首开新组（切换弹跳保留 Nitro 结构） */
    private void processQueue() {
        if (notificationQueue.isEmpty()) return;

        isProcessingQueue = true;
        Notification next = notificationQueue.poll();
        if (next != null) {
            isSwitching = true;
            switchAnimation.setValue(1f);
            currentList.clear();
            rowTimes.clear();
            currentList.add(next);
            rowTimes.add(System.currentTimeMillis());
            displayTime = System.currentTimeMillis();
            shouldExpand = true;
        }
        isProcessingQueue = false;
    }

    /** 展开态内容需要宽度（最长行：PAD_X + 图标22 + 6 + titleW + 5 + subtitleW + 12） */
    private float contentWidth() {
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", TITLE_SIZE);
        Font subtitleFont = SkiaFontManager.getFont("nitro-nunito", SUBTITLE_SIZE);
        if (titleFont == null || subtitleFont == null) return BASE_WIDTH;

        float max = 0f;
        for (Notification n : currentList) {
            float w = PAD_X + ROW_ICON + 6f
                    + SkiaRenderer.getStringWidth(n.nitroTitle(), titleFont)
                    + 5f + SkiaRenderer.getStringWidth(n.getMessage(), subtitleFont) + 12f;
            max = Math.max(max, w);
        }
        return max;
    }

    /* ==================== 渲染 ==================== */

    /**
     * 岛渲染（每帧调用）：
     * - 空闲态（无显示组且动画收敛）：Nitro 原版常驻 logo 条（logoWidth×20 squircle r6 + BG_COLOR）
     * - 活跃态（展开/收起中）：Opal 岛背景（squircle r13 + backdrop blur + 0x80090909）+ 内容行
     *
     * @param centerX     岛中心 X（Eastern 锚点）
     * @param anchorY     岛顶部 Y
     * @param backdrop    背景模糊快照（null = Blur 设置关闭或无 surface）
     * @param blurRadius  blur 半径（NotificationModule 基类 Blur Radius 设置）
     * @param shadowOn    投影开关（基类 Shadow 设置）
     * @param shadowSigma 投影模糊半径（基类 Shadow Radius 设置）
     */
    public synchronized void render(Canvas canvas, float centerX, float anchorY,
                                    Image backdrop, int fbW, int fbH,
                                    float blurRadius, boolean shadowOn, float shadowSigma) {
        updateAnimations();

        float contentFade = contentFadeAnimation.getValue();
        boolean idle = currentList.isEmpty() && contentFade < 0.01f;

        if (idle) {
            // ---- 空闲态：Nitro 原版常驻 logo 条（logoWidth×20 r6，含可选 blur/shadow 设置）----
            drawIdleLogoBar(canvas, centerX, anchorY, backdrop, fbW, fbH,
                    blurRadius, shadowOn, shadowSigma);
            this.x = centerX;
            this.y = anchorY;
            this.width = logoBarWidth();
            this.height = LOGO_H;
            return;
        }

        // ---- 活跃态尺寸（Opal 四动画 + Nitro 弹跳叠加）----
        float currentWidth = widthAnimation.getValue();
        float currentHeight = heightAnimation.getValue();
        // 收起末段弹跳 ×1.15（Nitro bounce）
        float bounce = bounceAnimation.getValue();
        if (bounce > 0.01f) {
            float bounceScale = 1f + 0.15f * bounce;
            currentWidth *= bounceScale;
            currentHeight *= bounceScale;
        }
        // 切换弹跳（Nitro switch：一帧生命周期结构）
        if (isSwitching && !notificationQueue.isEmpty()) {
            float switchProgress = switchAnimation.getValue();
            if (switchProgress >= 1f) {
                isSwitching = false;
                switchAnimation.setValue(0f);
            } else {
                float switchScale = 1f + 0.15f * (1f - Math.abs(switchProgress - 0.5f) * 2f);
                currentWidth *= switchScale;
                currentHeight *= switchScale;
            }
        }

        this.x = centerX;
        this.y = anchorY;
        this.width = currentWidth;
        this.height = currentHeight;

        // ---- 岛背景（Opal 配方：blur + 深灰半透明，squircle r13）----
        float ix = centerX - currentWidth / 2f;
        if (currentWidth > 1f && currentHeight > 1f) {
            // 投影（基类 Shadow 设置；DIFFERENCE clip 挖空本体只留光晕，Eastern drawShadow 同款）
            if (shadowOn) {
                try (io.github.humbleui.skija.Paint sp = new io.github.humbleui.skija.Paint()) {
                    sp.setColor(0x66000000);
                    sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
                            shadowSigma, shadowSigma, io.github.humbleui.skija.FilterTileMode.DECAL));
                    canvas.save();
                    SkiaRenderer.clipSquircle(canvas, ix - 2f, anchorY - 2f,
                            currentWidth + 4f, currentHeight + 4f, ISLAND_R + 2f,
                            io.github.humbleui.skija.ClipMode.DIFFERENCE);
                    SkiaRenderer.drawSquircle(canvas, ix - 2f, anchorY - 2f,
                            currentWidth + 4f, currentHeight + 4f, ISLAND_R + 2f, 0x66000000);
                    canvas.restore();
                }
            }
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, ix, anchorY, currentWidth, currentHeight, ISLAND_R,
                    io.github.humbleui.skija.ClipMode.INTERSECT);
            if (backdrop != null && fbW > 0 && fbH > 0) {
                BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius, 1f);
            }
            SkiaRenderer.drawSquircle(canvas, ix, anchorY, currentWidth, currentHeight, ISLAND_R, ISLAND_BG);
            canvas.restore();
        }
    }

    /** logo 条宽度（"N"+6+" | "+type+6，Nitro logoWidth 公式） */
    private static float logoBarWidth() {
        Font logo = SkiaFontManager.getFont("nitro-icon", LOGO_ICON_SIZE);
        Font main = SkiaFontManager.getFont("nitro-misans", MAIN_SIZE);
        if (logo == null || main == null) return 90f;
        return SkiaRenderer.getStringWidth("N", logo) + 6f
                + SkiaRenderer.getStringWidth(" | ", main)
                + SkiaRenderer.getStringWidth("Release", main) + 6f;
    }

    /**
     * 空闲态常驻 logo 条（Nitro 原版 1:1）：squircle(logoWidth×20, r=6, BG_COLOR) + "N | Release"。
     * 接入基类 Blur/Shadow 设置（可选 backdrop blur + 投影光晕）。
     */
    private void drawIdleLogoBar(Canvas canvas, float centerX, float y,
                                 Image backdrop, int fbW, int fbH,
                                 float blurRadius, boolean shadowOn, float shadowSigma) {
        Font logo = SkiaFontManager.getFont("nitro-icon", LOGO_ICON_SIZE);
        Font main = SkiaFontManager.getFont("nitro-misans", MAIN_SIZE);
        if (logo == null || main == null) return;

        String type = "Release";   // Nitro: isDevMode ? "Nightly" : "Release"
        float qWidth = SkiaRenderer.getStringWidth("N", logo);
        float separatorWidth = SkiaRenderer.getStringWidth(" | ", main);
        float typeWidth = SkiaRenderer.getStringWidth(type, main);
        float logoWidth = qWidth + 6f + separatorWidth + typeWidth + 6f;
        float startX = centerX - logoWidth / 2f;

        // 投影（基类 Shadow 设置）
        if (shadowOn) {
            try (io.github.humbleui.skija.Paint sp = new io.github.humbleui.skija.Paint()) {
                sp.setColor(0x66000000);
                sp.setImageFilter(io.github.humbleui.skija.ImageFilter.makeBlur(
                        shadowSigma, shadowSigma, io.github.humbleui.skija.FilterTileMode.DECAL));
                canvas.save();
                SkiaRenderer.clipSquircle(canvas, startX - 2f, y - 2f,
                        logoWidth + 4f, LOGO_H + 4f, LOGO_R + 2f,
                        io.github.humbleui.skija.ClipMode.DIFFERENCE);
                SkiaRenderer.drawSquircle(canvas, startX - 2f, y - 2f,
                        logoWidth + 4f, LOGO_H + 4f, LOGO_R + 2f, 0x66000000);
                canvas.restore();
            }
        }

        // 背景：squircle r6 + BG_COLOR（+ 可选 backdrop blur，基类 Blur 设置）
        canvas.save();
        SkiaRenderer.clipSquircle(canvas, startX, y, logoWidth, LOGO_H, LOGO_R,
                io.github.humbleui.skija.ClipMode.INTERSECT);
        if (backdrop != null && fbW > 0 && fbH > 0) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius, 1f);
        }
        SkiaRenderer.drawSquircle(canvas, startX, y, logoWidth, LOGO_H, LOGO_R, NitroTheme.BG_COLOR);
        canvas.restore();

        // "N"（图标字体元数据缺失 → 实测墨迹 bounds 居中；Nitro startX+=6, startY+=4）
        float textX = startX + 6f;
        SkiaRenderer.drawString(canvas, "N", textX,
                iconBaselineCentered(logo, "N", y + LOGO_H / 2f), logo,
                NitroTheme.getClientColor(1));
        textX += qWidth;
        // " | "（Nitro cap-top = 条顶+6.5）
        float textBase = capTopToBaseline(main, y + 4f + 2.5f);
        SkiaRenderer.drawString(canvas, " | ", textX, textBase, main, 0xFF808080);
        textX += separatorWidth;
        // type 逐字符主题渐变（drawStringWithFade 无 color 参数语义）
        drawFadeText(canvas, type, textX, textBase, main, 1f);
    }

    /**
     * 内容绘制（统一行布局，Opal scissor 裁剪）：由 NotificationModule 每帧调用。
     * 每行：[图标块22×22 类型色+闪电] [title bold 白] [subtitle 灰白]，行高 30 统一。
     */
    public synchronized void renderContent(Canvas canvas, float centerX) {
        float contentFade = contentFadeAnimation.getValue();
        if (contentFade <= 0.01f || currentList.isEmpty()) return;

        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", TITLE_SIZE);
        Font subtitleFont = SkiaFontManager.getFont("nitro-nunito", SUBTITLE_SIZE);
        Font wildFont = SkiaFontManager.getFont("nitro-wild", WILD_SIZE);
        if (titleFont == null || subtitleFont == null) return;

        float ix = x - width / 2f;

        // scissor 到岛内（收起动画中行不溢出）
        canvas.save();
        canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(ix, y, width, height),
                io.github.humbleui.skija.ClipMode.INTERSECT);

        float rows = heightAnim.getValue();   // 行数动画（高度平滑联动）
        for (int i = 0; i < currentList.size() && i < (int) Math.ceil(rows); i++) {
            Notification n = currentList.get(i);
            float rowCY = y + PAD_Y + i * ROW_H + ROW_H / 2f;
            float rowAlpha = contentFade;
            // 新增行淡入：行 index 超出动画行数时 alpha 渐进（行数动画差值 → 尾行淡入）
            if (i >= (int) rows) {
                rowAlpha *= Math.max(0f, rows - (int) rows);
            }

            // 图标块 22×22 r=11 类型色 + 闪电居中（drawCenteredString 语义修复偏右）
            float iconX = ix + PAD_X;
            SkiaRenderer.drawSquircle(canvas, iconX, rowCY - ROW_ICON / 2f,
                    ROW_ICON, ROW_ICON, ROW_ICON_R,
                    SkiaRenderer.multiplyAlpha(n.getType().getNitroColor().getRGB(), rowAlpha));
            if (wildFont != null) {
                float tW = SkiaRenderer.getStringWidth("t", wildFont);
                SkiaRenderer.drawString(canvas, "t", iconX + (ROW_ICON - tW) / 2f,
                        iconBaselineCentered(wildFont, "t", rowCY), wildFont,
                        (int) (255f * rowAlpha) << 24 | 0xFFFFFF);
            }

            // title bold 白 + subtitle 灰白（同行，垂直居中 capHeight）
            float textX = iconX + ROW_ICON + 6f;
            float titleCap = rowCY - titleFont.getMetrics().getCapHeight() / 2f - 1f;
            SkiaRenderer.drawString(canvas, n.nitroTitle(), textX,
                    capTopToBaseline(titleFont, titleCap), titleFont,
                    (int) (255f * rowAlpha) << 24 | 0xFFFFFF);
            float titleW = SkiaRenderer.getStringWidth(n.nitroTitle(), titleFont);
            SkiaRenderer.drawString(canvas, n.getMessage(), textX + titleW + 5f,
                    capTopToBaseline(subtitleFont,
                            rowCY - subtitleFont.getMetrics().getCapHeight() / 2f - 1f),
                    subtitleFont, (int) (200f * rowAlpha) << 24 | 0xC8C8C8);
        }

        canvas.restore();
    }

    /* ==================== 工具（Nitro 字体语义换算） ==================== */

    /** Nitro cap-top → baseline（getHeight()=capHeight 推导，ModuleList 居中公式互证） */
    private static float capTopToBaseline(Font font, float capTop) {
        return capTop + font.getMetrics().getCapHeight();
    }

    /** 图标字体（元数据缺失）实测墨迹 bounds 居中 → baseline */
    private static float iconBaselineCentered(Font font, String glyph, float centerY) {
        io.github.humbleui.types.Rect b = font.measureText(glyph);
        return centerY - (b.getTop() + b.getBottom()) / 2f;
    }

    /** drawStringWithFade：逐字符 Theme 流动渐变（getClientColor(字符索引)） */
    private static void drawFadeText(Canvas canvas, String text, float x, float baseline,
                                     Font font, float alpha) {
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            SkiaRenderer.drawString(canvas, ch, x, baseline, font,
                    SkiaRenderer.multiplyAlpha(NitroTheme.getClientColor(i), alpha));
            x += SkiaRenderer.getStringWidth(ch, font);
        }
    }

    /** Nitro getPriority：ERROR 3 > WARNING 2 > INFO 1 > DEFAULT 0（SUCCESS 归 DEFAULT） */
    private static int getPriority(NotificationType type) {
        return switch (type) {
            case ERROR -> 3;
            case WARNING -> 2;
            case INFO -> 1;
            default -> 0;
        };
    }

    /** EditHUD 预览：岛背景 + 2 行演示（统一行布局） */
    public static void drawPreview(Canvas canvas, float x, float y, float alpha) {
        Font titleFont = SkiaFontManager.getFont("nitro-misans-bold", TITLE_SIZE);
        Font subtitleFont = SkiaFontManager.getFont("nitro-nunito", SUBTITLE_SIZE);
        Font wildFont = SkiaFontManager.getFont("nitro-wild", WILD_SIZE);
        if (titleFont == null || subtitleFont == null) return;

        float w = previewWidth();
        float h = PAD_Y * 2f + 2 * ROW_H;

        // 岛背景（Opal 配方静态版：无 blur，深灰半透明）
        SkiaRenderer.drawSquircle(canvas, x, y, w, h, ISLAND_R,
                SkiaRenderer.multiplyAlpha(ISLAND_BG, alpha));

        // 2 行演示（统一行布局）
        String[][] demo = {{"Module", "Enabled"}, {"Scaffold", "Disabled"}};
        NotificationType[] types = {NotificationType.SUCCESS, NotificationType.ERROR};
        for (int i = 0; i < 2; i++) {
            float rowCY = y + PAD_Y + i * ROW_H + ROW_H / 2f;
            float iconX = x + PAD_X;
            SkiaRenderer.drawSquircle(canvas, iconX, rowCY - ROW_ICON / 2f,
                    ROW_ICON, ROW_ICON, ROW_ICON_R,
                    SkiaRenderer.multiplyAlpha(types[i].getNitroColor().getRGB(), alpha));
            if (wildFont != null) {
                float tW = SkiaRenderer.getStringWidth("t", wildFont);
                SkiaRenderer.drawString(canvas, "t", iconX + (ROW_ICON - tW) / 2f,
                        iconBaselineCentered(wildFont, "t", rowCY), wildFont,
                        (int) (255f * alpha) << 24 | 0xFFFFFF);
            }
            float textX = iconX + ROW_ICON + 6f;
            float titleCap = rowCY - titleFont.getMetrics().getCapHeight() / 2f - 1f;
            SkiaRenderer.drawString(canvas, demo[i][0], textX,
                    capTopToBaseline(titleFont, titleCap), titleFont,
                    (int) (255f * alpha) << 24 | 0xFFFFFF);
            float titleW = SkiaRenderer.getStringWidth(demo[i][0], titleFont);
            SkiaRenderer.drawString(canvas, demo[i][1], textX + titleW + 5f,
                    capTopToBaseline(subtitleFont,
                            rowCY - subtitleFont.getMetrics().getCapHeight() / 2f - 1f),
                    subtitleFont, (int) (200f * alpha) << 24 | 0xC8C8C8);
        }
    }

    /** 预览尺寸（EditHUD 框：岛 2 行） */
    public static float previewWidth() {
        return BASE_WIDTH + 20f;   // 留出较长名字余量
    }

    public static float previewHeight() {
        return PAD_Y * 2f + 2 * ROW_H;
    }

    /** 当前帧命中（1:1 isHovering 语义） */
    public synchronized boolean isHovering(float mouseX, float mouseY) {
        return mouseX >= x - width / 2f && mouseX <= x + width / 2f
                && mouseY >= y && mouseY <= y + height;
    }
}
