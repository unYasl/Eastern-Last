package com.eastern.module.impl.render;

import com.eastern.module.Category;
import com.eastern.module.Module;
import com.eastern.module.value.impl.ModeValue;
import com.eastern.module.value.impl.NumberValue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;


// 老版动画挥砍：（Tap/Slide/Scale...）只动渲染矩阵
public class OldHittingModule extends Module {

    public static OldHittingModule instance;

    public final ModeValue mode = new ModeValue("Mode", "Vanilla",
            "Vanilla", "Tap", "Tap2", "Slide", "Slide2", "Scale", "Leaked", "Ninja", "Tomy", "Down");
    public final NumberValue x = new NumberValue("PosX", 0.0F, -2.0F, 2.0F, 0.1F);
    public final NumberValue y = new NumberValue("PosY", 0.0F, -2.0F, 2.0F, 0.1F);
    public final NumberValue z = new NumberValue("PosZ", 0.0F, -2.0F, 2.0F, 0.1F);
    public final NumberValue scale = new NumberValue("Scale", 1.0F, 0.1F, 4.0F, 0.1F);

    public OldHittingModule() {
        super("OldHitting", Category.Render);
        instance = this;
        setSuffix(mode.getValue());
    }


    public void render(MatrixStack matrixStack, float swingProgress) {

        matrixStack.translate(x.getValue(), y.getValue(), z.getValue());
        float s = scale.getValue();
        if (Math.abs(s - 1.0F) > 0.001F) {
            matrixStack.scale(s, s, s);
        }

        switch (mode.getValue()) {
            case "Tap" -> renderTap(0.0F, swingProgress, matrixStack);
            case "Tap2" -> renderTap2(0.0F, swingProgress, matrixStack);
            case "Slide" -> renderSlide(0.0F, swingProgress, matrixStack);
            case "Slide2" -> renderSlide2(0.0F, swingProgress, matrixStack);
            case "Scale" -> renderScale(0.0F, swingProgress, matrixStack);
            case "Leaked" -> renderLeaked(0.0F, swingProgress, matrixStack);
            case "Ninja" -> renderNinja(0.0F, swingProgress, matrixStack);
            case "Tomy" -> renderTomy(0.0F, swingProgress, matrixStack);
            case "Down" -> renderDown(0.0F, swingProgress, matrixStack);
            default -> renderVanilla(0.0F, swingProgress, matrixStack);
        }
    }

    private void rotate(float d, float x, float y, float z, MatrixStack matrixStack) {
        matrixStack.multiply(RotationAxis.of(new Vector3f(x, y, z)).rotationDegrees(d));
    }



    private void renderTomy(float var1, float var2, MatrixStack var3) {
        var3.translate(0.48F, -0.55F, -0.71999997F);
        var3.translate(0.0, var1 * -0.6F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(var2 * var2 * (float) Math.PI);
        float var7 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(var6 * -20.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(var7 * -20.0F, 0.0F, 0.0F, 1.0F, var3);
        this.rotate(var7 * -69.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        float var8 = 1.2F;
        var3.scale(var8, var8, var8);
    }

    private void renderNinja(float var1, float var2, MatrixStack var3) {
        var3.translate(0.48F, -0.39F, -0.71999997F);
        var3.translate(0.0, var1 * -0.6F, 0.0);
        this.rotate(100.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-50.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(var2 * (float) Math.PI);
        float var7 = MathHelper.sin(var2 * (float) Math.PI);
        this.rotate(var6 * -10.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(var7 * -30.0F, 0.0F, 0.0F, 1.0F, var3);
        this.rotate(var7 * 109.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-90.0F, 1.0F, 0.0F, 0.0F, var3);
        float var8 = 1.2F;
        var3.scale(var8, var8, var8);
    }

    private void renderVanilla(float var1, float var2, MatrixStack var3) {
        var3.translate(0.48F, -0.55F, -0.71999997F);
        var3.translate(0.0, var1 * -0.6F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(var2 * var2 * (float) Math.PI);
        float var7 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(var6 * -20.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(var7 * -20.0F, 0.0F, 0.0F, 1.0F, var3);
        this.rotate(var7 * -69.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        float var8 = 1.2F;
        var3.scale(var8, var8, var8);
    }

    private void renderTap(float var1, float var2, MatrixStack var3) {
        var3.translate(0.0, -3.5, 0.0);
        var3.translate(0.56F, -0.52F, -0.72F);
        var3.translate(0.56F, -0.22F, -0.71999997F);
        this.rotate(45.0F, 0.0F, 1.0F, 0.0F, var3);
        float var6 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(0.0F, 0.0F, 0.0F, 1.0F, var3);
        this.rotate(var6 * -9.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-9.0F, 0.0F, 0.0F, 1.0F, var3);
        var3.translate(0.0, 3.2F, 0.0);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        var3.scale(2.7F, 2.7F, 2.7F);
    }

    private void renderTap2(float var1, float var2, MatrixStack var3) {
        var3.translate(0.648F, -0.55F, -0.71999997F);
        var3.translate(0.0, var1 * -0.6F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-var6 * 10.0F, 1.0F, -2.0F, 3.0F, var3);
        float var7 = 1.2F;
        var3.scale(var7, var7, var7);
    }

    private void renderSlide(float var1, float var2, MatrixStack var3) {
        var3.translate(0.648F, -0.55F, -0.71999997F);
        var3.translate(0.0, var1 * -0.6F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-var6 * 20.0F, 1.0F, 0.0F, 0.0F, var3);
        float var7 = 1.2F;
        var3.scale(var7, var7, var7);
    }

    private void renderSlide2(float var1, float var2, MatrixStack var3) {
        var3.translate(0.48F, -0.55F, -0.71999997F);
        var3.translate(0.0, var1 * -0.6F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(var2 * var2 * (float) Math.PI);
        float var7 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(var6 * -20.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(var7 * -20.0F, 0.0F, 0.0F, 1.0F, var3);
        this.rotate(var7 * -69.0F, 1.0F, 0.0F, 0.0F, var3);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        float var8 = 1.2F;
        var3.scale(var8, var8, var8);
    }

    private void renderScale(float var1, float var2, MatrixStack var3) {
        var3.translate(0.48F, -0.55F, -0.71999997F);
        var3.translate(0.0, var1 * -0.2F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        float var6 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        float var7 = 1.2F - var6 * 0.3F;
        var3.scale(var7, var7, var7);
    }

    private void renderLeaked(float equipProgress, float swingProgress, MatrixStack matrices) {
        transformFirstPersonItem(matrices, equipProgress, 0.0f);
        doBlockTransformations(matrices);
        float scale = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI) / 8.0f;
        matrices.translate(0.008, 0.24, 0.03);
        matrices.translate(-0.16, -0.25, 0.0);
        matrices.scale(0.8f + scale, 0.8f + scale, 0.8f + scale);
        this.rotate(-MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI) * 20.0f, 0.0f, 1.2f, -0.8f, matrices);
        this.rotate(-MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI) * 30.0f, 1.0f, 0.0f, 0.0f, matrices);
        matrices.scale(2.4F, 2.4F, 2.4F);
        this.rotate(-38.4F, 0, 1, 0, matrices);
    }

    private void transformFirstPersonItem(MatrixStack stack, float equipProgress, float swingProgress) {
        stack.translate(0.56F, -0.52F, -0.71999997F);
        this.rotate(45.0F, 0.0F, 1.0F, 0.0F, stack);
        float f = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
        float f1 = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
        this.rotate(f * -20.0F, 0.0F, 1.0F, 0.0F, stack);
        this.rotate(f1 * -20.0F, 0.0F, 0.0F, 1.0F, stack);
        this.rotate(f1 * -80.0F, 1.0F, 0.0F, 0.0F, stack);
        stack.scale(0.4F, 0.4F, 0.4F);
    }

    private void doBlockTransformations(MatrixStack stack) {
        stack.translate(-0.5F, 0.2F, 0.0F);
        this.rotate(30.0F, 0.0F, 1.0F, 0.0F, stack);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, stack);
        this.rotate(60.0F, 0.0F, 1.0F, 0.0F, stack);
    }

    private void renderDown(float var1, float var2, MatrixStack var3) {
        float var6 = MathHelper.sin(MathHelper.sqrt(var2) * (float) Math.PI);
        var3.translate(0.48F, -0.55F, -0.71999997F);
        var3.translate(0.0, var6 * -0.2F, 0.0);
        this.rotate(77.0F, 0.0F, 1.0F, 0.0F, var3);
        this.rotate(-10.0F, 0.0F, 0.0F, 1.0F, var3);
        this.rotate(-80.0F, 1.0F, 0.0F, 0.0F, var3);
        float var7 = 1.2F;
        var3.scale(var7, var7, var7);
    }
}
