package com.paralives.engine.world;

import java.io.Serial;
import java.io.Serializable;

/**
 * An interactable object (key, door, lever, valve or box) at a tile position in one dimension, with
 * its active and collected state. This belongs to the earlier tile-grid prototype, which the current
 * game does not use.
 */
public class GameObject implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final GameObjectType type;
    private final int tileX;
    private final int tileY;
    private final DimensionId dimensionId;
    private boolean active;
    private boolean collected;

    /** Creates an inactive, uncollected object at the given tile in the given dimension. */
    public GameObject(GameObjectType type, int tileX, int tileY,
                      DimensionId dimensionId) {
        this.type = type;
        this.tileX = tileX;
        this.tileY = tileY;
        this.dimensionId = dimensionId;
    }

    /** What kind of object this is. */
    public GameObjectType getType() {
        return type;
    }

    /** Tile column. */
    public int getTileX() {
        return tileX;
    }

    /** Tile row. */
    public int getTileY() {
        return tileY;
    }

    /** The dimension the object lives in. */
    public DimensionId getDimensionId() {
        return dimensionId;
    }

    /** Whether the object is switched on (a lever or valve flipped, a door still closed). */
    public boolean isActive() {
        return active;
    }

    /** Sets whether the object is switched on. */
    public void setActive(boolean active) {
        this.active = active;
    }

    /** Whether the object (a key) has been picked up. */
    public boolean isCollected() {
        return collected;
    }

    /** Sets whether the object has been picked up. */
    public void setCollected(boolean collected) {
        this.collected = collected;
    }

    /** True if the object blocks movement: boxes always, doors while active (closed). */
    public boolean isSolid() {
        return type == GameObjectType.DOOR && active
                || type == GameObjectType.BOX;
    }
}
