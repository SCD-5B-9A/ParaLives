package com.paralives.engine.crosseffect;

import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrossEffectTest {
    private static final PlayerId A = PlayerId.PLAYER_A;
    private static final PlayerId B = PlayerId.PLAYER_B;
    private static final double PLAYER_WIDTH = 100;

    private static CrossDimensionWorld standardWorld() {
        return CrossEffectLayout.standard(PuzzleChannel.splitScreen(), king -> king == A ? 1.0 : 0.9);
    }

    @Test
    void leverInRealmOneOpensThePathInRealmTwo() {
        CrossDimensionWorld world = standardWorld();
        assertFalse(world.isOpen(CrossEffectLayout.HIDDEN_PATH));

        assertTrue(world.interact(CrossEffectLayout.LEVER, A));

        assertTrue(world.isOpen(CrossEffectLayout.HIDDEN_PATH), "the lever in dimension A opens the path in B");
        assertTrue(world.isActivated(CrossEffectLayout.LEVER));
        assertEquals(B, world.barrier(CrossEffectLayout.HIDDEN_PATH).realm());
        assertFalse(world.isOpen(CrossEffectLayout.FLOOD), "other barriers are untouched");
    }

    @Test
    void everyEffectClearsItsBarrierInTheOtherRealm() {
        CrossDimensionWorld world = standardWorld();
        assertTrue(world.interact(CrossEffectLayout.VALVE, B));
        assertTrue(world.isOpen(CrossEffectLayout.FLOOD), "the valve in Realm 2 drains Realm 1's flood");
        assertTrue(world.interact(CrossEffectLayout.CRANK, A));
        assertTrue(world.isOpen(CrossEffectLayout.LIFT_PIT), "the crank in Realm 1 powers Realm 2's lift");
        assertTrue(world.interact(CrossEffectLayout.RUNE_SWITCH, B));
        assertTrue(world.isOpen(CrossEffectLayout.PORTCULLIS), "the rune switch in Realm 2 opens Realm 1's door");

        for (Trigger trigger : world.triggersIn(A)) {
            assertEquals(B, trigger.effect().targetRealm());
        }
        for (Trigger trigger : world.triggersIn(B)) {
            assertEquals(A, trigger.effect().targetRealm());
        }
    }

    @Test
    void effectsAreIdempotent() {
        GameEventBus bus = new GameEventBus();
        List<GameEvent.CrossEffectFired> fired = new ArrayList<>();
        bus.subscribe(GameEvent.CrossEffectFired.class, fired::add);
        CrossDimensionWorld world = standardWorld();
        world.setEventSink(bus::publish);

        assertTrue(world.interact(CrossEffectLayout.LEVER, A));
        assertFalse(world.interact(CrossEffectLayout.LEVER, A), "a pulled lever stays pulled");
        world.trigger(CrossEffectLayout.LEVER).effect().apply(world);

        assertTrue(world.isOpen(CrossEffectLayout.HIDDEN_PATH));
        assertEquals(1, fired.size(), "the effect is announced once");
        assertEquals(new GameEvent.CrossEffectFired("reveal-path", "Reveal the hidden path", A, B, false),
                fired.getFirst());
        assertEquals(Set.of("reveal-path"), world.firedEffects());
    }

    @Test
    void onlyTheKingInTheTriggersRealmCanUseIt() {
        CrossDimensionWorld world = standardWorld();
        assertFalse(world.interact(CrossEffectLayout.LEVER, B), "King 2 cannot pull King 1's lever");
        assertFalse(world.interact("no-such-trigger", A));
        assertFalse(world.isOpen(CrossEffectLayout.HIDDEN_PATH));
    }

    @Test
    void aKingCannotUseATriggerOnThePartnersLaptop() {
        PuzzleChannel kingTwosLaptop = new PuzzleChannel() {
            @Override
            public boolean isLocal(PlayerId player) {
                return player == B;
            }

            @Override
            public void send(String puzzleId, String type, String payload) {
            }

            @Override
            public void subscribe(String puzzleId, Listener listener) {
            }
        };
        CrossDimensionWorld world = CrossEffectLayout.standard(kingTwosLaptop, king -> 1.0);
        assertFalse(world.interact(CrossEffectLayout.LEVER, A), "King 1 is not controlled on this laptop");
        assertTrue(world.interact(CrossEffectLayout.VALVE, B));
    }

    @Test
    void closedBarriersOnlyPreventEnteringThem() {
        Barrier wall = new Barrier("wall", A, BarrierKind.DOOR, 1000, 100);
        Trigger key = new Trigger("key", B, TriggerKind.RUNE_SWITCH, 50, new OpenDoor("open", A, "wall"));
        CrossDimensionWorld world = new CrossDimensionWorld(PuzzleChannel.splitScreen(), List.of(key), List.of(wall));

        // From the left: stopped at the barrier's edge.
        assertEquals(900, world.clampMovement(A, 880, 906, PLAYER_WIDTH), 1e-9);
        assertEquals(870, world.clampMovement(A, 864, 870, PLAYER_WIDTH), 1e-9, "free movement before it");
        // From the right: stopped at its far edge.
        assertEquals(1100, world.clampMovement(A, 1104, 1094, PLAYER_WIDTH), 1e-9);
        // Already inside (it closed around the king): may walk out either way.
        assertEquals(1060, world.clampMovement(A, 1050, 1060, PLAYER_WIDTH), 1e-9);
        assertEquals(1040, world.clampMovement(A, 1050, 1040, PLAYER_WIDTH), 1e-9);
        // Other realm: unaffected.
        assertEquals(1500, world.clampMovement(B, 880, 1500, PLAYER_WIDTH), 1e-9);

        world.interact("key", B);
        assertEquals(1500, world.clampMovement(A, 880, 1500, PLAYER_WIDTH), 1e-9, "open: walk straight through");
    }

    @Test
    void hintsPointAtTheNearestTriggerAndTheBlockedPath() {
        CrossDimensionWorld world = standardWorld();
        Trigger lever = world.trigger(CrossEffectLayout.LEVER);
        assertEquals(lever, world.usableTriggerNear(A, lever.worldX() + 40));
        assertNull(world.usableTriggerNear(A, lever.worldX() + Trigger.REACH + 1));
        assertNull(world.usableTriggerNear(B, lever.worldX()), "King 2 has no lever there");

        Barrier path = world.barrier(CrossEffectLayout.HIDDEN_PATH);
        assertNotNull(world.closedBarrierAhead(B, path.worldX() - PLAYER_WIDTH - 50, PLAYER_WIDTH));
        assertEquals(lever, world.triggerFor(path.id()));

        world.interact(CrossEffectLayout.LEVER, A);
        assertNull(world.usableTriggerNear(A, lever.worldX()), "used triggers offer no hint");
        assertNull(world.closedBarrierAhead(B, path.worldX() - PLAYER_WIDTH - 50, PLAYER_WIDTH));
    }

    @Test
    void savedEffectsCanBeRestoredWithoutAnnouncingThem() {
        CrossDimensionWorld played = standardWorld();
        played.interact(CrossEffectLayout.LEVER, A);
        played.interact(CrossEffectLayout.VALVE, B);

        List<GameEvent> events = new ArrayList<>();
        CrossDimensionWorld loaded = standardWorld();
        loaded.setEventSink(events::add);
        loaded.restoreFiredEffects(played.firedEffects());
        loaded.restoreFiredEffects(List.of("unknown-effect"));

        assertTrue(loaded.isOpen(CrossEffectLayout.HIDDEN_PATH));
        assertTrue(loaded.isOpen(CrossEffectLayout.FLOOD));
        assertTrue(loaded.isActivated(CrossEffectLayout.VALVE));
        assertFalse(loaded.isOpen(CrossEffectLayout.LIFT_PIT));
        assertTrue(events.isEmpty());
    }

    @Test
    void singlePlayerPullsTheLeverAsOneKingAndWalksThroughAsTheOther() {
        CrossDimensionWorld world = standardWorld(); // SOLO uses the split-screen channel: both kings local
        Barrier path = world.barrier(CrossEffectLayout.HIDDEN_PATH);
        double beforePath = path.worldX() - PLAYER_WIDTH - 2;

        assertEquals(path.worldX() - PLAYER_WIDTH,
                world.clampMovement(B, beforePath, path.endX() + 50, PLAYER_WIDTH), 1e-9, "King 2 is blocked");
        assertTrue(world.interact(CrossEffectLayout.LEVER, A), "switch to King 1 and pull the lever");
        assertEquals(path.endX() + 50, world.clampMovement(B, beforePath, path.endX() + 50, PLAYER_WIDTH), 1e-9,
                "switch back: King 2 walks through");
    }

    @Test
    void effectsMustTargetTheOtherRealmAndAMatchingBarrier() {
        assertThrows(IllegalArgumentException.class,
                () -> new Trigger("t", A, TriggerKind.LEVER, 0, new OpenDoor("e", A, "x")));
        Barrier flood = new Barrier("flood", A, BarrierKind.FLOOD, 0, 10);
        Trigger wrongKind = new Trigger("t", B, TriggerKind.LEVER, 0, new OpenDoor("e", A, "flood"));
        CrossDimensionWorld world = new CrossDimensionWorld(PuzzleChannel.splitScreen(), List.of(wrongKind), List.of(flood));
        assertThrows(IllegalStateException.class, () -> world.interact("t", B), "a door effect can't drain water");
    }
}
