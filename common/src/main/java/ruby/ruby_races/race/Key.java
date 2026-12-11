package ruby.ruby_races.race;

/**
 * A keyboard key as the Companion client reports it on the key channel: the GLFW key code (the same numbers as
 * org.lwjgl.glfw.GLFW.GLFW_KEY_*), so every key the client can see is representable, not just the mod's own bindings.
 * Records compare by code, so Key.of(90).equals(Key.Z).
 */
public record Key(int code) {
    public static final Key SPACE = new Key(32);
    public static final Key A = new Key(65), B = new Key(66), C = new Key(67), D = new Key(68), E = new Key(69),
            F = new Key(70), G = new Key(71), H = new Key(72), I = new Key(73), J = new Key(74), K = new Key(75),
            L = new Key(76), M = new Key(77), N = new Key(78), O = new Key(79), P = new Key(80), Q = new Key(81),
            R = new Key(82), S = new Key(83), T = new Key(84), U = new Key(85), V = new Key(86), W = new Key(87),
            X = new Key(88), Y = new Key(89), Z = new Key(90);
    public static final Key LEFT_SHIFT = new Key(340), LEFT_CONTROL = new Key(341), LEFT_ALT = new Key(342);
    public static final Key RIGHT_SHIFT = new Key(344), RIGHT_CONTROL = new Key(345), RIGHT_ALT = new Key(346);
    public static final Key TAB = new Key(258), ESCAPE = new Key(256), ENTER = new Key(257);

    public static Key of(int code) { return new Key(code); }

    /** "Z", "5", "SPACE", "LEFT_SHIFT" for the common ones, otherwise "KEY_<code>". */
    public String keyName() {
        if (code >= 65 && code <= 90) return String.valueOf((char) code);
        if (code >= 48 && code <= 57) return String.valueOf((char) code);
        if (code >= 290 && code <= 301) return "F" + (code - 289);
        return switch (code) {
            case 32 -> "SPACE";
            case 258 -> "TAB";
            case 256 -> "ESCAPE";
            case 257 -> "ENTER";
            case 340 -> "LEFT_SHIFT";
            case 341 -> "LEFT_CONTROL";
            case 342 -> "LEFT_ALT";
            case 344 -> "RIGHT_SHIFT";
            case 345 -> "RIGHT_CONTROL";
            case 346 -> "RIGHT_ALT";
            default -> "KEY_" + code;
        };
    }

    @Override public String toString() { return keyName(); }
}
