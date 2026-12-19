package dev.zenoware.module;

import dev.zenoware.InteractionCoordinator;
import dev.zenoware.ReachAttributeOverride;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NetworkImpact;
import dev.zenoware.module.NumberSetting;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.server.MinecraftServer;

public class Reach
extends Module {
    private final NumberSetting combat = this.addSetting(new NumberSetting("Combat", "Combat interaction range", 3.5, 3.0, 6.0, 0.1));
    private final NumberSetting block = this.addSetting(new NumberSetting("Block", "Block interaction range", 4.5, 4.5, 8.0, 0.1));
    private final ModeSetting mode = this.addSetting(new ModeSetting("Mode", "Fixed or nearby-target-limited range", "Normal", "Normal", "Dynamic"));
    private final BooleanSetting onlySword = this.addSetting(new BooleanSetting("OnlySword", "Only while holding a supported weapon (includes axes, trident and mace)", false));
    private static Reach reach;
    private final ReachAttributeOverride reachAttributeOverride = new ReachAttributeOverride();
    private final ReachAttributeOverride reachAttributeOverride2 = new ReachAttributeOverride();
    private State state;

    @Override
    public Set<NetworkImpact> getNetworkImpacts() {
        return Set.of(NetworkImpact.SERVER_STATE_MODIFYING);
    }

    public Reach() {
        super("Reach", "Adjust attack and block reach", Category.COMBAT, -1);
        reach = this;
    }

    public static Reach getReach() {
        return reach;
    }

    public static boolean isHoldingMace() {
        ClientPlayerEntity player2 = Reach.getMc().player;
        if (player2 == null) {
            return false;
        }
        ItemStack stack = player2.getMainHandStack();
        return stack.isOf(Items.WOODEN_SWORD) || stack.isOf(Items.STONE_SWORD) || stack.isOf(Items.IRON_SWORD) || stack.isOf(Items.GOLDEN_SWORD) || stack.isOf(Items.DIAMOND_SWORD) || stack.isOf(Items.NETHERITE_SWORD) || stack.isOf(Items.WOODEN_AXE) || stack.isOf(Items.STONE_AXE) || stack.isOf(Items.IRON_AXE) || stack.isOf(Items.GOLDEN_AXE) || stack.isOf(Items.DIAMOND_AXE) || stack.isOf(Items.NETHERITE_AXE) || stack.isOf(Items.TRIDENT) || stack.isOf(Items.MACE);
    }

    private boolean isInGame2() {
        return this.isInGame();
    }

    private boolean isActive() {
        return this.isRuntimeActive() && this.isInGame2() && ((Boolean)this.onlySword.getValue() == false || Reach.isHoldingMace());
    }

    @Override
    public String getStatus() {
        return this.isActive() ? "Configured range active" : "Waiting for player or weapon condition";
    }

    @Override
    public void onTick() {
        if (!this.isActive()) {
            this.onDisable();
        } else {
            double d = (Double)this.combat.getValue();
            if (this.mode.is("Dynamic")) {
                double d2 = d;
                for (Entity entity2 : Reach.mc.world.getEntities()) {
                    if (entity2 == Reach.mc.player || !entity2.isAlive() || !entity2.canHit()) continue;
                    d2 = Math.min(d2, InteractionCoordinator.distanceTo(entity2) + 0.5);
                }
                d = Math.max(3.0, d2);
            }
            this.reachAttributeOverride.apply(Reach.mc.player.getAttributeInstance(EntityAttributes.ENTITY_INTERACTION_RANGE), d);
            this.reachAttributeOverride2.apply(Reach.mc.player.getAttributeInstance(EntityAttributes.BLOCK_INTERACTION_RANGE), (Double)this.block.getValue());
            IntegratedServer integratedServer = mc.getServer();
            if (integratedServer == null) {
                this.restore();
            } else {
                if (this.state == null || this.state.minecraftServer != integratedServer) {
                    this.restore();
                    this.state = new State((MinecraftServer)integratedServer);
                }
                State state2 = this.state;
                UUID uuid = Reach.mc.player.getUuid();
                double d4 = d;
                double d3 = (Double)this.block.getValue();
                integratedServer.execute(() -> {
                    ServerPlayerEntity serverPlayerEntity = integratedServer.getPlayerManager().getPlayer(uuid);
                    if (state2.z && serverPlayerEntity != null && serverPlayerEntity.isAlive()) {
                        state2.reachAttributeOverride.apply(serverPlayerEntity.getAttributeInstance(EntityAttributes.ENTITY_INTERACTION_RANGE), d4);
                        state2.reachAttributeOverride2.apply(serverPlayerEntity.getAttributeInstance(EntityAttributes.BLOCK_INTERACTION_RANGE), d3);
                    } else {
                        state2.restore();
                    }
                });
            }
        }
    }

    @Override
    public void onDisable() {
        this.reachAttributeOverride.restore();
        this.reachAttributeOverride2.restore();
        this.restore();
    }

    private void restore() {
        State state3 = this.state;
        this.state = null;
        if (state3 != null) {
            state3.z = false;
            state3.minecraftServer.execute(state3::restore);
        }
    }

    public void apply(EntityAttributeInstance entityAttributeInstance) {
        this.reachAttributeOverride.track(entityAttributeInstance);
        this.reachAttributeOverride2.track(entityAttributeInstance);
    }

    public double entityReach() {
        return Reach.getMc().player == null ? 3.0 : Reach.getMc().player.getEntityInteractionRange();
    }

    public double attackRange() {
        return this.entityReach();
    }

    public double maxRange() {
        return this.entityReach();
    }

    public double blockReach() {
        return Reach.getMc().player == null ? 4.5 : Reach.getMc().player.getBlockInteractionRange();
    }

    public boolean canHit(Entity entity3) {
        return InteractionCoordinator.isTurnOf(entity3, this.entityReach());
    }

    private static final class State {
        final MinecraftServer minecraftServer;
        final ReachAttributeOverride reachAttributeOverride = new ReachAttributeOverride();
        final ReachAttributeOverride reachAttributeOverride2 = new ReachAttributeOverride();
        volatile boolean z = true;

        State(MinecraftServer minecraftServer2) {
            this.minecraftServer = minecraftServer2;
        }

        void restore() {
            this.reachAttributeOverride.restore();
            this.reachAttributeOverride2.restore();
        }
    }
}

