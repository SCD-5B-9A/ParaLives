package com.paralives.engine.finale;

/**
 * Times reported when the commander falls, measured on this machine.
 *
 * @param paradoxEngineMs from both kings first being at the Paradox Engine to victory
 *                        (-1 if unknown)
 * @param totalRunMs      from the start of the game session to victory
 */
public record FinaleResult(long paradoxEngineMs, long totalRunMs) {
}
