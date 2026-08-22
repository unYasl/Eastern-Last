package com.eastern.mixin;

import com.eastern.module.impl.render.motionblur.MotionBlurManager;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.memory.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 动态模糊：捕获每帧相机矩阵（前后帧对比得出运动速度），渲染完成后应用速度模糊
 * （移植自 PVPUtils MotionBlurLevelRendererMixin，适配 yarn 1.21.11 的 WorldRenderer.render）
 */
@Mixin(WorldRenderer.class)
public abstract class MixinMotionBlurWorldRenderer {
    @Unique
    private final Matrix4f motionblur$prevModelView = new Matrix4f();
    @Unique
    private final Matrix4f motionblur$prevProjection = new Matrix4f();
    @Unique
    private final Matrix4f motionblur$scratchModelView = new Matrix4f();
    @Unique
    private final Matrix4f motionblur$scratchProjection = new Matrix4f();
    @Unique
    private double motionblur$prevCamX;
    @Unique
    private double motionblur$prevCamY;
    @Unique
    private double motionblur$prevCamZ;
    @Unique
    private boolean motionblur$previousFrameReady = false;

    @Inject(method = "render(Lnet/minecraft/client/util/memory/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V", at = @At("HEAD"))
    private void onRenderHead(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f modelViewMatrix, Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky, CallbackInfo ci) {
        boolean blurActive = MotionBlurManager.shouldRun();
        var camPos = camera.getCameraPos();
        double cx = camPos.x;
        double cy = camPos.y;
        double cz = camPos.z;

        if (!blurActive) {
            MotionBlurManager.clearFrameAllocator();
            motionblur$rememberCurrentFrameState(modelViewMatrix, projectionMatrix, cx, cy, cz);
            return;
        }

        MotionBlurManager.captureAllocator(allocator);
        MotionBlurManager.beginFrame();
        motionblur$scratchModelView.set(modelViewMatrix);
        motionblur$scratchProjection.set(projectionMatrix);

        if (!motionblur$previousFrameReady) {
            MotionBlurManager.setFrameMotionBlur(motionblur$scratchModelView, motionblur$scratchModelView, motionblur$scratchProjection, motionblur$scratchProjection, 0.0f, 0.0f, 0.0f);
            motionblur$rememberCurrentFrameState(motionblur$scratchModelView, motionblur$scratchProjection, cx, cy, cz);
            return;
        }

        MotionBlurManager.setFrameMotionBlur(
                motionblur$scratchModelView,
                motionblur$prevModelView,
                motionblur$scratchProjection,
                motionblur$prevProjection,
                (float) (cx - motionblur$prevCamX),
                (float) (cy - motionblur$prevCamY),
                (float) (cz - motionblur$prevCamZ));
        motionblur$rememberCurrentFrameState(motionblur$scratchModelView, motionblur$scratchProjection, cx, cy, cz);
    }

    @Inject(method = "render(Lnet/minecraft/client/util/memory/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V", at = @At("TAIL"))
    private void onRenderTail(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f modelViewMatrix, Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky, CallbackInfo ci) {
        if (MotionBlurManager.shouldRun()) {
            MotionBlurManager.applyPostRenderVelocityOnly();
        }
    }

    @Unique
    private void motionblur$rememberCurrentFrameState(Matrix4f modelView, Matrix4f projection, double cx, double cy, double cz) {
        motionblur$prevModelView.set(modelView);
        motionblur$prevProjection.set(projection);
        motionblur$prevCamX = cx;
        motionblur$prevCamY = cy;
        motionblur$prevCamZ = cz;
        motionblur$previousFrameReady = true;
    }
}
