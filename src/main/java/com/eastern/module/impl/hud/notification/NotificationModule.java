package com.eastern.module.impl.hud.notification;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.ModuleToggleEvent;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.impl.hud.HUDModule;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import net.minecraft.client.MinecraftClient;

import java.util.function.Consumer;

/**
 * 通知模块 —— 多样式统一引擎（方向感知堆叠）。
 * <p>
 * 方向感知（参考 ArrayList topHalf 判断）：
 * - 上半屏（getY < screenH/2）：通知向下堆叠
 * - 下半屏（getY >= screenH/2）：通知向上堆叠
 * <p>
 * 样式（notiMode）：
 * - OneConfig（默认）：本客户端原有胶囊样式
 * - NavenAlpha / Xylitol / Lettuce / Naven / Simple：来自 Eastern 项目（TangX 复刻）
 * - Nitro：Nitro GenericNotification 1:1（单行 title+message，LINEAR 450ms 中心展开，极淡底+投影）
 * - NitroCard：Nitro NotificationWidget 1:1（卡片+类型色 accent 条+Queue Badge，
 *   CIRC_OUT 350ms 入场 / QUAD_IN 250ms 退场，Fade/Slide/Scale 动画样式）
 * - DynamicIsland：Nitro DynamicIsland 灵动岛 1:1（顶部常驻 logo 条，通知到来展开胶囊：
 *   120×35↔180×40 尺寸动画+收起弹跳×1.15+优先级队列 ERROR>WARNING>INFO>DEFAULT，
 *   3000ms 自动收起 + 400ms 队列等待；岛位置跟随锚点可拖拽）
 */
public class NotificationModule extends HUDModule {

    // ========== 设置 ==========
    public final BoolValue moduleToggleNotify = new BoolValue("Module Toggle", true);
    public final NumberValue keepTime = new NumberValue("Keep Time", 3000F, 1000F, 10000F, 100F);
    public final NumberValue scale = new NumberValue("Scale", 1.0F, 0.5F, 2.0F, 0.05F);
    public final BoolValue ignoreClickGui = new BoolValue("Ignore ClickGui", true);
    public final ModeValue notiMode = new ModeValue("Style", "OneConfig",
            "OneConfig", "NavenAlpha", "Xylitol", "Lettuce", "Naven", "Simple",
            "Nitro", "NitroCard", "DynamicIsland");

    // ===== NitroCard 设置（Nitro NotificationWidget.java 1:1）=====
    public final NumberValue nitroCardFontSize = new NumberValue("Font Size", 17F, 12F, 24F, 1F,
            () -> notiMode.is("NitroCard"));
    public final ModeValue nitroCardAnim = new ModeValue("Animation", "Fade",
            () -> notiMode.is("NitroCard"), "Fade", "Slide", "Scale");
    public final BoolValue nitroCardBlur = new BoolValue("Blur", true, () -> notiMode.is("NitroCard"));
    public final BoolValue nitroCardShadow = new BoolValue("Shadow", true, () -> notiMode.is("NitroCard"));
    public final BoolValue nitroCardBadge = new BoolValue("Queue Badge", true, () -> notiMode.is("NitroCard"));

    // ========== 状态 ==========
    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public NotificationModule() {
        super("Notification", "Displays toggle and custom notifications on screen.",
                0.01f, 0.15f);
        setEnabled(true);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
        NotificationManager.clear();
    }

    // ========== 监听模块开关事件 ==========

    @EventTarget
    private void onModuleToggle(ModuleToggleEvent event) {
        if (!moduleToggleNotify.getValue()) return;

        com.eastern.module.Module module = event.getModule();

        if (module == this) return;

        if (ignoreClickGui.getValue() && module.getName().equalsIgnoreCase("ClickGui")) {
            return;
        }

        NotificationType type = event.isEnabled() ? NotificationType.SUCCESS : NotificationType.ERROR;
        // Nitro 语义 title+message（NotificationWidget onModuleToggle: send(name, "Enabled"/"Disabled")）；
        // 旧样式 displayMessage 拼回 "Name Enabled" 行为不变
        NotificationManager.post(type, module.getName(),
                event.isEnabled() ? "Enabled" : "Disabled", keepTime.getValue().longValue());
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient mc = event.client();
        if (mc == null || mc.getWindow() == null) return;
        // 与其他 HUD 模块同款限制：仅游戏内渲染（主菜单/设置界面等不画）
        if (mc.player == null || mc.world == null) return;
        if (mc.currentScreen != null) {
            if (mc.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;
            // 只在游戏内界面（聊天/ClickGUI/OneConfig）显示，主菜单/其他 Screen 不渲染
            if (!(mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(mc.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(mc.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        float screenW = mc.getWindow().getScaledWidth();
        float screenH = mc.getWindow().getScaledHeight();

        float windowScale = (float) mc.getWindow().getScaleFactor();
        float hudScale = getScale() * scale.getValue();

        // NavenAlpha 风格：锚点是左上角
        float dragX = getX(screenW);
        float dragY = getY(screenH);

        // 拖拽区域用于 clipPath
        float dragW = 200f;
        float dragH = screenH - dragY;

        // 灵动岛模式：Opal 式背景 blur（backdrop 捕获必须在 Skia 回调之外做 GL；
        // blur/shadow 均接基类 Blur/Shadow 设置 —— 空闲 logo 条与展开岛共用）
        boolean island = notiMode.is("DynamicIsland");
        if (island) {
            // Keep Time 设置驱动岛显示时长（Nitro 原版硬编码 3000ms）
            NotificationManager.island().setDisplayMs(keepTime.getValue().longValue());
        }
        boolean islandBlur = island && isBlurEnabled();
        io.github.humbleui.skija.Surface surface = islandBlur ? SkiaRenderer.getSurface() : null;
        io.github.humbleui.skija.Image islandBackdrop = islandBlur && surface != null
                ? com.eastern.util.skia.BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;
        final float islandBlurRadius = islandBlur ? getBlurRadius() : 14f;
        final boolean islandShadow = island && isShadowEnabled();
        final float islandShadowSigma = islandShadow ? getShadowRadius() : 0f;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(dragX, dragY);
            canvas.scale(hudScale, hudScale);
            canvas.translate(-dragX, -dragY);

            if (island) {
                // Nitro 灵动岛：岛中心 = EditHUD 框中心（Nitro 原版固定屏幕顶部中央，Eastern 适配锚点可拖拽）
                float centerX = dragX + NotificationManager.previewWidth("DynamicIsland") / 2f;
                NotificationManager.island().render(canvas, centerX, dragY, islandBackdrop, fbW, fbH,
                        islandBlurRadius, islandShadow, islandShadowSigma);
                NotificationManager.island().renderContent(canvas, centerX);
            } else {
                NotificationManager.render(canvas, dragX, dragY, dragW, dragH, screenH, notiMode.getValue());
            }

            canvas.restore();
        });

        if (islandBackdrop != null) islandBackdrop.close();
    }

    // ========== HUDModule 抽象实现（用于 HUDDesigner）==========

    @Override
    public float getHudWidth() {
        return NotificationManager.previewWidth(notiMode.getValue()) * getScale() * scale.getValue();
    }

    @Override
    public float getHudHeight() {
        return NotificationManager.previewHeight(notiMode.getValue()) * getScale() * scale.getValue();
    }

    @Override
    public float getDesignerLeft(float screenW) {
        return getX(screenW);
    }

    /**
     * 方向感知（与实际渲染 NotificationManager.render 的 topToBottom 判定一致）：
     * - 上半屏（锚点 getY < sh/2）：通知从锚点向下堆叠 → 锚点 = 框顶
     * - 下半屏（锚点 getY >= sh/2）：通知从锚点向上堆叠 → 锚点 = 框底
     */
    @Override
    public float getDesignerTop(float screenH) {
        float anchorY = getY(screenH);
        return anchorY < screenH / 2f ? anchorY : anchorY - getHudHeight();
    }

    /**
     * HUDDesigner 拖拽时调用：
     *   anchorX = slot 左上角 X (newX)
     *   anchorY = slot 底部 Y (newY + h)
     *
     * 方向感知换算（用框中心所在半屏判定，与 getDesignerTop 对应）：
     * - 上半屏：yRatio = 框顶 / sh（锚点 = 框顶）
     * - 下半屏：yRatio = 框底 / sh（锚点 = 框底）
     */
    @Override
    public void setPositionInScreen(float anchorX, float anchorY, float screenW, float screenH) {
        float h = getHudHeight();
        float top = anchorY - h;
        float xRatio = screenW > 0 ? anchorX / screenW : getXRatio();
        float yRatio = screenH > 0
                ? (top + h / 2f < screenH / 2f ? top : anchorY) / screenH
                : getYRatio();
        setPositionRatio(xRatio, yRatio);
    }

    /**
     * EditHUD 预览（方向感知）
     */
    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        // 判断上下半屏
        boolean topToBottom = getY(mc.getWindow().getScaledHeight()) < mc.getWindow().getScaledHeight() / 2.0f;
        NotificationManager.renderPreview(canvas, slotX, slotY, slotW, slotH, alpha, topToBottom, scale.getValue(), notiMode.getValue());
        return true;
    }
}
