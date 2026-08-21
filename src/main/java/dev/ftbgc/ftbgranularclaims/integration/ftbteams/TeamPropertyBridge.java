package dev.ftbgc.ftbgranularclaims.integration.ftbteams;

import dev.ftb.mods.ftblibrary.util.NetworkHelper;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import dev.ftb.mods.ftbteams.net.UpdatePropertiesResponseMessage;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import net.minecraft.server.MinecraftServer;

/**
 * Bridges team defaults to FTB Teams properties.
 *
 * <p>Each permission registers one {@code EnumProperty} via {@code TeamEvent.COLLECT_PROPERTIES};
 * FTB Teams persists and syncs them and shows them (grouped under this mod's namespace) in the
 * team settings GUI ("My Team → Settings"). Commands write through {@link #setTeamDefault} which
 * also broadcasts the change so open GUIs stay in sync - the exact flow FTB Teams itself uses.</p>
 */
public final class TeamPropertyBridge {
    private TeamPropertyBridge() {
    }

    public static void init() {
        TeamEvent.COLLECT_PROPERTIES.register(event ->
                PermissionRegistry.all().forEach(permission -> event.add(permission.teamProperty())));
    }

    public static AccessLevel getTeamDefault(Team team, ClaimPermission permission) {
        AccessLevel level = AccessLevel.byName(team.getProperty(permission.teamProperty()));
        return level == null ? AccessLevel.DEFAULT : level;
    }

    public static void setTeamDefault(MinecraftServer server, Team team, ClaimPermission permission, AccessLevel level) {
        team.setProperty(permission.teamProperty(), level.getSerializedName());
        // keep clients (open team settings GUIs) in sync, mirroring FTB Teams' own update flow
        NetworkHelper.sendToAll(server, new UpdatePropertiesResponseMessage(team.getId(), team.getProperties()));
    }
}
