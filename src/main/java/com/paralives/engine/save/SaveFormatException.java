package com.paralives.engine.save;

/** A save could not be read: corrupt data, or a format version this build doesn't know. */
public class SaveFormatException extends IllegalArgumentException {
    public SaveFormatException(String message) {
        super(message);
    }
}
