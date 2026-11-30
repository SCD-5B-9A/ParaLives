package com.paralives.engine.switching;

import java.util.List;
import java.util.function.Supplier;

/** The available switch rules, for menus and for creating a fresh strategy per game. */
public final class SwitchStrategies {
    /** A selectable rule: its display name, a one-line description and a factory. */
    public record Option(String name, String description, Supplier<SwitchStrategy> factory) {
    }

    private SwitchStrategies() {
    }

    /** Options in menu order; {@code rifts} supplies rift positions for the Rift rule. */
    public static List<Option> options(RiftSwitch.RiftMap rifts) {
        return List.of(
                new Option("Instant", new InstantSwitch().description(), InstantSwitch::new),
                new Option("Cooldown", new CostlySwitch().description(), CostlySwitch::new),
                new Option("Rift", new RiftSwitch(rifts).description(), () -> new RiftSwitch(rifts)));
    }

    /** Creates the strategy with the given name (case-insensitive); Instant if unknown. */
    public static SwitchStrategy create(String name, RiftSwitch.RiftMap rifts) {
        for (Option option : options(rifts)) {
            if (option.name().equalsIgnoreCase(name)) {
                return option.factory().get();
            }
        }
        return new InstantSwitch();
    }
}
