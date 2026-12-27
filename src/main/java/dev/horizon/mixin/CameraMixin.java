package dev.horizon.mixin;

import dev.horizon.modules.CameraModules;
import dev.zenoware.ViewController;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the camera on its own rotation while the player's head is turned by AutoCrystal / AutoAnchor. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPos(double x, double y, double z);
    @Shadow protected abstract void moveBy(float x, float y, float z);
    @Shadow protected abstract float clipToSpace(float distance);
    @Shadow public abstract boolean isThirdPerson();
    @Shadow public abstract Entity getFocusedEntity();

    @Inject(method = "method_19321", at = @At("TAIL"))
    private void horizon$update(World area, Entity focused, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        Entity entity = getFocusedEntity();
        if (entity == null) return;
        if (CameraModules.FREE_CAM.isRuntimeActive()) {
            CameraModules.FreeCam cam = CameraModules.FREE_CAM;
            setRotation(cam.yaw, cam.pitch);
            Vec3d at = cam.fly();
            setPos(at.x, at.y, at.z);
        } else if (CameraModules.FREE_LOOK.isRuntimeActive()) {
            CameraModules.FreeLook look = CameraModules.FREE_LOOK;
            setRotation(look.yaw, look.pitch);
            orbit(entity, tickDelta);
        } else {
            if (ViewController.isIndependentView()) {
                setRotation(ViewController.getYawOffset(), ViewController.getY());
                orbit(entity, tickDelta);
            }
            if (CameraModules.SMOOTH.isRuntimeActive()) {
                Camera self = (Camera) (Object) this;
                float[] rot = CameraModules.SMOOTH.ease(self.getCameraPos(), self.getYaw(), self.getPitch());
                Vec3d at = CameraModules.SMOOTH.position();
                setRotation(rot[0], rot[1]);
                setPos(at.x, at.y, at.z);
            }
        }
    }

    private void orbit(Entity entity, float tickDelta) {
        Vec3d p = entity.getLerpedPos(tickDelta).add(0.0, entity.getStandingEyeHeight(), 0.0);
        setPos(p.x, p.y, p.z);
        if (isThirdPerson()) {
            moveBy(-clipToSpace(4.0f), 0.0f, 0.0f);
        }
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "method_19318", at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true, require = 1)
    private void horizon$viewClip(float wanted, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        Float distance = dev.horizon.modules.ViewClip.distance();
        if (distance != null) cir.setReturnValue(distance);
    }
}
