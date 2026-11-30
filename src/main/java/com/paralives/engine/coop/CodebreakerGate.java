package com.paralives.engine.coop;

import com.paralives.engine.input.PlayerId;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Codebreaker's gate: each king writes their own program to crack their own code
 * (see the codebreaker engine), but the gate only opens once <em>both</em> codes are in.
 */
public final class CodebreakerGate extends CoopPuzzleModel {
    static final String CRACKED = "CRACKED";

    private boolean crackedByKingOne;
    private boolean crackedByKingTwo;

    /** Creates the gate with the given id on {@code channel}. */
    public CodebreakerGate(String id, PuzzleChannel channel) {
        super(id, channel);
    }

    /** Records that {@code player} entered their correct code at the gate. */
    public void codeAccepted(PlayerId player) {
        perform(player, CRACKED, "");
    }

    /** Each king's program run is its own attempt; there is nothing shared to restart. */
    @Override
    public boolean supportsRestart() {
        return false;
    }

    /** True if {@code player} has already entered their correct code. */
    public boolean isCracked(PlayerId player) {
        return player == PlayerId.PLAYER_A ? crackedByKingOne : crackedByKingTwo;
    }

    @Override
    public boolean isSolved() {
        return crackedByKingOne && crackedByKingTwo;
    }

    @Override
    protected boolean applyAction(PlayerId by, String action, String argument) {
        if (!CRACKED.equals(action) || isCracked(by)) {
            return false;
        }
        if (by == PlayerId.PLAYER_A) {
            crackedByKingOne = true;
        } else {
            crackedByKingTwo = true;
        }
        return true;
    }

    @Override
    protected Map<String, String> encodeState() {
        Map<String, String> state = new LinkedHashMap<>();
        state.put("a", Boolean.toString(crackedByKingOne));
        state.put("b", Boolean.toString(crackedByKingTwo));
        return state;
    }

    @Override
    protected void decodeState(Map<String, String> state) {
        crackedByKingOne = Boolean.parseBoolean(state.getOrDefault("a", "false"));
        crackedByKingTwo = Boolean.parseBoolean(state.getOrDefault("b", "false"));
    }
}
