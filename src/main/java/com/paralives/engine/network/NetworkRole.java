package com.paralives.engine.network;

/** How this game instance gets its second player. */
public enum NetworkRole {
    /** Both players on one machine (shared keyboard, no network). */
    LOCAL,
    /** One player controls both kings and switches between the realms (single-player mode). */
    SOLO,
    /** LAN co-op: this machine is Player A (the host that others connect to). */
    HOST,
    /** LAN co-op: this machine is Player B (connects to the host). */
    CLIENT
}
