package com.elysiaaddon.addon.modules.visual;

import com.elysiaaddon.addon.core.Category;
import com.elysiaaddon.addon.render.ElysiaPipelines;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import java.nio.ByteBuffer;
import com.elysiaaddon.addon.core.events.Render3DEvent;
import com.elysiaaddon.addon.core.renderer.FixedUniformStorage;
import com.elysiaaddon.addon.core.renderer.MeshBuilder;
import com.elysiaaddon.addon.core.renderer.MeshRenderer;
import com.elysiaaddon.addon.core.settings.BoolSetting;
import com.elysiaaddon.addon.core.settings.ColorSetting;
import com.elysiaaddon.addon.core.settings.DoubleSetting;
import com.elysiaaddon.addon.core.settings.EnumSetting;
import com.elysiaaddon.addon.core.settings.Setting;
import com.elysiaaddon.addon.core.settings.SettingGroup;
import com.elysiaaddon.addon.core.Module;
import com.elysiaaddon.addon.core.color.Color;
import com.elysiaaddon.addon.core.color.SettingColor;
import com.elysiaaddon.addon.core.events.EventHandler;
import net.minecraft.client.gl.DynamicUniformStorage;
import net.minecraft.world.World;
import net.minecraft.util.math.Vec3d;

public class SkyShaders
extends Module {
    private static final int SKY_UBO_SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().get();
    private final SettingGroup sgGeneral;
    private final SettingGroup sgEffects;
    private final SettingGroup sgAtmosphere;
    private final SettingGroup sgColors;
    public final Setting<SkyMode> mode;
    public final Setting<SkyPreset> presetSetting;
    public final Setting<SkyStyle> domeStyle;
    public final Setting<SkyResolution> resolution;
    public final Setting<Double> speed;
    public final Setting<Double> brightness;
    public final Setting<Double> opacity;
    public final Setting<Double> scale;
    public final Setting<Double> rotation;
    public final Setting<Double> intensity;
    public final Setting<Double> stars;
    public final Setting<Double> auroraStrength;
    public final Setting<AuroraPalette> auroraPalette;
    public final Setting<Double> starBrightness;
    public final Setting<Double> constellation;
    public final Setting<Boolean> hideClouds;
    public final Setting<Boolean> keepSunMoon;
    public final Setting<Boolean> allowEnd;
    public final Setting<Boolean> matchFog;
    public final Setting<Double> horizonFog;
    public final Setting<Double> horizonFogMix;
    public final Setting<SettingColor> horizonFogColor;
    public final Setting<Boolean> naturalColors;
    public final Setting<Boolean> useCustomColors;
    public final Setting<SettingColor> primaryColor;
    public final Setting<SettingColor> secondaryColor;
    public static volatile SkyShaders INSTANCE;
    // tạo lười: GPU device chưa tồn tại lúc mod khởi tạo
    private FixedUniformStorage<SkyUniform> skyUboStorage;
    private final MeshBuilder skyMesh;
    private final long startTimeMs;

    public SkyShaders() {
        super(Category.VISUAL, "sky-shaders", "Core Shader Skybox GLSL va Procedural Celestial Dome (Aurora, Galaxy, Nebula, Black Hole, Thunderstorm).");
        this.sgGeneral = this.settings.getDefaultGroup();
        this.sgEffects = this.settings.createGroup("Shader Effects");
        this.sgAtmosphere = this.settings.createGroup("Atmosphere");
        this.sgColors = this.settings.createGroup("Colors & Fog");
        this.mode = this.sgGeneral.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("mode")).description("Kieu hien thi shader bau troi (Raymarching Fullscreen GLSL hoac 3D Dome Sphere).")).defaultValue((Object)SkyMode.Raymarching)).build());
        this.presetSetting = this.sgGeneral.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("preset")).description("Chon shader bau troi procedural raymarching.")).defaultValue((Object)SkyPreset.Aurora)).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.domeStyle = this.sgGeneral.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("dome-style")).description("Kieu shader 3D celestial dome.")).defaultValue((Object)SkyStyle.Nebula)).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.resolution = this.sgGeneral.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("resolution")).description("Do phan giai render shader sky (giam de tang FPS tren GPU yeu).")).defaultValue((Object)SkyResolution.Full)).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.speed = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("speed")).description("Toc do chuyen dong cua bau troi.")).defaultValue(1.0).min(0.0).sliderMax(5.0).build());
        this.brightness = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("brightness")).description("Do sang tong the cua shader sky.")).defaultValue(1.0).min(0.1).sliderMax(3.0).build());
        this.opacity = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("opacity")).description("Do trong suot cua celestial dome overlay.")).defaultValue(1.0).min(0.1).max(1.0).sliderMax(1.0).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.scale = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("scale")).description("Ti le phong to / thu nho ket cau shader.")).defaultValue(1.0).min(0.25).sliderMax(3.0).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.rotation = this.sgGeneral.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("rotation")).description("Toc do xoay cua thien the.")).defaultValue(1.0).min(0.0).sliderMax(5.0).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.intensity = this.sgEffects.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("intensity")).description("Cuong do mau sac va do ruc ro.")).defaultValue(1.0).min(0.0).sliderMax(3.0).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.stars = this.sgEffects.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("stars")).description("Mat do hat sao trong bau troi.")).defaultValue(1.0).min(0.0).sliderMax(3.0).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.auroraStrength = this.sgEffects.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("aurora-strength")).description("Cuong do dai cuc quang Aurora Borealis tren vom troi.")).defaultValue(0.75).min(0.0).sliderMax(2.0).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.auroraPalette = this.sgEffects.add((Setting)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)((EnumSetting.Builder)new EnumSetting.Builder().name("aurora-palette")).description("Bang mau cua Aurora Borealis.")).defaultValue((Object)AuroraPalette.Natural)).visible(() -> this.mode.get() == SkyMode.ProceduralDome && (Double)this.auroraStrength.get() > 0.01)).build());
        this.starBrightness = this.sgEffects.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("star-brightness")).description("Do sang cua lop sao lap lanh 3 tang tren dome.")).defaultValue(1.15).min(0.0).sliderMax(2.5).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.constellation = this.sgEffects.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("constellation")).description("Cuong do cac duong chom sao va loi sao.")).defaultValue(0.85).min(0.0).sliderMax(2.0).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.hideClouds = this.sgAtmosphere.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("hide-clouds")).description("An cac khoi may vanilla de bau troi shader hien thi dep nhat.")).defaultValue((Object)true)).build());
        this.keepSunMoon = this.sgAtmosphere.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("keep-sun-moon")).description("Giu lai mat troi va mat trang vanilla.")).defaultValue((Object)false)).build());
        this.allowEnd = this.sgAtmosphere.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("allow-end-sky")).description("Cho phep render shader ca trong chieu khong gian The End.")).defaultValue((Object)true)).build());
        this.matchFog = this.sgAtmosphere.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("match-fog")).description("Tu dong dong bo mau suong mu cua the gioi voi duong chan troi cua shader.")).defaultValue((Object)true)).build());
        this.horizonFog = this.sgAtmosphere.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("horizon-fog")).description("Do day cua lop suong mu chan troi.")).defaultValue(1.0).min(0.0).sliderMax(3.0).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.horizonFogMix = this.sgAtmosphere.add((Setting)((DoubleSetting.Builder)((DoubleSetting.Builder)((DoubleSetting.Builder)new DoubleSetting.Builder().name("horizon-fog-mix")).description("Hoa tron duong chan troi dome vao suong mu.")).defaultValue(0.15).min(0.0).max(1.0).sliderMax(1.0).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.horizonFogColor = this.sgAtmosphere.add((Setting)((ColorSetting.Builder)((ColorSetting.Builder)((ColorSetting.Builder)new ColorSetting.Builder().name("horizon-fog-color")).description("Mau suong mu chan troi dome.")).defaultValue(new SettingColor(18, 12, 38, 255)).visible(() -> this.mode.get() == SkyMode.ProceduralDome && (Double)this.horizonFogMix.get() > 0.01)).build());
        this.naturalColors = this.sgColors.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("natural-colors")).description("Su dung mau sac tu nhien chuan cua preset shader (Raymarching).")).defaultValue((Object)true)).visible(() -> this.mode.get() == SkyMode.Raymarching)).build());
        this.useCustomColors = this.sgColors.add((Setting)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)((BoolSetting.Builder)new BoolSetting.Builder().name("custom-colors")).description("Ghi de mau mac dinh cua dome bang bang mau tuy chon (Dome).")).defaultValue((Object)false)).visible(() -> this.mode.get() == SkyMode.ProceduralDome)).build());
        this.primaryColor = this.sgColors.add((Setting)((ColorSetting.Builder)((ColorSetting.Builder)((ColorSetting.Builder)new ColorSetting.Builder().name("primary-color")).description("Mau chu dao 1 / core nebula color.")).defaultValue(new SettingColor(72, 30, 175, 255)).visible(() -> this.mode.get() == SkyMode.Raymarching && (Boolean)this.naturalColors.get() == false || this.mode.get() == SkyMode.ProceduralDome && (Boolean)this.useCustomColors.get() != false)).build());
        this.secondaryColor = this.sgColors.add((Setting)((ColorSetting.Builder)((ColorSetting.Builder)((ColorSetting.Builder)new ColorSetting.Builder().name("secondary-color")).description("Mau chu dao 2 / accent rim / glow color.")).defaultValue(new SettingColor(242, 82, 184, 255)).visible(() -> this.mode.get() == SkyMode.Raymarching && (Boolean)this.naturalColors.get() == false || this.mode.get() == SkyMode.ProceduralDome && (Boolean)this.useCustomColors.get() != false)).build());
        this.skyMesh = new MeshBuilder(ElysiaPipelines.CUSTOM_SKY);
        this.startTimeMs = System.currentTimeMillis();
        INSTANCE = this;
    }

    public static boolean active() {
        return INSTANCE != null && INSTANCE.isActive();
    }

    public static boolean isRaymarching() {
        return INSTANCE != null && INSTANCE.isActive() && SkyShaders.INSTANCE.mode.get() == SkyMode.Raymarching;
    }

    public static boolean isDome() {
        return INSTANCE != null && INSTANCE.isActive() && SkyShaders.INSTANCE.mode.get() == SkyMode.ProceduralDome;
    }

    public static String preset() {
        return INSTANCE != null ? ((SkyPreset)((Object)SkyShaders.INSTANCE.presetSetting.get())).getTitle() : "Aurora";
    }

    public static String cleanName(String title) {
        if (INSTANCE != null) {
            return ((SkyPreset)((Object)SkyShaders.INSTANCE.presetSetting.get())).getCleanName();
        }
        return title.toLowerCase().replace(" ", "");
    }

    public static float compute() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.speed.get()).floatValue() : 1.0f;
    }

    public static float compute2() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.brightness.get()).floatValue() : 1.0f;
    }

    public static float compute3() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.intensity.get()).floatValue() : 1.0f;
    }

    public static float compute4() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.scale.get()).floatValue() : 1.0f;
    }

    public static float compute5() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.stars.get()).floatValue() : 1.0f;
    }

    public static float compute6() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.rotation.get()).floatValue() : 1.0f;
    }

    public static float compute7() {
        return INSTANCE != null ? ((Double)SkyShaders.INSTANCE.horizonFog.get()).floatValue() : 1.0f;
    }

    public static float getFull() {
        return INSTANCE != null ? ((SkyResolution)((Object)SkyShaders.INSTANCE.resolution.get())).getScale() : 1.0f;
    }

    public static boolean matchFog() {
        return INSTANCE != null && (Boolean)SkyShaders.INSTANCE.matchFog.get() != false;
    }

    public static boolean hideClouds() {
        return INSTANCE != null && (Boolean)SkyShaders.INSTANCE.hideClouds.get() != false;
    }

    public static boolean keepSunMoon() {
        return INSTANCE != null && (Boolean)SkyShaders.INSTANCE.keepSunMoon.get() != false;
    }

    public static boolean allowEndSky() {
        return INSTANCE != null && (Boolean)SkyShaders.INSTANCE.allowEnd.get() != false;
    }

    public static float[][] colors() {
        int[] nArray;
        if (INSTANCE == null) {
            return new float[][]{{0.1f, 0.5f, 1.0f}, {0.8f, 0.2f, 0.9f}};
        }
        if (SkyShaders.INSTANCE.mode.get() == SkyMode.ProceduralDome) {
            SettingColor c1 = (SettingColor)SkyShaders.INSTANCE.primaryColor.get();
            SettingColor c2 = (SettingColor)SkyShaders.INSTANCE.secondaryColor.get();
            return new float[][]{{(float)c1.r / 255.0f, (float)c1.g / 255.0f, (float)c1.b / 255.0f}, {(float)c2.r / 255.0f, (float)c2.g / 255.0f, (float)c2.b / 255.0f}};
        }
        String p = SkyShaders.preset();
        if (!((Boolean)SkyShaders.INSTANCE.naturalColors.get()).booleanValue()) {
            SettingColor c1 = (SettingColor)SkyShaders.INSTANCE.primaryColor.get();
            SettingColor c2 = (SettingColor)SkyShaders.INSTANCE.secondaryColor.get();
            return new float[][]{{(float)c1.r / 255.0f, (float)c1.g / 255.0f, (float)c1.b / 255.0f}, {(float)c2.r / 255.0f, (float)c2.g / 255.0f, (float)c2.b / 255.0f}};
        }
        switch (p) {
            case "Galaxy": {
                int[] nArray2 = new int[2];
                nArray2[0] = 16763274;
                nArray = nArray2;
                nArray2[1] = 9413375;
                break;
            }
            case "Black Hole": {
                int[] nArray3 = new int[2];
                nArray3[0] = 16767392;
                nArray = nArray3;
                nArray3[1] = 16738847;
                break;
            }
            case "Thunderstorm": {
                int[] nArray4 = new int[2];
                nArray4[0] = 13227775;
                nArray = nArray4;
                nArray4[1] = 5923712;
                break;
            }
            case "Nebula": {
                int[] nArray5 = new int[2];
                nArray5[0] = 16727450;
                nArray = nArray5;
                nArray5[1] = 3065343;
                break;
            }
            case "Synthwave": {
                int[] nArray6 = new int[2];
                nArray6[0] = 16722541;
                nArray = nArray6;
                nArray6[1] = 383464;
                break;
            }
            case "Blood Moon": {
                int[] nArray7 = new int[2];
                nArray7[0] = 16726831;
                nArray = nArray7;
                nArray7[1] = 0x5A0A0A;
                break;
            }
            case "Dreamscape": {
                int[] nArray8 = new int[2];
                nArray8[0] = 8300543;
                nArray = nArray8;
                nArray8[1] = 16757703;
                break;
            }
            case "Prism": {
                int[] nArray9 = new int[2];
                nArray9[0] = 14431743;
                nArray = nArray9;
                nArray9[1] = 6356735;
                break;
            }
            default: {
                int[] nArray10 = new int[2];
                nArray10[0] = 2883464;
                nArray = nArray10;
                nArray10[1] = 9063935;
            }
        }
        int[] natural = nArray;
        return new float[][]{SkyShaders.toRgbFloats(natural[0]), SkyShaders.toRgbFloats(natural[1])};
    }

    public static float[] horizon(String text, float[] c1, float[] c2) {
        return switch (text) {
            case "Galaxy" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(790300), c2, 0.1f);
            case "Black Hole" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(657936), c2, 0.06f);
            case "Thunderstorm" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(0x101116), c1, 0.12f);
            case "Nebula" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(789530), c2, 0.08f);
            case "Synthwave" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(1313330), c2, 0.15f);
            case "Blood Moon" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(1573908), c1, 0.18f);
            case "Dreamscape" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(1315890), c1, 0.14f);
            case "Prism" -> SkyShaders.blendColors(SkyShaders.toRgbFloats(0x101017), c2, 0.12f);
            default -> SkyShaders.blendColors(SkyShaders.toRgbFloats(394780), c1, 0.15f);
        };
    }

    public static float[] getHorizonColor() {
        if (INSTANCE != null && SkyShaders.INSTANCE.mode.get() == SkyMode.ProceduralDome) {
            SettingColor fog = (SettingColor)SkyShaders.INSTANCE.horizonFogColor.get();
            return new float[]{(float)fog.r / 255.0f, (float)fog.g / 255.0f, (float)fog.b / 255.0f};
        }
        float[][] c = SkyShaders.colors();
        return SkyShaders.horizon(SkyShaders.preset(), c[0], c[1]);
    }

    private static float[] toRgbFloats(int rgb) {
        return new float[]{(float)(rgb >> 16 & 0xFF) / 255.0f, (float)(rgb >> 8 & 0xFF) / 255.0f, (float)(rgb & 0xFF) / 255.0f};
    }

    private static float[] blendColors(float[] base, float[] tint, float weight) {
        return new float[]{base[0] * (1.0f - weight) + tint[0] * weight, base[1] * (1.0f - weight) + tint[1] * weight, base[2] * (1.0f - weight) + tint[2] * weight};
    }

    public String getInfoString() {
        if (this.mode.get() == SkyMode.Raymarching) {
            return ((SkyPreset)((Object)this.presetSetting.get())).getTitle();
        }
        return ((SkyStyle)((Object)this.domeStyle.get())).name();
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (this.mode.get() != SkyMode.ProceduralDome) {
            return;
        }
        if (this.mc.player == null || this.mc.world == null || this.mc.getFramebuffer() == null) {
            return;
        }
        if (this.mc.world.getRegistryKey() == World.END && !((Boolean)this.allowEnd.get()).booleanValue()) {
            return;
        }
        ElysiaPipelines.ensureCompiled();
        Vec3d cam = this.mc.gameRenderer.getCamera().getCameraPos();
        double r = 64.0;
        int yawSlices = 48;
        int pitchStacks = 24;
        this.skyMesh.begin();
        this.skyMesh.ensureQuadCapacity();
        this.skyMesh.ensureCapacity((yawSlices + 1) * (pitchStacks + 1) * 4, yawSlices * pitchStacks * 6);
        Color col = new Color(255, 255, 255, 255);
        for (int i = 0; i < pitchStacks; ++i) {
            double phi0 = Math.PI * ((double)i / (double)pitchStacks - 0.5);
            double phi1 = Math.PI * ((double)(i + 1) / (double)pitchStacks - 0.5);
            double y0 = Math.sin(phi0) * r;
            double cosPhi0 = Math.cos(phi0) * r;
            double y1 = Math.sin(phi1) * r;
            double cosPhi1 = Math.cos(phi1) * r;
            for (int j = 0; j < yawSlices; ++j) {
                double theta0 = Math.PI * 2 * (double)j / (double)yawSlices;
                double theta1 = Math.PI * 2 * (double)(j + 1) / (double)yawSlices;
                double x00 = Math.cos(theta0) * cosPhi0;
                double z00 = Math.sin(theta0) * cosPhi0;
                double x10 = Math.cos(theta1) * cosPhi0;
                double z10 = Math.sin(theta1) * cosPhi0;
                double x11 = Math.cos(theta1) * cosPhi1;
                double z11 = Math.sin(theta1) * cosPhi1;
                double x01 = Math.cos(theta0) * cosPhi1;
                double z01 = Math.sin(theta0) * cosPhi1;
                this.emitQuad(cam, col, x00, y0, z00, x10, y0, z10, x11, y1, z11, x01, y1, z01);
            }
        }
        float elapsedSec = (float)((double)(System.currentTimeMillis() - this.startTimeMs) / 1000.0 * (Double)this.speed.get());
        SettingColor cA = (SettingColor)this.primaryColor.get();
        SettingColor cB = (SettingColor)this.secondaryColor.get();
        SettingColor fog = (SettingColor)this.horizonFogColor.get();
        if (this.skyUboStorage == null) {
            this.skyUboStorage = new FixedUniformStorage<>("Elysia-CustomSky-UBO", SKY_UBO_SIZE, 2);
        }
        this.skyUboStorage.clear();
        GpuBufferSlice[] slices = this.skyUboStorage.writeAll(new SkyUniform[]{new SkyUniform(elapsedSec, ((SkyStyle)((Object)this.domeStyle.get())).ordinal(), ((Double)this.brightness.get()).floatValue(), ((Double)this.opacity.get()).floatValue(), ((Double)this.auroraStrength.get()).floatValue(), ((AuroraPalette)((Object)this.auroraPalette.get())).ordinal(), ((Double)this.constellation.get()).floatValue(), ((Double)this.starBrightness.get()).floatValue(), (float)cA.r / 255.0f, (float)cA.g / 255.0f, (float)cA.b / 255.0f, (Boolean)this.useCustomColors.get() != false ? 1.0f : 0.0f, (float)cB.r / 255.0f, (float)cB.g / 255.0f, (float)cB.b / 255.0f, ((Double)this.horizonFogMix.get()).floatValue(), (float)fog.r / 255.0f, (float)fog.g / 255.0f, (float)fog.b / 255.0f, 1.0f)});
        MeshRenderer.begin().attachments(this.mc.getFramebuffer()).pipeline(ElysiaPipelines.CUSTOM_SKY).mesh(this.skyMesh).uniform("CustomSkyConfig", slices[0]).end();
    }

    private void emitQuad(Vec3d cam, Color col, double x0, double y0, double z0, double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3) {
        int v0 = this.skyMesh.vec3(cam.x + x0, y0, cam.z + z0).vec2(0.0, 0.0).color(col).next();
        int v1 = this.skyMesh.vec3(cam.x + x1, y1, cam.z + z1).vec2(1.0, 0.0).color(col).next();
        int v2 = this.skyMesh.vec3(cam.x + x2, y2, cam.z + z2).vec2(1.0, 1.0).color(col).next();
        int v3 = this.skyMesh.vec3(cam.x + x3, y3, cam.z + z3).vec2(0.0, 1.0).color(col).next();
        this.skyMesh.quad(v0, v1, v2, v3);
    }

    public static enum SkyMode {
        Raymarching("Raymarching (GLSL Screen)"),
        ProceduralDome("Procedural Dome (3D Sphere)");

        private final String title;

        private SkyMode(String title) {
            this.title = title;
        }

        public String toString() {
            return this.title;
        }
    }

    public static enum SkyPreset {
        Aurora("Aurora", "aurora"),
        Galaxy("Galaxy", "galaxy"),
        Black_Hole("Black Hole", "blackhole"),
        Thunderstorm("Thunderstorm", "thunderstorm"),
        Nebula("Nebula", "nebula"),
        Synthwave("Synthwave", "synthwave"),
        Blood_Moon("Blood Moon", "bloodmoon"),
        Dreamscape("Dreamscape", "dreamscape"),
        Prism("Prism", "prism");

        private final String title;
        private final String cleanName;

        private SkyPreset(String title, String cleanName) {
            this.title = title;
            this.cleanName = cleanName;
        }

        public String getTitle() {
            return this.title;
        }

        public String getCleanName() {
            return this.cleanName;
        }
    }

    public static enum SkyStyle {
        Nebula,
        BlackHole,
        Storm,
        Plasma,
        Silk,
        Tendrils,
        StarryNight,
        DuskShootingStars;

    }

    public static enum SkyResolution {
        Full(1.0f),
        Res_75(0.75f),
        Res_50(0.5f);

        private final float scale;

        private SkyResolution(float scale) {
            this.scale = scale;
        }

        public float getScale() {
            return this.scale;
        }
    }

    public static enum AuroraPalette {
        Natural,
        Arctic,
        Crimson,
        Theme;

    }

    private record SkyUniform(float time, float style, float brightness, float opacity, float auroraStrength, float auroraPalette, float constellation, float starBrightness, float cAr, float cAg, float cAb, float useCustomColors, float cBr, float cBg, float cBb, float horizonFogMix, float fogR, float fogG, float fogB, float extra) implements DynamicUniformStorage.Uploadable
    {
        public void write(ByteBuffer buffer) {
            Std140Builder.intoBuffer((ByteBuffer)buffer).putVec4(this.time, this.style, this.brightness, this.opacity).putVec4(this.auroraStrength, this.auroraPalette, this.constellation, this.starBrightness).putVec4(this.cAr, this.cAg, this.cAb, this.useCustomColors).putVec4(this.cBr, this.cBg, this.cBb, this.horizonFogMix).putVec4(this.fogR, this.fogG, this.fogB, this.extra);
        }
    }
}

