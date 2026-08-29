package com.eastern.module.impl.render;

import com.eastern.event.EventBus;
import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.Render2DEvent;
import com.eastern.event.impl.Render3DEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.util.IMinecraft;
import com.eastern.util.render.ProjectUtil;
import com.eastern.util.render.Render2D;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;


// 头顶名牌：投影到屏幕画，带血量条动画
/// Nitro
public class NameTagsModule extends Module implements IMinecraft {

    private final ModeValue mode = new ModeValue("Mode", "Simple", "Simple", "Rect");
    private final BoolValue healthBar = new BoolValue("Health Bar", false, () -> mode.is("Simple"));


    private static final int BG_COLOR = 0x78000000;


    private final Map<UUID, Float> healthAnims = new HashMap<>();


    private final List<TagData> tags = new ArrayList<>();

    private record TagData(PlayerEntity player, float minX, float minY, float maxX, float maxY) {}

    public NameTagsModule() {
        super("NameTags", Category.Render);
    }

    @Override
    public void onEnable() {
        EventBus.INSTANCE.subscribe(Render3DEvent.class, this::onRender3D);
        EventBus.INSTANCE.subscribe(Render2DEvent.class, this::onRender2D);
    }

    @Override
    public void onDisable() {
        EventBus.INSTANCE.unsubscribe(Render3DEvent.class, this::onRender3D);
        EventBus.INSTANCE.unsubscribe(Render2DEvent.class, this::onRender2D);
        tags.clear();
    }



    @EventTarget
    public void onRender3D(Render3DEvent e) {
        tags.clear();
        if (mc.player == null || mc.world == null) return;

        Matrix4f proj = e.getProjectionMatrix();
        Matrix4f mod = e.getModelViewMatrix();

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof PlayerEntity player) || !drawable(entity)) continue;
            if (entity == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
            if (player.getDisplayName() == null) continue;

            Vec3d[] vectors = ProjectUtil.getVectors(entity);
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            boolean visible = false;
            for (Vec3d v : vectors) {
                Vec3d s = ProjectUtil.worldSpaceToScreenSpace(v, proj, mod);
                if (s.z > 0 && s.z < 1) {
                    minX = Math.min((float) s.x, minX);
                    minY = Math.min((float) s.y, minY);
                    maxX = Math.max((float) s.x, maxX);
                    maxY = Math.max((float) s.y, maxY);
                    visible = true;
                }
            }
            if (visible && maxX - minX > 8f) {
                tags.add(new TagData(player, minX, minY, maxX, maxY));
            }
        }
    }



    @EventTarget
    public void onRender2D(Render2DEvent e) {
        if (tags.isEmpty()) return;

        switch (mode.getValue()) {
            case "Simple" -> tags.forEach(t -> drawSimple(e.getContext(), t));
            case "Rect" -> tags.forEach(t -> drawRect(e.getContext(), t));
        }
    }


    private void drawSimple(DrawContext context, TagData t) {
        var font = instance.getFontManager().getVisualFont(10);
        var hpFont = instance.getFontManager().getVisualFont(7);
        if (font == null) return;

        PlayerEntity player = t.player();
        String text = player.getName().getString();
        String hpStr = "Health: " + String.format(Locale.ROOT, "%.0f", player.getHealth());
        float width = Math.max(font.getStringWidth(text),
                hpFont != null ? hpFont.getStringWidth(hpStr) : 0) + 6 * 2;
        float height = 30;
        float x = t.minX() + (t.maxX() - t.minX()) / 2f - width / 2f;
        float y = t.minY() - height;

        Render2D.drawRect(context, x, y, width, height, BG_COLOR);


        if (healthBar.getValue()) {
            int teamColor = teamColor(player);
            float percent = player.getHealth() / player.getMaxHealth();
            float anim = lerpAnim(player.getUuid(), percent);

            if (teamColor == -1) {

                Render2D.drawRect(context, x, y, percent >= 1f ? 0 : width * anim, height, 0x14000000);
            } else {
                Render2D.drawRect(context, x, y + height - 1f, width * percent, 1f,
                        (20 << 24) | (teamColor & 0xFFFFFF));
            }
        }

        font.drawStringWithShadow(context, text, x + 6f, y + 6f, -1);
        if (hpFont != null) {
            hpFont.drawStringWithShadow(context, hpStr, x + 6f, y + 6f + font.getHeight() + 4f,
                    new java.awt.Color(255, 255, 255, 210).getRGB());
        }

        drawArmors(context, player, x, y, width);
    }


    private void drawRect(DrawContext context, TagData t) {
        var font = instance.getFontManager().getVisualFont(10);
        if (font == null) return;

        PlayerEntity player = t.player();
        String text = player.getName().getString();
        String hpStr = String.format(Locale.ROOT, "%.0f", player.getHealth());
        float hpW = font.getStringWidth(hpStr);
        float width = hpW + 8 + font.getStringWidth(text) + 6 * 2;
        float height = 18;
        float x = t.minX() + (t.maxX() - t.minX()) / 2f - width / 2f;
        float y = t.minY() - height;

        Render2D.drawRect(context, x, y, width, height, BG_COLOR);
        Render2D.drawRect(context, x, y, 6 + hpW + 6, height, new java.awt.Color(255, 255, 255, 40).getRGB());

        font.drawStringWithShadow(context, text, x + 6 + hpW + 10, y + 5f, -1);
        font.drawStringWithShadow(context, hpStr, x + 6f, y + 5f, -1);

        drawArmors(context, player, x, y, width);
    }


    private void drawArmors(DrawContext context, PlayerEntity player, float x, float y, float width) {
        int gap = 8;

        List<ItemStack> armors = new ArrayList<>();
        for (net.minecraft.entity.EquipmentSlot slot : new net.minecraft.entity.EquipmentSlot[]{
                net.minecraft.entity.EquipmentSlot.HEAD,
                net.minecraft.entity.EquipmentSlot.CHEST,
                net.minecraft.entity.EquipmentSlot.LEGS,
                net.minecraft.entity.EquipmentSlot.FEET}) {
            armors.add(player.getEquippedStack(slot));
        }

        int armorCount = 0;
        for (ItemStack s : armors) {
            if (!s.isEmpty()) armorCount++;
        }
        int handsCount = (player.getMainHandStack().isEmpty() ? 0 : 1) + (player.getOffHandStack().isEmpty() ? 0 : 1);

        int itemWidth = (armorCount + handsCount) * 12;
        int gapWidth = (handsCount + armorCount - 1) * gap;
        float itemX = x + (width - (itemWidth + gapWidth)) / 2f;

        List<ItemStack> stacks = new ArrayList<>();
        if (!player.getOffHandStack().isEmpty()) stacks.add(player.getOffHandStack());
        for (ItemStack s : armors) {
            if (!s.isEmpty()) stacks.add(s);
        }
        if (!player.getMainHandStack().isEmpty()) stacks.add(player.getMainHandStack());

        for (ItemStack stack : stacks) {
            Render2D.drawItem(context, stack, itemX, y - 20f);
            itemX += 10 + gap;
        }
    }




    private boolean drawable(Entity entity) {
        return entity instanceof PlayerEntity
                && entity.getDisplayName() != null
                && !entity.getDisplayName().getString().startsWith("CIT-");
    }

    private int teamColor(PlayerEntity player) {
        Team team = player.getScoreboardTeam();
        if (team != null && team.getColor() != null && team.getColor().getColorValue() != null) {
            return team.getColor().getColorValue();
        }
        return -1;
    }


    private float lerpAnim(UUID uuid, float target) {
        Float current = healthAnims.get(uuid);
        float value = current == null ? target : current + (target - current) * 0.16f;
        healthAnims.put(uuid, value);
        return value;
    }
}
