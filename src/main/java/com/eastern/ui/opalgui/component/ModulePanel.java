package com.eastern.ui.opalgui.component;

import com.eastern.module.Module;
import com.eastern.ui.opalgui.OpalClickGuiScreen;
import com.eastern.ui.opalgui.OpalDraw;
import com.eastern.ui.opalgui.OpalTheme;
import com.eastern.ui.opalgui.component.property.PropertyProvider;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.font.Icon;
import com.eastern.util.misc.KeyUtil;
import lombok.Getter;
import lombok.Setter;

public final class ModulePanel extends OpalComponent {

    @Getter
    private final Module module;

    private Animation hoverAnimation, toggleAnimation;
    @Getter
    private final Animation expandAnimation = new Animation(Easings.QUART_OUT, 125);

    @Getter
    private final Animation searchVisible = new Animation(Easings.QUART_OUT, 220);

    @Getter
    private boolean lastModule;
    @Setter
    private int moduleIndex;
    private boolean expanded, selectingBind;

    private final PropertyProvider propertyProvider;

    public ModulePanel(Module module) {
        this.module = module;
        this.propertyProvider = new PropertyProvider(module, this::isExpandedAnimation, this::isLastModule);
        this.searchVisible.setValue(1f);
    }

    private boolean isExpandedAnimation() {
        return expanded || expandAnimation.getValue() > 0F;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public float getAddedHeight() {
        return propertyProvider.getExtraHeight();
    }

    public void setLastModule(boolean lastModule) {
        this.lastModule = lastModule;
    }

    @Override
    public void render(int mouseX, int mouseY, float delta) {
        handleAnimations(mouseX, mouseY);
        expandAnimation.setDuration(OpalTheme.animExpand());

        drawBackground(toggleAnimation.getValue(), hoverAnimation.getValue());

        OpalDraw.scissor(x, y, width, height, () -> {
            int color = module.isEnabled() ? OpalTheme.TEXT : OpalTheme.TEXT_MUTED;

            OpalDraw.text(module.getName(), x + 6, y + 12.5F, OpalTheme.FONT_ROW, color, module.isEnabled());

            if (propertyProvider.isHasProperties() && !selectingBind && !OpalClickGuiScreen.displayingBinds) {
                float iconSize = OpalTheme.ICON_EXPAND;
                float pivotX = x + width - 17 + OpalDraw.iconWidth(Icon.EXPAND_MORE, iconSize) / 2f;
                float pivotY = y + 4 + iconSize / 2f;
                OpalDraw.rotate(pivotX, pivotY, expandAnimation.getValue() * 180,
                        () -> OpalDraw.centeredIcon(Icon.EXPAND_MORE, pivotX, pivotY, iconSize, color));
            }

            String keyString = null;
            if (selectingBind) {
                keyString = "[...]";
            } else if (OpalClickGuiScreen.displayingBinds && module.getKey() > 0) {
                keyString = "[" + KeyUtil.getKeyName(module.getKey()) + "]";
            }

            if (keyString != null) {
                float textWidth = OpalDraw.textWidth(keyString, OpalTheme.FONT_BIND, false);
                OpalDraw.text(keyString, x + width - textWidth - 5, y + 12, OpalTheme.FONT_BIND, OpalTheme.TEXT, false);
            }

            if (!expandAnimation.isRunning() && !expanded) return;

            propertyProvider.setX(x);
            propertyProvider.setY(y + OpalTheme.ROW_HEIGHT);
            propertyProvider.setWidth(width);
            propertyProvider.render(mouseX, mouseY, delta);
        });
    }


    private void drawBackground(float toggle, float hover) {
        int base = OpalDraw.opacity(OpalTheme.ROW_BG, OpalTheme.rowBgOpacity());
        int accent1 = OpalDraw.opacity(OpalTheme.accent(moduleIndex), toggle);
        int accent2 = OpalDraw.opacity(OpalTheme.accent(moduleIndex + 1), toggle);
        int hoverOverlay = OpalDraw.opacity(OpalTheme.TEXT, hover);
        boolean showHover = !expanded && hover > 0.001F;
        float r = OpalTheme.radius();

        if (!lastModule) {
            OpalDraw.drawRect(x, y, width, height, base);
            OpalDraw.gradientRect(x, y, width, height, accent1, accent2, 0);
            if (showHover) {
                OpalDraw.drawRect(x, y, width, height, hoverOverlay);
            }
        } else {
            OpalDraw.drawRoundedRectVarying(x, y, width, height, 0, 0, r, r, base);
            OpalDraw.gradientRoundedRectVarying(x, y, width, height, 0, 0, r, r, accent1, accent2, 0);
            if (showHover) {
                OpalDraw.drawRoundedRectVarying(x, y, width, height, 0, 0, r, r, hoverOverlay);
            }
        }
    }

    private void handleAnimations(float mouseX, float mouseY) {
        float headerHeight = height - (expanded ? propertyProvider.getExtraHeight() : 0);

        float hoverTarget = isHovering(x, y, width, headerHeight, mouseX, mouseY) ? OpalTheme.hoverOpacity() : 0;
        if (this.hoverAnimation == null) {
            this.hoverAnimation = new Animation(Easings.QUART_OUT, OpalTheme.animHover());
            this.hoverAnimation.setValue(hoverTarget);
        } else {
            this.hoverAnimation.setDuration(OpalTheme.animHover());
            this.hoverAnimation.animate(hoverTarget);
        }

        float toggleTarget = module.isEnabled() ? OpalTheme.toggleTint() : 0;
        if (this.toggleAnimation == null) {
            this.toggleAnimation = new Animation(Easings.QUART_OUT, OpalTheme.animToggle());
            this.toggleAnimation.setValue(toggleTarget);
        } else {
            this.toggleAnimation.setDuration(OpalTheme.animToggle());
            this.toggleAnimation.animate(toggleTarget);
        }
    }

    @Override
    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (selectingBind) {

            selectingBind = false;
            return;
        }

        float headerHeight = height - (expanded ? propertyProvider.getExtraHeight() : 0);
        if (isHovering(x, y, width, headerHeight, mouseX, mouseY)) {
            switch (button) {
                case 0 -> module.toggle();
                case 1 -> {
                    if (propertyProvider.isHasProperties()) {
                        expanded = !expanded;
                    }
                }
                case 2 -> selectingBind = true;
            }
        }

        propertyProvider.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void keyPressed(int key) {
        if (selectingBind) {
            module.setKey(key == 256 ? -1 : key);
            selectingBind = false;
            return;
        }
        propertyProvider.keyPressed(key);
    }

    @Override
    public void charTyped(int codepoint) {
        propertyProvider.charTyped(codepoint);
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        propertyProvider.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
        propertyProvider.mouseScrolled(mouseX, mouseY, verticalAmount);
    }

    @Override
    public void init() {
        propertyProvider.init();
    }

    @Override
    public void close() {
        propertyProvider.close();
    }
}
