package dev.ftbgc.ftbgranularclaims.permission;

import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.TeamRank;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;
import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.integration.ftbteams.TeamPropertyBridge;
import dev.ftbgc.ftbgranularclaims.storage.ChunkPermissionData;
import dev.ftbgc.ftbgranularclaims.storage.ClaimsStorage;
import dev.ftbgc.ftbgranularclaims.target.PermissionTargetResolver;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The resolution engine. Documented priority (see docs/ARCHITEKTUR.md):
 *
 * <pre>
 * for each permission in the chain (most specific first):
 *     player override (this chunk, this player)  ALLOW/DENY -> final
 *     chunk override  (level != DEFAULT)         evaluate    -> final
 *     team default    (level != DEFAULT)         evaluate    -> final
 * whole chain DEFAULT -> PASS (FTB Chunks decides as before)
 * </pre>
 *
 * A configured level always terminates: {@code interact_easy_npc=ALLIES} denies a public visitor
 * even if the more generic {@code interact_npc=PUBLIC} would have allowed them.
 */
public final class PermissionResolver {
    public enum Source {
        PLAYER_OVERRIDE,
        CHUNK_OVERRIDE,
        TEAM_DEFAULT,
        NONE
    }

    public record Resolution(PermissionDecision decision,
                             @Nullable ClaimPermission matched,
                             Source source,
                             @Nullable AccessLevel matchedLevel,
                             @Nullable OverrideValue matchedOverride,
                             @Nullable List<ClaimPermission> chain,
                             @Nullable ClaimedChunk chunk) {
        public static final Resolution PASS_UNMANAGED = new Resolution(PermissionDecision.PASS, null, Source.NONE, null, null, null, null);
    }

    private PermissionResolver() {
    }

    public static Resolution resolve(PermissionContext ctx) {
        ClaimedChunk chunk = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(ctx.level(), ctx.pos()));
        return resolve(ctx, chunk);
    }

    public static Resolution resolve(PermissionContext ctx, @Nullable ClaimedChunk chunk) {
        if (chunk == null) {
            // Wilderness stays entirely with FTB Chunks; the granular layer is claims-only.
            return Resolution.PASS_UNMANAGED;
        }

        List<ClaimPermission> chain = PermissionTargetResolver.chainFor(ctx);
        if (chain == null || chain.isEmpty()) {
            return Resolution.PASS_UNMANAGED;
        }
        return resolveChain(ctx.player(), chunk, chain);
    }

    /**
     * Resolves an explicit permission chain for a player in a claimed chunk. Also used by the
     * public API ({@code GranularClaimsApi.can}) so external checks share the exact same logic.
     */
    public static Resolution resolveChain(ServerPlayer player, ClaimedChunk chunk, List<ClaimPermission> chain) {
        ChunkTeamData teamData = chunk.getTeamData();
        UUID playerId = player.getUUID();
        ChunkPermissionData chunkData = ClaimsStorage.get()
                .team(teamData.getTeam().getTeamId())
                .chunk(chunk.getPos().dimension(), chunk.getPos().x(), chunk.getPos().z());

        for (ClaimPermission permission : chain) {
            if (chunkData != null) {
                OverrideValue playerOverride = chunkData.playerOverride(playerId, permission);
                if (playerOverride != OverrideValue.DEFAULT) {
                    PermissionDecision decision = playerOverride == OverrideValue.ALLOW ? PermissionDecision.ALLOW : PermissionDecision.DENY;
                    return new Resolution(decision, permission, Source.PLAYER_OVERRIDE, null, playerOverride, chain, chunk);
                }

                AccessLevel chunkLevel = chunkData.override(permission);
                if (chunkLevel != AccessLevel.DEFAULT) {
                    PermissionDecision decision = evaluate(chunkLevel, player, teamData);
                    return new Resolution(decision, permission, Source.CHUNK_OVERRIDE, chunkLevel, null, chain, chunk);
                }
            }

            AccessLevel teamLevel = TeamPropertyBridge.getTeamDefault(teamData.getTeam(), permission);
            if (teamLevel != AccessLevel.DEFAULT) {
                PermissionDecision decision = evaluate(teamLevel, player, teamData);
                return new Resolution(decision, permission, Source.TEAM_DEFAULT, teamLevel, null, chain, chunk);
            }
        }

        return new Resolution(PermissionDecision.PASS, null, Source.NONE, null, null, chain, chunk);
    }

    /**
     * Evaluates an access level against the player's relationship to the owning team, reusing
     * FTB Chunks' own relationship logic ({@code isAlly} honours the ALLY_MODE world config).
     */
    public static PermissionDecision evaluate(AccessLevel level, ServerPlayer player, ChunkTeamData teamData) {
        return switch (level) {
            case PUBLIC -> PermissionDecision.ALLOW;
            case ALLIES -> teamData.isAlly(player.getUUID()) ? PermissionDecision.ALLOW : PermissionDecision.DENY;
            case TEAM -> teamData.isTeamMember(player.getUUID()) ? PermissionDecision.ALLOW : PermissionDecision.DENY;
            case OWNER -> teamData.getTeam().getRankForPlayer(player.getUUID()).isAtLeast(TeamRank.OWNER)
                    ? PermissionDecision.ALLOW : PermissionDecision.DENY;
            case NOBODY -> PermissionDecision.DENY;
            case DEFAULT -> PermissionDecision.PASS;
        };
    }
}
