package com.eastern.module.impl.render.motionblur;

import com.eastern.Eastern;
import com.eastern.mixin.accessor.PostEffectPassAccessor;
import com.eastern.mixin.accessor.PostEffectProcessorAccessor;
import com.eastern.util.IMinecraft;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.client.util.Handle;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.Identifier;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 帧混合 / 累积动态模糊（移植自 PVPUtils FrameBlendingManager）
 *
 * yarn 1.21.11 使用 FrameGraph 渲染架构，原版的 PostPass.Input 采样器替换机制已不存在，
 * 这里改用「自定义 FramebufferSet + 自定义外部 target id」把历史帧注入到 shader 采样器：
 * - post_effect json 中采样器 target 指向 eastern:sampleN / eastern:prev（自定义 id）
 * - loadPostEffect 时把这些 id 注册为 externalTargets
 * - 渲染时用 FrameGraphBuilder 构建 handle 并通过 FramebufferSet 提供历史帧
 */
public final class FrameBlendingManager implements IMinecraft {
    private static final int FRAME_BLEND_UBO_SIZE = 64;
    private static final int ACCUM_UBO_SIZE = 16;
    private static final int MAX_HISTORY = 12;
    private static final int UBO_RING_SIZE = 3;
    private static final String FRAME_BLEND_UBO = "FrameBlendParamsUniforms";
    private static final String ACCUM_UBO = "AccumulationUniforms";
    private static final Identifier FRAME_BLENDING_ID = Identifier.of("eastern", "frame_blending");
    private static final Identifier ACCUMULATION_MAX_ID = Identifier.of("eastern", "accumulation_max");
    private static final Identifier ACCUMULATION_MIX_ID = Identifier.of("eastern", "accumulation_mix");
    private static final Identifier PREV_ID = Identifier.of("eastern", "prev");
    private static final Identifier[] SAMPLE_IDS = new Identifier[MAX_HISTORY];

    static {
        for (int i = 0; i < MAX_HISTORY; i++) SAMPLE_IDS[i] = Identifier.of("eastern", "sample" + i);
    }

    private static PostEffectProcessor cachedCombineChain = null;
    private static final ManagedUniformBuffer.Ring combineUBORing = new ManagedUniformBuffer.Ring(FRAME_BLEND_UBO, FRAME_BLEND_UBO_SIZE, UBO_RING_SIZE);
    private static final Framebuffer[] historyTargets = new Framebuffer[MAX_HISTORY];
    private static final double[] historyTimestamps = new double[MAX_HISTORY];
    private static final int[] weightedHistoryIndices = new int[MAX_HISTORY];
    private static final float[] weightedHistoryWeights = new float[MAX_HISTORY];
    private static int historyWriteIndex = 0;
    private static int historyFilled = 0;
    private static float smoothedFPS = 0;
    private static PostEffectProcessor cachedAccumMaxChain = null;
    private static PostEffectProcessor cachedAccumMixChain = null;
    private static final ManagedUniformBuffer accumSimpleUBO = new ManagedUniformBuffer(ACCUM_UBO, ACCUM_UBO_SIZE);
    private static Framebuffer accumReadTarget = null;
    private static Framebuffer accumWriteTarget = null;
    private static boolean accumHasPrevious = false;
    private static int targetW = 0;
    private static int targetH = 0;
    private static final Set<String> loadErrorLogged = new HashSet<>();

    private FrameBlendingManager() {}

    public static void applyFrameBlending(ObjectAllocator allocator, float fps, int refreshRate) {
        Framebuffer main = mc.getFramebuffer();
        updateSmoothedFPS(fps);
        if (refreshRate <= 0) {
            historyWriteIndex = 0;
            historyFilled = 0;
            return;
        }

        ensureTargets(main.textureWidth, main.textureHeight);
        double now = currentTimeSeconds();
        pushHistoryFrame(main, now);
        int sampleCount = buildWeightedSampleList(now, refreshRate, smoothedFPS);
        if (sampleCount <= 1) return;

        PostEffectProcessor combineChain = loadFrameBlendChain();
        if (combineChain == null) return;
        PostEffectPass combinePass = firstPass(combineChain);
        if (combinePass == null) return;
        Map<String, GpuBuffer> combineUniforms = ((PostEffectPassAccessor) combinePass).getUniformBuffers();
        if (!combineUniforms.containsKey(FRAME_BLEND_UBO)) return;

        GpuBuffer combineUBO = combineUBORing.putNext(combineChain, combineUniforms, FRAME_BLEND_UBO);
        try {
            writeBlendParamsUBO(combineUBO, inverseTotalWeight(sampleCount), sampleCount);
            Map<Identifier, Handle<Framebuffer>> inject = new HashMap<>();
            for (int i = 0; i < sampleCount; i++) {
                Framebuffer target = historyTargets[weightedHistoryIndices[i]];
                inject.put(SAMPLE_IDS[i], createHandle(target));
            }
            renderWithInjection(combineChain, main, inject, allocator);
        } catch (RuntimeException e) {
            if (combineUBORing.resetIfClosed(e)) return;
            throw e;
        }
    }

    public static void applyAccumulationMax(ObjectAllocator allocator, float strength) {
        applyAccumulationInternal(allocator, strength * 7.0f, "accumulation_max", true);
    }

    public static void applyAccumulationMix(ObjectAllocator allocator, float strength) {
        applyAccumulationInternal(allocator, strength * 5.0f, "accumulation_mix", false);
    }

    public static void invalidate() {
        for (int i = 0; i < historyTargets.length; i++) {
            if (historyTargets[i] != null) {
                historyTargets[i].delete();
                historyTargets[i] = null;
            }
            historyTimestamps[i] = 0.0;
        }
        if (accumReadTarget != null) {
            accumReadTarget.delete();
            accumReadTarget = null;
        }
        if (accumWriteTarget != null) {
            accumWriteTarget.delete();
            accumWriteTarget = null;
        }
        combineUBORing.reset();
        accumSimpleUBO.reset();
        targetW = 0;
        targetH = 0;
        historyWriteIndex = 0;
        historyFilled = 0;
        smoothedFPS = 0;
        Arrays.fill(weightedHistoryIndices, 0);
        Arrays.fill(weightedHistoryWeights, 0.0f);
        cachedCombineChain = null;
        cachedAccumMaxChain = null;
        cachedAccumMixChain = null;
        accumHasPrevious = false;
        loadErrorLogged.clear();
    }

    private static void updateSmoothedFPS(float fps) {
        if (fps > 0.0f) smoothedFPS = smoothedFPS <= 0.0f ? fps : smoothedFPS * 0.85f + fps * 0.15f;
    }

    private static void pushHistoryFrame(Framebuffer src, double timestamp) {
        if (historyTargets[historyWriteIndex] == null) return;
        copyTexture(src, historyTargets[historyWriteIndex]);
        historyTimestamps[historyWriteIndex] = timestamp;
        historyWriteIndex = (historyWriteIndex + 1) % MAX_HISTORY;
        if (historyFilled < MAX_HISTORY) historyFilled++;
    }

    private static int buildWeightedSampleList(double exposureEnd, int refreshRate, float fps) {
        Arrays.fill(weightedHistoryWeights, 0.0f);
        if (historyFilled <= 0) return 0;

        double exposureStart = exposureEnd - (1.0 / refreshRate);
        double estimatedFrameTime = fps > 0.0f ? 1.0 / fps : 1.0 / refreshRate;
        double totalWeight = 0.0;
        int sampleCount = 0;
        int firstIndex = historyWriteIndex - historyFilled;
        if (firstIndex < 0) firstIndex += MAX_HISTORY;

        for (int i = 0; i < historyFilled; i++) {
            int idx = (firstIndex + i) % MAX_HISTORY;
            double frameEnd = historyTimestamps[idx];
            if (frameEnd <= 0.0) continue;
            double frameStart;
            if (i > 0) {
                int prevIdx = (firstIndex + i - 1) % MAX_HISTORY;
                frameStart = historyTimestamps[prevIdx];
            } else {
                frameStart = frameEnd - estimatedFrameTime;
            }
            if (frameStart >= frameEnd) frameStart = frameEnd - estimatedFrameTime;

            double overlap = Math.min(frameEnd, exposureEnd) - Math.max(frameStart, exposureStart);
            if (overlap > 0.0000001) {
                weightedHistoryIndices[sampleCount] = idx;
                weightedHistoryWeights[sampleCount] = (float) overlap;
                totalWeight += overlap;
                sampleCount++;
            }
        }
        if (sampleCount <= 0 || totalWeight <= 0.0000001) return 0;
        return sampleCount;
    }

    private static float inverseTotalWeight(int sampleCount) {
        float totalWeight = 0.0f;
        for (int i = 0; i < sampleCount; i++) totalWeight += weightedHistoryWeights[i];
        return totalWeight > 0.0f ? 1.0f / totalWeight : 1.0f;
    }

    private static double currentTimeSeconds() {
        return System.nanoTime() * 1.0E-9;
    }

    private static void applyAccumulationInternal(ObjectAllocator allocator, float strength, String shaderName, boolean isMax) {
        Framebuffer main = mc.getFramebuffer();
        ensureTargets(main.textureWidth, main.textureHeight);
        if (!accumHasPrevious) {
            copyTexture(main, accumReadTarget);
            accumHasPrevious = true;
            return;
        }

        PostEffectProcessor chain = loadAccumSimpleChain(shaderName, isMax);
        if (chain == null) return;
        PostEffectPass pass = firstPass(chain);
        if (pass == null) return;
        Map<String, GpuBuffer> uniforms = ((PostEffectPassAccessor) pass).getUniformBuffers();
        if (!uniforms.containsKey(ACCUM_UBO)) return;

        GpuBuffer ubo = accumSimpleUBO.put(chain, uniforms, ACCUM_UBO);
        try {
            writeFloatUBO(ubo, strengthToBlendFactor(strength));
            Map<Identifier, Handle<Framebuffer>> inject = new HashMap<>();
            inject.put(PREV_ID, createHandle(accumReadTarget));
            renderWithInjection(chain, main, inject, allocator);
            copyTexture(main, accumWriteTarget);
            swapAccumTargets();
        } catch (RuntimeException e) {
            if (accumSimpleUBO.resetIfClosed(e)) return;
            throw e;
        }
    }

    private static float strengthToBlendFactor(float strength) {
        return (float) (1.0 - Math.pow(0.5, strength / 3.0));
    }

    /**
     * 用 FrameGraphBuilder 渲染后处理，并通过自定义 FramebufferSet 注入历史帧采样器
     */
    private static void renderWithInjection(PostEffectProcessor chain, Framebuffer output, Map<Identifier, Handle<Framebuffer>> inject, ObjectAllocator allocator) {
        FrameGraphBuilder builder = new FrameGraphBuilder();
        Handle<Framebuffer> mainHandle = builder.createObjectNode("main", output);
        MultiFramebufferSet fs = new MultiFramebufferSet();
        fs.set(PostEffectProcessor.MAIN, mainHandle);
        for (Map.Entry<Identifier, Handle<Framebuffer>> entry : inject.entrySet()) {
            fs.set(entry.getKey(), entry.getValue());
        }
        chain.render(builder, output.textureWidth, output.textureHeight, fs);
        builder.run(allocator);
    }

    private static Handle<Framebuffer> createHandle(Framebuffer framebuffer) {
        FrameGraphBuilder builder = new FrameGraphBuilder();
        return builder.createObjectNode("history", framebuffer);
    }

    /**
     * 自定义 FramebufferSet：支持多个 target 注入（原版 singleton 只能提供 main）
     */
    private static final class MultiFramebufferSet implements PostEffectProcessor.FramebufferSet {
        private final Map<Identifier, Handle<Framebuffer>> handles = new HashMap<>();

        @Override
        public void set(Identifier id, Handle<Framebuffer> handle) {
            handles.put(id, handle);
        }

        @Override
        public Handle<Framebuffer> get(Identifier id) {
            return handles.get(id);
        }
    }

    private static PostEffectProcessor loadAccumSimpleChain(String shaderName, boolean isMax) {
        try {
            PostEffectProcessor result = mc.getShaderLoader().loadPostEffect(isMax ? ACCUMULATION_MAX_ID : ACCUMULATION_MIX_ID, Set.of(PostEffectProcessor.MAIN, PREV_ID));
            if (isMax && result != cachedAccumMaxChain) {
                cachedAccumMaxChain = result;
            } else if (!isMax && result != cachedAccumMixChain) {
                cachedAccumMixChain = result;
            }
            loadErrorLogged.remove(shaderName);
            return result;
        } catch (Exception e) {
            if (loadErrorLogged.add(shaderName)) {
                Eastern.logger.error("[MotionBlur] Failed to load {} shader: {}", shaderName, e.getMessage());
            }
            return null;
        }
    }

    private static PostEffectProcessor loadFrameBlendChain() {
        try {
            Set<Identifier> externalTargets = new HashSet<>();
            externalTargets.add(PostEffectProcessor.MAIN);
            for (int i = 0; i < MAX_HISTORY; i++) externalTargets.add(SAMPLE_IDS[i]);
            PostEffectProcessor result = mc.getShaderLoader().loadPostEffect(FRAME_BLENDING_ID, externalTargets);
            if (result != cachedCombineChain) cachedCombineChain = result;
            loadErrorLogged.remove("frame_blending");
            return result;
        } catch (Exception e) {
            if (loadErrorLogged.add("frame_blending")) {
                Eastern.logger.error("[MotionBlur] Failed to load frame_blending shader: {}", e.getMessage());
            }
            return null;
        }
    }

    private static void ensureTargets(int w, int h) {
        if (targetW == w && targetH == h && historyTargets[0] != null && accumReadTarget != null && accumWriteTarget != null) return;
        for (int i = 0; i < historyTargets.length; i++) {
            if (historyTargets[i] != null) historyTargets[i].delete();
            historyTargets[i] = new SimpleFramebuffer("MotionBlur History", w, h, false);
            historyTimestamps[i] = 0.0;
        }
        if (accumReadTarget != null) accumReadTarget.delete();
        if (accumWriteTarget != null) accumWriteTarget.delete();
        accumReadTarget = new SimpleFramebuffer("MotionBlur AccumRead", w, h, false);
        accumWriteTarget = new SimpleFramebuffer("MotionBlur AccumWrite", w, h, false);
        targetW = w;
        targetH = h;
        historyWriteIndex = 0;
        historyFilled = 0;
        Arrays.fill(weightedHistoryIndices, 0);
        Arrays.fill(weightedHistoryWeights, 0.0f);
        accumHasPrevious = false;
    }

    private static void swapAccumTargets() {
        Framebuffer temp = accumReadTarget;
        accumReadTarget = accumWriteTarget;
        accumWriteTarget = temp;
    }

    private static void copyTexture(Framebuffer src, Framebuffer dst) {
        if (src == null || dst == null) return;
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                src.getColorAttachment(), dst.getColorAttachment(), 0, 0, 0, 0, 0, src.textureWidth, src.textureHeight);
    }

    private static PostEffectPass firstPass(PostEffectProcessor chain) {
        List<PostEffectPass> passes = ((PostEffectProcessorAccessor) chain).getPasses();
        return passes.isEmpty() ? null : passes.getFirst();
    }

    private static void writeFloatUBO(GpuBuffer ubo, float value) {
        try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(ubo, false, true)) {
            Std140Builder b = Std140Builder.intoBuffer(view.data());
            b.putFloat(value);
            b.putInt(0);
            b.putInt(0);
            b.putInt(0);
        }
    }

    private static void writeBlendParamsUBO(GpuBuffer ubo, float invTotalWeight, int sampleCount) {
        try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(ubo, false, true)) {
            Std140Builder b = Std140Builder.intoBuffer(view.data());
            b.putFloat(invTotalWeight);
            b.putInt(sampleCount);
            for (int i = 0; i < MAX_HISTORY; i++) b.putFloat(i < sampleCount ? weightedHistoryWeights[i] : 0.0f);
            b.putFloat(0.0f);
            b.putFloat(0.0f);
        }
    }
}
