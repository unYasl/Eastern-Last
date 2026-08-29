package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import io.github.humbleui.skija.Font;


public class GroupTitle extends Component {
    private final float fontSize = 0.24f;
    private String title;

    public GroupTitle(float x, float y, float width, String title) {
        super(x, y, width, 20.0f);
        this.title = title;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible || title == null) return;

        Font f = StarainFonts.getRegular(fontSize * 32.0f);
        float h = StarainDraw.getTextBounds(title, f).getHeight();
        float textY = y + (height - h) / 2.0f;
        StarainDraw.drawText(title, x, textY, GlassmorphismColors.TEXT_TERTIARY, f);
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }
}
