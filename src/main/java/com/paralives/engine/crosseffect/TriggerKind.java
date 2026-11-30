package com.paralives.engine.crosseffect;

/** The in-world object a king interacts with to fire a cross-dimension effect. */
public enum TriggerKind {
    LEVER("pull the lever"),
    VALVE("turn the valve"),
    CRANK("wind the crank"),
    RUNE_SWITCH("press the rune switch");

    private final String verb;

    TriggerKind(String verb) {
        this.verb = verb;
    }

    /** Hint text after "Press E to ...". */
    public String verb() {
        return verb;
    }
}
