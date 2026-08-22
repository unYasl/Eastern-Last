package com.eastern.module.impl.hud.notification;

import lombok.Getter;

/**
 * 通知数据 —— 双动画体系（按样式选用，样式用自己的动画）：
 * <p>
 * 【Epsilon 两段式】（OneConfig/NavenAlpha/TangX 样式）：
 * 入场（共 450ms，EASE_OUT_CUBIC）：
 * - 阶段1 GROW（0~250ms）：accent 色块宽度从 0 生长到全宽（无内容）
 * - 阶段2 CONTENT（250~450ms）：背景/文字/图标淡入，accent 块从全高收缩到底部细条
 * 退场（共 500ms，镜像）：
 * - CONTENT 反向（0~200ms）：内容淡出，accent 块扩回全高
 * - GROW 反向（200~500ms）：accent 块宽度收缩回 0
 * <p>
 * 【Nitro moveAnim】（Nitro 样式，Nitro Notification.java 1:1）：
 * LINEAR 450ms 出现/消失，isFinished = 超时 && factor ≤ 0.01
 * <p>
 * title：Nitro GenericNotification 的 title 字段（"Warning"+消息 语义）；
 * 旧样式显示 displayMessage（title 与 message 拼接，行为不变）。
 */
@Getter
public class Notification {
    private final NotificationType type;
    private final String title;      // Nitro 样式标题（null = 未指定，兜底 type.displayName）
    private final String message;
    private final long maxAge;
    private final long createTime = System.currentTimeMillis();

    /** 开始退场的时间戳；-1 = 未退场 */
    private long closeStart = -1L;

    private static final long GROW_MS = 250L;
    private static final long CONTENT_MS = 200L;
    private static final long EXIT_CONTENT_MS = 200L;
    private static final long EXIT_GROW_MS = 300L;
    /** Nitro moveAnim 规格（Notification.java: LINEAR 450ms） */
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

    /** Nitro 样式标题（未指定时兜底类型名："Warning"+消息 同款语义） */
    public String nitroTitle() {
        return title != null && !title.isEmpty() ? title : type.getDisplayName();
    }

    /** 旧样式显示文本（title 拼进 message，保持既有行为） */
    public String displayMessage() {
        return title == null || title.isEmpty() ? message : title + " " + message;
    }

    /** 超时进入退场；退场两段全部播完返回 false（旧样式移除判定）。
     *  Nitro 样式的移除由 isNitroDone 判定（LINEAR 450ms），tick 只负责推进 closeStart 生命周期。 */
    public boolean tick() {
        long now = System.currentTimeMillis();
        if (closeStart < 0 && now - createTime > maxAge) closeStart = now;
        return !(closeStart >= 0 && now - closeStart >= EXIT_CONTENT_MS + EXIT_GROW_MS);
    }

    public boolean isClosing() {
        return closeStart >= 0;
    }

    /** Nitro moveAnim.getOutput()：入场 0→1（LINEAR 450ms），超时后 1→0（LINEAR 450ms） */
    public float getNitroFactor() {
        long now = System.currentTimeMillis();
        if (closeStart >= 0) {
            return 1f - linear(clamp((now - closeStart) / (float) NITRO_MOVE_MS));
        }
        return linear(clamp((now - createTime) / (float) NITRO_MOVE_MS));
    }

    /** Nitro isFinished：超时 && factor ≤ 0.01（Notification.java 1:1） */
    public boolean isNitroDone() {
        return closeStart >= 0 && getNitroFactor() <= 0.01f;
    }

    /** 宽度生长进度（0→1 入场；退场反向），驱动绘制宽度与堆叠占据高度 */
    public float getGrow() {
        long now = System.currentTimeMillis();
        if (closeStart >= 0) {
            float t = clamp((now - closeStart - EXIT_CONTENT_MS) / (float) EXIT_GROW_MS);
            return 1f - cubicOut(t);
        }
        return cubicOut(clamp((now - createTime) / (float) GROW_MS));
    }

    /** 内容进度（0→1 入场；退场反向），驱动背景/文字/图标 alpha 与 accent 块高度收缩 */
    public float getContent() {
        long now = System.currentTimeMillis();
        if (closeStart >= 0) {
            return 1f - cubicOut(clamp((now - closeStart) / (float) EXIT_CONTENT_MS));
        }
        return cubicOut(clamp((now - createTime - GROW_MS) / (float) CONTENT_MS));
    }

    /** KeepTime 剩余进度（1 → 0），驱动底部 accent 细条长度 */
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
