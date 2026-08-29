package com.eastern.ui.staraingui.components;

import com.eastern.module.Module;
import com.eastern.ui.staraingui.GlassmorphismColors;
import com.eastern.ui.staraingui.StarainDraw;
import com.eastern.ui.staraingui.StarainFonts;
import io.github.humbleui.skija.Font;

import java.util.function.Consumer;


public class ModuleItem extends Component {
    private final Toggle toggle;
    private final float fontSize = 0.22f;
    private final Consumer<Module> onModuleClick;
    private Module module;
    private float itemHeight = 24.0f;

    public ModuleItem(float x, float y, float width, Module module, Consumer<Module> onModuleClick) {
        super(x, y, width, 24.0f);
        this.module = module;
        this.onModuleClick = onModuleClick;

        this.toggle = new Toggle(0, 0, module.isEnabled(), module::setEnabled);
    }

    @Override
    public void render(int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        toggle.setValue(module.isEnabled());

        float toggleWidth = 50.0f;
        float toggleX = x + width - toggleWidth;
        float toggleY = y + (itemHeight - toggle.getHeight()) / 2.0f;
        toggle.setX(toggleX);
        toggle.setY(toggleY);

        if (module != null) {
            String displayName = module.getName() != null ? module.getName() : "";
            Font f = StarainFonts.getRegular(fontSize * 32.0f);
            float labelX = x;
            float labelH = StarainDraw.getTextBounds(displayName, f).getHeight();
            float labelY = y + (itemHeight - labelH) / 2.0f;
            StarainDraw.drawText(displayName, labelX, labelY,
                    GlassmorphismColors.TEXT_PRIMARY, f);
        }

        if (toggle != null) {
            toggle.render(mouseX, mouseY, partialTick);
        }
    }

    @Override
    protected boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (toggle != null && toggle.isHovered((int) mouseX, (int) mouseY)) {
                return toggle.mouseClicked(mouseX, mouseY, button);
            } else if (isHovered((int) mouseX, (int) mouseY) && onModuleClick != null) {
                onModuleClick.accept(module);
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (toggle != null) {
            return toggle.mouseReleased(mouseX, mouseY, button);
        }
        return false;
    }

    @Override
    protected boolean onMouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (toggle != null) {
            return toggle.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        }
        return false;
    }

    public Module getModule() {
        return module;
    }

    public void setModule(Module module) {
        this.module = module;
    }

    public float getItemHeight() {
        return itemHeight;
    }

    public void setItemHeight(float itemHeight) {
        this.itemHeight = itemHeight;
        this.height = itemHeight;
    }
}
