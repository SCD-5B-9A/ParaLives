package com.paralives.engine.network;

import java.io.Serial;
import java.io.Serializable;

/**
 * One tick of a player's input (held directions plus interact), serialisable for the host/client
 * prototype.
 */
public class PlayerInput implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private boolean up;
    private boolean down;
    private boolean left;
    private boolean right;
    private boolean interact;
    private long timestamp;

    /** Creates an input with nothing pressed, stamped with the current time. */
    public PlayerInput() {
        this.timestamp = System.currentTimeMillis();
    }

    /** True if move-up is pressed. */
    public boolean isUp() {
        return up;
    }

    /** Sets whether move-up is pressed. */
    public void setUp(boolean up) {
        this.up = up;
    }

    /** True if move-down is pressed. */
    public boolean isDown() {
        return down;
    }

    /** Sets whether move-down is pressed. */
    public void setDown(boolean down) {
        this.down = down;
    }

    /** True if move-left is pressed. */
    public boolean isLeft() {
        return left;
    }

    /** Sets whether move-left is pressed. */
    public void setLeft(boolean left) {
        this.left = left;
    }

    /** True if move-right is pressed. */
    public boolean isRight() {
        return right;
    }

    /** Sets whether move-right is pressed. */
    public void setRight(boolean right) {
        this.right = right;
    }

    /** True if interact is pressed. */
    public boolean isInteract() {
        return interact;
    }

    /** Sets whether interact is pressed. */
    public void setInteract(boolean interact) {
        this.interact = interact;
    }

    /** Creation time in milliseconds since the epoch. */
    public long getTimestamp() {
        return timestamp;
    }

    /** Overrides the creation time. */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
