package com.paralives.engine.events;

import com.paralives.engine.input.PlayerId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameEventBusTest {
    @Test
    void subscribersReceiveOnlyTheTypesTheyAskedFor() {
        GameEventBus bus = new GameEventBus();
        List<GameEvent.PuzzleSolved> solved = new ArrayList<>();
        List<GameEvent> everything = new ArrayList<>();
        bus.subscribe(GameEvent.PuzzleSolved.class, solved::add);
        bus.subscribeAll(everything::add);

        bus.publish(new GameEvent.PuzzleStarted(1, PlayerId.PLAYER_A));
        bus.publish(new GameEvent.PuzzleSolved(1, PlayerId.PLAYER_A, 42_000, false));

        assertEquals(1, solved.size());
        assertEquals(42_000, solved.getFirst().solveTimeMs());
        assertEquals(2, everything.size());
    }

    @Test
    void closingASubscriptionStopsDelivery() {
        GameEventBus bus = new GameEventBus();
        List<GameEvent> received = new ArrayList<>();
        GameEventBus.Subscription subscription = bus.subscribeAll(received::add);

        bus.publish(new GameEvent.GamePaused(true));
        subscription.close();
        bus.publish(new GameEvent.GamePaused(false));

        assertEquals(1, received.size());
        assertEquals(0, bus.subscriberCount());
    }

    @Test
    void aFailingSubscriberDoesNotStopTheOthers() {
        GameEventBus bus = new GameEventBus();
        List<GameEvent> received = new ArrayList<>();
        bus.subscribeAll(event -> {
            throw new IllegalStateException("boom");
        });
        bus.subscribeAll(received::add);

        bus.publish(new GameEvent.TimerTick(1000));

        assertTrue(received.contains(new GameEvent.TimerTick(1000)));
    }
}
