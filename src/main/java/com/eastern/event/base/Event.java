package com.eastern.event.base;

import lombok.Getter;

// 事件基类：cancel 后监听器就收不到后续处理；StateEvent 分 pre/post 两阶段
@Getter
public class Event {
    private boolean cancelled;

    public void setCancelled() {
        this.cancelled = true;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Getter
    public static class StateEvent extends Event {
        private boolean pre = true;

        public boolean isPost() {
            return !pre;
        }

        public void setPost() {
            pre = false;
        }
    }
}
