package com.paralives.engine.network;

public enum NetworkRole {
    LOCAL,
    /** One player controls both kings and switches between the realms (single-player mode). */
    SOLO,
    HOST,
    CLIENT
}
