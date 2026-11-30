package com.paralives.engine.save;

import com.paralives.engine.events.PuzzleNumbers;
import com.paralives.engine.input.PlayerId;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Everything needed to continue a game later: the plan's {@code toSnapshot()} /
 * {@code fromSnapshot()} for the save system. Stored as JSON in {@code save_slots}.
 *
 * <p>Saved: the mode (split screen or single player and its switch rule), each realm's scene,
 * king position and opened guards, the pause-aware play time, and in single player the king
 * being controlled. Not saved: progress inside an unfinished puzzle, which starts fresh when
 * the game is continued.
 *
 * @param version        save format version ({@link #CURRENT_VERSION})
 * @param mode           {@link #MODE_LOCAL} (split screen) or {@link #MODE_SOLO} (single player)
 * @param switchStrategy single player's switch rule (Instant, Cooldown, Rift); null otherwise
 * @param activeKing     single player's controlled king; null otherwise
 * @param playTimeMs     active play time so far, excluding pauses
 * @param savedAt        when the save was made (local time)
 * @param realms         one entry per realm
 */
public record SaveSnapshot(int version, String mode, String switchStrategy, PlayerId activeKing,
                           long playTimeMs, LocalDateTime savedAt, List<RealmSnapshot> realms,
                           List<String> crossEffects) {
    /** Bump when the format changes in a way older builds can't read. */
    public static final int CURRENT_VERSION = 1;
    public static final String MODE_LOCAL = "LOCAL";
    public static final String MODE_SOLO = "SOLO";
    /** Puzzles in a full game: the four realm puzzles and the Paradox Engine. */
    public static final int TOTAL_PUZZLES = 5;

    public SaveSnapshot {
        if (!MODE_LOCAL.equals(mode) && !MODE_SOLO.equals(mode)) {
            throw new IllegalArgumentException("mode must be LOCAL or SOLO");
        }
        Objects.requireNonNull(savedAt, "savedAt");
        playTimeMs = Math.max(0, playTimeMs);
        realms = realms == null ? List.of() : List.copyOf(realms);
        crossEffects = crossEffects == null ? List.of() : List.copyOf(crossEffects);
    }

    /** A save without any cross-dimension effects (levers, valves) used yet. */
    public SaveSnapshot(int version, String mode, String switchStrategy, PlayerId activeKing,
                        long playTimeMs, LocalDateTime savedAt, List<RealmSnapshot> realms) {
        this(version, mode, switchStrategy, activeKing, playTimeMs, savedAt, realms, List.of());
    }

    /** Distinct design-document puzzles (1-5) solved in any realm. */
    public int puzzlesSolved() {
        TreeSet<Integer> puzzles = new TreeSet<>();
        for (RealmSnapshot realm : realms) {
            for (String id : realm.solvedCheckpoints()) {
                int number = PuzzleNumbers.of(id);
                if (number > 0) {
                    puzzles.add(number);
                }
            }
        }
        return puzzles.size();
    }

    /** The realm of {@code king}, or null if the save has none. */
    public RealmSnapshot realmOf(PlayerId king) {
        for (RealmSnapshot realm : realms) {
            if (realm.king() == king) {
                return realm;
            }
        }
        return null;
    }

    public boolean isSolo() {
        return MODE_SOLO.equals(mode);
    }

    /** Serializes this save as JSON. */
    public String toJson() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", version);
        root.put("mode", mode);
        root.put("switchStrategy", switchStrategy);
        root.put("activeKing", activeKing == null ? null : activeKing.name());
        root.put("playTimeMs", playTimeMs);
        root.put("savedAt", savedAt.withNano(0).toString());
        List<Object> realmList = new ArrayList<>();
        for (RealmSnapshot realm : realms) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("king", realm.king().name());
            entry.put("scene", realm.sceneIndex());
            entry.put("worldX", realm.worldX());
            entry.put("solved", realm.solvedCheckpoints());
            realmList.add(entry);
        }
        root.put("realms", realmList);
        root.put("crossEffects", new ArrayList<Object>(crossEffects));
        return MiniJson.write(root);
    }

    /**
     * Reads a save.
     *
     * @throws SaveFormatException if the data is damaged or from a format version this build
     *                             can't read
     */
    public static SaveSnapshot fromJson(String json) {
        Object parsed = MiniJson.parse(json);
        if (!(parsed instanceof Map<?, ?> root)) {
            throw new SaveFormatException("The save is damaged: not a JSON object");
        }
        int version = (int) number(root, "version");
        if (version != CURRENT_VERSION) {
            throw new SaveFormatException(version > CURRENT_VERSION
                    ? "This save was made by a newer version of the game"
                    : "This save is from an older version of the game and can't be loaded");
        }
        try {
            String mode = text(root, "mode", true);
            String strategy = text(root, "switchStrategy", false);
            String king = text(root, "activeKing", false);
            long playTime = (long) number(root, "playTimeMs");
            LocalDateTime savedAt = LocalDateTime.parse(text(root, "savedAt", true));
            if (!(root.get("realms") instanceof List<?> realmList) || realmList.isEmpty()) {
                throw new SaveFormatException("The save is damaged: no realms");
            }
            List<RealmSnapshot> realms = new ArrayList<>();
            for (Object item : realmList) {
                if (!(item instanceof Map<?, ?> realm)) {
                    throw new SaveFormatException("The save is damaged: a realm entry is malformed");
                }
                List<String> solved = new ArrayList<>();
                if (realm.get("solved") instanceof List<?> ids) {
                    for (Object id : ids) {
                        if (!(id instanceof String string)) {
                            throw new SaveFormatException("The save is damaged: a checkpoint id is malformed");
                        }
                        solved.add(string);
                    }
                }
                realms.add(new RealmSnapshot(PlayerId.valueOf(text(realm, "king", true)),
                        (int) number(realm, "scene"), number(realm, "worldX"), solved));
            }
            // Optional (added later): saves without it simply have no effects fired.
            List<String> effects = new ArrayList<>();
            if (root.get("crossEffects") instanceof List<?> effectList) {
                for (Object effect : effectList) {
                    if (effect instanceof String id) {
                        effects.add(id);
                    }
                }
            }
            return new SaveSnapshot(version, mode, strategy,
                    king == null ? null : PlayerId.valueOf(king), playTime, savedAt, realms, effects);
        } catch (SaveFormatException exception) {
            throw exception;
        } catch (DateTimeParseException | IllegalArgumentException exception) {
            throw new SaveFormatException("The save is damaged: " + exception.getMessage());
        }
    }

    private static double number(Map<?, ?> map, String key) {
        if (!(map.get(key) instanceof Double value) || !Double.isFinite(value)) {
            throw new SaveFormatException("The save is damaged: '" + key + "' is missing");
        }
        return value;
    }

    private static String text(Map<?, ?> map, String key, boolean required) {
        Object value = map.get(key);
        if (value == null && !required) {
            return null;
        }
        if (!(value instanceof String string)) {
            throw new SaveFormatException("The save is damaged: '" + key + "' is missing");
        }
        return string;
    }
}
