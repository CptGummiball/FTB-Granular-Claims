package dev.ftbgc.ftbgranularclaims.api;

/**
 * GUI/registry grouping for permissions. Order defines display order in screens and dumps.
 */
public enum PermissionCategory {
    BLOCKS("blocks"),
    CONTAINERS("containers"),
    CONTROLS("controls"),
    MACHINES("machines"),
    FLUIDS("fluids"),
    ITEMS("items"),
    ENTITIES("entities"),
    MOBS("mobs"),
    ANIMALS("animals"),
    NPCS("npcs"),
    INTEGRATIONS("integrations");

    private final String id;

    PermissionCategory(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
