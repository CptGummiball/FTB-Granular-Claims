package dev.ftbgc.ftbgranularclaims.permission;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;
import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.debug.InspectManager;
import dev.ftbgc.ftbgranularclaims.integration.ftbteams.TeamPropertyBridge;
import dev.ftbgc.ftbgranularclaims.storage.ChunkPermissionData;
import dev.ftbgc.ftbgranularclaims.storage.ClaimsStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single facade used by the FTB bridge mixin, our own event hooks, the network handlers (GUI) and
 * all commands. There is intentionally no other place implementing permission business logic.
 */
public final class PermissionService {
    private static final long NOTIFY_COOLDOWN_MS = 1500L;
    private static final Map<UUID, Long> LAST_NOTIFY = new ConcurrentHashMap<>();
    private static boolean debugLogging = false;

    private PermissionService() {
    }

    // ------------------------------------------------------------------ resolution entry points

    /**
     * Entry point for the {@code shouldPreventInteraction} mixin. Maps FTB's {@link Protection}
     * instance plus the current {@link InteractionPhase} to a granular action; returns PASS when
     * the granular layer has no opinion, in which case FTB's original logic runs unchanged.
     */
    public static PermissionResolver.Resolution resolveForFtbProtection(ServerPlayer player, InteractionHand hand,
                                                                        BlockPos pos, Protection protection,
                                                                        @Nullable Entity targetEntity,
                                                                        @Nullable ClaimedChunk chunk) {
        ServerLevel level = (ServerLevel) player.level();
        PermissionContext ctx = contextForFtbProtection(player, level, hand, pos, protection, targetEntity);
        if (ctx == null) {
            if (debugLogging) {
                FTBGranularClaims.LOGGER.info("[debug] {} unmapped FTB protection {} at {} (phase={}) -> PASS",
                        player.getGameProfile().getName(), protection, pos.toShortString(), InteractionPhase.current());
            }
            return PermissionResolver.Resolution.PASS_UNMANAGED;
        }
        // Bucket actions re-resolve the claim at the actual fluid position
        ClaimedChunk effectiveChunk = ctx.pos().equals(pos) ? chunk
                : FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, ctx.pos()));
        PermissionResolver.Resolution resolution = PermissionResolver.resolve(ctx, effectiveChunk);
        logDebug(ctx, resolution);
        return resolution;
    }

    @Nullable
    private static PermissionContext contextForFtbProtection(ServerPlayer player, ServerLevel level, InteractionHand hand,
                                                             BlockPos pos, Protection protection, @Nullable Entity targetEntity) {
        if (protection == Protection.EDIT_AND_INTERACT_BLOCK) {
            return switch (InteractionPhase.current()) {
                case BREAK -> PermissionContext.block(player, level, pos, ActionType.BREAK_BLOCK, hand);
                case PLACE -> PermissionContext.block(player, level, pos, ActionType.PLACE_BLOCK, hand);
                case USE_BLOCK -> PermissionContext.block(player, level, pos, ActionType.INTERACT_BLOCK, hand);
                // Unknown caller (another mod using FTB's protection API) - stay neutral.
                case NONE -> null;
            };
        } else if (protection == Protection.EDIT_BLOCK) {
            // Farmland trampling and Forge-only paths: treated as block breaking.
            return PermissionContext.block(player, level, pos, ActionType.BREAK_BLOCK, hand);
        } else if (protection == Protection.INTERACT_BLOCK) {
            return PermissionContext.block(player, level, pos, ActionType.INTERACT_BLOCK, hand);
        } else if (protection == Protection.RIGHT_CLICK_ITEM) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof BucketItem) {
                boolean empty = stack.is(net.minecraft.world.item.Items.BUCKET);
                BlockPos fluidPos = raytraceFluidTarget(player, level, empty);
                if (fluidPos != null) {
                    ActionType action = empty ? ActionType.PICKUP_FLUID : ActionType.PLACE_FLUID;
                    return PermissionContext.item(player, level, fluidPos, action, hand, stack);
                }
            }
            return PermissionContext.item(player, level, pos, ActionType.USE_ITEM, hand, stack);
        } else if (protection == Protection.INTERACT_ENTITY) {
            return targetEntity == null ? null : PermissionContext.entity(player, targetEntity, ActionType.INTERACT_ENTITY, hand);
        } else if (protection == Protection.ATTACK_NONLIVING_ENTITY) {
            return targetEntity == null ? null : PermissionContext.entity(player, targetEntity, ActionType.ATTACK_ENTITY, hand);
        } else if (protection == Protection.EDIT_FLUID) {
            return PermissionContext.block(player, level, pos, ActionType.PICKUP_FLUID, hand);
        }
        return null; // unknown third-party Protection - stay neutral
    }

    /**
     * Inspect-mode hook for the {@code shouldPreventInteraction} mixin: if the player is
     * inspecting and the call maps to a granular action, report the full trace and return true
     * (the mixin then blocks the action). Works in claims and wilderness alike.
     */
    public static boolean tryInspectFtbProtection(ServerPlayer player, InteractionHand hand, BlockPos pos,
                                                  Protection protection, @Nullable Entity targetEntity,
                                                  @Nullable ClaimedChunk chunk) {
        if (!InspectManager.isInspecting(player)) {
            return false;
        }
        ServerLevel level = (ServerLevel) player.level();
        PermissionContext ctx = contextForFtbProtection(player, level, hand, pos, protection, targetEntity);
        if (ctx == null) {
            return false;
        }
        ClaimedChunk effectiveChunk = ctx.pos().equals(pos) ? chunk
                : FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, ctx.pos()));
        InspectManager.report(player, ctx, PermissionResolver.resolve(ctx, effectiveChunk));
        return true;
    }

    /**
     * Mirrors {@code BucketItem}'s ray trace so bucket permissions are checked against the block
     * actually affected (which may sit in a neighbouring claim).
     */
    @Nullable
    private static BlockPos raytraceFluidTarget(ServerPlayer player, ServerLevel level, boolean pickup) {
        Vec3 eye = player.getEyePosition();
        Vec3 view = player.getViewVector(1.0F);
        double reach = player.blockInteractionRange();
        Vec3 end = eye.add(view.scale(reach));
        ClipContext.Fluid fluidMode = pickup ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, fluidMode, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        BlockPos pos = hit.getBlockPos();
        if (pickup || level.getBlockState(pos).canBeReplaced()) {
            return pos;
        }
        return pos.relative(hit.getDirection());
    }

    /**
     * Entry point for our own hooks (living-entity attacks, indirect damage, item pickup/drop,
     * pressure plates) - actions FTB Chunks does not manage itself. Purely an additional deny
     * layer: PASS and ALLOW both mean "do not interfere".
     */
    public static PermissionResolver.Resolution resolveDirect(PermissionContext ctx) {
        PermissionResolver.Resolution resolution = PermissionResolver.resolve(ctx);
        logDebug(ctx, resolution);
        return resolution;
    }

    /**
     * Convenience wrapper: resolve and, on DENY, notify the player (with cooldown).
     */
    public static PermissionDecision decideDirect(PermissionContext ctx, boolean notifyOnDeny) {
        if (InspectManager.isInspecting(ctx.player())) {
            InspectManager.report(ctx.player(), ctx, PermissionResolver.resolve(ctx));
            return PermissionDecision.DENY; // inspect mode blocks the action itself
        }
        PermissionResolver.Resolution resolution = resolveDirect(ctx);
        if (resolution.decision() == PermissionDecision.DENY && notifyOnDeny) {
            notifyDenied(ctx.player(), resolution.matched());
        }
        return resolution.decision();
    }

    // ------------------------------------------------------------------ feedback / debug

    public static void notifyDenied(ServerPlayer player, @Nullable ClaimPermission permission) {
        long now = System.currentTimeMillis();
        Long last = LAST_NOTIFY.get(player.getUUID());
        if (last != null && now - last < NOTIFY_COOLDOWN_MS) {
            return;
        }
        LAST_NOTIFY.put(player.getUUID(), now);
        Component name = permission != null ? permission.displayName() : Component.literal("?");
        player.displayClientMessage(Component.translatable("ftbgranularclaims.action_prevented", name)
                .withStyle(ChatFormatting.GOLD), true);
    }

    public static boolean isDebugLogging() {
        return debugLogging;
    }

    public static boolean toggleDebugLogging() {
        debugLogging = !debugLogging;
        return debugLogging;
    }

    private static void logDebug(PermissionContext ctx, PermissionResolver.Resolution resolution) {
        if (debugLogging) {
            FTBGranularClaims.LOGGER.info("[debug] {} {} at {} -> {} (permission={}, source={})",
                    ctx.player().getGameProfile().getName(), ctx.action(), ctx.pos().toShortString(),
                    resolution.decision(), resolution.matched(), resolution.source());
        }
    }

    // ------------------------------------------------------------------ management (GUI + commands)

    public static boolean canManageTeam(ServerPlayer player, Team team) {
        return team.getRankForPlayer(player.getUUID()).isOfficerOrBetter()
                || player.hasPermissions(Commands.LEVEL_GAMEMASTERS);
    }

    public static boolean canManageChunk(ServerPlayer player, ClaimedChunk chunk) {
        return canManageTeam(player, chunk.getTeamData().getTeam());
    }

    @Nullable
    public static ClaimedChunk claimedChunkAt(ServerLevel level, BlockPos pos) {
        return FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, pos));
    }

    public static AccessLevel getChunkOverride(ClaimedChunk chunk, ClaimPermission permission) {
        ChunkPermissionData data = chunkData(chunk);
        return data == null ? AccessLevel.DEFAULT : data.override(permission);
    }

    public static void setChunkOverride(ClaimedChunk chunk, ClaimPermission permission, AccessLevel level) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var teamData = ClaimsStorage.get().team(teamId);
        var pos = chunk.getPos();
        teamData.getOrCreateChunk(pos.dimension(), pos.x(), pos.z()).setOverride(permission, level);
        ClaimsStorage.get().markDirtyAndSave(teamId);
    }

    /**
     * Batch variant used by the GUI packet handler: applies all values, then persists once.
     */
    public static void setChunkOverrides(ClaimedChunk chunk, Map<ClaimPermission, AccessLevel> values) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ChunkPermissionData data = ClaimsStorage.get().team(teamId).getOrCreateChunk(pos.dimension(), pos.x(), pos.z());
        values.forEach(data::setOverride);
        ClaimsStorage.get().markDirtyAndSave(teamId);
    }

    public static void setPlayerOverrides(ClaimedChunk chunk, UUID target, Map<ClaimPermission, OverrideValue> values) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ChunkPermissionData data = ClaimsStorage.get().team(teamId).getOrCreateChunk(pos.dimension(), pos.x(), pos.z());
        values.forEach((permission, value) -> data.setPlayerOverride(target, permission, value));
        ClaimsStorage.get().markDirtyAndSave(teamId);
    }

    public static void resetChunkOverrides(ClaimedChunk chunk) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ChunkPermissionData data = ClaimsStorage.get().team(teamId).chunk(pos.dimension(), pos.x(), pos.z());
        if (data != null) {
            data.clearOverrides();
            ClaimsStorage.get().markDirtyAndSave(teamId);
        }
    }

    public static OverrideValue getPlayerOverride(ClaimedChunk chunk, UUID target, ClaimPermission permission) {
        ChunkPermissionData data = chunkData(chunk);
        return data == null ? OverrideValue.DEFAULT : data.playerOverride(target, permission);
    }

    public static void setPlayerOverride(ClaimedChunk chunk, UUID target, ClaimPermission permission, OverrideValue value) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ClaimsStorage.get().team(teamId).getOrCreateChunk(pos.dimension(), pos.x(), pos.z())
                .setPlayerOverride(target, permission, value);
        ClaimsStorage.get().markDirtyAndSave(teamId);
    }

    public static void addPlayerOverrideRow(ClaimedChunk chunk, UUID target) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ClaimsStorage.get().team(teamId).getOrCreateChunk(pos.dimension(), pos.x(), pos.z()).touchPlayer(target);
    }

    public static void clearPlayerOverrides(ClaimedChunk chunk, UUID target) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ChunkPermissionData data = ClaimsStorage.get().team(teamId).chunk(pos.dimension(), pos.x(), pos.z());
        if (data != null) {
            data.clearPlayerOverrides(target);
            ClaimsStorage.get().markDirtyAndSave(teamId);
        }
    }

    public static Map<String, AccessLevel> chunkOverridesView(ClaimedChunk chunk) {
        ChunkPermissionData data = chunkData(chunk);
        return data == null ? Map.of() : data.overridesView();
    }

    public static Map<UUID, Map<String, OverrideValue>> playerOverridesView(ClaimedChunk chunk) {
        ChunkPermissionData data = chunkData(chunk);
        return data == null ? Map.of() : data.playerOverridesView();
    }

    public static Map<String, AccessLevel> teamDefaultsView(Team team) {
        Map<String, AccessLevel> map = new HashMap<>();
        for (ClaimPermission permission : PermissionRegistry.all()) {
            map.put(permission.id(), TeamPropertyBridge.getTeamDefault(team, permission));
        }
        return map;
    }

    @Nullable
    private static ChunkPermissionData chunkData(ClaimedChunk chunk) {
        var pos = chunk.getPos();
        return ClaimsStorage.get().team(chunk.getTeamData().getTeam().getTeamId()).chunk(pos.dimension(), pos.x(), pos.z());
    }

    public static void onChunkUnclaimed(ClaimedChunk chunk) {
        UUID teamId = chunk.getTeamData().getTeam().getTeamId();
        var pos = chunk.getPos();
        ClaimsStorage.get().team(teamId).removeChunk(pos.dimension(), pos.x(), pos.z());
        ClaimsStorage.get().markDirtyAndSave(teamId);
    }
}
