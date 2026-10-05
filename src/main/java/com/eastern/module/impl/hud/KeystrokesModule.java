package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.render.NitroTheme;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.Rect;

import java.util.function.Consumer;


// 按键 HUD：
public class KeystrokesModule extends HUDModule {

    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);

    public final BoolValue blur = new BoolValue("Blur", true);
    public final NumberValue blurRadius = new NumberValue("Blur Radius", 8F, 1F, 30F, 1F, blur::getValue);
    public final BoolValue shadow = new BoolValue("Shadow", true);
    public final NumberValue shadowRadius = new NumberValue("Shadow Radius", 10F, 1F, 30F, 0.5F, shadow::getValue);

    private static final float KEY = 22f;
    private static final float GAP = 2f;
    private static final float MOUSE_W = (KEY * 3 + GAP * 2 - GAP) / 2f;
    private static final float MOUSE_H = 18f;
    private static final float SPACE_W = KEY * 3 + GAP * 2;
    private static final float SPACE_H = 12f;
    private static final float W = SPACE_W;
    private static final float H = KEY * 2 + MOUSE_H + SPACE_H + GAP * 3;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int WHITE_70 = 0xB3FFFFFF;
    private static final int SHADOW_COLOR = 0x66000000;

    private float wA, aA, sA, dA, spaceA, lmbA, rmbA;

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;

    public KeystrokesModule() {
        super("Keystrokes", "Nitro Keystrokes: WASD / mouse buttons / space key HUD.", 0.015f, 0.55f);
        baseSettingsVisible = () -> false;
    }

    @Override
    public float getScale() {
        return Math.max(0.5f, Math.min(2f, scalePct.getValue() / 100f));
    }

    @Override
    public void setScale(float scale) {
        super.setScale(scale);
        scalePct.setValue(scale * 100f);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public float getHudWidth() {
        return W * getScale();
    }

    @Override
    public float getHudHeight() {
        return H * getScale();
    }

    private void onRender(RenderSkiaEvent event) {
        var client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;
        if (!isHudVisible(client)) return;


        boolean w = client.options.forwardKey.isPressed();
        boolean a = client.options.leftKey.isPressed();
        boolean s = client.options.backKey.isPressed();
        boolean d = client.options.rightKey.isPressed();
        boolean space = client.options.jumpKey.isPressed();
        boolean lmb = client.options.attackKey.isPressed();
        boolean rmb = client.options.useKey.isPressed();

        wA = anim(wA, w);
        aA = anim(aA, a);
        sA = anim(sA, s);
        dA = anim(dA, d);
        spaceA = anim(spaceA, space);
        lmbA = anim(lmbA, lmb);
        rmbA = anim(rmbA, rmb);

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = blur.getValue() && surface != null ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;
        int fbW = surface != null ? surface.getWidth() : 0;
        int fbH = surface != null ? surface.getHeight() : 0;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);


//            draw(canvas, -H);
            float yTop = -H;
            try (PathBuilder pb = new PathBuilder()) {
                float row2Y = yTop + KEY + GAP;
                float row3Y = row2Y + KEY + GAP;
                float row4Y = row3Y + MOUSE_H + GAP;
                pb.addRect(Rect.makeXYWH((W - KEY) / 2f, yTop, KEY, KEY));
                pb.addRect(Rect.makeXYWH(0f, row2Y, KEY, KEY));
                pb.addRect(Rect.makeXYWH(KEY + GAP, row2Y, KEY, KEY));
                pb.addRect(Rect.makeXYWH((KEY + GAP) * 2f, row2Y, KEY, KEY));
                pb.addRect(Rect.makeXYWH(0f, row3Y, MOUSE_W, MOUSE_H));
                pb.addRect(Rect.makeXYWH(MOUSE_W + GAP, row3Y, MOUSE_W, MOUSE_H));
                pb.addRect(Rect.makeXYWH((W - SPACE_W) / 2f, row4Y, SPACE_W, SPACE_H));
                try (Path union = pb.build()) {
                    if (shadow.getValue()) {
                        float sr = shadowRadius.getValue();
                        try (Paint sp = new Paint()) {
                            sp.setColor(SHADOW_COLOR);
                            sp.setImageFilter(ImageFilter.makeBlur(sr, sr, FilterTileMode.DECAL));
                            canvas.save();
                            canvas.clipPath(union, ClipMode.DIFFERENCE, true);
                            canvas.drawPath(union, sp);
                            canvas.restore();
                        }
                    }
                    if (backdrop != null && fbW > 0 && fbH > 0) {
                        canvas.save();
                        canvas.clipPath(union, ClipMode.INTERSECT);
                        BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, blurRadius.getValue(), 1f);
                        canvas.restore();
                    }
                }
            }
            int keyBg = blur.getValue() ? ((NitroTheme.BG_COLOR & 0x00FFFFFF) | 0x60000000) : NitroTheme.BG_COLOR;
            draw(canvas, yTop, keyBg);
            canvas.restore();
        });
        if (backdrop != null) backdrop.close();
    }


//    private void draw(Canvas canvas, float yTop) {
    private void draw(Canvas canvas, float yTop, int keyBg) {
        Font font = com.eastern.util.font.SkiaFontManager.getFont("nitro-misans", 8f);
        int accent = NitroTheme.getClientColor(1);

        float row1Y = yTop;
        float row2Y = row1Y + KEY + GAP;
        float row3Y = row2Y + KEY + GAP;
        float row4Y = row3Y + MOUSE_H + GAP;


//        drawKey(canvas, font, "W", (W - KEY) / 2f, row1Y, KEY, KEY, wA, accent);
//
//        drawKey(canvas, font, "A", 0f, row2Y, KEY, KEY, aA, accent);
//        drawKey(canvas, font, "S", KEY + GAP, row2Y, KEY, KEY, sA, accent);
//        drawKey(canvas, font, "D", (KEY + GAP) * 2f, row2Y, KEY, KEY, dA, accent);
//
//        drawKey(canvas, font, "LMB", 0f, row3Y, MOUSE_W, MOUSE_H, lmbA, accent);
//        drawKey(canvas, font, "RMB", MOUSE_W + GAP, row3Y, MOUSE_W, MOUSE_H, rmbA, accent);
//
//        drawKey(canvas, null, "", (W - SPACE_W) / 2f, row4Y, SPACE_W, SPACE_H, spaceA, accent);
        drawKey(canvas, font, "W", (W - KEY) / 2f, row1Y, KEY, KEY, wA, accent, keyBg);
        drawKey(canvas, font, "A", 0f, row2Y, KEY, KEY, aA, accent, keyBg);
        drawKey(canvas, font, "S", KEY + GAP, row2Y, KEY, KEY, sA, accent, keyBg);
        drawKey(canvas, font, "D", (KEY + GAP) * 2f, row2Y, KEY, KEY, dA, accent, keyBg);
        drawKey(canvas, font, "LMB", 0f, row3Y, MOUSE_W, MOUSE_H, lmbA, accent, keyBg);
        drawKey(canvas, font, "RMB", MOUSE_W + GAP, row3Y, MOUSE_W, MOUSE_H, rmbA, accent, keyBg);
        drawKey(canvas, null, "", (W - SPACE_W) / 2f, row4Y, SPACE_W, SPACE_H, spaceA, accent, keyBg);

        if (font != null) {
            float barW = SPACE_W * 0.55f;
            float alpha = 0.35f + 0.65f * spaceA;
            SkiaRenderer.drawSquircle(canvas, (W - barW) / 2f, row4Y + SPACE_H / 2f - 1f,
                    barW, 2f, 1f, SkiaRenderer.multiplyAlpha(WHITE_70, alpha));
        }
    }


//    private void drawKey(Canvas canvas, Font font, String label, float x, float y,
//                         float w, float h, float pressAnim, int accent) {
    private void drawKey(Canvas canvas, Font font, String label, float x, float y,
                         float w, float h, float pressAnim, int accent, int keyBg) {
//        SkiaRenderer.drawSquircle(canvas, x, y, w, h, 4f, NitroTheme.BG_COLOR);
        SkiaRenderer.drawSquircle(canvas, x, y, w, h, 4f, keyBg);
        if (pressAnim > 0.003f) {
            SkiaRenderer.drawSquircle(canvas, x, y, w, h, 4f,
                    SkiaRenderer.multiplyAlpha(accent, pressAnim * 0.85f));
        }
        if (font != null && !label.isEmpty()) {
            SkiaRenderer.drawCenteredString(canvas, label, x + w / 2f, y + h / 2f, font,
                    SkiaRenderer.multiplyAlpha(WHITE, 0.75f + 0.25f * pressAnim));
        }
    }


    private static float anim(float current, boolean pressed) {
        float target = pressed ? 1f : 0f;
        return current + (target - current) * 0.15f;
    }



    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
//        draw(canvas, 0f);
        draw(canvas, 0f, NitroTheme.BG_COLOR);
        canvas.restore();
        return true;
    }
}
