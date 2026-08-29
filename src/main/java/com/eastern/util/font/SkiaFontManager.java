package com.eastern.util.font;

import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Typeface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

// 字体总表：启动时把 assets 里的字体全 load 一遍，getFont 按名字+字号取缓存的 Skia Font
public class SkiaFontManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("SkiaFontManager");
    private static final Map<String, Typeface> typefaces = new HashMap<>();
    private static final Map<String, io.github.humbleui.skija.Font> fontCache = new HashMap<>();

    public static void init() {
        load("regular", "/assets/eastern/fonts/HarmonyOS_Sans_SC_Regular.ttf");
        load("medium", "/assets/eastern/fonts/HarmonyOS_Sans_SC_Medium.ttf");
        load("icon", "/assets/eastern/fonts/icon.ttf");
        load("navenIcon", "/assets/eastern/fonts/icon_naven.ttf");

        load("navenMisans", "/assets/eastern/fonts/naven-misans.ttf");

        load("poppins-regular", "/assets/eastern/fonts/Poppins-Regular.ttf");
        load("poppins-medium", "/assets/eastern/fonts/Poppins-Medium.ttf");
        load("poppins-semibold", "/assets/eastern/fonts/Poppins-SemiBold.ttf");



        load("inter-regular", "/assets/eastern/fonts/inter-regular.otf");
        load("inter-medium", "/assets/eastern/fonts/inter-medium.otf");
        load("inter-semibold", "/assets/eastern/fonts/inter-semibold.otf");
        load("inter-bold", "/assets/eastern/fonts/inter-bold.otf");

        load("minecraft-bold", "/assets/eastern/fonts/minecraft-bold.otf");

        load("pingfang", "/assets/eastern/fonts/PingFangSC-Regular.ttf");
        load("pingfang-light", "/assets/eastern/fonts/PingFangSC-Light.ttf");
        load("pingfang-hk", "/assets/eastern/fonts/pingfang_hk_regular.otf");
        load("tenacity-bold", "/assets/eastern/fonts/tenacity-bold.ttf");
        load("raleway-extrabold", "/assets/eastern/fonts/raleway-extrabold.ttf");
        load("roboto-black", "/assets/eastern/fonts/roboto-black.ttf");
        load("roboto-regular", "/assets/eastern/fonts/roboto-regular.ttf");
        load("museo500", "/assets/eastern/fonts/museo500.ttf");
        load("geologica", "/assets/eastern/fonts/geologica.ttf");
        load("ax-bold", "/assets/eastern/fonts/ax-bold.ttf");

        load("xyFont", "/assets/eastern/fonts/font.ttf");
        load("xyIcon", "/assets/eastern/fonts/icont.ttf");
        load("xyMaterial", "/assets/eastern/fonts/material.ttf");

        load("nitro-misans", "/assets/eastern/fonts/misans.ttf");
        load("nitro-misans-bold", "/assets/eastern/fonts/misans-bold.ttf");
        load("nitro-icon", "/assets/eastern/fonts/nitro-icon.ttf");

        load("nitro-nico", "/assets/eastern/fonts/icons.ttf");
        load("nitro-borel", "/assets/eastern/fonts/borel-regular.ttf");
        load("nitro-verdana", "/assets/eastern/fonts/verdana.ttf");
        load("nitro-baloo", "/assets/eastern/fonts/baloo.ttf");
        load("nitro-minecraft", "/assets/eastern/fonts/minecraft.ttf");

        load("nitro-wild", "/assets/eastern/fonts/wildfont.ttf");
        load("nitro-nunito", "/assets/eastern/fonts/nunitosans-10pt-regular.ttf");

        load("nitro-roboto", "/assets/eastern/fonts/roboto-regular.ttf");
        load("nitro-roboto-bold", "/assets/eastern/fonts/roboto-bold.ttf");
        load("nitro-clickgui-icon", "/assets/eastern/fonts/clickgui-icon.ttf");

        load("nitro-sf-bold", "/assets/eastern/fonts/sf-bold.ttf");


        load("segoe-symbol", "/assets/eastern/fonts/segoe-ui-symbol.ttf");

        load("opal-productsans", "/assets/eastern/fonts/productsans-medium.ttf");
        load("opal-productsans-bold", "/assets/eastern/fonts/productsans-bold.ttf");

        load("opalIcon", "/assets/eastern/fonts/opal-icon.ttf");

        load("starain-noto-regular", "/assets/eastern/fonts/starain-noto-regular.ttf");
        load("starain-noto-medium", "/assets/eastern/fonts/starain-noto-medium.ttf");
        load("starain-symbols", "/assets/eastern/fonts/starain-symbols.ttf");
        load("starain-symbols-fill", "/assets/eastern/fonts/starain-symbols-fill.ttf");
        load("starain-misans", "/assets/eastern/fonts/starain-misans.ttf");
        load("starain-urbanist", "/assets/eastern/fonts/starain-urbanist.ttf");
        load("starain-poppins-regular", "/assets/eastern/fonts/starain-poppins-regular.ttf");
        load("starain-poppins-medium", "/assets/eastern/fonts/starain-poppins-medium.ttf");
        load("starain-inter", "/assets/eastern/fonts/starain-inter.ttf");
        load("starain-montserrat", "/assets/eastern/fonts/starain-montserrat.ttf");
        load("starain-jetbrains", "/assets/eastern/fonts/starain-jetbrains.ttf");
        load("starain-googlesans-regular", "/assets/eastern/fonts/starain-googlesans-regular.ttf");
        load("starain-googlesans-medium", "/assets/eastern/fonts/starain-googlesans-medium.ttf");
        load("starain-productsans-medium", "/assets/eastern/fonts/starain-productsans-medium.ttf");
        load("starain-productsans-bold", "/assets/eastern/fonts/starain-productsans-bold.ttf");

        load("zen-opensans", "/assets/eastern/fonts/zen-opensans.ttf");
        load("zen-icon", "/assets/eastern/fonts/zen-icon.ttf");

        load("eastern2-misans", "/assets/eastern/fonts/eastern2-misans.ttf");
        load("eastern2-misans-bold", "/assets/eastern/fonts/eastern2-misans-bold.ttf");
        load("eastern2-material", "/assets/eastern/fonts/eastern2-material.ttf");


        load("rise-productsans-regular", "/assets/eastern/fonts/rise-productsans-regular.ttf");
        load("rise-productsans-medium", "/assets/eastern/fonts/rise-productsans-medium.ttf");
        load("rise-productsans-bold", "/assets/eastern/fonts/rise-productsans-bold.ttf");
        load("rise-harmonyos-regular", "/assets/eastern/fonts/rise-harmonyos-regular.ttf");
        load("rise-harmonyos-medium", "/assets/eastern/fonts/rise-harmonyos-medium.ttf");
    }

    public static io.github.humbleui.skija.Font getFont(String typefaceName, float size) {
        String key = typefaceName + "_" + size;
        return fontCache.computeIfAbsent(key, k -> {
            Typeface tf = typefaces.get(typefaceName);
            if (tf == null) return null;
            io.github.humbleui.skija.Font font = new io.github.humbleui.skija.Font(tf, size);
            font.setSubpixel(true);
            font.setEdging(io.github.humbleui.skija.FontEdging.ANTI_ALIAS);
            return font;
        });
    }

    public static io.github.humbleui.skija.Font getRegular(float size) {
        return getFont("regular", size);
    }

    public static io.github.humbleui.skija.Font getMedium(float size) {
        return getFont("medium", size);
    }

    public static io.github.humbleui.skija.Font getIcon(float size) {
        return getFont("icon", size);
    }

    public static io.github.humbleui.skija.Font getNavenIcon(float size) {
        return getFont("navenIcon", size);
    }


    public static io.github.humbleui.skija.Font getNavenMisans(float size) {
        return getFont("navenMisans", size);
    }

    public static io.github.humbleui.skija.Font getOpalIcon(float size) {
        return getFont("opalIcon", size);
    }




    public static io.github.humbleui.skija.Font getXyFont(float size) {
        return getFont("xyFont", size);
    }


    public static io.github.humbleui.skija.Font getXyIcon(float size) {
        return getFont("xyIcon", size);
    }


    public static io.github.humbleui.skija.Font getXyMaterial(float size) {
        return getFont("xyMaterial", size);
    }

    public static io.github.humbleui.skija.Font getPoppinsRegular(float size) {
        return getFont("poppins-regular", size);
    }

    public static io.github.humbleui.skija.Font getPoppinsMedium(float size) {
        return getFont("poppins-medium", size);
    }

    public static io.github.humbleui.skija.Font getPoppinsSemiBold(float size) {
        return getFont("poppins-semibold", size);
    }


    public static io.github.humbleui.skija.Font getInterRegular(float size) {
        return getFont("inter-regular", size);
    }

    public static io.github.humbleui.skija.Font getInterMedium(float size) {
        return getFont("inter-medium", size);
    }

    public static io.github.humbleui.skija.Font getInterSemiBold(float size) {
        return getFont("inter-semibold", size);
    }

    public static io.github.humbleui.skija.Font getInterBold(float size) {
        return getFont("inter-bold", size);
    }

    private static void load(String name, String path) {
        try (InputStream is = SkiaFontManager.class.getResourceAsStream(path)) {
            if (is == null) {
                return;
            }
            byte[] bytes = is.readAllBytes();
            if (bytes.length == 0) {
                return;
            }
            try (Data data = Data.makeFromBytes(bytes)) {
                Typeface typeface = io.github.humbleui.skija.FontMgr.getDefault().makeFromData(data);
                if (typeface == null) {
                    return;
                }
                typefaces.put(name, typeface);
                LOGGER.info("Successfully loaded font: {} ", name);
            }
        } catch (Exception ignored) {
        }
    }

    public static Typeface get(String name) {
        return typefaces.get(name);
    }

    public static Typeface getRegular() {
        return get("regular");
    }

    public static Typeface getMedium() {
        return get("medium");
    }

    public static Typeface getIcon() {
        return get("icon");
    }
}
