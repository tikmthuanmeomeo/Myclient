package dev.zenoware;

import dev.zenoware.ClientLog;
import dev.zenoware.module.AutoAnchor;
import dev.zenoware.module.AutoCrystal;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.EntityPose;
import net.minecraft.client.option.Perspective;
public final class ViewController {
    private static final Lease LEASE = new Lease();
    private static Perspective perspective;
    private static Perspective perspective2;
    private static float floatValue;
    private static float y;
    private static Vec3d vec3d;
    private static Vec3d vec3d2;

    public static boolean isOwner(Owner owner2) {
        ViewController.getOwner();
        return LEASE.isHeldBy(owner2);
    }

    public static void acquire(Owner owner3) {
        MinecraftClient client2 = MinecraftClient.getInstance();
        ViewController.getOwner();
        if (LEASE.isHeldBy(owner3)) {
            if (ViewController.LEASE.owner == owner3) {
                if (!ViewController.isIndependent(owner3)) {
                    ViewController.applyPerspective(owner3);
                }
            } else {
                if (ViewController.isIndependent(ViewController.LEASE.owner) && ViewController.isIndependent(owner3) && LEASE.isValid(client2.player, client2.world, client2.player != null && client2.player.isAlive())) {
                    LEASE.claim(owner3, client2.player, client2.world);
                    ViewController.trackPerspective();
                    return;
                }
                if (ViewController.isIndependent(ViewController.LEASE.owner)) {
                    ViewController.tick(ViewController.LEASE.owner);
                }
                if (ViewController.LEASE.owner == Owner.NONE && !ViewController.isIndependent(owner3)) {
                    perspective = client2.options.getPerspective();
                }
                if (LEASE.claim(owner3, client2.player, client2.world)) {
                    floatValue = client2.player.getYaw();
                    y = client2.player.getPitch();
                    perspective2 = client2.options.getPerspective();
                    if (ViewController.isIndependent(owner3) && perspective2.isFrontView()) {
                        floatValue += 180.0f;
                        y = -y;
                    }
                    vec3d = owner3 == Owner.FREECAM ? client2.player.getEntityPos().add(0.0, (double)client2.player.getEyeHeight(EntityPose.STANDING), 0.0) : client2.player.getEyePos();
                    vec3d2 = vec3d;
                    if (!ViewController.isIndependent(owner3)) {
                        ViewController.applyPerspective(owner3);
                    } else {
                        ViewController.announce("acquired");
                    }
                }
            }
        }
    }

    public static void tick(Owner owner4) {
        if (ViewController.LEASE.owner == owner4) {
            MinecraftClient client3 = MinecraftClient.getInstance();
            if (ViewController.isIndependent(owner4) && LEASE.isValid(client3.player, client3.world, client3.player != null && client3.player.isAlive())) {
                ViewController.trackPerspective();
                float[] fs = ViewController.mirrored(floatValue, y, client3.options.getPerspective().isFrontView());
                client3.player.setYaw(fs[0]);
                client3.player.setPitch(fs[1]);
                if (owner4 == Owner.SCAFFOLD) {
                    client3.player.setHeadYaw(fs[0]);
                }
                client3.player.lastYaw = fs[0];
                client3.player.lastPitch = fs[1];
            }
            ViewController.release();
        }
    }

    private static boolean isLeaseValid() {
        MinecraftClient client4 = MinecraftClient.getInstance();
        boolean allowUnfocused = ViewController.LEASE.owner == Owner.ELYTRA;
        return LEASE.isValid(client4.player, client4.world, client4.player != null && client4.player.isAlive()) && client4.currentScreen == null && (allowUnfocused || client4.isWindowFocused()) && !client4.player.isSpectator();
    }

    public static void release() {
        if (ViewController.isIndependent(ViewController.LEASE.owner)) {
            ViewController.announce("released");
        }
        if (perspective != null) {
            MinecraftClient.getInstance().options.setPerspective(perspective);
        }
        perspective = null;
        perspective2 = null;
        LEASE.release(ViewController.LEASE.owner);
        vec3d2 = vec3d = Vec3d.ZERO;
        y = 0.0f;
        floatValue = 0.0f;
    }

    public static Owner getOwner() {
        if (ViewController.LEASE.owner == Owner.AUTOANCHOR) {
            AutoAnchor autoAnchor = AutoAnchor.getAutoAnchor();
            if (!ViewController.isLeaseValid() || autoAnchor == null || !autoAnchor.isVisibleMode()) {
                ViewController.tick(Owner.AUTOANCHOR);
            }
        }
        if (ViewController.LEASE.owner == Owner.AUTOCRYSTAL) {
            AutoCrystal autoCrystal = AutoCrystal.getAutoCrystal();
            if (!ViewController.isLeaseValid() || autoCrystal == null || !autoCrystal.isRendering()) {
                ViewController.tick(Owner.AUTOCRYSTAL);
            }
        }
        MinecraftClient client5 = MinecraftClient.getInstance();
        if (ViewController.LEASE.owner != Owner.NONE && !LEASE.isValid(client5.player, client5.world, client5.player != null && client5.player.isAlive())) {
            ViewController.release();
        }
        if (ViewController.isIndependent(ViewController.LEASE.owner)) {
            ViewController.trackPerspective();
        }
        return ViewController.LEASE.owner;
    }

    private static boolean isIndependent(Owner owner5) {
        return owner5 == Owner.AURA || owner5 == Owner.ELYTRA || owner5 == Owner.MACE || owner5 == Owner.AUTOTRAP || owner5 == Owner.AUTOWEB || owner5 == Owner.AUTOANCHOR || owner5 == Owner.AUTOCRYSTAL || owner5 == Owner.SCAFFOLD || owner5 == Owner.PEARLCATCH || owner5 == Owner.WINDHOP;
    }

    public static boolean isIndependentView() {
        return ViewController.isIndependent(ViewController.getOwner());
    }

    private static void trackPerspective() {
        Perspective perspective3 = MinecraftClient.getInstance().options.getPerspective();
        if (perspective2 != null && perspective2.isFrontView() != perspective3.isFrontView()) {
            floatValue += perspective3.isFrontView() ? 180.0f : -180.0f;
            y = -y;
        }
        perspective2 = perspective3;
    }

    public static boolean isFreecam() {
        return ViewController.getOwner() == Owner.FREECAM;
    }

    public static void rotateFreecam(double d, double d2) {
        floatValue += (float)d * 0.15f;
        float f = ViewController.isFreecam() ? 90.0f : 89.0f;
        y = MathHelper.clamp((float)(y + (float)d2 * 0.15f), (float)(-f), (float)f);
    }

    public static float getYawOffset() {
        return floatValue;
    }

    public static float yawOffset() {
        return MinecraftClient.getInstance().options.getPerspective().isFrontView() ? floatValue - 180.0f : floatValue;
    }

    public static float getY() {
        return y;
    }

    public static Vec3d cameraPos(float f2) {
        return vec3d2.lerp(vec3d, (double)f2);
    }

    public static void moveFreecam(double d3, double d4, boolean flag) {
        MinecraftClient client6 = MinecraftClient.getInstance();
        vec3d2 = vec3d;
        if (ViewController.isFreecam() && client6.currentScreen == null && client6.isWindowFocused()) {
            
        }
    }

    private static void applyPerspective(Owner owner6) {
        Perspective perspective5;
        Perspective perspective4;
        MinecraftClient client7 = MinecraftClient.getInstance();
        Perspective class_54982 = perspective4 = perspective == null ? client7.options.getPerspective() : perspective;
        Perspective class_54983 = owner6 == Owner.FREECAM ? perspective4 : (perspective5 = Perspective.THIRD_PERSON_BACK);
        if (client7.options.getPerspective() != perspective5) {
            client7.options.setPerspective(perspective5);
        }
    }

    public static float[] mirrored(float f3, float f4, boolean flag2) {
        return new float[]{flag2 ? f3 - 180.0f : f3, flag2 ? -f4 : f4};
    }

    private static void announce(String text) {
        if (ViewController.LEASE.owner == Owner.SCAFFOLD) {
            ClientLog.debug("Scaffold", "Independent view {}", text);
        } else if (ViewController.LEASE.owner == Owner.AUTOTRAP) {
            ClientLog.info("AutoTrap", "Independent view {}", text);
        } else if (ViewController.LEASE.owner == Owner.AUTOWEB) {
            ClientLog.info("AutoWeb", "Independent view {}", text);
        } else if (ViewController.LEASE.owner == Owner.AUTOANCHOR) {
            ClientLog.info("AutoAnchor", "Independent view {}", text);
        } else if (ViewController.LEASE.owner == Owner.AUTOCRYSTAL) {
            ClientLog.debug("AutoCrystal", "Independent view {}", text);
        } else if (ViewController.LEASE.owner == Owner.PEARLCATCH) {
            ClientLog.info("PearlCatch", "Silent view {}", text);
        } else if (ViewController.LEASE.owner == Owner.WINDHOP) {
            ClientLog.info("WindHop", "Silent view {}", text);
        } else {
            if (ViewController.LEASE.owner == Owner.AURA) {
                ClientLog.debug("Aura", "Independent view {}", text);
            }
            if (ViewController.LEASE.owner == Owner.MACE) {
                ClientLog.debug("Mace", "Independent view {}", text);
            }
        }
    }

    private ViewController() {
    }

    static {
        vec3d = Vec3d.ZERO;
        vec3d2 = Vec3d.ZERO;
    }

    public static enum Owner {
        NONE,
        SCAFFOLD,
        AUTOTRAP,
        AUTOWEB,
        AUTOANCHOR,
        ELYTRA,
        AURA,
        MACE,
        AUTOCRYSTAL,
        WINDHOP,
        PEARLCATCH,
        FREELOOK,
        FREECAM;

    }

    public static final class Lease {
        private Owner owner = Owner.NONE;
        private Object lock;
        private Object lock2;

        public Owner getOwner() {
            return this.owner;
        }

        public boolean isHeldBy(Owner owner7) {
            if (owner7 == Owner.SCAFFOLD) {
                return this.owner == Owner.NONE || this.owner == owner7;
            }
            if (Lease.isOwner(owner7)) {
                return this.owner == Owner.NONE || this.owner == Owner.SCAFFOLD || Lease.isOwner(this.owner);
            }
            if (owner7 == Owner.ELYTRA) {
                return this.owner == Owner.NONE || this.owner == Owner.ELYTRA || this.owner == Owner.AURA || this.owner == Owner.SCAFFOLD || Lease.isOwner(this.owner);
            }
            if (owner7 == Owner.AURA) {
                return this.owner == Owner.NONE || this.owner == Owner.ELYTRA || this.owner == Owner.SCAFFOLD || Lease.isOwner(this.owner) || this.owner == owner7;
            }
            if (owner7 == Owner.MACE) {
                return this.owner == Owner.NONE || this.owner == Owner.SCAFFOLD || Lease.isOwner(this.owner) || this.owner == Owner.AURA || this.owner == owner7;
            }
            if (owner7 == Owner.AUTOCRYSTAL) {
                return this.owner == Owner.NONE || this.owner == Owner.SCAFFOLD || Lease.isOwner(this.owner) || this.owner == Owner.AURA || this.owner == owner7;
            }
            if (owner7 == Owner.WINDHOP) {
                return this.owner != Owner.FREELOOK && this.owner != Owner.FREECAM && this.owner != Owner.PEARLCATCH;
            }
            if (owner7 != Owner.PEARLCATCH) {
                return owner7 == Owner.FREELOOK ? this.owner != Owner.FREECAM : true;
            }
            return this.owner != Owner.FREELOOK && this.owner != Owner.FREECAM;
        }

        private static boolean isOwner(Owner owner8) {
            return owner8 == Owner.AUTOTRAP || owner8 == Owner.AUTOWEB || owner8 == Owner.AUTOANCHOR;
        }

        public boolean claim(Owner owner9, Object obj, Object obj2) {
            if (!this.isHeldBy(owner9)) {
                return false;
            }
            this.owner = owner9;
            this.lock = obj;
            this.lock2 = obj2;
            return true;
        }

        public boolean isValid(Object obj3, Object obj4, boolean flag3) {
            return obj3 != null && flag3 && this.lock == obj3 && this.lock2 == obj4;
        }

        public boolean release(Owner owner10) {
            if (this.owner != owner10) {
                return false;
            }
            this.owner = Owner.NONE;
            this.lock2 = null;
            this.lock = null;
            return true;
        }
    }
}

