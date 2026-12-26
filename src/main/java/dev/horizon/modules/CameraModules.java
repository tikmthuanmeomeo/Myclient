package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Smooth Camera, Free Cam and Free Look: one switch each, no settings. */
public final class CameraModules {
    public static final Smooth SMOOTH = new Smooth();
    public static final FreeCam FREE_CAM = new FreeCam();
    public static final FreeLook FREE_LOOK = new FreeLook();

    private CameraModules() { }

    /** The camera that the mouse turns instead of the player's head. */
    public abstract static class Detached extends Module {
        public float yaw, pitch;
        private Perspective before;

        protected Detached(String name, String description) {
            super(name, description, Category.VISUAL, -1);
        }

        @Override
        public void onEnable() {
            MinecraftClient mc = MinecraftClient.getInstance();
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
            before = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        }

        @Override
        public void onDisable() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (before != null) mc.options.setPerspective(before);
        }

        public void turn(double dx, double dy) {
            yaw += (float) dx * 0.15f;
            pitch = MathHelper.clamp(pitch + (float) dy * 0.15f, -90.0f, 90.0f);
        }
    }

    public static final class FreeLook extends Detached {
        private FreeLook() { super("Free Look", "Look around without turning your player"); }
    }

    public static final class FreeCam extends Detached {
        private static final double SPEED = 12.0;
        private Vec3d pos = Vec3d.ZERO;
        private long last;

        private FreeCam() { super("Free Cam", "Fly the camera while your player stays put"); }

        @Override
        public void onEnable() {
            super.onEnable();
            pos = MinecraftClient.getInstance().player.getEyePos();
            last = System.nanoTime();
        }

        /** Moves the camera by the held keys; called once per frame. */
        public Vec3d fly() {
            MinecraftClient mc = MinecraftClient.getInstance();
            long now = System.nanoTime();
            double dt = Math.min(0.1, (now - last) / 1e9);
            last = now;
            if (mc.currentScreen == null) {
                double f = axis(mc.options.forwardKey.isPressed(), mc.options.backKey.isPressed());
                double s = axis(mc.options.leftKey.isPressed(), mc.options.rightKey.isPressed());
                double up = axis(mc.options.jumpKey.isPressed(), mc.options.sneakKey.isPressed());
                double r = Math.toRadians(yaw);
                double step = SPEED * dt * (mc.options.sprintKey.isPressed() ? 2.5 : 1.0);
                pos = pos.add((-Math.sin(r) * f + Math.cos(r) * s) * step, up * step, (Math.cos(r) * f + Math.sin(r) * s) * step);
            }
            return pos;
        }

        private static double axis(boolean plus, boolean minus) {
            return (plus ? 1 : 0) - (minus ? 1 : 0);
        }
    }

    public static final class Smooth extends Module {
        private Vec3d pos;
        private float yaw, pitch;
        private long last;

        private Smooth() { super("Smooth Camera", "Soft, cinematic camera movement", Category.VISUAL, -1); }

        @Override
        public void onEnable() {
            pos = null;
        }

        /** Eases towards the wanted camera; returns {yaw, pitch} and the position through {@link #position()}. */
        public float[] ease(Vec3d wantedPos, float wantedYaw, float wantedPitch) {
            long now = System.nanoTime();
            double dt = Math.min(0.25, (now - last) / 1e9);
            last = now;
            // jump straight there after a teleport or a pause
            if (pos == null || pos.squaredDistanceTo(wantedPos) > 64.0) {
                pos = wantedPos;
                yaw = wantedYaw;
                pitch = wantedPitch;
            } else {
                double p = 1.0 - Math.exp(-dt * 14.0);
                float r = (float) (1.0 - Math.exp(-dt * 18.0));
                pos = pos.lerp(wantedPos, p);
                yaw += MathHelper.wrapDegrees(wantedYaw - yaw) * r;
                pitch += (wantedPitch - pitch) * r;
            }
            return new float[]{yaw, pitch};
        }

        public Vec3d position() {
            return pos;
        }
    }
}
