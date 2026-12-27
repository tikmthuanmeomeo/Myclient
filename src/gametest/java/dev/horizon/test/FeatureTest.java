package dev.horizon.test;

import dev.horizon.modules.CameraModules;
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
        ctx.runOnClient(mc -> {
            var list = new net.minecraft.client.option.ServerList(mc);
            for (int i = 0; i < 12; i++) list.add(new net.minecraft.client.network.ServerInfo("Server " + i, "127.0.0.1:" + (25000 + i),
                net.minecraft.client.network.ServerInfo.ServerType.OTHER), false);
            list.saveFile();
            mc.setScreen(new dev.horizon.gui.ServerListScreen(new dev.horizon.gui.MainMenuScreen()));
        });
        ctx.waitTicks(40);
        shot("servers");
        double sc = ctx.computeOnClient(mc -> (double) mc.getWindow().getScaleFactor());
        int w = ctx.computeOnClient(mc -> mc.getWindow().getScaledWidth());
        int h = ctx.computeOnClient(mc -> mc.getWindow().getScaledHeight());
        int pw = Math.min(380, w - 16), ph = Math.min(300, h - 16), px = (w - pw) / 2, py = (h - ph) / 2;
        ctx.getInput().setCursorPos((px + pw - 11) * sc, (py + 36) * sc);
        ctx.waitTick();
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        ctx.getInput().setCursorPos((px + pw - 11) * sc, (py + ph - 40) * sc);
        ctx.waitTicks(2);
        ctx.getInput().releaseMouse(0);
        shot("scrolled");
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            sp = world;
            sp.getClientWorld().waitForChunksRender();
            cmd("item replace entity @a hotbar.0 with diamond_sword");
            ctx.waitTicks(20);
            shot("hand_off");
            on("Hand Outline");
            ctx.waitTicks(20);
            shot("hand_sword");
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
            ctx.waitTicks(20);
            shot("hand_empty");
            off("Hand Outline");
        }
        ctx.runOnClient(mc -> mc.setScreen(new dev.horizon.gui.WorldListScreen(new dev.horizon.gui.MainMenuScreen())));
        ctx.waitTicks(30);
        shot("worlds");
        ctx.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screen.option.OptionsScreen(new dev.horizon.gui.MainMenuScreen(), mc.options)));
        ctx.waitTicks(20);
        shot("options");
        ctx.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screen.TitleScreen()));
        ctx.waitTicks(5);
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

    private int crystals() {
        return ctx.computeOnClient(mc -> mc.player.getInventory().getStack(0).getCount());
    }

    private void crystal(String name, int z) {
        cmd("kill @e[type=end_crystal]");
        // on peaceful the estimated explosion damage to players is zero
        cmd("difficulty hard");
        ctx.runOnClient(mc -> {
            for (var st : module(name).getSettings()) {
                if (st.getName().contains("Max Self") && st instanceof dev.zenoware.module.NumberSetting n) n.setNormalizedValue(1.0);
            }
        });
        cmd("clear @a");
        tp(0.5, gy, z + 0.5);
        cmd("fill -6 " + (gy - 1) + " " + (z - 6) + " 6 " + (gy - 1) + " " + (z + 8) + " obsidian");
        cmd("item replace entity @a armor.chest with netherite_chestplate");
        cmd("item replace entity @a armor.head with netherite_helmet");
        cmd("item replace entity @a armor.legs with netherite_leggings");
        cmd("item replace entity @a armor.feet with netherite_boots");
        cmd("item replace entity @a hotbar.0 with end_crystal 64");
        cmd("effect give @a resistance infinite 4");
        cmd("item replace entity @a weapon.offhand with totem_of_undying");
        ctx.waitTicks(10);
        on("FakePlayer");
        ctx.waitTicks(10);
        tp(0.5, gy, z + 0.5);
        ctx.runOnClient(mc -> {
            // the headless test window never has focus, both crystal modules require it
            mc.onWindowFocusChanged(true);
            System.out.println("FEAT focused=" + mc.isWindowFocused());
            // second run: hold another slot and let V2 swap silently
            mc.player.getInventory().setSelectedSlot(silent ? 4 : 0);
            if (silent) {
                for (var st : module(name).getSettings()) {
                    if (st.getName().equals("Auto Swap") && st instanceof dev.zenoware.module.ModeSetting m) m.setValue("Silent");
                }
            }
            mc.player.setYaw(0);
            mc.player.setPitch(35);
        });
        on(name);
        String other = name.equals("AutoCrystal") ? "AutoCrystal V2" : "AutoCrystal";
        System.out.println("FEAT " + name + " otherOff=" + ctx.computeOnClient(mc -> !module(other).isEnabled()));
        for (int i = 0; i < 6; i++) {
            ctx.waitTicks(10);
            System.out.println("FEAT " + name + " t=" + (i + 1) * 10 + " crystalsLeft=" + crystals() + " targets=" + ctx.computeOnClient(mc -> {
                StringBuilder b = new StringBuilder();
                for (var p : mc.world.getPlayers()) if (p != mc.player) b.append(String.format("hp%.1f ", p.getHealth() + p.getAbsorptionAmount()));
                return b.toString();
            }) + " slot=" + ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()) + " selfHp=" + ctx.computeOnClient(mc -> mc.player.getHealth()));
        }
        System.out.println("FEAT " + name + " diag " + ctx.computeOnClient(mc -> {
            Module m = module(name);
            StringBuilder b = new StringBuilder("active=" + m.isRuntimeActive() + " canAct=" + dev.zenoware.InteractionCoordinator.canAct()
                + " owner=" + dev.zenoware.ViewController.getOwner() + " ");
            for (var f : m.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                Class<?> k = f.getType();
                if (k != String.class && !k.isPrimitive() && !k.getName().contains("Snapshot")) continue;
                try {
                    f.setAccessible(true);
                    b.append(f.getName()).append('=').append(f.get(m)).append("; ");
                } catch (Exception e) {
                    b.append(f.getName()).append("?; ");
                }
            }
            for (var p : mc.world.getPlayers()) if (p != mc.player) b.append(" dist=").append(p.distanceTo(mc.player)).append(" y=").append(p.getY()).append('/').append(mc.player.getY());
            b.append(" floor=").append(mc.world.getBlockState(mc.player.getBlockPos().down().south(2)).getBlock());
            return b.toString();
        }));
        ctx.takeScreenshot(name);
        off(name);
        off("FakePlayer");
        ctx.waitTicks(10);
    }

    private void totem() {
        tp(0.5, gy, 0.5);
        cmd("item replace entity @a weapon.offhand with totem_of_undying");
        cmd("item replace entity @a inventory.4 with totem_of_undying");
        cmd("item replace entity @a inventory.20 with totem_of_undying");
        cmd("item replace entity @a inventory.21 with totem_of_undying");
        ctx.waitTicks(10);
        on("AutoTotem");
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.getInput().holdKey(o -> o.jumpKey);
        ctx.getInput().holdKey(o -> o.sneakKey);
        ctx.waitTicks(10);
        cmd("item replace entity @a weapon.offhand with air");
        Vec3d last = ctx.computeOnClient(mc -> mc.player.getEntityPos());
        for (int i = 0; i < 24; i++) {
            ctx.waitTick();
            Vec3d now = ctx.computeOnClient(mc -> mc.player.getEntityPos());
            double moved = now.distanceTo(last);
            last = now;
            System.out.println("FEAT totem t=" + i + " moved=" + String.format("%.3f", moved) + ctx.computeOnClient(mc ->
                " ground=" + mc.player.isOnGround()
                + " screen=" + (mc.currentScreen == null ? "-" : mc.currentScreen.getClass().getSimpleName())
                + " totem=" + mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                + " sneak=" + mc.player.input.playerInput.sneak()));
        }
        System.out.println("FEAT totemServer=" + sp.getServer().computeOnServer(
            s -> s.getPlayerManager().getPlayerList().get(0).getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)));
        ctx.getInput().releaseKey(o -> o.forwardKey);
        ctx.getInput().releaseKey(o -> o.jumpKey);
        ctx.getInput().releaseKey(o -> o.sneakKey);
        // with a chest open
        cmd("setblock 2 " + gy + " 2 chest");
        tp(0.5, gy, 0.5);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> mc.interactionManager.interactBlock(mc.player, net.minecraft.util.Hand.MAIN_HAND,
            new net.minecraft.util.hit.BlockHitResult(new Vec3d(2.5, gy + 0.5, 2.0), Direction.NORTH, new BlockPos(2, gy, 2), false)));
        ctx.waitTicks(10);
        cmd("damage @p 100");
        ctx.waitTicks(10);
        System.out.println("FEAT totem chest " + ctx.computeOnClient(mc -> "screen=" + (mc.currentScreen == null ? "-" : mc.currentScreen.getClass().getSimpleName())
            + " totem=" + mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING))
            + " server=" + sp.getServer().computeOnServer(sv -> sv.getPlayerManager().getPlayerList().get(0).getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)));
        ctx.runOnClient(mc -> mc.player.closeHandledScreen());
        off("AutoTotem");
        ctx.waitTicks(20);
    }

    private void pearl() {
        tp(0.5, gy, 0.5);
        cmd("clear @a");
        cmd("item replace entity @a hotbar.3 with ender_pearl 5");
        ctx.waitTicks(10);
        on("Key Pearl");
        ctx.waitTicks(5);
        System.out.println("FEAT pearl " + ctx.computeOnClient(mc -> "left=" + mc.player.getInventory().getStack(3).getCount()
            + " moduleOn=" + module("Key Pearl").isEnabled() + " slot=" + mc.player.getInventory().getSelectedSlot()));
        ctx.waitTicks(60);
    }

    private void feet() {
        cmd("clear @a");
        tp(8.5, gy, 8.5);
        cmd("setblock 9 " + gy + " 8 short_grass");
        cmd("item replace entity @a hotbar.2 with obsidian 64");
        ctx.waitTicks(10);
        on("FeetPlace");
        ctx.waitTicks(20);
        off("FeetPlace");
        System.out.println("FEAT feet ground: " + block(9, gy, 8) + " " + block(7, gy, 8) + " " + block(8, gy, 9) + " " + block(8, gy, 7));
        // on a one block pillar nothing supports the four cells
        for (boolean air : new boolean[]{false, true}) {
            int x = air ? 16 : 12;
            int y = gy + 7;
            cmd("setblock " + x + " " + (y - 1) + " 12 stone");
            tp(x + 0.5, y, 12.5);
            ctx.runOnClient(mc -> {
                for (var s : module("FeetPlace").getSettings()) {
                    if (s.getName().equals("Air") && s instanceof BooleanSetting b && b.getValue() != air) b.toggle();
                }
            });
            on("FeetPlace");
            ctx.waitTicks(30);
            off("FeetPlace");
            System.out.println("FEAT feet air=" + air + ": " + block(x + 1, y, 12) + " " + block(x - 1, y, 12) + " " + block(x, y, 13) + " " + block(x, y, 11)
                + " | below " + block(x + 1, y - 1, 12) + " " + block(x, y - 1, 13));
        }
    }

    private void mine() {
        cmd("clear @a");
        tp(20.5, gy, 0.5);
        cmd("setblock 20 " + gy + " 2 stone");
        cmd("item replace entity @a hotbar.0 with dirt");
        cmd("item replace entity @a hotbar.5 with netherite_pickaxe");
        ctx.waitTicks(10);
        on("SpeedMine");
        BlockPos pos = new BlockPos(20, gy, 2);
        ctx.runOnClient(mc -> mc.interactionManager.attackBlock(pos, Direction.NORTH));
        System.out.println("FEAT mine first ticks=" + untilAir() + " block=" + block(20, gy, 2)
            + " slot=" + ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()));
        for (int round = 0; round < 3; round++) {
            ctx.waitTicks(10);
            cmd("setblock 20 " + gy + " 2 stone");
            System.out.println("FEAT mine rebreak ticks=" + untilAir() + " block=" + block(20, gy, 2));
        }
        off("SpeedMine");
    }

    private int untilAir() {
        int t = 0;
        while (t < 40 && !block(20, gy, 2).equals("air")) {
            ctx.waitTick();
            t++;
        }
        return t;
    }

    private String view() {
        return ctx.computeOnClient(mc -> mc.options.getPerspective().name());
    }

    private String away() {
        return ctx.computeOnClient(mc -> String.format("%.2f", mc.gameRenderer.getCamera().getCameraPos().distanceTo(mc.player.getEyePos())));
    }

    private void cameras() {
        tp(0.5, gy, 20.5);
        on("Free Cam");
        Vec3d start = ctx.computeOnClient(mc -> mc.player.getEntityPos());
        ctx.getInput().holdKey(o -> o.forwardKey);
        ctx.waitTicks(20);
        ctx.getInput().releaseKey(o -> o.forwardKey);
        System.out.println("FEAT freecam " + ctx.computeOnClient(mc -> "playerMoved=" + mc.player.getEntityPos().distanceTo(start)
            + " cameraAway=" + mc.gameRenderer.getCamera().getCameraPos().distanceTo(mc.player.getEyePos())));
        off("Free Cam");
        ctx.runOnClient(mc -> mc.setScreen(new dev.horizon.gui.HorizonScreen()));
        ctx.runOnClient(mc -> module("Free Look").toggle());
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.waitTicks(3);
        System.out.println("FEAT freelook view=" + view());
        ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
        ctx.waitTicks(3);
        System.out.println("FEAT freelook afterF5=" + view());
        off("Free Look");
        System.out.println("FEAT perspective=" + view());
        on("Smooth Camera");
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK));
        ctx.waitTick();
        System.out.println("FEAT f5 early=" + away());
        ctx.waitTicks(40);
        System.out.println("FEAT f5 late=" + away());
        ctx.runOnClient(mc -> mc.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
        ctx.waitTicks(40);
        cmd("tp @a 0.5 " + gy + " 45.5 0 0");
        for (int i = 0; i < 8; i++) {
            ctx.waitTick();
            System.out.println("FEAT tp t=" + i + " away=" + away());
        }
        ctx.waitTicks(40);
        System.out.println("FEAT tp settled=" + away());
        off("Smooth Camera");
    }
}
