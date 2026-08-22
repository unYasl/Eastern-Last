package com.eastern.gui.mainmenu.background;

import com.eastern.Eastern;
import com.eastern.gui.mainmenu.TitleRenderer;
import com.eastern.util.ColorUtils;
import com.eastern.util.font.Icon;
import com.eastern.util.font.SkiaFontManager;
import com.eastern.util.skia.SkiaRenderer;
import com.eastern.util.video.VideoPlaybackUtil;
import io.github.humbleui.skija.*;
import io.github.humbleui.types.RRect;
import io.github.humbleui.types.Rect;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static com.eastern.util.MathUtil.lerp;
import static com.eastern.util.UiMathUtil.*;

public class BackgroundSelectionOverlay {

    private static final float ANIM_DURATION_OPEN = 0.5f;
    private static final float ANIM_DURATION_CLOSE = 0.35f;

    private static final float PADDING = 20f;
    private static final float COLUMNS = 3;
    private static final float ASPECT_RATIO = 16f / 9f;
    private static final float GAP = 15f;

    private static final float MAX_WIDTH = 920f;
    private static final float MAX_HEIGHT = 650f;

    private static final Map<String, Image> THUMBNAIL_CACHE = new ConcurrentHashMap<>();
    private final ExecutorService loadingExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger reloadToken = new AtomicInteger(0);
    private volatile String lastSignature = "";

    private boolean isOpen = false;
    private boolean isClosing = false;
    private long stateChangeTime = 0;

    private float scrollY = 0f;
    private float targetScrollY = 0f;
    private float maxScroll = 0f;

    private final List<ImageEntry> images = new ArrayList<>();
    private ImageEntry defaultEntry;

    private Rect closeButtonRect;
    private Rect uploadRect;
    private final Paint fillPaint = new Paint();
    private final Paint strokePaint = new Paint();

    private final TitleRenderer renderer;

    public BackgroundSelectionOverlay(TitleRenderer renderer) {
        this.renderer = renderer;
        fillPaint.setAntiAlias(true);
        strokePaint.setAntiAlias(true);
        strokePaint.setMode(PaintMode.STROKE);
        BackgroundManager.init();
    }

    public void open() {
        isOpen = true;
        isClosing = false;
        stateChangeTime = System.currentTimeMillis();
        ensureImagesLoaded();
        targetScrollY = 0f;
        scrollY = 0f;
    }

    public void close() {
        if (!isOpen) return;
        isClosing = true;
        stateChangeTime = System.currentTimeMillis();
    }

    public boolean isActive() {
        return isOpen;
    }

    private float getAnimationProgress() {
        long now = System.currentTimeMillis();
        float duration = isClosing ? ANIM_DURATION_CLOSE : ANIM_DURATION_OPEN;
        float progress = (now - stateChangeTime) / (duration * 1000f);

        if (isClosing && progress >= 1f) {
            isOpen = false;
            isClosing = false;
            return 0f;
        }

        return isClosing ? 1f - easeOutCubic(clamp01(progress)) : easeOutCubic(clamp01(progress));
    }

    private void ensureImagesLoaded() {
        String signature = buildBackgroundSignature();
        if (!signature.equals(lastSignature) || (defaultEntry == null && images.isEmpty())) {
            reloadImages(signature);
        }
    }

    private String buildBackgroundSignature() {
        StringBuilder signature = new StringBuilder(256);

        File def = BackgroundManager.DEFAULT_BG;
        if (def.exists()) {
            signature.append(def.getAbsolutePath())
                    .append('|')
                    .append(def.lastModified())
                    .append('|')
                    .append(def.length())
                    .append(';');
        }

        List<File> files = BackgroundManager.getAvailableBackgrounds();
        files.sort(Comparator.comparing(File::getAbsolutePath));
        for (File file : files) {
            signature.append(file.getAbsolutePath())
                    .append('|')
                    .append(file.lastModified())
                    .append('|')
                    .append(file.length())
                    .append(';');
        }

        return signature.toString();
    }

    private void reloadImages(String signature) {
        int token = reloadToken.incrementAndGet();

        CompletableFuture.runAsync(() -> {
            ImageEntry nextDefault = null;
            List<ImageEntry> nextImages = new ArrayList<>();

            File def = BackgroundManager.DEFAULT_BG;
            if (def.exists()) {
                Image thumb = getOrLoadThumbnail(def);
                if (thumb != null) {
                    nextDefault = new ImageEntry(def, "Default", thumb);
                }
            }

            List<File> files = BackgroundManager.getAvailableBackgrounds();
            files.sort(Comparator.comparing(File::getAbsolutePath));
            for (File f : files) {
                Image thumb = getOrLoadThumbnail(f);
                if (thumb != null) {
                    nextImages.add(new ImageEntry(f, f.getName(), thumb));
                }
            }

            ImageEntry finalDefault = nextDefault;
            List<ImageEntry> finalImages = nextImages;
            MinecraftClient.getInstance().execute(() -> {
                if (token != reloadToken.get()) return;
                defaultEntry = finalDefault;
                images.clear();
                images.addAll(finalImages);
                lastSignature = signature;
            });
        }, loadingExecutor);
    }

    private Image getOrLoadThumbnail(File file) {
        String key = file.getAbsolutePath() + "_" + file.lastModified();
        if (THUMBNAIL_CACHE.containsKey(key)) {
            return THUMBNAIL_CACHE.get(key);
        }

        try {
            Image thumb;

            if (VideoPlaybackUtil.isVideoFile(file)) {
                thumb = VideoPlaybackUtil.loadVideoThumbnail(file);
            } else {
                byte[] data = Files.readAllBytes(file.toPath());
                Image full = Image.makeDeferredFromEncodedBytes(data);
                if (full == null) return null;

                float targetW = 320f;
                float scale = targetW / full.getWidth();
                float targetH = full.getHeight() * scale;

                ImageInfo info = ImageInfo.makeN32Premul((int) targetW, (int) targetH);
                try (Surface surface = Surface.makeRaster(info)) {
                    Canvas c = surface.getCanvas();
                    c.drawImageRect(full, Rect.makeWH(full.getWidth(), full.getHeight()),
                            Rect.makeWH(targetW, targetH),
                            SamplingMode.LINEAR, null, true);

                    thumb = surface.makeImageSnapshot();
                    full.close();
                }
            }

            if (thumb != null) {
                THUMBNAIL_CACHE.put(key, thumb);
            }
            return thumb;
        } catch (Exception e) {
            Eastern.logger.error("Failed to load background thumbnail: {}", file.getName(), e);
            return null;
        }
    }

    public void render(Canvas canvas, float width, float height, double mouseX, double mouseY, float delta) {
        if (!isOpen) return;

        float anim = getAnimationProgress();
        if (anim <= 0.001f && isClosing) return;

        fillPaint.setColor(ColorUtils.applyAlpha(0xFF000000, 0.4f * anim));
        canvas.drawRect(Rect.makeWH(width, height), fillPaint);

        float popupW = Math.min(MAX_WIDTH, width - 80f);
        float popupH = Math.min(MAX_HEIGHT, height - 80f);

        float popupX = (width - popupW) / 2f;
        float popupY = (height - popupH) / 2f + (1f - anim) * 50f;

        float scale = 0.95f + 0.05f * anim;
        canvas.save();
        canvas.translate(width / 2f, height / 2f);
        canvas.scale(scale, scale);
        canvas.translate(-width / 2f, -height / 2f);

        RRect popupShape = RRect.makeXYWH(popupX, popupY, popupW, popupH, 16f);

        float popupBgAlpha = 0.95f * anim;
        fillPaint.setColor(ColorUtils.applyAlpha(0xFF15151A, popupBgAlpha));
        canvas.drawRRect(popupShape, fillPaint);

        strokePaint.setColor(ColorUtils.applyAlpha(0xFF333333, anim));
        strokePaint.setStrokeWidth(1f);
        canvas.drawRRect(popupShape, strokePaint);

        Font titleFont = SkiaFontManager.getMedium(34f);
        if (titleFont != null) {
            SkiaRenderer.drawString(canvas, "Select Background", popupX + 24f, popupY + 52f, titleFont,
                    ColorUtils.applyAlpha(0xFFFFFFFF, anim));
        }

        float closeSize = 48f;
        float closeX = popupX + popupW - closeSize - 24f;
        float closeY = popupY + 20f;
        closeButtonRect = Rect.makeXYWH(closeX, closeY, closeSize, closeSize);

        boolean hoverClose = closeButtonRect.contains((float) mouseX, (float) mouseY);

        if (hoverClose) {
            fillPaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, 0.1f * anim));
            canvas.drawOval(closeButtonRect, fillPaint);
        }

        int iconColor = ColorUtils.applyAlpha(0xFFE2E2E2, anim);
        SkiaRenderer.drawCenteredString(canvas, Icon.CLOSE, closeX + closeSize / 2f, closeY + closeSize / 2f,
                SkiaFontManager.getIcon(24f), iconColor);

        float contentX = popupX + 24f;
        float contentY = popupY + 80f;
        float contentW = popupW - 48f;
        float contentH = popupH - 104f;

        float rawItemW = (contentW - (COLUMNS - 1) * GAP) / COLUMNS;
        float itemW = Math.max(1f, (float) Math.floor(rawItemW));
        float itemH = Math.max(1f, (float) Math.floor(itemW / ASPECT_RATIO));

        int totalItems = 1 + images.size() + 1;
        int rows = (int) Math.ceil((double) totalItems / COLUMNS);
        float totalContentHeight = rows * itemH + (rows - 1) * GAP + PADDING * 2;

        maxScroll = Math.max(0, totalContentHeight - contentH);
        scrollY = lerp(delta * 15f, scrollY, targetScrollY);

        canvas.save();
        canvas.clipRRect(RRect.makeXYWH(contentX, contentY, contentW, contentH, 4f), true);
        canvas.translate(contentX, contentY - scrollY + PADDING);

        drawGridItem(canvas, defaultEntry, 0, itemW, itemH, anim, mouseX - contentX, mouseY - (contentY - scrollY + PADDING));

        for (int i = 0; i < images.size(); i++) {
            drawGridItem(canvas, images.get(i), i + 1, itemW, itemH, anim, mouseX - contentX, mouseY - (contentY - scrollY + PADDING));
        }

        int uploadIndex = 1 + images.size();
        drawUploadButton(canvas, uploadIndex, itemW, itemH, anim, mouseX - contentX, mouseY - (contentY - scrollY + PADDING));

        canvas.restore();
        canvas.restore();
    }

    private void drawGridItem(Canvas canvas, ImageEntry entry, int index, float w, float h, float alpha, double localMx, double localMy) {
        if (entry == null) return;

        int columns = (int) COLUMNS;
        int row = index / columns;
        int col = index % columns;
        float x = (float) Math.round(col * (w + GAP));
        float y = (float) Math.round(row * (h + GAP));
        float iw = Math.max(1f, Math.round(w));
        float ih = Math.max(1f, Math.round(h));

        Rect itemRect = Rect.makeXYWH(x, y, iw, ih);
        boolean hover = itemRect.contains((float) localMx, (float) localMy);
        boolean selected = isSelected(entry);

        entry.rect = itemRect;

        canvas.save();
        canvas.clipRRect(RRect.makeXYWH(x, y, iw, ih, 8f), true);

        if (entry.image != null) {
            float srcW = entry.image.getWidth();
            float srcH = entry.image.getHeight();
            float dstW = iw;
            float dstH = ih;

            float wscale = Math.max(dstW / srcW, dstH / srcH);

            float cropW = dstW / wscale;
            float cropH = dstH / wscale;
            float cropX = (srcW - cropW) / 2f;
            float cropY = (srcH - cropH) / 2f;

            fillPaint.setColor(0xFFFFFFFF);
            fillPaint.setAlphaf(alpha);

            canvas.drawImageRect(entry.image,
                    Rect.makeXYWH(cropX, cropY, cropW, cropH),
                    itemRect,
                    SamplingMode.LINEAR, fillPaint, true);
        } else {
            fillPaint.setColor(ColorUtils.applyAlpha(0xFF333333, alpha));
            canvas.drawRect(itemRect, fillPaint);
        }

        if (selected) {
            strokePaint.setColor(ColorUtils.applyAlpha(0xFFBB86FC, alpha));
            strokePaint.setStrokeWidth(3f);
            canvas.drawRRect(RRect.makeXYWH(x + 1.5f, y + 1.5f, iw - 3f, ih - 3f, 8f), strokePaint);
        } else if (hover) {
            fillPaint.setColor(ColorUtils.applyAlpha(0xFFFFFFFF, 0.1f * alpha));
            canvas.drawRect(itemRect, fillPaint);
        }

        fillPaint.setColor(ColorUtils.applyAlpha(0xCC000000, alpha));
        canvas.drawRect(Rect.makeXYWH(x, y + ih - 24f, iw, 24f), fillPaint);

        Font labelFont = SkiaFontManager.getRegular(12f);
        if (labelFont != null) {
            String displayName = entry.isVideo ? "\u25B6 " + entry.name : entry.name;
            SkiaRenderer.drawString(canvas, displayName, x + 8f, y + ih - 8f, labelFont, ColorUtils.applyAlpha(0xFFDDDDDD, alpha));
        }

        canvas.restore();
    }

    private void drawUploadButton(Canvas canvas, int index, float w, float h, float alpha, double localMx, double localMy) {
        int columns = (int) COLUMNS;
        int row = index / columns;
        int col = index % columns;
        float x = (float) Math.round(col * (w + GAP));
        float y = (float) Math.round(row * (h + GAP));
        float iw = Math.max(1f, Math.round(w));
        float ih = Math.max(1f, Math.round(h));

        uploadRect = Rect.makeXYWH(x, y, iw, ih);
        boolean hover = uploadRect.contains((float) localMx, (float) localMy);

        fillPaint.setColor(ColorUtils.applyAlpha(hover ? 0xFF383838 : 0xFF252525, alpha));
        canvas.drawRRect(RRect.makeXYWH(x, y, iw, ih, 8f), fillPaint);

        strokePaint.setColor(ColorUtils.applyAlpha(hover ? 0xFFBB86FC : 0xFF555555, alpha));
        strokePaint.setStrokeWidth(2f);
        canvas.drawRRect(RRect.makeXYWH(x, y, iw, ih, 8f), strokePaint);

        float iconSize = 40f;

        SkiaRenderer.drawCenteredString(canvas, Icon.ADD,
                x + iw / 2f,
                y + ih / 2f,
                SkiaFontManager.getIcon(iconSize),
                ColorUtils.applyAlpha(hover ? 0xFFFFFFFF : 0xFF888888, alpha)
        );
    }

    private boolean isSelected(ImageEntry entry) {
        File current = BackgroundManager.getCurrentBackground();
        if (current.equals(BackgroundManager.DEFAULT_BG) && entry == defaultEntry) return true;
        return entry.file.getAbsolutePath().equals(current.getAbsolutePath());
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!isOpen) return false;

        if (closeButtonRect != null && closeButtonRect.contains((float) mouseX, (float) mouseY)) {
            close();
            return true;
        }

        return checkGridClick(mouseX, mouseY);
    }

    private boolean checkGridClick(double mx, double my) {
        MinecraftClient client = MinecraftClient.getInstance();
        float width = client.getWindow().getFramebufferWidth();
        float height = client.getWindow().getFramebufferHeight();

        float popupW = Math.min(MAX_WIDTH, width - 80f);
        float popupH = Math.min(MAX_HEIGHT, height - 80f);
        float popupX = (width - popupW) / 2f;
        float popupY = (height - popupH) / 2f;

        float contentX = popupX + 24f;
        float contentY = popupY + 80f;
        float contentW = popupW - 48f;
        float contentH = popupH - 104f;

        if (mx < contentX || mx > contentX + contentW || my < contentY || my > contentY + contentH) {
            return true;
        }

        float localMx = (float) mx - contentX;
        float localMy = (float) my - (contentY - scrollY + PADDING);

        if (defaultEntry != null && defaultEntry.rect != null && defaultEntry.rect.contains(localMx, localMy)) {
            selectImage(defaultEntry);
            return true;
        }

        for (ImageEntry entry : images) {
            if (entry.rect != null && entry.rect.contains(localMx, localMy)) {
                selectImage(entry);
                return true;
            }
        }

        if (uploadRect != null && uploadRect.contains(localMx, localMy)) {
            uploadImage();
            return true;
        }

        return true;
    }

    private void selectImage(ImageEntry entry) {
        BackgroundManager.setCurrentBackground(entry.file);
        renderer.reloadBackground();
    }

    private void uploadImage() {
        new Thread(() -> {
            try {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer filters = stack.mallocPointer(4);
                    filters.put(stack.UTF8("*.png"));
                    filters.put(stack.UTF8("*.jpg"));
                    filters.put(stack.UTF8("*.jpeg"));
                    filters.put(stack.UTF8("*.mp4"));
                    filters.flip();

                    String path = TinyFileDialogs.tinyfd_openFileDialog("Select Background", "", filters, "Image/Video Files", false);
                    if (path != null) {
                        File source = new File(path);
                        if (source.exists()) {
                            File destDir = BackgroundManager.getBackgroundsDir();
                            if (!destDir.exists()) destDir.mkdirs();

                            File dest = new File(destDir, source.getName());
                            Files.copy(source.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);

                            MinecraftClient.getInstance().execute(this::ensureImagesLoaded);
                        }
                    }
                }
            } catch (Exception e) {
                Eastern.logger.error("Failed to upload background", e);
            }
        }).start();
    }

    public boolean mouseScrolled(double amount) {
        if (!isOpen) return false;
        targetScrollY = Math.max(0, Math.min(maxScroll, targetScrollY - (float) amount * 60f));
        return true;
    }

    private static class ImageEntry {
        File file;
        String name;
        Image image;
        Rect rect;
        boolean isVideo;

        ImageEntry(File file, String name, Image thumb) {
            this.file = file;
            this.name = name;
            this.image = thumb;
            this.isVideo = VideoPlaybackUtil.isVideoFile(file);
        }
    }
}
