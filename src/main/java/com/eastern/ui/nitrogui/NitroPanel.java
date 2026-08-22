package com.eastern.ui.nitrogui;

import com.eastern.Eastern;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Nitro ui/clickgui/dropdown/component/PanelComponent.java 1:1（背景替换为灵动岛质感）。
 * <p>
 * - squircle r8 半透明深灰(0x80090909) 背景（透出全屏 blur 基底 = 灵动岛玻璃感）+ SOLID blur7 阴影
 * - 顶栏 28：分类图标 + ROBOTO_BOLD 22 分类名
 * - 模块行高 20，maxHeight 260，squircle r10 clip 内容，滚动条（右缘 3px）
 * - 顶栏左键拖动（dragged 后不再参与自动布局）
 */
public class NitroPanel {

    /** 灵动岛质感面板背景：Opal renderIslandBackground 深灰半透明 (9,9,9,128)，透出全屏 blur 基底 */
    private static final int ISLAND_BG = 0x80090909;
    /** 面板投影（SOLID blur7，灵动岛光晕色） */
    private static final int SHADOW_COLOR = 0x66000000;
    private static final float TOP_BAR_HEIGHT = 28f;
    private final Category category;
    private final List<NitroModuleButton> components;
    private final NitroScroll scrollComponent = new NitroScroll();
    public static final float WIDTH = 145;
    private float height;
    private float x, y, dragX, dragY;
    /** 该面板所在行的基准 y（换行布局 + 打开动画下落用） */
    private float baseY;
    private boolean dragged, dragging;

    public NitroPanel(Category category) {
        this.category = category;
        this.components = Eastern.instance.getModuleManager().getModulesByCategory(category)
                .stream()
                .map(NitroModuleButton::new)
                .collect(Collectors.toList());
    }

    public float getWidth() {
        return WIDTH;
    }

    public float getHeight() {
        return height;
    }

    public int getModuleCount() {
        return components.size();
    }

    public boolean isDragged() {
        return dragged;
    }

    public void setX(float x) {
        this.x = x;
    }

    public void setY(float y) {
        this.y = y;
    }

    public void setBaseY(float baseY) {
        this.baseY = baseY;
    }

    public float getBaseY() {
        return baseY;
    }

    /**
     * Nitro clickgui-icon.ttf 字形映射（实测指认，非 ordinal 顺序）：
     * a=Combat b=Move c=Player d=Render；World/Exploit/HUD 走 Material icon 回退
     */
    private static String nitroIconChar(Category category) {
        return switch (category) {
            case Combat -> "a";
            case Move -> "b";
            case Player -> "c";
            case Render -> "d";
            default -> null;
        };
    }

    /**
     * Material icon 回退映射：World=PUBLIC(地球)、Exploit=BUG_REPORT(虫子)、HUD=DASHBOARD(仪表盘)
     */
    private static String materialIcon(Category category) {
        return switch (category) {
            case World -> Icon.PUBLIC;
            case Exploits -> Icon.BUG_REPORT;
            default -> Icon.DASHBOARD;
        };
    }

    public void drawScreen(Canvas canvas, float mouseX, float mouseY, float partialTicks) {
        if (dragging) {
            x = mouseX - dragX;
            y = mouseY - dragY;
        }

        scrollComponent.animate();

        // 背景：灵动岛质感（半透明深灰 0x80090909 透出全屏 blur 基底）+ SOLID blur7 阴影
        try (Paint shadowPaint = new Paint()) {
            shadowPaint.setAntiAlias(true);
            shadowPaint.setColor(SHADOW_COLOR);
            shadowPaint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.SOLID, 7, false));
            canvas.drawRRect(RRect.makeXYWH(x, y, WIDTH, height, 8f), shadowPaint);
        }
        SkiaRenderer.drawSquircle(canvas, x, y, WIDTH, height, 8f, ISLAND_BG);

        // title
        Font font22 = NitroGuiUtil.robotoBold(22);
        if (font22 != null) {
            String iconChar = nitroIconChar(category);
            if (iconChar != null) {
                // Nitro clickgui-icon 字形（原版 drawString(x+6, y+8) cap-top 语义）
                Font icon = NitroGuiUtil.clickguiIcon(32);
                if (icon != null) {
                    NitroSettingComponent.drawString(canvas, iconChar, x + 6f, y + 8f, icon, -1);
                }
            } else {
                // World/Exploit/HUD：Eastern Material icon（原生 Panel 同款居中公式）
                Font icon = SkiaFontManager.getIcon(15f);
                if (icon != null) {
                    float cap = icon.getMetrics().getCapHeight();
                    SkiaRenderer.drawString(canvas, materialIcon(category), x + 6f,
                            y + TOP_BAR_HEIGHT / 2f + cap / 2f, icon, -1);
                }
            }
            NitroSettingComponent.drawString(canvas, category.getName(), x + 28f, y + 10f, font22, -1);
        }

        float rectHeight = 20f;
        float contentY = y + TOP_BAR_HEIGHT;

        float componentHeight = 0f;

        for (NitroModuleButton component : components) {
            component.setX(x);
            component.setY((float) (contentY + componentHeight + Math.round(scrollComponent.getScroll() * 2f) / 2f));
            component.setWidth(WIDTH);
            component.setHeight(rectHeight);
            componentHeight += component.getHeight() + component.getExpandHeight();
        }

        int maxHeight = 260;

        height = Math.min(TOP_BAR_HEIGHT + componentHeight, maxHeight);

        float contentHeight = height - TOP_BAR_HEIGHT;

        canvas.save();
        canvas.clipPath(SkiaRenderer.squirclePath(x, y, WIDTH, height, 10f), true);

        for (NitroModuleButton component : components) {
            component.drawScreen(canvas, mouseX, mouseY, partialTicks);
        }

        scrollComponent.setMax(-(componentHeight - contentHeight));

        if (componentHeight > maxHeight) {
            float scrollPadding = 8f;
            scrollComponent.renderScrollBar(canvas, x + WIDTH - 3, contentY + scrollPadding,
                    contentHeight - scrollPadding * 2);
            scrollComponent.setMax(-(componentHeight - contentHeight));
        }

        canvas.restore();
    }

    public void mouseClicked(float mouseX, float mouseY, int mouseButton) {
        if (isHovering(x, y, WIDTH, TOP_BAR_HEIGHT, mouseX, mouseY) && mouseButton == 0) {
            this.dragging = true;
            this.dragged = true;
            this.dragX = (float) (mouseX - x);
            this.dragY = (float) (mouseY - y);
        }

        for (NitroModuleButton component : components) {
            component.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    public void mouseReleased(float mouseX, float mouseY, int state) {
        this.dragging = false;
        for (NitroModuleButton component : components) {
            component.mouseReleased(mouseX, mouseY, state);
        }
    }

    public void keyTyped(char typedChar, int keyCode) {
        for (NitroModuleButton component : components) {
            component.keyTyped(typedChar, keyCode);
        }
    }

    public void keyPressed(int keyCode, int scanCode, int modifiers) {
        for (NitroModuleButton component : components) {
            component.keyPressed(keyCode, scanCode, modifiers);
        }
    }

    public void mouseScrolled(float mouseX, float mouseY, int scrollX, int scrollY) {
        if (isHovering(x, y, WIDTH, height, mouseX, mouseY)) {
            scrollComponent.onScroll(scrollY);
        }
    }

    private static boolean isHovering(float x, float y, float w, float h, float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }
}
