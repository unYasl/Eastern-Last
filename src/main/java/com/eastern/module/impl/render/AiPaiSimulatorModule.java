package com.eastern.module.impl.render;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.Render2DEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.render.Render2D;
import net.minecraft.client.gui.DrawContext;

import java.awt.Color;
///NItro
public class AiPaiSimulatorModule extends Module implements IMinecraft {

    private static final float SIZE_X = 112f;
    private static final float SIZE_Y = 61f;

    private final BoolValue rainbow = new BoolValue("Rainbow", true);

    public float x;
    public float y;
    private float dirX = 1.0f;
    private float dirY = 1.0f;
    private int tint = 0;
    private final com.eastern.util.misc.TimerUtil timer = new com.eastern.util.misc.TimerUtil();

    public AiPaiSimulatorModule() {
        super("AiPai Simulator", Category.Render);
        randomTint();
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(Render2DEvent.class, this::onRender2D);

        x = (float) ((mc.getWindow().getScaledWidth() - SIZE_X) * Math.random());
        y = (float) ((mc.getWindow().getScaledHeight() - SIZE_Y) * Math.random());
        randomTint();
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(Render2DEvent.class, this::onRender2D);

        if (mc.getWindow() != null) {
            x = (float) ((mc.getWindow().getScaledWidth() - SIZE_X) * Math.random());
            y = (float) ((mc.getWindow().getScaledHeight() - SIZE_Y) * Math.random());
        }
        randomTint();
    }


    private void randomTint() {
        this.tint = Color.getHSBColor((float) Math.random(), 0.6f, 1.0f).getRGB();
    }

    @EventTarget
    public void onRender2D(Render2DEvent event) {
        if (mc.player == null) return;
        DrawContext ctx = event.getContext();


        if (timer.hasTimeElapsed(1000 / 120)) {
            int screenH = mc.getWindow().getScaledHeight();
            int screenW = mc.getWindow().getScaledWidth();
            int step = 2;


            if (y <= step) {
                dirY = 1.0f;
                randomTint();
            } else if (y + SIZE_Y > screenH) {
                dirY = -1.0f;
                randomTint();
            }

            if (x <= step) {
                dirX = 1.0f;
                randomTint();
            } else if (x + SIZE_X > screenW) {
                dirX = -1.0f;
                randomTint();
            }

            x += dirX * step;
            y += dirY * step;
            timer.reset();
        }


        int base = rainbow.getValue() ? tint : Color.WHITE.getRGB();
        int color = new Color(
                (base >> 16) & 0xFF,
                (base >> 8) & 0xFF,
                base & 0xFF,
                (int) (255 * 0.8f)).getRGB();

        Render2D.drawTexture(ctx,
                com.eastern.ui.nitrogui.NitroGuiUtil.identifier("aipai.png"),
                x, y, SIZE_X, SIZE_Y, color);
    }
}
