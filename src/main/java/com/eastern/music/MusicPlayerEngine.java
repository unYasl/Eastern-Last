package com.eastern.music;

import com.eastern.Eastern;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.function.Consumer;


// 播放引擎：FFmpeg 解码音频→Java Sound 输出，支持暂停/seek/音量，播完回调切歌
public final class MusicPlayerEngine {

    public enum State { IDLE, LOADING, PLAYING, PAUSED, ERROR }


    public interface EndCallback { void onSongEnd(String songId); }


    private volatile State state = State.IDLE;
    private volatile String currentUrl;
    private volatile String currentId;
    private volatile long positionMs;
    private volatile long durationMs;
    private volatile String error;


    private volatile float volume = 1.0f;
    private volatile boolean stopRequested;
    private volatile boolean paused;


    private Thread playThread;
    private SourceDataLine line;
    private FFmpegFrameGrabber grabber;
    private final Object wakeLock = new Object();
    private EndCallback endCallback;

    public static final MusicPlayerEngine INSTANCE = new MusicPlayerEngine();

    private MusicPlayerEngine() {}

    public void setEndCallback(EndCallback cb) { this.endCallback = cb; }
    public void setVolume(float v) { this.volume = Math.max(0f, Math.min(1f, v)); }

    public State getState() { return state; }
    public String getCurrentId() { return currentId; }
    public long getPositionMs() { return positionMs; }
    public long getDurationMs() { return durationMs; }
    public String getError() { return error; }
    public boolean isPlaying() { return state == State.PLAYING || state == State.LOADING || state == State.PAUSED; }


    public synchronized void play(String songId, String url) {
        stopInternal();
        stopRequested = false;
        paused = false;
        currentId = songId;
        currentUrl = url;
        state = State.LOADING;
        error = null;
        positionMs = 0;
        durationMs = 0;

        playThread = new Thread(() -> runPlayback(songId, url), "Eastern-MusicPlayer");
        playThread.setDaemon(true);
        playThread.start();
    }

    public void pause() {
        if (state == State.PLAYING) {
            paused = true;
            if (line != null) line.stop();
            state = State.PAUSED;
        }
    }

    public void resume() {
        if (state == State.PAUSED) {
            paused = false;
            if (line != null) line.start();
            state = State.PLAYING;
        }
    }

    public void togglePause() {
        if (state == State.PLAYING) pause();
        else if (state == State.PAUSED) resume();
    }

    public synchronized void stop() {
        stopInternal();
        state = State.IDLE;
        currentId = null;
        currentUrl = null;
    }


    public void seek(long ms) {
        FFmpegFrameGrabber g = grabber;
        if (g == null || (!isPlaying())) return;
        try {
            long clamped = Math.max(0, ms);
            g.setTimestamp(clamped * 1000L);
            if (line != null) line.flush();
            positionMs = clamped;
        } catch (Throwable t) {
            Eastern.logger.debug("Music seek failed: {}", t.getMessage());
        }
    }

    private void stopInternal() {
        stopRequested = true;
        paused = false;
        synchronized (wakeLock) { wakeLock.notifyAll(); }
        Thread t = playThread;
        if (t != null) {
            try { t.join(1500); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            playThread = null;
        }
    }


    private void runPlayback(String songId, String url) {
        try {
            grabber = new FFmpegFrameGrabber(url);


            grabber.setSampleFormat(avutil.AV_SAMPLE_FMT_S16);
            grabber.start();

            int rate = (int) grabber.getSampleRate();
            int channels = grabber.getAudioChannels();
            if (rate <= 0 || channels <= 0) throw new IllegalStateException("No audio stream");
            durationMs = grabber.getLengthInTime() / 1000L;

            AudioFormat fmt = new AudioFormat(rate, 16, channels, true, false);
            line = AudioSystem.getSourceDataLine(fmt);
            line.open(fmt, Math.max(1 << 15, 4 * rate * channels));
            line.start();
            state = State.PLAYING;

            byte[] pcm = new byte[8192];


            ByteBuffer out = ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            float vol = volume;

            Frame frame;
            while (!stopRequested && (frame = grabber.grabSamples()) != null) {
                if (frame.samples == null || frame.samples.length == 0) continue;



                Buffer[] raw = frame.samples;
                int ch = raw.length;
                ShortBuffer[] sb = new ShortBuffer[ch];
                FloatBuffer[] fb = new FloatBuffer[ch];
                int n = Integer.MAX_VALUE;
                for (int i = 0; i < ch; i++) {
                    if (raw[i] instanceof ShortBuffer s) {
                        sb[i] = s;
                        n = Math.min(n, s.remaining());
                    } else if (raw[i] instanceof FloatBuffer f) {
                        fb[i] = f;
                        n = Math.min(n, f.remaining());
                    }
                }
                if (n <= 0 || n == Integer.MAX_VALUE) continue;

                out.clear();
                if (vol != volume) vol = volume;
                boolean silent = vol <= 0.001f;
                for (int i = 0; i < n; i++) {
                    for (int c = 0; c < ch; c++) {
                        short s = sb[c] != null ? sb[c].get()
                                : (short) Math.max(-32768, Math.min(32767, Math.round(fb[c].get() * 32767f)));
                        int v = silent ? 0 : Math.max(-32768, Math.min(32767, Math.round(s * vol)));
                        if (out.remaining() < 2) flush(pcm, out);
                        out.putShort((short) v);
                    }
                }
                flush(pcm, out);
                positionMs = grabber.getTimestamp() / 1000L;

                if (paused) {
                    synchronized (wakeLock) {
                        while (paused && !stopRequested) {
                            try { wakeLock.wait(200); } catch (InterruptedException e) { return; }
                        }
                    }
                }
            }


            if (!stopRequested && line != null) {
                line.drain();
                EndCallback cb = endCallback;
                if (cb != null && songId.equals(currentId)) cb.onSongEnd(songId);
            }
        } catch (Throwable t) {
            if (!stopRequested) {
                error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                state = State.ERROR;
                Eastern.logger.debug("Music playback error: {}", error);
            }
        } finally {
            closeQuietly();
            if (!stopRequested && state != State.ERROR && songId.equals(currentId)) {
                state = State.IDLE;
            }
        }
    }

    private void flush(byte[] pcm, ByteBuffer out) {
        if (line == null) return;
        int len = out.position();
        if (len > 0) line.write(pcm, 0, len);
        out.clear();
    }

    private void closeQuietly() {
        if (line != null) {
            try { line.stop(); } catch (Throwable ignored) {}
            try { line.close(); } catch (Throwable ignored) {}
            line = null;
        }
        if (grabber != null) {
            try { grabber.stop(); } catch (Throwable ignored) {}
            try { grabber.release(); } catch (Throwable ignored) {}
            grabber = null;
        }
    }
}
