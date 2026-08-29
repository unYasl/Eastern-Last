package com.eastern.event.base.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
// 事件监听器标记：方法上贴了它，EventManager.register 才会收进来
public @interface EventTarget {}
