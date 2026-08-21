package dev.ftbgc.ftbgranularclaims.mixin.client;

import dev.ftb.mods.ftbchunks.client.gui.RegionMapPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = RegionMapPanel.class, remap = false)
public interface RegionMapPanelAccessor {
    @Accessor("blockX")
    int ftbgc$blockX();

    @Accessor("blockZ")
    int ftbgc$blockZ();
}
