package com.paralives.engine.world;

import java.io.Serial;
import java.io.Serializable;

/**
 * A rectangular grid of {@link TileType}s, indexed by column (x) and row (y). This belongs to the
 * earlier tile-grid prototype, which the current game does not use.
 */
public class TileMap implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final int width;
    private final int height;
    private final TileType[][] tiles;

    /** Creates a grid of the given size filled with floor. */
    public TileMap(int width, int height) {
        this.width = width;
        this.height = height;
        tiles = new TileType[height][width];
        fill(TileType.FLOOR);
    }

    /** Sets every tile to {@code tileType}. */
    public void fill(TileType tileType) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                tiles[y][x] = tileType;
            }
        }
    }

    /** The tile at (x, y); anything outside the grid counts as a wall. */
    public TileType getTile(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return TileType.WALL;
        }
        return tiles[y][x];
    }

    /** Sets the tile at (x, y); out-of-range coordinates are ignored. */
    public void setTile(int x, int y, TileType tileType) {
        if (x >= 0 && y >= 0 && x < width && y < height) {
            tiles[y][x] = tileType;
        }
    }

    /** Number of columns. */
    public int getWidth() {
        return width;
    }

    /** Number of rows. */
    public int getHeight() {
        return height;
    }

    /** True if the tile at (x, y) blocks movement, i.e. wall or water (or outside the grid). */
    public boolean isSolid(int x, int y) {
        TileType tile = getTile(x, y);
        return tile == TileType.WALL || tile == TileType.WATER;
    }
}
