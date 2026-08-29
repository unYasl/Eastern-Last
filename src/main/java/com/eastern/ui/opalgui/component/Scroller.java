package com.eastern.ui.opalgui.component;

import com.eastern.util.animation.anime.Animation;
import com.eastern.util.animation.anime.Easings;
import lombok.Getter;

public final class Scroller {

    @Getter
    private final Animation animation = new Animation(Easings.EXPO_OUT, 250);
    private float value;

    public Scroller() {
        animation.setValue(0f);
    }

    public void onScroll(float maxOffset) {
        this.value = Math.min(0, Math.max(-maxOffset, this.value));
        this.animation.animate(this.value);
    }

    public void addScroll(double verticalScroll, float maxOffset) {
        this.value += (float) (verticalScroll * 50);
        this.value = Math.max(-maxOffset, this.value);
        this.value = Math.min(0, this.value);
        this.animation.animate(this.value);
    }
}
