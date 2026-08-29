package com.eastern.ui.nitrogui;

import com.eastern.module.impl.render.ClickGui;
import com.eastern.Eastern;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.render.NitroTheme;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.types.RRect;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;


public final class NitroGuiUtil {

    private NitroGuiUtil() {}




    public static Font roboto(int nitroSize) {
        return SkiaFontManager.getFont("nitro-roboto", nitroSize * 0.5f);
    }


    public static Font robotoBold(int nitroSize) {
        return SkiaFontManager.getFont("nitro-roboto-bold", nitroSize * 0.5f);
    }


    public static Font clickguiIcon(int nitroSize) {
        return SkiaFontManager.getFont("nitro-clickgui-icon", nitroSize * 0.5f);
    }



    public static int accentColor() {
        ClickGui clickGui = Eastern.instance != null
                ? (ClickGui) Eastern.instance.getModuleManager().getModule(ClickGui.class) : null;
        return clickGui != null ? clickGui.getThemeColor() : 0xFFBB86FC;
    }


    public static int clientColor(int index) {
        return NitroTheme.getClientColor(index);
    }



    public static void renderShadow(Canvas canvas, float x, float y, float w, float h, float r, float blur) {
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setColor(0xFF000000);
            paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, blur, true));
            canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), paint);
        }
    }



    private static final Map<String, Image> IMAGE_CACHE = new HashMap<>();

    private static final java.util.Set<String> REGISTERED_TEXTURES = new java.util.HashSet<>();


    public static Image image(String name) {
        Image cached = IMAGE_CACHE.get(name);
        if (cached != null && !cached.isClosed()) return cached;
        try (InputStream is = NitroGuiUtil.class
                .getResourceAsStream("/assets/eastern/image/nitro/" + name)) {
            if (is == null) return null;
            Image img = Image.makeFromEncoded(is.readAllBytes());
            IMAGE_CACHE.put(name, img);
            return img;
        } catch (Throwable t) {
            return null;
        }
    }


    public static net.minecraft.util.Identifier identifier(String name) {
        net.minecraft.util.Identifier id = net.minecraft.util.Identifier.of("eastern", "image/nitro/" + name);
        if (REGISTERED_TEXTURES.add(id.toString())) {
            try (InputStream is = NitroGuiUtil.class
                    .getResourceAsStream("/assets/eastern/image/nitro/" + name)) {
                if (is != null) {
                    net.minecraft.client.texture.NativeImage img =
                            net.minecraft.client.texture.NativeImage.read(is);
                    net.minecraft.client.texture.NativeImageBackedTexture tex =
                            new net.minecraft.client.texture.NativeImageBackedTexture(() -> "eastern-" + name, img);
                    net.minecraft.client.MinecraftClient.getInstance().getTextureManager()
                            .registerTexture(id, tex);
                }
            } catch (Throwable ignored) {
            }
        }
        return id;
    }
}
