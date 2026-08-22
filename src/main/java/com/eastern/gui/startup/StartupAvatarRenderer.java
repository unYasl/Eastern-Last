package com.eastern.gui.startup;

import com.eastern.Eastern;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;

import static com.eastern.util.ColorUtils.brighter;
import static com.eastern.util.ColorUtils.darker;
import static com.eastern.util.UiMathUtil.*;

final class StartupAvatarRenderer {

    private static final float CARD_WIDTH = 460f;
    private static final float CARD_HEIGHT = 580f;
    private static final float AVATAR_PREVIEW_RADIUS = 100f;
    private static final float BUTTON_HEIGHT = 52f;

    private Image sourceImage;
    private float cropScale = 1.0f;
    private float cropX = 0f;
    private float cropY = 0f;
    private boolean isDragging = false;
    private float lastMouseX, lastMouseY;

    private float uploadBtnX, uploadBtnY, uploadBtnW;
    private float doneBtnX, doneBtnY, doneBtnW;
    private float cardX, cardY;

    private boolean isPickerOpen = false;

    private final Paint solidFillPaint = new Paint();
    private final Paint strokePaint = new Paint();

    {
        solidFillPaint.setAntiAlias(true);
        strokePaint.setMode(PaintMode.STROKE);
        strokePaint.setAntiAlias(true);
    }

    void reset() {
        if (sourceImage != null) {
            sourceImage.close();
            sourceImage = null;
        }
        cropScale = 1.0f;
        cropX = 0f;
        cropY = 0f;
        isDragging = false;
        isPickerOpen = false;
    }

    void render(Canvas canvas, float width, float height, float alpha,
                float xOffset, String username, double mouseX, double mouseY) {
        float animProgress = easeOutQuart(alpha);
        float cardOffsetY = (1f - animProgress) * 60f;
        float contentAlpha = clamp01((alpha - 0.2f) * 1.25f);

        if (isDragging && sourceImage != null && !sourceImage.isClosed()) {
            float dx = (float) mouseX - lastMouseX;
            float dy = (float) mouseY - lastMouseY;
            cropX += dx;
            cropY += dy;
            lastMouseX = (float) mouseX;
            lastMouseY = (float) mouseY;
        }

        SkiaRenderer.drawRect(canvas, 0, 0, width, height, ColorUtils.applyAlpha(0xFF000000, 0.5f * alpha));

        cardX = (width - CARD_WIDTH) / 2f + xOffset;
        cardY = (height - CARD_HEIGHT) / 2f + cardOffsetY;

        if (alpha > 0.01f) {
            try (Paint shadowPaint = new Paint();
                 ImageFilter blur = ImageFilter.makeBlur(40f, 40f, FilterTileMode.DECAL)) {
                shadowPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.3f * alpha));
                shadowPaint.setImageFilter(blur);
                canvas.drawRRect(RRect.makeXYWH(cardX + 15, cardY + 25, CARD_WIDTH - 30, CARD_HEIGHT - 20, 24f), shadowPaint);
            }
        }

        solidFillPaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, alpha));
        canvas.drawRRect(RRect.makeXYWH(cardX, cardY, CARD_WIDTH, CARD_HEIGHT, 24f), solidFillPaint);

        if (contentAlpha <= 0.01f) return;

        float centerX = cardX + CARD_WIDTH / 2f;
        float currentY = cardY + 60f;

        Font titleFont = SkiaFontManager.getMedium(28f);
        if (titleFont != null) {
            SkiaRenderer.drawCenteredString(canvas, "Setup Avatar", centerX, currentY, titleFont,
                    ColorUtils.applyAlpha(0xFF0F172A, contentAlpha));
        }

        Font tipFont = SkiaFontManager.getRegular(14f);
        if (tipFont != null) {
            String tipText = (sourceImage == null) ? "Choose an image to customize your look" : "Drag to move | Scroll to zoom";
            SkiaRenderer.drawCenteredString(canvas, tipText, centerX, currentY + 35f, tipFont,
                    ColorUtils.applyAlpha(0xFF64748B, contentAlpha));
        }

        float previewCenterY = cardY + 230f;

        solidFillPaint.setColor(ColorUtils.applyAlpha(0xFFF8FAFC, contentAlpha));
        canvas.drawCircle(centerX, previewCenterY, AVATAR_PREVIEW_RADIUS + 10f, solidFillPaint);

        canvas.save();
        float diameter = AVATAR_PREVIEW_RADIUS * 2;
        RRect circleClip = RRect.makeXYWH(
                centerX - AVATAR_PREVIEW_RADIUS, previewCenterY - AVATAR_PREVIEW_RADIUS,
                diameter, diameter, AVATAR_PREVIEW_RADIUS);
        canvas.clipRRect(circleClip, true);

        SkiaRenderer.drawRect(canvas,
                centerX - AVATAR_PREVIEW_RADIUS, previewCenterY - AVATAR_PREVIEW_RADIUS,
                diameter, diameter, ColorUtils.applyAlpha(0xFFE2E8F0, contentAlpha));

        if (sourceImage != null && !sourceImage.isClosed()) {
            canvas.translate(centerX + cropX, previewCenterY + cropY);
            canvas.scale(cropScale, cropScale);
            float imgW = sourceImage.getWidth(), imgH = sourceImage.getHeight();
            canvas.drawImageRect(sourceImage, Rect.makeWH(imgW, imgH),
                    Rect.makeXYWH(-imgW / 2f, -imgH / 2f, imgW, imgH),
                    SamplingMode.CATMULL_ROM, null, true);
        } else if (titleFont != null) {
            Font initialFont = SkiaFontManager.getMedium(72f);
            String initial = username.isEmpty() ? "?" : username.substring(0, 1).toUpperCase();
            SkiaRenderer.drawCenteredString(canvas, initial, centerX + 2, previewCenterY + 24,
                    initialFont != null ? initialFont : titleFont, ColorUtils.applyAlpha(0xFFCBD5E1, contentAlpha));
            SkiaRenderer.drawCenteredString(canvas, initial, centerX, previewCenterY + 22,
                    initialFont != null ? initialFont : titleFont, ColorUtils.applyAlpha(0xFF94A3B8, contentAlpha));
        }
        canvas.restore();

        strokePaint.setStrokeWidth(6f);
        strokePaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, contentAlpha));
        canvas.drawCircle(centerX, previewCenterY, AVATAR_PREVIEW_RADIUS, strokePaint);

        strokePaint.setStrokeWidth(2f);
        int ringColor = (sourceImage != null) ? StartupLoadingRenderer.getAccentColor() : 0xFFCBD5E1;
        strokePaint.setColor(ColorUtils.applyAlpha(ringColor, contentAlpha * 0.8f));
        canvas.drawCircle(centerX, previewCenterY, AVATAR_PREVIEW_RADIUS, strokePaint);

        float btnMargin = 50f;
        float btnWidth = CARD_WIDTH - btnMargin * 2;
        float btnRadius = 14f;

        uploadBtnX = cardX + btnMargin;
        uploadBtnY = cardY + 390f;
        uploadBtnW = btnWidth;

        boolean uploadHover = isInsidePositiveRect(mouseX, mouseY, uploadBtnX, uploadBtnY, uploadBtnW, BUTTON_HEIGHT);
        int uploadBgColor = uploadHover ? 0xFFF1F5F9 : 0xFFFFFFFF;
        int uploadBorderColor = uploadHover ? 0xFF64748B : 0xFFE2E8F0;
        int uploadTextColor = uploadHover ? 0xFF334155 : 0xFF64748B;

        SkiaRenderer.drawRRect(canvas, uploadBtnX, uploadBtnY, uploadBtnW, BUTTON_HEIGHT, btnRadius,
                ColorUtils.applyAlpha(uploadBgColor, contentAlpha));

        strokePaint.setStrokeWidth(1.5f);
        strokePaint.setColor(ColorUtils.applyAlpha(uploadBorderColor, contentAlpha));
        canvas.drawRRect(RRect.makeXYWH(uploadBtnX, uploadBtnY, uploadBtnW, BUTTON_HEIGHT, btnRadius), strokePaint);

        String uploadText = (sourceImage == null) ? "Select Image" : "Change Image";
        SkiaRenderer.drawCenteredString(canvas, uploadText,
                uploadBtnX + uploadBtnW / 2f, uploadBtnY + BUTTON_HEIGHT / 2f + 5f,
                SkiaFontManager.getMedium(15f), ColorUtils.applyAlpha(uploadTextColor, contentAlpha));

        doneBtnX = cardX + btnMargin;
        doneBtnY = cardY + 465f;
        doneBtnW = btnWidth;

        boolean doneHover = isInsidePositiveRect(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, BUTTON_HEIGHT);
        int accentColor = StartupLoadingRenderer.getAccentColor();

        if (doneHover && contentAlpha > 0.9f) {
            try (Paint glowPaint = new Paint();
                 ImageFilter glowBlur = ImageFilter.makeBlur(15f, 15f, FilterTileMode.DECAL)) {
                glowPaint.setColor(ColorUtils.applyAlpha(accentColor, 0.4f * contentAlpha));
                glowPaint.setImageFilter(glowBlur);
                canvas.drawRRect(RRect.makeXYWH(doneBtnX + 5, doneBtnY + 8, doneBtnW - 10, BUTTON_HEIGHT - 10, btnRadius), glowPaint);
            }
        }

        try (Paint btnPaint = new Paint()) {
            int col1 = doneHover ? brighter(accentColor, 1.1f) : accentColor;
            int col2 = doneHover ? accentColor : darker(accentColor, 0.9f);
            btnPaint.setShader(Shader.makeLinearGradient(
                    doneBtnX, doneBtnY, doneBtnX, doneBtnY + BUTTON_HEIGHT,
                    new int[]{col1, col2}, new float[]{0f, 1f}));
            btnPaint.setAntiAlias(true);
            btnPaint.setAlphaf(contentAlpha);
            canvas.drawRRect(RRect.makeXYWH(doneBtnX, doneBtnY, doneBtnW, BUTTON_HEIGHT, btnRadius), btnPaint);
        }

        SkiaRenderer.drawCenteredString(canvas, "Complete Setup",
                doneBtnX + doneBtnW / 2f, doneBtnY + BUTTON_HEIGHT / 2f + 5f,
                SkiaFontManager.getMedium(16f), ColorUtils.applyAlpha(0xFFFFFFFF, contentAlpha));
    }

    boolean handleMouseClick(double mouseX, double mouseY, int button, String username) {
        if (button == 0) {
            if (isInsidePositiveRect(mouseX, mouseY, uploadBtnX, uploadBtnY, uploadBtnW, BUTTON_HEIGHT)) {
                openFilePicker();
                return false;
            }
            if (isInsidePositiveRect(mouseX, mouseY, doneBtnX, doneBtnY, doneBtnW, BUTTON_HEIGHT)) {
                saveAvatar(username);
                return true;
            }
            float centerX = cardX + CARD_WIDTH / 2f;
            float previewCenterY = cardY + 230f;
            double dist = Math.sqrt(Math.pow(mouseX - centerX, 2) + Math.pow(mouseY - previewCenterY, 2));
            if (dist <= AVATAR_PREVIEW_RADIUS && sourceImage != null) {
                isDragging = true;
                lastMouseX = (float) mouseX;
                lastMouseY = (float) mouseY;
                return false;
            }
        }
        return false;
    }

    void handleMouseRelease(int button) {
        if (button == 0) isDragging = false;
    }

    void handleScroll(double amount) {
        if (sourceImage != null) {
            float factor = amount > 0 ? 1.1f : 1f / 1.1f;
            cropScale = Math.max(0.1f, cropScale * factor);
        }
    }

    private void openFilePicker() {
        if (isPickerOpen) return;
        isPickerOpen = true;

        new Thread(() -> {
            try {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer filters = stack.mallocPointer(3);
                    filters.put(stack.UTF8("*.png"));
                    filters.put(stack.UTF8("*.jpg"));
                    filters.put(stack.UTF8("*.jpeg"));
                    filters.flip();

                    String path = TinyFileDialogs.tinyfd_openFileDialog("Select Avatar", "", filters, "Image Files", false);
                    if (path != null) {
                        byte[] bytes = Files.readAllBytes(new File(path).toPath());
                        MinecraftClient.getInstance().execute(() -> {
                            try {
                                if (sourceImage != null && !sourceImage.isClosed()) sourceImage.close();
                                sourceImage = Image.makeDeferredFromEncodedBytes(bytes);
                                if (sourceImage != null) {
                                    cropScale = AVATAR_PREVIEW_RADIUS * 2 / Math.min(sourceImage.getWidth(), sourceImage.getHeight());
                                    cropX = 0;
                                    cropY = 0;
                                }
                            } catch (Exception ignored) {
                            }
                        });
                    }
                }
            } catch (Exception e) {
                Eastern.logger.error("Error opening file picker", e);
            } finally {
                isPickerOpen = false;
            }
        }, "Eastern-Avatar-Picker").start();
    }

    private void saveAvatar(String username) {
        try {
            int size = 256;
            try (Surface surface = Surface.makeRaster(ImageInfo.makeN32Premul(size, size))) {
                Canvas c = surface.getCanvas();
                c.clear(0x00000000);
                c.clipRRect(RRect.makeXYWH(0, 0, size, size, size / 2f), true);

                if (sourceImage != null && !sourceImage.isClosed()) {
                    float ratio = (size / 2f) / AVATAR_PREVIEW_RADIUS;
                    c.translate(size / 2f, size / 2f);
                    c.scale(ratio, ratio);
                    c.translate(cropX, cropY);
                    c.scale(cropScale, cropScale);
                    float imgW = sourceImage.getWidth(), imgH = sourceImage.getHeight();
                    c.drawImageRect(sourceImage, Rect.makeWH(imgW, imgH),
                            Rect.makeXYWH(-imgW / 2f, -imgH / 2f, imgW, imgH),
                            SamplingMode.CATMULL_ROM, null, true);
                } else {
                    c.drawColor(0xFFE2E8F0);
                }

                try (Image snapshot = surface.makeImageSnapshot();
                     Data data = EncoderPNG.encode(snapshot)) {
                    if (data != null) {
                        byte[] bytes = data.getBytes();
                        java.nio.file.Path cacheDir = Paths.get(
                                MinecraftClient.getInstance().runDirectory.getAbsolutePath(),
                                "Eastern", "Cache", "Avatars");
                        if (!Files.exists(cacheDir)) Files.createDirectories(cacheDir);
                        try (FileOutputStream fos = new FileOutputStream(cacheDir.resolve(username + ".png").toFile())) {
                            fos.write(bytes);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Eastern.logger.error("Failed to save avatar", e);
        }
    }
}
