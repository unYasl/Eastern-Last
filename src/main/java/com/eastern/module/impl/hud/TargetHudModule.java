package com.eastern.module.impl.hud;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.AttackEvent;
import com.eastern.event.impl.RenderSkiaEvent;
import com.eastern.event.impl.UpdateEvent;
import com.eastern.event.impl.WorldEvent;
import com.eastern.module.impl.combat.Aura;
import com.eastern.module.impl.render.HUD;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import com.eastern.util.animation.anime.Easing;
import com.eastern.util.misc.BezierUtil;
import com.eastern.util.misc.TimerUtil;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.BlurUtil;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ClipMode;
import io.github.humbleui.skija.FilterBlurMode;
import io.github.humbleui.skija.FilterTileMode;
import io.github.humbleui.skija.Font;
import io.github.humbleui.skija.GradientStyle;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageFilter;
import io.github.humbleui.skija.ImageInfo;
import io.github.humbleui.skija.MaskFilter;
import io.github.humbleui.skija.Paint;
import io.github.humbleui.skija.PaintMode;
import io.github.humbleui.skija.SamplingMode;
import io.github.humbleui.skija.Shader;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.types.Point;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTextureView;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4d;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * TargetHUD —— Southside 结构移植 + 用户定制渲染。
 * <p>
 * - targets map：攻击(AttackEvent)/Aura 目标(UpdateEvent) 时 updateTarget（reset 10s 计时）
 * - 超 1s 未更新 → 卡片 y 动画滑向 -50（向上滑出，scissor 从框顶裁剪）
 * - 超 10s → 不再绘制（map 保留）
 * - 卡片：左白竖条(1x25, y+2.5) blur8 辉光 + 名字(10px) + Health + 血量白填充
 * - 当前 Aura 目标：竖条白 255 + 辉光 150；否则 Bezier 颜色渐变过渡
 */
public class TargetHudModule extends HUDModule implements IMinecraft {

    // ===== 设置 =====
    /** 样式：Southside = 原有；Nitro = Nitro TargetHUD widget 移植（4 子样式） */
    public final ModeValue style = new ModeValue("Style", "Southside", "Southside", "Nitro");
    public final NumberValue radius = new NumberValue("Corner Radius", 0F, 0F, 12F, 1F, () -> style.is("Southside"));

    // ===== Nitro 设置（Nitro ui/widget/impl/TargetHUD.java 1:1）=====
    /** Nitro styles map 顺序：Modern / Basic / Rounded / Rect（默认 Modern = styles[0]） */
    public final ModeValue nitroStyle = new ModeValue("Nitro Style", "Modern",
            () -> style.is("Nitro"), "Modern", "Basic", "Rounded", "Rect");
    /** Follow Target：Nitro 与 Southside 两风格通用（W2S 投影跟随） */
    public final BoolValue followTarget = new BoolValue("Follow Target", false);
    /** Nitro shadowValue：原版定义了但 render 全部未使用（源码即如此），1:1 保留 */
    public final BoolValue nitroShadowValue = new BoolValue("Shadow", true, () -> style.is("Nitro"));

    // ===== Southside TargetHud 原版几何 =====
    private static final float HUD_W = 110f;        // 最小卡宽（getWidth）
    private static final float HUD_H = 35f;         // getHeight
    private static final float CARD_H = 30f;        // 组件卡高
    private static final float STACK_STEP = 36f;    // 多目标堆叠间距
    private static final float EXIT_Y = -50f;       // 滑出目标 y（相对框顶）
    private static final long SLIDE_OUT_MS = 1000L; // 失联滑出延迟
    private static final long REMOVE_MS = 10000L;   // 停止绘制延迟

    // 文本布局（原版 NanoVG baseline 值；extra 4px→8px 提升可读性）
    private static final float NAME_X = 30f;
    private static final float NAME_BASELINE = 11f;
    private static final float NAME_SIZE = 10f;
    private static final float EXTRA_X = 30.5f;
    private static final float EXTRA_BASELINE = 22f;
    private static final float EXTRA_SIZE = 8f;
    private static final float TEXT_RIGHT_PAD = 8f;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int BG_COLOR = 0x78000000;        // (0,0,0,120)
    private static final int HEALTH_FILL = 0x1EFFFFFF;     // (255,255,255,30)
    // Southside drawDropShadow(竖条辉光): blur 8, spread 0.01 → sigma 8/2
    private static final float BAR_GLOW_SIGMA = 4f;
    private static final float BAR_GLOW_SPREAD = 0.01f;

    // ===== Southside TargetHUD module 状态 =====
    private final Map<UUID, TargetHUDComponent> targets = new LinkedHashMap<>();

    // 皮肤贴图缓存（Identifier → readback 出的 Skia Image；WorldEvent 时统一释放）
    private final Map<Identifier, Image> skinCache = new HashMap<>();

    private final Consumer<RenderSkiaEvent> renderListener = this::onRender;
    private TargetHUDComponent demoComponent;

    public TargetHudModule() {
        super("TargetHUD", "Southside Target HUD with health, block rate and skin head.", 0.72f, 0.45f);
        // Nitro 样式：设置项完全用 Nitro 的（Follow Target / Shadow / Nitro Style），隐藏基类通用设置；
        // 例外：Nitro Modern 样式开放基类 Blur/Blur Radius（用户要求的 backdrop blur 开关与调节）
        baseSettingsVisible = () -> !style.is("Nitro") || nitroStyle.is("Modern");
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(RenderSkiaEvent.class, renderListener);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(RenderSkiaEvent.class, renderListener);
    }

    // ========== Southside TargetHUD：目标追踪（照抄） ==========

    private void updateTarget(AbstractClientPlayerEntity player) {
        if (player == null) return;
        TargetHUDComponent component = targets.get(player.getUuid());
        if (component == null) {
            targets.put(player.getUuid(), new TargetHUDComponent(player));
        } else {
            component.entity = player;
        }
        targets.get(player.getUuid()).updateTimer.reset();
    }

    @EventTarget
    public void onAttack(AttackEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayerEntity player) {
            updateTarget(player);
        }
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        Aura aura = instance.getModuleManager().getModule(Aura.class);
        if (aura == null || aura.getTargets() == null) return;
        for (LivingEntity entity : aura.getTargets()) {
            if (entity instanceof AbstractClientPlayerEntity player) {
                updateTarget(player);
            }
        }
    }

    @EventTarget
    public void onWorld(WorldEvent event) {
        targets.clear();
        nitroTarget = null;
        nitroPrevTarget = null;
        nitroRipples.clear();
        for (Image image : skinCache.values()) {
            try {
                if (image != null && !image.isClosed()) image.close();
            } catch (Throwable ignored) {
            }
        }
        skinCache.clear();
    }

    // ========== 尺寸（动态宽度：长名字不溢出） ==========

    /** 卡宽 = max(110, 30 + max(名字宽, extra宽) + 8) */
    private float computeCardWidth(String name, String extra) {
        float nameW = mixedWidth(name, NAME_SIZE);
        Font extraFont = SkiaFontManager.getInterRegular(EXTRA_SIZE);
        float extraW = extraFont != null ? SkiaRenderer.getStringWidth(extra, extraFont) : 0f;
        return Math.max(HUD_W, NAME_X + Math.max(nameW, extraW) + TEXT_RIGHT_PAD);
    }

    @Override
    public float getHudWidth() {
        if (style.is("Nitro")) {
            return Math.max(60f, nitroWidth() * getScale());
        }
        // EditHUD 框：用自己名字（demo）估宽；无 player 时用基准宽
        String name = mc.player != null ? mc.player.getDisplayName().getString() : "Player";
        return computeCardWidth(name, "Health: 20.0") * getScale();
    }

    @Override
    public float getHudHeight() {
        if (style.is("Nitro")) {
            return nitroHeight() * getScale();
        }
        return HUD_H * getScale();
    }

    // ========== 渲染 ==========

    private void onRender(RenderSkiaEvent event) {
        MinecraftClient client = event.client();
        if (client == null || client.getWindow() == null || client.player == null || client.world == null) return;

        // EditHUD：只预热 demo 皮肤缓存（RenderSkiaEvent 先于 HUDDesignerScreen 渲染，
        // GL readback 必须在 Skia render 回调之外），卡片由 renderDesignerPreview 绘制
        if (client.currentScreen instanceof com.eastern.ui.hud.HUDDesignerScreen) {
            getSkinImage(client.player);
            return;
        }

        // Nitro 样式：独立渲染管线（Nitro TargetHUD widget 1:1）
        if (style.is("Nitro")) {
            renderNitro(client);
            return;
        }

        if (targets.isEmpty()) return;
        if (client.currentScreen != null) {
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float originX = getX(client.getWindow().getScaledWidth());
        float originY = getY(client.getWindow().getScaledHeight());

        Aura aura = instance.getModuleManager().getModule(Aura.class);
        LivingEntity auraTarget = aura != null ? aura.getTarget() : null;

        // Follow Target（与 Nitro 同语义：Aura 当前目标 W2S 投影跟随，卡片右缘贴框右+5、垂直居中；失败回锚点）
        // Southside 的 getY = 卡片底部 y → 底 = 投影中心 + HUD_H/2
        if (followTarget.getValue() && auraTarget != null && auraTarget != client.player) {
            Vector4d pos = nitroW2S(auraTarget);
            if (pos != null) {
                originX = (float) (pos.z + 5);
                originY = (float) (pos.y + (pos.w - pos.y) / 2f + HUD_H / 2f);
            }
        }

        // 布局 + 皮肤 readback（GL 操作必须在 Skia render 回调之外）。
        // yAnim 统一在设计空间（canvas.scale(hudScale) 之后画，数值不乘 hudScale）
        float targetY = 0;
        List<TargetHUDComponent> visible = new ArrayList<>();
        Map<TargetHUDComponent, Image> skins = new HashMap<>();
        for (TargetHUDComponent component : new ArrayList<>(targets.values())) {
            if (component.updateTimer.hasTimeElapsed(REMOVE_MS)) {
                continue; // Southside：超 10s 从显示列表移除（map 保留，照抄）
            }
            if (component.updateTimer.hasTimeElapsed(SLIDE_OUT_MS)) {
                component.y.update(EXIT_Y);
            } else {
                component.y.update(targetY);
                targetY += STACK_STEP;
            }
            if (component.entity == null || component.entity.isRemoved()) continue;
            visible.add(component);
            skins.put(component, getSkinImage(component.entity));
        }

        // 背景 backdrop blur 快照（一次捕获，多卡共享；Skia 回调外做 GL）
        Surface surface = SkiaRenderer.getSurface();
        boolean wantBlur = isBlurEnabled() && surface != null && !visible.isEmpty();
        Image backdrop = wantBlur
                ? BlurUtil.captureBackbuffer(surface.getWidth(), surface.getHeight()) : null;

        final float fOriginX = originX, fOriginY = originY;
        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(fOriginX, fOriginY);
            canvas.scale(hudScale, hudScale);
            // Southside scissor(x - 5, y, 屏宽, 屏高)：从框顶向下裁剪（向上滑出即被裁）
            canvas.clipRect(Rect.makeXYWH(-5f, -HUD_H, 4096f, 4096f), ClipMode.INTERSECT);
            for (TargetHUDComponent component : visible) {
                component.draw(canvas, -HUD_H + component.y.get(),
                        auraTarget == component.entity, skins.get(component),
                        backdrop, surface != null ? surface.getWidth() : 0,
                        surface != null ? surface.getHeight() : 0,
                        windowScale * hudScale);
            }
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    // ========== Nitro TargetHUD（ui/widget/impl/TargetHUD.java 1:1）==========

    /** Nitro AbstractTargetHUD 三动画（openAnim/healthAnim/healthAnim2）按样式实例化 */
    private static final class NitroStyleAnims {
        final Animation open = new Animation(Easings.BACK_OUT, 300);
        final Animation health = new Animation(Easings.CUBIC_BOTH, 160);
        final Animation health2 = new Animation(Easings.LINEAR, 50);
        NitroStyleAnims() {
            open.setValue(0f);
            health.setValue(1f);
            health2.setValue(1f);
        }
    }

    /** hogoshi animate(v, 秒, easing) → Eastern Animation（setDuration/setEasing 后 animate） */
    private static void nitroAnimate(Animation a, float target, float seconds, Easing easing) {
        a.setDuration((long) (seconds * 1000f));
        a.setEasing(easing);
        a.animate(target);
    }

    /** Modern 涟漪（RippleOverlay.Ripple 1:1：opacity 0.22/speed CUBIC_OUT、expand 1.26/speed QUART_OUT，speed=0.62） */
    private static final class NitroRipple {
        final float x, y;
        final Animation opacity = new Animation(Easings.CUBIC_OUT, 355);   // 0.22/0.62 s
        final Animation expand = new Animation(Easings.QUART_OUT, 2032);   // 1.26/0.62 s
        boolean fading;
        NitroRipple(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private final java.util.Map<String, NitroStyleAnims> nitroAnimsMap = new java.util.HashMap<>();
    private final java.util.List<NitroRipple> nitroRipples = new ArrayList<>();
    private LivingEntity nitroTarget;
    private boolean nitroShowing;
    /** Rect 状态（prevTarget/prevHealth/deltaHealth） */
    private LivingEntity nitroPrevTarget;
    private float nitroPrevHealth, nitroDeltaHealth;
    /** 物品贴图 atlas readback 缓存（ScaffoldCounterModule 同模式） */
    private static Image itemAtlasCache;
    private static int itemAtlasGlIdCache;

    private NitroStyleAnims nitroAnims() {
        return nitroAnimsMap.computeIfAbsent(nitroStyle.getValue(), k -> new NitroStyleAnims());
    }

    /** Nitro 主题色 A/B（HUD.BEGIN/END_COLOR 语义 = Eastern HUD mainColor/secondColor） */
    private static int nitroBegin() {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getMainColor().getValue().getRGB() : 0xFF1FA2FF;
    }

    private static int nitroEnd() {
        HUD hud = instance.getModuleManager().getModule(HUD.class);
        return hud != null ? hud.getSecondColor().getValue().getRGB() : 0xFFA6FFCB;
    }

    /** Nitro ColorUtil.fadeBetween(BEGIN, END, offset)：((now+offset)%4000)/2000 折返渐变进度 */
    private static float nitroFadeProgress(long offset) {
        double p = ((System.currentTimeMillis() + offset) % 4000L) / 2000.0;
        if (p > 1) p = 1 - p % 1;
        return (float) p;
    }

    private static int nitroLerpColor(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((from >> 16 & 0xFF) * (1 - t)) + ((to >> 16 & 0xFF) * t));
        int g = (int) (((from >> 8 & 0xFF) * (1 - t)) + ((to >> 8 & 0xFF) * t));
        int b = (int) (((from & 0xFF) * (1 - t)) + ((to & 0xFF) * t));
        int a = (int) (((from >> 24 & 0xFF) * (1 - t)) + ((to >> 24 & 0xFF) * t));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Nitro ColorUtil.getHealthColor：三段色 (108,0,0)/(255,51,0)/GREEN.brighter() 混合 */
    private static java.awt.Color nitroHealthColor(float health, float maxHealth) {
        float progress = maxHealth > 0 ? Math.max(0f, Math.min(1f, health / maxHealth)) : 0f;
        java.awt.Color c;
        if (progress < 0.5f) {
            float t = progress / 0.5f;
            c = new java.awt.Color((int) (108 + (255 - 108) * t), (int) (0 + 51 * t), 0);
        } else {
            float t = (progress - 0.5f) / 0.5f;
            c = new java.awt.Color(255, (int) (51 + (255 - 51) * t), (int) (0 + 255 * t));
        }
        return c.brighter();
    }

    /** Nitro InventoryUtil：目标护甲分 < 我的护甲分 → 我的更好（分 = 护甲值 + 保护EPF×4%） */
    private static float nitroArmorScore(LivingEntity player) {
        float score = 0f;
        try {
            score = (float) player.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.ARMOR);
        } catch (Throwable ignored) {
        }
        int prot = 0;
        for (net.minecraft.entity.EquipmentSlot slot : new net.minecraft.entity.EquipmentSlot[]{
                net.minecraft.entity.EquipmentSlot.HEAD, net.minecraft.entity.EquipmentSlot.CHEST,
                net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET}) {
            ItemStack stack = player.getEquippedStack(slot);
            if (stack == null || stack.isEmpty()) continue;
            try {
                net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack).getEnchantmentEntries()
                        .forEach(e -> e.getKey().getKey().ifPresent(k -> {
                            if (k.equals(net.minecraft.enchantment.Enchantments.PROTECTION)) {
                                // prot 累加通过数组绕过 lambda effectively-final
                            }
                        }));
            } catch (Throwable ignored) {
            }
            // 单独统计保护等级（lambda 无法累加，改为显式遍历）
            try {
                final int[] p = {0};
                net.minecraft.enchantment.EnchantmentHelper.getEnchantments(stack).getEnchantmentEntries()
                        .forEach(e -> e.getKey().getKey().ifPresent(k -> {
                            if (k.equals(net.minecraft.enchantment.Enchantments.PROTECTION)) p[0] = e.getIntValue();
                        }));
                prot += p[0];
            } catch (Throwable ignored) {
            }
        }
        score += Math.min(20, prot) * 0.04f * 20f;   // EPF cap 20 → 80% 减免量级（近似 getDamageReduction）
        return score;
    }

    private boolean nitroIsArmorBetter(LivingEntity target) {
        return nitroArmorScore(target) < nitroArmorScore(mc.player);
    }

    // ========== Nitro 目标追踪（widget.render 状态机 1:1）==========

    private void nitroTrack(MinecraftClient client) {
        Animation open = nitroAnims().open;
        Aura aura = instance.getModuleManager().getModule(Aura.class);
        LivingEntity auraTarget = aura != null ? aura.getTarget() : null;

        if (client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen) {
            // Nitro：聊天界面 = 自我预览
            this.nitroTarget = client.player;
            this.nitroShowing = true;
            nitroAnimate(open, 1f, 0.3f, Easings.BACK_OUT);
        } else {
            if (aura == null || !aura.isEnabled()) {
                this.nitroShowing = false;
                nitroAnimate(open, 0f, 0.16f, Easings.QUAD_OUT);
            }
            if (this.nitroTarget == null && auraTarget != null) {
                this.nitroTarget = auraTarget;
                this.nitroShowing = true;
                nitroAnimate(open, 1f, 0.3f, Easings.BACK_OUT);
            } else if (auraTarget == null || aura.getTargets() == null || aura.getTargets().isEmpty()) {
                this.nitroShowing = false;
                nitroAnimate(open, 0f, 0.16f, Easings.QUAD_OUT);
            } else if (this.nitroTarget != auraTarget) {
                this.nitroTarget = auraTarget;
                open.setValue(0f);
                nitroAnimate(open, 1f, 0.3f, Easings.BACK_OUT);
            }
            if (!this.nitroShowing && !open.isRunning()) {
                this.nitroTarget = null;
            }
        }
    }

    // ========== Nitro 渲染入口 ==========

    private void renderNitro(MinecraftClient client) {
        if (client.currentScreen != null) {
            // 与 Southside 同款界面限制（ChatScreen 放行 = Nitro 自预览分支）
            if (!(client.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.clickgui.ClickGuiScreen)
                    && !(client.currentScreen instanceof com.eastern.ui.oneconfig.OneConfigStyleGuiScreen)) return;
        }

        nitroTrack(client);

        if (!(nitroTarget instanceof AbstractClientPlayerEntity player)) return;

        NitroStyleAnims anims = nitroAnims();
        float output = anims.open.getValue();
        if (output <= 0.001f && !anims.open.isRunning()) return;

        float windowScale = (float) client.getWindow().getScaleFactor();
        float hudScale = getScale();
        float cardH = nitroHeight();

        // Follow Target（Nitro: W2S 投影跟随，pos.z+5 / 垂直居中；失败回锚点）
        float posX = getX(client.getWindow().getScaledWidth());
        float posYTop = getY(client.getWindow().getScaledHeight()) - cardH;
        if (followTarget.getValue() && nitroTarget != mc.player) {
            Vector4d pos = nitroW2S(nitroTarget);
            if (pos != null) {
                posX = (float) (pos.z + 5);
                posYTop = (float) (pos.y + (pos.w - pos.y) / 2f - cardH / 2f);
            }
        }

        // GL readback 必须在 Skia 回调之外：皮肤 + Rect 物品 atlas
        Image skin = getSkinImage(player);
        Image itemAtlas = null;
        int atlasW = 0, atlasH = 0;
        if (nitroStyle.is("Rect")) {
            Sprite probe = nitroFirstItemSprite(player);
            if (probe != null) {
                Image atlas = getItemAtlasImage(probe);
                if (atlas != null) {
                    itemAtlas = atlas;
                    atlasW = (int) atlas.getWidth();
                    atlasH = (int) atlas.getHeight();
                }
            }
        }

        final Image fAtlas = itemAtlas;
        final int fAw = atlasW, fAh = atlasH;
        final float fOutput = output;
        final float fPosX = posX, fPosYTop = posYTop;

        // Nitro Modern backdrop blur（用户扩展：基类 Blur 开关 + Blur Radius 调节；
        // capture 必须在 Skia 回调之外）
        Surface nitroSurface = SkiaRenderer.getSurface();
        Image backdrop = (nitroStyle.is("Modern") && isBlurEnabled() && nitroSurface != null)
                ? BlurUtil.captureBackbuffer(nitroSurface.getWidth(), nitroSurface.getHeight()) : null;
        final int fbW = nitroSurface != null ? nitroSurface.getWidth() : 0;
        final int fbH = nitroSurface != null ? nitroSurface.getHeight() : 0;
        final Image fBackdrop = backdrop;

        SkiaRenderer.render(canvas -> {
            canvas.save();
            canvas.scale(windowScale, windowScale);
            canvas.translate(fPosX, fPosYTop);
            canvas.scale(hudScale, hudScale);
            // Nitro (x, y) = 卡片左上角 → 局部 (0, 0)
            switch (nitroStyle.getValue()) {
                case "Basic" -> drawNitroBasic(canvas, player, fOutput, anims);
                case "Rounded" -> drawNitroRounded(canvas, player, skin, fOutput, anims);
                case "Rect" -> drawNitroRect(canvas, player, skin, fAtlas, fAw, fAh, fOutput, anims);
                default -> drawNitroModern(canvas, player, skin, fOutput, anims, fBackdrop, fbW, fbH);
            }
            canvas.restore();
        });

        if (backdrop != null) backdrop.close();
    }

    // ========== Nitro Modern（ModernTargetHUD 1:1）==========

    private void drawNitroModern(Canvas canvas, AbstractClientPlayerEntity player, Image skin,
                                 float output, NitroStyleAnims anims, Image backdrop, int fbW, int fbH) {
        Font font = SkiaFontManager.getFont("nitro-misans", 16f * 0.5f);   // FontSet.MISANS 16
        if (font == null) return;

        String name = player.getName().getString();
        float hp = Math.min(player.getHealth(), player.getMaxHealth());
        float width = Math.max(140f, SkiaRenderer.getStringWidth(
                name + " " + round(hp, 0) + "HP", font) + 50f);
        float height = 40f;

        canvas.save();
        // Nitro startScale(x + w/2, y + h/2, output)
        canvas.translate(width / 2f * (1f - output), height / 2f * (1f - output));
        canvas.scale(output, output);

        // 涟漪（hurtTime==4 生成 ≤3 个；非受击时 opacity≈1 标记 fading）
        if (player.hurtTime == 4) {
            if (nitroRipples.size() < 3) nitroRipples.add(new NitroRipple(6f, 20f));
        } else {
            for (NitroRipple r : nitroRipples) {
                if (Math.abs(r.opacity.getValue() - 1f) < 0.01f && !r.fading) r.fading = true;
            }
        }
        if (!nitroRipples.isEmpty()) {
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, 0f, 0f, width, height, 8f, ClipMode.INTERSECT);
            nitroRipples.removeIf(r -> r.fading && r.opacity.getValue() <= 0.001f);
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                paint.setColor(new java.awt.Color(253, 81, 81).getRGB());   // Nitro 红色涟漪
                for (NitroRipple r : nitroRipples) {
                    r.opacity.animate(r.fading ? 0f : 1f);
                    r.expand.animate(1f);
                    float percent = r.opacity.getValue();
                    float radius = Math.max(width, height) * 2f * r.expand.getValue();
                    paint.setAlphaf(percent * 0.22f * output);
                    canvas.drawCircle(r.x, r.y, radius, paint);
                }
            }
            canvas.restore();
        }

        // backdrop blur（用户扩展：基类 Blur 开关 + Blur Radius；画在 squircle 背景之下，clip 同款圆角）
        if (backdrop != null && fbW > 0 && fbH > 0 && output > 0.06f) {
            canvas.save();
            SkiaRenderer.clipSquircle(canvas, 0f, 0f, width, height, 8f, ClipMode.INTERSECT);
            BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), output);
            canvas.restore();
        }

        // squircle 背景 r8 BG_COLOR ×output
        SkiaRenderer.drawSquircle(canvas, 0f, 0f, width, height, 8f,
                SkiaRenderer.multiplyAlpha(0x78000000, output));

        // 头 28×28 r7 at (6, h/2-14) ×output
        drawNitroRoundedHead(canvas, skin, 6f, height / 2f - 14f, 28f, 7f, output);

        // 文字：name + " X HP" at (5+28+6, headY+2) 白（cap-top → baseline）
        float capH = font.getMetrics().getCapHeight();
        float textCapTop = height / 2f - 14f + 2f;
        SkiaRenderer.drawString(canvas, name + " " + round(hp, 0) + "HP", 39f,
                textCapTop + capH, font, SkiaRenderer.multiplyAlpha(0xFFFFFFFF, output));

        // 血条（CUBIC_BOTH 0.16）
        nitroAnimate(anims.health, hp / Math.max(1f, player.getMaxHealth()), 0.16f, Easings.CUBIC_BOTH);
        float hpPct = anims.health.getValue();
        float barX = 6f + 28f + 6f;
        float barW = width - 5f - 28f - 14f;
        SkiaRenderer.drawRRect(canvas, barX, 23f, barW, 7f, 3f, ((int) (150f * output)) << 24);
        if (hpPct > 0.002f) {
            drawNitroHGradientRRect(canvas, barX, 23f, barW * hpPct, 7f, 3f,
                    nitroBegin(), nitroEnd(), output);
        }

        canvas.restore();
    }

    // ========== Nitro Basic（MinecraftTargetHUD 1:1）==========

    private void drawNitroBasic(Canvas canvas, AbstractClientPlayerEntity player,
                                float output, NitroStyleAnims anims) {
        Font font = SkiaFontManager.getFont("nitro-minecraft", 9f);   // MC 字体 ≈9px
        if (font == null) return;

        // Nitro gating：target != mc.player && KillAura targets 空 → 不画
        if (player != mc.player) {
            Aura aura = instance.getModuleManager().getModule(Aura.class);
            if (aura == null || aura.getTargets() == null || aura.getTargets().isEmpty()) return;
        }

        String name = player.getName().getString();
        float hp = Math.min(player.getHealth(), player.getMaxHealth());
        float maxHp = Math.max(1f, player.getMaxHealth());
        float width = Math.max(130f, SkiaRenderer.getStringWidth(name, font) + 100f);
        float height = 44f;

        // 背景 (32,32,32,200)
        SkiaRenderer.drawRect(canvas, 0f, 0f, width, height, 0xC8202020);

        // 三行文字（drawTextWithShadow：MC 1px 阴影 1/4 亮度）
        float capH = font.getMetrics().getCapHeight();
        String hpLine = "HP: " + round(hp, 0) + ", Hurt: " + player.hurtTime;
        String armorText = nitroIsArmorBetter(player) ? "Your armor is better." : "Your armor is worse.";
        drawNitroMcText(canvas, name, 4f, 4f, font, capH, output);
        drawNitroMcText(canvas, hpLine, 4f, 14f, font, capH, output);
        drawNitroMcText(canvas, armorText, 4f, 24f, font, capH, output);

        // 双血条（px 目标，LINEAR 0.3 慢拖尾 / 0.05 快）
        float widthHealth = hp / maxHp * (width - 4f);
        nitroAnimate(anims.health, widthHealth, 0.3f, Easings.LINEAR);
        nitroAnimate(anims.health2, widthHealth, 0.05f, Easings.LINEAR);
        float barY = 18f + 9f + 9f;   // Nitro: y + 18 + mcTextHeight + 9
        java.awt.Color hc = nitroHealthColor(hp, maxHp);
        SkiaRenderer.drawRect(canvas, 4f, barY, anims.health.getValue(), 3f,
                SkiaRenderer.multiplyAlpha(hc.darker().darker().getRGB(), output));
        SkiaRenderer.drawRect(canvas, 4f, barY, anims.health2.getValue(), 3f,
                SkiaRenderer.multiplyAlpha(hc.getRGB(), output));
    }

    /** MC 风格文字：1px 偏移 1/4 亮度阴影 + 白本体 */
    private static void drawNitroMcText(Canvas canvas, String text, float x, float capTop,
                                        Font font, float capH, float alpha) {
        int main = SkiaRenderer.multiplyAlpha(0xFFFFFFFF, alpha);
        int shadow = SkiaRenderer.multiplyAlpha(0xFF3F3F3F, alpha);
        SkiaRenderer.drawString(canvas, text, x + 1f, capTop + capH + 1f, font, shadow);
        SkiaRenderer.drawString(canvas, text, x, capTop + capH, font, main);
    }

    // ========== Nitro Rounded（RoundedTargetHUD 1:1）==========

    private void drawNitroRounded(Canvas canvas, AbstractClientPlayerEntity player, Image skin,
                                  float percent, NitroStyleAnims anims) {
        Font font = SkiaFontManager.getFont("nitro-misans", 20f * 0.5f);   // FontSet.MISANS 20
        if (font == null) return;

        String name = player.getName().getString();
        float hp = Math.min(player.getHealth(), player.getMaxHealth());
        float width = Math.max(SkiaRenderer.getStringWidth(name, font) + 40f + 56f, 155f);
        float height = 42f;

        canvas.save();
        // Nitro startScale(x + w/2, y + 40/2 = y+20, percent)
        canvas.translate(width / 2f * (1f - percent), 20f * (1f - percent));
        canvas.scale(percent, percent);

        // 1. 描边：rrect r8 stroke 1.5 垂直渐变 BEGIN→END
        try (Paint op = new Paint()) {
            op.setAntiAlias(true);
            op.setMode(PaintMode.STROKE);
            op.setStrokeWidth(1.5f);
            try (Shader sh = Shader.makeLinearGradient(new Point(0f, 0f), new Point(0f, height),
                    new int[]{nitroBegin(), nitroEnd()}, new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                op.setShader(sh);
                canvas.drawRRect(RRect.makeXYWH(0f, 0f, width, height, 8f), op);
            }
        }

        // 2. 渐变底 + OUTER blur 7 辉光（一次绘制，Nitro 原色不乘 percent）
        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            try (Shader sh = Shader.makeLinearGradient(new Point(0f, 0f), new Point(0f, height),
                    new int[]{nitroBegin(), nitroEnd()}, new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                paint.setShader(sh);
                paint.setMaskFilter(MaskFilter.makeBlur(FilterBlurMode.OUTER, 7f, false));
                canvas.drawRRect(RRect.makeXYWH(0f, 0f, width, height, 8f), paint);
            }
        }

        // 3. 名字 drawStringWithFade（逐字符主题流动色）at (40+6, h/2 - capH - 1)
        float capH = font.getMetrics().getCapHeight();
        float nameCapTop = height / 2f - capH - 1f;
        drawNitroFadeText(canvas, name, 46f, nameCapTop + capH, font);

        // 4. HP 数字右对齐 (w-10)，色 = fadeBetween(BEGIN,END,400).brighter ×percent
        String hpStr = String.valueOf(Math.round(hp));
        float hpW = SkiaRenderer.getStringWidth(hpStr, font);
        int fadeC = nitroLerpColor(nitroBegin(), nitroEnd(), nitroFadeProgress(400L));
        java.awt.Color brighter = new java.awt.Color(fadeC).brighter();
        SkiaRenderer.drawString(canvas, hpStr, width - 10f - hpW, nameCapTop + capH, font,
                SkiaRenderer.multiplyAlpha(brighter.getRGB(), percent));

        // 5. 血条（QUAD_OUT 0.1）：槽 r2 黑40×percent / 渐变填充 r3
        nitroAnimate(anims.health, hp / Math.max(1f, player.getMaxHealth()), 0.1f, Easings.QUAD_OUT);
        float hpPct = anims.health.getValue();
        float barW = width - 40f - 16f;
        SkiaRenderer.drawRRect(canvas, 47f, height / 2f + 6.5f, barW, 6.5f, 2f,
                ((int) (40f * percent)) << 24);
        if (hpPct > 0.002f) {
            drawNitroHGradientRRect(canvas, 47f, height / 2f + 6.5f, barW * hpPct, 6.5f, 3f,
                    nitroBegin(), nitroEnd(), percent);
        }

        // 6. 头 32×32 r6 at (5, 5.5) ×percent
        drawNitroRoundedHead(canvas, skin, 5f, 5.5f, 32f, 6f, percent);

        canvas.restore();
    }

    // ========== Nitro Rect（RectTargetHUD 1:1）==========

    /** Rect 布局（总宽/高/血条宽/Δ血量文本/物品列表） */
    private record NitroRectLayout(float width, float height, float hpBarWidth,
                                   String deltaStr, float deltaW, java.util.List<ItemStack> items) {}

    private NitroRectLayout nitroRectLayout(AbstractClientPlayerEntity player) {
        Font nameFont = SkiaFontManager.getFont("nitro-misans", 18f * 0.5f);      // MISANS 18
        Font deltaFont = SkiaFontManager.getFont("nitro-nunito", 18f * 0.5f);    // NUNITO_SANS 18
        if (nameFont == null || deltaFont == null) return null;

        // Δ血量追踪（Nitro prevTarget/prevHealth/deltaHealth）
        if (nitroPrevTarget != player) {
            nitroDeltaHealth = 0f;
            nitroPrevHealth = player.getHealth();
            nitroPrevTarget = player;
        }
        if (nitroPrevHealth != player.getHealth()) {
            nitroDeltaHealth = player.getHealth() - nitroPrevHealth;
            nitroPrevHealth = player.getHealth();
        }

        float headSize = 28f;
        float hpBarWidth = 130f;
        float hpBarHeight = 4f;
        int gap = 4;
        int itemGap = 8;

        String targetName = player.getName().getString();
        String deltaStr = (nitroDeltaHealth == 0f ? "" : (nitroDeltaHealth > 0 ? "+" : ""))
                + String.format("%.2f", nitroDeltaHealth);
        float nameWidth = SkiaRenderer.getStringWidth(targetName, nameFont);
        float deltaW = deltaFont != null ? SkiaRenderer.getStringWidth(deltaStr, deltaFont) : 0f;

        // 物品（Nitro 顺序：副手 → 护甲倒序（头→脚）→ 主手；1.21.11 armor 字段已移除 → getEquippedStack）
        java.util.List<ItemStack> items = new ArrayList<>();
        ItemStack off = player.getOffHandStack();
        if (off != null && !off.isEmpty()) items.add(off);
        for (net.minecraft.entity.EquipmentSlot slot : new net.minecraft.entity.EquipmentSlot[]{
                net.minecraft.entity.EquipmentSlot.HEAD, net.minecraft.entity.EquipmentSlot.CHEST,
                net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET}) {
            ItemStack s = player.getEquippedStack(slot);
            if (s != null && !s.isEmpty()) items.add(s);
        }
        ItemStack main = player.getMainHandStack();
        if (main != null && !main.isEmpty()) items.add(main);

        int itemWidth = items.size() * 12;
        int gapWidth = Math.max(0, items.size() - 1) * itemGap;

        float totalWidth = gap + Math.max(headSize + gap + Math.max(nameWidth, itemWidth + gapWidth + 35f), hpBarWidth)
                + gap + deltaW + gap;
        float height = gap + headSize + gap + hpBarHeight + gap;
        hpBarWidth = Math.max(hpBarWidth, totalWidth - gap * 2f);

        return new NitroRectLayout(totalWidth, height, hpBarWidth, deltaStr, deltaW, items);
    }

    private void drawNitroRect(Canvas canvas, AbstractClientPlayerEntity player, Image skin,
                               Image itemAtlas, int atlasW, int atlasH,
                               float output, NitroStyleAnims anims) {
        NitroRectLayout l = nitroRectLayout(player);
        if (l == null) return;

        // 双血条动画（QUART_OUT 0.16 快 / QUINT_OUT 1.2 慢缓冲）
        float hpPercent = Math.max(0f, Math.min(1f, player.getHealth() / Math.max(1f, player.getMaxHealth())));
        nitroAnimate(anims.health, hpPercent, 0.16f, Easings.QUART_OUT);
        nitroAnimate(anims.health2, hpPercent, 1.2f, Easings.QUINT_OUT);

        float width = l.width();
        float height = l.height();

        // 背景 黑130×output（Nitro 原版未启用 scale，无缩放）
        SkiaRenderer.drawRect(canvas, 0f, 0f, width, height, ((int) (130f * output)) << 24);

        // 头 方形 28 at (4,4)（drawImage UV 8,8 ×output，无圆角）
        if (skin != null && !skin.isClosed()) {
            float uw = 8f * skin.getWidth() / 64f;
            Rect src = Rect.makeXYWH(uw, uw, uw, uw);
            try (Paint p = new Paint()) {
                p.setAntiAlias(true);
                p.setAlphaf(output);
                canvas.drawImageRect(skin, src, Rect.makeXYWH(4f, 4f, 28f, 28f), SamplingMode.DEFAULT, p, true);
            }
        }

        // 名字 at (4+28+4, y+5) 白×output（cap-top：y+gap+head/2 - capH - 4）
        Font nameFont = SkiaFontManager.getFont("nitro-misans", 18f * 0.5f);
        if (nameFont != null) {
            float capH = nameFont.getMetrics().getCapHeight();
            SkiaRenderer.drawString(canvas, player.getName().getString(), 36f,
                    4f + 14f - capH - 4f + capH, nameFont,
                    SkiaRenderer.multiplyAlpha(0xFFFFFFFF, output));
        }

        // 物品（output>=0.2；16×16，步进 10+8；附耐久条替代 drawItemInSlot）
        if (output >= 0.2f) {
            float itemX = 36f;
            for (ItemStack stack : l.items()) {
                drawNitroItem(canvas, stack, itemAtlas, atlasW, atlasH, itemX, 17f, output);
                itemX += 10f + 8f;
            }

            // Δ血量 右下白×output
            Font deltaFont = SkiaFontManager.getFont("nitro-nunito", 18f * 0.5f);
            if (deltaFont != null && !l.deltaStr().isEmpty()) {
                float dCapH = deltaFont.getMetrics().getCapHeight();
                SkiaRenderer.drawString(canvas, l.deltaStr(), width - 4f - l.deltaW(),
                        height - 4f - 4f - 4f - dCapH + dCapH, deltaFont,
                        SkiaRenderer.multiplyAlpha(0xFFFFFFFF, output));
            }

            // 双血条（时间流动渐变 fadeBetween(0L)→fadeBetween(2000L)，横向）
            float barY = height - 4f - 4f;
            float barCenterY = barY + 2f;
            SkiaRenderer.drawRect(canvas, 4f, barY, l.hpBarWidth(), 4f, 0x78000000);   // BG_COLOR

            int darkA = nitroLerpColor(darkerColor(nitroBegin(), 0.25f), darkerColor(nitroEnd(), 0.5f), nitroFadeProgress(0L));
            int darkB = nitroLerpColor(darkerColor(nitroBegin(), 0.25f), darkerColor(nitroEnd(), 0.5f), nitroFadeProgress(2000L));
            drawNitroHGradientRect(canvas, 4f, barY, l.hpBarWidth() * anims.health2.getValue(), 4f,
                    darkA, darkB, output);

            int mainA = nitroLerpColor(nitroBegin(), nitroEnd(), nitroFadeProgress(0L));
            int mainB = nitroLerpColor(nitroBegin(), nitroEnd(), nitroFadeProgress(2000L));
            drawNitroHGradientRect(canvas, 4f, barY, l.hpBarWidth() * anims.health.getValue(), 4f,
                    mainA, mainB, output);
        }
    }

    /** Rect 物品：atlas sprite → 16×16（×output；耐久条替代 drawItemInSlot） */
    private void drawNitroItem(Canvas canvas, ItemStack stack, Image atlas, int atlasW, int atlasH,
                               float x, float y, float alpha) {
        if (atlas == null || atlas.isClosed() || stack == null || stack.isEmpty()) return;
        Sprite sprite = nitroItemSprite(stack);
        if (sprite == null) return;
        try {
            Rect src = Rect.makeXYWH(
                    sprite.getMinU() * atlasW, sprite.getMinV() * atlasH,
                    (sprite.getMaxU() - sprite.getMinU()) * atlasW,
                    (sprite.getMaxV() - sprite.getMinV()) * atlasH);
            try (Paint p = new Paint()) {
                p.setAntiAlias(true);
                p.setAlphaf(alpha);
                canvas.drawImageRect(atlas, src, Rect.makeXYWH(x, y, 16f, 16f), SamplingMode.LINEAR, p, true);
            }
            // 耐久条（MC drawItemInSlot 语义：底部 2px，色相随损耗红→绿）
            if (stack.isDamageable()) {
                float dur = 1f - (float) stack.getDamage() / stack.getMaxDamage();
                java.awt.Color c = java.awt.Color.getHSBColor(dur / 3f, 1f, 1f);
                SkiaRenderer.drawRect(canvas, x, y + 14f, 16f, 2f, 0xFF000000);
                SkiaRenderer.drawRect(canvas, x, y + 14f, 16f * dur, 2f,
                        SkiaRenderer.multiplyAlpha(c.getRGB(), alpha));
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 1.21.11 物品 sprite（BakedModel 已移除，新架构）：
     * ItemModelManager.updateForNonLivingEntity(GUI) → ItemRenderState.getParticleSprite
     */
    private Sprite nitroItemSprite(ItemStack stack) {
        try {
            ItemRenderState state = new ItemRenderState();
            mc.getItemModelManager().updateForNonLivingEntity(
                    state, stack, net.minecraft.item.ItemDisplayContext.GUI, null);
            return state.getParticleSprite(net.minecraft.util.math.random.Random.create());
        } catch (Throwable t) {
            return null;
        }
    }

    /** Rect 物品 atlas 探针（首个物品的 sprite，用于 atlas readback 预热） */
    private Sprite nitroFirstItemSprite(AbstractClientPlayerEntity player) {
        NitroRectLayout l = nitroRectLayout(player);
        if (l == null || l.items().isEmpty()) return null;
        return nitroItemSprite(l.items().get(0));
    }

    /** 物品 atlas GL 贴图 → Skia Image（ScaffoldCounterModule getBlockAtlasImage 同模式） */
    private static Image getItemAtlasImage(Sprite sprite) {
        try {
            AbstractTexture texture = mc.getTextureManager().getTexture(sprite.getAtlasId());
            if (texture == null) return null;
            if (!(texture.getGlTextureView() instanceof GlTextureView glView)) return null;
            int glId = glView.texture().getGlId();
            if (glId == 0) return null;

            if (itemAtlasCache != null && itemAtlasGlIdCache == glId && !itemAtlasCache.isClosed()) {
                return itemAtlasCache;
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
                if (itemAtlasCache != null) itemAtlasCache.close();
                itemAtlasCache = Image.makeRasterFromBytes(ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                itemAtlasGlIdCache = glId;
                return itemAtlasCache;
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    // ========== Nitro W2S（W2SUtil 1:1，Follow Target 用）==========

    private Vector4d nitroW2S(LivingEntity entity) {
        try {
            float pt = 1f;
            try {
                pt = mc.getRenderTickCounter().getTickProgress(true);
            } catch (Throwable ignored) {
            }
            Camera camera = mc.gameRenderer.getCamera();
            MatrixStack matrices = new MatrixStack();
            // 1.21.11：getFov/tiltViewWhenHurt 已 private → options FOV 静态值近似（动态 FOV 偏差可忽略）
            float fov = mc.options.getFov().getValue().floatValue();
            matrices.multiplyPositionMatrix(mc.gameRenderer.getBasicProjectionMatrix(fov));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180f));
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            int[] viewport = {0, 0, mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight()};

            Vec3d camPos = camera.getCameraPos();
            Vec3d lerped = entity.getLerpedPos(pt);
            double halfW = entity.getWidth() / 2.0;
            Box bb = new Box(
                    lerped.x - halfW - camPos.x, lerped.y - camPos.y, lerped.z - halfW - camPos.z,
                    lerped.x + halfW - camPos.x, lerped.y + entity.getHeight() + (entity.isSneaking() ? 0.1 : 0.2) - camPos.y,
                    lerped.z + halfW - camPos.z);

            Vector4d out = nitroBoxOn2D(viewport, bb, matrix);
            if (out != null) out.div(mc.getWindow().getScaleFactor());
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** W2SUtil.getEntityPositionsOn2D(int[], Box, Matrix4f) 1:1：8 角投影 → min/max 框 */
    private static Vector4d nitroBoxOn2D(int[] var, Box bb, Matrix4f matrix4f) {
        Vec3d[] vectors = {
                new Vec3d(bb.minX, bb.minY, bb.minZ), new Vec3d(bb.minX, bb.maxY, bb.minZ),
                new Vec3d(bb.maxX, bb.minY, bb.minZ), new Vec3d(bb.maxX, bb.maxY, bb.minZ),
                new Vec3d(bb.minX, bb.minY, bb.maxZ), new Vec3d(bb.minX, bb.maxY, bb.maxZ),
                new Vec3d(bb.maxX, bb.minY, bb.maxZ), new Vec3d(bb.maxX, bb.maxY, bb.maxZ)};

        Vector4f v = new Vector4f();
        Vector4d acc = null;
        for (Vec3d vec : vectors) {
            matrix4f.project(vec.toVector3f(), var, v);
            v.y = var[3] - v.y;
            if (v.w != 1.0F) break;   // Nitro：w≠1（相机后方）终止
            if (acc == null) {
                acc = new Vector4d(v.x, v.y, 0.0, 0.0);
            } else {
                acc.x = Math.min(v.x, acc.x);
                acc.y = Math.min(v.y, acc.y);
                acc.z = Math.max(v.x, acc.z);
                acc.w = Math.max(v.y, acc.w);
            }
        }
        return acc;
    }

    // ========== Nitro 尺寸 / 预览 ==========

    /** Nitro 各样式卡高（Modern 40 / Basic 44 / Rounded 42 / Rect 44） */
    private float nitroHeight() {
        return switch (nitroStyle.getValue()) {
            case "Basic" -> 44f;
            case "Rounded" -> 42f;
            case "Rect" -> 44f;
            default -> 40f;
        };
    }

    /** Nitro 各样式卡宽（demo = 自己） */
    private float nitroWidth() {
        AbstractClientPlayerEntity demo = mc.player;
        if (demo == null) return 140f;
        switch (nitroStyle.getValue()) {
            case "Basic" -> {
                Font f = SkiaFontManager.getFont("nitro-minecraft", 9f);
                return Math.max(130f, (f != null
                        ? SkiaRenderer.getStringWidth(demo.getName().getString(), f) : 0f) + 100f);
            }
            case "Rounded" -> {
                Font f = SkiaFontManager.getFont("nitro-misans", 10f);
                return Math.max((f != null
                        ? SkiaRenderer.getStringWidth(demo.getName().getString(), f) : 0f) + 96f, 155f);
            }
            case "Rect" -> {
                NitroRectLayout l = nitroRectLayout(demo);
                return l != null ? l.width() : 160f;
            }
            default -> {
                Font f = SkiaFontManager.getFont("nitro-misans", 8f);
                return Math.max(140f, (f != null ? SkiaRenderer.getStringWidth(
                        demo.getName().getString() + " " + round(demo.getHealth(), 0) + "HP", f) : 0f) + 50f);
            }
        }
    }

    // ========== Nitro 通用绘制 helper ==========

    /** 圆角皮肤头（Nitro drawRoundedHead：UV(8,8) 8×8/64 ×alpha） */
    private static void drawNitroRoundedHead(Canvas canvas, Image skin, float x, float y,
                                             float size, float radius, float alpha) {
        if (skin != null && !skin.isClosed()) {
            float uw = 8f * skin.getWidth() / 64f;
            Rect src = Rect.makeXYWH(uw, uw, uw, uw);
            try (Paint paint = new Paint()) {
                paint.setAntiAlias(true);
                paint.setAlphaf(alpha);
                canvas.save();
                SkiaRenderer.clipRRect(canvas, x, y, size, size, radius, ClipMode.INTERSECT);
                canvas.drawImageRect(skin, src, Rect.makeXYWH(x, y, size, size), SamplingMode.DEFAULT, paint, true);
                canvas.restore();
            }
        } else {
            SkiaRenderer.drawRRect(canvas, x, y, size, size, radius, SkiaRenderer.multiplyAlpha(0x30FFFFFF, alpha));
        }
    }

    /** 垂直渐变圆角矩形（Nitro drawRoundRectWithGradient 同款） */
    private static void drawNitroVGradientRRect(Canvas canvas, float x, float y, float w, float h,
                                                float r, int color1, int color2, float alpha) {
        if (w <= 0.01f) return;
        try (Paint p = new Paint()) {
            p.setAntiAlias(true);
            try (Shader sh = Shader.makeLinearGradient(new Point(x, y), new Point(x, y + h),
                    new int[]{SkiaRenderer.multiplyAlpha(color1, alpha), SkiaRenderer.multiplyAlpha(color2, alpha)},
                    new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                p.setShader(sh);
                canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), p);
            }
        }
    }

    /** 横向（左右）渐变圆角矩形——血条用（主人要求：上下渐变改左右渐变） */
    private static void drawNitroHGradientRRect(Canvas canvas, float x, float y, float w, float h,
                                                float r, int color1, int color2, float alpha) {
        if (w <= 0.01f) return;
        try (Paint p = new Paint()) {
            p.setAntiAlias(true);
            try (Shader sh = Shader.makeLinearGradient(new Point(x, y + h / 2f), new Point(x + w, y + h / 2f),
                    new int[]{SkiaRenderer.multiplyAlpha(color1, alpha), SkiaRenderer.multiplyAlpha(color2, alpha)},
                    new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                p.setShader(sh);
                canvas.drawRRect(RRect.makeXYWH(x, y, w, h, r), p);
            }
        }
    }

    /** 横向渐变矩形（Rect 血条：时间流动渐变） */
    private static void drawNitroHGradientRect(Canvas canvas, float x, float y, float w, float h,
                                               int color1, int color2, float alpha) {
        if (w <= 0.01f) return;
        try (Paint p = new Paint()) {
            p.setAntiAlias(true);
            try (Shader sh = Shader.makeLinearGradient(new Point(x + 20f, y + h / 2f), new Point(x + 20f + w - 20f, y + h / 2f),
                    new int[]{SkiaRenderer.multiplyAlpha(color1, alpha), SkiaRenderer.multiplyAlpha(color2, alpha)},
                    new float[]{0f, 1f}, GradientStyle.DEFAULT)) {
                p.setShader(sh);
                canvas.drawRect(Rect.makeXYWH(x, y, w, h), p);
            }
        }
    }

    /** drawStringWithFade：逐字符主题流动色（getClientColor(字符索引)） */
    private static void drawNitroFadeText(Canvas canvas, String text, float x, float baseline, Font font) {
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            SkiaRenderer.drawString(canvas, ch, x, baseline, font, nitroFadeColor(i));
            x += SkiaRenderer.getStringWidth(ch, font);
        }
    }

    private static int nitroFadeColor(int index) {
        return nitroLerpColor(nitroBegin(), nitroEnd(), nitroFadeProgress(index * 100L));
    }

    private static int darkerColor(int argb, float factor) {
        int a = (argb >> 24) & 0xFF;
        int r = (int) ((argb >> 16 & 0xFF) * factor);
        int g = (int) ((argb >> 8 & 0xFF) * factor);
        int b = (int) ((argb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ========== 皮肤 readback 桥接（GL 贴图 → Skia Image） ==========

    /**
     * 把玩家皮肤 GL 贴图 readback 成 Skia Image（缓存）。
     * glGetTexImage 行序：第一行 = v0 = PNG 顶行（MC 上传约定），与 Skia 顶行天然一致；
     * GL_RGBA 内存序 → N32(BGRA) 需交换 R/B（同 BlurUtil.captureBackbuffer）。
     */
    private Image getSkinImage(AbstractClientPlayerEntity player) {
        if (player == null) return null;
        try {
            Identifier skinId = player.getSkin().body().texturePath();
            Image cached = skinCache.get(skinId);
            if (cached != null) {
                if (!cached.isClosed()) return cached;
                skinCache.remove(skinId);
            }
            AbstractTexture texture = mc.getTextureManager().getTexture(skinId);
            if (texture == null) return null;
            if (!(texture.getGlTextureView() instanceof GlTextureView glView)) return null;
            int glId = glView.texture().getGlId();
            if (glId == 0) return null;

            int prevBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
            try {
                int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
                int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return null;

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
                Image image = Image.makeRasterFromBytes(ImageInfo.makeN32Premul(w, h), pixels, (long) w * 4);
                skinCache.put(skinId, image);
                return image;
            } finally {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevBinding);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    // ========== Southside TargetHUDComponent（内部类：访问 radius/blur 设置） ==========

    public class TargetHUDComponent {
        public final TimerUtil updateTimer = new TimerUtil();
        private final BezierUtil y = new BezierUtil(3, 0);
        private final BezierUtil health = new BezierUtil(3, 1);

        public AbstractClientPlayerEntity entity;
        public final BezierUtil color = new BezierUtil(10, 0);

        public TargetHUDComponent(AbstractClientPlayerEntity entity) {
            this.entity = entity;
        }

        public float getCardWidth() {
            return computeCardWidth(entity.getDisplayName().getString(), buildExtraMessage());
        }

        private String buildExtraMessage() {
            return "Health: " + round(entity.getHealth(), 1);
        }

        /**
         * 绘制卡片（Southside draw + drawBigHead 合并）。
         *
         * @param yTop          卡顶 local y（= -HUD_H + yAnim）
         * @param currentTarget 是否 Aura 当前目标
         * @param skin          readback 皮肤（null 画占位方块）
         * @param backdrop      背景 blur 快照（null 跳过 blur）
         * @param totalScale    累计缩放（windowScale × hudScale），头像物理像素对齐用
         */
        public void draw(Canvas canvas, float yTop, boolean currentTarget, Image skin,
                         Image backdrop, int fbW, int fbH, float totalScale) {
            if (this.y.get() < -CARD_H) return;

            int alpha = 120;
            float w = getCardWidth();
            float r = Math.min(radius.getValue(), Math.min(w, CARD_H) / 2f);
            String extraMessage = buildExtraMessage();

            // 1. 背景：backdrop blur（可选）+ (0,0,0,120) —— 圆角 clip 内一次画完
            canvas.save();
            if (r > 0.01f) {
                SkiaRenderer.clipRRect(canvas, 0f, yTop, w, CARD_H, r, ClipMode.INTERSECT);
            } else {
                canvas.clipRect(Rect.makeXYWH(0f, yTop, w, CARD_H), ClipMode.INTERSECT);
            }
            if (backdrop != null && fbW > 0 && fbH > 0) {
                BlurUtil.drawCapturedBackbuffer(canvas, backdrop, fbW, fbH, getBlurRadius(), 1f);
            }
            SkiaRenderer.drawRect(canvas, 0f, yTop, w, CARD_H, BG_COLOR);

            // 血量填充 (255,255,255,30)（画在文字下层，避免文字蒙雾；原版画最上层但 alpha 30 视觉等价）
            float rate = entity.getHealth() / entity.getMaxHealth();
            health.update(Math.max(0f, Math.min(1f, rate)));
            SkiaRenderer.drawRect(canvas, 0f, yTop, w * health.get(), CARD_H, HEALTH_FILL);
            canvas.restore();

            // 2. 左竖条 (1 x 25, y+2.5) + blur8 辉光（当前目标白色高亮，否则颜色渐变过渡）
            float barX = 0f, barY = yTop + 2.5f, barW = 1f, barH = 25f;
            if (currentTarget) {
                color.update(1);
                color.set(1);
                SkiaRenderer.drawRect(canvas, barX, barY, barW, barH, WHITE);
                drawDropShadow(canvas, barX, barY, barW, barH, 0x96FFFFFF); // (255,255,255,150)
            } else {
                color.update(0);
                drawDropShadow(canvas, barX, barY, barW, barH,
                        applyAlpha(0xFFFFFF, interpolateFloat(0f, 150f, color.get())));
                SkiaRenderer.drawRect(canvas, barX, barY, barW, barH,
                        applyAlpha(0xFFFFFF, interpolateFloat(alpha, 255f, color.get())));
            }

            // 3. 名字（10px, baseline = yTop+11，原版 NanoVG baseline 语义）— 中英混排
            drawMixedBaseline(canvas, entity.getDisplayName().getString(),
                    NAME_X, yTop + NAME_BASELINE, NAME_SIZE, WHITE);
            // 4. Health（8px, baseline = yTop+22；BlockRate 已删——高版本无 1.8 格挡语义）
            Font extraFont = SkiaFontManager.getInterRegular(EXTRA_SIZE);
            if (extraFont != null) {
                SkiaRenderer.drawString(canvas, extraMessage, EXTRA_X,
                        yTop + EXTRA_BASELINE, extraFont, WHITE);
            }

            // 5. 方形头像（Southside drawBigHead 几何：21x21 at (4.9, yTop+4.2)，UV 8,8-16,16/64）
            drawHead(canvas, yTop, skin, totalScale);
        }

        /**
         * 方形皮肤头（Southside drawBigHead 几何照抄，去圆形 clip）。
         * <p>
         * 【采样模式】皮肤头是 8x8 像素艺术放大到 21x21：
         * - NEAREST（最近邻）：每个源像素硬边放大 = MC 像素风，锐利 ✓
         * - LINEAR（双线性）：源像素之间全部插值过渡 = 整头雾蒙蒙 ✗（之前模糊的原因）
         * <p>
         * 【物理像素对齐】dst 对齐到物理像素网格（累计 scale 的整数倍）：
         * NEAREST 下若 dst 落在物理像素之间，源像素列宽会在 2/3px 间抖动产生锯齿感。
         */
        private void drawHead(Canvas canvas, float yTop, Image skin, float totalScale) {
            float size = 30f * 0.7f;
            float hx = 7f * 0.7f;
            float hy = yTop + 6f * 0.7f;
            // 物理像素网格对齐（动画中 yTop 连续变化，收敛后稳定整数格）
            if (totalScale > 0.01f) {
                hx = Math.round(hx * totalScale) / totalScale;
                hy = Math.round(hy * totalScale) / totalScale;
                size = Math.round(size * totalScale) / totalScale;
            }
            if (skin != null && !skin.isClosed()) {
                // UV (8,8)-(16,16) in 64-space（等比换算支持 HD 皮肤）
                float uw = 8f * skin.getWidth() / 64f;
                float vh = 8f * skin.getHeight() / 64f;
                Rect src = Rect.makeXYWH(uw, vh, uw, vh);
                Rect dst = Rect.makeXYWH(hx, hy, size, size);
                try (Paint paint = new Paint()) {
                    paint.setAntiAlias(true);
                    // skija 无 NEAREST 常量；DEFAULT = Skia 打包值 0 = kNearest + kNone（最近邻）
                    canvas.drawImageRect(skin, src, dst, SamplingMode.DEFAULT, paint, true);
                }
            } else {
                SkiaRenderer.drawRect(canvas, hx, hy, size, size, 0x30FFFFFF);
            }
        }

        /** Southside drawDropShadow(blur 8, spread 0.01, 白) → Skia 辉光（DIFFERENCE clip + blur） */
        private static void drawDropShadow(Canvas canvas, float x, float y, float w, float h, int color) {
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
    }

    // ========== 工具 ==========

    private static float round(float value, int places) {
        float factor = (float) Math.pow(10, places);
        return Math.round(value * factor) / factor;
    }

    private static float interpolateFloat(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static int applyAlpha(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, (int) alpha));
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    /** 中英混排测量：CJK 段 HarmonyOS Sans SC，Latin 段 Inter */
    private static float mixedWidth(String text, float size) {
        Font latin = SkiaFontManager.getInterMedium(size);
        Font cjk = SkiaFontManager.getMedium(size);
        if (latin == null || cjk == null || text == null) return 0f;
        float w = 0f;
        int n = text.length();
        int i = 0;
        while (i < n) {
            boolean cjkRun = isCJK(text.codePointAt(i));
            int j = i;
            while (j < n && isCJK(text.codePointAt(j)) == cjkRun) {
                j++;
            }
            w += SkiaRenderer.getStringWidth(text.substring(i, j), cjkRun ? cjk : latin);
            i = j;
        }
        return w;
    }

    /** 中英混排绘制（baseline 语义：y 即文字基线，与原版 NanoVG drawText 一致） */
    private static void drawMixedBaseline(Canvas canvas, String text, float x, float baseline, float size, int color) {
        Font latin = SkiaFontManager.getInterMedium(size);
        Font cjk = SkiaFontManager.getMedium(size);
        if (latin == null || cjk == null || text == null) return;
        int n = text.length();
        int i = 0;
        while (i < n) {
            boolean cjkRun = isCJK(text.codePointAt(i));
            int j = i;
            while (j < n && isCJK(text.codePointAt(j)) == cjkRun) {
                j++;
            }
            String segment = text.substring(i, j);
            SkiaRenderer.drawString(canvas, segment, x, baseline, cjkRun ? cjk : latin, color);
            x += SkiaRenderer.getStringWidth(segment, cjkRun ? cjk : latin);
            i = j;
        }
    }

    private static boolean isCJK(int codePoint) {
        return (codePoint >= 0x2E80 && codePoint <= 0x9FFF)    // CJK 部首/汉字
                || (codePoint >= 0x3000 && codePoint <= 0x303F) // CJK 标点
                || (codePoint >= 0xFF00 && codePoint <= 0xFFEF) // 全角
                || (codePoint >= 0xAC00 && codePoint <= 0xD7AF); // 韩文
    }

    // ========== EditHUD 预览 ==========

    @Override
    public boolean renderDesignerPreview(Canvas canvas, float slotX, float slotY, float slotW, float slotH, float alpha) {
        AbstractClientPlayerEntity demo = mc.player;
        if (demo == null) return false;

        // Nitro 预览：自己当目标（ChatScreen 自预览同语义），openAnim 满、静态展示
        if (style.is("Nitro")) {
            NitroStyleAnims anims = nitroAnims();
            anims.open.setValue(1f);
            Image skin = null;
            try {
                Image cached = skinCache.get(demo.getSkin().body().texturePath());
                if (cached != null && !cached.isClosed()) skin = cached;
            } catch (Throwable ignored) {
            }
            Image itemAtlas = null;
            int atlasW = 0, atlasH = 0;
            if (nitroStyle.is("Rect")) {
                Sprite probe = nitroFirstItemSprite(demo);
                if (probe != null) {
                    itemAtlas = getItemAtlasImage(probe);
                    if (itemAtlas != null) {
                        atlasW = (int) itemAtlas.getWidth();
                        atlasH = (int) itemAtlas.getHeight();
                    }
                }
            }
            final Image fAtlas = itemAtlas;
            final int fAw = atlasW, fAh = atlasH;
            canvas.save();
            canvas.translate(slotX, slotY);
            canvas.scale(getScale(), getScale());
            switch (nitroStyle.getValue()) {
                case "Basic" -> drawNitroBasic(canvas, demo, 1f, anims);
                case "Rounded" -> drawNitroRounded(canvas, demo, skin, 1f, anims);
                case "Rect" -> drawNitroRect(canvas, demo, skin, fAtlas, fAw, fAh, 1f, anims);
                default -> drawNitroModern(canvas, demo, skin, 1f, anims, null, 0, 0);
            }
            canvas.restore();
            return true;
        }

        if (demoComponent == null || demoComponent.entity != demo) {
            demoComponent = new TargetHUDComponent(demo);
        }
        demoComponent.updateTimer.reset(); // 保持活跃态
        demoComponent.y.set(0);            // 稳定在框顶
        demoComponent.color.set(1);        // 预览展示当前目标高亮态

        // 只读缓存（onRender 已在 Skia 回调外预热；miss 时占位方块，下一帧即正常）
        Image skin = null;
        try {
            Image cached = skinCache.get(demo.getSkin().body().texturePath());
            if (cached != null && !cached.isClosed()) skin = cached;
        } catch (Throwable ignored) {
        }
        canvas.save();
        canvas.translate(slotX, slotY);
        canvas.scale(getScale(), getScale());
        // 预览路径：canvas 已含 windowScale（HUDDesignerScreen 已变换），累计 = windowScale × hudScale
        float previewTotalScale = (float) mc.getWindow().getScaleFactor() * getScale();
        demoComponent.draw(canvas, 0f, true, skin, null, 0, 0, previewTotalScale);
        canvas.restore();
        return true;
    }
}
