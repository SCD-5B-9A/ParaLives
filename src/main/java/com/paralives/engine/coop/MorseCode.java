package com.paralives.engine.coop;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** International Morse code for A–Z. Letters are separated by {@value #LETTER_GAP}. */
public final class MorseCode {
    /** Separator written between letters in an encoded signal. */
    public static final String LETTER_GAP = " / ";

    private static final Map<Character, String> ALPHABET = createAlphabet();

    private MorseCode() {
    }

    /** A–Z in alphabetical order, for drawing the reference scroll. */
    public static Map<Character, String> alphabet() {
        return ALPHABET;
    }

    /** "CROWN" becomes "-.-. / .-. / --- / .-- / -."; characters other than A–Z are skipped. */
    public static String encode(String word) {
        Objects.requireNonNull(word, "word");
        String upper = word.trim().toUpperCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < upper.length(); i++) {
            String code = ALPHABET.get(upper.charAt(i));
            if (code == null) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(LETTER_GAP);
            }
            out.append(code);
        }
        return out.toString();
    }

    /** Decodes a signal written with {@value #LETTER_GAP} between letters; unknown letters become '?'. */
    public static String decode(String signal) {
        if (signal == null || signal.isBlank()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String letter : signal.trim().split("\\s*/\\s*")) {
            if (letter.isBlank()) {
                continue;
            }
            Character match = null;
            for (Map.Entry<Character, String> entry : ALPHABET.entrySet()) {
                if (entry.getValue().equals(letter.trim())) {
                    match = entry.getKey();
                    break;
                }
            }
            out.append(match == null ? '?' : match);
        }
        return out.toString();
    }

    private static Map<Character, String> createAlphabet() {
        String[] codes = {
                ".-", "-...", "-.-.", "-..", ".", "..-.", "--.", "....", "..", ".---", "-.-", ".-..", "--",
                "-.", "---", ".--.", "--.-", ".-.", "...", "-", "..-", "...-", ".--", "-..-", "-.--", "--.."};
        Map<Character, String> map = new LinkedHashMap<>();
        for (int i = 0; i < codes.length; i++) {
            map.put((char) ('A' + i), codes[i]);
        }
        return Collections.unmodifiableMap(map);
    }
}
