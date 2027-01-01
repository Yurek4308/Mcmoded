package ua.shadowself;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public class ModParticles {
    /** Клуб темного диму. */
    public static final SimpleParticleType WISP = register("wisp");
    /** Фіолетова іскра, що світиться. */
    public static final SimpleParticleType SPARK = register("spark");
    /** Крапля рідкої тіні. */
    public static final SimpleParticleType DROP = register("drop");

    /** Крапля, що падає вгору. */
    public static final SimpleParticleType RISE = register("rise");
    /** Що летить у повітрі крижаного, квітучого й попелястого країв. */
    public static final SimpleParticleType FLAKE = register("flake"), PETAL = register("petal"), CINDER = register("cinder");
    /** Жарина: злітає від полумʼя й гасне. */
    public static final SimpleParticleType EMBER = register("ember");
    /** Пара; язик полум'я; бризки; бульбашка: усе гладке, без квадратів. */
    public static final SimpleParticleType STEAM = register("steam"), BLAZE = register("blaze"), SPRAY = register("spray"), BUBBLE = register("bubble");

    private static SimpleParticleType register(String name) {
        return Registry.register(Registries.PARTICLE_TYPE, ShadowSelf.id(name), FabricParticleTypes.simple());
    }

    public static void init() {
    }
}
