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
            cmd("time set noon");
            // a double chest (north facing: left half, then right half to its east), a single chest, one behind the player
            cmd("setblock -3 " + gy + " 7 chest[facing=north,type=left]");
            cmd("setblock -2 " + gy + " 7 chest[facing=north,type=right]");
            cmd("setblock 3 " + gy + " 7 chest");
            cmd("setblock 4 " + gy + " -6 barrel");
            ctx.runOnClient(mc -> mc.player.setPitch(15));
            on("Storage ESP");
            ctx.waitTicks(30);
            System.out.println("FEAT esp entries=" + ctx.computeOnClient(mc -> {
                try {
                    var f = dev.horizon.modules.StorageEsp.class.getDeclaredField("found");
                    f.setAccessible(true);
                    var m = module("Storage ESP");
                    return String.valueOf(((java.util.List<?>) f.get(m)).size());
                } catch (ReflectiveOperationException ex) {
                    return ex.toString();
                }
            }));
            shot("t_front");
            ctx.runOnClient(mc -> { mc.player.setYaw(35); mc.player.setPitch(25); });
            ctx.waitTicks(3);
            shot("t_turned");
            // walking with view bobbing on: line ends must stay on the boxes
            ctx.getInput().holdKey(o -> o.forwardKey);
            ctx.waitTicks(8);
            shot("t_walk");
            ctx.getInput().releaseKey(o -> o.forwardKey);
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            ctx.waitTicks(5);
            shot("t_f5");
            off("Storage ESP");
        }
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
