package com.paralives.engine.events;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Observer pattern: a publish/subscribe hub for {@link GameEvent}s, one per game session.
 *
 * <p>Delivery is synchronous, on the thread that publishes (normally the Swing thread), in
 * subscription order. A subscriber that throws does not stop the others. Subscribing returns
 * a {@link Subscription}; close it to stop receiving events.
 */
public final class GameEventBus {
    /** Handle returned by subscribe; closing it unsubscribes. */
    @FunctionalInterface
    public interface Subscription extends AutoCloseable {
        @Override
        void close();
    }

    private record Listener<T extends GameEvent>(Class<T> type, Consumer<? super T> handler) {
        void deliver(GameEvent event) {
            if (type.isInstance(event)) {
                handler.accept(type.cast(event));
            }
        }
    }

    private final List<Listener<?>> listeners = new CopyOnWriteArrayList<>();

    /** Receives every event of {@code type} (or a subtype). */
    public <T extends GameEvent> Subscription subscribe(Class<T> type, Consumer<? super T> handler) {
        Listener<T> listener = new Listener<>(Objects.requireNonNull(type, "type"),
                Objects.requireNonNull(handler, "handler"));
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** Receives every event. */
    public Subscription subscribeAll(Consumer<? super GameEvent> handler) {
        return subscribe(GameEvent.class, handler);
    }

    /** Delivers {@code event} to every matching subscriber. */
    public void publish(GameEvent event) {
        Objects.requireNonNull(event, "event");
        for (Listener<?> listener : listeners) {
            try {
                listener.deliver(event);
            } catch (RuntimeException exception) {
                // One faulty subscriber must not break the game or the other subscribers.
                System.err.println("GameEventBus: subscriber failed on " + event + ": " + exception);
            }
        }
    }

    /** Number of active subscriptions (for tests and diagnostics). */
    public int subscriberCount() {
        return listeners.size();
    }

    /** Removes every subscriber, e.g. when a game session ends. */
    public void clear() {
        listeners.clear();
    }
}
