package dev.ftbgc.ftbgranularclaims.api;

import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftbteams.api.property.EnumProperty;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A single granular claim permission (e.g. {@code use_waystone} or {@code attack_easy_npc}).
 *
 * <p>Permissions form a specificity hierarchy via {@link #parent()}; the resolver walks the chain
 * from most specific to most generic and the first non-DEFAULT rule wins and terminates.</p>
 *
 * <p>Each permission owns one FTB Teams {@link EnumProperty} (namespace
 * {@code ftb_granular_claims}) which stores the team default and automatically shows up in the
 * FTB Teams settings GUI.</p>
 */
public final class ClaimPermission {
    private final String id;
    private final PermissionCategory category;
    @Nullable
    private final ClaimPermission parent;
    private final List<ClaimPermission> chain;
    private final EnumProperty teamProperty;

    public ClaimPermission(String id, PermissionCategory category, @Nullable ClaimPermission parent) {
        this.id = id;
        this.category = category;
        this.parent = parent;

        List<ClaimPermission> c = new ArrayList<>();
        for (ClaimPermission p = this; p != null; p = p.parent) {
            c.add(p);
        }
        this.chain = Collections.unmodifiableList(c);

        NameMap<AccessLevel> nameMap = NameMap.of(AccessLevel.DEFAULT, AccessLevel.values())
                .id(AccessLevel::getSerializedName)
                .name(level -> Component.translatable("ftbgranularclaims.access." + level.getSerializedName()))
                .create();
        this.teamProperty = new EnumProperty(FTBGranularClaims.rl(id), nameMap);
    }

    public String id() {
        return id;
    }

    public PermissionCategory category() {
        return category;
    }

    @Nullable
    public ClaimPermission parent() {
        return parent;
    }

    /**
     * This permission followed by all its ancestors, most specific first.
     */
    public List<ClaimPermission> chain() {
        return chain;
    }

    /**
     * The FTB Teams property backing the team default for this permission.
     */
    public EnumProperty teamProperty() {
        return teamProperty;
    }

    public Component displayName() {
        return Component.translatable("ftbgranularclaims.permission." + id);
    }

    @Override
    public String toString() {
        return id;
    }
}
