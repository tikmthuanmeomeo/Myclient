package dev.horizon.skin;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/** Draws the cosmetics: most of them as a layer on the player model, the companion on its own in the world. */
public final class SkinRender {
    /** The state drawn by the Skin screen's preview; it also gets the companion. */
    public static PlayerEntityRenderState preview;

    private static double flapPhase;
    private static long lastFlap;
    private static Vec3d companion;
    private static Object companionWorld;
    private static long lastCompanion;

    public static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) helper.register(new Layer(player));
        });
        WorldRenderEvents.AFTER_ENTITIES.register(SkinRender::renderCompanion);
    }

    private static final class Layer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
        private Layer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
            super(context);
        }

        @Override
        public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state,
                           float limbAngle, float limbDistance) {
            ClientPlayerEntity self = MinecraftClient.getInstance().player;
            if (self == null || state.id != self.getId() || state.invisible || state.spectator) return;
            PlayerEntityModel model = getContextModel();
            float px = 1f / 16f;

            if (SkinModule.WINGS.isEnabled()) {
                float flap = flap(self);
                Shape wing = SkinModule.WINGS.is("Demon") ? Models.DEMON_WING : Models.ANGEL_WING;
                for (int side = 1; side >= -1; side -= 2) {
                    matrices.push();
                    model.body.applyTransform(matrices);
                    matrices.scale(px, px, px);
                    matrices.translate(side * 1.2f, 3.5f, 2.6f);
                    float s = SkinModule.WINGS.size();
                    // mirrored for the right side, swung backwards and flapping around the shoulder
                    matrices.scale(side * s, s, s);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-flap));
                    wing.submit(matrices, queue, light);
                    matrices.pop();
                }
            }
            if (SkinModule.HAT.isEnabled()) {
                matrices.push();
                model.head.applyTransform(matrices);
                matrices.scale(px, px, px);
                float s = SkinModule.HAT.size();
                // grow around the top of the head so a bigger hat still sits on it
                matrices.translate(0f, -8f, 0f);
                matrices.scale(s, s, s);
                matrices.translate(0f, 8f, 0f);
                (SkinModule.HAT.is("Crown") ? Models.CROWN : Models.SANTA).submit(matrices, queue, light);
                matrices.pop();
            }
            if (SkinModule.BACK.isEnabled()) {
                matrices.push();
                model.body.applyTransform(matrices);
                matrices.scale(px, px, px);
                // handle over the right shoulder, scabbard down to the left hip; in front of the wings' roots
                matrices.translate(-2.6f, 0.6f, 3.3f);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-32f));
                float s = SkinModule.BACK.size();
                matrices.scale(s, s, s);
                Models.KATANA.submit(matrices, queue, light);
                matrices.pop();
            }
            if (state == preview && SkinModule.COMPANION.isEnabled()) {
                matrices.push();
                matrices.scale(px, px, px);
                matrices.translate(15f, 1f + (float) Math.sin(System.nanoTime() / 4.0e8) * 1.0f, 0f);
                angel(matrices, queue, light);
                matrices.pop();
            }
        }
    }

    /** Wing angle in degrees: a slow beat at rest, quicker while moving or flying. */
    private static float flap(ClientPlayerEntity self) {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastFlap) / 1e9);
        lastFlap = now;
        boolean air = self.getAbilities().flying || self.isGliding() || !self.isOnGround();
        double speed = Math.hypot(self.getX() - self.lastX, self.getZ() - self.lastZ);
        double rate = air ? 9.0 : speed > 0.05 ? 6.0 : 2.2;
        flapPhase += dt * rate;
        float reach = air ? 24f : speed > 0.05 ? 16f : 9f;
        return 24f + MathHelper.sin((float) flapPhase) * reach;
    }

    private static void angel(MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        float s = SkinModule.COMPANION.size() * 0.85f;
        matrices.scale(s, s, s);
        Models.ANGEL_BODY.submit(matrices, queue, light);
        Models.HALO.submit(matrices, queue, light);
        float beat = 30f + (float) Math.sin(System.nanoTime() / 9.0e7) * 28f;
        for (int side = 1; side >= -1; side -= 2) {
            matrices.push();
            matrices.translate(side * 0.8f, 1.6f, 1.8f);
            matrices.scale(side, 1f, 1f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-beat));
            Models.ANGEL_SMALL_WING.submit(matrices, queue, light);
            matrices.pop();
        }
    }

    private static void renderCompanion(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (!SkinModule.COMPANION.isEnabled() || p == null || mc.world == null || p.isSpectator()) {
            companion = null;
            return;
        }
        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        float yaw = MathHelper.lerpAngleDegrees(tickDelta, p.lastBodyYaw, p.bodyYaw);
        double r = Math.toRadians(yaw);
        // at the player's left and a little behind, level with the shoulder, clear of the wings
        double side = 1.45, back = 0.25;
        Vec3d want = p.getLerpedPos(tickDelta).add(Math.cos(r) * side + Math.sin(r) * back, p.getStandingEyeHeight() - 0.1,
            Math.sin(r) * side - Math.cos(r) * back);
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastCompanion) / 1e9);
        lastCompanion = now;
        if (companion == null || companionWorld != mc.world || companion.squaredDistanceTo(want) > 36.0) companion = want;
        else companion = companion.lerp(want, 1.0 - Math.exp(-dt * 7.0));
        // never let it fall far behind a fast player
        Vec3d lag = companion.subtract(want);
        if (lag.lengthSquared() > 1.44) companion = want.add(lag.normalize().multiply(1.2));
        companionWorld = mc.world;

        Vec3d at = companion.add(0, Math.sin(now / 4.0e8) * 0.07, 0).subtract(mc.gameRenderer.getCamera().getCameraPos());
        MatrixStack matrices = context.matrices();
        matrices.push();
        matrices.translate(at.x, at.y, at.z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - yaw));
        matrices.scale(-1f / 16f, -1f / 16f, 1f / 16f);
        angel(matrices, context.commandQueue(), 0xF000F0);
        matrices.pop();
    }

    private SkinRender() { }
}
