package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Puzzle 2, "The Divided Combination".
 *
 * <p>The security records are split across the two dimensions: King 1's archive holds some
 * clue logs, King 2's vault holds the others. Neither half pins down the 3-digit code on its
 * own (digits never repeat); together they leave exactly one answer. Only King 2 has the
 * keypad, so King 1 must share their clues. A correct code opens guard 2 in both realms.
 */
public final class DividedCombinationPuzzle extends CoopPuzzleModel {
    public static final String SECRET_CODE = "042";

    /** One record of a past attempt: how many digits were right, and in the right place. */
    public record Clue(String guess, int exactMatches, int wrongPositionMatches, String description) {
        public boolean matches(String secret) {
            int exact = 0;
            int wrongPosition = 0;
            for (int i = 0; i < 3; i++) {
                char digit = guess.charAt(i);
                if (secret.charAt(i) == digit) {
                    exact++;
                } else if (secret.indexOf(digit) >= 0) {
                    wrongPosition++;
                }
            }
            return exact == exactMatches && wrongPosition == wrongPositionMatches;
        }
    }

    /** King 1's archive (Realm 1). */
    public static final List<Clue> ARCHIVE_CLUES = List.of(
            new Clue("682", 1, 0, "682 — 1 digit correct & in correct position."),
            new Clue("614", 0, 1, "614 — 1 digit in code, but wrong position."));

    /** King 2's vault logs (Realm 2). */
    public static final List<Clue> VAULT_CLUES = List.of(
            new Clue("206", 0, 2, "Two digits are valid; both positions are wrong."),
            new Clue("380", 0, 1, "One digit is valid, but in the wrong position."),
            new Clue("738", 0, 0, "738 — No digit is in the code at all."));

    static final String TRY = "TRY";

    private String lastAttempt = "";
    private int failedAttempts;
    private boolean solved;

    public DividedCombinationPuzzle(String id, PuzzleChannel channel) {
        super(id, channel);
    }

    public static boolean isCorrectCombination(String attempt) {
        return attempt != null && SECRET_CODE.equals(attempt.trim());
    }

    /** Every code with three different digits that satisfies all of {@code clues}. */
    public static List<String> solutions(List<Clue> clues) {
        List<String> matches = new ArrayList<>();
        for (int n = 0; n < 1000; n++) {
            String candidate = String.format("%03d", n);
            if (candidate.charAt(0) == candidate.charAt(1)
                    || candidate.charAt(1) == candidate.charAt(2)
                    || candidate.charAt(0) == candidate.charAt(2)) {
                continue;
            }
            boolean valid = true;
            for (Clue clue : clues) {
                if (!clue.matches(candidate)) {
                    valid = false;
                    break;
                }
            }
            if (valid) {
                matches.add(candidate);
            }
        }
        return matches;
    }

    public static List<String> combinedSolutions() {
        List<Clue> all = new ArrayList<>(ARCHIVE_CLUES);
        all.addAll(VAULT_CLUES);
        return solutions(all);
    }

    /** King 2 dials a code on the vault keypad. */
    public void tryCode(String code) {
        perform(PlayerId.PLAYER_B, TRY, code == null ? "" : code.trim());
    }

    /** The last wrong code King 2 tried (empty if none). */
    public String lastAttempt() {
        return lastAttempt;
    }

    public int failedAttempts() {
        return failedAttempts;
    }

    @Override
    public boolean isSolved() {
        return solved;
    }

    @Override
    protected boolean applyAction(PlayerId by, String action, String argument) {
        if (solved || by != PlayerId.PLAYER_B || !TRY.equals(action) || !bothPresent()
                || !argument.matches("\\d{3}")) {
            return false;
        }
        if (isCorrectCombination(argument)) {
            solved = true;
        } else {
            lastAttempt = argument;
            failedAttempts++;
        }
        return true;
    }

    @Override
    protected Map<String, String> encodeState() {
        Map<String, String> state = new LinkedHashMap<>();
        state.put("last", lastAttempt);
        state.put("failed", Integer.toString(failedAttempts));
        state.put("solved", Boolean.toString(solved));
        return state;
    }

    @Override
    protected void decodeState(Map<String, String> state) {
        lastAttempt = state.getOrDefault("last", "");
        failedAttempts = intValue(state, "failed", 0);
        solved = Boolean.parseBoolean(state.getOrDefault("solved", "false"));
    }
}
