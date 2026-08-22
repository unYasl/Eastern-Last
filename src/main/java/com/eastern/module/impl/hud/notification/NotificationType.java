package com.eastern.module.impl.hud.notification;

import com.eastern.ui.oneconfig.OneConfigIcon;
import lombok.Getter;

import java.awt.Color;

/**
 * 通知级别：
 * - icon：OneConfig 真实 SVG 图标（OneConfig 样式用，单色 WHITE_80 tint）
 * - tangxColor/tangxIcon：TangX 样式（来自 Eastern 项目，NavenAlpha 颜色 + TangX icont.ttf 字形）
 *   颜色照搬 NavenAlpha：SUCCESS 绿 / INFO 深紫 / WARNING 暗红粉 / ERROR 红
 *   图标字符来自 TangX icont.ttf：SUCCESS "A" / ERROR "B" / INFO "C" / WARNING "D"
 * - nitroColor：Nitro NotificationWidget.Type 颜色 1:1（INFO 蓝/SUCCESS 绿/WARNING 黄/ERROR 红）
 * - displayName：Nitro 样式标题兜底（GenericNotification "Warning"+消息 同款语义）
 */
@Getter
public enum NotificationType {
    SUCCESS(OneConfigIcon.CHECK_CIRCLE, new Color(23, 150, 38, 255), "A", new Color(34, 197, 94), "Success"),
    INFO(OneConfigIcon.INFO_ARROW, new Color(23, 22, 38, 255), "C", new Color(59, 130, 246), "Info"),
    WARNING(OneConfigIcon.WARNING, new Color(138, 90, 92, 255), "D", new Color(234, 179, 8), "Warning"),
    ERROR(OneConfigIcon.ERROR, new Color(148, 42, 43, 255), "B", new Color(239, 68, 68), "Error");

    private final String icon;
    private final Color tangxColor;
    private final String tangxIcon;
    private final Color nitroColor;
    private final String displayName;

    NotificationType(String icon, Color tangxColor, String tangxIcon, Color nitroColor, String displayName) {
        this.icon = icon;
        this.tangxColor = tangxColor;
        this.tangxIcon = tangxIcon;
        this.nitroColor = nitroColor;
        this.displayName = displayName;
    }
}
