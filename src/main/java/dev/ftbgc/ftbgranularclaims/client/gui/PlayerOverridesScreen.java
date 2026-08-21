package dev.ftbgc.ftbgranularclaims.client.gui;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftblibrary.icon.FaceIcon;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.PanelScrollBar;
import dev.ftb.mods.ftblibrary.ui.ScreenWrapper;
import dev.ftb.mods.ftblibrary.ui.SimpleButton;
import dev.ftb.mods.ftblibrary.ui.SimpleTextButton;
import dev.ftb.mods.ftblibrary.ui.TextBox;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.WidgetType;
import dev.ftbgc.ftbgranularclaims.network.GranularPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Player override management for one chunk: list of players with overrides (click a row to edit
 * the per-permission ALLOW/DENY/DEFAULT values), a remove button per row, and a name field to add
 * players (resolved to a UUID server-side - names are never used as storage keys).
 */
public class PlayerOverridesScreen extends BaseScreen {
    private GranularPayloads.ChunkPermissionsData data;
    private Panel playerPanel;
    private PanelScrollBar scrollBar;
    private TextBox nameBox;
    private Button addButton;

    public PlayerOverridesScreen(GranularPayloads.ChunkPermissionsData data) {
        this.data = data;
    }

    public static void refreshIfOpen(GranularPayloads.ChunkPermissionsData data) {
        if (Minecraft.getInstance().screen instanceof ScreenWrapper wrapper
                && wrapper.getGui() instanceof PlayerOverridesScreen screen
                && screen.data.dimension().equals(data.dimension())
                && screen.data.chunkX() == data.chunkX()
                && screen.data.chunkZ() == data.chunkZ()) {
            screen.data = data;
            screen.refreshWidgets();
        }
    }

    @Override
    public boolean onInit() {
        setSize(240, 200);
        return true;
    }

    @Override
    public void addWidgets() {
        playerPanel = new PlayerListPanel(this);
        add(playerPanel);
        scrollBar = new PanelScrollBar(this, playerPanel);
        add(scrollBar);

        nameBox = new TextBox(this);
        add(nameBox);

        addButton = new SimpleButton(this, Component.translatable("ftbgranularclaims.gui.add_player"), Icons.ADD,
                (btn, mouseButton) -> submitAdd());
        add(addButton);
    }

    private void submitAdd() {
        String name = nameBox.getText().trim();
        if (!name.isEmpty()) {
            ClientPlayNetworking.send(new GranularPayloads.AddPlayerOverride(
                    data.dimension(), data.chunkX(), data.chunkZ(), name));
            nameBox.setText("");
        }
    }

    @Override
    public void alignWidgets() {
        playerPanel.setPosAndSize(6, 20, width - 24, height - 46);
        scrollBar.setPosAndSize(width - 14, 20, 8, height - 46);
        nameBox.setPosAndSize(6, height - 20, width - 46, 14);
        addButton.setPosAndSize(width - 24, height - 22, 18, 18);
        playerPanel.alignWidgets();
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawGui(graphics, x, y, w, h, WidgetType.NORMAL);
        theme.drawString(graphics, Component.translatable("ftbgranularclaims.gui.player_overrides"), x + 6, y + 6);
    }

    private class PlayerListPanel extends Panel {
        PlayerListPanel(Panel parent) {
            super(parent);
        }

        @Override
        public void addWidgets() {
            for (GranularPayloads.PlayerOverrideEntry entry : data.playerOverrides()) {
                add(new PlayerRowButton(this, entry));
                add(new RemoveRowButton(this, entry));
            }
        }

        @Override
        public void alignWidgets() {
            int y = 0;
            for (var widget : getWidgets()) {
                if (widget instanceof PlayerRowButton row) {
                    row.setPosAndSize(0, y, width - 20, 14);
                } else if (widget instanceof RemoveRowButton remove) {
                    remove.setPosAndSize(width - 18, y, 14, 14);
                    y += 16;
                }
            }
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawPanelBackground(graphics, x, y, w, h);
        }
    }

    private class PlayerRowButton extends SimpleTextButton {
        private final GranularPayloads.PlayerOverrideEntry entry;

        PlayerRowButton(Panel panel, GranularPayloads.PlayerOverrideEntry entry) {
            super(panel, Component.literal(entry.name()),
                    FaceIcon.getFace(new GameProfile(entry.uuid(), entry.name())));
            this.entry = entry;
        }

        @Override
        public void onClicked(dev.ftb.mods.ftblibrary.ui.input.MouseButton button) {
            playClickSound();
            PlayerOverrideEditScreen.open(data, entry);
        }
    }

    private class RemoveRowButton extends SimpleButton {
        RemoveRowButton(Panel panel, GranularPayloads.PlayerOverrideEntry entry) {
            super(panel, Component.translatable("ftbgranularclaims.gui.remove_player"), Icons.BIN,
                    (btn, mouseButton) -> ClientPlayNetworking.send(new GranularPayloads.RemovePlayerOverride(
                            data.dimension(), data.chunkX(), data.chunkZ(), entry.uuid())));
        }
    }
}
