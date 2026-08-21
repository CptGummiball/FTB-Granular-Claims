package dev.ftbgc.ftbgranularclaims.event;

import dev.architectury.hooks.level.entity.PlayerHooks;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.debug.InspectManager;
import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import dev.ftbgc.ftbgranularclaims.storage.ClaimsStorage;
import dev.ftbgc.ftbgranularclaims.target.BlockClassifier;
import dev.ftbgc.ftbgranularclaims.target.EntityClassifier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Fabric event hooks for actions FTB Chunks does not manage itself (attacks on living entities,
 * indirect damage) plus lifecycle wiring. These are pure additional deny layers - FTB never denies
 * these actions, so there is no FTB veto to override here.
 */
public final class GameEventHandlers {
    private GameEventHandlers() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            PermissionRegistry.freeze();
            ClaimsStorage.init(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ClaimsStorage.shutdown());
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            BlockClassifier.invalidate();
            EntityClassifier.invalidate();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                InspectManager.remove(handler.getPlayer().getUUID()));

        // Granular data for a chunk disappears with its claim; re-claiming starts fresh from team defaults.
        ClaimedChunkEvent.AFTER_UNCLAIM.register((source, chunk) -> PermissionService.onChunkUnclaimed(chunk));

        AttackEntityCallback.EVENT.register(GameEventHandlers::onAttackEntity);
        UseEntityCallback.EVENT.register(GameEventHandlers::onUseEntityInspect);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(GameEventHandlers::onAllowDamage);
    }

    /**
     * Direct melee attacks on living entities. FTB Chunks intentionally does not protect living
     * entities (only paintings/item frames via its non-living check and PvP separately), so this
     * hook adds the granular ATTACK_* layer. Non-living targets are left to the FTB path, which
     * runs through the {@code shouldPreventInteraction} mixin instead.
     */
    private static InteractionResult onAttackEntity(Player player, net.minecraft.world.level.Level level,
                                                    net.minecraft.world.InteractionHand hand, Entity entity,
                                                    @Nullable net.minecraft.world.phys.EntityHitResult hitResult) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer) || PlayerHooks.isFake(serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (entity instanceof Player) {
            return InteractionResult.PASS; // PvP stays with FTB Chunks
        }
        if (InspectManager.isInspecting(serverPlayer)) {
            PermissionContext ctx = PermissionContext.entity(serverPlayer, entity, ActionType.ATTACK_ENTITY, hand);
            InspectManager.report(serverPlayer, ctx, PermissionResolver.resolve(ctx));
            return InteractionResult.FAIL;
        }
        if (!(entity instanceof LivingEntity)) {
            return InteractionResult.PASS;
        }
        PermissionContext ctx = PermissionContext.entity(serverPlayer, entity, ActionType.ATTACK_ENTITY, hand);
        PermissionResolver.Resolution resolution = PermissionService.resolveDirect(ctx);
        if (resolution.decision() == PermissionDecision.DENY) {
            PermissionService.notifyDenied(serverPlayer, resolution.matched());
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    /**
     * Inspect-mode for entity right-clicks. Fires at packet level, before FTB Chunks' own entity
     * interaction check, so the report appears even when FTB would deny the interaction.
     */
    private static InteractionResult onUseEntityInspect(Player player, net.minecraft.world.level.Level level,
                                                        net.minecraft.world.InteractionHand hand, Entity entity,
                                                        @Nullable net.minecraft.world.phys.EntityHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer && InspectManager.isInspecting(serverPlayer)) {
            PermissionContext ctx = PermissionContext.entity(serverPlayer, entity, ActionType.INTERACT_ENTITY, hand);
            InspectManager.report(serverPlayer, ctx, PermissionResolver.resolve(ctx));
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    /**
     * Indirect damage attributable to a player: projectiles (arrows, tridents), player-caused
     * explosions and player-owned tamed animals. Direct melee is already stopped at swing time;
     * unattributable environmental damage (fire, cactus, fall) is intentionally not claim-gated.
     */
    private static boolean onAllowDamage(LivingEntity entity, DamageSource source, float amount) {
        if (entity.level().isClientSide() || entity instanceof Player) {
            return true;
        }
        ServerPlayer attacker = resolveAttacker(source, entity);
        if (attacker == null || PlayerHooks.isFake(attacker)) {
            return true;
        }
        PermissionContext ctx = PermissionContext.entity(attacker, entity, ActionType.ATTACK_ENTITY, null);
        PermissionResolver.Resolution resolution = PermissionService.resolveDirect(ctx);
        if (resolution.decision() == PermissionDecision.DENY) {
            PermissionService.notifyDenied(attacker, resolution.matched());
            return false;
        }
        return true;
    }

    @Nullable
    private static ServerPlayer resolveAttacker(DamageSource source, Entity victim) {
        Entity cause = source.getEntity();
        if (cause == victim) {
            return null;
        }
        if (cause instanceof ServerPlayer player) {
            return player;
        }
        if (cause instanceof OwnableEntity ownable && ownable.getOwner() instanceof ServerPlayer owner) {
            return owner;
        }
        return null;
    }
}
