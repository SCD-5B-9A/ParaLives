package com.paralives.engine.switching;

import com.paralives.engine.input.PlayerId;

/**
 * What a {@link SwitchStrategy} may look at when the player asks to switch kings.
 *
 * @param nowMs      current time in milliseconds (injectable for tests)
 * @param activeKing the king being controlled right now
 * @param worldX     the active king's position in 720p world pixels
 * @param sceneIndex 0 = the realm's first area, 1 = the chamber past the gate
 */
public record SwitchContext(long nowMs, PlayerId activeKing, double worldX, int sceneIndex) {
}
