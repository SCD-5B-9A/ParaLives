package com.paralives.engine.world;

/**
 * Kinds of tile on a {@link TileMap}; walls and water block movement. This belongs to the earlier
 * tile-grid prototype, which the current game does not use.
 */
public enum TileType {
    FLOOR,
    WALL,
    WATER,
    POWERED,
    VOID
}
