package dev.ftbgc.ftbgranularclaims.client.gui;

import dev.ftb.mods.ftbchunks.client.map.MapChunk;
import dev.ftb.mods.ftbchunks.client.map.MapDimension;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.math.XZ;
import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.ContextMenuItem;
import dev.ftbgc.ftbgranularclaims.network.GranularPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Client-side entry points into the granular permission GUIs. All screens are opened only after
 * the server has responded with authoritative data; the client never decides anything itself.
 */
public final class GranularClientMenus {
    private enum PendingView {
        PERMISSIONS,
        PLAYERS
    }

    @Nullable
    private static PendingView pendingView;

    private GranularClientMenus() {
    }

    /**
     * Called from the LargeMapScreen mixin: appends our entries to the map's right-click context
     * menu when the hovered chunk is claimed (according to the client's FTB map data).
     */
    public static void appendMapContextItems(List<ContextMenuItem> items, MapDimension dimension, int chunkX, int chunkZ) {
        if (!isChunkClaimedClientSide(dimension, chunkX, chunkZ)) {
            return;
        }
        ResourceLocation dim = dimension.dimension.location();
        items.add(new ContextMenuItem(Component.translatable("ftbgranularclaims.gui.granular_permissions"),
                Icons.SHIELD, btn -> request(dim, chunkX, chunkZ, PendingView.PERMISSIONS)));
        items.add(new ContextMenuItem(Component.translatable("ftbgranularclaims.gui.player_overrides"),
                Icons.FRIENDS, btn -> request(dim, chunkX, chunkZ, PendingView.PLAYERS)));
        items.add(new ContextMenuItem(Component.translatable("ftbgranularclaims.gui.reset_chunk"),
                Icons.BIN, btn -> ClientPlayNetworking.send(new GranularPayloads.ResetChunkPermissions(dim, chunkX, chunkZ)))
                .setYesNoText(Component.translatable("ftbgranularclaims.gui.reset_chunk.confirm")));
    }

    private static boolean isChunkClaimedClientSide(MapDimension dimension, int chunkX, int chunkZ) {
        try {
            MapChunk chunk = dimension.getRegion(XZ.regionFromChunk(chunkX, chunkZ))
                    .getDataBlocking().getChunk(new XZ(chunkX, chunkZ));
            return chunk != null && chunk.getTeam().isPresent();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Called from the ChunkScreen mixin button: opens the menu for the chunk the player stands in.
     */
    public static void openMenuForCurrentChunk(BaseScreen gui) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        ResourceLocation dim = player.level().dimension().location();
        int chunkX = player.chunkPosition().x;
        int chunkZ = player.chunkPosition().z;

        List<ContextMenuItem> items = new ArrayList<>();
        items.add(new ContextMenuItem(Component.translatable("ftbgranularclaims.gui.granular_permissions"),
                Icons.SHIELD, btn -> request(dim, chunkX, chunkZ, PendingView.PERMISSIONS)));
        items.add(new ContextMenuItem(Component.translatable("ftbgranularclaims.gui.player_overrides"),
                Icons.FRIENDS, btn -> request(dim, chunkX, chunkZ, PendingView.PLAYERS)));
        items.add(new ContextMenuItem(Component.translatable("ftbgranularclaims.gui.reset_chunk"),
                Icons.BIN, btn -> ClientPlayNetworking.send(new GranularPayloads.ResetChunkPermissions(dim, chunkX, chunkZ)))
                .setYesNoText(Component.translatable("ftbgranularclaims.gui.reset_chunk.confirm")));
        gui.openContextMenu(items);
    }

    private static void request(ResourceLocation dimension, int chunkX, int chunkZ, PendingView view) {
        pendingView = view;
        ClientPlayNetworking.send(new GranularPayloads.RequestChunkPermissions(dimension, chunkX, chunkZ));
    }

    /**
     * Server responded with authoritative chunk data: open the requested screen, or refresh an
     * already-open player override screen after a mutation round-trip.
     */
    public static void onDataReceived(GranularPayloads.ChunkPermissionsData data) {
        PendingView view = pendingView;
        pendingView = null;
        if (view == PendingView.PERMISSIONS) {
            ChunkPermissionsEditScreen.open(data);
        } else if (view == PendingView.PLAYERS) {
            new PlayerOverridesScreen(data).openGui();
        } else {
            PlayerOverridesScreen.refreshIfOpen(data);
        }
    }
}
