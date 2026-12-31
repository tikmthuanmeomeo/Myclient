package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Smooth Camera, Free Cam and Free Look. */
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
            super(name, description, Category.PLAYER, -1);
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

        @Override
        public void onTick() {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.options.getPerspective().isFirstPerson()) mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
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
        private final NumberSetting speed = addSetting(new NumberSetting("Speed", "Blocks per second (sprint key is 2.5x faster)", 12.0, 1.0, 60.0, 1.0));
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
                double step = speed.getValue() * dt * (mc.options.sprintKey.isPressed() ? 2.5 : 1.0);
                pos = pos.add((-Math.sin(r) * f + Math.cos(r) * s) * step, up * step, (Math.cos(r) * f + Math.sin(r) * s) * step);
            }
            return pos;
        }

        private static double axis(boolean plus, boolean minus) {
            return (plus ? 1 : 0) - (minus ? 1 : 0);
        }
    }

    public static final class Smooth extends Module {
        private final NumberSetting lookSpeed = addSetting(new NumberSetting("Look Speed", "How quickly the camera follows you; higher is snappier", 16.0, 1.0, 30.0, 1.0));
        private final NumberSetting f5Speed = addSetting(new NumberSetting("F5 Speed", "Speed of the glide when you change view", 8.0, 1.0, 20.0, 1.0));
        private final NumberSetting pearlSpeed = addSetting(new NumberSetting("Pearl Speed", "Speed of the glide after a pearl or other teleport", 6.0, 1.0, 20.0, 1.0));

        // the camera that follows normally, plus what is left of a view change or teleport glide
        private Vec3d follow, lastWanted, shown, offset = Vec3d.ZERO;
        private float yaw, pitch, yawOffset, pitchOffset;
        private Perspective perspective;
        private Object world;
        private double glideSpeed;
        private long last;

        private Smooth() { super("Smooth Camera", "Soft camera, F5 and pearl glide", Category.VISUAL, -1); }

        @Override
        public void onEnable() {
            follow = null;
        }

        /** Eases towards the wanted camera; returns {yaw, pitch} and the position through {@link #position()}. */
        public float[] ease(Vec3d wanted, float wantedYaw, float wantedPitch) {
            MinecraftClient mc = MinecraftClient.getInstance();
            long now = System.nanoTime();
            double dt = Math.min(0.1, (now - last) / 1e9);
            last = now;
            Perspective view = mc.options.getPerspective();
            // start fresh after a pause, a new world or an enormous jump
            if (follow == null || world != mc.world || lastWanted.squaredDistanceTo(wanted) > 200.0 * 200.0) {
                follow = wanted;
                offset = Vec3d.ZERO;
                yaw = wantedYaw;
                pitch = wantedPitch;
                yawOffset = pitchOffset = 0;
            } else if (view != perspective && !(perspective == Perspective.FIRST_PERSON && view == Perspective.THIRD_PERSON_BACK)) {
                // other view changes cut instantly
                follow = wanted;
                offset = Vec3d.ZERO;
                yaw = wantedYaw;
                pitch = wantedPitch;
                yawOffset = pitchOffset = 0;
            } else if (view != perspective || lastWanted.squaredDistanceTo(wanted) > 9.0) {
                // glide from where the camera is on screen to the new place
                glideSpeed = view != perspective ? f5Speed.getValue() : pearlSpeed.getValue();
                offset = shown.subtract(wanted);
                follow = wanted;
                if (view != perspective) {
                    yawOffset = MathHelper.wrapDegrees(yaw + yawOffset - wantedYaw);
                    pitchOffset = pitch + pitchOffset - wantedPitch;
                    yaw = wantedYaw;
                    pitch = wantedPitch;
                }
            }
            double k = 1.0 - Math.exp(-dt * lookSpeed.getValue());
            follow = follow.lerp(wanted, k);
            yaw += MathHelper.wrapDegrees(wantedYaw - yaw) * (float) k;
            pitch += (wantedPitch - pitch) * (float) k;
            double keep = Math.exp(-dt * glideSpeed);
            offset = offset.multiply(keep);
            yawOffset *= (float) keep;
            pitchOffset *= (float) keep;
            shown = follow.add(offset);
            lastWanted = wanted;
            perspective = view;
            world = mc.world;
            return new float[]{yaw + yawOffset, pitch + pitchOffset};
        }

        public Vec3d position() {
            return shown;
        }
    }
}
