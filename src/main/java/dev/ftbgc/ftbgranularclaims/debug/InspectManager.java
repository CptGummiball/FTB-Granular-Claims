package dev.ftbgc.ftbgranularclaims.debug;

import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.TeamRank;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.target.EntityClassifier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * {@code /ftbgc admin inspect} - while active, clicking a block or entity prints the full
 * resolution trace (target, tags, category, claim, relationship, detected action, matched
 * permission, source, final result) and cancels the action itself. Essential for modpack
 * compatibility work.
 */
public final class InspectManager {
    private static final Set<UUID> INSPECTING = ConcurrentHashMap.newKeySet();

    private InspectManager() {
    }

    public static boolean toggle(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!INSPECTING.remove(id)) {
            INSPECTING.add(id);
            return true;
        }
        return false;
    }

    public static boolean isInspecting(ServerPlayer player) {
        return INSPECTING.contains(player.getUUID());
    }

    public static void remove(UUID id) {
        INSPECTING.remove(id);
    }

    public static void report(ServerPlayer player, PermissionContext ctx, PermissionResolver.Resolution resolution) {
        player.sendSystemMessage(header("FTB Granular Claims Inspect"));

        Entity target = ctx.targetEntity();
        if (target != null) {
            line(player, "Target Type", "Entity");
            line(player, "Entity Registry ID", BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString());
            line(player, "Entity Class", target.getClass().getName());
            String tags = target.getType().builtInRegistryHolder().tags()
                    .map(t -> "#" + t.location()).collect(Collectors.joining(", "));
            line(player, "Tags", tags.isEmpty() ? "-" : tags);
            line(player, "Detected Category", EntityClassifier.classify(target).category().name());
        } else {
            BlockState state = ctx.blockState();
            line(player, "Target Type", "Block");
            line(player, "Block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            String tags = state.getBlock().builtInRegistryHolder().tags()
                    .map(t -> "#" + t.location()).collect(Collectors.joining(", "));
            line(player, "Tags", tags.isEmpty() ? "-" : tags);
        }

        BlockPos pos = ctx.pos();
        line(player, "Position", pos.getX() + " " + pos.getY() + " " + pos.getZ());
        line(player, "Chunk", (pos.getX() >> 4) + " / " + (pos.getZ() >> 4));

        ClaimedChunk chunk = resolution.chunk() != null ? resolution.chunk()
                : FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(ctx.level(), pos));
        if (chunk == null) {
            line(player, "Claim", "not claimed (wilderness - FTB Chunks rules apply)");
        } else {
            ChunkTeamData teamData = chunk.getTeamData();
            line(player, "FTB Team", teamData.getTeam().getName().getString());
            line(player, "Player Relationship", relationship(player, teamData));
        }

        line(player, "Detected Action", ctx.action().name());
        if (resolution.chain() != null) {
            line(player, "Permission Chain", resolution.chain().stream().map(ClaimPermission::id).collect(Collectors.joining(" -> ")));
        }
        line(player, "Matched Permission", resolution.matched() != null ? resolution.matched().id() : "-");
        String source = switch (resolution.source()) {
            case PLAYER_OVERRIDE -> "Player Override (" + resolution.matchedOverride() + ")";
            case CHUNK_OVERRIDE -> "Chunk Override (" + levelName(resolution) + ")";
            case TEAM_DEFAULT -> "Team Default (" + levelName(resolution) + ")";
            case NONE -> "none (FTB Chunks fallback)";
        };
        line(player, "Permission Source", source);

        String result = switch (resolution.decision()) {
            case ALLOW -> "ALLOW";
            case DENY -> "DENY";
            case PASS -> "PASS (FTB Chunks decides)";
        };
        MutableComponent resultLine = Component.literal("Final Result: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(result).withStyle(switch (resolution.decision()) {
                    case ALLOW -> ChatFormatting.GREEN;
                    case DENY -> ChatFormatting.RED;
                    case PASS -> ChatFormatting.YELLOW;
                }));
        player.sendSystemMessage(resultLine);
    }

    private static String levelName(PermissionResolver.Resolution resolution) {
        return resolution.matchedLevel() != null ? resolution.matchedLevel().getSerializedName() : "?";
    }

    private static String relationship(ServerPlayer player, ChunkTeamData teamData) {
        UUID id = player.getUUID();
        TeamRank rank = teamData.getTeam().getRankForPlayer(id);
        if (rank.isAtLeast(TeamRank.OWNER)) {
            return "OWNER";
        } else if (teamData.isTeamMember(id)) {
            return "TEAM_MEMBER";
        } else if (teamData.isAlly(id)) {
            return "ALLY";
        }
        return "PUBLIC";
    }

    private static Component header(String text) {
        return Component.literal("== " + text + " ==").withStyle(ChatFormatting.GOLD);
    }

    private static void line(ServerPlayer player, String key, String value) {
        player.sendSystemMessage(Component.literal(key + ": ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE)));
    }
}
