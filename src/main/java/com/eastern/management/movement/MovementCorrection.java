package com.eastern.management.movement;

// 旋转对移动的影响方式：None 不碰、Silent 只改移动方向、Strict 连视角一起对齐
public enum MovementCorrection {
    None,
    Silent,
    Strict
}