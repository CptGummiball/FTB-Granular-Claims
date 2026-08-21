package dev.ftbgc.ftbgranularclaims.api;

/**
 * Result of a granular permission resolution.
 * PASS means "no granular rule applies" - the caller falls back to FTB Chunks' built-in behaviour.
 */
public enum PermissionDecision {
    ALLOW,
    DENY,
    PASS;

    public boolean isFinal() {
        return this != PASS;
    }
}
