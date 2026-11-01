package crypto.crab.app.purl.utils;

/** Presentation values only. They carry no feature or transport authority. */
public record Appearance(Skin skin, Mode clearMode, Mode zorroMode) {
    public enum Skin { CLEAR, ZORRO }
    public enum Mode { SYSTEM, LIGHT, DARK }
    public static Appearance defaults() { return new Appearance(Skin.CLEAR, Mode.SYSTEM, Mode.DARK); }
    public Appearance {
        if (skin == null || clearMode == null || zorroMode == null) throw new IllegalArgumentException("Appearance");
    }
    public Mode mode() { return skin == Skin.CLEAR ? clearMode : zorroMode; }
    public Appearance select(Skin value) { return new Appearance(value, clearMode, zorroMode); }
    public Appearance mode(Mode value) {
        return mode(skin, value);
    }
    public Appearance mode(Skin target, Mode value) {
        return target == Skin.CLEAR ? new Appearance(skin, value, zorroMode) : new Appearance(skin, clearMode, value);
    }
    public Effective effective(boolean systemDark) {
        return new Effective(skin, mode() == Mode.DARK || mode() == Mode.SYSTEM && systemDark);
    }
    public record Effective(Skin skin, boolean dark) { }
}
