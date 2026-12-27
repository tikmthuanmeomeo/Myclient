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
            cmd("item replace entity @a hotbar.0 with diamond_sword");
            cmd("item replace entity @a weapon.offhand with golden_apple 5");
            ctx.waitTicks(10);
            on("CS Knife");
            for (String knife : new String[]{"Butterfly", "Karambit", "Katana"}) {
                mode("CS Knife", "Knife", knife);
                ctx.waitTicks(20);
                shot("knife_" + knife);
            }
            mode("CS Knife", "Knife", "Butterfly");
            ctx.waitTicks(15);
            ctx.runOnClient(mc -> mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND));
            ctx.waitTicks(3);
            shot("slash");
            ctx.waitTicks(20);
            // eating with the other hand keeps the knife
            ctx.getInput().holdKey(o -> o.useKey);
            ctx.waitTicks(10);
            System.out.println("FEAT eating " + ctx.computeOnClient(mc -> "using=" + mc.player.isUsingItem() + " hand=" + mc.player.getActiveHand()
                + " knife=" + dev.horizon.modules.CsKnife.active.accepts(mc.player, mc.player.getMainHandStack())));
            shot("eating");
            ctx.getInput().releaseKey(o -> o.useKey);
            on("Hand Outline");
            ctx.waitTicks(15);
            shot("outline_knife");
            off("CS Knife");
            mode("Hand Outline", "Style", "Fire");
            ctx.waitTicks(20);
            shot("outline_fire");
            off("Hand Outline");

            // totem while walking
            cmd("item replace entity @a weapon.offhand with totem_of_undying");
            cmd("item replace entity @a inventory.4 with totem_of_undying");
            ctx.waitTicks(10);
            on("AutoTotem");
            ctx.getInput().holdKey(o -> o.forwardKey);
            ctx.waitTicks(15);
            cmd("item replace entity @a weapon.offhand with air");
            Vec3d last = ctx.computeOnClient(mc -> mc.player.getEntityPos());
            for (int i = 0; i < 16; i++) {
                ctx.waitTick();
                Vec3d now = ctx.computeOnClient(mc -> mc.player.getEntityPos());
                System.out.println("FEAT totem t=" + i + " moved=" + String.format("%.3f", now.distanceTo(last))
                    + " totem=" + ctx.computeOnClient(mc -> mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)));
                last = now;
            }
            ctx.getInput().releaseKey(o -> o.forwardKey);
            off("AutoTotem");

            // view clip with a wall behind
            tp(0.5, gy, 20.5);
            cmd("fill -3 " + gy + " 18 3 " + (gy + 4) + " 18 stone");
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
            ctx.waitTicks(10);
            System.out.println("FEAT clip off=" + away());
            on("View Clip");
            ctx.waitTicks(10);
            System.out.println("FEAT clip on=" + away());
            off("View Clip");

            // only the first change from first person glides
            ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            tp(0.5, gy, 40.5);
            on("Smooth Camera");
            ctx.waitTicks(20);
            for (String view : new String[]{"THIRD_PERSON_BACK", "THIRD_PERSON_FRONT", "FIRST_PERSON"}) {
                ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.valueOf(view)));
                ctx.waitTick();
                String early = away();
                ctx.waitTicks(30);
                System.out.println("FEAT f5 " + view + " early=" + early + " late=" + away());
            }
            off("Smooth Camera");

            tp(0.5, gy, 60.5);
            cmd("time set midnight");
            ctx.runOnClient(mc -> mc.player.setPitch(-28));
            on("Sky");
            for (String m : new String[]{"Aurora", "Galaxy", "Nebula", "Sunset", "Starry Night"}) {
                mode("Sky", "Mode", m);
                if (m.equals("Sunset")) ctx.runOnClient(mc -> { mc.player.setYaw(90); mc.player.setPitch(-12); });
                ctx.waitTicks(10);
                shot("sky_" + m.replace(" ", ""));
            }
            off("Sky");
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
