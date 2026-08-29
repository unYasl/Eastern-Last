package com.eastern.module.impl.player;

import com.eastern.event.base.annotation.EventTarget;
import com.eastern.event.impl.UpdateEvent;
import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.BoolValue;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

// 假人判定：等完善
public class AntiBot extends Module {
    private final BoolValue entityID = new BoolValue("EntityID",  false);
    private final BoolValue sleep = new BoolValue("Sleep", false);
    private final BoolValue sentinel = new BoolValue("Sentinel", false);

    public AntiBot() {
        super("AntiBot", Category.Player);
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.player == null || mc.world == null) return;

        setSuffix(sentinel.getValue() ? "Sentinel" : "Custom");
    }

    public boolean isBot(LivingEntity entity) {
        if (entity instanceof PlayerEntity player) {
            if (sleep.getValue() && player.isSleeping()) {
                return true;
            }

            if (sentinel.getValue() && (entity.getWidth() <= 0.3f || entity.getHeight() <= 0.3f)) {
                return true;
            }

            return entityID.getValue() && (entity.getId() >= 1000000000 || entity.getId() <= -1);

        }

        return false;
    }
}