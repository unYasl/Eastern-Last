package com.eastern.util.skia;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.lwjgl.opengl.*;

import java.util.Stack;

// GL 状态快照/恢复，Skia 画完把 OpenGL 状态还回去，免得污染 MC 渲染
public class GLStateHelper {
    private static final Stack<SavedState> stack = new Stack<>();

    public static void push() {
        stack.push(new SavedState().save());
    }

    public static void pop() {
        if (!stack.isEmpty()) {
            stack.pop().restore();
        }
    }

    public static void resetPackState() {
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
    }

    private static class SavedState {
        private int lastActiveTexture;
        private int lastProgram;
        private int lastArrayBuffer;
        private int lastElementArrayBuffer;
        private int lastPixelUnpackBuffer;
        private int lastPixelPackBuffer;
        private final int[] lastTextureBindings = new int[12];
        private int lastVertexArray;
        private final int[] lastViewport = new int[4];
        private final int[] lastScissor = new int[4];
        private final int[] lastColorMask = new int[4];
        private boolean lastBlend;
        private boolean lastCull;
        private boolean lastDepth;
        private boolean lastScissorTest;
        private boolean lastStencilTest;
        private boolean lastColorLogic;
        private boolean lastDepthMask;
        private int lastDepthFunc;
        private int lastLogicOp;
        private int lastBlendSrcRgb;
        private int lastBlendDstRgb;
        private int lastBlendSrcAlpha;
        private int lastBlendDstAlpha;
        private int lastBlendEquationRgb;
        private int lastBlendEquationAlpha;
        private int lastStencilFunc;
        private int lastStencilRef;
        private int lastStencilValueMask;
        private int lastStencilWriteMask;
        private int lastStencilFail;
        private int lastStencilPassDepthFail;
        private int lastStencilPassDepthPass;

        private int lastUnpackAlignment;
        private int lastPackAlignment;
        private int lastUnpackRowLength;
        private int lastUnpackSkipPixels;
        private int lastUnpackSkipRows;
        private int lastPackRowLength;
        private int lastPackSkipPixels;
        private int lastPackSkipRows;

        private int lastDrawFramebuffer;
        private int lastReadFramebuffer;

        public SavedState save() {
            lastActiveTexture = GlStateManager._getInteger(GL13.GL_ACTIVE_TEXTURE);
            lastProgram = GlStateManager._getInteger(GL20.GL_CURRENT_PROGRAM);
            lastArrayBuffer = GlStateManager._getInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            lastElementArrayBuffer = GlStateManager._getInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING);
            lastPixelUnpackBuffer = GlStateManager._getInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            lastPixelPackBuffer = GlStateManager._getInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
            lastVertexArray = GlStateManager._getInteger(GL30.GL_VERTEX_ARRAY_BINDING);

            for (int i = 0; i < lastTextureBindings.length; i++) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
                lastTextureBindings[i] = GlStateManager._getInteger(GL11.GL_TEXTURE_BINDING_2D);
            }
            GL13.glActiveTexture(lastActiveTexture);

            GL11.glGetIntegerv(GL11.GL_VIEWPORT, lastViewport);
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, lastScissor);
            GL11.glGetIntegerv(GL11.GL_COLOR_WRITEMASK, lastColorMask);

            lastBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            lastCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            lastDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            lastScissorTest = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
            lastStencilTest = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
            lastColorLogic = GL11.glIsEnabled(GL11.GL_COLOR_LOGIC_OP);
            lastDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            lastDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
            lastLogicOp = GL11.glGetInteger(GL11.GL_LOGIC_OP_MODE);

            lastBlendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            lastBlendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            lastBlendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            lastBlendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            lastBlendEquationRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
            lastBlendEquationAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);

            lastStencilFunc = GL11.glGetInteger(GL11.GL_STENCIL_FUNC);
            lastStencilRef = GL11.glGetInteger(GL11.GL_STENCIL_REF);
            lastStencilValueMask = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK);
            lastStencilWriteMask = GL11.glGetInteger(GL11.GL_STENCIL_WRITEMASK);
            lastStencilFail = GL11.glGetInteger(GL11.GL_STENCIL_FAIL);
            lastStencilPassDepthFail = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_FAIL);
            lastStencilPassDepthPass = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_PASS);

            lastUnpackAlignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
            lastPackAlignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);

            lastUnpackRowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
            lastUnpackSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
            lastUnpackSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);

            lastPackRowLength = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
            lastPackSkipPixels = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
            lastPackSkipRows = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);

            lastDrawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            lastReadFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);

            return this;
        }

        public void restore() {
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, lastUnpackAlignment);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, lastPackAlignment);

            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, lastUnpackRowLength);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, lastUnpackSkipPixels);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, lastUnpackSkipRows);

            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, lastPackRowLength);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, lastPackSkipPixels);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, lastPackSkipRows);

            GlStateManager._glUseProgram(lastProgram);
            GlStateManager._glBindVertexArray(lastVertexArray);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, lastArrayBuffer);
            GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, lastElementArrayBuffer);
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, lastPixelUnpackBuffer);
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, lastPixelPackBuffer);
            for (int i = 0; i < lastTextureBindings.length; i++) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
                GlStateManager._bindTexture(lastTextureBindings[i]);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, lastTextureBindings[i]);
            }
            int activeTextureIndex = lastActiveTexture - GL13.GL_TEXTURE0;
            if (activeTextureIndex >= 0 && activeTextureIndex < lastTextureBindings.length) {
                GlStateManager._activeTexture(lastActiveTexture);
                GL13.glActiveTexture(lastActiveTexture);
            } else {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
            }

            if (lastBlend) GlStateManager._enableBlend();
            else GlStateManager._disableBlend();
            if (lastCull) GlStateManager._enableCull();
            else GlStateManager._disableCull();
            if (lastDepth) GL11.glEnable(GL11.GL_DEPTH_TEST);
            else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (lastScissorTest) GlStateManager._enableScissorTest();
            else GlStateManager._disableScissorTest();
            if (lastStencilTest) GL11.glEnable(GL11.GL_STENCIL_TEST);
            else GL11.glDisable(GL11.GL_STENCIL_TEST);
            if (lastColorLogic) GlStateManager._enableColorLogicOp();
            else GlStateManager._disableColorLogicOp();
            if (lastBlend) GL11.glEnable(GL11.GL_BLEND);
            else GL11.glDisable(GL11.GL_BLEND);
            if (lastCull) GL11.glEnable(GL11.GL_CULL_FACE);
            else GL11.glDisable(GL11.GL_CULL_FACE);
            if (lastDepth) GL11.glEnable(GL11.GL_DEPTH_TEST);
            else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (lastScissorTest) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (lastColorLogic) GL11.glEnable(GL11.GL_COLOR_LOGIC_OP);
            else GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
            GlStateManager._logicOp(lastLogicOp);
            GL11.glLogicOp(lastLogicOp);
            GL11.glDepthFunc(lastDepthFunc);
            GL14.glBlendFuncSeparate(lastBlendSrcRgb, lastBlendDstRgb, lastBlendSrcAlpha, lastBlendDstAlpha);
            GL20.glBlendEquationSeparate(lastBlendEquationRgb, lastBlendEquationAlpha);
            GL11.glStencilFunc(lastStencilFunc, lastStencilRef, lastStencilValueMask);
            GL11.glStencilMask(lastStencilWriteMask);
            GL11.glStencilOp(lastStencilFail, lastStencilPassDepthFail, lastStencilPassDepthPass);
            GlStateManager._colorMask(lastColorMask[0] != 0, lastColorMask[1] != 0, lastColorMask[2] != 0, lastColorMask[3] != 0);
            GL11.glColorMask(lastColorMask[0] != 0, lastColorMask[1] != 0, lastColorMask[2] != 0, lastColorMask[3] != 0);

            GlStateManager._viewport(lastViewport[0], lastViewport[1], lastViewport[2], lastViewport[3]);
            GlStateManager._scissorBox(lastScissor[0], lastScissor[1], lastScissor[2], lastScissor[3]);
            GlStateManager._depthMask(lastDepthMask);
            GL11.glDepthMask(lastDepthMask);

            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, lastDrawFramebuffer);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, lastReadFramebuffer);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, lastDrawFramebuffer);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, lastReadFramebuffer);
        }
    }
}
