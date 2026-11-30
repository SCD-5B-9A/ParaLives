package com.paralives.engine.finale;

import com.paralives.engine.input.PlayerId;

import java.util.EnumMap;
import java.util.Map;

/**
 * Phase 3 of the Paradox Engine, "The Alien Commander". A number sequence appears for both
 * kings; each works out the next number and submits it on their own. The shield only takes a
 * hit when <em>both</em> answers are right and the second arrives within
 * {@value #SYNC_WINDOW_MS} ms of the first. {@value #HITS_TO_WIN} synchronized hits collapse
 * the shield.
 *
 * <p><b>Difficulty</b> rises with progress: the pattern kind depends on how many hits the kings
 * have landed (arithmetic, then geometric, then squares, then alternating operations), and
 * every round shows a fresh variant.
 *
 * <p><b>Time limit:</b> the whole fight must be won within {@value #TIME_LIMIT_MS} ms (5
 * minutes). If time runs out the shield regenerates: hits go back to zero, a fresh set of
 * sequences begins and the clock restarts. Phases 1 and 2 are never lost.
 *
 * <p><b>Fairness rule:</b> a wrong answer or a missed window never undoes earlier hits. The
 * shield simply holds, the kings are told what went wrong (and the answer), and a new
 * sequence appears.
 *
 * <p>Pure logic: time is passed in, so tests control the clock.
 */
public final class CommanderBattle {
    /** How long the second king has to answer after the first, in milliseconds. */
    public static final long SYNC_WINDOW_MS = 5000;
    /** Synchronized hits needed to collapse the shield. */
    public static final int HITS_TO_WIN = 10;
    /** Time allowed to win the fight before the shield regenerates, in milliseconds. */
    public static final long TIME_LIMIT_MS = 5 * 60 * 1000;

    /** A sequence and its next number. */
    public record Sequence(String shown, int answer, Kind kind) {
    }

    /** Pattern families, in the order the fight introduces them. */
    public enum Kind {
        ARITHMETIC, GEOMETRIC, SQUARES, ALTERNATING
    }

    /** What happened in the last finished round. */
    public enum Outcome {
        NONE, HIT, WRONG, LATE, TIMEOUT
    }

    private int sequenceIndex;
    private int hits;
    private int regenerations;
    private final Map<PlayerId, Integer> answers = new EnumMap<>(PlayerId.class);
    private long firstAnswerAtMs = -1;
    private long fightStartedAtMs = -1;
    private Outcome lastOutcome = Outcome.NONE;
    private String lastDetail = "";

    /** The pattern kind used after {@code hits} hits. */
    public static Kind kindFor(int hits) {
        if (hits < 3) {
            return Kind.ARITHMETIC;
        }
        if (hits < 6) {
            return Kind.GEOMETRIC;
        }
        if (hits < 8) {
            return Kind.SQUARES;
        }
        return Kind.ALTERNATING;
    }

    /**
     * Builds a sequence of {@code kind}; {@code variant} picks the numbers, so every round can
     * show a different one. Deterministic, so both laptops show the same sequence.
     */
    public static Sequence generate(Kind kind, int variant) {
        int v = Math.floorMod(variant, 1000);
        return switch (kind) {
            case ARITHMETIC -> {
                int start = 2 + (v * 3) % 9;
                int step = 2 + v % 6;
                yield of(kind, start, start + step, start + 2 * step, start + 3 * step, start + 4 * step);
            }
            case GEOMETRIC -> {
                int start = 1 + v % 4;
                int ratio = 2 + v % 2;
                yield of(kind, start, start * ratio, start * ratio * ratio, start * ratio * ratio * ratio,
                        start * ratio * ratio * ratio * ratio);
            }
            case SQUARES -> {
                int n = 1 + v % 6;
                yield of(kind, n * n, (n + 1) * (n + 1), (n + 2) * (n + 2), (n + 3) * (n + 3), (n + 4) * (n + 4));
            }
            case ALTERNATING -> {
                // +add, x2, +add, x2, ...
                int add = 1 + v % 4;
                int a = 1 + v % 5;
                int b = a + add;
                int c = b * 2;
                int d = c + add;
                int e = d * 2;
                yield of(kind, a, b, c, d, e, e + add);
            }
        };
    }

    private static Sequence of(Kind kind, int... values) {
        StringBuilder shown = new StringBuilder();
        for (int i = 0; i < values.length - 1; i++) {
            shown.append(values[i]).append(", ");
        }
        shown.append('?');
        return new Sequence(shown.toString(), values[values.length - 1], kind);
    }

    /** The sequence currently shown to both kings. */
    public Sequence current() {
        return generate(kindFor(hits), sequenceIndex * 7 + regenerations * 131);
    }

    /**
     * How many sequences have been shown so far; together with {@link #regenerations()} it selects the
     * current one.
     */
    public int sequenceIndex() {
        return sequenceIndex;
    }

    /** Synchronized hits landed so far. */
    public int hits() {
        return hits;
    }

    /** How many times the shield regenerated because time ran out. */
    public int regenerations() {
        return regenerations;
    }

    /** True once the shield has collapsed. */
    public boolean isDefeated() {
        return hits >= HITS_TO_WIN;
    }

    /** True if {@code player} has already answered the current sequence. */
    public boolean hasAnswered(PlayerId player) {
        return answers.containsKey(player);
    }

    /**
     * The result of the last finished round, or {@link Outcome#NONE} if none has finished since the
     * start or last reset.
     */
    public Outcome lastOutcome() {
        return lastOutcome;
    }

    /** Short explanation of the last outcome, e.g. "King 2's answer was wrong. It was 48.". */
    public String lastDetail() {
        return lastDetail;
    }

    /** Starts the 5-minute clock if it is not running yet. */
    public void begin(long nowMs) {
        if (fightStartedAtMs < 0) {
            fightStartedAtMs = nowMs;
        }
    }

    /** Milliseconds left before the shield regenerates ({@link #TIME_LIMIT_MS} before the fight starts). */
    public long timeRemainingMs(long nowMs) {
        if (fightStartedAtMs < 0) {
            return TIME_LIMIT_MS;
        }
        return Math.max(0, fightStartedAtMs + TIME_LIMIT_MS - nowMs);
    }

    /** Milliseconds left for the second king, or -1 when no window is open. */
    public long windowRemainingMs(long nowMs) {
        if (firstAnswerAtMs < 0) {
            return -1;
        }
        return Math.max(0, firstAnswerAtMs + SYNC_WINDOW_MS - nowMs);
    }

    /**
     * Records {@code player}'s answer. Returns true if anything changed (a king can answer
     * once per sequence; answers after defeat are ignored).
     */
    public boolean submit(PlayerId player, int answer, long nowMs) {
        if (isDefeated() || answers.containsKey(player)) {
            return false;
        }
        begin(nowMs);
        if (regenerateIfTimeUp(nowMs) || expire(nowMs)) {
            // The answer belonged to a sequence that is gone; the king now sees the new one.
            return true;
        }
        answers.put(player, answer);
        if (answers.size() == 1) {
            firstAnswerAtMs = nowMs;
            return true;
        }
        resolve();
        return true;
    }

    /** Closes a window that ran out and checks the time limit. Returns true if anything changed. */
    public boolean tick(long nowMs) {
        if (isDefeated()) {
            return false;
        }
        return regenerateIfTimeUp(nowMs) || expire(nowMs);
    }

    /** Starts the fight over: full shield, fresh sequences, clock restarted at {@code nowMs}. */
    public void reset(long nowMs) {
        hits = 0;
        answers.clear();
        firstAnswerAtMs = -1;
        regenerations++;
        sequenceIndex++;
        fightStartedAtMs = nowMs;
        lastOutcome = Outcome.NONE;
        lastDetail = "";
    }

    private boolean regenerateIfTimeUp(long nowMs) {
        if (fightStartedAtMs < 0 || nowMs < fightStartedAtMs + TIME_LIMIT_MS) {
            return false;
        }
        reset(nowMs);
        lastOutcome = Outcome.TIMEOUT;
        lastDetail = "Time's up! The shield regenerates. Strike again from the start.";
        return true;
    }

    private boolean expire(long nowMs) {
        if (firstAnswerAtMs >= 0 && answers.size() == 1 && nowMs > firstAnswerAtMs + SYNC_WINDOW_MS) {
            PlayerId late = answers.containsKey(PlayerId.PLAYER_A) ? PlayerId.PLAYER_B : PlayerId.PLAYER_A;
            finishRound(Outcome.LATE, kingName(late) + " answered too late. The shield held.");
            return true;
        }
        return false;
    }

    private void resolve() {
        int expected = current().answer();
        boolean oneRight = answers.get(PlayerId.PLAYER_A) == expected;
        boolean twoRight = answers.get(PlayerId.PLAYER_B) == expected;
        if (oneRight && twoRight) {
            hits++;
            finishRound(Outcome.HIT, isDefeated()
                    ? "The shield shatters!"
                    : "Direct hit! The shield cracks (" + hits + "/" + HITS_TO_WIN + ").");
        } else {
            String who = !oneRight && !twoRight ? "Both answers were"
                    : (!oneRight ? "King 1's answer was" : "King 2's answer was");
            finishRound(Outcome.WRONG, who + " wrong. It was " + expected + ".");
        }
    }

    private void finishRound(Outcome outcome, String detail) {
        lastOutcome = outcome;
        lastDetail = detail;
        answers.clear();
        firstAnswerAtMs = -1;
        if (!isDefeated()) {
            sequenceIndex++;
        }
    }

    private static String kingName(PlayerId player) {
        return player == PlayerId.PLAYER_A ? "King 1" : "King 2";
    }

    // --- state replication (used by ParadoxEngine) ---------------------------------------

    void restore(int sequenceIndex, int hits, int regenerations, Integer answerA, Integer answerB,
                 long windowRemainingMs, long timeRemainingMs, long nowMs, Outcome outcome, String detail) {
        this.sequenceIndex = sequenceIndex;
        this.hits = hits;
        this.regenerations = regenerations;
        answers.clear();
        if (answerA != null) {
            answers.put(PlayerId.PLAYER_A, answerA);
        }
        if (answerB != null) {
            answers.put(PlayerId.PLAYER_B, answerB);
        }
        this.firstAnswerAtMs = windowRemainingMs < 0 ? -1 : nowMs - (SYNC_WINDOW_MS - windowRemainingMs);
        this.fightStartedAtMs = timeRemainingMs < 0 ? -1 : nowMs - (TIME_LIMIT_MS - timeRemainingMs);
        this.lastOutcome = outcome;
        this.lastDetail = detail;
    }

    /** True once the 5-minute clock is running. */
    boolean hasBegun() {
        return fightStartedAtMs >= 0;
    }

    Integer answerOf(PlayerId player) {
        return answers.get(player);
    }
}
