package com.eastern.ui.staraingui.components;

import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainTimer;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.types.Rect;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;


public class Card extends Component {
    private final List<Component> children = new ArrayList<>();
    private final StarainTimer hoverAnimation = new StarainTimer(0.0f);
    private final Color backgroundColor = new Color(40, 50, 70, 180);
    private String title;
    private float cornerRadius = 8.0f;
    private float padding = 10.0f;
    private boolean showTitle = true;
    private boolean showBackground = true;
    private float scrollOffset = 0.0f;
    private float maxScrollOffset = 0.0f;
    private float titleHeight = 0.0f;

    public Card(float x, float y, float width, float height) {
        super(x, y, width, height);
    }

    public Card(float x, float y, float width, float height, String title) {
        this(x, y, width, height);
        this.title = title;
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        boolean hovered = isHovered(mouseX, mouseY);

        hoverAnimation.target = hovered ? 255.0f : 0.0f;
        hoverAnimation.update(true);

        if (showBackground) {
            StarainDraw.drawRoundedRect(x, y, width, height, cornerRadius, backgroundColor);
        }

        titleHeight = (showTitle && title != null) ? 28.0f : 0.0f;
        float contentStartY = y + padding + titleHeight;
        float contentHeight = height - padding * 2 - titleHeight;

        float totalContentHeight = 0.0f;
        for (Component child : children) {
            if (child.isVisible()) {
                totalContentHeight += child.getHeight() + 4.0f;
            }
        }
        maxScrollOffset = Math.max(0.0f, totalContentHeight - contentHeight);
        scrollOffset = Math.max(0.0f, Math.min(scrollOffset, maxScrollOffset));

        StarainDraw.save();
        StarainDraw.getCanvas().clipRect(Rect.makeXYWH(x - 10, y - 2, width + 20, height + 4), ClipMode.INTERSECT, true);

        float childY = contentStartY - scrollOffset;
        for (Component child : children) {
            if (child.isVisible()) {
                float childBottom = childY + child.getHeight();

                if (childBottom >= y && childY <= y + height) {
                    child.setX(x + padding);
                    child.setY(childY);
                    child.render(mouseX, mouseY, partialTick);
                }
                childY += child.getHeight() + 4.0f;
            }
        }

        StarainDraw.restore();
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        for (Component child : children) {
            if (child.isVisible() && child.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        for (Component child : children) {
            if (child.isVisible() && child.mouseReleased(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        for (Component child : children) {
            if (child.isVisible() && child.mouseDragged(mouseX, mouseY, button, deltaX, deltaY)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseScrolled(double mouseX, double mouseY, double delta) {
        if (maxScrollOffset > 0.01f) {
            float scrollSpeed = 20.0f;
            scrollOffset -= (float) delta * scrollSpeed;
            scrollOffset = Math.max(0.0f, Math.min(scrollOffset, maxScrollOffset));
            return true;
        }

        for (Component child : children) {
            if (child.isVisible() && child.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
        }
        return false;
    }

    public void addChild(Component child) {
        children.add(child);
        child.setX(x + padding);
    }

    public void removeChild(Component child) {
        children.remove(child);
    }

    public void clearChildren() {
        children.clear();
    }

    public List<Component> getChildren() {
        return children;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public float getCornerRadius() {
        return cornerRadius;
    }

    public void setCornerRadius(float cornerRadius) {
        this.cornerRadius = cornerRadius;
    }

    public float getPadding() {
        return padding;
    }

    public void setPadding(float padding) {
        this.padding = padding;
    }

    public boolean isShowTitle() {
        return showTitle;
    }

    public void setShowTitle(boolean showTitle) {
        this.showTitle = showTitle;
    }

    public boolean isShowBackground() {
        return showBackground;
    }

    public void setShowBackground(boolean showBackground) {
        this.showBackground = showBackground;
    }

    public void resetScroll() {
        scrollOffset = 0.0f;
    }

    public float getScrollOffset() {
        return scrollOffset;
    }

    public void setScrollOffset(float offset) {
        this.scrollOffset = offset;
    }

    public float getMaxScrollOffset() {
        return maxScrollOffset;
    }
}
