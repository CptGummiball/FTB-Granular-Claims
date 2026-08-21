package dev.ftbgc.ftbgranularclaims.api;

import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Per-player override value. ALLOW/DENY short-circuit the whole resolution for that player;
 * DEFAULT removes the override.
 */
public enum OverrideValue implements StringRepresentable {
    DEFAULT("default"),
    ALLOW("allow"),
    DENY("deny");

    private final String name;

    OverrideValue(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    @Nullable
    public static OverrideValue byName(@Nullable String s) {
        if (s == null) {
            return null;
        }
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "default", "unset", "inherit" -> DEFAULT;
            case "allow", "true", "yes" -> ALLOW;
            case "deny", "false", "no" -> DENY;
            default -> null;
        };
    }
}
