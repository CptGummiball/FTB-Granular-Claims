package dev.ftbgc.ftbgranularclaims.client;

import dev.ftbgc.ftbgranularclaims.client.gui.GranularClientMenus;
import dev.ftbgc.ftbgranularclaims.network.GranularPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class FTBGranularClaimsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(GranularPayloads.ChunkPermissionsData.TYPE,
                (payload, context) -> GranularClientMenus.onDataReceived(payload));
    }
}
