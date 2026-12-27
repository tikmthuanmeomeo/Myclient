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
            tp(0.5, gy, 0.5);
            cmd("gamemode survival @a");
            cmd("difficulty normal");
            // real totem pops, standing and then walking
            for (boolean walking : new boolean[]{false, true}) {
                cmd("item replace entity @a weapon.offhand with totem_of_undying");
                cmd("item replace entity @a inventory.4 with totem_of_undying");
                ctx.waitTicks(30);
                on("AutoTotem");
                if (walking) ctx.getInput().holdKey(o -> o.forwardKey);
                ctx.waitTicks(15);
                cmd("damage @p 100");
                Vec3d last = ctx.computeOnClient(mc -> mc.player.getEntityPos());
                for (int i = 0; i < 8; i++) {
                    ctx.waitTick();
                    Vec3d now = ctx.computeOnClient(mc -> mc.player.getEntityPos());
                    System.out.println("FEAT totem walking=" + walking + " t=" + i + " moved=" + String.format("%.3f", now.distanceTo(last))
                        + " totem=" + ctx.computeOnClient(mc -> mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING))
                        + " locked=" + dev.horizon.modules.AutoTotem.isLocked());
                    last = now;
                }
                System.out.println("FEAT totem server=" + sp.getServer().computeOnServer(v -> v.getPlayerManager().getPlayerList().get(0).getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)));
                ctx.getInput().releaseKey(o -> o.forwardKey);
                off("AutoTotem");
            }

            // one chat line per module
            ctx.runOnClient(mc -> mc.inGameHud.getChatHud().clear(false));
            for (int i = 0; i < 3; i++) {
                ctx.runOnClient(mc -> module("AutoCrystal").toggle());
                ctx.runOnClient(mc -> module("KillAura").toggle());
                ctx.waitTick();
                System.out.println("FEAT chat " + ctx.computeOnClient(mc -> {
                    StringBuilder b = new StringBuilder();
                    for (var l : ((dev.horizon.mixin.ChatHudAccessor) mc.inGameHud.getChatHud()).horizon$messages()) b.append('[').append(l.content().getString()).append(']');
                    return b.toString();
                }));
            }
            ctx.runOnClient(mc -> { module("AutoCrystal").disable(); module("KillAura").disable(); });

            // status bars
            cmd("clear @a");
            cmd("item replace entity @a armor.chest with iron_chestplate");
            cmd("item replace entity @a armor.head with iron_helmet");
            cmd("item replace entity @a hotbar.0 with diamond_sword");
            cmd("xp set @p 10 levels");
            cmd("xp set @p 20 points");
            cmd("effect give @p hunger 2 120 true");
            cmd("damage @p 6 minecraft:generic");
            ctx.waitTicks(60);
            on("Status HUD");
            ctx.waitTicks(10);
            shot("status");
            off("Status HUD");

            // glow cost: frames per second without and with it
            ctx.runOnClient(mc -> mc.options.getMaxFps().setValue(260));
            ctx.waitTicks(60);
            System.out.println("FEAT fps off=" + ctx.computeOnClient(mc -> mc.getCurrentFps()));
            on("Hand Outline");
            ctx.waitTicks(80);
            System.out.println("FEAT fps glow14=" + ctx.computeOnClient(mc -> mc.getCurrentFps()));
            shot("glow");
            off("Hand Outline");
        }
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
