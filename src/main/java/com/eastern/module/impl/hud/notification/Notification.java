package com.eastern.module.impl.hud.notification;

import lombok.Getter;

///Naven 风格以及其他styles的动画需要继续改
@Getter
// 单条通知的生命周期：生长→停留→淡出，各阶段动画因子从这里算
public class Notification {
    private final NotificationType type;
    private final String title;
    private final String message;
    private final long maxAge;
    private final long createTime = System.currentTimeMillis();


    private long closeStart = -1L;

    private static final long GROW_MS = 250L;
    private static final long CONTENT_MS = 200L;
    private static final long EXIT_CONTENT_MS = 200L;
    private static final long EXIT_GROW_MS = 300L;

    private static final long NITRO_MOVE_MS = 450L;

    public Notification(NotificationType type, String message, long maxAge) {
        this(type, null, message, maxAge);
    }

    public Notification(NotificationType type, String message) {
        this(type, null, message, 3000L);
    }

    public Notification(NotificationType type, String title, String message, long maxAge) {
        this.type = type;
        this.title = title;
        this.message = message == null ? "" : message;
        this.maxAge = maxAge;
    }


    public String nitroTitle() {
        return title != null && !title.isEmpty() ? title : type.getDisplayName();
    }


    public String displayMessage() {
        return title == null || title.isEmpty() ? message : title + " " + message;
    }


    public boolean tick() {
        long now = System.currentTimeMillis();
        if (closeStart < 0 && now - createTime > maxAge) closeStart = now;
        return !(closeStart >= 0 && now - closeStart >= EXIT_CONTENT_MS + EXIT_GROW_MS);
    }

    public boolean isClosing() {
        return closeStart >= 0;
    }


    public float getNitroFactor() {
        long now = System.currentTimeMillis();
        if (closeStart >= 0) {
            return 1f - linear(clamp((now - closeStart) / (float) NITRO_MOVE_MS));
        }
        return linear(clamp((now - createTime) / (float) NITRO_MOVE_MS));
    }


    public boolean isNitroDone() {
        return closeStart >= 0 && getNitroFactor() <= 0.01f;
    }


    public float getGrow() {
        long now = System.currentTimeMillis();
        if (closeStart >= 0) {
            float t = clamp((now - closeStart - EXIT_CONTENT_MS) / (float) EXIT_GROW_MS);
            return 1f - cubicOut(t);
        }
        return cubicOut(clamp((now - createTime) / (float) GROW_MS));
    }


    public float getContent() {
        long now = System.currentTimeMillis();
        if (closeStart >= 0) {
            return 1f - cubicOut(clamp((now - closeStart) / (float) EXIT_CONTENT_MS));
        }
        return cubicOut(clamp((now - createTime - GROW_MS) / (float) CONTENT_MS));
    }


    public float getProgress() {
        return Math.max(0f, 1f - (float) (System.currentTimeMillis() - createTime) / maxAge);
    }

    private static float clamp(float t) {
        return Math.min(1f, Math.max(0f, t));
    }

    private static float linear(float t) {
        return t;
    }

    private static float cubicOut(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }
}
