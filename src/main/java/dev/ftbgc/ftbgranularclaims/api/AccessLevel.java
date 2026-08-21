package dev.ftbgc.ftbgranularclaims.api;

import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Who is allowed to perform an action. Used for team defaults and chunk overrides.
 *
 * <p>{@link #DEFAULT} means "no opinion on this level": chunk override DEFAULT falls back to the
 * team default, team default DEFAULT falls back to the next more generic permission in the chain,
 * and if the whole chain is DEFAULT the decision is left to FTB Chunks' own protection.</p>
 */
public enum AccessLevel implements StringRepresentable {
    DEFAULT("default"),
    PUBLIC("public"),
    ALLIES("allies"),
    TEAM("team"),
    OWNER("owner"),
    NOBODY("nobody");

    private final String name;

    AccessLevel(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    @Nullable
    public static AccessLevel byName(@Nullable String s) {
        if (s == null) {
            return null;
        }
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "default", "inherit" -> DEFAULT;
            case "public", "everyone" -> PUBLIC;
            case "allies", "ally" -> ALLIES;
            case "team", "team_member", "member", "private" -> TEAM;
            case "owner" -> OWNER;
            case "nobody", "none", "no_one" -> NOBODY;
            default -> null;
        };
    }
}
