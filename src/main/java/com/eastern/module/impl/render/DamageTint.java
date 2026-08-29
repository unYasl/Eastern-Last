package com.eastern.module.impl.render;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.Render2DEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.util.render.ColorUtil;
import com.eastern.util.render.Render2D;
import net.minecraft.util.math.MathHelper;

public class DamageTint extends Module {

    public DamageTint() {
        super("DamageTint", Category.Render);
    }

    @EventTarget
    public void onRender2D(Render2DEvent event) {
        if (mc.player == null) return;

        // 血量写死成 5，低血泛红实际不生效，要接 mc.player 的真血量
        float health = 5;
        float factor = 1 - MathHelper.clamp(health, 0, 12) / 12;

        if (factor > 0) {
            int alpha = (int) (factor * 170);
            alpha = MathHelper.clamp(alpha, 0, 255);

            int topColor = ColorUtil.applyAlpha(getModule(HUD.class).getColor(), 0);
            int bottomColor = ColorUtil.applyAlpha(getModule(HUD.class).getColor(4), alpha);

            float width = mc.getWindow().getScaledWidth();
            float height = mc.getWindow().getScaledHeight();

            Render2D.drawGradient(event.getContext(), 0, 0, width, height, topColor, bottomColor, false);
        }
    }
}