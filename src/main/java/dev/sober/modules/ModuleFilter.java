package dev.sober.modules;

import java.util.Set;

/**
 * Modules that are not registered any more: everything in Combat except Key Pearl, Auto Eat and Auto Respawn,
 * and everything in Base Finding except Light Debug.
 */
public final class ModuleFilter {
    private static final String P = "dev.sober.modules.";

    private static final Set<String> REMOVED = Set.of(
        // Base Finding
        P + "MotionScanner", P + "ActivityInspector", P + "SkeletonESP", P + "PlayerESP", P + "StorageESP",
        P + "SuspiciousESP", P + "SpawnerBeam", P + "SeedChunkFinder", P + "BlockNotifier", P + "BedrockVoidESP",
        P + "LightFinder", P + "ChunkFinder", P + "BlockEntityESP", P + "TunnelHoleESP", P + "AmethystBypass",
        P + "BlockESP", P + "ChunkScannerModule", P + "HomeMeta", P + "RenderDistanceToggle", P + "SusChunk",
        P + "Tracers",
        // Combat
        P + "Hitbox", P + "AnchorMacro", P + "AntiTrap", P + "AutoJumpReset", P + "AutoFirework",
        P + "AutoInvTotem", P + "ShieldBreaker", P + "FastUse", P + "TriggerBot", P + "AimAssist",
        P + "AutoHitCrystal", P + "AutoClicker", P + "AutoTotem", P + "AutoDoubleHand", P + "AutoCrystal"
    );

    private ModuleFilter() {
    }

    public static boolean isRemoved(Object module) {
        return module != null && REMOVED.contains(module.getClass().getName());
    }
}
