package com.eastern.module.impl.hud;

import com.eastern.Eastern;
import com.eastern.event.EventBus;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.module.impl.world.Scaffold;
import com.eastern.util.IMinecraft;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.ColorFilter;
import io.github.humbleui.skija.ColorMatrix;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.GradientStyle;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.Matrix33;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.Point;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTextureView;
import net.minecraft.client.texture.Sprite;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.function.Consumer;

/**
 * Scaffold 方块计数指示器 HUD（Opal ScaffoldIsland 风格 + Eastern 定制）。
 * <p>
 * 【Opal 原版结构】
 * - 细进度条 85x2.5：槽 darker0.55，填充水平渐变 darker0.4→原色
 * - 双行文本："N blocks" / "N b/s"
 * - 全部颜色由手持方块 DefaultMapColor 驱动（换方块自动换肤）
 * <p>
 * 【Eastern 定制】
 * - HUDModule 化：EditHUD 拖拽定位 / Scale / Shadow / Blur / Corner Radius 全可调
 * - 3D 等距方块图标（BakedQuad 三面贴图 + ColorMatrix 光照，背包物品同款立体感）
 * - 左侧辉光竖条（TargetHud drawDropShadow 同款：1px 竖条 + blur 辉光，颜色跟 MapColor）
 * - backdrop blur（基类 Blur 设置）+ 外投影（基类 Shadow 设置）
 * - 数量 = hotbar+副手总量（SSNG 语义），进度 = 总量/启用时基准
 * - b/s = Scaffold place() 成功时间戳 1s 滑动窗口
 */
public class ScaffoldCounterModule extends HUDModule implements IMinecraft {

    // ===== 设置 =====
    public final NumberValue radius = new NumberValue("Corner Radius", 5F, 0F, 12F, 1F);
    public final NumberValue scalePct = new NumberValue("Scale", 100F, 50F, 200F, 5F);

    // ===== Opal ScaffoldIsland 几何 =====
    private static final float BAR_W = 85f;       // 进度条宽
    private static final float ISLAND_H = 25f;    // 整体高
    private static final float ICON_X = 5.5f;     // 圆形图标底 x
    private static final float ICON_Y = 4f;       // 圆形图标底 y
    private static final float ICON_D = 17f;      // 圆形图标底直径
    private static final float BAR_X = 28f;       // 进度条 x
    private static final float BAR_Y = 11.5f;     // 进度条 y
    private static final float TEXT_X_OFF = BAR_X + BAR_W + 7f; // 文本 x

    // 辉光竖条（TargetHud 同款：blur 8 → sigma 4，spread 0.01）
    private static final float BAR_GLOW_SIGMA = 4f;
    private static final float BAR_GLOW_SPREAD = 0.01f;

    private static final int BG_COLOR = 0x64000000;   // (0,0,0,100)
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFFA0A6B0;

    // ===== 渲染状态 =====
    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;
    private float animatedBarW = -1f;   // 进度条宽度指数平滑动画
    private long lastFrameMs = 0L;

    // block atlas readback 缓存（key=GL id，atlas 重建时 id 变化自动失效）
    private static Image blockAtlasCache;
    private static int blockAtlasGlIdCache;

    public ScaffoldCounterModule() {
        super("ScaffoldCounter", "Block count indicator for Scaffold (Opal style).", 0.5f, 0.55f);
    }

    @Override
    public float getScale() {
        return Math.max(0.5f, Math.min(2f, scalePct.getValue() / 100f));
    }

    @Override
    public void setScale(float scale) {
        super.setScale(scale);
        scalePct.setValue(scale * 100f);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
        animatedBarW = -1f;
        lastFrameMs = 0L;
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    // ========== 主渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.player == null || client.world == null) return;

        Scaffold scaffold = Eastern.instance.getModuleManager().getModule(Scaffold.class);
        if (scaffold == null || !scaffold.isEnabled()) return;
        if (client.currentScreen != null) {
            if (!(client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen)) return;
        }

        render(event, client, scaffold);
    }

    private void render(RenderSkiaEvent event, MinecraftClient client, Scaffold scaffold) {
        int count = Math.max(0, scaffold.getBlockCountHotbar());
        float rate = scaffold.getCountRate();
        int bps = scaffold.getBlocksPerSecond();

        // 数据源（GL 操作在 Skia 回调外）
        ItemStack handStack = scaffold.getHeldBlockStack();
        BlockItem blockItem = handStack.getItem() instanceof BlockItem bi ? bi : null;
        int baseColor = blockItem != null ? mapColorOf(blockItem) : 0xFFFFFF;
        FaceSprites faces = blockItem != null ? getFaceSprites(blockItem) : null;
        Image atlas = faces != null ? getBlockAtlasImage(faces.top()) : null;

        Font titleFont = SkiaFontManager.getInterSemiBold(8f);
        Font bodyFont = SkiaFontManager.getInterRegular(8f);
        Font footerFont = SkiaFontManager.getInterRegular(6f);
        if (titleFont == null || bodyFont == null || footerFont == null) return;

        String countText = count + " ";
        String unitText = "block" + (count != 1 ? "s" : "");
        String bpsText = bps + " b/s";
        float line1W = SkiaRenderer.getStringWidth(countText, titleFont)
                + SkiaRenderer.getStringWidth(unitText, bodyFont);
        float line2W = SkiaRenderer.getStringWidth(bpsText, footerFont);
        float width = 130f + Math.max(line1W, line2W);

        // 进度条宽度动画（指数平滑 ≈ Opal EASE_OUT_EXPO 200ms）
        long now = System.currentTimeMillis();
        float targetW = rate * BAR_W;
        if (animatedBarW < 0f) {
            animatedBarW = targetW;
        } else if (lastFrameMs > 0L) {
            float dtMs = Math.min(100f, now - lastFrameMs);
            float decay = (float) Math.pow(0.02, dtMs / 200f);
            animatedBarW += (targetW - animatedBarW) * (1f - decay);
        }
        lastFrameMs = now;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        Surface surface = SkiaRenderer.getSurface();
        Image backdrop = isBlurEnabled() && surface != null
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        final float fW = width, fBarW = animatedBarW;
        final int fColor = 0xFF000000 | (baseColor & 0xFFFFFF);
        final FaceSprites fFaces = faces;
        final Image fAtlas = atlas;
        final String fCount = countText, fUnit = unitText, fBps = bpsText;
        final Font fTitle = titleFont, fBody = bodyFont, fFooter = footerFont;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(originX, originY);
            canvas.scale(hudScale, hudScale);
            // bottom-anchor（基类约定）：originY = 框底，内容画 [-H, 0]
            draw(canvas, 0f, -ISLAND_H, fW,
                    fFaces, fAtlas, fColor,
                    fCount, fUnit, fBps, fTitle, fBody, fFooter, fBarW,
                    backdrop, surface != null ? surface.getWidth() : 0,
                    surface != null ? surface.getHeight() : 0, 1f);
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    /** 实际绘制（local 坐标系：x=0, yTop=框顶；实际渲染与 EditHUD 预览共用） */
    private void draw(Canvas canvas, float x, float yTop, float width,
                      FaceSprites faces, Image atlas, int color,
                      String countText, String unitText, String bpsText,
                      Font titleFont, Font bodyFont, Font footerFont, float barW,
                      Image backdrop, int fbW, int fbH, float alpha) {
        float r = Math.min(radius.getValue(), Math.min(width, ISLAND_H) / 2f);
        int aBg = SkiaRenderer.multiplyAlpha(BG_COLOR, alpha);

        // 1. 外投影（基类 Shadow 设置；Watermark 模式：DIFFERENCE clip + blur）
        if (isShadowEnabled()) {
            float sigma = getShadowRadius() / 2f;
            try (Paint sp = new Paint()) {
                sp.setColor(SkiaRenderer.multiplyAlpha(0x55000000, alpha));
                sp.setImageFilter(ImageFilter.makeBlur(sigma, sigma, FilterTileMode.DECAL));
                canvas.save();
                SkiaRenderer.clipRRect(canvas, x - 2f, yTop - 2f, width + 4f, ISLAND_H + 4f, r, ClipMode.DIFFERENCE);
                canvas.drawRRect(RRect.makeXYWH(x - 2f, yTop - 2f, width + 4f, ISLAND_H + 4f, r), sp);
                canvas.restore();
            }
        }

        // 2. 背景：圆角 clip 内 backdrop blur + (0,0,0,100)（每像素只画一次防暗带）
        canvas.save();
        if (r > 0.01f) {
            SkiaRenderer.clipRRect(canvas, x, yTop, width, ISLAND_H, r, ClipMode.INTERSECT);
        } else {
            canvas.clipRect(Rect.makeXYWH(x, yTop, width, ISLAND_H), ClipMode.INTERSECT);
        }
        if (backdrop != null && fbW > 0 && fbH > 0) {
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), 1f);
        }
        SkiaRenderer.drawRect(canvas, x, yTop, width, ISLAND_H, aBg);
        canvas.restore();

        // 3. 左辉光竖条（TargetHud drawDropShadow 同款几何：1px, y+2.5, h-5, blur 辉光）
        //    颜色跟 MapColor 主题（非 TargetHud 的纯白 —— 与进度条/图标同色系更和谐）
        float glowX = x, glowY = yTop + 2.5f, glowW = 1f, glowH = ISLAND_H - 5f;
        int barColor = SkiaRenderer.multiplyAlpha(color, alpha);
        drawGlow(canvas, glowX, glowY, glowW, glowH, SkiaRenderer.multiplyAlpha(color, 0.6f * alpha));
        SkiaRenderer.drawRect(canvas, glowX, glowY, glowW, glowH, barColor);

        // 4. 圆形图标底 17x17：MapColor α120
        SkiaRenderer.drawRRect(canvas, x + ICON_X, yTop + ICON_Y, ICON_D, ICON_D, ICON_D / 2f,
                withAlpha(barColor, 120));

        // 5. 3D 等距方块图标（MC gui 投影：宽 12，总高 13.35，圆底内水平/垂直居中）
        if (faces != null && atlas != null) {
            float cubeW = 12f;
            float cubeH = cubeW * 1.1124f;
            drawIsoCube(canvas, atlas, faces,
                    x + ICON_X + (ICON_D - cubeW) / 2f,
                    yTop + ICON_Y + (ICON_D - cubeH) / 2f, cubeW);
        }

        // 6. 进度条槽 85x2.5：darker 0.55（Opal 同款）
        float pbX = x + BAR_X, pbY = yTop + BAR_Y;
        SkiaRenderer.drawRRect(canvas, pbX, pbY, BAR_W, 2.5f, 1.25f, darker(barColor, 0.55f));

        // 7. 进度条填充：水平渐变 darker0.4 → 原色（宽度动画）
        if (barW > 0.5f) {
            try (Paint p = new Paint()) {
                p.setAntiAlias(true);
                try (Shader shader = Shader.makeLinearGradient(
                        new Point(pbX, pbY), new Point(pbX + barW, pbY),
                        new int[]{darker(barColor, 0.4f), barColor},
                        new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                    p.setShader(shader);
                    canvas.drawRRect(RRect.makeXYWH(pbX, pbY, barW, 2.5f, 1.25f), p);
                }
            }
        }

        // 8. 文本（基线排版：行1 8px + 行2 6px，两行块垂直居中 25px 高）
        float textX = x + TEXT_X_OFF;
        float line1Baseline = yTop + 11f;
        float line2Baseline = yTop + 19.5f;
        SkiaRenderer.drawString(canvas, countText, textX, line1Baseline, titleFont, barColor);
        SkiaRenderer.drawString(canvas, unitText,
                textX + SkiaRenderer.getStringWidth(countText, titleFont),
                line1Baseline, bodyFont, SkiaRenderer.multiplyAlpha(WHITE, alpha));
        SkiaRenderer.drawString(canvas, bpsText, textX, line2Baseline, footerFont,
                SkiaRenderer.multiplyAlpha(MUTED, alpha));
    }

    // ========== 3D 等距方块（背包物品同款立体感） ==========

    /**
     * 等距立方体（MC gui 投影 rotation [30°, 225°] 精确复刻）：
     * - 顶面菱形：宽 s × 高 s/2（2:1 标准等距菱形）
     * - 侧面垂直高 = s × 0.6124（cos30°/√2 —— vanilla pitch 30° 下垂直边的屏幕投影，
     *   之前误用 s/2 导致整体压扁 10%）
     * - 总高 = 1.1124 × s（真实 MC 物品图标同款比例，宽:高 ≈ 1:1.11）
     * 光照仿 vanilla ambient：顶 1.0 / 右 0.8 / 左 0.6（ColorMatrix 缩放 RGB）。
     * 三面贴图取自 BakedQuad（顶=UP，左=WEST，右=SOUTH，y=225° 视角实际可见面）。
     */
    private void drawIsoCube(Canvas canvas, Image atlas, FaceSprites faces,
                             float left, float top, float s) {
        // 等距投影关键点
        float cx = left + s / 2f;
        float tX = cx, tY = top;                    // 顶点 T
        float rX = cx + s / 2f, rY = top + s / 4f;  // 右点 R
        float bX = cx, bY = top + s / 2f;           // 底点 B
        float lX = cx - s / 2f, lY = top + s / 4f;  // 左点 L
        float sideH = s * 0.6124f;                  // 侧面高（cos30°/√2 × s）

        int aw = atlas.getWidth(), ah = atlas.getHeight();

        // 顶面：unit square (u,v) → L + u*(T-L) + v*(B-L)（菱形 T-R-B-L）
        drawQuadFace(canvas, atlas, faces.top(), aw, ah,
                lX, lY, tX - lX, tY - lY, bX - lX, bY - lY, 1.0f);
        // 左面：L + u*(B-L) + v*(0, sideH)
        drawQuadFace(canvas, atlas, faces.left(), aw, ah,
                lX, lY, bX - lX, bY - lY, 0f, sideH, 0.6f);
        // 右面：B + u*(R-B) + v*(0, sideH)
        drawQuadFace(canvas, atlas, faces.right(), aw, ah,
                bX, bY, rX - bX, rY - bY, 0f, sideH, 0.8f);
    }

    /**
     * 仿射变换画一个面：局部 unit square (0..1)² 经 Matrix33 映射到目标平行四边形，
     * 起点为 (ox, oy)，u 方向 (ux, uy)，v 方向 (vx, vy)。
     */
    private void drawQuadFace(Canvas canvas, Image atlas, Sprite sprite,
                              int aw, int ah,
                              float ox, float oy, float ux, float uy, float vx, float vy,
                              float shade) {
        if (sprite == null) return;
        Rect src = Rect.makeXYWH(
                sprite.getMinU() * aw, sprite.getMinV() * ah,
                (sprite.getMaxU() - sprite.getMinU()) * aw,
                (sprite.getMaxV() - sprite.getMinV()) * ah);
        // x' = m11*u + m12*v + m13; y' = m21*u + m22*v + m23
        Matrix33 m = new Matrix33(new float[]{
                ux, vx, ox,
                uy, vy, oy,
                0f, 0f, 1f
        });
        try (Paint p = new Paint()) {
            p.setAntiAlias(true);
            if (shade < 0.999f) {
                p.setColorFilter(makeShade(shade));
            }
            canvas.save();
            canvas.concat(m);
            canvas.drawImageRect(atlas, src, Rect.makeXYWH(0f, 0f, 1f, 1f), SamplingMode.LINEAR, p, true);
            canvas.restore();
        }
    }

    /** ColorMatrix 光照：RGB × shade，alpha 保留 */
    private static ColorFilter makeShade(float shade) {
        return ColorFilter.makeMatrix(new ColorMatrix(new float[]{
                shade, 0f, 0f, 0f, 0f,
                0f, shade, 0f, 0f, 0f,
                0f, 0f, shade, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
        }));
    }

    /** 三面贴图（top/left/right；取不到的面 fallback particleSprite） */
    private record FaceSprites(Sprite top, Sprite left, Sprite right) {
    }

    private FaceSprites getFaceSprites(BlockItem item) {
        try {
            Block block = item.getBlock();
            BlockState state = block.getDefaultState();
            BlockStateModel model = mc.getBlockRenderManager().getModel(state);
            if (model == null) return null;
            Sprite fallback = model.particleSprite();

            // MC gui rotation y=225° 可见面：顶 UP / 屏幕左 WEST / 屏幕右 SOUTH
            Sprite top = firstQuadSprite(model, Direction.UP);
            Sprite west = firstQuadSprite(model, Direction.WEST);
            Sprite south = firstQuadSprite(model, Direction.SOUTH);
            Sprite east = firstQuadSprite(model, Direction.EAST);
            Sprite north = firstQuadSprite(model, Direction.NORTH);

            Sprite left = west != null ? west : east;
            Sprite right = south != null ? south : north;
            if (top == null) top = fallback;
            if (left == null) left = fallback;
            if (right == null) right = fallback;
            if (top == null && left == null && right == null) return null;
            return new FaceSprites(top, left, right);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Sprite firstQuadSprite(BlockStateModel model, Direction side) {
        List<BlockModelPart> parts = model.getParts(Random.create());
        for (BlockModelPart part : parts) {
            List<BakedQuad> quads = part.getQuads(side);
            if (quads != null && !quads.isEmpty()) {
                Sprite s = quads.get(0).sprite();
                if (s != null) return s;
            }
        }
        return null;
    }

    // ========== block atlas readback 桥（TargetHud 皮肤桥同模式） ==========

    /**
     * GL 贴图 → Skia Image（缓存 key = GL id，资源重载 atlas 重建时自动失效）。
     * RGBA→BGRA 交换（GL 内存序 → N32 premul），行序天然一致。
     */
    private static Image getBlockAtlasImage(Sprite sprite) {
        try {
            AbstractTexture texture = mc.getTextureManager().getTexture(sprite.getAtlasId());
            if (texture == null) return null;
            if (!(texture.getGlTextureView() instanceof GlTextureView glView)) return null;
            int glId = glView.texture().getGlId();
            if (glId == 0) return null;

            if (blockAtlasCache != null && blockAtlasGlIdCache == glId && !blockAtlasCache.isClosed()) {
                return blockAtlasCache;
            }

            int prevBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
            try {
                int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (w <= 0 || h <= 0 || w > 2048 || h > 2048) return null;

                ByteBuffer buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
                GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
                buffer.rewind();
                byte[] pixels = new byte[w * h * 4];
                buffer.get(pixels);
                for (int i = 0; i < pixels.length; i += 4) {
                    byte r = pixels[i];
                    pixels[i] = pixels[i + 2];
                    pixels[i + 2] = r;
                }
                if (blockAtlasCache != null) blockAtlasCache.close();
                blockAtlasCache = Image.makeRasterFromBytes(
                        ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                blockAtlasGlIdCache = glId;
                return blockAtlasCache;
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    // ========== 辉光（TargetHud drawDropShadow 同款） ==========

    private static void drawGlow(Canvas canvas, float x, float y, float w, float h, int color) {
        try (Paint paint = new Paint()) {
            paint.setColor(color);
            paint.setImageFilter(ImageFilter.makeBlur(BAR_GLOW_SIGMA, BAR_GLOW_SIGMA, FilterTileMode.DECAL));
            canvas.save();
            canvas.clipRect(Rect.makeXYWH(
                    x - BAR_GLOW_SPREAD, y - BAR_GLOW_SPREAD,
                    w + 2f * BAR_GLOW_SPREAD, h + 2f * BAR_GLOW_SPREAD), ClipMode.DIFFERENCE);
            canvas.drawRect(Rect.makeXYWH(
                    x - BAR_GLOW_SPREAD, y - BAR_GLOW_SPREAD,
                    w + 2f * BAR_GLOW_SPREAD, h + 2f * BAR_GLOW_SPREAD), paint);
            canvas.restore();
        }
    }

    // ========== 工具 ==========

    /** 方块主色：DefaultMapColor（太暗 → 中性灰提亮，黑底可读） */
    private static int mapColorOf(BlockItem item) {
        int rgb = item.getBlock().getDefaultMapColor().color & 0xFFFFFF;
        float luma = 0.299f * ((rgb >> 16) & 0xFF)
                + 0.587f * ((rgb >> 8) & 0xFF)
                + 0.114f * (rgb & 0xFF);
        return luma < 60f ? 0x787C87 : rgb;
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    private static int darker(int color, float factor) {
        int r = (int) (((color >> 16) & 0xFF) * factor);
        int g = (int) (((color >> 8) & 0xFF) * factor);
        int b = (int) ((color & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ========== 尺寸（实际渲染 / EditHUD 框一致） ==========

    @Override
    public float getHudWidth() {
        return Math.max(60f, 130f * getScale());
    }

    @Override
    public float getHudHeight() {
        return ISLAND_H * getScale();
    }

    // ========== EditHUD 预览 ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        // demo 数据：64 blocks / 5 bps / 当前手持方块（无则石头配色）
        Scaffold scaffold = Eastern.instance.getModuleManager().getModule(Scaffold.class);
        ItemStack handStack = scaffold != null ? scaffold.getHeldBlockStack() : ItemStack.EMPTY;
        BlockItem blockItem = handStack.getItem() instanceof BlockItem bi ? bi : null;
        int baseColor = blockItem != null ? mapColorOf(blockItem) : 0x8F8F8F;
        FaceSprites faces = blockItem != null ? getFaceSprites(blockItem) : null;
        Image atlas = faces != null ? getBlockAtlasImage(faces.top()) : null;

        Font titleFont = SkiaFontManager.getInterSemiBold(8f);
        Font bodyFont = SkiaFontManager.getInterRegular(8f);
        Font footerFont = SkiaFontManager.getInterRegular(6f);
        if (titleFont == null || bodyFont == null || footerFont == null) return false;

        float width = 130f + Math.max(
                SkiaRenderer.getStringWidth("64 ", titleFont) + SkiaRenderer.getStringWidth("blocks", bodyFont),
                SkiaRenderer.getStringWidth("5 b/s", footerFont));

        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        draw(canvas, 0f, 0f, width, faces, atlas, 0xFF000000 | (baseColor & 0xFFFFFF),
                "64 ", "blocks", "5 b/s", titleFont, bodyFont, footerFont,
                BAR_W * 0.8f, null, 0, 0, alpha);
        canvas.restore();
        return true;
    }
}
