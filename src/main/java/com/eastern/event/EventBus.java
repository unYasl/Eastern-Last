package com.eastern.event;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

// 轻量事件总线：lambda 订阅分发，和反射那套 EventManager 是两条路

///Tanks Cubk
public final class EventBus {
    public static final EventBus INSTANCE = new EventBus();

    private final Map<Class<?>, List<Consumer<?>>> listeners = new ConcurrentHashMap<>();

    private EventBus() {
    }

    public <T> void subscribe(Class<T> eventType, Consumer<T> listener) {
        listeners.computeIfAbsent(eventType, key -> new CopyOnWriteArrayList<>()).add(listener);
    }

    public <T> void unsubscribe(Class<T> eventType, Consumer<T> listener) {
        List<Consumer<?>> registered = listeners.get(eventType);
        if (registered == null) return;
        registered.remove(listener);
        if (registered.isEmpty()) {
            listeners.remove(eventType);
        }
    }

    @SuppressWarnings("unchecked")
    public <T> void post(T event) {
        if (event == null) return;
        List<Consumer<?>> registered = listeners.get(event.getClass());
        if (registered == null || registered.isEmpty()) return;
        for (Consumer<?> listener : registered) {
            ((Consumer<T>) listener).accept(event);
        }
    }


    public void clear() {
        listeners.clear();
    }
}