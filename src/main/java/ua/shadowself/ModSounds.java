package ua.shadowself;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Власні звуки рідкої тіні. */
public class ModSounds {
    public static final SoundEvent FLOW_IN = register("flow_in"), FLOW_OUT = register("flow_out"), WHOOSH = register("whoosh"),
            SWING = register("swing"), SLAM = register("slam"), BURST = register("burst"), SPIKES = register("spikes"), BIND = register("bind"),
            STEP = register("step"), ABSORB = register("absorb"), SHIELD = register("shield"), COMBO = register("combo"),
            SPLAT = register("splat"), HEARTBEAT = register("heartbeat"), HUM = register("hum"),
            PARRY = register("parry"), SOUL = register("soul"), HOOK = register("hook"), CHARGE = register("charge"), MORPH = register("morph"),
            AWAKEN = register("awaken"), RIFT = register("rift"), CUT = register("cut"), SEVER = register("sever"), WHISPER = register("whisper"), ABYSS_LOOP = register("abyss_loop"), ABYSS_MUSIC = register("abyss_music"), WHALE = register("whale");

    private static SoundEvent register(String name) {
        Identifier id = ShadowSelf.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
