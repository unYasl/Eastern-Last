package com.eastern.util.font;

import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Typeface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

// 字体总表：懒加载——init() 只预加载启动画面必需的核心字体，其余首次 getFont 时才从 assets 读取解析
// （字体目录 160MB+，全量同步加载曾是启动拖沓的元凶）
public class SkiaFontManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("SkiaFontManager");
    private static final Map<String, String> FONT_PATHS = new HashMap<>();
    private static final Map<String, Typeface> typefaces = new HashMap<>();
    private static final Map<String, io.github.humbleui.skija.Font> fontCache = new HashMap<>();

    static {
        register("regular", "/assets/eastern/fonts/HarmonyOS_Sans_SC_Regular.ttf");
        register("medium", "/assets/eastern/fonts/HarmonyOS_Sans_SC_Medium.ttf");
        register("icon", "/assets/eastern/fonts/icon.ttf");
        register("navenIcon", "/assets/eastern/fonts/icon_naven.ttf");

        register("navenMisans", "/assets/eastern/fonts/naven-misans.ttf");

        register("poppins-regular", "/assets/eastern/fonts/Poppins-Regular.ttf");
        register("poppins-medium", "/assets/eastern/fonts/Poppins-Medium.ttf");
        register("poppins-semibold", "/assets/eastern/fonts/Poppins-SemiBold.ttf");



        register("inter-regular", "/assets/eastern/fonts/inter-regular.otf");
        register("inter-medium", "/assets/eastern/fonts/inter-medium.otf");
        register("inter-semibold", "/assets/eastern/fonts/inter-semibold.otf");
        register("inter-bold", "/assets/eastern/fonts/inter-bold.otf");

        register("minecraft-bold", "/assets/eastern/fonts/minecraft-bold.otf");

        register("pingfang", "/assets/eastern/fonts/PingFangSC-Regular.ttf");
        register("pingfang-light", "/assets/eastern/fonts/PingFangSC-Light.ttf");
        register("pingfang-hk", "/assets/eastern/fonts/pingfang_hk_regular.otf");
        register("tenacity-bold", "/assets/eastern/fonts/tenacity-bold.ttf");
        register("raleway-extrabold", "/assets/eastern/fonts/raleway-extrabold.ttf");
        register("roboto-black", "/assets/eastern/fonts/roboto-black.ttf");
        register("roboto-regular", "/assets/eastern/fonts/roboto-regular.ttf");
        register("museo500", "/assets/eastern/fonts/museo500.ttf");
        register("geologica", "/assets/eastern/fonts/geologica.ttf");
        register("ax-bold", "/assets/eastern/fonts/ax-bold.ttf");

        register("xyFont", "/assets/eastern/fonts/font.ttf");
        register("xyIcon", "/assets/eastern/fonts/icont.ttf");
        register("xyMaterial", "/assets/eastern/fonts/material.ttf");

        register("nitro-misans", "/assets/eastern/fonts/misans.ttf");
        register("nitro-misans-bold", "/assets/eastern/fonts/misans-bold.ttf");
        register("nitro-icon", "/assets/eastern/fonts/nitro-icon.ttf");

        register("nitro-nico", "/assets/eastern/fonts/icons.ttf");
        register("nitro-borel", "/assets/eastern/fonts/borel-regular.ttf");
        register("nitro-verdana", "/assets/eastern/fonts/verdana.ttf");
        register("nitro-baloo", "/assets/eastern/fonts/baloo.ttf");
        register("nitro-minecraft", "/assets/eastern/fonts/minecraft.ttf");

        register("nitro-wild", "/assets/eastern/fonts/wildfont.ttf");
        register("nitro-nunito", "/assets/eastern/fonts/nunitosans-10pt-regular.ttf");

        register("nitro-roboto", "/assets/eastern/fonts/roboto-regular.ttf");
        register("nitro-roboto-bold", "/assets/eastern/fonts/roboto-bold.ttf");
        register("nitro-clickgui-icon", "/assets/eastern/fonts/clickgui-icon.ttf");

        register("nitro-sf-bold", "/assets/eastern/fonts/sf-bold.ttf");


        register("segoe-symbol", "/assets/eastern/fonts/segoe-ui-symbol.ttf");

        register("opal-productsans", "/assets/eastern/fonts/productsans-medium.ttf");
        register("opal-productsans-bold", "/assets/eastern/fonts/productsans-bold.ttf");

        register("opalIcon", "/assets/eastern/fonts/opal-icon.ttf");

        register("starain-noto-regular", "/assets/eastern/fonts/starain-noto-regular.ttf");
        register("starain-noto-medium", "/assets/eastern/fonts/starain-noto-medium.ttf");
        register("starain-symbols", "/assets/eastern/fonts/starain-symbols.ttf");
        register("starain-symbols-fill", "/assets/eastern/fonts/starain-symbols-fill.ttf");
        register("starain-misans", "/assets/eastern/fonts/starain-misans.ttf");
        register("starain-urbanist", "/assets/eastern/fonts/starain-urbanist.ttf");
        register("starain-poppins-regular", "/assets/eastern/fonts/starain-poppins-regular.ttf");
        register("starain-poppins-medium", "/assets/eastern/fonts/starain-poppins-medium.ttf");
        register("starain-inter", "/assets/eastern/fonts/starain-inter.ttf");
        register("starain-montserrat", "/assets/eastern/fonts/starain-montserrat.ttf");
        register("starain-jetbrains", "/assets/eastern/fonts/starain-jetbrains.ttf");
        register("starain-googlesans-regular", "/assets/eastern/fonts/starain-googlesans-regular.ttf");
        register("starain-googlesans-medium", "/assets/eastern/fonts/starain-googlesans-medium.ttf");
        register("starain-productsans-medium", "/assets/eastern/fonts/starain-productsans-medium.ttf");
        register("starain-productsans-bold", "/assets/eastern/fonts/starain-productsans-bold.ttf");

        register("zen-opensans", "/assets/eastern/fonts/zen-opensans.ttf");
        register("zen-icon", "/assets/eastern/fonts/zen-icon.ttf");

        register("eastern2-misans", "/assets/eastern/fonts/eastern2-misans.ttf");
        register("eastern2-misans-bold", "/assets/eastern/fonts/eastern2-misans-bold.ttf");
        register("eastern2-material", "/assets/eastern/fonts/eastern2-material.ttf");


        register("rise-productsans-regular", "/assets/eastern/fonts/rise-productsans-regular.ttf");
        register("rise-productsans-medium", "/assets/eastern/fonts/rise-productsans-medium.ttf");
        register("rise-productsans-bold", "/assets/eastern/fonts/rise-productsans-bold.ttf");
        register("rise-harmonyos-regular", "/assets/eastern/fonts/rise-harmonyos-regular.ttf");
        register("rise-harmonyos-medium", "/assets/eastern/fonts/rise-harmonyos-medium.ttf");
    }

    public static void init() {
        // 只预加载启动画面/主菜单/HUD 必需的核心字体，其余懒加载
        load("regular");
        load("medium");
        load("icon");
    }

    private static void register(String name, String path) {
        FONT_PATHS.put(name, path);
    }

    private static void load(String name) {
        if (typefaces.containsKey(name)) return;
        String path = FONT_PATHS.get(name);
        if (path == null) return;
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

    public static synchronized io.github.humbleui.skija.Font getFont(String typefaceName, float size) {
        String key = typefaceName + "_" + size;
        io.github.humbleui.skija.Font cached = fontCache.get(key);
        if (cached != null) return cached;

        if (!typefaces.containsKey(typefaceName)) {
            load(typefaceName);
        }
        Typeface tf = typefaces.get(typefaceName);
        if (tf == null) return null;
        io.github.humbleui.skija.Font font = new io.github.humbleui.skija.Font(tf, size);
        font.setSubpixel(true);
        font.setEdging(io.github.humbleui.skija.FontEdging.ANTI_ALIAS);
        fontCache.put(key, font);
        return font;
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

    public static Typeface get(String name) {
        if (!typefaces.containsKey(name)) {
            load(name);
        }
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
