package com.paralives.engine.sound;

/** Classpath locations of the game's sound files, for use with {@link SoundManager}. */
public final class SoundPaths {
    
    /** Menu music (looping). */
    // Background Music
    public static final String BGM_MENU = "/sounds/bgm/menu_theme.wav";
    /** In-game music (looping). */
    public static final String BGM_GAMEPLAY = "/sounds/bgm/gameplay_theme.wav";
    
    /** Button click. */
    // UI Sounds
    public static final String UI_BUTTON_CLICK = "/sounds/ui/button_click.wav";
    /** Button hover. */
    public static final String UI_BUTTON_HOVER = "/sounds/ui/button_hover.wav";
    /** Menu selection. */
    public static final String UI_MENU_SELECT = "/sounds/ui/menu_select.wav";
    /** Error or refused action. */
    public static final String UI_ERROR = "/sounds/ui/error.wav";
    /** Success or confirmation. */
    public static final String UI_SUCCESS = "/sounds/ui/success.wav";
    
    /** A door opening. */
    // Game Sound Effects
    public static final String SFX_DOOR_OPEN = "/sounds/sfx/door_open.wav";
    /** A door closing. */
    public static final String SFX_DOOR_CLOSE = "/sounds/sfx/door_close.wav";
    /** Picking up a key. */
    public static final String SFX_KEY_PICKUP = "/sounds/sfx/key_pickup.wav";
    /** Pulling a lever. */
    public static final String SFX_LEVER_PULL = "/sounds/sfx/lever_pull.wav";
    /** A puzzle being solved. */
    public static final String SFX_PUZZLE_SOLVED = "/sounds/sfx/puzzle_solved.wav";
    /** A synchronized fire attack during the Paradox Engine fight. */
    public static final String SFX_FIRE_ATTACK = "/sounds/sfx/fire_sound.wav";
    /** Unlocking an achievement. */
    public static final String SFX_ACHIEVEMENT_UNLOCK = "/sounds/sfx/achievement_unlock.wav";
    /** Footstep, played in a loop while walking. */
    public static final String SFX_FOOTSTEP = "/sounds/sfx/footstep.wav";
    /** Switching between the two realms. */
    public static final String SFX_DIMENSION_SWITCH = "/sounds/sfx/dimension_switch.wav";
    
    private SoundPaths() {
        // Utility class, no instantiation
    }
}
