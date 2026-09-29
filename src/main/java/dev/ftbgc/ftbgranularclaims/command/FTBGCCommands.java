package dev.ftbgc.ftbgranularclaims.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;
import dev.ftbgc.ftbgranularclaims.config.GroupsConfig;
import dev.ftbgc.ftbgranularclaims.debug.InspectManager;
import dev.ftbgc.ftbgranularclaims.debug.TesseractProbe;
import dev.ftbgc.ftbgranularclaims.integration.ftbteams.TeamPropertyBridge;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import dev.ftbgc.ftbgranularclaims.target.EntityClassifier;
import dev.ftbgc.ftbgranularclaims.target.BlockClassifier;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Command layer: full functional parity with the GUI - team defaults, chunk overrides, player
 * overrides, inspect and admin tools all call the same {@link PermissionService} the GUI uses.
 */
public final class FTBGCCommands {
    private static final SimpleCommandExceptionType NOT_CLAIMED =
            new SimpleCommandExceptionType(Component.translatable("ftbgranularclaims.message.not_claimed"));
    private static final SimpleCommandExceptionType NO_PERMISSION =
            new SimpleCommandExceptionType(Component.translatable("ftbgranularclaims.message.no_permission"));
    private static final SimpleCommandExceptionType UNKNOWN_PERMISSION =
            new SimpleCommandExceptionType(Component.translatable("ftbgranularclaims.message.unknown_permission"));
    private static final SimpleCommandExceptionType UNKNOWN_ACCESS =
            new SimpleCommandExceptionType(Component.translatable("ftbgranularclaims.message.unknown_access"));
    private static final SimpleCommandExceptionType NO_TEAM =
            new SimpleCommandExceptionType(Component.translatable("ftbgranularclaims.message.no_team"));
    private static final SimpleCommandExceptionType ONE_PLAYER =
            new SimpleCommandExceptionType(Component.translatable("ftbgranularclaims.message.one_player"));

    private static final SuggestionProvider<CommandSourceStack> PERMISSION_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(PermissionRegistry.all().stream().map(ClaimPermission::id), builder);
    private static final SuggestionProvider<CommandSourceStack> ACCESS_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("default", "public", "allies", "team", "owner", "nobody"), builder);
    private static final SuggestionProvider<CommandSourceStack> OVERRIDE_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("allow", "deny", "default"), builder);

    private FTBGCCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(buildRoot("ftbgc"));
        dispatcher.register(buildRoot("ftbgranularclaims"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(String name) {
        return literal(name)
                .then(literal("chunk")
                        .then(literal("permissions")
                                .executes(ctx -> showChunkPermissions(ctx))
                                .then(literal("reset")
                                        .executes(ctx -> resetAllChunkPermissions(ctx))))
                        .then(literal("permission")
                                .then(literal("get")
                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                .executes(ctx -> getChunkPermission(ctx))))
                                .then(literal("set")
                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                .then(argument("access", StringArgumentType.word()).suggests(ACCESS_SUGGESTIONS)
                                                        .executes(ctx -> setChunkPermission(ctx)))))
                                .then(literal("reset")
                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                .executes(ctx -> resetChunkPermission(ctx)))))
                        .then(literal("player")
                                .then(argument("player", GameProfileArgument.gameProfile())
                                        .then(literal("permissions")
                                                .executes(ctx -> showPlayerOverrides(ctx)))
                                        .then(literal("permission")
                                                .then(literal("set")
                                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                                .then(argument("value", StringArgumentType.word()).suggests(OVERRIDE_SUGGESTIONS)
                                                                        .executes(ctx -> setPlayerOverride(ctx)))))
                                                .then(literal("reset")
                                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                                .executes(ctx -> resetPlayerOverride(ctx)))))
                                        .then(literal("reset")
                                                .executes(ctx -> clearPlayerOverrides(ctx))))))
                .then(literal("team")
                        .then(literal("permissions")
                                .executes(ctx -> showTeamPermissions(ctx)))
                        .then(literal("permission")
                                .then(literal("get")
                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                .executes(ctx -> getTeamPermission(ctx))))
                                .then(literal("set")
                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                .then(argument("access", StringArgumentType.word()).suggests(ACCESS_SUGGESTIONS)
                                                        .executes(ctx -> setTeamPermission(ctx)))))
                                .then(literal("reset")
                                        .then(argument("permission", StringArgumentType.word()).suggests(PERMISSION_SUGGESTIONS)
                                                .executes(ctx -> resetTeamPermission(ctx))))))
                .then(literal("admin")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(literal("reload")
                                .executes(ctx -> adminReload(ctx)))
                        .then(literal("inspect")
                                .executes(ctx -> adminInspect(ctx)))
                        .then(literal("debug")
                                .executes(ctx -> adminDebug(ctx)))
                        .then(literal("tesseract_probe")
                                .then(argument("pos", BlockPosArgument.blockPos())
                                        .executes(TesseractProbe::run)))
                        .then(literal("dump")
                                .executes(ctx -> adminDump(ctx))));
    }

    // ------------------------------------------------------------------ shared helpers

    private static ClaimPermission parsePermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimPermission permission = PermissionRegistry.byId(StringArgumentType.getString(ctx, "permission"));
        if (permission == null) {
            throw UNKNOWN_PERMISSION.create();
        }
        return permission;
    }

    private static AccessLevel parseAccess(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        AccessLevel level = AccessLevel.byName(StringArgumentType.getString(ctx, "access"));
        if (level == null) {
            throw UNKNOWN_ACCESS.create();
        }
        return level;
    }

    private static OverrideValue parseOverride(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        OverrideValue value = OverrideValue.byName(StringArgumentType.getString(ctx, "value"));
        if (value == null) {
            throw UNKNOWN_ACCESS.create();
        }
        return value;
    }

    private static ClaimedChunk manageableCurrentChunk(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ClaimedChunk chunk = PermissionService.claimedChunkAt((ServerLevel) player.level(), player.blockPosition());
        if (chunk == null) {
            throw NOT_CLAIMED.create();
        }
        if (!PermissionService.canManageChunk(player, chunk)) {
            throw NO_PERMISSION.create();
        }
        return chunk;
    }

    private static Team ownTeam(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Team team = FTBTeamsAPI.api().getManager().getTeamForPlayer(player).orElse(null);
        if (team == null) {
            throw NO_TEAM.create();
        }
        if (!PermissionService.canManageTeam(player, team)) {
            throw NO_PERMISSION.create();
        }
        return team;
    }

    private static UUID singleProfile(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        if (profiles.size() != 1) {
            throw ONE_PLAYER.create();
        }
        return profiles.iterator().next().getId();
    }

    private static void feedback(CommandContext<CommandSourceStack> ctx, Component component) {
        ctx.getSource().sendSuccess(() -> component, false);
    }

    private static Component value(String s) {
        return Component.literal(s.toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.AQUA);
    }

    // ------------------------------------------------------------------ chunk commands

    private static int showChunkPermissions(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        Team team = chunk.getTeamData().getTeam();
        feedback(ctx, Component.translatable("ftbgranularclaims.command.chunk_header",
                chunk.getPos().x(), chunk.getPos().z(), team.getName()).withStyle(ChatFormatting.GOLD));
        Map<String, AccessLevel> overrides = PermissionService.chunkOverridesView(chunk);
        int shown = 0;
        for (ClaimPermission permission : PermissionRegistry.all()) {
            AccessLevel override = overrides.getOrDefault(permission.id(), AccessLevel.DEFAULT);
            AccessLevel teamDefault = TeamPropertyBridge.getTeamDefault(team, permission);
            if (override != AccessLevel.DEFAULT) {
                feedback(ctx, Component.literal("  " + permission.id() + ": ").withStyle(ChatFormatting.GRAY)
                        .append(value(override.getSerializedName()))
                        .append(Component.literal(" (").append(Component.translatable("ftbgranularclaims.source.chunk_override")).append(")")
                                .withStyle(ChatFormatting.YELLOW)));
                shown++;
            } else if (teamDefault != AccessLevel.DEFAULT) {
                feedback(ctx, Component.literal("  " + permission.id() + ": ").withStyle(ChatFormatting.GRAY)
                        .append(value(teamDefault.getSerializedName()))
                        .append(Component.literal(" (").append(Component.translatable("ftbgranularclaims.source.team_default")).append(")")
                                .withStyle(ChatFormatting.DARK_AQUA)));
                shown++;
            }
        }
        if (shown == 0) {
            feedback(ctx, Component.translatable("ftbgranularclaims.command.all_default").withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private static int getChunkPermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        ClaimPermission permission = parsePermission(ctx);
        AccessLevel override = PermissionService.getChunkOverride(chunk, permission);
        AccessLevel teamDefault = TeamPropertyBridge.getTeamDefault(chunk.getTeamData().getTeam(), permission);

        String valueName;
        Component source;
        if (override != AccessLevel.DEFAULT) {
            valueName = override.getSerializedName();
            source = Component.translatable("ftbgranularclaims.source.chunk_override");
        } else if (teamDefault != AccessLevel.DEFAULT) {
            valueName = teamDefault.getSerializedName();
            source = Component.translatable("ftbgranularclaims.source.team_default");
        } else {
            valueName = "default";
            source = Component.translatable("ftbgranularclaims.source.ftb_fallback");
        }
        feedback(ctx, Component.literal(permission.id()).withStyle(ChatFormatting.GOLD));
        feedback(ctx, Component.translatable("ftbgranularclaims.command.value").append(": ").append(value(valueName)));
        feedback(ctx, Component.translatable("ftbgranularclaims.command.source").append(": ").append(source));
        return 1;
    }

    private static int setChunkPermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        ClaimPermission permission = parsePermission(ctx);
        AccessLevel level = parseAccess(ctx);
        PermissionService.setChunkOverride(chunk, permission, level);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.chunk_set",
                permission.id(), value(level.getSerializedName()), chunk.getPos().x(), chunk.getPos().z()));
        return 1;
    }

    private static int resetChunkPermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        ClaimPermission permission = parsePermission(ctx);
        PermissionService.setChunkOverride(chunk, permission, AccessLevel.DEFAULT);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.chunk_reset_one", permission.id()));
        return 1;
    }

    private static int resetAllChunkPermissions(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        PermissionService.resetChunkOverrides(chunk);
        feedback(ctx, Component.translatable("ftbgranularclaims.message.chunk_reset"));
        return 1;
    }

    // ------------------------------------------------------------------ player override commands

    private static int showPlayerOverrides(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        UUID target = singleProfile(ctx);
        Map<UUID, Map<String, OverrideValue>> all = PermissionService.playerOverridesView(chunk);
        Map<String, OverrideValue> values = all.getOrDefault(target, Map.of());
        feedback(ctx, Component.translatable("ftbgranularclaims.command.player_header", target.toString())
                .withStyle(ChatFormatting.GOLD));
        if (values.isEmpty()) {
            feedback(ctx, Component.translatable("ftbgranularclaims.command.all_default").withStyle(ChatFormatting.GRAY));
        } else {
            values.forEach((id, overrideValue) -> feedback(ctx,
                    Component.literal("  " + id + ": ").withStyle(ChatFormatting.GRAY)
                            .append(value(overrideValue.getSerializedName()))));
        }
        return 1;
    }

    private static int setPlayerOverride(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        UUID target = singleProfile(ctx);
        ClaimPermission permission = parsePermission(ctx);
        OverrideValue overrideValue = parseOverride(ctx);
        PermissionService.setPlayerOverride(chunk, target, permission, overrideValue);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.player_set",
                permission.id(), value(overrideValue.getSerializedName())));
        return 1;
    }

    private static int resetPlayerOverride(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        UUID target = singleProfile(ctx);
        ClaimPermission permission = parsePermission(ctx);
        PermissionService.setPlayerOverride(chunk, target, permission, OverrideValue.DEFAULT);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.player_reset_one", permission.id()));
        return 1;
    }

    private static int clearPlayerOverrides(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ClaimedChunk chunk = manageableCurrentChunk(ctx);
        UUID target = singleProfile(ctx);
        PermissionService.clearPlayerOverrides(chunk, target);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.player_cleared"));
        return 1;
    }

    // ------------------------------------------------------------------ team commands

    private static int showTeamPermissions(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Team team = ownTeam(ctx);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.team_header", team.getName())
                .withStyle(ChatFormatting.GOLD));
        int shown = 0;
        for (ClaimPermission permission : PermissionRegistry.all()) {
            AccessLevel level = TeamPropertyBridge.getTeamDefault(team, permission);
            if (level != AccessLevel.DEFAULT) {
                feedback(ctx, Component.literal("  " + permission.id() + ": ").withStyle(ChatFormatting.GRAY)
                        .append(value(level.getSerializedName())));
                shown++;
            }
        }
        if (shown == 0) {
            feedback(ctx, Component.translatable("ftbgranularclaims.command.all_default").withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private static int getTeamPermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Team team = ownTeam(ctx);
        ClaimPermission permission = parsePermission(ctx);
        AccessLevel level = TeamPropertyBridge.getTeamDefault(team, permission);
        feedback(ctx, Component.literal(permission.id()).withStyle(ChatFormatting.GOLD));
        feedback(ctx, Component.translatable("ftbgranularclaims.command.value").append(": ").append(value(level.getSerializedName())));
        feedback(ctx, Component.translatable("ftbgranularclaims.command.source").append(": ")
                .append(Component.translatable(level == AccessLevel.DEFAULT
                        ? "ftbgranularclaims.source.ftb_fallback" : "ftbgranularclaims.source.team_default")));
        return 1;
    }

    private static int setTeamPermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Team team = ownTeam(ctx);
        ClaimPermission permission = parsePermission(ctx);
        AccessLevel level = parseAccess(ctx);
        TeamPropertyBridge.setTeamDefault(ctx.getSource().getServer(), team, permission, level);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.team_set",
                permission.id(), value(level.getSerializedName())));
        return 1;
    }

    private static int resetTeamPermission(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Team team = ownTeam(ctx);
        ClaimPermission permission = parsePermission(ctx);
        TeamPropertyBridge.setTeamDefault(ctx.getSource().getServer(), team, permission, AccessLevel.DEFAULT);
        feedback(ctx, Component.translatable("ftbgranularclaims.command.team_reset_one", permission.id()));
        return 1;
    }

    // ------------------------------------------------------------------ admin commands

    private static int adminReload(CommandContext<CommandSourceStack> ctx) {
        GroupsConfig.load();
        BlockClassifier.invalidate();
        EntityClassifier.invalidate();
        feedback(ctx, Component.translatable("ftbgranularclaims.command.reloaded"));
        return 1;
    }

    private static int adminInspect(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        boolean active = InspectManager.toggle(player);
        feedback(ctx, Component.translatable(active
                ? "ftbgranularclaims.command.inspect_on" : "ftbgranularclaims.command.inspect_off"));
        return 1;
    }

    private static int adminDebug(CommandContext<CommandSourceStack> ctx) {
        boolean active = PermissionService.toggleDebugLogging();
        feedback(ctx, Component.translatable(active
                ? "ftbgranularclaims.command.debug_on" : "ftbgranularclaims.command.debug_off"));
        return 1;
    }

    private static int adminDump(CommandContext<CommandSourceStack> ctx) {
        Path file = ctx.getSource().getServer().getServerDirectory().resolve("ftb_granular_claims_dump.txt");
        List<String> lines = new ArrayList<>();
        lines.add("== FTB Granular Claims dump ==");
        lines.add("");
        lines.add("Permissions (" + PermissionRegistry.all().size() + "):");
        for (ClaimPermission permission : PermissionRegistry.all()) {
            lines.add("  " + permission.id() + " [" + permission.category().id() + "]"
                    + (permission.parent() != null ? " -> " + permission.parent().id() : ""));
        }
        lines.add("");
        lines.add("Block groups:");
        for (GroupsConfig.BlockGroup group : GroupsConfig.blockGroups()) {
            lines.add("  " + group.name() + " -> " + group.permissionId());
        }
        lines.add("");
        lines.add("Entity groups:");
        for (GroupsConfig.EntityGroup group : GroupsConfig.entityGroups()) {
            lines.add("  " + group.name() + " -> interact=" + group.interactPermissionId() + ", attack=" + group.attackPermissionId());
        }
        lines.add("");
        lines.add("Cached entity classifications (fills as entities are encountered):");
        EntityClassifier.cacheView().forEach((type, classification) ->
                lines.add("  " + BuiltInRegistries.ENTITY_TYPE.getKey(type) + " -> " + classification.category()
                        + (classification.groupInteract() != null ? " (group interact=" + classification.groupInteract().id() + ")" : "")));
        try {
            Files.write(file, lines);
            feedback(ctx, Component.translatable("ftbgranularclaims.command.dumped", file.toString()));
        } catch (IOException e) {
            FTBGranularClaims.LOGGER.error("Failed to write dump", e);
            ctx.getSource().sendFailure(Component.literal("Dump failed: " + e.getMessage()));
        }
        return 1;
    }
}
