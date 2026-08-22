package com.eastern.event.impl;

import com.eastern.event.base.Event;
import com.eastern.module.Module;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 模块启用/禁用切换事件
 *
 * 在 Module.setEnabled 状态实际改变后发布，
 * 供 NotificationModule 等监听器响应模块切换。
 */
@Getter
@RequiredArgsConstructor
public class ModuleToggleEvent extends Event {
    private final Module module;
    private final boolean enabled;
}
