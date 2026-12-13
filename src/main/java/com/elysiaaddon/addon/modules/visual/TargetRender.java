package com.elysiaaddon.addon.modules.visual;

import com.elysiaaddon.addon.core.Category;
import com.elysiaaddon.addon.render.shader.GpuFx;
import com.elysiaaddon.addon.render.shader.WorldFx;
import java.awt.Color;
import com.elysiaaddon.addon.core.events.AttackEntityEvent;
import com.elysiaaddon.addon.core.events.Render3DEvent;
import com.elysiaaddon.addon.core.settings.BoolSetting;
import com.elysiaaddon.addon.core.settings.ColorSetting;
import com.elysiaaddon.addon.core.settings.DoubleSetting;
import com.elysiaaddon.addon.core.settings.EnumSetting;
import com.elysiaaddon.addon.core.settings.Setting;
import com.elysiaaddon.addon.core.settings.SettingGroup;
import com.elysiaaddon.addon.core.Module;
import com.elysiaaddon.addon.core.color.SettingColor;
import com.elysiaaddon.addon.core.events.EventHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;

public class TargetRender
extends Module {
    private final SettingGroup sgGeneral;
    private final SettingGroup sgColors;
    public final Setting<TargetStyle> style;
    public final Setting<Boolean> autoTarget;
    public final Setting<Boolean> playersOnly;
    public final Setting<Double> maxRange;
    public final Setting<Double> size;
    public final Setting<Double> speed;
    public final Setting<Boolean> hurtFlash;
    public final Setting<Boolean> throughWalls;
    public final Setting<ColorMode> colorMode;
    public final Setting<SettingColor> primaryColor;
    public final Setting<SettingColor> secondaryColor;
    private LivingEntity currentTarget;
    private long lastAttackNano;
    private float fadeAnim;
    private float animTime;
    private double lastTx;
    private double lastTy;
    private double lastTz;
    private float lastHeight;

    public TargetRender() {
        super(Category.VISUAL, "target-render", "Hieu ung khoa muc tieu PvP 3D Shader Core (Soul Ghosts, Jello, Cyber Reticle, Sword Formation).");
        this.sgGeneral = this.settings.getDefaultGroup();
        this.sgColors = this.settings.createGroup("Colors");
        this.style = this.sgGeneral.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("style")).description("Kieu hieu ung kh\u00f3a muc tieu PvP bang GLSL Shader Core.")).defaultValue((Object)TargetStyle.Soul_Ghosts)).build());
        this.autoTarget = this.sgGeneral.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("auto-lock-nearest")).description("Tu dong khoa muc tieu gan nhat trong tam danh ngay ca khi chua click.")).defaultValue((Object)true)).build());
        this.playersOnly = this.sgGeneral.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("players-only")).description("Chi khoa muc tieu la nguoi choi khi bat auto-lock.")).defaultValue((Object)true)).visible(() -> this.autoTarget.get())).build());
        this.maxRange = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("range")).description("Khoang cach toi da duy tri hieu ung muc tieu.")).defaultValue(8.0).min(3.0).sliderMax(24.0).build());
        this.size = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("size")).description("Kich thuoc vong / hieu ung quanh muc tieu.")).defaultValue(1.0).min(0.4).sliderMax(2.5).build());
        this.speed = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("speed")).description("Toc do chuyen dong cua shader.")).defaultValue(1.2).min(0.2).sliderMax(3.5).build());
        this.hurtFlash = this.sgGeneral.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("hurt-flash")).description("Nhay sang ruc ro khi muc tieu bi dinh sat thuong.")).defaultValue((Object)true)).build());
        this.throughWalls = this.sgGeneral.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("through-walls")).description("Hien thi hieu ung muc tieu xuyen tuong.")).defaultValue((Object)true)).build());
        this.colorMode = this.sgColors.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("color-mode")).description("Che do phoi mau shader.")).defaultValue((Object)ColorMode.Cyan_Magenta)).build());
        this.primaryColor = this.sgColors.add((Setting)((ColorSetting.Builder)((ColorSetting.Builder)((ColorSetting.Builder)new ColorSetting.Builder().name("primary-color")).description("Mau chinh.")).defaultValue(new SettingColor(0, 230, 255, 255)).visible(() -> this.colorMode.get() == ColorMode.Custom)).build());
        this.secondaryColor = this.sgColors.add((Setting)((ColorSetting.Builder)((ColorSetting.Builder)((ColorSetting.Builder)new ColorSetting.Builder().name("secondary-color")).description("Mau phu / chuyen sac.")).defaultValue(new SettingColor(255, 50, 210, 255)).visible(() -> this.colorMode.get() == ColorMode.Custom)).build());
        this.currentTarget = null;
        this.lastAttackNano = 0L;
        this.fadeAnim = 0.0f;
        this.animTime = 0.0f;
        this.lastHeight = 1.8f;
    }

    public void onActivate() {
        this.currentTarget = null;
        this.fadeAnim = 0.0f;
        this.animTime = 0.0f;
    }

    public void onDeactivate() {
        this.currentTarget = null;
        this.fadeAnim = 0.0f;
    }

    @EventHandler
    private void onAttack(AttackEntityEvent event) {
        Entity attacked = event.entity;
        if (attacked instanceof LivingEntity living && living != this.mc.player) {
            this.currentTarget = living;
            this.lastAttackNano = System.nanoTime();
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        boolean valid;
        if (this.mc.player == null || this.mc.world == null) {
            return;
        }
        float dt = Math.min(0.1f, Math.max(0.001f, (float)event.frameTime));
        this.animTime += dt * (float)((Double)this.speed.get()).doubleValue();
        long now = System.nanoTime();
        double rangeSq = (Double)this.maxRange.get() * (Double)this.maxRange.get();
        boolean bl = valid = this.currentTarget != null && this.currentTarget.isAlive() && !this.currentTarget.isRemoved() && this.mc.player.squaredDistanceTo((Entity)this.currentTarget) <= rangeSq && ((Boolean)this.autoTarget.get() != false || now - this.lastAttackNano < 4500000000L);
        if (!valid) {
            this.currentTarget = null;
            if (((Boolean)this.autoTarget.get()).booleanValue()) {
                double bestDist = rangeSq;
                for (Entity e : this.mc.world.getEntities()) {
                    double d;
                    LivingEntity living;
                    if (!(e instanceof LivingEntity) || (living = (LivingEntity)e) == this.mc.player || !living.isAlive() || living.isSpectator() || ((Boolean)this.playersOnly.get()).booleanValue() && !(living instanceof PlayerEntity) || !((d = this.mc.player.squaredDistanceTo((Entity)living)) < bestDist)) continue;
                    bestDist = d;
                    this.currentTarget = living;
                }
                valid = this.currentTarget != null;
            }
        }
        float targetFade = valid ? 1.0f : 0.0f;
        this.fadeAnim = MathHelper.lerp((float)Math.min(1.0f, dt * 10.0f), (float)this.fadeAnim, (float)targetFade);
        if (this.fadeAnim < 0.01f) {
            return;
        }
        float tickDelta = event.tickDelta;
        float flash = 0.0f;
        if (this.currentTarget != null) {
            this.lastTx = MathHelper.lerp((double)tickDelta, (double)this.currentTarget.lastX, (double)this.currentTarget.getX());
            this.lastTy = MathHelper.lerp((double)tickDelta, (double)this.currentTarget.lastY, (double)this.currentTarget.getY());
            this.lastTz = MathHelper.lerp((double)tickDelta, (double)this.currentTarget.lastZ, (double)this.currentTarget.getZ());
            this.lastHeight = this.currentTarget.getHeight();
            if (((Boolean)this.hurtFlash.get()).booleanValue() && this.currentTarget.hurtTime > 0) {
                flash = (float)this.currentTarget.hurtTime / 10.0f;
            }
        }
        Vec3d cam = GpuFx.getCameraPos();
        float cx = (float)(this.lastTx - cam.x);
        float cy = (float)(this.lastTy - cam.y);
        float cz = (float)(this.lastTz - cam.z);
        float[] c1 = new float[3];
        float[] c2 = new float[3];
        this.resolveColors(c1, c2, flash);
        float sz = (float)((Double)this.size.get()).doubleValue();
        boolean tw = (Boolean)this.throughWalls.get();
        switch (((TargetStyle)((Object)this.style.get())).ordinal()) {
            case 0: {
                this.renderSoulGhosts(cx, cy, cz, this.lastHeight, sz, c1, c2, flash, tw);
                break;
            }
            case 1: {
                this.renderJelloCylinder(cx, cy, cz, this.lastHeight, sz, c1, c2, flash, tw);
                break;
            }
            case 2: {
                this.renderBillboardTarget(cx, cy + this.lastHeight * 0.52f, cz, sz * 1.05f, 1.3f, 1, c1, c2, flash, tw);
                break;
            }
            case 3: {
                this.renderBillboardTarget(cx, cy + this.lastHeight * 0.52f, cz, sz * 1.15f, 1.0f, 3, c1, c2, flash, tw);
                break;
            }
            case 4: {
                this.renderGroundTarget(cx, cy + 0.04f, cz, sz * 1.1f, 1.25f, 0, c1, c2, flash, tw);
                break;
            }
            case 5: {
                this.renderGroundTarget(cx, cy + this.lastHeight * 0.5f, cz, sz * 1.1f, 1.3f, 5, c1, c2, flash, tw);
                break;
            }
            case 7: {
                this.renderGroundTarget(cx, cy + this.lastHeight * 0.5f, cz, sz * 1.1f, 1.3f, 6, c1, c2, flash, tw);
                break;
            }
            case 6: {
                this.renderGroundTarget(cx, cy + this.lastHeight * 0.5f, cz, sz * 1.1f, 1.3f, 7, c1, c2, flash, tw);
                break;
            }
            case 8: {
                this.renderBillboardTarget(cx, cy + this.lastHeight + 0.55f, cz, sz * 0.65f, 1.3f, 4, c1, c2, flash, tw);
            }
        }
    }

    private void renderSoulGhosts(float cx, float cy, float cz, float h, float sz, float[] c1, float[] c2, float flash, boolean tw) {
        int ghostCount = 3;
        int segments = 26;
        float radius = 0.72f * sz;
        float ribbonHalfH = 0.14f * sz;
        float[] right = new float[3];
        float[] up = new float[3];
        float[] fwd = new float[3];
        WorldFx.axes(right, up, fwd);
        WorldFx.begin();
        for (int g = 0; g < ghostCount; ++g) {
            float phaseOffset = (float)((double)g * Math.PI * 2.0 / (double)ghostCount);
            float seed = (float)g * 0.33f + 0.1f;
            for (int i = 0; i < segments; ++i) {
                float t0 = (float)i / (float)segments;
                float t1 = (float)(i + 1) / (float)segments;
                float time0 = this.animTime * 2.4f - t0 * 1.45f;
                float time1 = this.animTime * 2.4f - t1 * 1.45f;
                float ang0 = time0 + phaseOffset;
                float ang1 = time1 + phaseOffset;
                float r0 = radius * (1.0f + 0.15f * (float)Math.sin(time0 * 1.7f + (float)g));
                float r1 = radius * (1.0f + 0.15f * (float)Math.sin(time1 * 1.7f + (float)g));
                float x0 = cx + (float)Math.cos(ang0) * r0;
                float z0 = cz + (float)Math.sin(ang0) * r0;
                float y0 = cy + h * (0.5f + 0.38f * (float)Math.sin(time0 * 1.45f + phaseOffset));
                float x1 = cx + (float)Math.cos(ang1) * r1;
                float z1 = cz + (float)Math.sin(ang1) * r1;
                float y1 = cy + h * (0.5f + 0.38f * (float)Math.sin(time1 * 1.45f + phaseOffset));
                float w0 = ribbonHalfH * (1.0f - t0 * 0.75f);
                float w1 = ribbonHalfH * (1.0f - t1 * 0.75f);
                float ox0 = up[0] * w0;
                float oy0 = up[1] * w0;
                float oz0 = up[2] * w0;
                float ox1 = up[0] * w1;
                float oy1 = up[1] * w1;
                float oz1 = up[2] * w1;
                float cr0 = MathHelper.lerp((float)t0, (float)c1[0], (float)c2[0]);
                float cg0 = MathHelper.lerp((float)t0, (float)c1[1], (float)c2[1]);
                float cb0 = MathHelper.lerp((float)t0, (float)c1[2], (float)c2[2]);
                float cr1 = MathHelper.lerp((float)t1, (float)c1[0], (float)c2[0]);
                float cg1 = MathHelper.lerp((float)t1, (float)c1[1], (float)c2[1]);
                float cb1 = MathHelper.lerp((float)t1, (float)c1[2], (float)c2[2]);
                float d0 = t0 * 4.0f;
                float d1 = t1 * 4.0f;
                WorldFx.vertex(x0 + ox0, y0 + oy0, z0 + oz0, t0, 1.0f, cr0, cg0, cb0, this.fadeAnim, d0, seed);
                WorldFx.vertex(x0 - ox0, y0 - oy0, z0 - oz0, t0, -1.0f, cr0, cg0, cb0, this.fadeAnim, d0, seed);
                WorldFx.vertex(x1 + ox1, y1 + oy1, z1 + oz1, t1, 1.0f, cr1, cg1, cb1, this.fadeAnim, d1, seed);
                WorldFx.vertex(x0 - ox0, y0 - oy0, z0 - oz0, t0, -1.0f, cr0, cg0, cb0, this.fadeAnim, d0, seed);
                WorldFx.vertex(x1 - ox1, y1 - oy1, z1 - oz1, t1, -1.0f, cr1, cg1, cb1, this.fadeAnim, d1, seed);
                WorldFx.vertex(x1 + ox1, y1 + oy1, z1 + oz1, t1, 1.0f, cr1, cg1, cb1, this.fadeAnim, d1, seed);
            }
        }
        WorldFx.flush("trail", tw, shader -> {
            shader.setUniform1f("uTime", this.animTime);
            shader.setUniform1i("uStyle", 0);
            shader.setUniform1f("uOpacity", this.fadeAnim * (1.0f + flash * 0.4f));
        });
    }

    private void renderJelloCylinder(float cx, float cy, float cz, float h, float sz, float[] c1, float[] c2, float flash, boolean tw) {
        int sides = 32;
        float radius = 0.68f * sz;
        float wave = 0.5f + 0.5f * (float)Math.sin(this.animTime * 2.6f);
        float ringY = cy + wave * h;
        float bandH = 0.48f * h;
        float yBot = Math.max(cy, ringY - bandH * 0.5f);
        float yTop = Math.min(cy + h, ringY + bandH * 0.5f);
        WorldFx.begin();
        for (int i = 0; i < sides; ++i) {
            float u0 = (float)i / (float)sides;
            float u1 = (float)(i + 1) / (float)sides;
            float a0 = (float)((double)u0 * Math.PI * 2.0);
            float a1 = (float)((double)u1 * Math.PI * 2.0);
            float x0 = cx + (float)Math.cos(a0) * radius;
            float z0 = cz + (float)Math.sin(a0) * radius;
            float x1 = cx + (float)Math.cos(a1) * radius;
            float z1 = cz + (float)Math.sin(a1) * radius;
            WorldFx.vertex(x0, yBot, z0, u0, 0.0f, c1[0], c1[1], c1[2], 0.9f, 0.0f, 0.0f);
            WorldFx.vertex(x1, yBot, z1, u1, 0.0f, c1[0], c1[1], c1[2], 0.9f, 0.0f, 0.0f);
            WorldFx.vertex(x1, yTop, z1, u1, 1.0f, c1[0], c1[1], c1[2], 0.9f, 0.0f, 0.0f);
            WorldFx.vertex(x0, yBot, z0, u0, 0.0f, c1[0], c1[1], c1[2], 0.9f, 0.0f, 0.0f);
            WorldFx.vertex(x1, yTop, z1, u1, 1.0f, c1[0], c1[1], c1[2], 0.9f, 0.0f, 0.0f);
            WorldFx.vertex(x0, yTop, z0, u0, 1.0f, c1[0], c1[1], c1[2], 0.9f, 0.0f, 0.0f);
        }
        WorldFx.flush("target", tw, shader -> {
            shader.setUniform1f("uTime", this.animTime);
            shader.setUniform1f("uFlash", flash);
            shader.setUniform1f("uIn", this.fadeAnim);
            shader.setUniform1i("uStyle", 2);
            shader.setUniform3f("uColor2", c2[0], c2[1], c2[2]);
        });
        this.renderGroundTarget(cx, ringY, cz, radius * 1.35f, 1.25f, 0, c1, c2, flash, tw);
    }

    private void renderGroundTarget(float cx, float cy, float cz, float radius, float uvBound, int styleId, float[] c1, float[] c2, float flash, boolean tw) {
        WorldFx.begin();
        float spread = radius * uvBound;
        float x0 = cx - spread;
        float x1 = cx + spread;
        float z0 = cz - spread;
        float z1 = cz + spread;
        WorldFx.vertex(x0, cy, z0, -uvBound, -uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(x1, cy, z0, uvBound, -uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(x1, cy, z1, uvBound, uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(x0, cy, z0, -uvBound, -uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(x1, cy, z1, uvBound, uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(x0, cy, z1, -uvBound, uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.flush("target", tw, shader -> {
            shader.setUniform1f("uTime", this.animTime);
            shader.setUniform1f("uFlash", flash);
            shader.setUniform1f("uIn", this.fadeAnim);
            shader.setUniform1i("uStyle", styleId);
            shader.setUniform3f("uColor2", c2[0], c2[1], c2[2]);
        });
    }

    private void renderBillboardTarget(float cx, float cy, float cz, float radius, float uvBound, int styleId, float[] c1, float[] c2, float flash, boolean tw) {
        float[] right = new float[3];
        float[] up = new float[3];
        float[] fwd = new float[3];
        WorldFx.axes(right, up, fwd);
        float spread = radius * uvBound;
        float rx = right[0] * spread;
        float ry = right[1] * spread;
        float rz = right[2] * spread;
        float ux = up[0] * spread;
        float uy = up[1] * spread;
        float uz = up[2] * spread;
        WorldFx.begin();
        WorldFx.vertex(cx - rx - ux, cy - ry - uy, cz - rz - uz, -uvBound, -uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(cx + rx - ux, cy + ry - uy, cz + rz - uz, uvBound, -uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(cx + rx + ux, cy + ry + uy, cz + rz + uz, uvBound, uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(cx - rx - ux, cy - ry - uy, cz - rz - uz, -uvBound, -uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(cx + rx + ux, cy + ry + uy, cz + rz + uz, uvBound, uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.vertex(cx - rx + ux, cy - ry + uy, cz - rz + uz, -uvBound, uvBound, c1[0], c1[1], c1[2], 1.0f, 0.0f, 0.0f);
        WorldFx.flush("target", tw, shader -> {
            shader.setUniform1f("uTime", this.animTime);
            shader.setUniform1f("uFlash", flash);
            shader.setUniform1f("uIn", this.fadeAnim);
            shader.setUniform1i("uStyle", styleId);
            shader.setUniform3f("uColor2", c2[0], c2[1], c2[2]);
        });
    }

    private void resolveColors(float[] c1, float[] c2, float flash) {
        ColorMode cm = (ColorMode)((Object)this.colorMode.get());
        if (cm == ColorMode.Custom) {
            SettingColor p = (SettingColor)this.primaryColor.get();
            SettingColor s = (SettingColor)this.secondaryColor.get();
            c1[0] = (float)p.r / 255.0f;
            c1[1] = (float)p.g / 255.0f;
            c1[2] = (float)p.b / 255.0f;
            c2[0] = (float)s.r / 255.0f;
            c2[1] = (float)s.g / 255.0f;
            c2[2] = (float)s.b / 255.0f;
        } else if (cm == ColorMode.Cyan_Magenta) {
            c1[0] = 0.05f;
            c1[1] = 0.88f;
            c1[2] = 1.0f;
            c2[0] = 1.0f;
            c2[1] = 0.2f;
            c2[2] = 0.82f;
        } else if (cm == ColorMode.Crimson_Gold) {
            c1[0] = 1.0f;
            c1[1] = 0.16f;
            c1[2] = 0.24f;
            c2[0] = 1.0f;
            c2[1] = 0.78f;
            c2[2] = 0.15f;
        } else if (cm == ColorMode.Emerald_Cyan) {
            c1[0] = 0.1f;
            c1[1] = 0.98f;
            c1[2] = 0.55f;
            c2[0] = 0.05f;
            c2[1] = 0.82f;
            c2[2] = 1.0f;
        } else {
            float h1 = this.animTime * 0.2f % 1.0f;
            float h2 = (h1 + 0.35f) % 1.0f;
            int rgb1 = Color.HSBtoRGB(h1, 0.85f, 1.0f);
            int rgb2 = Color.HSBtoRGB(h2, 0.85f, 1.0f);
            c1[0] = (float)(rgb1 >> 16 & 0xFF) / 255.0f;
            c1[1] = (float)(rgb1 >> 8 & 0xFF) / 255.0f;
            c1[2] = (float)(rgb1 & 0xFF) / 255.0f;
            c2[0] = (float)(rgb2 >> 16 & 0xFF) / 255.0f;
            c2[1] = (float)(rgb2 >> 8 & 0xFF) / 255.0f;
            c2[2] = (float)(rgb2 & 0xFF) / 255.0f;
        }
        if (flash > 0.01f) {
            c1[0] = MathHelper.lerp((float)(flash * 0.7f), (float)c1[0], (float)1.0f);
            c1[1] = MathHelper.lerp((float)(flash * 0.7f), (float)c1[1], (float)0.25f);
            c1[2] = MathHelper.lerp((float)(flash * 0.7f), (float)c1[2], (float)0.35f);
        }
    }

    public static enum TargetStyle {
        Soul_Ghosts,
        Jello_Cylinder,
        Cyber_Reticle,
        Hex_Forcefield,
        Plasma_Ring,
        Orbit_Triangles,
        Orbit_Diamonds,
        Orbit_Crescents,
        Floating_Chevron;

    }

    public static enum ColorMode {
        Custom,
        Cyan_Magenta,
        Crimson_Gold,
        Emerald_Cyan,
        Rainbow;

    }
}

