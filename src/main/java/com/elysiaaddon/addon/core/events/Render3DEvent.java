package com.elysiaaddon.addon.core.events;

public class Render3DEvent {
    public double frameTime;
    public float tickDelta;
    public double offsetX, offsetY, offsetZ;

    public Render3DEvent set(double frameTime, float tickDelta, double ox, double oy, double oz) {
        this.frameTime = frameTime;
        this.tickDelta = tickDelta;
        this.offsetX = ox;
        this.offsetY = oy;
        this.offsetZ = oz;
        return this;
    }
}
