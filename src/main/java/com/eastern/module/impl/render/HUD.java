package com.eastern.module.impl.render;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.ColorValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.render.ColorUtil;
import lombok.Getter;

import java.awt.*;

@Getter
public class HUD extends Module {
    /**
     * 默认走 Nitro Theme 规格（Nitro HUD.java）：
     * BEGIN_COLOR(31,162,255) → END_COLOR(166,255,203)，fadeBetween 4000ms 往返渐变
     * = Eastern ColorUtil.getFade 语义（Fade 模式）
     */
    private final ModeValue colorMode = new ModeValue("Color Setting", "Fade", "Rainbow", "Fade", "Double", "Custom");
    private final ColorValue mainColor = new ColorValue("Main Color", new Color(31, 162, 255));
    private final ColorValue secondColor = new ColorValue("Second Color", new Color(166, 255, 203), () -> colorMode.is("Fade") || colorMode.is("Double"));
    private final NumberValue hudFps = new NumberValue("HUD FPS", 60, 5, 360);

    public HUD() {
        super("HUD", Category.Render);
        setEnabled(true);
    }

    public int getColor() {
        return getColor(0);
    }

    public int getColor(int counter) {
        return getColor(counter, 255);
    }

    public int getColor(int counter, int alpha) {
        return switch (colorMode.getValue()) {
            case "Rainbow" -> ColorUtil.getRainbow(counter, alpha);
            case "Fade" -> ColorUtil.getFade(counter, alpha);
            case "Double" -> ColorUtil.getDouble(counter, alpha);
            default -> ColorUtil.getCustom(alpha);
        };
    }
}
