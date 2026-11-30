package com.paralives.engine.switching;

import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwitchStrategyTest {
    private static final RiftSwitch.RiftMap RIFTS = (king, scene) ->
            scene == 0 ? new double[]{400, 1650} : new double[]{300};

    @Test
    void instantSwitchIsAlwaysAllowed() {
        DimensionSwitcher switcher = new DimensionSwitcher(new InstantSwitch(), null);
        assertTrue(switcher.trySwitch(0, 123, 0).switched());
        assertEquals(PlayerId.PLAYER_B, switcher.activeKing());
        assertTrue(switcher.trySwitch(1, 9999, 1).switched());
        assertEquals(PlayerId.PLAYER_A, switcher.activeKing());
    }

    @Test
    void costlySwitchWaitsForTheCooldownToExpire() {
        DimensionSwitcher switcher = new DimensionSwitcher(new CostlySwitch(6_000), null);
        assertTrue(switcher.trySwitch(10_000, 0, 0).switched(), "first switch is free");

        DimensionSwitcher.Result tooSoon = switcher.trySwitch(13_500, 0, 0);
        assertFalse(tooSoon.switched());
        assertEquals("Spell recharging: 3 s", tooSoon.message());
        assertEquals(PlayerId.PLAYER_B, switcher.activeKing(), "a refused switch changes nothing");

        assertFalse(switcher.trySwitch(15_999, 0, 0).switched(), "still 1 ms to go");
        assertTrue(switcher.trySwitch(16_000, 0, 0).switched(), "cooldown expired");
    }

    @Test
    void riftSwitchOnlyWorksNearARiftInTheCurrentScene() {
        DimensionSwitcher switcher = new DimensionSwitcher(new RiftSwitch(RIFTS), null);
        assertFalse(switcher.trySwitch(0, 1000, 0).switched(), "between rifts");
        assertEquals("Find a glowing rift to switch", switcher.trySwitch(0, 1000, 0).message());
        assertTrue(switcher.trySwitch(0, 1650 + RiftSwitch.RIFT_RADIUS, 0).switched(), "edge of a rift");
        assertFalse(switcher.trySwitch(0, 400, 1).switched(), "scene 0 rift positions don't apply in the chamber");
        assertTrue(switcher.trySwitch(0, 320, 1).switched());
    }

    @Test
    void everySwitchIsPublishedOnTheEventBus() {
        GameEventBus bus = new GameEventBus();
        List<GameEvent.DimensionSwitched> events = new ArrayList<>();
        bus.subscribe(GameEvent.DimensionSwitched.class, events::add);
        DimensionSwitcher switcher = new DimensionSwitcher(new CostlySwitch(5_000), bus);

        switcher.trySwitch(0, 0, 0);
        switcher.trySwitch(1_000, 0, 0); // refused: no event

        assertEquals(List.of(new GameEvent.DimensionSwitched(PlayerId.PLAYER_A, PlayerId.PLAYER_B, "Cooldown")), events);
    }

    @Test
    void strategiesAreCreatedByName() {
        assertEquals("Rift", SwitchStrategies.create("rift", RIFTS).name());
        assertEquals("Cooldown", SwitchStrategies.create("Cooldown", RIFTS).name());
        assertEquals("Instant", SwitchStrategies.create("unknown", RIFTS).name());
        assertEquals(3, SwitchStrategies.options(RIFTS).size());
    }

    @Test
    void aSavedGameCanPutControlOnEitherKingWithoutSwitching() {
        GameEventBus bus = new GameEventBus();
        List<GameEvent> events = new ArrayList<>();
        bus.subscribeAll(events::add);
        DimensionSwitcher switcher = new DimensionSwitcher(new CostlySwitch(6_000), bus);

        switcher.restoreActiveKing(PlayerId.PLAYER_B);

        assertEquals(PlayerId.PLAYER_B, switcher.activeKing());
        assertTrue(events.isEmpty(), "restoring is not a switch");
        assertTrue(switcher.trySwitch(0, 0, 0).switched(), "and it doesn't start a cooldown");
    }
}
