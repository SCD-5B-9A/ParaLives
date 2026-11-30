package com.paralives.app.events;

import com.paralives.engine.events.GameEvent;
import com.paralives.engine.events.GameEventBus;
import com.paralives.engine.sound.SoundManager;
import com.paralives.engine.sound.SoundPaths;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Observer that plays sound effects for game events: a fanfare when a puzzle is solved, a door
 * when a guard or gate opens, and a chime for achievements. (Footsteps follow the kings'
 * movement and stay in the game screen.)
 */
public final class SoundEffects {
    private final Consumer<String> player;
    private final Set<String> openedDoors = new HashSet<>();

    /** Plays through Saim's {@link SoundManager}. */
    public SoundEffects() {
        this(path -> SoundManager.getInstance().playSFX(path));
    }

    /** @param player receives the sound path to play (injectable for tests) */
    public SoundEffects(Consumer<String> player) {
        this.player = Objects.requireNonNull(player, "player");
    }

    public List<GameEventBus.Subscription> subscribe(GameEventBus bus) {
        return List.of(
                bus.subscribe(GameEvent.PuzzleSolved.class, event -> player.accept(SoundPaths.SFX_PUZZLE_SOLVED)),
                bus.subscribe(GameEvent.DoorOpened.class, event -> {
                    if (openedDoors.add(event.checkpointId())) {
                        player.accept(SoundPaths.SFX_DOOR_OPEN);
                    }
                }),
                bus.subscribe(GameEvent.AchievementUnlocked.class,
                        event -> player.accept(SoundPaths.SFX_ACHIEVEMENT_UNLOCK)));
    }
}
