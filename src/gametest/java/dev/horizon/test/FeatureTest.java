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

            // Target ESP, one shot per mode
            ctx.runOnClient(mc -> mc.player.setPitch(10));
            on("Target ESP");
            for (String m : new String[]{"Crescent", "Electric", "Spirits"}) {
                mode("Target ESP", "Mode", m);
                ctx.waitTicks(8);
                shot("esp_" + m);
            }
            off("Target ESP");

            // a pearl thrown while the head is turned away must follow the crosshair
            cmd("item replace entity @a hotbar.1 with ender_pearl 4");
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> mc.player.setYaw(90));
            ctx.waitTicks(20);
            System.out.println("FEAT pearl " + ctx.computeOnClient(mc -> {
                var owner = dev.zenoware.ViewController.getOwner();
                float head = mc.player.getYaw(), cam = dev.zenoware.ViewController.yawOffset();
                mc.player.getInventory().setSelectedSlot(1);
                mc.interactionManager.interactItem(mc.player, net.minecraft.util.Hand.MAIN_HAND);
                return "owner=" + owner + " head=" + head + " camera=" + cam;
            }));
            System.out.println("FEAT pearlVelocity=" + sp.getServer().computeOnServer(v -> {
                for (var e : v.getOverworld().iterateEntities()) {
                    if (e instanceof net.minecraft.entity.projectile.thrown.EnderPearlEntity pe) return String.format("x=%.2f z=%.2f", pe.getVelocity().x, pe.getVelocity().z);
                }
                return "none";
            }));
            off("KillAura");
            System.out.println("FEAT afterOff serverSlot=" + serverSlot());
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
            ctx.waitTicks(20);
            System.out.println("FEAT v2 fighting used=" + (64 - crystalsInHotbar()) + " owner=" + ctx.computeOnClient(mc -> dev.zenoware.ViewController.getOwner().name()));
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
            ctx.getInput().holdMouse(0);
            ctx.waitTicks(15);
            int mid = crystalsInHotbar();
            ctx.waitTicks(20);
            System.out.println("FEAT v2 mining usedMeanwhile=" + (mid - crystalsInHotbar()) + " owner=" + ctx.computeOnClient(mc -> dev.zenoware.ViewController.getOwner().name()));
            ctx.getInput().releaseMouse(0);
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
