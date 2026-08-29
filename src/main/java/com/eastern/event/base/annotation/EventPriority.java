package com.eastern.event.base.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
// 事件优先级：数字越大越先执行，RotationManager 就靠 999 抢跑
public @interface EventPriority {
    int value() default 10;
}