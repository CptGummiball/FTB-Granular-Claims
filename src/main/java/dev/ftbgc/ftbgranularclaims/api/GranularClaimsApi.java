package dev.ftbgc.ftbgranularclaims.api;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftbgc.ftbgranularclaims.permission.ActionType;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.target.PermissionTargetResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * Public API for other mods.
 *
 * <p>All checks are server-side. {@link PermissionDecision#PASS} means the granular layer has no
 * rule for the case - FTB Chunks' own protection then decides as if this mod were not installed.
 * The boolean helpers treat PASS as "not denied by the granular layer".</p>
 */
public final class GranularClaimsApi {
    private GranularClaimsApi() {
    }

    /**
     * Context-based check (preferred): resolves the full permission chain for the action described
     * by the context, exactly like the internal engine does for real gameplay events.
     */
    public static PermissionDecision check(PermissionContext context) {
        return PermissionResolver.resolve(context).decision();
    }

    /**
     * Checks one explicit permission (and its parent chain) at a position.
     */
    public static PermissionDecision check(ServerPlayer player, ServerLevel level, BlockPos pos, ClaimPermission permission) {
        ClaimedChunk chunk = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, pos));
        if (chunk == null) {
            return PermissionDecision.PASS;
        }
        return PermissionResolver.resolveChain(player, chunk, permission.chain()).decision();
    }

    public static boolean can(ServerPlayer player, ServerLevel level, BlockPos pos, ClaimPermission permission) {
        return check(player, level, pos, permission) != PermissionDecision.DENY;
    }

    public static boolean canInteract(ServerPlayer player, Entity entity) {
        return check(PermissionContext.entity(player, entity, ActionType.INTERACT_ENTITY, null)) != PermissionDecision.DENY;
    }

    public static boolean canAttack(ServerPlayer player, Entity entity) {
        return check(PermissionContext.entity(player, entity, ActionType.ATTACK_ENTITY, null)) != PermissionDecision.DENY;
    }

    /**
     * Registers a custom permission during mod initialization. The permission automatically gets a
     * team property (visible in the FTB Teams settings GUI), appears in the chunk permission GUI
     * under its category, and is addressable from all commands. Provide translations for
     * {@code ftbgranularclaims.permission.<id>} and
     * {@code ftbteamsconfig.ftb_granular_claims.<id>} (+ {@code .tooltip}).
     */
    public static ClaimPermission registerPermission(String id, PermissionCategory category, @Nullable ClaimPermission parent) {
        return PermissionRegistry.register(id, category, parent);
    }

    @Nullable
    public static ClaimPermission getPermission(String id) {
        return PermissionRegistry.byId(id);
    }

    /**
     * The permission chain the engine would use for interacting with / attacking this entity -
     * useful for compat debugging.
     */
    @Nullable
    public static java.util.List<ClaimPermission> entityPermissionChain(Entity entity, boolean interact) {
        return PermissionTargetResolver.entityChain(entity, interact);
    }
}
