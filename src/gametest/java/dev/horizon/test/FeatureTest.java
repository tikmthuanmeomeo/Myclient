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
            ctx.runOnClient(mc -> {
                for (Module m : Zenoware.getInstance().getModuleManager().all()) m.disable();
                mc.onWindowFocusChanged(true);
            });
            cmd("time set noon");
            cmd("difficulty easy");
            cmd("gamemode survival @a");

            // FeetPlace, standing off centre next to grass
            tp(0.8, gy, 0.5);
            cmd("setblock 1 " + gy + " 0 short_grass");
            cmd("item replace entity @a hotbar.2 with obsidian 64");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> mc.player.setPitch(40));
            on("FeetPlace");
            ctx.waitTicks(2);
            shot("feet_placing");
            ctx.waitTicks(28);
            System.out.println("FEAT feet " + block(1, gy, 0) + " " + block(-1, gy, 0) + " " + block(0, gy, 1) + " " + block(0, gy, -1)
                + " x=" + ctx.computeOnClient(mc -> mc.player.getX()));
            shot("feet");
            // Sequential: a broken wall is put back
            mode("FeetPlace", "Sequential", "Strong");
            cmd("setblock 0 " + gy + " 1 air");
            ctx.waitTicks(5);
            System.out.println("FEAT feet refill " + block(0, gy, 1));
            off("FeetPlace");

            // Offhand: gapple when safe, totem when hurt, and after a real pop
            cmd("clear @a");
            tp(10.5, gy, 0.5);
            cmd("item replace entity @a hotbar.0 with diamond_sword");
            cmd("item replace entity @a inventory.0 with totem_of_undying");
            cmd("item replace entity @a inventory.1 with totem_of_undying");
            cmd("item replace entity @a inventory.2 with totem_of_undying");
            cmd("item replace entity @a inventory.3 with golden_apple 8");
            cmd("item replace entity @a inventory.4 with end_crystal 16");
            ctx.waitTicks(10);
            on("AutoTotem");
            mode("Offhand", "Item", "Crystal");
            on("Offhand");
            ctx.waitTicks(20);
            System.out.println("FEAT offhand safe=" + offhand());
            ctx.getInput().holdKey(o -> o.useKey);
            ctx.waitTicks(10);
            System.out.println("FEAT offhand holdUse=" + offhand());
            ctx.getInput().releaseKey(o -> o.useKey);
            ctx.waitTicks(10);
            System.out.println("FEAT offhand released=" + offhand());
            cmd("damage @p 8 minecraft:generic");
            ctx.waitTicks(5);
            System.out.println("FEAT offhand hurt=" + offhand());
            cmd("damage @p 100");
            ctx.waitTicks(5);
            System.out.println("FEAT offhand popped=" + offhand());
            off("Offhand");
            off("AutoTotem");

            // AutoMine: an enemy in a surround, SpeedMine does the mining
            cmd("effect clear @a");
            cmd("clear @a");
            tp(20.5, gy, 0.5);
            cmd("item replace entity @a hotbar.0 with netherite_pickaxe");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> mc.player.setPitch(25));
            on("FakePlayer");
            ctx.waitTicks(10);
            // the fake player spawned three blocks ahead, at z = 3.5
            cmd("setblock 21 " + gy + " 3 obsidian");
            cmd("setblock 19 " + gy + " 3 obsidian");
            cmd("setblock 20 " + gy + " 4 obsidian");
            cmd("setblock 20 " + gy + " 2 obsidian");
            ctx.waitTicks(10);
            on("SpeedMine");
            on("AutoMine");
            ctx.waitTicks(15);
            System.out.println("FEAT automine diag " + ctx.computeOnClient(mc -> {
                StringBuilder b = new StringBuilder("me=" + mc.player.getBlockPos() + " speedActive=" + dev.horizon.modules.SpeedMine.active()
                    + " on=" + module("AutoMine").isRuntimeActive() + " attack=" + mc.options.attackKey.isPressed() + " using=" + mc.player.isUsingItem());
                for (var q : mc.world.getPlayers()) if (q != mc.player) b.append(" enemy=" + q.getBlockPos() + " creative=" + q.isCreative() + " spect=" + q.isSpectator() + " alive=" + q.isAlive());
                return b.toString();
            }));
            System.out.println("FEAT automine target=" + ctx.computeOnClient(mc -> String.valueOf(dev.horizon.modules.SpeedMine.miningPos())));
            shot("automine");
            ctx.waitTicks(220);
            System.out.println("FEAT automine blocks " + block(21, gy, 3) + " " + block(19, gy, 3) + " " + block(20, gy, 4) + " " + block(20, gy, 2));
            off("AutoMine");
            off("SpeedMine");
            off("FakePlayer");
        }
    }

    private String offhand() {
        return ctx.computeOnClient(mc -> mc.player.getOffHandStack().getItem().toString());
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
