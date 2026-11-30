package com.paralives.engine.save;

import com.paralives.db.model.SaveSlot;
import com.paralives.db.service.SaveService;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The three save slots of a player, backed by Saim's {@link SaveService}. Methods block on
 * the database; call them off the Swing thread.
 */
public final class SaveGames {
    public static final int SLOT_COUNT = 3;
    private static final DateTimeFormatter SAVED_AT = DateTimeFormatter.ofPattern("d MMM HH:mm");

    /**
     * What a slot holds.
     *
     * @param slot     1-3
     * @param snapshot the save, or null if the slot is empty or damaged
     * @param problem  why a non-empty slot can't be loaded (null if it can)
     */
    public record SlotInfo(int slot, SaveSnapshot snapshot, String problem) {
        public boolean isEmpty() {
            return snapshot == null && problem == null;
        }

        public boolean isLoadable() {
            return snapshot != null;
        }

        /** Short description for the save-slot screen. */
        public String summary() {
            if (isEmpty()) {
                return "Empty";
            }
            if (snapshot == null) {
                // Keep it short for players: "The save is damaged: <parser detail>" -> "The save is damaged".
                int detail = problem.indexOf(':');
                return "Can't be loaded.\n" + (detail > 0 ? problem.substring(0, detail) : problem);
            }
            String mode = snapshot.isSolo()
                    ? "Single player (" + (snapshot.switchStrategy() == null ? "Instant" : snapshot.switchStrategy()) + ")"
                    : "Split screen";
            return snapshot.puzzlesSolved() + "/" + SaveSnapshot.TOTAL_PUZZLES + " puzzles  •  "
                    + formatPlayTime(snapshot.playTimeMs()) + " played\n"
                    + mode + "\nSaved " + SAVED_AT.format(snapshot.savedAt());
        }
    }

    private final SaveService service;

    public SaveGames() {
        this(new SaveService());
    }

    public SaveGames(SaveService service) {
        this.service = Objects.requireNonNull(service, "service");
    }

    /** All three slots, in order; empty slots included. */
    public List<SlotInfo> listSlots(long playerId) {
        SlotInfo[] slots = new SlotInfo[SLOT_COUNT];
        for (SaveSlot saved : service.listSlots(playerId)) {
            int number = saved.getSlotNumber();
            if (number >= 1 && number <= SLOT_COUNT) {
                slots[number - 1] = toInfo(number, saved.getGameStateJson());
            }
        }
        List<SlotInfo> result = new ArrayList<>();
        for (int i = 0; i < SLOT_COUNT; i++) {
            result.add(slots[i] != null ? slots[i] : new SlotInfo(i + 1, null, null));
        }
        return result;
    }

    /** Writes a save into a slot (replacing what was there). */
    public void save(long playerId, int slot, SaveSnapshot snapshot) {
        checkSlot(slot);
        service.save(playerId, slot, snapshot.toJson(), snapshot.puzzlesSolved());
    }

    /** Reads a slot; empty if there is no save or it can't be loaded. */
    public Optional<SaveSnapshot> load(long playerId, int slot) {
        checkSlot(slot);
        return service.load(playerId, slot).map(saved -> toInfo(slot, saved.getGameStateJson()).snapshot());
    }

    public void delete(long playerId, int slot) {
        checkSlot(slot);
        service.deleteSlot(playerId, slot);
    }

    private static SlotInfo toInfo(int slot, String json) {
        try {
            return new SlotInfo(slot, SaveSnapshot.fromJson(json), null);
        } catch (SaveFormatException exception) {
            return new SlotInfo(slot, null, exception.getMessage());
        }
    }

    private static void checkSlot(int slot) {
        if (slot < 1 || slot > SLOT_COUNT) {
            throw new IllegalArgumentException("Slot must be 1-" + SLOT_COUNT);
        }
    }

    /** 754_000 ms -> "12:34"; an hour or more -> "1:02:03". */
    public static String formatPlayTime(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds / 60) % 60;
        long secs = seconds % 60;
        return hours > 0 ? String.format("%d:%02d:%02d", hours, minutes, secs)
                : String.format("%d:%02d", minutes, secs);
    }
}
