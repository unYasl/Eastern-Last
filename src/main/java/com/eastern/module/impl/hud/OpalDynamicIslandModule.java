package com.eastern.module.impl.hud;

import com.eastern.Eastern;
import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.ModuleToggleEvent;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.Module;
import com.eastern.module.impl.render.HUD;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.ColorUtil;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.Surface;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;


// 灵动岛：狗屎Opalv2移植产物，没有写好，全是bug
public class OpalDynamicIslandModule extends HUDModule {



    public final BoolValue leftAligned = new BoolValue("Left-aligned", false);

    public final BoolValue moduleToggleTrigger = new BoolValue("Module Toggle", true);

    public final com.eastern.module.value.impl.NumberValue triggerDuration =
            new com.eastern.module.value.impl.NumberValue("Trigger Duration", 2500F, 1000F, 6000F, 100F);


    private static final int ISLAND_BG = 0x80090909;
    private static final float ISLAND_RADIUS = 13f;
    private static final int MUTED_COLOR = 0xFF808080;
    private static final long ANIM_MS = 250L;
    private static final float DEFAULT_H = 28f;
    private static final float TITLE_SIZE = 11.5f;
    private static final float SECONDARY_SIZE = 7f;
    private static final float FOOTER_SIZE = 6f;


    private final Animation xAnimation = new Animation(Easings.DYNAMIC_ISLAND, ANIM_MS);
    private final Animation yAnimation = new Animation(Easings.DYNAMIC_ISLAND, ANIM_MS);
    private final Animation widthAnimation = new Animation(Easings.DYNAMIC_ISLAND, ANIM_MS);
    private final Animation heightAnimation = new Animation(Easings.DYNAMIC_ISLAND, ANIM_MS);


    private boolean positioned;

    private boolean dragged;



    private interface IslandTrigger {
        void renderIsland(Canvas canvas, float posX, float posY, float width, float height, float progress);

        float getIslandWidth();

        float getIslandHeight();

        default int getIslandPriority() {
            return 0;
        }
    }


    private final List<IslandTrigger> activeTriggers = new ArrayList<>();
    private final List<IslandTrigger> pendingRemove = new ArrayList<>();
    private boolean sortingDirty;
    private final DefaultIsland defaultIsland = new DefaultIsland();

    private float targetHeightCache = DEFAULT_H;


    private class DefaultIsland implements IslandTrigger {
        private float width = 100f;

        @Override
        public void renderIsland(Canvas canvas, float posX, float posY, float width, float height, float progress) {
            Font titleFont = SkiaFontManager.getFont("opal-productsans-bold", TITLE_SIZE);
            Font footerFont = SkiaFontManager.getFont("opal-productsans", FOOTER_SIZE);
            if (titleFont == null) return;


            String channel = "beta";
            String releaseVersion = "v" + Eastern.version;
            String serverAddress = serverAddress();
            String serverPing = serverPing();

            float releaseInfoWidth = Math.max(
                    SkiaRenderer.getStringWidth(channel, titleFont),
                    footerFont != null ? SkiaRenderer.getStringWidth(releaseVersion, footerFont) : 0f);

            this.width = 14f + SkiaRenderer.getStringWidth("eastern", titleFont)
                    + releaseInfoWidth + SkiaRenderer.getStringWidth(serverAddress, titleFont) + 35f;


            float baseYOffset = 5f;
            float baseXOffset = 10f;
            float dividerHeight = 17.5f;
            float textSpacing = 1.5f;


            drawClientIcon(canvas, posX + baseXOffset - 4f, posY + baseYOffset + 1.5f);


            float textStart = posX + 26.5f - 2f;
            drawGradientString(canvas, "eastern", textStart, posY + baseYOffset + 2.5f + baseXOffset,
                    titleFont, themeSecond(), themeFirst());


            float releaseTypeStart = textStart + SkiaRenderer.getStringWidth("eastern", titleFont) + 3.3f + 1f;
            SkiaRenderer.drawRect(canvas, releaseTypeStart, posY + dividerHeight / 1.5f - 2f, 0.75f, 10f, MUTED_COLOR);
            SkiaRenderer.drawString(canvas, channel, releaseTypeStart + textSpacing + 2f,
                    posY + dividerHeight / 1.3f + 1.0f, titleFont, 0xFFFFFFFF);
            if (footerFont != null) {
                SkiaRenderer.drawString(canvas, releaseVersion, releaseTypeStart + textSpacing + 2f,
                        posY + 19.5f + 1.0f, footerFont, MUTED_COLOR);
            }


            float serverIPStart = releaseTypeStart + textSpacing + releaseInfoWidth + 3.3f;
            SkiaRenderer.drawRect(canvas, serverIPStart + 1f, posY + dividerHeight / 1.5f - 2f, 0.75f, 10f, MUTED_COLOR);
            SkiaRenderer.drawString(canvas, serverAddress, serverIPStart + textSpacing + 3f,
                    posY + dividerHeight / 1.3f + 1f, titleFont, 0xFFFFFFFF);
            if (footerFont != null) {
                SkiaRenderer.drawString(canvas, serverPing, serverIPStart + textSpacing + 3f,
                        posY + 19.5f + 1f, footerFont, MUTED_COLOR);
            }
        }

        @Override
        public float getIslandWidth() {
            Font titleFont = SkiaFontManager.getFont("opal-productsans-bold", TITLE_SIZE);
            Font footerFont = SkiaFontManager.getFont("opal-productsans", FOOTER_SIZE);
            if (titleFont == null) return 100f;
            float releaseInfoWidth = Math.max(
                    SkiaRenderer.getStringWidth("beta", titleFont),
                    footerFont != null ? SkiaRenderer.getStringWidth("v" + Eastern.version, footerFont) : 0f);
            return 14f + SkiaRenderer.getStringWidth("eastern", titleFont)
                    + releaseInfoWidth + SkiaRenderer.getStringWidth(serverAddress(), titleFont) + 35f;
        }

        @Override
        public float getIslandHeight() {
            return DEFAULT_H;
        }

        @Override
        public int getIslandPriority() {
            return -5;
        }
    }


    private final class ModuleToggleIsland implements IslandTrigger {
        private final String moduleName;
        private final boolean enabled;
        private final long deadline;
        private float width = 100f;

        ModuleToggleIsland(Module module, boolean enabled) {
            this.moduleName = module.getName();
            this.enabled = enabled;
            this.deadline = System.currentTimeMillis() + (long) triggerDuration.getValue().floatValue();
        }

        boolean expired() {
            return System.currentTimeMillis() > deadline;
        }

        @Override
        public void renderIsland(Canvas canvas, float posX, float posY, float width, float height, float progress) {
            Font titleFont = SkiaFontManager.getFont("opal-productsans-bold", TITLE_SIZE);
            Font footerFont = SkiaFontManager.getFont("opal-productsans", FOOTER_SIZE);
            if (titleFont == null) return;

            String state = enabled ? "enabled" : "disabled";
            String hint = "module " + (enabled ? "on" : "off");

            this.width = 14f + SkiaRenderer.getStringWidth(moduleName, titleFont)
                    + SkiaRenderer.getStringWidth(state, titleFont) + 30f;

            float baseYOffset = 5f;
            float baseXOffset = 10f;
            float dividerHeight = 17.5f;
            float textSpacing = 1.5f;


            drawClientIcon(canvas, posX + baseXOffset - 4f, posY + baseYOffset + 1.5f);


            float textStart = posX + 26.5f - 2f;
            drawGradientString(canvas, moduleName, textStart, posY + baseYOffset + 2.5f + baseXOffset,
                    titleFont, themeSecond(), themeFirst());


            float stateStart = textStart + SkiaRenderer.getStringWidth(moduleName, titleFont) + 3.3f + 1f;
            SkiaRenderer.drawRect(canvas, stateStart, posY + dividerHeight / 1.5f - 2f, 0.75f, 10f, MUTED_COLOR);
            int stateColor = enabled ? themeFirst() : MUTED_COLOR;
            SkiaRenderer.drawString(canvas, state, stateStart + textSpacing + 2f,
                    posY + dividerHeight / 1.3f + 1.0f, titleFont, stateColor);
            if (footerFont != null) {
                SkiaRenderer.drawString(canvas, hint, stateStart + textSpacing + 2f,
                        posY + 19.5f + 1.0f, footerFont, MUTED_COLOR);
            }
        }

        @Override
        public float getIslandWidth() {
            Font titleFont = SkiaFontManager.getFont("opal-productsans-bold", TITLE_SIZE);
            if (titleFont == null) return 100f;
            String state = enabled ? "enabled" : "disabled";
            return 14f + SkiaRenderer.getStringWidth(moduleName, titleFont)
                    + SkiaRenderer.getStringWidth(state, titleFont) + 30f;
        }

        @Override
        public float getIslandHeight() {
            return DEFAULT_H;
        }

        @Override
        public int getIslandPriority() {
            return 10;
        }
    }


    private final class ScaffoldIsland implements IslandTrigger {
        private Animation counterAnimation;
        private float width = 140f;

        private boolean shouldShow() {
            com.eastern.module.impl.world.Scaffold scaffold =
                    instance.getModuleManager().getModule(com.eastern.module.impl.world.Scaffold.class);
            return scaffold != null && scaffold.isEnabled() && mc().player != null
                    && bps() > 0;
        }

        @Override
        public void renderIsland(Canvas canvas, float posX, float posY, float width, float height, float progress) {
            Font titleFont = SkiaFontManager.getFont("opal-productsans-bold", TITLE_SIZE - 3.5f);
            Font footerFont = SkiaFontManager.getFont("opal-productsans", FOOTER_SIZE);
            if (titleFont == null || footerFont == null || mc().player == null) return;


            net.minecraft.item.ItemStack handStack =
                    mc().player.getMainHandStack().getItem() instanceof net.minecraft.item.BlockItem
                            ? mc().player.getMainHandStack() : mc().player.getOffHandStack();
            boolean isBlock = handStack.getItem() instanceof net.minecraft.item.BlockItem;

            int stackSize = isBlock ? handStack.getCount() : 0;
            String stackText = stackSize + " ";
            String postStackText = "block" + (stackSize != 1 ? "s" : "");
            String bpsText = bps() + " b/s";

            this.width = 130f + Math.max(
                    SkiaRenderer.getStringWidth(stackText, titleFont) + SkiaRenderer.getStringWidth(postStackText, titleFont),
                    SkiaRenderer.getStringWidth(bpsText, footerFont));


            int color = isBlock
                    ? mapColor(((net.minecraft.item.BlockItem) handStack.getItem()).getBlock())
                    : 0xFFFFFFFF;


            SkiaRenderer.drawRRect(canvas, posX + 5.5f, posY + 4f, 17f, 17f, 8.25f,
                    (120 << 24) | (color & 0xFFFFFF));
            if (isBlock) {
                drawPreparedSprite(canvas, scaffoldSprite, posX + 8f, posY + 6.5f, 12.75f);
            }


            SkiaRenderer.drawRRect(canvas, posX + 28f, posY + 11.5f, 85f, 2.5f, 1.5f,
                    darker(color, 0.55f));

            float scaledWidth = Math.min(stackSize, 64) / 64f * 85f;
            if (counterAnimation == null) {
                counterAnimation = new Animation(Easings.EXPO_OUT, 200L);
                counterAnimation.setValue(scaledWidth);
            } else {
                counterAnimation.animate(scaledWidth);
            }
            if (stackSize > 0) {
                drawHGradientRRect(canvas, posX + 28f, posY + 11.5f,
                        counterAnimation.getValue(), 2.5f, 1.25f, darker(color, 0.4f), color);
            }


            float numX = posX + 28f + 85f + 7f;
            SkiaRenderer.drawString(canvas, stackText, numX, posY + 12f, titleFont, color);
            SkiaRenderer.drawString(canvas, postStackText,
                    numX + SkiaRenderer.getStringWidth(stackText, titleFont), posY + 12f, titleFont, 0xFFFFFFFF);
            SkiaRenderer.drawString(canvas, bpsText, numX, posY + 12f + 8f - 1f, footerFont, MUTED_COLOR);
        }

        @Override
        public float getIslandWidth() {
            return width;
        }

        @Override
        public float getIslandHeight() {
            return 25f;
        }

        @Override
        public int getIslandPriority() {
            return 1;
        }
    }


    private final class BreakerIsland implements IslandTrigger {
        private Animation progressAnimation;

        private boolean shouldShow() {
            return currentBreakingPos() != null;
        }

        @Override
        public void renderIsland(Canvas canvas, float posX, float posY, float width, float height, float progress) {
            Font titleFont = SkiaFontManager.getFont("opal-productsans-bold", TITLE_SIZE - 3.5f);
            if (titleFont == null || mc().player == null || mc().world == null) return;

            net.minecraft.util.math.BlockPos target = currentBreakingPos();
            if (target == null) return;
            var state = mc().world.getBlockState(target);
            net.minecraft.block.Block block = state.getBlock();

            int color = mapColor(block);


            SkiaRenderer.drawRRect(canvas, posX + 5.5f, posY + 4f, 17f, 17f, 8.25f,
                    (120 << 24) | (color & 0xFFFFFF));
            drawPreparedSprite(canvas, breakerSprite, posX + 8f, posY + 6.5f, 12.75f);


            SkiaRenderer.drawRRect(canvas, posX + 28f, posY + 11.5f, 85f, 2.5f, 1.5f,
                    darker(color, 0.55f));
            float breakProgress = currentBreakingProgress();
            float scaledWidth = Math.min(breakProgress, 1f) * 85f;
            if (progressAnimation == null) {
                progressAnimation = new Animation(Easings.EXPO_OUT, 200L);
                progressAnimation.setValue(scaledWidth);
            } else {
                progressAnimation.animate(scaledWidth);
            }
            if (breakProgress > 0) {
                drawHGradientRRect(canvas, posX + 28f, posY + 11.5f,
                        progressAnimation.getValue(), 2.5f, 1.25f, darker(color, 0.4f), color);
            }

            SkiaRenderer.drawString(canvas, (int) (breakProgress * 100) + "%",
                    posX + 28f + 85f + 6f, posY + 15f, titleFont, 0xFFFFFFFF);
        }

        @Override
        public float getIslandWidth() {
            return 140f;
        }

        @Override
        public float getIslandHeight() {
            return 25f;
        }

        @Override
        public int getIslandPriority() {
            return 3;
        }
    }


    private final class ClipperIsland extends DefaultIsland {
        private String text;
        private float textWidth;


        private boolean canClipUp() {
            if (mc().player == null || mc().world == null) return false;
            var p = mc().player.getBlockPos();
            return mc().world.getBlockState(p.up(2)).isAir()
                    && mc().world.getBlockState(p.up(3)).isAir();
        }

        private boolean canClipDown() {
            if (mc().player == null || mc().world == null) return false;
            var p = mc().player.getBlockPos();
            return mc().world.getBlockState(p.down(2)).isAir()
                    && mc().world.getBlockState(p.down(3)).isAir();
        }

        private boolean shouldShow() {
            return canClipUp() || canClipDown();
        }

        @Override
        public void renderIsland(Canvas canvas, float posX, float posY, float width, float height, float progress) {
            super.renderIsland(canvas, posX, posY, width, height, progress);
            Font footerFont = SkiaFontManager.getFont("opal-productsans", FOOTER_SIZE);
            if (footerFont != null && text != null) {

                int alpha = Math.min(255, (int) (255 * progress * 2f));
                SkiaRenderer.drawString(canvas, text, posX + (width - textWidth) * 0.5f,
                        posY + 28f + 2f + 5f, footerFont,
                        (alpha << 24) | (MUTED_COLOR & 0xFFFFFF));
            }
        }

        @Override
        public float getIslandWidth() {

            Font footerFont = SkiaFontManager.getFont("opal-productsans", FOOTER_SIZE);
            StringBuilder sb = new StringBuilder("You can press ");
            if (canClipUp()) {
                sb.append("UP");
                if (canClipDown()) sb.append(" or DOWN");
            } else {
                sb.append("DOWN");
            }
            sb.append(" to clip");
            text = sb.toString();
            textWidth = footerFont != null ? SkiaRenderer.getStringWidth(text, footerFont) : 0f;
            return Math.max(super.getIslandWidth(), textWidth + 13f + 4f);
        }

        @Override
        public float getIslandHeight() {
            return super.getIslandHeight() + 8f;
        }

        @Override
        public int getIslandPriority() {
            return -1;
        }
    }


    private final ScaffoldIsland scaffoldIsland = new ScaffoldIsland();
    private final BreakerIsland breakerIsland = new BreakerIsland();
    private final ClipperIsland clipperIsland = new ClipperIsland();


    private PreparedSprite scaffoldSprite;
    private PreparedSprite breakerSprite;

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;
    private final Consumer<ModuleToggleEvent> toggleListener = this::onModuleToggle;

    public OpalDynamicIslandModule() {
        super("OpalDynamicIsland", "Opal dynamic island: liquid morphing info island with module toggle triggers.", 0.5f, 0.02f);
        baseSettingsVisible = () -> false;
        activeTriggers.add(defaultIsland);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
        EventBus.INSTANCE.subscribe(ModuleToggleEvent.class, toggleListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
        EventBus.INSTANCE.unsubscribe(ModuleToggleEvent.class, toggleListener);

        activeTriggers.clear();
        pendingRemove.clear();
        activeTriggers.add(defaultIsland);
        positioned = false;
    }



    @EventTarget
    public void onModuleToggle(ModuleToggleEvent event) {
        if (!moduleToggleTrigger.getValue()) return;
        if (event.getModule() == this || event.getModule().getCategory() == com.eastern.module.Category.HUD) return;

        ModuleToggleIsland trigger = new ModuleToggleIsland(event.getModule(), event.isEnabled());
        pendingRemove.addAll(activeTriggers.stream()
                .filter(t -> t instanceof ModuleToggleIsland).toList());
        activeTriggers.add(trigger);
        sortingDirty = true;
    }


    private void addOrRemoveTrigger(IslandTrigger trigger, boolean show) {
        if (show && !activeTriggers.contains(trigger)) {
            activeTriggers.add(trigger);
            sortingDirty = true;
        } else if (!show && activeTriggers.contains(trigger)) {
            activeTriggers.remove(trigger);
            sortingDirty = true;
        }
    }



    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (client.getDebugHud().shouldShowDebugHud()) return;
        if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) return;


        pendingRemove.removeIf(t -> !activeTriggers.contains(t));
        activeTriggers.removeAll(pendingRemove);
        pendingRemove.clear();
        activeTriggers.removeIf(t -> t instanceof ModuleToggleIsland m && m.expired());


        addOrRemoveTrigger(scaffoldIsland, scaffoldIsland.shouldShow());
        addOrRemoveTrigger(breakerIsland, breakerIsland.shouldShow());
        addOrRemoveTrigger(clipperIsland, clipperIsland.shouldShow());

        if (sortingDirty) {
            activeTriggers.sort((a, b) -> Integer.compare(b.getIslandPriority(), a.getIslandPriority()));
            sortingDirty = false;
        }

        IslandTrigger trigger = activeTriggers.getFirst();
        float width = trigger.getIslandWidth();
        float height = trigger.getIslandHeight();


        float screenW = client.getWindow().getScaledWidth();
        float x, y;
        if (dragged) {

            x = getX(screenW) - width / 2f;
            y = getY(client.getWindow().getScaledHeight());
        } else if (leftAligned.getValue()) {
            x = 4f;
            y = 6f;
        } else {
            x = (screenW - width) / 2f;
            y = 10f;
        }


        if (!positioned) {
            xAnimation.setValue(x);
            yAnimation.setValue(y);
            widthAnimation.setValue(width);
            heightAnimation.setValue(height);
            positioned = true;
        } else {
            xAnimation.animate(x);
            yAnimation.animate(y);
            widthAnimation.animate(width);
            heightAnimation.animate(height);
        }

        float ax = xAnimation.getValue();
        float ay = yAnimation.getValue();
        float aw = widthAnimation.getValue();
        float ah = heightAnimation.getValue();
        targetHeightCache = height;


        float progress = Math.min(1f, height > 0.01f ? ah / height : 1f);


        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = isBlurEnabled() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;


        scaffoldSprite = null;
        breakerSprite = null;
        if (trigger instanceof ScaffoldIsland && mc().player != null) {
            net.minecraft.item.ItemStack handStack =
                    mc().player.getMainHandStack().getItem() instanceof net.minecraft.item.BlockItem
                            ? mc().player.getMainHandStack() : mc().player.getOffHandStack();
            if (handStack.getItem() instanceof net.minecraft.item.BlockItem) {
                scaffoldSprite = prepareItemSprite(handStack);
            }
        } else if (trigger instanceof BreakerIsland && mc().world != null) {
            net.minecraft.util.math.BlockPos target = currentBreakingPos();
            if (target != null) {
                breakerSprite = prepareItemSprite(
                        mc().world.getBlockState(target).getBlock().asItem().getDefaultStack());
            }
        }

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.scale(hudScale, hudScale);


            float bx = ax + 1f, by = ay + 1f, bw = aw - 2f, bh = ah - 2f;
            if (backdrop != null && fbW > 0 && fbH > 0) {
                canvas.save();
                SkiaRenderer.clipRRect(canvas, bx, by, bw, bh, ISLAND_RADIUS, io.github.humbleui.skija.ClipMode.INTERSECT);
                BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), 1f);
                canvas.restore();
            }
            SkiaRenderer.drawRRect(canvas, bx, by, bw, bh, ISLAND_RADIUS, ISLAND_BG);


            canvas.save();
            canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(ax, ay, aw, ah));
            float alpha = trigger instanceof DefaultIsland ? 1f : progress;
            trigger.renderIsland(canvas, ax, ay, aw, ah, alpha);
            canvas.restore();

            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }



    @Override
    public float getHudWidth() {
        return Math.max(60f, activeTriggers.getFirst().getIslandWidth() * getScale());
    }

    @Override
    public float getHudHeight() {
        return DEFAULT_H * getScale();
    }


    @Override
    public float getDesignerLeft(float screenW) {
        if (dragged) return getX(screenW) - getHudWidth() / 2f;
        return leftAligned.getValue() ? 4f * getScale()
                : (screenW - getHudWidth()) / 2f;
    }


    @Override
    public float getDesignerTop(float screenH) {
        if (dragged) return getY(screenH);
        return (leftAligned.getValue() ? 6f : 10f) * getScale();
    }

    @Override
    public void setPositionInScreen(float anchorX, float anchorY, float screenW, float screenH) {
        dragged = true;
        setPositionRatio(
                Math.max(0f, Math.min(1f, (anchorX + getHudWidth() / 2f) / screenW)),
                Math.max(0f, Math.min(1f, anchorY / screenH)));
    }

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {

        float w = defaultIsland.getIslandWidth();
        float h = DEFAULT_H;
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        SkiaRenderer.drawRRect(canvas, 1f, 1f, w - 2f, h - 2f, ISLAND_RADIUS,
                SkiaRenderer.multiplyAlpha(ISLAND_BG, alpha));
        canvas.save();
        canvas.clipRect(io.github.humbleui.types.Rect.makeXYWH(0f, 0f, w, h));
        defaultIsland.renderIsland(canvas, 0f, 0f, w, h, 1f);
        canvas.restore();
        canvas.restore();
        return true;
    }




    private static void drawGradientString(Canvas canvas, String text, float x, float baseline,
                                           Font font, int startColor, int endColor) {
        float cx = x;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            float t = text.length() <= 1 ? 0f : i / (float) (text.length() - 1);
            SkiaRenderer.drawString(canvas, ch, cx, baseline, font,
                    ColorUtil.interpolate(startColor, endColor, t));
            cx += SkiaRenderer.getStringWidth(ch, font);
        }
    }


    private static int themeFirst() {
        HUD hud = com.eastern.Eastern.instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getMainColor().getValue().getRGB() : new Color(45, 191, 254).getRGB();
    }

    private static int themeSecond() {
        HUD hud = com.eastern.Eastern.instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getSecondColor().getValue().getRGB() : new Color(36, 153, 203).getRGB();
    }


    private static void drawClientIcon(Canvas canvas, float x, float y) {
        com.eastern.ui.oneconfig.OneConfigIcon.drawPng(canvas, "icon.png", x, y, 16f, 16f);
    }


    private static String serverAddress() {
        ClientPlayNetworkHandler handler = mc().getNetworkHandler();
        if (handler != null && handler.getServerInfo() != null) {
            String address = handler.getServerInfo().address.toLowerCase(Locale.ROOT);
            return address.length() > 20 ? address.substring(0, 17) + "..." : address;
        }
        return "singleplayer";
    }


    private static String serverPing() {
        ClientPlayNetworkHandler handler = mc().getNetworkHandler();
        if (handler != null && handler.getServerInfo() != null) {
            long latency = 0;
            if (mc().player != null) {
                PlayerListEntry entry = handler.getPlayerListEntry(mc().player.getUuid());
                if (entry != null) latency = entry.getLatency();
            }
            if (latency < 2) latency = handler.getServerInfo().ping;
            return latency + " ms";
        }
        return "0 ms";
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }




    private static int mapColor(net.minecraft.block.Block block) {
        try {
            int c = block.getDefaultMapColor().getRenderColor(net.minecraft.block.MapColor.Brightness.LOWEST);
            return 0xFF000000 | (c & 0xFFFFFF);
        } catch (Throwable t) {
            return 0xFFFFFFFF;
        }
    }


    private static int darker(int color, float factor) {
        int r = (int) Math.max(0, ((color >> 16) & 0xFF) * factor);
        int g = (int) Math.max(0, ((color >> 8) & 0xFF) * factor);
        int b = (int) Math.max(0, (color & 0xFF) * factor);
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }


    private static int bps() {
        com.eastern.module.impl.world.Scaffold scaffold =
                Eastern.instance.getModuleManager().getModule(com.eastern.module.impl.world.Scaffold.class);
        return scaffold != null ? scaffold.getBlocksPerSecond() : 0;
    }


    private static net.minecraft.util.math.BlockPos currentBreakingPos() {
        try {
            var im = MinecraftClient.getInstance().interactionManager;
            if (im == null) return null;
            var field = im.getClass().getDeclaredField("currentBreakingPos");
            field.setAccessible(true);
            Object pos = field.get(im);
            return pos instanceof net.minecraft.util.math.BlockPos bp ? bp : null;
        } catch (Throwable t) {
            return null;
        }
    }


    private static float currentBreakingProgress() {
        try {
            var im = MinecraftClient.getInstance().interactionManager;
            if (im == null) return 0f;
            var field = im.getClass().getDeclaredField("blockBreakingProgress");
            field.setAccessible(true);
            Object progress = field.get(im);
            return progress instanceof Float f ? f : 0f;
        } catch (Throwable t) {
            return 0f;
        }
    }


    private record PreparedSprite(Image atlas, io.github.humbleui.types.Rect src) {}


    private Image itemAtlasCache;
    private int itemAtlasGlIdCache = -1;


    private PreparedSprite prepareItemSprite(net.minecraft.item.ItemStack stack) {
        try {
            net.minecraft.client.render.item.ItemRenderState state = new net.minecraft.client.render.item.ItemRenderState();
            MinecraftClient.getInstance().getItemModelManager().updateForNonLivingEntity(
                    state, stack, net.minecraft.item.ItemDisplayContext.GUI, null);
            net.minecraft.client.texture.Sprite sprite =
                    state.getParticleSprite(net.minecraft.util.math.random.Random.create());
            if (sprite == null) return null;
            net.minecraft.client.texture.AbstractTexture texture =
                    MinecraftClient.getInstance().getTextureManager().getTexture(sprite.getAtlasId());
            if (!(texture.getGlTextureView() instanceof net.minecraft.client.texture.GlTextureView glView)) return null;
            int glId = glView.texture().getGlId();
            if (glId == 0) return null;


            if (itemAtlasCache != null && itemAtlasGlIdCache == glId && !itemAtlasCache.isClosed()) {
                return new PreparedSprite(itemAtlasCache, spriteRect(sprite, (int) itemAtlasCache.getWidth(),
                        (int) itemAtlasCache.getHeight()));
            }

            int prevBinding = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, glId);
            try {
                int w = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH);
                int h = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT);
                if (w <= 0 || h <= 0 || w > 2048 || h > 2048) return null;

                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocateDirect(w * h * 4)
                        .order(java.nio.ByteOrder.LITTLE_ENDIAN);
                org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0,
                        org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, buffer);
                buffer.rewind();
                byte[] pixels = new byte[w * h * 4];
                buffer.get(pixels);
                for (int i = 0; i < pixels.length; i += 4) {
                    byte r = pixels[i];
                    pixels[i] = pixels[i + 2];
                    pixels[i + 2] = r;
                }
                if (itemAtlasCache != null && !itemAtlasCache.isClosed()) itemAtlasCache.close();
                itemAtlasCache = Image.makeRasterFromBytes(
                        io.github.humbleui.skija.ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                itemAtlasGlIdCache = glId;
                return new PreparedSprite(itemAtlasCache, spriteRect(sprite, w, h));
            } finally {
                org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static io.github.humbleui.types.Rect spriteRect(net.minecraft.client.texture.Sprite sprite,
                                                            int atlasW, int atlasH) {
        return io.github.humbleui.types.Rect.makeXYWH(
                sprite.getMinU() * atlasW, sprite.getMinV() * atlasH,
                (sprite.getMaxU() - sprite.getMinU()) * atlasW,
                (sprite.getMaxV() - sprite.getMinV()) * atlasH);
    }


    private static void drawPreparedSprite(Canvas canvas, PreparedSprite sprite,
                                           float x, float y, float size) {
        if (sprite == null || sprite.atlas() == null || sprite.atlas().isClosed()) return;
        try (io.github.humbleui.skija.Paint paint = new io.github.humbleui.skija.Paint()) {
            paint.setAntiAlias(true);
            canvas.drawImageRect(sprite.atlas(), sprite.src(),
                    io.github.humbleui.types.Rect.makeXYWH(x, y, size, size),
                    io.github.humbleui.skija.SamplingMode.LINEAR, paint, true);
        } catch (Throwable ignored) {
        }
    }


    private static void drawHGradientRRect(Canvas canvas, float x, float y, float w, float h,
                                           float r, int colorA, int colorB) {
        if (w <= 0.01f) return;
        try (io.github.humbleui.skija.Paint paint = new io.github.humbleui.skija.Paint();
             io.github.humbleui.skija.Shader shader = io.github.humbleui.skija.Shader.makeLinearGradient(
                     new io.github.humbleui.types.Point(x, y),
                     new io.github.humbleui.types.Point(x + w, y),
                     new int[]{colorA, colorB},
                     new float[]{0f, 1f}, io.github.humbleui.skija.GradientStyle.DEFAULT)) {
            paint.setAntiAlias(true);
            paint.setShader(shader);
            canvas.drawRRect(io.github.humbleui.types.RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }
}
