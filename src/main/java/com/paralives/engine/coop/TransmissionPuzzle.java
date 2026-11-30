package com.paralives.engine.coop;

import com.paralives.engine.command.InteractCommand;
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
    /** The word King 2 must transmit. */
    public static final String KEYWORD = "CROWN";
    static final int MAX_SIGNAL_LENGTH = 160;

    static final String DOT = "DOT";
    static final String DASH = "DASH";
    static final String GAP = "GAP";
    static final String CLEAR = "CLEAR";
    static final String GUESS = "GUESS";

    private final StringBuilder signal = new StringBuilder();
    private int wrongGuesses;
    private boolean solved;

    /** Creates the puzzle with the given id on {@code channel}. */
    public TransmissionPuzzle(String id, PuzzleChannel channel) {
        super(id, channel);
    }

    /**
     * True if {@code attempt} is the keyword, ignoring case and surrounding spaces; null is never
     * correct.
     */
    public static boolean isCorrectKeyword(String attempt) {
        return attempt != null && KEYWORD.equalsIgnoreCase(attempt.trim());
    }

    /** Everything King 2 has transmitted so far, e.g. "-.-. / .-.". */
    public String signal() {
        return signal.toString();
    }

    /** How many wrong keywords King 1 has submitted. */
    public int wrongGuesses() {
        return wrongGuesses;
    }

    @Override
    public boolean isSolved() {
        return solved;
    }

    // --- King 2 (sender) ---

    /** King 2 keys a dot (undoable). */
    public void sendDot() {
        perform(PlayerId.PLAYER_B, DOT, "");
    }

    /** King 2 keys a dash (undoable). */
    public void sendDash() {
        perform(PlayerId.PLAYER_B, DASH, "");
    }

    /** King 2 ends the current letter (undoable). Ignored on an empty signal or right after another gap. */
    public void sendLetterGap() {
        perform(PlayerId.PLAYER_B, GAP, "");
    }

    /** King 2 takes back the last signal (Command pattern undo). */
    public void undo() {
        undo(PlayerId.PLAYER_B);
    }

    @Override
    public boolean supportsUndo() {
        return true;
    }

    @Override
    protected void resetToStart() {
        signal.setLength(0);
        wrongGuesses = 0;
    }

    /** King 2 wipes the whole signal (undoable). */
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
            return switch (action) {
                case DOT -> send("Send dot", ".");
                case DASH -> send("Send dash", "-");
                case GAP -> !signal.isEmpty() && !signal.toString().endsWith(MorseCode.LETTER_GAP)
                        && send("End letter", MorseCode.LETTER_GAP);
                case CLEAR -> {
                    if (signal.isEmpty()) {
                        yield false;
                    }
                    String before = signal.toString();
                    yield execute(PlayerId.PLAYER_B, new InteractCommand("Clear signal",
                            () -> signal.setLength(0),
                            () -> signal.replace(0, signal.length(), before)));
                }
                default -> false;
            };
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

    /** Sends one Morse token as an undoable command; false if the signal is full. */
    private boolean send(String description, String token) {
        int before = signal.length();
        if (before + token.length() > MAX_SIGNAL_LENGTH) {
            return false;
        }
        return execute(PlayerId.PLAYER_B, new InteractCommand(description,
                () -> signal.append(token),
                () -> signal.setLength(before)));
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
