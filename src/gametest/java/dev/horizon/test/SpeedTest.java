package dev.horizon.test;

import dev.zenoware.Zenoware;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.Setting;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;

public class SpeedTest implements FabricClientGameTest {
    private int gy;

    private static Module speed() {
        for (Module m : Zenoware.getInstance().getModuleManager().all()) if (m.getName().equals("Speed")) return m;
        throw new AssertionError("no Speed module");
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // software rendering on the CI runner is slow: keep the world small
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(2);
            mc.options.getSimulationDistance().setValue(5);
            mc.options.getMaxFps().setValue(30);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("difficulty peaceful");
            ctx.waitTicks(40);
            gy = ctx.computeOnClient(mc -> (int) Math.round(mc.player.getY()));
            System.out.println("SPEEDTEST ground=" + gy);
            for (String mode : new String[]{"off", "Strict Strafe", "Grim Entity"}) {
                for (boolean jump : new boolean[]{false, true}) run(ctx, sp, mode, jump, false);
            }
            // a pen of motionless cows on the path: Grim Entity only boosts next to entities
            for (int z = 2; z <= 30; z += 2) sp.getServer().runCommand("summon cow 1.2 " + gy + " " + z + " {NoAI:1b,Silent:1b}");
            run(ctx, sp, "off", false, false);
            run(ctx, sp, "Grim Entity", false, false);
            sp.getServer().runCommand("kill @e[type=cow]");
            sp.getServer().runCommand("item replace entity @a armor.chest with diamond_chestplate");
            sp.getServer().runCommand("item replace entity @a hotbar.1 with firework_rocket 64");
            sp.getServer().runCommand("item replace entity @a inventory.0 with elytra");
            run(ctx, sp, "Firework", true, true);
        }
    }

    private void run(ClientGameTestContext ctx, TestSingleplayerContext sp, String mode, boolean jump, boolean report) {
        sp.getServer().runCommand("tp @a 0.5 " + gy + " 0.5 0 0");
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> {
            Module m = speed();
            if (m.isEnabled()) m.disable();
            if (!mode.equals("off")) {
                for (Setting<?> s : m.getSettings()) if (s instanceof ModeSetting ms) ms.setValue(mode);
                m.enable();
            }
        });
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.getInput().holdKey(o -> o.sprintKey);
        if (jump) ctx.getInput().holdKey(o -> o.jumpKey);
        Vec3d start = ctx.computeOnClient(mc -> mc.player.getEntityPos());
        Vec3d last = start;
        double max = 0, maxY = start.y;
        int glide = 0;
        for (int i = 0; i < 60; i++) {
            ctx.waitTick();
            Vec3d now = ctx.computeOnClient(mc -> mc.player.getEntityPos());
            max = Math.max(max, Math.hypot(now.x - last.x, now.z - last.z));
            maxY = Math.max(maxY, now.y);
            if (ctx.computeOnClient(mc -> mc.player.isGliding())) glide++;
            last = now;
        }
        ctx.getInput().releaseKey(o -> o.forwardKey);
        ctx.getInput().releaseKey(o -> o.sprintKey);
        ctx.getInput().releaseKey(o -> o.jumpKey);
        System.out.printf("SPEEDTEST alive=" + ctx.computeOnClient(mc -> mc.player.isAlive()) + " mode=%s jump=%s dist=%.2f maxTick=%.3f rise=%.2f glideTicks=%d%n",
            mode, jump, last.z - start.z, max, maxY - start.y, glide);
        if (report) {
            System.out.println("SPEEDTEST " + ctx.computeOnClient(mc -> "chest=" + mc.player.getEquippedStack(EquipmentSlot.CHEST).getItem()
                + " rockets=" + mc.player.getInventory().getStack(1).getCount()
                + " elytraBack=" + mc.player.getInventory().getStack(9).isOf(Items.ELYTRA)
                + " cursorEmpty=" + mc.player.playerScreenHandler.getCursorStack().isEmpty()));
        }
        ctx.runOnClient(mc -> speed().disable());
        ctx.waitTicks(40);
    }
}
