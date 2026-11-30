package com.paralives.engine.crosseffect;

import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.input.PlayerId;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Where the cross-dimension objects sit in the two realms. Positions are authored against
 * Realm 1's panorama (720p world pixels) and scaled per realm, like the guards, so each object
 * keeps its place in the journey. Every object lies between two guards and clear of the rifts.
 *
 * <p>The chain makes the kings take turns helping each other while walking:
 * <ol>
 *   <li>King 1's <b>lever</b> (after guard 1) reveals the hidden path blocking King 2 before guard 2.</li>
 *   <li>King 2's <b>valve</b> (after guard 2) drains the flood blocking King 1 before guard 3.</li>
 *   <li>King 1's <b>crank</b> (after guard 3) powers the lift King 2 needs to cross.</li>
 *   <li>King 2's <b>rune switch</b> (past that lift) opens the portcullis before King 1's last guard.</li>
 * </ol>
 */
public final class CrossEffectLayout {
    public static final String LEVER = "lever";
    public static final String VALVE = "valve";
    public static final String CRANK = "crank";
    public static final String RUNE_SWITCH = "rune-switch";

    public static final String HIDDEN_PATH = "hidden-path";
    public static final String FLOOD = "flood";
    public static final String LIFT_PIT = "lift-pit";
    public static final String PORTCULLIS = "portcullis";

    // Realm 1 coordinates (720p world pixels); Realm 2 positions are scaled from these.
    static final double LEVER_X = 1360;
    static final double HIDDEN_PATH_X = 1745;
    static final double VALVE_X = 2490;
    static final double FLOOD_X = 2830;
    static final double CRANK_X = 3600;
    static final double LIFT_PIT_X = 3880;
    static final double RUNE_SWITCH_X = 4560;
    static final double PORTCULLIS_X = 4560;
    static final double BARRIER_WIDTH = 140;

    private CrossEffectLayout() {
    }

    /**
     * Builds the standard world for a session.
     *
     * @param positionScale scale of each realm relative to Realm 1 (1.0 for Realm 1)
     */
    public static CrossDimensionWorld standard(PuzzleChannel channel, ToDoubleFunction<PlayerId> positionScale) {
        PlayerId one = PlayerId.PLAYER_A;
        PlayerId two = PlayerId.PLAYER_B;
        double s1 = positionScale.applyAsDouble(one);
        double s2 = positionScale.applyAsDouble(two);

        List<Barrier> barriers = List.of(
                new Barrier(HIDDEN_PATH, two, BarrierKind.HIDDEN_PATH, HIDDEN_PATH_X * s2, BARRIER_WIDTH * s2),
                new Barrier(FLOOD, one, BarrierKind.FLOOD, FLOOD_X * s1, BARRIER_WIDTH * s1),
                new Barrier(LIFT_PIT, two, BarrierKind.LIFT_PIT, LIFT_PIT_X * s2, BARRIER_WIDTH * s2),
                new Barrier(PORTCULLIS, one, BarrierKind.DOOR, PORTCULLIS_X * s1, 70 * s1));
        List<Trigger> triggers = List.of(
                new Trigger(LEVER, one, TriggerKind.LEVER, LEVER_X * s1,
                        new RevealPath("reveal-path", two, HIDDEN_PATH)),
                new Trigger(VALVE, two, TriggerKind.VALVE, VALVE_X * s2,
                        new DrainWater("drain-flood", one, FLOOD)),
                new Trigger(CRANK, one, TriggerKind.CRANK, CRANK_X * s1,
                        new PowerLift("power-lift", two, LIFT_PIT)),
                new Trigger(RUNE_SWITCH, two, TriggerKind.RUNE_SWITCH, RUNE_SWITCH_X * s2,
                        new OpenDoor("open-portcullis", one, PORTCULLIS)));
        return new CrossDimensionWorld(channel, triggers, barriers);
    }
}
