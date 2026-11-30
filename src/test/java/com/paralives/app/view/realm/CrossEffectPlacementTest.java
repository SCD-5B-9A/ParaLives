package com.paralives.app.view.realm;

import com.paralives.app.view.checkpoint.GuardCheckpoint;
import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.crosseffect.Barrier;
import com.paralives.engine.crosseffect.CrossDimensionWorld;
import com.paralives.engine.crosseffect.CrossEffectLayout;
import com.paralives.engine.crosseffect.Trigger;
import com.paralives.engine.input.PlayerId;
import com.paralives.engine.switching.RiftSwitch;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The levers, valves and blocked paths sit between guards, clear of rifts and the gate. */
class CrossEffectPlacementTest {
    private static final CrossDimensionWorld WORLD =
            CrossEffectLayout.standard(PuzzleChannel.splitScreen(), RealmCatalog::positionScaleFor);

    @Test
    void objectsStayClearOfGuardsRiftsAndTheGate() {
        for (PlayerId king : PlayerId.values()) {
            RealmCatalog.RealmDefinition realm = RealmCatalog.forPlayer(king);
            for (Trigger trigger : WORLD.triggersIn(king)) {
                assertClear(realm, king, trigger.id(), trigger.worldX(), trigger.worldX());
            }
            for (Barrier barrier : WORLD.barriersIn(king)) {
                assertClear(realm, king, barrier.id(), barrier.worldX(), barrier.endX());
            }
        }
    }

    @Test
    void eachKingReachesTheirTriggerBeforeTheirOwnNextBarrier() {
        // King 1: lever < flood < crank < portcullis.  King 2: path < valve < lift < rune switch.
        assertOrder(PlayerId.PLAYER_A, WORLD.trigger(CrossEffectLayout.LEVER).worldX(),
                WORLD.barrier(CrossEffectLayout.FLOOD).worldX());
        assertOrder(PlayerId.PLAYER_A, WORLD.barrier(CrossEffectLayout.FLOOD).endX(),
                WORLD.trigger(CrossEffectLayout.CRANK).worldX());
        assertOrder(PlayerId.PLAYER_A, WORLD.trigger(CrossEffectLayout.CRANK).worldX(),
                WORLD.barrier(CrossEffectLayout.PORTCULLIS).worldX());
        assertOrder(PlayerId.PLAYER_B, WORLD.barrier(CrossEffectLayout.HIDDEN_PATH).endX(),
                WORLD.trigger(CrossEffectLayout.VALVE).worldX());
        assertOrder(PlayerId.PLAYER_B, WORLD.trigger(CrossEffectLayout.VALVE).worldX(),
                WORLD.barrier(CrossEffectLayout.LIFT_PIT).worldX());
        assertOrder(PlayerId.PLAYER_B, WORLD.barrier(CrossEffectLayout.LIFT_PIT).endX(),
                WORLD.trigger(CrossEffectLayout.RUNE_SWITCH).worldX());
    }

    private static void assertOrder(PlayerId king, double earlier, double later) {
        assertTrue(earlier < later, king + ": expected " + earlier + " before " + later);
    }

    private static void assertClear(RealmCatalog.RealmDefinition realm, PlayerId king, String what,
                                    double from, double to) {
        for (int guard = 0; guard < 4; guard++) {
            double x = realm.guardX(guard);
            double radius = GuardCheckpoint.DEFAULT_PROXIMITY_AT_720P;
            assertTrue(to < x - radius || from > x + radius,
                    what + " in " + realm.title() + " overlaps guard " + (guard + 1) + "'s talk radius");
        }
        for (double rift : RealmCatalog.RIFTS.riftsFor(king, 0)) {
            assertTrue(to < rift - RiftSwitch.RIFT_RADIUS || from > rift + RiftSwitch.RIFT_RADIUS,
                    what + " in " + realm.title() + " overlaps the rift at " + rift);
        }
        assertTrue(to < realm.gateX(), what + " in " + realm.title() + " is past the gate");
    }
}
