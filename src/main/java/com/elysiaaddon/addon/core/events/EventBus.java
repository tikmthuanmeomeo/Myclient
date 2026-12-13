package com.elysiaaddon.addon.core.events;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Event bus tối giản: quét method có @EventHandler (1 tham số) và gọi bằng reflection. */
public final class EventBus {
    private record Listener(Object owner, Method method, Class<?> eventType) {}

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    public void subscribe(Object owner) {
        for (Listener l : scan(owner)) {
            listeners.add(l);
        }
    }

    public void unsubscribe(Object owner) {
        listeners.removeIf(l -> l.owner == owner);
    }

    public <T> T post(T event) {
        for (Listener l : listeners) {
            if (l.eventType.isInstance(event)) {
                try {
                    l.method.invoke(l.owner, event);
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
        return event;
    }

    private static List<Listener> scan(Object owner) {
        List<Listener> out = new ArrayList<>();
        Class<?> c = owner.getClass();
        while (c != null && c != Object.class) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.isAnnotationPresent(EventHandler.class) || m.getParameterCount() != 1) continue;
                m.setAccessible(true);
                out.add(new Listener(owner, m, m.getParameterTypes()[0]));
            }
            c = c.getSuperclass();
        }
        return out;
    }
}
