package dev.horizon.test;

import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public class FeatureTest implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private TestSingleplayerContext sp;
    private int gy;
    private boolean silent;

    private static Module module(String name) {
        for (Module m : Zenoware.getInstance().getModuleManager().all()) if (m.getName().equals(name)) return m;
        throw new AssertionError(name);
    }

    private void cmd(String c) { sp.getServer().runCommand(c); }
    private void on(String name) { ctx.runOnClient(mc -> module(name).enable()); }
    private void off(String name) { ctx.runOnClient(mc -> module(name).disable()); }

    private String block(int x, int y, int z) {
        return sp.getServer().computeOnServer(s -> s.getOverworld().getBlockState(new BlockPos(x, y, z)).getBlock().getTranslationKey().replace("block.minecraft.", ""));
    }

    private void tp(double x, double y, double z) {
        cmd("tp @a " + x + " " + y + " " + z + " 0 0");
        ctx.waitTicks(15);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            sp = world;
            sp.getClientWorld().waitForChunksRender();
            cmd("difficulty peaceful");
            ctx.waitTicks(30);
            gy = ctx.computeOnClient(mc -> (int) Math.round(mc.player.getY()));
            // start from a clean slate: the shipped settings switch a lot on
            ctx.runOnClient(mc -> {
                for (Module m : Zenoware.getInstance().getModuleManager().all()) m.disable();
                mc.onWindowFocusChanged(true);
            });
            cmd("time set noon");
            cmd("difficulty easy");
            cmd("gamemode survival @a");

            // KillAura with silent swap against a mob, holding dirt
            tp(0.5, gy, 0.5);
            cmd("item replace entity @a hotbar.0 with dirt");
            cmd("item replace entity @a hotbar.3 with netherite_sword");
            cmd("summon zombie 0.5 " + gy + " 2.8 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"t\"],attributes:[{id:\"minecraft:max_health\",base:400}],Health:400f}");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            mode("KillAura", "Hit Mode", "1.9");
            mode("KillAura", "Auto Swap", "Silent");
            ctx.runOnClient(mc -> {
                for (var st : module("KillAura").getSettings()) {
                    if (st.getName().equals("Mobs") && st instanceof BooleanSetting z && !z.getValue()) z.toggle();
                    if (st.getName().equals("Smart Crit") && st instanceof BooleanSetting z && z.getValue()) z.toggle();
                }
            });
            double before = zombieHealth();
            on("KillAura");
            ctx.waitTicks(60);
            System.out.println("FEAT silent damage=" + (before - zombieHealth()) + " clientSlot=" + ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot())
                + " serverSlot=" + serverSlot() + " hudTarget=" + ctx.computeOnClient(mc -> String.valueOf(dev.zenoware.SharedRenderEffects.getLivingEntity())));

            // changing slot in the middle of a silent swap: still the sword's damage
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(5));
            ctx.waitTicks(20);
            double mid = zombieHealth();
            ctx.waitTicks(60);
            System.out.println("FEAT silent afterSlotChange damage=" + (mid - zombieHealth()) + " serverSlot=" + serverSlot());
            off("KillAura");
            ctx.waitTicks(5);
            System.out.println("FEAT afterOff serverSlot=" + serverSlot() + " clientSlot=" + ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()));

            // pearl: the target is to the side, the camera looks straight ahead (+z)
            cmd("kill @e[type=zombie]");
            tp(0.5, gy, 0.5);
            cmd("summon zombie 2.4 " + gy + " 0.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,attributes:[{id:\"minecraft:max_health\",base:400}],Health:400f}");
            cmd("item replace entity @a hotbar.1 with ender_pearl 4");
            ctx.runOnClient(mc -> { mc.player.setYaw(0); mc.player.setPitch(0); mc.player.getInventory().setSelectedSlot(1); });
            mode("KillAura", "Auto Swap", "None");
            ctx.runOnClient(mc -> {
                for (var st : module("KillAura").getSettings()) if (st.getName().equals("Only Sword") && st instanceof BooleanSetting z && z.getValue()) z.toggle();
            });
            ctx.waitTicks(5);
            on("KillAura");
            ctx.waitTicks(30);
            System.out.println("FEAT pearlSetup " + ctx.computeOnClient(mc -> {
                StringBuilder b = new StringBuilder("auraOn=" + module("KillAura").isRuntimeActive() + " canAct=" + dev.zenoware.InteractionCoordinator.canAct());
                for (var e : mc.world.getEntities()) if (e instanceof net.minecraft.entity.mob.ZombieEntity) b.append(" zombie@").append(e.distanceTo(mc.player)).append(" alive=").append(e.isAlive());
                for (var st : module("KillAura").getSettings()) if (java.util.List.of("Mobs", "Rotation", "Only Sword", "Attack Range").contains(st.getName())) b.append(' ').append(st.getName()).append('=').append(st.getValue());
                return b.toString();
            }));
            System.out.println("FEAT pearl " + ctx.computeOnClient(mc -> {
                String info = "owner=" + dev.zenoware.ViewController.getOwner() + " head=" + mc.player.getYaw() + " camera=" + dev.zenoware.ViewController.yawOffset();
                mc.interactionManager.interactItem(mc.player, net.minecraft.util.Hand.MAIN_HAND);
                return info + " headAfter=" + mc.player.getYaw();
            }));
            ctx.waitTicks(2);
            System.out.println("FEAT pearlVelocity=" + sp.getServer().computeOnServer(v -> {
                for (var e : v.getOverworld().iterateEntities()) {
                    if (e instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pe) return String.format("x=%.2f z=%.2f", pe.getVelocity().x, pe.getVelocity().z);
                }
                return "none";
            }));
            off("KillAura");
            cmd("kill @e[type=zombie]");
            cmd("kill @e[type=ender_pearl]");
            ctx.waitTicks(20);

            // FeetPlace preview and SpeedMine's growing box
            cmd("clear @a");
            tp(10.5, gy, 0.5);
            cmd("item replace entity @a hotbar.0 with obsidian 64");
            cmd("setblock 10 " + gy + " 4 obsidian");
            cmd("item replace entity @a hotbar.1 with iron_pickaxe");
            ctx.runOnClient(mc -> mc.player.setPitch(45));
            on("FeetPlace");
            ctx.waitTicks(20);
            shot("feet");
            off("FeetPlace");
            tp(10.5, gy, 1.5);
            cmd("fill 9 " + gy + " 0 11 " + gy + " 2 air");
            ctx.runOnClient(mc -> { mc.player.setPitch(20); mc.player.setYaw(0); });
            on("SpeedMine");
            ctx.runOnClient(mc -> mc.interactionManager.attackBlock(new BlockPos(10, gy, 4), Direction.NORTH));
            ctx.waitTicks(60);
            shot("mine");
            off("SpeedMine");

            // AutoCrystal V2: fights, lets go while mining, then goes on
            cmd("difficulty hard");
            tp(30.5, gy, 0.5);
            cmd("fill 24 " + (gy - 1) + " -6 36 " + (gy - 1) + " 8 obsidian");
            cmd("effect give @a resistance infinite 4");
            cmd("attribute @p minecraft:explosion_knockback_resistance base set 1");
            cmd("attribute @p minecraft:knockback_resistance base set 1");
            cmd("item replace entity @a hotbar.0 with end_crystal 64");
            cmd("item replace entity @a hotbar.1 with iron_pickaxe");
            cmd("item replace entity @a weapon.offhand with totem_of_undying");
            ctx.waitTicks(10);
            on("FakePlayer");
            ctx.waitTicks(10);
            tp(30.5, gy, -2.5);
            ctx.runOnClient(mc -> {
                mc.player.setYaw(0);
                mc.player.setPitch(30);
                mc.player.getInventory().setSelectedSlot(0);
                mc.onWindowFocusChanged(true);
            });
            on("AutoCrystal V2");
            for (int i = 1; i <= 3; i++) {
                ctx.waitTicks(10);
                System.out.println("FEAT v2 fighting t=" + i * 10 + " used=" + (64 - crystalsInHotbar()) + " target=" + fakeHealth());
            }
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
            ctx.getInput().holdMouse(0);
            ctx.waitTicks(10);
            int mid2 = crystalsInHotbar();
            ctx.waitTicks(30);
            System.out.println("FEAT v2 mining usedMeanwhile=" + (mid2 - crystalsInHotbar()) + " owner=" + ctx.computeOnClient(mc -> dev.zenoware.ViewController.getOwner().name()) + " target=" + fakeHealth());
            ctx.getInput().releaseMouse(0);
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            int resume = crystalsInHotbar();
            ctx.waitTicks(30);
            System.out.println("FEAT v2 resumed used=" + (resume - crystalsInHotbar()) + " target=" + fakeHealth());
            off("AutoCrystal V2");
            off("FakePlayer");

            ctx.runOnClient(mc -> mc.setScreen(new dev.horizon.gui.SkinScreen()));
            ctx.waitTicks(10);
            shot("skin_panel");
            ctx.runOnClient(mc -> mc.setScreen(new dev.horizon.gui.HudEditorScreen()));
            ctx.waitTicks(10);
            shot("hud_panel");
        }
    }

    private String fakeHealth() {
        return ctx.computeOnClient(mc -> {
            StringBuilder b = new StringBuilder();
            for (var p : mc.world.getPlayers()) if (p != mc.player) b.append(String.format("hp%.1f@%.1f ", p.getHealth() + p.getAbsorptionAmount(), p.distanceTo(mc.player)));
            return b.toString();
        });
    }

    private double zombieHealth() {
        return sp.getServer().computeOnServer(v -> {
            for (var e : v.getOverworld().iterateEntities()) {
                if (e instanceof net.minecraft.entity.mob.ZombieEntity z) return (double) z.getHealth();
            }
            return 0.0;
        });
    }

    private int serverSlot() {
        return sp.getServer().computeOnServer(v -> v.getPlayerManager().getPlayerList().get(0).getInventory().getSelectedSlot());
    }

    private int crystalsInHotbar() {
        return ctx.computeOnClient(mc -> mc.player.getInventory().getStack(0).getCount());
    }

    private void click(double x, double y, int button) {
        ctx.getInput().setCursorPos(x, y);
        ctx.waitTick();
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(2);
    }

    private void mode(String module, String setting, String value) {
        ctx.runOnClient(mc -> {
            for (var st : module(module).getSettings()) {
                if (st.getName().equals(setting) && st instanceof dev.zenoware.module.ModeSetting m) m.setValue(value);
            }
        });
    }

    private String away() {
        return ctx.computeOnClient(mc -> String.format("%.2f", mc.gameRenderer.getCamera().getCameraPos().distanceTo(mc.player.getEyePos())));
    }

    private void shot(String name) {
        java.nio.file.Path p = ctx.takeScreenshot(name);
        try {
            String b = java.util.Base64.getEncoder().encodeToString(java.nio.file.Files.readAllBytes(p));
            for (int i = 0; i < b.length(); i += 4000) System.out.println("SHOT " + name + " " + b.substring(i, Math.min(b.length(), i + 4000)));
        } catch (Exception e) {
            System.out.println("FEAT shot error " + e);
        }
    }

}
