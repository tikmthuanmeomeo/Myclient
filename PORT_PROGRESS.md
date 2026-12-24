# Aura port progress (Horizon <- Zenoware 2.2.6)

Goal (user): port Zenoware Aura (kill aura) in full: 6 rotation engines, Smart Crit, Move Fix, plus a new
`View` setting (Visible = head turns, camera stays, like AutoCrystal; Camera = camera turns too).

Method: /home/claude/remap2.py maps Zenoware's decompiled (intermediary) source to yarn using res/yarn.tiny
(taken from branch horizon-result). Mixin strings stay intermediary. CI = push to horizon-client, jar lands on
branch horizon-result (status.txt 0 = ok, build.log has javac errors).

Done: copied Aura, AttackController, PlayerRaycast, AimPointTracker, AimPoints, Rotation* + 6 engines,
MotorNoiseModel, TargetSelector, PerlinNoise, TickRateMonitor, Reach, ReachAttributeOverride, HotbarSwapSession,
HotbarSlotLock, KeybindNames, CombatState (isInWorld kept as Horizon's "player != null"; Zenoware's state
version renamed attackedThisTick). Stubs: ElytraTarget, AutoTrap, AutoWeb, TargetStrafe, LungeSwap, InputUtil.
Mixins: tick hooks (applySprint/applyMovementFix/canStartSprinting), jump hooks, LivingEntityRenderer body yaw,
ClientPlayerEntityAccessor, TickRateMonitor world-time hook. Aura registered in Horizon.java. View setting added.

Status: Aura port BUILT OK on CI (status 0). Fixed CFR artifacts in Aura (GOTO block, lambda, undeclared locals in onTick).
Also ported: real CriticalHitState (Smart Crit), accessors (MinecraftClient/KeyBinding/ClientPlayerEntity),
ClientConnection.send hook, AutoTotem.isActive. Not verified in game (no Minecraft here).

Status: Aura port COMPLETE and CI build OK (all compile errors fixed: CFR GOTO/lambda artifacts and missing
locals in Aura.onTick reconstructed by hand, real CriticalHitState + accessors + ClientConnection send hook added).
Not run in game (no Minecraft here), so runtime behaviour is untested.
Next task from user: port the "visual" modules from /mnt/user-data/uploads/anubis_visual_modules_1.zip.
Token note: user pasted a GitHub token in chat for pushing; it must NOT be stored in memory or files.

Visual port (Anubis zip), user chose "chac tay" scope: Custom FOV + Block Overlay -> DONE, CI build OK, untested in game.
BlockOverlay draws with GizmoDrawing inside MinecraftClient.newGizmoScope() at HEAD of WorldRenderer.render (method_22710);
vanilla outline cancelled on method_62210 while the module runs. Not ported (missing Anubis classes/assets):
Character 3D, Knife skin/models, Weapon Inspect, Hand Aura, Hands.

CS Knife (user chose the simplified version): CsKnife module + dev/horizon/knife/{KnifeMesh,KnifeModels,KnifeStyle} +
HeldItemRendererMixin (method_3228 HEAD). Voxel models come from Anubis KnifeModels; mesh, palette, deploy flip and inspect
animation were written from scratch (flat colours via RenderLayers.debugQuads, no arm, no slash trail, no texture).
CI build OK; visual result (orientation, size) NOT verified in game. Inspect key is a GLFW code setting (default 89 = Y).

UI polish: Draw.rounded/pill/roundedGradientH, animated switches (module row, setting switches, color page toggles),
Notifications toasts (Module.toggleListener, Theme.notifications persisted in Config), TargetHud redesign (fade/slide in,
rounded card, gradient health bar with trailing ghost, durability bars, distance chip). CI OK, not seen in game.

CS Knife slash v2: SlashMotion (Hermite keyframes, 3 variants: diagonal, horizontal, overhead finisher; combo cycles
diag, mirrored diag, horizontal, finisher; impact shake), SlashFx (3-layer cyan ribbon from a time-based edge history with
Catmull-Rom smoothing, pooled sparks, impact burst, age-based fade-out so it outlives the swing), KnifeMesh (faces bucketed
by direction with camera-facing culling, colours baked per palette), blade tinted cyan during the strike.
CI OK, not seen in game.

AutoCrystal V2 (Zio logic, Zenoware rotation), lean scope chosen by the user: dev/zenoware/module/AutoCrystalV2.java is a fork
of AutoCrystal.java. Execution/rotation/timing engine untouched; decision layer replaced by Zio rules (CrystalDamagePolicy:
min/max self damage, ratio, anti suicide, face place by health/armor/shield, lethal and totem handling, nether portal 0.6,
ignore nakeds, anti friend kill, ticks existed, pauses mining/eating/mending). User-facing Zio style settings are mapped onto the
engine's legacy (hidden) fields in syncLegacy(). Auto Swap None/Normal/Silent (Silent = UpdateSelectedSlot packets only).
Render via gizmos (fill/outline/damage/fade) from WorldRendererBlockOverlayMixin. CrystalDriver interface + AutoCrystal.driver()
let the shared hooks (InteractionCoordinator, ViewController, LivingEntityMixin, ClientPlayNetworkHandlerMixin) use whichever
crystal module is on; enabling one disables the other. Not ported: wall range, Sequential/Instant/Await, DamageSync, Multipoint.
CI OK, not seen in game.

AutoCrystal V2 speed fix (user: place/break much slower than Zio). Root cause found by reading the engine: it serializes everything
(InteractionCoordinator allows one action per tick, CrystalTimingTracker.canPlace needs no pending place AND no pending break,
baseHit rejects a base while the old crystal entity still exists, spawn/removal only noticed on the next tick) so a cycle costs about
two round trips plus ticks. Zio avoids this with Instant (attack in the spawn packet handler) and Sequential (place again right after
the attack). Added both: onEntitySpawn hook (ClientPlayNetworkHandlerMixin method_11112 TAIL -> CrystalDriver.onEntitySpawn) and
sequentialPlace() called from the attack completion callback and from instantBreak. Settings Instant and Sequential (default on).
CI OK, not seen in game.

AutoCrystal V2 round 3 (user bugs: head turns away after placing, ghost obsidian, still slow at delay 0). Fixes in AutoCrystalV2.java:
- Aim hold: commitBase/commitAim remember the base and the placement point; tick() keeps rotating there (holdAim) while no plan is active,
  the break plan reuses that point, so one rotation serves attack + re-place. Cleared when sequential re-place is impossible.
- Hysteresis: placement scan keeps commitBase unless another base adds Switch Margin damage (or becomes lethal); committed crystal is
  preferred when breaking.
- Ghost blocks: placement packets are sent without client prediction (interact(): PendingUpdateManager via ClientWorldAccessor), slot
  swaps always send UpdateSelectedSlot. Cause was Silent swap with a block in hand: client predicted obsidian on top of the base.
- Delays: unused ms delay settings (only ticks count), Ticks Existed default 0, Response Timeout now follows ping (3..10 ticks),
  coordinator allows one action per tick (bypassed by Instant/Sequential), canPlace waits for pending place AND pending break.
CI OK, not seen in game.

Removed Kill Aura and AutoCrystal V2 at the user's request (and the code that only served them).
