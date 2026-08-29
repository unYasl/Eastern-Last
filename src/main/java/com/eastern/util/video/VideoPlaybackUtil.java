package com.eastern.util.video;

import com.eastern.Eastern;
import io.github.humbleui.skija.ColorAlphaType;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.Image;
import io.github.humbleui.skija.ImageInfo;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;

import java.io.File;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

// FFmpeg 解视频帧转 Skia 图片，主菜单的背景视频播放就靠它
public final class VideoPlaybackUtil implements AutoCloseable {
    private static final int MAX_DECODE_WIDTH = 1280;
    private static final int MAX_DECODE_HEIGHT = 720;
    private static final int MIN_DECODE_WIDTH = 320;
    private static final int MIN_DECODE_HEIGHT = 180;
    private static final int THUMB_WIDTH = 320;
    private static final int THUMB_HEIGHT = 180;

    private final AtomicReference<RawFrame> latestFrame = new AtomicReference<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private final ExecutorService decodeExecutor;
    private volatile Future<?> decodeTask;
    private volatile FFmpegFrameGrabber grabber;
    private volatile File sourceFile;
    private volatile int decodeWidth = MAX_DECODE_WIDTH;
    private volatile int decodeHeight = MAX_DECODE_HEIGHT;

    static {
        avutil.av_log_set_level(avutil.AV_LOG_QUIET);
    }

    public VideoPlaybackUtil() {
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "Eastern-VideoDecoder");
            thread.setDaemon(true);
            return thread;
        };
        decodeExecutor = Executors.newSingleThreadExecutor(factory);
    }

    public synchronized void play(File file, int viewportWidth, int viewportHeight) {
        if (closed.get()) return;
        if (file == null || !file.exists() || !isVideoFile(file)) {
            stop();
            return;
        }

        int[] decodeSize = computeDecodeSize(viewportWidth, viewportHeight);
        decodeWidth = decodeSize[0];
        decodeHeight = decodeSize[1];
        sourceFile = file;

        stopInternal(false);
        running.set(true);
        decodeTask = decodeExecutor.submit(this::decodeLoop);
    }

    public synchronized void ensureDecodeSize(int viewportWidth, int viewportHeight) {
        if (!running.get() || sourceFile == null) return;

        int[] decodeSize = computeDecodeSize(viewportWidth, viewportHeight);
        if (Math.abs(decodeSize[0] - decodeWidth) < 96 && Math.abs(decodeSize[1] - decodeHeight) < 96) {
            return;
        }

        play(sourceFile, viewportWidth, viewportHeight);
    }

    public synchronized void stop() {
        stopInternal(true);
    }

    public RawFrame pollLatestFrame() {
        return latestFrame.getAndSet(null);
    }

    public boolean isRunning() {
        return running.get();
    }

    private void decodeLoop() {
        File file = sourceFile;
        if (file == null || !file.exists()) {
            running.set(false);
            return;
        }

        FFmpegFrameGrabber localGrabber = null;
        try {
            localGrabber = new FFmpegFrameGrabber(file);
            configureGrabber(localGrabber, decodeWidth, decodeHeight);
            localGrabber.start();
            grabber = localGrabber;

            while (running.get() && !Thread.currentThread().isInterrupted()) {
                Frame frame = localGrabber.grabImage();
                if (frame == null) {
                    localGrabber.setTimestamp(0L);
                    continue;
                }

                RawFrame rawFrame = toRawFrame(frame);
                if (rawFrame != null) {
                    latestFrame.set(rawFrame);
                }
            }
        } catch (Exception e) {
            if (running.get()) {
                Eastern.logger.error("Video decoder failed for {}", file.getName(), e);
            }
        } finally {
            running.set(false);
            if (grabber == localGrabber) {
                grabber = null;
            }
            closeGrabber(localGrabber);
        }
    }

    private synchronized void stopInternal(boolean clearSource) {
        running.set(false);

        Future<?> task = decodeTask;
        decodeTask = null;
        if (task != null) {
            try {
                task.get(1_500L, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                task.cancel(true);
            } catch (Exception ignored) {
            }
        }
        latestFrame.set(null);

        if (clearSource) {
            sourceFile = null;
        }
    }

    private static void configureGrabber(FFmpegFrameGrabber grabber, int width, int height) {
        grabber.setAudioChannels(0);
        grabber.setPixelFormat(avutil.AV_PIX_FMT_RGBA);
        grabber.setOption("threads", "auto");
        grabber.setOption("flags2", "+fast");
        grabber.setOption("fflags", "+genpts");
        grabber.setOption("preset", "ultrafast");

        if (width > 0) {
            grabber.setImageWidth(toEven(width));
        }
        if (height > 0) {
            grabber.setImageHeight(toEven(height));
        }
    }

    private static RawFrame toRawFrame(Frame frame) {
        if (frame == null || frame.image == null || frame.image.length == 0) {
            return null;
        }
        if (frame.imageWidth <= 0 || frame.imageHeight <= 0) {
            return null;
        }

        Buffer raw = frame.image[0];
        if (!(raw instanceof ByteBuffer buffer)) {
            return null;
        }

        int width = frame.imageWidth;
        int height = frame.imageHeight;
        int channels = frame.imageChannels;
        if (channels <= 0 && frame.imageStride > 0 && width > 0) {
            channels = Math.max(1, frame.imageStride / width);
        }
        if (channels != 1 && channels != 3 && channels != 4) {
            channels = 4;
        }
        int srcRowBytes = width * channels;
        int stride = srcRowBytes;
        if (frame.imageStride > 0) {
            stride = frame.imageStride;
        }
        if (stride < srcRowBytes) {
            stride = srcRowBytes;
        }

        ByteBuffer src = buffer.duplicate();
        byte[] dst = new byte[width * height * 4];

        if (channels == 4) {
            int rowBytes = width * 4;
            for (int y = 0; y < height; y++) {
                int srcPos = y * stride;
                int dstPos = y * rowBytes;
                if ((long) srcPos + rowBytes > src.limit()) {
                    return null;
                }
                src.position(srcPos);
                src.get(dst, dstPos, rowBytes);
            }
            return new RawFrame(dst, width, height);
        }

        for (int y = 0; y < height; y++) {
            int srcPos = y * stride;
            if ((long) srcPos + srcRowBytes > src.limit()) {
                return null;
            }

            for (int x = 0; x < width; x++) {
                int pixelSrc = srcPos + x * channels;
                int pixelDst = (y * width + x) * 4;

                if (channels == 3) {
                    byte r = src.get(pixelSrc);
                    byte g = src.get(pixelSrc + 1);
                    byte b = src.get(pixelSrc + 2);
                    dst[pixelDst] = r;
                    dst[pixelDst + 1] = g;
                    dst[pixelDst + 2] = b;
                    dst[pixelDst + 3] = (byte) 0xFF;
                } else {
                    byte v = src.get(pixelSrc);
                    dst[pixelDst] = v;
                    dst[pixelDst + 1] = v;
                    dst[pixelDst + 2] = v;
                    dst[pixelDst + 3] = (byte) 0xFF;
                }
            }
        }
        return new RawFrame(dst, width, height);
    }

    public static Image toSkiaImage(RawFrame frame) {
        if (frame == null || frame.rgba() == null) {
            return null;
        }
        if (frame.width() <= 0 || frame.height() <= 0) {
            return null;
        }

        ImageInfo info = new ImageInfo(frame.width(), frame.height(), ColorType.RGBA_8888, ColorAlphaType.UNPREMUL);
        return Image.makeRasterFromBytes(info, frame.rgba(), (long) frame.width() * 4L);
    }

    public static Image loadVideoThumbnail(File file) {
        if (file == null || !file.exists() || !isVideoFile(file)) {
            return null;
        }

        FFmpegFrameGrabber localGrabber = null;
        try {
            localGrabber = new FFmpegFrameGrabber(file);
            configureGrabber(localGrabber, THUMB_WIDTH, THUMB_HEIGHT);
            localGrabber.setOption("skip_frame", "nokey");
            localGrabber.start();

            for (int i = 0; i < 24; i++) {
                Frame frame = localGrabber.grabImage();
                if (frame == null) break;
                RawFrame rawFrame = toRawFrame(frame);
                if (rawFrame != null) {
                    return toSkiaImage(rawFrame);
                }
            }
        } catch (Exception e) {
            Eastern.logger.error("Failed to decode video thumbnail: {}", file.getName(), e);
        } finally {
            closeGrabber(localGrabber);
        }
        return null;
    }

    public static boolean isVideoFile(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".mp4");
    }

    private static int[] computeDecodeSize(int viewportWidth, int viewportHeight) {
        int inW = Math.max(MIN_DECODE_WIDTH, viewportWidth);
        int inH = Math.max(MIN_DECODE_HEIGHT, viewportHeight);

        float scaleW = MAX_DECODE_WIDTH / (float) inW;
        float scaleH = MAX_DECODE_HEIGHT / (float) inH;
        float scale = Math.min(1f, Math.min(scaleW, scaleH));

        int outW = Math.max(MIN_DECODE_WIDTH, Math.round(inW * scale));
        int outH = Math.max(MIN_DECODE_HEIGHT, Math.round(inH * scale));
        return new int[]{toEven(outW), toEven(outH)};
    }

    private static int toEven(int value) {
        int even = value & ~1;
        return Math.max(2, even);
    }

    private static void closeGrabber(FFmpegFrameGrabber grabber) {
        if (grabber == null) return;
        try {
            grabber.stop();
        } catch (Exception ignored) {
        }
        try {
            grabber.release();
        } catch (Exception ignored) {
        }
    }

    @Override
    public synchronized void close() {
        if (!closed.compareAndSet(false, true)) return;
        stopInternal(true);
        decodeExecutor.shutdownNow();
    }

    public record RawFrame(byte[] rgba, int width, int height) {
    }
}
