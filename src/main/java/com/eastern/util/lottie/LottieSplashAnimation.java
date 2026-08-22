package com.eastern.util.lottie;

import com.google.gson.*;
import io.github.humbleui.skija.*;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 爱来自nitro，抄袭nitro的
 */
public final class LottieSplashAnimation {

    private final Path rawPath;
    private final float gradientStartX, gradientStartY, gradientEndX, gradientEndY;
    private final float pathScale;
    private final float pathTranslateX, pathTranslateY;

    private float trimStart;
    private float trimEnd;
    private final float strokeWidth = 10f;

    public enum Phase { DRAW_IN, HOLD, SLIDE_OUT, DONE }

    private Phase phase = Phase.DRAW_IN;
    private long phaseStartMs;

    private static final float DRAW_IN_DURATION_S = 2.3f;
    private static final float HOLD_DURATION_S = 1.66f;
    private static final float SLIDE_OUT_DURATION_S = 1.6f;

    public LottieSplashAnimation() {
        try (InputStream is = LottieSplashAnimation.class.getResourceAsStream("/assets/eastern/hello.json")) {
            if (is == null) throw new RuntimeException("hello.json not found");

            JsonObject root = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray layers = root.get("layers").getAsJsonArray();
            JsonObject layer = layers.get(0).getAsJsonObject();


            JsonObject layerKs = layer.get("ks").getAsJsonObject();
            JsonArray layerPos = layerKs.get("p").getAsJsonObject().get("k").getAsJsonArray();
            JsonArray layerScale = layerKs.get("s").getAsJsonObject().get("k").getAsJsonArray();
            float lpx = layerPos.get(0).getAsFloat();
            float lpy = layerPos.get(1).getAsFloat();
            float lsx = layerScale.get(0).getAsFloat() / 100f;
            float lsy = layerScale.get(1).getAsFloat() / 100f;


            JsonArray shapes = layer.get("shapes").getAsJsonArray();
            JsonObject group = shapes.get(0).getAsJsonObject();
            JsonArray items = group.get("it").getAsJsonArray();

            JsonObject pathObj = items.get(0).getAsJsonObject();
            JsonObject pathKs = pathObj.get("ks").getAsJsonObject();
            JsonArray keyframes = pathKs.get("k").getAsJsonArray();
            JsonObject firstKf = keyframes.get(0).getAsJsonObject();
            JsonObject shapeData = firstKf.get("s").getAsJsonArray().get(0).getAsJsonObject();

            boolean closed = shapeData.get("c").getAsBoolean();
            JsonArray vArr = shapeData.get("v").getAsJsonArray();
            JsonArray iArr = shapeData.get("i").getAsJsonArray();
            JsonArray oArr = shapeData.get("o").getAsJsonArray();

            JsonObject gsObj = items.get(2).getAsJsonObject();
            JsonArray gsStart = gsObj.get("s").getAsJsonObject().get("k").getAsJsonArray();
            JsonArray gsEnd = gsObj.get("e").getAsJsonObject().get("k").getAsJsonArray();
            gradientStartX = gsStart.get(0).getAsFloat();
            gradientStartY = gsStart.get(1).getAsFloat();
            gradientEndX = gsEnd.get(0).getAsFloat();
            gradientEndY = gsEnd.get(1).getAsFloat();

            JsonObject trObj = items.get(3).getAsJsonObject();
            JsonArray trPos = trObj.get("p").getAsJsonObject().get("k").getAsJsonArray();
            float tpx = trPos.get(0).getAsFloat();
            float tpy = trPos.get(1).getAsFloat();


            rawPath = buildPath(vArr, iArr, oArr, closed);

            pathScale = lsx;

            pathTranslateX = (tpx - 250f) * lsx + (lpx - 250f);
            pathTranslateY = -((tpy - 250f) * lsy + (lpy - 250f));

        } catch (Exception e) {
            throw new RuntimeException("Failed to parse hello.json", e);
        }
    }

    private Path buildPath(JsonArray vArr, JsonArray iArr, JsonArray oArr, boolean closed) {
        int n = vArr.size();
        if (n == 0) return new Path();

        try (PathBuilder pb = new PathBuilder()) {
            JsonArray v0 = vArr.get(0).getAsJsonArray();
            pb.moveTo(-v0.get(0).getAsFloat(), -v0.get(1).getAsFloat());

            for (int idx = 1; idx < n; idx++) {
                JsonArray vi = vArr.get(idx).getAsJsonArray();
                JsonArray ii = iArr.get(idx).getAsJsonArray();
                JsonArray oi = oArr.get(idx - 1).getAsJsonArray();

                JsonArray vp = vArr.get(idx - 1).getAsJsonArray();
                float cp1x = -(vp.get(0).getAsFloat() + oi.get(0).getAsFloat());
                float cp1y = -(vp.get(1).getAsFloat() + oi.get(1).getAsFloat());
                float cp2x = -(vi.get(0).getAsFloat() + ii.get(0).getAsFloat());
                float cp2y = -(vi.get(1).getAsFloat() + ii.get(1).getAsFloat());

                pb.cubicTo(cp1x, cp1y, cp2x, cp2y, -vi.get(0).getAsFloat(), -vi.get(1).getAsFloat());
            }

            if (closed) pb.closePath();
            return pb.detach();
        }
    }

    public void start() {
        phase = Phase.DRAW_IN;
        phaseStartMs = System.currentTimeMillis();
        trimStart = 0f;
        trimEnd = 0f;
    }

    public void triggerSlideOut() {
        if (phase == Phase.SLIDE_OUT || phase == Phase.DONE) return;
        phase = Phase.SLIDE_OUT;
        phaseStartMs = System.currentTimeMillis();
    }

    public boolean isDone() {
        return phase == Phase.DONE;
    }

    public void tick() {
        long now = System.currentTimeMillis();
        float elapsed = (now - phaseStartMs) / 1000f;

        switch (phase) {
            case DRAW_IN -> {
                float t = Math.min(1f, elapsed / DRAW_IN_DURATION_S);
                float eased = easeOutQuart(t);
                trimStart = 0f;
                trimEnd = eased;
                if (t >= 1f) {
                    phase = Phase.HOLD;
                    phaseStartMs = now;
                }
            }
            case HOLD -> {
                trimStart = 0f;
                trimEnd = 1f;
                if (elapsed >= HOLD_DURATION_S) {
                    phase = Phase.DRAW_IN;
                    phaseStartMs = now;
                    trimStart = 0f;
                    trimEnd = 0f;
                }
            }
            case SLIDE_OUT -> {
                float t = Math.min(1f, elapsed / SLIDE_OUT_DURATION_S);
                float eased = easeInCubic(t);
                trimStart = eased;
                trimEnd = 1f;
                if (t >= 1f) {
                    phase = Phase.DONE;
                }
            }
            case DONE -> {}
        }
    }

    public void render(Canvas canvas, float centerX, float centerY, float canvasW, float canvasH, float scale) {
        tick();

        if (trimEnd - trimStart < 0.001f) return;

        Path workPath = makeTrimmedPath();
        if (workPath == null) return;

        canvas.save();
        canvas.translate(centerX, centerY);
        canvas.scale(scale, scale);
        canvas.rotate(180f);
        canvas.translate(pathTranslateX, pathTranslateY);
        canvas.scale(pathScale, pathScale);

        try (Paint paint = new Paint()) {
            paint.setAntiAlias(true);
            paint.setMode(PaintMode.STROKE);
            paint.setStrokeWidth(strokeWidth / pathScale);
            paint.setStrokeCap(PaintStrokeCap.ROUND);
            paint.setStrokeJoin(PaintStrokeJoin.ROUND);

            // rainbow: white → purple → blue → cyan → green → yellow → pink → white
            int[][] rainbow = {
                    {255, 255, 255}, {210, 190, 255}, {150, 150, 255},
                    {100, 180, 255}, {80, 220, 240},  {80, 255, 200},
                    {130, 255, 140}, {200, 255, 90},  {255, 240, 70},
                    {255, 200, 60},  {255, 160, 70},  {255, 120, 110},
                    {255, 130, 180}, {245, 160, 220}, {240, 200, 240},
                    {250, 230, 250}, {255, 255, 255},
            };
            int nStops = rainbow.length;
            int[] colors = new int[nStops];
            float[] stops = new float[nStops];
            for (int i = 0; i < nStops; i++) {
                stops[i] = (float) i / (nStops - 1);
                colors[i] = (0xFF << 24) | (rainbow[i][0] << 16) | (rainbow[i][1] << 8) | rainbow[i][2];
            }

            Shader shader = Shader.makeLinearGradient(
                    gradientStartX, gradientStartY,
                    gradientEndX, gradientEndY,
                    colors, stops);
            paint.setShader(shader);

            canvas.drawPath(workPath, paint);
        } finally {
            workPath.close();
        }

        canvas.restore();
    }

    private Path makeTrimmedPath() {
        if (rawPath == null) return null;

        try (PathMeasure measure = new PathMeasure(rawPath, false, 0)) {
            float length = measure.getLength();
            if (length <= 0f) return null;

            float startDist = Math.max(0f, length * trimStart);
            float endDist = Math.min(length, length * trimEnd);
            if (endDist - startDist < 0.5f) return null;

            try (PathBuilder pb = new PathBuilder()) {
                measure.getSegment(startDist, endDist, pb, true);
                return pb.detach();
            }
        }
    }

    private static float easeOutQuart(float t) {
        return 1f - (float) Math.pow(1f - t, 4f);
    }

    private static float easeInCubic(float t) {
        return t * t * t;
    }
}
