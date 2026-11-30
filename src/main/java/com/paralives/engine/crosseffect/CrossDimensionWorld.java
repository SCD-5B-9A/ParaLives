package com.paralives.engine.crosseffect;

import com.paralives.engine.coop.PuzzleChannel;
import com.paralives.engine.events.GameEvent;
import com.paralives.engine.input.PlayerId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The cross-dimension objects of one game session: triggers (levers, valves, ...) in each
 * realm and the barriers they clear in the <em>other</em> realm.
 *
 * <p>When a king uses a trigger ({@link #interact}), its {@link CrossEffect} is applied here,
 * published on the event bus as {@link GameEvent.CrossEffectFired}, and sent to the partner's
 * laptop over the {@link PuzzleChannel} (a {@code FIRE} event on channel id {@value #CHANNEL_ID}).
 * Effects are idempotent and order-independent, so either laptop may fire them and both end
 * up with the same world; in split screen and single player nothing is sent at all.
 *
 * <p>Not thread-safe: use from the Swing event thread (the LAN channel is pumped there).
 */
public final class CrossDimensionWorld {
    /** PuzzleChannel id used for cross-effect events. */
    public static final String CHANNEL_ID = "cross-effects";
    static final String FIRE = "FIRE";

    /** How far ahead of a closed barrier the "path is blocked" hint appears. */
    public static final double BLOCKED_HINT_DISTANCE = 170.0;

    private final PuzzleChannel channel;
    private final Map<String, Trigger> triggers = new LinkedHashMap<>();
    private final Map<String, Barrier> barriers = new LinkedHashMap<>();
    private final Set<String> openBarriers = new LinkedHashSet<>();
    private final Set<String> firedEffects = new LinkedHashSet<>();
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private Consumer<GameEvent> eventSink = event -> { };

    public CrossDimensionWorld(PuzzleChannel channel, Collection<Trigger> triggerList, Collection<Barrier> barrierList) {
        this.channel = Objects.requireNonNull(channel, "channel");
        for (Barrier barrier : barrierList) {
            barriers.put(barrier.id(), barrier);
        }
        for (Trigger trigger : triggerList) {
            if (!barriers.containsKey(trigger.effect().barrierId())) {
                throw new IllegalArgumentException("Trigger " + trigger.id() + " clears an unknown barrier");
            }
            triggers.put(trigger.id(), trigger);
        }
        channel.subscribe(CHANNEL_ID, this::onChannelEvent);
    }

    // ---------------------------------------------------------------------
    // Queries
    // ---------------------------------------------------------------------

    public List<Trigger> triggersIn(PlayerId realm) {
        List<Trigger> result = new ArrayList<>();
        for (Trigger trigger : triggers.values()) {
            if (trigger.realm() == realm) {
                result.add(trigger);
            }
        }
        return result;
    }

    public List<Barrier> barriersIn(PlayerId realm) {
        List<Barrier> result = new ArrayList<>();
        for (Barrier barrier : barriers.values()) {
            if (barrier.realm() == realm) {
                result.add(barrier);
            }
        }
        return result;
    }

    public Barrier barrier(String barrierId) {
        return barriers.get(barrierId);
    }

    public Trigger trigger(String triggerId) {
        return triggers.get(triggerId);
    }

    public boolean isOpen(String barrierId) {
        return openBarriers.contains(barrierId);
    }

    /** True once the trigger's effect has fired (the lever stays down, the valve stays open). */
    public boolean isActivated(String triggerId) {
        Trigger trigger = triggers.get(triggerId);
        return trigger != null && firedEffects.contains(trigger.effect().id());
    }

    /** The trigger that opens {@code barrierId}, or null. */
    public Trigger triggerFor(String barrierId) {
        for (Trigger trigger : triggers.values()) {
            if (trigger.effect().barrierId().equals(barrierId)) {
                return trigger;
            }
        }
        return null;
    }

    /** An unused trigger in {@code realm} within reach of {@code playerCenterX}, or null. */
    public Trigger usableTriggerNear(PlayerId realm, double playerCenterX) {
        Trigger best = null;
        for (Trigger trigger : triggersIn(realm)) {
            if (!isActivated(trigger.id()) && trigger.inReach(playerCenterX)
                    && (best == null || Math.abs(trigger.worldX() - playerCenterX) < Math.abs(best.worldX() - playerCenterX))) {
                best = trigger;
            }
        }
        return best;
    }

    /**
     * A closed barrier in {@code realm} the king is standing just in front of (for the
     * "path is blocked" hint), or null. {@code playerX} is the sprite's left edge.
     */
    public Barrier closedBarrierAhead(PlayerId realm, double playerX, double playerWidth) {
        double right = playerX + playerWidth;
        for (Barrier barrier : barriersIn(realm)) {
            if (isOpen(barrier.id())) {
                continue;
            }
            boolean approachingFromLeft = right <= barrier.worldX() + 1
                    && barrier.worldX() - right <= BLOCKED_HINT_DISTANCE;
            boolean approachingFromRight = playerX >= barrier.endX() - 1
                    && playerX - barrier.endX() <= BLOCKED_HINT_DISTANCE;
            if (approachingFromLeft || approachingFromRight) {
                return barrier;
            }
        }
        return null;
    }

    /**
     * Movement rule: a king may not walk <em>into</em> a closed barrier. A king already
     * overlapping one (it closed around them, or a save put them there) can walk out freely.
     *
     * @param currentX    the sprite's current left edge
     * @param desiredX    where the sprite wants to go
     * @param playerWidth the sprite's footprint width
     * @return {@code desiredX}, pulled back to the barrier's edge if it would enter one
     */
    public double clampMovement(PlayerId realm, double currentX, double desiredX, double playerWidth) {
        double result = desiredX;
        for (Barrier barrier : barriersIn(realm)) {
            if (isOpen(barrier.id())) {
                continue;
            }
            boolean overlapsNow = currentX < barrier.endX() && currentX + playerWidth > barrier.worldX();
            if (overlapsNow) {
                continue;
            }
            if (result > currentX && currentX + playerWidth <= barrier.worldX()
                    && result + playerWidth > barrier.worldX()) {
                result = barrier.worldX() - playerWidth;
            } else if (result < currentX && currentX >= barrier.endX() && result < barrier.endX()) {
                result = barrier.endX();
            }
        }
        return result;
    }

    // ---------------------------------------------------------------------
    // Changes
    // ---------------------------------------------------------------------

    /**
     * {@code actor} uses trigger {@code triggerId}. Fires its effect in the other realm if the
     * actor is controlled on this machine, stands in the trigger's realm, and it has not fired.
     *
     * @return true if the effect fired now
     */
    public boolean interact(String triggerId, PlayerId actor) {
        Trigger trigger = triggers.get(triggerId);
        if (trigger == null || trigger.realm() != actor || !channel.isLocal(actor) || isActivated(triggerId)) {
            return false;
        }
        fire(trigger, false);
        channel.send(CHANNEL_ID, FIRE, trigger.effect().id());
        return true;
    }

    /** Called by effects: marks a barrier open (idempotent). */
    void openBarrier(String barrierId) {
        openBarriers.add(barrierId);
    }

    /** Ids of every effect fired so far (for saving). */
    public Set<String> firedEffects() {
        return Set.copyOf(firedEffects);
    }

    /**
     * Re-applies saved effects (for loading). Unknown ids are ignored; nothing is published or
     * sent, because this restores state rather than playing it.
     */
    public void restoreFiredEffects(Collection<String> effectIds) {
        boolean any = false;
        for (String effectId : effectIds) {
            Trigger trigger = triggerForEffect(effectId);
            if (trigger != null && !firedEffects.contains(effectId)) {
                trigger.effect().apply(this);
                firedEffects.add(effectId);
                any = true;
            }
        }
        if (any) {
            changed();
        }
    }

    /** Where {@link GameEvent.CrossEffectFired} events go (normally the session's GameEventBus). */
    public void setEventSink(Consumer<GameEvent> sink) {
        this.eventSink = sink == null ? event -> { } : sink;
    }

    /** Called after any change (an effect fired here or on the partner's laptop). */
    public void addChangeListener(Runnable listener) {
        changeListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    private void onChannelEvent(PlayerId from, String type, String payload) {
        if (!FIRE.equals(type)) {
            return;
        }
        Trigger trigger = triggerForEffect(payload);
        if (trigger != null && !firedEffects.contains(payload)) {
            fire(trigger, true);
        }
    }

    private void fire(Trigger trigger, boolean remote) {
        CrossEffect effect = trigger.effect();
        effect.apply(this);
        firedEffects.add(effect.id());
        changed();
        eventSink.accept(new GameEvent.CrossEffectFired(effect.id(), effect.name(), trigger.realm(),
                effect.targetRealm(), remote));
    }

    private Trigger triggerForEffect(String effectId) {
        for (Trigger trigger : triggers.values()) {
            if (trigger.effect().id().equals(effectId)) {
                return trigger;
            }
        }
        return null;
    }

    private void changed() {
        for (Runnable listener : changeListeners) {
            listener.run();
        }
    }
}
