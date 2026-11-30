package com.paralives.engine.world;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * A serialisable copy of the prototype world's state (player positions in pixels, tick, dimensions and
 * object states), sent from host to client. This belongs to the earlier tile-grid prototype, which the
 * current game does not use.
 */
public class GameSnapshot implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private int playerAX;
    private int playerAY;
    private int playerBX;
    private int playerBY;
    private long tick;
    private DimensionId activeDimension;
    private DimensionId playerADimension;
    private DimensionId playerBDimension;
    private List<GameObject> objects = new ArrayList<>();

    /** Creates an empty snapshot with default values, as needed for serialisation. */
    public GameSnapshot() {
    }

    /** Creates a snapshot with both players in the normal dimension. */
    public GameSnapshot(int playerAX, int playerAY, int playerBX, int playerBY, long tick) {
        this(playerAX, playerAY, playerBX, playerBY, tick, DimensionId.NORMAL);
    }

    /** Creates a snapshot with both players initially in {@code activeDimension}. */
    public GameSnapshot(int playerAX, int playerAY, int playerBX, int playerBY,
                        long tick, DimensionId activeDimension) {
        this.playerAX = playerAX;
        this.playerAY = playerAY;
        this.playerBX = playerBX;
        this.playerBY = playerBY;
        this.tick = tick;
        this.activeDimension = activeDimension;
        this.playerADimension = activeDimension;
        this.playerBDimension = activeDimension;
    }

    /** The object states (live list, not a copy). */
    public List<GameObject> getObjects() {
        return objects;
    }

    /** Replaces the object list; null becomes an empty list. */
    public void setObjects(List<GameObject> objects) {
        this.objects = objects == null ? new ArrayList<>() : objects;
    }

    /** Player A's x position in pixels. */
    public int getPlayerAX() {
        return playerAX;
    }

    /** Player A's y position in pixels. */
    public int getPlayerAY() {
        return playerAY;
    }

    /** Player B's x position in pixels. */
    public int getPlayerBX() {
        return playerBX;
    }

    /** Player B's y position in pixels. */
    public int getPlayerBY() {
        return playerBY;
    }

    /** The world tick this snapshot was taken at. */
    public long getTick() {
        return tick;
    }

    /** The dimension being shown; the normal dimension if unset. */
    public DimensionId getActiveDimension() {
        return activeDimension == null ? DimensionId.NORMAL : activeDimension;
    }

    /** Player A's dimension, falling back to the active dimension if unset. */
    public DimensionId getPlayerADimension() {
        return playerADimension == null
                ? getActiveDimension()
                : playerADimension;
    }

    /** Player B's dimension, falling back to the active dimension if unset. */
    public DimensionId getPlayerBDimension() {
        return playerBDimension == null
                ? getActiveDimension()
                : playerBDimension;
    }

    /** Sets the dimension each player is in. */
    public void setPlayerDimensions(DimensionId playerADimension,
                                    DimensionId playerBDimension) {
        this.playerADimension = playerADimension;
        this.playerBDimension = playerBDimension;
    }
}
