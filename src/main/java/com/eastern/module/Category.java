package com.eastern.module;

import com.eastern.util.font.Icon;
import lombok.Getter;

@Getter
public enum Category {
    Combat("Combat", Icon.SWORDS),
    Exploits("Exploit", Icon.PUBLIC),
    Move("Move", Icon.DIRECTIONS_RUN),
    Player("Player", Icon.PERSON),
    World("World", Icon.PUBLIC),
    Render("Render", Icon.BRUSH),
    HUD("HUD", Icon.DASHBOARD);

    private final String name;
    private final String icon;

    Category(String name, String icon) {
        this.name = name;
        this.icon = icon;
    }
}