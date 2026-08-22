package com.eastern.util.font;

import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Typeface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class SkiaFontManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("SkiaFontManager");
    private static final Map<String, Typeface> typefaces = new HashMap<>();
    private static final Map<String, io.github.humbleui.skija.Font> fontCache = new HashMap<>();

    public static void init() {
        load("regular", "/assets/eastern/fonts/HarmonyOS_Sans_SC_Regular.ttf");
        load("medium", "/assets/eastern/fonts/HarmonyOS_Sans_SC_Medium.ttf");
        load("icon", "/assets/eastern/fonts/icon.ttf");
        load("navenIcon", "/assets/eastern/fonts/icon_naven.ttf");
        // OneConfig (Poppins) 字体，用于 OneConfig 风格 UI
        load("poppins-regular", "/assets/eastern/fonts/Poppins-Regular.ttf");
        load("poppins-medium", "/assets/eastern/fonts/Poppins-Medium.ttf");
        load("poppins-semibold", "/assets/eastern/fonts/Poppins-SemiBold.ttf");
        // OneConfig v0 (Inter) 字体，取自 OneConfig develop-v0 真实资源
        // 注意：字体必须放 fonts/（非 MC 保留的 font/ 目录），且文件名全小写，
        // 否则 MC 资源包扫描报 Invalid path（ModNioPackResources 校验）
        load("inter-regular", "/assets/eastern/fonts/inter-regular.otf");
        load("inter-medium", "/assets/eastern/fonts/inter-medium.otf");
        load("inter-semibold", "/assets/eastern/fonts/inter-semibold.otf");
        load("inter-bold", "/assets/eastern/fonts/inter-bold.otf");
        // OneConfig ModCard 无图标模块名使用的 Minecraft 像素字体
        load("minecraft-bold", "/assets/eastern/fonts/minecraft-bold.otf");
        // ArrayList 可选字体（PingFang 系 + Xylitol 精选）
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
        // TangX 通知字体（Xylitol 风格复刻，来自 Eastern 项目）
        load("xyFont", "/assets/eastern/fonts/font.ttf");
        load("xyIcon", "/assets/eastern/fonts/icont.ttf");
        load("xyMaterial", "/assets/eastern/fonts/material.ttf");
        // Nitro 字体（FontSet.MISANS/NITRO_ICON/NICO/BOREL/VERDANA/BALOO/MINECRAFT，Nitro 移植用）
        load("nitro-misans", "/assets/eastern/fonts/misans.ttf");
        load("nitro-misans-bold", "/assets/eastern/fonts/misans-bold.ttf");
        load("nitro-icon", "/assets/eastern/fonts/nitro-icon.ttf");
        // FontSet.NICO = icons.ttf（22 字形图标字体：F=FPS图标 O=时钟图标，GlyphTypeface 验证 F/O 键存在）
        load("nitro-nico", "/assets/eastern/fonts/icons.ttf");
        load("nitro-borel", "/assets/eastern/fonts/borel-regular.ttf");
        load("nitro-verdana", "/assets/eastern/fonts/verdana.ttf");
        load("nitro-baloo", "/assets/eastern/fonts/baloo.ttf");
        load("nitro-minecraft", "/assets/eastern/fonts/minecraft.ttf");
        // Nitro 通知字体（FontSet.WILD_FONT = wildfont.ttf / FontSet.NUNITO_SANS = nunitosans，DynamicIsland/通知用）
        load("nitro-wild", "/assets/eastern/fonts/wildfont.ttf");
        load("nitro-nunito", "/assets/eastern/fonts/nunitosans-10pt-regular.ttf");
        // Nitro ClickGUI 字体（FontSet.ROBOTO/ROBOTO_BOLD/CLICKGUI_ICON = Nitro assets 原版文件）
        load("nitro-roboto", "/assets/eastern/fonts/roboto-regular.ttf");
        load("nitro-roboto-bold", "/assets/eastern/fonts/roboto-bold.ttf");
        load("nitro-clickgui-icon", "/assets/eastern/fonts/clickgui-icon.ttf");
        // Nitro FontSet.SF_BOLD = sf-bold.ttf（GappleIndicator 数量文字用）
        load("nitro-sf-bold", "/assets/eastern/fonts/sf-bold.ttf");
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

    // ── TangX / Xylitol 通知字体（来自 Eastern 项目） ──

    /** Xy 主字体 font.ttf（通知文字） */
    public static io.github.humbleui.skija.Font getXyFont(float size) {
        return getFont("xyFont", size);
    }

    /** Xy 通知图标字体 icont.ttf */
    public static io.github.humbleui.skija.Font getXyIcon(float size) {
        return getFont("xyIcon", size);
    }

    /** Xy Material 图标字体 material.ttf（Simple 通知图标） */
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

    /** OneConfig v0 使用的 Inter 字体（Regular/Medium/SemiBold/Bold） */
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
