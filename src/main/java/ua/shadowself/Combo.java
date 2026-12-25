package ua.shadowself;

import java.util.Set;

import static ua.shadowself.Skill.*;

/** Звʼязки: друга навичка впродовж чотирьох секунд після першої бʼє значно сильніше. */
public enum Combo {
    EXECUTION(BIND, BACKSTAB),
    DEVOUR(BIND, Skill.ABSORB),
    AMBUSH(STEP, BACKSTAB, DASH, SLAM, LUNGE, THROW, RAPID, REAP, LASSO),
    PLAGUE(ROT, DANCE),
    VERDICT(DASH, SKY_CLEAVE),
    BLADE_STORM(BLADE_WAVE, WHIRL),
    NO_MERCY(GRAB, BARRAGE),
    CRATER(BARRAGE, METEOR),
    BLOOD_GLADE(LUNGE, SPEAR_FOREST),
    SKY_AND_EARTH(UPPERCUT, DRAGON),
    THUNDERSTORM(RAIN, THUNDER),
    ARROW_STORM(RAPID, FAN),
    STAR_TRAP(WEB, STARS),
    LAST_HARVEST(REAP, HARVEST),
    BLOOD_MOON(SOUL_PULL, REAPER),
    AVALANCHE(RAM, SPIKES),
    UNBREAKABLE(HARDEN, MIRROR),
    FALCON(AIR_DASH, DIVE),
    HURRICANE(VORTEX, FEATHERS),
    NIGHTMARE(GLOOM, FEAR),
    TRAP(DECOY, BURST),
    TROJAN(SWAP, SHADOW_BOOM),
    MAELSTROM(LASSO, MILL),
    SENTENCE(ANCHOR, GALLOWS);

    /** Скільки тіків після першої навички чекає комбо. */
    public static final int WINDOW = 80;
    public static final float POWER = 1.6f;

    public final Skill first, second;
    private final Set<Skill> follow;

    Combo(Skill first, Skill... second) {
        this.first = first;
        this.second = second[0];
        this.follow = Set.of(second);
    }

    public static Combo of(Skill first, Skill second) {
        if (first == null) return null;
        for (Combo c : values()) if (c.first == first && c.follow.contains(second)) return c;
        return null;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
