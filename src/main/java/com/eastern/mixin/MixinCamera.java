package com.eastern.mixin;

import com.eastern.module.impl.render.MotionCamera;
import com.eastern.util.IMinecraft;
import com.eastern.util.camera.MotionCameraManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


// 相机更新钩子：MotionCamera 的平滑跟随/切回过渡全在这改相机位置
@Mixin(Camera.class)
public abstract class MixinCamera implements IMinecraft {

    @Shadow
    protected abstract void setPos(Vec3d pos);

    @Shadow
    protected abstract void moveBy(float f, float g, float h);

    @Shadow
    protected abstract float clipToSpace(float f);

    @Inject(method = "update", at = @At("RETURN"))
    private void applyMotionCamera(World world, Entity entity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity != client.player) {
            return;
        }

        MotionCamera module = instance.getModuleManager().getModule(MotionCamera.class);

        if (MotionCameraManager.active(module, thirdPerson, entity)) {
            this.setPos(MotionCameraManager.updateAnchor(module, entity, tickDelta));
            float smoothDistance = MotionCameraManager.smoothDistance(module, tickDelta, true);
            this.moveBy(-this.clipToSpace(smoothDistance), 0.0f, 0.0f);
            return;
        }
        if (MotionCameraManager.transitioning(module)) {
            float smoothDistance = MotionCameraManager.smoothDistance(module, tickDelta, false);
            if (smoothDistance > 0.001f) {
                this.moveBy(-this.clipToSpace(smoothDistance), 0.0f, 0.0f);
            }
            return;
        }
        if (module == null || !module.isEnabled()) {
            MotionCameraManager.reset();
        }
    }
}
