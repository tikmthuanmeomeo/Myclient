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
            cmd("gamemode survival @a");
            cmd("difficulty normal");
            // totem while walking: ticks from the lethal hit until a new totem and movement again
            cmd("item replace entity @a weapon.offhand with totem_of_undying");
            cmd("item replace entity @a inventory.4 with totem_of_undying");
            ctx.waitTicks(30);
            on("AutoTotem");
            ctx.getInput().holdKey(o -> o.forwardKey);
            ctx.waitTicks(15);
            cmd("damage @p 100");
            Vec3d last = ctx.computeOnClient(mc -> mc.player.getEntityPos());
            for (int i = 0; i < 6; i++) {
                ctx.waitTick();
                Vec3d now = ctx.computeOnClient(mc -> mc.player.getEntityPos());
                System.out.println("FEAT totem t=" + i + " moved=" + String.format("%.3f", now.distanceTo(last))
                    + " totem=" + ctx.computeOnClient(mc -> mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING))
                    + " locked=" + dev.horizon.modules.AutoTotem.isLocked());
                last = now;
            }
            System.out.println("FEAT totem server=" + sp.getServer().computeOnServer(v -> v.getPlayerManager().getPlayerList().get(0).getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)));
            ctx.getInput().releaseKey(o -> o.forwardKey);
            off("AutoTotem");

            // things to hide, a zombie in armor, water fog
            cmd("difficulty easy");
            cmd("effect clear @a");
            cmd("clear @a");
            tp(20.5, gy, 0.5);
            cmd("summon armor_stand 18.5 " + gy + " 5");
            cmd("summon chest_minecart 20.5 " + gy + " 5");
            cmd("setblock 22 " + gy + " 6 stone");
            cmd("summon item_frame 22 " + gy + " 5 {Facing:2b,Item:{id:\"minecraft:diamond\",count:1}}");
            cmd("summon item 19.5 " + gy + " 4 {Item:{id:\"minecraft:diamond_block\",count:1},PickupDelay:32767}");
            cmd("summon zombie 21.5 " + gy + " 4 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f],equipment:{chest:{id:\"minecraft:diamond_chestplate\",count:1},head:{id:\"minecraft:diamond_helmet\",count:1},legs:{id:\"minecraft:diamond_leggings\",count:1}}}");
            ctx.runOnClient(mc -> mc.player.setPitch(15));
            ctx.waitTicks(30);
            shot("before");
            on("Anti Trap");
            on("NoRender");
            ctx.waitTicks(20);
            shot("after");
            // head inside a block, water, and damage with the module on
            cmd("fill 20 " + gy + " 0 20 " + (gy + 1) + " 0 oak_planks");
            ctx.waitTicks(10);
            shot("wall_on");
            off("NoRender");
            ctx.waitTicks(5);
            shot("wall_off");
            on("NoRender");
            cmd("fill 20 " + gy + " 0 20 " + (gy + 1) + " 0 air");
            ctx.waitTicks(30);
            cmd("damage @p 2 minecraft:generic");
            ctx.waitTicks(2);
            shot("hurt");
            off("NoRender");
            off("Anti Trap");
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
