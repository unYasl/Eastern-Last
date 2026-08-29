package com.eastern.event.impl;

import com.eastern.event.base.Event;
import com.eastern.module.Module;
import lombok.Getter;
import lombok.RequiredArgsConstructor;


@Getter
@RequiredArgsConstructor
public class ModuleToggleEvent extends Event {
    private final Module module;
    private final boolean enabled;
}
