package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Puzzle 1, "The Silent Transmission".
 *
 * <p>King 2 is the <b>sender</b>: only they know the keyword, and they key it in Morse with
 * dot, dash and letter-gap signals. Every signal streams live to King 1, the <b>receiver</b>,
 * who decodes it with the reference scroll and types the keyword. A correct keyword opens
 * guard 1 in both realms.
 */
public final class TransmissionPuzzle extends CoopPuzzleModel {
    public static final String KEYWORD = "CROWN";
    static final int MAX_SIGNAL_LENGTH = 160;

    static final String DOT = "DOT";
    static final String DASH = "DASH";
    static final String GAP = "GAP";
    static final String UNDO = "UNDO";
    static final String CLEAR = "CLEAR";
    static final String GUESS = "GUESS";

    private final StringBuilder signal = new StringBuilder();
    private int wrongGuesses;
    private boolean solved;

    public TransmissionPuzzle(String id, PuzzleChannel channel) {
        super(id, channel);
    }

    public static boolean isCorrectKeyword(String attempt) {
        return attempt != null && KEYWORD.equalsIgnoreCase(attempt.trim());
    }

    /** Everything King 2 has transmitted so far, e.g. "-.-. / .-.". */
    public String signal() {
        return signal.toString();
    }

    public int wrongGuesses() {
        return wrongGuesses;
    }

    @Override
    public boolean isSolved() {
        return solved;
    }

    // --- King 2 (sender) ---

    public void sendDot() {
        perform(PlayerId.PLAYER_B, DOT, "");
    }

    public void sendDash() {
        perform(PlayerId.PLAYER_B, DASH, "");
    }

    public void sendLetterGap() {
        perform(PlayerId.PLAYER_B, GAP, "");
    }

    public void undo() {
        perform(PlayerId.PLAYER_B, UNDO, "");
    }

    public void clearSignal() {
        perform(PlayerId.PLAYER_B, CLEAR, "");
    }

    // --- King 1 (receiver) ---

    /** King 1 submits a decoded keyword. */
    public void guess(String keyword) {
        perform(PlayerId.PLAYER_A, GUESS, keyword == null ? "" : keyword.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    protected boolean applyAction(PlayerId by, String action, String argument) {
        if (solved || !bothPresent()) {
            return false;
        }
        if (by == PlayerId.PLAYER_B) {
            switch (action) {
                case DOT -> append(".");
                case DASH -> append("-");
                case GAP -> {
                    if (signal.isEmpty() || signal.toString().endsWith(MorseCode.LETTER_GAP)) {
                        return false;
                    }
                    append(MorseCode.LETTER_GAP);
                }
                case UNDO -> {
                    if (signal.isEmpty()) {
                        return false;
                    }
                    if (signal.toString().endsWith(MorseCode.LETTER_GAP)) {
                        signal.setLength(signal.length() - MorseCode.LETTER_GAP.length());
                    } else {
                        signal.setLength(signal.length() - 1);
                    }
                }
                case CLEAR -> signal.setLength(0);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (GUESS.equals(action)) {
            if (isCorrectKeyword(argument)) {
                solved = true;
            } else {
                wrongGuesses++;
            }
            return true;
        }
        return false;
    }

    private void append(String token) {
        if (signal.length() + token.length() <= MAX_SIGNAL_LENGTH) {
            signal.append(token);
        }
    }

    @Override
    protected Map<String, String> encodeState() {
        Map<String, String> state = new LinkedHashMap<>();
        state.put("signal", signal.toString());
        state.put("wrong", Integer.toString(wrongGuesses));
        state.put("solved", Boolean.toString(solved));
        return state;
    }

    @Override
    protected void decodeState(Map<String, String> state) {
        signal.setLength(0);
        signal.append(state.getOrDefault("signal", ""));
        wrongGuesses = intValue(state, "wrong", 0);
        solved = Boolean.parseBoolean(state.getOrDefault("solved", "false"));
    }
}
