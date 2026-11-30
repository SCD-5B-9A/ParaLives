package com.paralives.engine.finale;

import com.paralives.engine.input.PlayerId;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Phase 3 of the Paradox Engine, "The Alien Commander". A number sequence appears for both
 * kings; each works out the next number and submits it on their own. The shield only takes a
 * hit when <em>both</em> answers are right and the second arrives within
 * {@value #SYNC_WINDOW_MS} ms of the first. {@value #HITS_TO_WIN} hits shatter the shield.
 *
 * <p><b>Fairness rule:</b> a wrong answer or a missed window never undoes earlier hits. The
 * shield simply holds, the kings are told what went wrong (and the pattern's answer), and a
 * new sequence appears. Time pressure comes from the window, not from losing progress.
 *
 * <p>Pure logic: time is passed in, so tests control the clock.
 */
public final class CommanderBattle {
    public static final long SYNC_WINDOW_MS = 5000;
    public static final int HITS_TO_WIN = 4;

    /** A sequence and its next number. */
    public record Sequence(String shown, int answer) {
    }

    /** Easy patterns first, harder ones later; cycles if the kings keep missing. */
    public static final List<Sequence> SEQUENCES = List.of(
            new Sequence("2, 4, 6, 8, ?", 10),
            new Sequence("3, 6, 12, 24, ?", 48),
            new Sequence("1, 4, 9, 16, ?", 25),
            new Sequence("5, 10, 20, 40, ?", 80),
            new Sequence("1, 3, 6, 10, ?", 15),
            new Sequence("81, 27, 9, 3, ?", 1),
            new Sequence("1, 1, 2, 3, 5, ?", 8),
            new Sequence("2, 3, 5, 7, 11, ?", 13),
            new Sequence("1, 8, 27, 64, ?", 125),
            new Sequence("100, 91, 82, 73, ?", 64));

    /** What happened in the last finished round. */
    public enum Outcome {
        NONE, HIT, WRONG, LATE
    }

    private int sequenceIndex;
    private int hits;
    private final Map<PlayerId, Integer> answers = new EnumMap<>(PlayerId.class);
    private long firstAnswerAtMs = -1;
    private Outcome lastOutcome = Outcome.NONE;
    private String lastDetail = "";

    public Sequence current() {
        return SEQUENCES.get(sequenceIndex % SEQUENCES.size());
    }

    public int sequenceIndex() {
        return sequenceIndex;
    }

    public int hits() {
        return hits;
    }

    public boolean isDefeated() {
        return hits >= HITS_TO_WIN;
    }

    public boolean hasAnswered(PlayerId player) {
        return answers.containsKey(player);
    }

    public Outcome lastOutcome() {
        return lastOutcome;
    }

    /** Short explanation of the last outcome, e.g. "King 2's answer was wrong. It was 48.". */
    public String lastDetail() {
        return lastDetail;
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
        if (expire(nowMs)) {
            // The window had already closed: this answer was for the old sequence, which is
            // gone. Drop it; the king now sees the new sequence.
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

    /** Closes a window that ran out. Returns true if a round ended. */
    public boolean tick(long nowMs) {
        return expire(nowMs);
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
                    : "Direct hit! The shield cracks.");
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

    void restore(int sequenceIndex, int hits, Integer answerA, Integer answerB, long windowRemainingMs,
                 long nowMs, Outcome outcome, String detail) {
        this.sequenceIndex = sequenceIndex;
        this.hits = hits;
        answers.clear();
        if (answerA != null) {
            answers.put(PlayerId.PLAYER_A, answerA);
        }
        if (answerB != null) {
            answers.put(PlayerId.PLAYER_B, answerB);
        }
        this.firstAnswerAtMs = windowRemainingMs < 0 ? -1 : nowMs - (SYNC_WINDOW_MS - windowRemainingMs);
        this.lastOutcome = outcome;
        this.lastDetail = detail;
    }

    Integer answerOf(PlayerId player) {
        return answers.get(player);
    }
}
