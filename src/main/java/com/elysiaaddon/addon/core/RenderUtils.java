package com.elysiaaddon.addon.core;

import org.joml.Matrix4f;

public final class RenderUtils {
    /** Ma trận projection của world ở frame hiện tại (set từ WorldRenderer mixin). */
    public static final Matrix4f projection = new Matrix4f();

    private RenderUtils() {}
}
