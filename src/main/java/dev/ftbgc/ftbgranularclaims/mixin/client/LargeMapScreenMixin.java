package dev.ftbgc.ftbgranularclaims.mixin.client;

import dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen;
import dev.ftb.mods.ftbchunks.client.gui.RegionMapPanel;
import dev.ftb.mods.ftbchunks.client.map.MapDimension;
import dev.ftb.mods.ftblibrary.ui.ContextMenuItem;
import dev.ftbgc.ftbgranularclaims.client.gui.GranularClientMenus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

/**
 * Appends the "Granular Permissions" entries to the right-click context menu of the large map
 * (next to FTB's "Add waypoint") when the hovered chunk is claimed.
 */
@Mixin(value = LargeMapScreen.class, remap = false)
public abstract class LargeMapScreenMixin {
    @Shadow
    @Final
    private RegionMapPanel regionPanel;

    @Shadow
    @Final
    private MapDimension dimension;

    @ModifyArg(method = "mousePressed",
            at = @At(value = "INVOKE",
                    target = "Ldev/ftb/mods/ftbchunks/client/gui/LargeMapScreen;openContextMenu(Ljava/util/List;)Ldev/ftb/mods/ftblibrary/ui/ContextMenu;"))
    private List<ContextMenuItem> ftbgc$appendGranularItems(List<ContextMenuItem> items) {
        RegionMapPanelAccessor accessor = (RegionMapPanelAccessor) regionPanel;
        int chunkX = accessor.ftbgc$blockX() >> 4;
        int chunkZ = accessor.ftbgc$blockZ() >> 4;
        GranularClientMenus.appendMapContextItems(items, dimension, chunkX, chunkZ);
        return items;
    }
}
