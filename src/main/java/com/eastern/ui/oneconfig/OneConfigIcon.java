package com.eastern.ui.oneconfig;

import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.Data;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.svg.SVGDOM;
import io.github.humbleui.types.Rect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OneConfig v0 图标渲染器（Phosphor 风格 SVG，取自 OneConfig develop-v0 真实资源）。
 * <p>
 * v0 的 SVG 图标颜色写死为 fill="white"，通过字符串替换注入目标色实现 tint；
 * 每个 SVG 的 viewBox 尺寸不同（256 或 24），渲染时解析并按比例缩放到目标矩形。
 */
public final class OneConfigIcon {
    private static final Logger LOGGER = LoggerFactory.getLogger("OneConfigIcon");

    private static final Pattern VIEWBOX = Pattern.compile("viewBox=\"0 0 (\\d+(?:\\.\\d+)?) (\\d+(?:\\.\\d+)?)\"");

    /** svg 根标签的 width/height（部分 oc1 图标无 viewBox 仅有尺寸，剥离前解析作兜底） */
    private static final Pattern ROOT_SIZE = Pattern.compile(
            "<svg[^>]*?\\swidth=\"(\\d+(?:\\.\\d+)?)(?:px)?\"[^>]*?\\sheight=\"(\\d+(?:\\.\\d+)?)(?:px)?\"");

    /** fill/stroke 的任意 hex 颜色值（#RGB / #RRGGBB / #RRGGBBAA） */
    private static final Pattern HEX_COLOR_ATTR =
            Pattern.compile("(fill|stroke)=\"#[0-9a-fA-F]{3,8}\"");

    /** svg 根节点的 width/height 属性（如 width="800px"）：skija 会优先按它渲染导致巨大图标，必须剥离。
     *  仅处理 <svg ...> 根标签，避免误删内部 <rect width=...> 等元素属性 */
    private static String stripRootSize(String svg) {
        int open = svg.indexOf("<svg");
        if (open < 0) return svg;
        int close = svg.indexOf('>', open);
        if (close < 0) return svg;
        String head = svg.substring(open, close)
                .replaceAll("\\s(width|height)\\s*=\\s*\"[^\"]*\"", "");
        return svg.substring(0, open) + head + svg.substring(close);
    }

    /** 图标名 → 图标文件名（assets/eastern 下）。有 v1（oc1）等价资产的控件/分类图标一律用 v1 */
    public static final String LOGO = "oc/icons/OneConfigFullDark";
    public static final String COPYRIGHT_FILL = "oc/icons/CopyrightFill"; // Credits（v0 更好看）
    public static final String FADERS = "oc1/hud";                     // HUD 分类（v1）
    public static final String USERS = "oc/icons/users-02";
    public static final String BRUSH = "oc1/paintbrush";               // v1
    public static final String SETTINGS = "oc/icons/settings-02";      // Preferences（v0 更好看）
    public static final String LAYOUT = "oc1/hud";                     // Edit HUD（v1）
    public static final String X_CLOSE = "oc1/close";                  // Close（v1）
    public static final String ARROW_LEFT = "oc1/left-arrow";          // v1
    public static final String ARROW_RIGHT = "oc1/right-arrow";        // v1
    public static final String CARET_RIGHT = "oc1/right-arrow";        // 面包屑（v1）
    public static final String SEARCH = "oc1/search";                  // v1
    public static final String HEART_FILL = "oc1/star-filled";         // 收藏（v1 用星形）
    public static final String HEART_OUTLINE = "oc1/star";
    public static final String DROPDOWN = "oc/old-icons/DropdownList";
    public static final String CHECKBOX_TICK = "oc/old-icons/CheckboxTick";
    public static final String CHEVRON_UP = "oc1/up";                  // stepper（v1）
    public static final String CHEVRON_DOWN = "oc1/down";              // stepper（v1）
    public static final String KEYSTROKE = "oc1/keyboard";             // v1
    public static final String COG = "oc1/cog";                        // v1（EditHUD 模块设置入口）
    /** 通知图标（OneConfig 真实资产） */
    public static final String INFO_ARROW = "oc/icons/InfoArrow";
    public static final String CHECK_CIRCLE = "oc/old-icons/CheckCircle";
    public static final String WARNING = "oc/old-icons/Warning";
    public static final String ERROR = "oc/old-icons/Error";
    /** 侧栏分类图标（v1 优先；player/world 无 v1 等价资产保留 v0；movement/configs 用回 v0） */
    public static final String CAT_CLIENT = "oc1/console";       // v1
    // ===== Music Player（oc1 风格补齐） =====
    public static final String MUSIC = "oc1/music";              // Music 页（sidebar）
    public static final String PLAY = "oc1/play";
    public static final String PAUSE = "oc1/pause";
    public static final String SKIP_NEXT = "oc1/skip-next";
    public static final String SKIP_PREV = "oc1/skip-prev";
    public static final String VOLUME = "oc1/volume";
    public static final String SHUFFLE = "oc1/shuffle";          // 曲库已有
    public static final String REFRESH = "oc1/refresh";          // Loop 图标（曲库已有）
    public static final String CAT_COMBAT = "oc1/combat";        // v1
    public static final String CAT_MISC = "oc1/qol";             // v1（quality of life）
    public static final String CAT_MOVEMENT = "oc/icons/movement"; // v0 更好看
    public static final String CAT_PLAYER = "oc/icons/player";   // 无 v1 等价
    public static final String CAT_RENDER = "oc1/eye";           // v1
    public static final String CAT_WORLD = "oc/icons/world";     // 无 v1 等价
    public static final String CONFIGS = "oc/icons/configsicon"; // v0 更好看

    /** 多色图标（品牌 Logo）：不做单色 tint 替换 */
    private static final Set<String> MULTICOLOR = Set.of(LOGO);

    private record IconEntry(SVGDOM dom, float vbW, float vbH) {}

    private static final Map<String, byte[]> RAW_CACHE = new HashMap<>();
    private static final Map<Long, IconEntry> DOM_CACHE = new HashMap<>();
    private static final Set<Long> FAILED = new HashSet<>();

    private OneConfigIcon() {}

    private static byte[] load(String name) {
        return RAW_CACHE.computeIfAbsent(name, n -> {
            String path = "/assets/eastern/" + n + ".svg";
            try (java.io.InputStream is = OneConfigIcon.class.getResourceAsStream(path)) {
                if (is == null) {
                    LOGGER.warn("Missing OneConfig icon: {}", path);
                    return new byte[0];
                }
                return is.readAllBytes();
            } catch (Exception e) {
                LOGGER.warn("Failed to load OneConfig icon: {}", path, e);
                return new byte[0];
            }
        });
    }

    private static String toHex(int color) {
        return String.format("#%02X%02X%02X", (color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF);
    }

    private static IconEntry makeDom(String name, int color) {
        byte[] raw = load(name);
        if (raw.length == 0) return null;
        try {
            String original = new String(raw, StandardCharsets.UTF_8);
            String svg = stripRootSize(original);
            if (!MULTICOLOR.contains(name)) {
                // 单色图标：currentColor / 颜色名 / 任意 hex 全部 tint 成目标色
                svg = svg.replace("currentColor", toHex(color))
                        .replace("fill=\"white\"", "fill=\"" + toHex(color) + "\"")
                        .replace("fill=\"#fff\"", "fill=\"" + toHex(color) + "\"")
                        .replace("fill=\"#FFFFFF\"", "fill=\"" + toHex(color) + "\"")
                        .replace("stroke=\"white\"", "stroke=\"" + toHex(color) + "\"")
                        .replace("stroke=\"#fff\"", "stroke=\"" + toHex(color) + "\"")
                        .replace("stroke=\"#FFFFFF\"", "stroke=\"" + toHex(color) + "\"");
                svg = HEX_COLOR_ATTR.matcher(svg).replaceAll("$1=\"" + toHex(color) + "\"");
            }

            // 尺寸解析：优先 viewBox；oc1 无 viewBox 的图标（如 search）回退根标签 width/height
            float vbW = 24f, vbH = 24f;
            Matcher m = VIEWBOX.matcher(svg);
            if (m.find()) {
                vbW = Float.parseFloat(m.group(1));
                vbH = Float.parseFloat(m.group(2));
            } else {
                Matcher rs = ROOT_SIZE.matcher(original);
                if (rs.find()) {
                    vbW = Float.parseFloat(rs.group(1));
                    vbH = Float.parseFloat(rs.group(2));
                }
            }

            try (Data data = Data.makeFromBytes(svg.getBytes(StandardCharsets.UTF_8))) {
                SVGDOM dom = new SVGDOM(data);
                dom.setContainerSize(vbW, vbH);
                return new IconEntry(dom, vbW, vbH);
            }
        } catch (Throwable t) {
            LOGGER.warn("Failed to parse OneConfig icon: {}", name, t);
            return null;
        }
    }

    private static IconEntry domFor(String name, int color) {
        long key = ((long) name.hashCode() << 32) | (color & 0xFFFFFFFFL);
        if (FAILED.contains(key)) return null;
        IconEntry entry = DOM_CACHE.get(key);
        if (entry == null) {
            entry = makeDom(name, color);
            if (entry == null) {
                FAILED.add(key);
                return null;
            }
            DOM_CACHE.put(key, entry);
        }
        return entry;
    }

    /** 在 (x, y) 绘制缩放到 w×h 的图标（保持宽高比，水平/垂直居中于目标矩形） */
    public static void draw(Canvas canvas, String name, float x, float y, float w, float h, int color) {
        IconEntry entry = domFor(name, color);
        if (entry == null) return;

        float alpha = ((color >>> 24) & 0xFF) / 255f;
        // 保持比例，fit 到目标矩形并居中
        float scale = Math.min(w / entry.vbW(), h / entry.vbH());
        float dw = entry.vbW() * scale, dh = entry.vbH() * scale;
        float dx = x + (w - dw) / 2f, dy = y + (h - dh) / 2f;

        canvas.save();
        canvas.translate(dx, dy);
        canvas.scale(scale, scale);
        if (alpha < 1f) {
            try (Paint p = new Paint().setAlphaf(alpha)) {
                canvas.saveLayer(Rect.makeWH(entry.vbW(), entry.vbH()), p);
                entry.dom().render(canvas);
                canvas.restore();
            }
        } else {
            entry.dom().render(canvas);
        }
        canvas.restore();
    }

    /** 在 (cx, cy) 中心绘制 size×size 的图标 */
    public static void drawCentered(Canvas canvas, String name, float cx, float cy, float size, int color) {
        draw(canvas, name, cx - size / 2f, cy - size / 2f, size, size, color);
    }

    /* ===== PNG 资源（客户端 logo 等位图） ===== */

    private static final Map<String, io.github.humbleui.skija.Image> PNG_CACHE = new HashMap<>();
    private static final Set<String> PNG_FAILED = new HashSet<>();

    /** 绘制 PNG（保持宽高比 fit 到 w×h 居中），path 相对 /assets/eastern/（含 .png 扩展名） */
    public static void drawPng(Canvas canvas, String path, float x, float y, float w, float h) {
        io.github.humbleui.skija.Image img = PNG_CACHE.get(path);
        if (img == null) {
            if (PNG_FAILED.contains(path)) return;
            String full = "/assets/eastern/" + path;
            try (java.io.InputStream is = OneConfigIcon.class.getResourceAsStream(full)) {
                if (is == null) {
                    LOGGER.warn("Missing png: {}", full);
                    PNG_FAILED.add(path);
                    return;
                }
                img = io.github.humbleui.skija.Image.makeFromEncoded(is.readAllBytes());
                PNG_CACHE.put(path, img);
            } catch (Exception e) {
                LOGGER.warn("Failed to load png: {}", full, e);
                PNG_FAILED.add(path);
                return;
            }
        }
        float iw = img.getWidth(), ih = img.getHeight();
        float scale = Math.min(w / iw, h / ih);
        float dw = iw * scale, dh = ih * scale;
        canvas.save();
        canvas.translate(x + (w - dw) / 2f, y + (h - dh) / 2f);
        canvas.scale(scale, scale);
        canvas.drawImage(img, 0f, 0f);
        canvas.restore();
    }
}
