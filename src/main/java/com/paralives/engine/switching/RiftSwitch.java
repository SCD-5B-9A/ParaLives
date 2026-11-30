package com.paralives.engine.switching;

import com.paralives.engine.input.PlayerId;

import java.util.Objects;
import java.util.Optional;

/**
 * Location-locked switching: the kings can only trade places while the active king stands at
 * one of the glowing rifts in their realm.
 */
public final class RiftSwitch implements SwitchStrategy {
    /** How close (720p world pixels) the king must be to a rift's centre. */
    public static final double RIFT_RADIUS = 90.0;

    /** Supplies rift positions for a king's realm and scene. */
    @FunctionalInterface
    public interface RiftMap {
        /**
         * World X positions of the rifts for {@code king}'s realm in the given scene; may be null if
         * there are none.
         */
        double[] riftsFor(PlayerId king, int sceneIndex);
    }

    private final RiftMap rifts;

    /** Creates the rule from a supplier of rift positions. */
    public RiftSwitch(RiftMap rifts) {
        this.rifts = Objects.requireNonNull(rifts, "rifts");
    }

    @Override
    public String name() {
        return "Rift";
    }

    @Override
    public String description() {
        return "Switch only while standing at a glowing rift.";
    }

    /** Rift positions for a king and scene as a defensive copy; empty if the map has none. */
    public double[] riftsFor(PlayerId king, int sceneIndex) {
        double[] positions = rifts.riftsFor(king, sceneIndex);
        return positions == null ? new double[0] : positions.clone();
    }

    /** True when {@code worldX} (the king's centre) is within reach of a rift. */
    public boolean atRift(PlayerId king, int sceneIndex, double worldX) {
        for (double rift : riftsFor(king, sceneIndex)) {
            if (Math.abs(worldX - rift) <= RIFT_RADIUS) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Optional<String> blockedReason(SwitchContext context) {
        return atRift(context.activeKing(), context.sceneIndex(), context.worldX())
                ? Optional.empty()
                : Optional.of("Find a glowing rift to switch");
    }

    @Override
    public String status(SwitchContext context) {
        return blockedReason(context).orElse("At a rift: Q to switch king");
    }
}
