package dev.ftbgc.ftbgranularclaims;

import dev.ftbgc.ftbgranularclaims.command.FTBGCCommands;
import dev.ftbgc.ftbgranularclaims.config.GroupsConfig;
import dev.ftbgc.ftbgranularclaims.event.GameEventHandlers;
import dev.ftbgc.ftbgranularclaims.integration.easynpc.EasyNpcCompat;
import dev.ftbgc.ftbgranularclaims.integration.ftbteams.TeamPropertyBridge;
import dev.ftbgc.ftbgranularclaims.network.GranularServerNetwork;
import dev.ftbgc.ftbgranularclaims.permission.Permissions;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FTB Granular Claims - a granular, server-side permission layer on top of FTB Chunks and
 * FTB Teams. FTB Chunks keeps full ownership of claiming, chunk ownership, force loading and the
 * map; FTB Teams keeps teams, members and allies. This mod only adds the fine-grained access
 * decision and stores nothing but its own permission data.
 */
public final class FTBGranularClaims implements ModInitializer {
    public static final String MOD_ID = "ftb_granular_claims";
    public static final Logger LOGGER = LoggerFactory.getLogger("FTB Granular Claims");

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        Permissions.init();
        TeamPropertyBridge.init();
        EasyNpcCompat.init();
        GroupsConfig.load();
        GranularServerNetwork.register();
        GameEventHandlers.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                FTBGCCommands.register(dispatcher));
        LOGGER.info("FTB Granular Claims initialized ({} permissions registered)",
                dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry.all().size());
    }
}
