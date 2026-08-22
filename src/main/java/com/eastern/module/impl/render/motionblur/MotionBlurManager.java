package com.eastern.module.impl.render.motionblur;

import com.eastern.Eastern;
import com.eastern.mixin.accessor.PostEffectPassAccessor;
import com.eastern.mixin.accessor.PostEffectProcessorAccessor;
import com.eastern.module.impl.render.MotionBlur;
import com.eastern.util.IMinecraft;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 动态模糊管理器（移植自 PVPUtils MotionBlurManager，Mojmap→yarn 映射）
 *
 * - velocity 算法：通过 PreEntityBlur / PostRenderBlur 两个后处理 pass 实现运动速度模糊
 * - 帧混合/累积算法：委托给 FrameBlendingManager（历史帧采样）
 */
public final class MotionBlurManager implements IMinecraft {
    private static final FrameTimer frameTimer = new FrameTimer();
    private static final CameraState cameraState = new CameraState();
    private static final BlurStrengthCalculator strengthCalc = new BlurStrengthCalculator();
    private static final Set<String> loadErrorLogged = new HashSet<>();

    private static ObjectAllocator frameAllocator = null;
    private static PostEffectProcessor cachedPreProcessor = null;
    private static PostEffectProcessor cachedF5Processor = null;
    private static PostEffectProcessor cachedPostProcessor = null;
    private static final int UBO_SIZE = 304;
    private static final ManagedUniformBuffer preEntityUBO = new ManagedUniformBuffer("PreEntityBlurUniforms", UBO_SIZE);
    private static final ManagedUniformBuffer f5EntityUBO = new ManagedUniformBuffer("PreEntityBlurUniforms", UBO_SIZE);
    private static final ManagedUniformBuffer postRenderUBO = new ManagedUniformBuffer("PostRenderBlurUniforms", UBO_SIZE);

    private enum BlurPass { NORMAL_PRE, SPECIAL_F5, NORMAL_POST }

    private MotionBlurManager() {}

    private static MotionBlur module() {
        return instance.getModuleManager().getModule(MotionBlur.class);
    }

    public static void captureAllocator(ObjectAllocator allocator) { frameAllocator = allocator; }
    public static void clearFrameAllocator() { frameAllocator = null; }
    public static void beginFrame() { frameTimer.beginFrame(); }

    public static void invalidate() {
        preEntityUBO.reset();
        f5EntityUBO.reset();
        postRenderUBO.reset();
        FrameBlendingManager.invalidate();
        cachedPreProcessor = null;
        cachedF5Processor = null;
        cachedPostProcessor = null;
        loadErrorLogged.clear();
    }

    public static boolean shouldRun() {
        MotionBlur m = module();
        return m != null && m.isEnabled() && m.strength.getValue() != 0.0f;
    }

    public static void setFrameMotionBlur(Matrix4f modelView, Matrix4f prevModelView, Matrix4f projection, Matrix4f prevProjection, float dx, float dy, float dz) {
        cameraState.setFrame(modelView, prevModelView, projection, prevProjection, dx, dy, dz);
    }

    public static void applyPreEntityBlur() {
        if (shouldRun() && usesVelocityBlur()) applyBlurInternal(BlurPass.NORMAL_PRE);
    }

    public static void applyF5EntityRideBlur() {
        if (shouldRun() && usesVelocityBlur()) applyBlurInternal(BlurPass.SPECIAL_F5);
    }

    public static void applyPostRenderVelocityOnly() {
        if (shouldRun() && usesVelocityBlur()) applyBlurInternal(BlurPass.NORMAL_POST);
    }

    public static void applyTemporalBlur() {
        if (frameAllocator == null || !shouldRun()) return;

        MotionBlur m = module();
        switch (m.algorithm.getValue()) {
            case "Frame Blending", "Hybrid" -> FrameBlendingManager.applyFrameBlending(frameAllocator, frameTimer.getFPS(), frameTimer.getRefreshRate());
            case "Accum Max" -> FrameBlendingManager.applyAccumulationMax(frameAllocator, m.strength.getValue());
            case "Accum Mix" -> FrameBlendingManager.applyAccumulationMix(frameAllocator, m.strength.getValue());
            default -> {}
        }
    }

    private static boolean usesVelocityBlur() {
        MotionBlur m = module();
        if (m == null) return false;
        String a = m.algorithm.getValue();
        return a.equals("Velocity") || a.equals("Hybrid");
    }

    private static void applyBlurInternal(BlurPass pass) {
        if (frameAllocator == null) return;

        MotionBlur m = module();
        BlurStrengthCalculator.Result blur = strengthCalc.calculate(
                m.strength.getValue(),
                frameTimer.getFPS(),
                frameTimer.getRefreshRate(),
                m.refreshRateScaling.getValue());
        float viewW = mc.getFramebuffer().textureWidth;
        float viewH = mc.getFramebuffer().textureHeight;

        switch (pass) {
            case NORMAL_PRE -> {
                PostEffectProcessor processor = getPreProcessor();
                if (processor != null) writeAndRun(processor, "PreEntityBlurUniforms", preEntityUBO, blur.strength(), viewW, viewH, blur.sampleAmount());
            }
            case SPECIAL_F5 -> {
                PostEffectProcessor processor = getF5Processor();
                if (processor != null) writeAndRun(processor, "PreEntityBlurUniforms", f5EntityUBO, blur.strength(), viewW, viewH, blur.sampleAmount());
            }
            case NORMAL_POST -> {
                PostEffectProcessor processor = getPostProcessor();
                if (processor != null) writeAndRun(processor, "PostRenderBlurUniforms", postRenderUBO, blur.strength(), viewW, viewH, blur.sampleAmount());
            }
        }
    }

    private static PostEffectProcessor getPreProcessor() {
        PostEffectProcessor result = loadProcessor("velocity_pre");
        if (result == null) { cachedPreProcessor = null; return null; }
        cachedPreProcessor = result;
        return cachedPreProcessor;
    }

    private static PostEffectProcessor getF5Processor() {
        PostEffectProcessor result = loadProcessor("velocity_f5");
        if (result == null) { cachedF5Processor = null; return null; }
        cachedF5Processor = result;
        return cachedF5Processor;
    }

    private static PostEffectProcessor getPostProcessor() {
        PostEffectProcessor result = loadProcessor("velocity_post");
        if (result == null) { cachedPostProcessor = null; return null; }
        cachedPostProcessor = result;
        return cachedPostProcessor;
    }

    private static PostEffectProcessor loadProcessor(String shaderName) {
        try {
            PostEffectProcessor chain = mc.getShaderLoader().loadPostEffect(Identifier.of("eastern", shaderName), DefaultFramebufferSet.STAGES);
            loadErrorLogged.remove(shaderName);
            return chain;
        } catch (Exception e) {
            if (loadErrorLogged.add(shaderName)) {
                Eastern.logger.error("[MotionBlur] Failed to load dynamic blur {} shader: {}", shaderName, e.getMessage());
            }
            return null;
        }
    }

    private static void writeAndRun(PostEffectProcessor processor, String uboKey, ManagedUniformBuffer managedUBO, float blendFactor, float viewW, float viewH, int sampleAmount) {
        List<PostEffectPass> passes = ((PostEffectProcessorAccessor) processor).getPasses();
        if (passes.isEmpty()) return;

        Map<String, GpuBuffer> uniformBuffers = ((PostEffectPassAccessor) passes.getFirst()).getUniformBuffers();
        if (!uniformBuffers.containsKey(uboKey)) return;

        GpuBuffer ubo = managedUBO.put(processor, uniformBuffers, uboKey);
        try {
            try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(ubo, false, true)) {
                Std140Builder b = Std140Builder.intoBuffer(view.data());
                b.putMat4f(cameraState.getMvInverse());
                b.putMat4f(cameraState.getProjInverse());
                b.putMat4f(cameraState.getPrevModelView());
                b.putMat4f(cameraState.getPrevProjection());
                b.putVec3(cameraState.getDx(), cameraState.getDy(), cameraState.getDz());
                b.putVec2(viewW, viewH);
                b.putFloat(blendFactor);
                b.putInt(sampleAmount);
                b.putInt(0);
                b.putInt(1);
            }
            processor.render(mc.getFramebuffer(), frameAllocator);
        } catch (RuntimeException e) {
            if (managedUBO.resetIfClosed(e)) return;
            throw e;
        }
    }
}
