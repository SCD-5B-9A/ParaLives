package com.paralives.engine.crosseffect;

/** How a blocked stretch of a realm looks, and which effect clears it. */
public enum BarrierKind {
    /** A chasm with only a ghostly outline of a path; {@link RevealPath} makes it solid. */
    HIDDEN_PATH,
    /** A flooded stretch; {@link DrainWater} empties it. */
    FLOOD,
    /** A pit with a lift platform at the bottom; {@link PowerLift} raises it to ground level. */
    LIFT_PIT,
    /** An iron portcullis; {@link OpenDoor} raises it. */
    DOOR
}
