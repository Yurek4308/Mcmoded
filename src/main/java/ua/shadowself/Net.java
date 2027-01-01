package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Пакети між клієнтом і сервером. */
public class Net {
    // Дії гравця
    public static final int SCOUT = 0, RECALL = 1, BIND = 2, FORM = 3, ARMOR = 4, WINGS = 5, MEDITATE = 6,
            SHIELD = 7, FLAP = 8, GUARD = 9, WEAPON_LAST = 10, BIGGER = 11, SMALLER = 12, STOP_CONTROL = 13, SWIMMING = 14, POCKET = 15, REBEL = 16, WEAPON_OTHER = 17, WEAPON_NEXT = 18, STEED = 19, WEAPON = 20, AWAKEN = 40, PACK = 50, PACK_FORM = 51, MOVE = 60, STRIKE = 80, SKILL = 100, READ = 500, FAIR_SHOT = 55, DANCE = 56, RHYTHM = 57, MASK = 58, PING = 48, VIAL = 54, WRIGGLE = 59, POKE = 49, SIGHT = 52,
            /** Свій рух у танці: сюди додається номер руху. */
            JIG = 440,
            /** Відповідь на запитання іншого гравця: див. {@link Plea}. */
            YES = 30, NO = 31,
            /** Руки з серцем: поштовх і кидок; див. {@link Burden}. */
            BURDEN_PUSH = 32, BURDEN_THROW = 33;

    // Види ефектів у світі
    public static final int FX_PUDDLE = 0, FX_BIND = 1, FX_BLOCK = 2, FX_RING = 3, FX_SLASH = 4,
            FX_SPIKES = 5, FX_WAVE = 6, FX_BEAM = 7, FX_BURST = 8, FX_TORNADO = 9, FX_DOME = 10,
            FX_TRAIL = 11, FX_CLAWS = 13, FX_JAWS = 14, FX_COMBO = 15, FX_HIT = 16,
            FX_PARRY = 17, FX_TETHER = 18, FX_MARK = 19, FX_PUNCH = 20, FX_MORPH = 21, FX_AWAKEN = 22, FX_SHOT = 23, FX_DODGE = 24, FX_FINISH = 25, FX_PACK = 26, FX_CHAIN = 27, FX_BOSS = 28, FX_GAZE = 29, FX_FANG = 30, FX_BLAZE = 31, FX_BITE = 32, FX_AIM = 33, FX_FIREWORK = 34, FX_ESSENCE = 35, FX_PULSE = 36, FX_GULP = 37, FX_FLARE = 38, FX_SHAKE = 39, FX_PLUCK = 40, FX_STRIKE = 41,
            /** Босий відбиток; кліпнути; долоні на очах; замкнений слід. */
            FX_PRINT = 42, FX_BLINK = 43, FX_HANDS = 44, FX_LOOP = 45,
            /** Спільні удари: див. {@link Duet}. */
            FX_STRING = 46, FX_SWING = 47, FX_SUN = 48, FX_GIANT = 49, FX_CROSS = 50, FX_FLAMES = 51, FX_STORM = 52, FX_ANVIL = 53;
    /** У Cast числа звідси - це Act, а не навичка. */
    public static final int ACT = 1000;

    /** Стани гравців на клієнті, ключ - id сутності. */
    public static final Map<Integer, Sync> CLIENT = new ConcurrentHashMap<>();

    public static int flags(Entity e) {
        if (e.getWorld().isClient) {
            Sync s = CLIENT.get(e.getId());
            return s == null ? 0 : s.flags();
        }
        return e instanceof ServerPlayerEntity p ? ShadowData.flagsOf(p) : 0;
    }

    public record Action(int action) implements CustomPayload {
        public static final Id<Action> ID = new Id<>(ShadowSelf.id("action"));
        public static final PacketCodec<RegistryByteBuf, Action> CODEC =
                CustomPayload.codecOf((v, b) -> b.writeVarInt(v.action), b -> new Action(b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Пряме керування тінню. keys: 1 вперед, 2 назад, 4 вліво, 8 вправо, 16 вгору, 32 вниз. */
    public record Steer(int entity, float yaw, float pitch, int keys) implements CustomPayload {
        public static final Id<Steer> ID = new Id<>(ShadowSelf.id("steer"));
        public static final PacketCodec<RegistryByteBuf, Steer> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeFloat(v.yaw);
            b.writeFloat(v.pitch);
            b.writeVarInt(v.keys);
        }, b -> new Steer(b.readVarInt(), b.readFloat(), b.readFloat(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Як біжить скакун: рахує клієнт вершника. Числа ті самі, що в {@link ShadowSteed}. */
    public record Ride(int state) implements CustomPayload {
        public static final Id<Ride> ID = new Id<>(ShadowSelf.id("ride"));
        public static final PacketCodec<RegistryByteBuf, Ride> CODEC =
                CustomPayload.codecOf((v, b) -> b.writeVarInt(v.state), b -> new Ride(b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** До якої поверхні притиснута калюжа: 0 - ні до якої, інакше Direction.getId() + 1. */
    public record Surface(int side) implements CustomPayload {
        public static final Id<Surface> ID = new Id<>(ShadowSelf.id("surface"));
        public static final PacketCodec<RegistryByteBuf, Surface> CODEC =
                CustomPayload.codecOf((v, b) -> b.writeVarInt(v.side), b -> new Surface(b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record Sync(int entity, int flags, int level, int xp, float energy, int shadows, float size,
                       int weapon, String absorbed, String absorbedFrom, int charges, int surface, int combos, int awakened, int special, int pack) implements CustomPayload {
        public static final Id<Sync> ID = new Id<>(ShadowSelf.id("sync"));
        public static final PacketCodec<RegistryByteBuf, Sync> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.flags);
            b.writeVarInt(v.level);
            b.writeVarInt(v.xp);
            b.writeFloat(v.energy);
            b.writeVarInt(v.shadows);
            b.writeFloat(v.size);
            b.writeVarInt(v.weapon + 1);
            b.writeString(v.absorbed);
            b.writeString(v.absorbedFrom);
            b.writeVarInt(v.charges);
            b.writeVarInt(v.surface);
            b.writeInt(v.combos);
            b.writeInt(v.awakened);
            b.writeInt(v.special);
            b.writeVarInt(v.pack);
        }, b -> new Sync(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readVarInt(), b.readFloat(),
                b.readVarInt() - 1, b.readString(), b.readString(), b.readVarInt(), b.readVarInt(), b.readInt(), b.readInt(), b.readInt(), b.readVarInt()));

        public int souls() {
            return special & 15;
        }

        public boolean marked() {
            return (special & 16) != 0;
        }

        public boolean stuck() {
            return (special & 32) != 0;
        }

        public boolean riposte() {
            return (special & 64) != 0;
        }

        public Pack.Formation formation() {
            return Pack.Formation.values()[(pack & 3) % 3];
        }

        public Pack.Order order() {
            return Pack.Order.values()[(pack >> 2 & 3) % 3];
        }

        public boolean ringed() {
            return (pack & 16) != 0;
        }

        /** Скільки охоронців у зграї. */
        public int guards() {
            return pack >> 5;
        }

        /** Зброя, на яку перетече ця, або -1. */
        public int other() {
            return (special >> 8 & 15) - 1;
        }

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Чого бракує мобові. lost - що відсікли щойно (0 - нічого, лише нагадування); how - зброя + 10 * покоління; by - хто. */
    public record Limb(int entity, int mask, int lost, float yaw, int how, int by) implements CustomPayload {
        public static final Id<Limb> ID = new Id<>(ShadowSelf.id("limb"));
        public static final PacketCodec<RegistryByteBuf, Limb> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.mask);
            b.writeVarInt(v.lost);
            b.writeFloat(v.yaw);
            b.writeVarInt(v.how);
            b.writeVarInt(v.by);
        }, b -> new Limb(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Що в моба на душі й на обличчі: скільки шрамів, чого навчився, чи не страшно йому. */
    public record Temper(int entity, int scars, int ways, int mood) implements CustomPayload {
        public static final Id<Temper> ID = new Id<>(ShadowSelf.id("temper"));
        public static final PacketCodec<RegistryByteBuf, Temper> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.scars);
            b.writeVarInt(v.ways);
            b.writeVarInt(v.mood);
        }, b -> new Temper(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Хтось застосував навичку: клієнт показує рух. */
    public record Cast(int entity, int skill) implements CustomPayload {
        public static final Id<Cast> ID = new Id<>(ShadowSelf.id("cast"));
        public static final PacketCodec<RegistryByteBuf, Cast> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.skill);
        }, b -> new Cast(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Комбо вдалося. */
    public record ComboDone(int combo, boolean fresh) implements CustomPayload {
        public static final Id<ComboDone> ID = new Id<>(ShadowSelf.id("combo"));
        public static final PacketCodec<RegistryByteBuf, ComboDone> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.combo);
            b.writeBoolean(v.fresh);
        }, b -> new ComboDone(b.readVarInt(), b.readBoolean()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Навичка пішла на перезарядку. */
    public record Cooldown(int skill, int ticks) implements CustomPayload {
        public static final Id<Cooldown> ID = new Id<>(ShadowSelf.id("cooldown"));
        public static final PacketCodec<RegistryByteBuf, Cooldown> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.skill);
            b.writeVarInt(v.ticks);
        }, b -> new Cooldown(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Ефект у світі. a і b - розмір, кут чи варіант, залежно від виду. */
    public record Fx(int kind, int entity, double x, double y, double z, float a, float b, int ticks) implements CustomPayload {
        public static Fx at(int kind, Vec3d pos, float a, float b, int ticks) {
            return new Fx(kind, 0, pos.x, pos.y, pos.z, a, b, ticks);
        }

        /** Удари зброєю того ж кольору, що й сама зброя: b стає 1 - багрянець хижака, 3 - вогонь третього покоління. */
        Fx tinted(int stage) {
            int tint = stage == 1 ? 1 : stage == 2 ? 3 : 0;
            if (tint == 0) return this;
            if (kind == FX_WAVE && entity == 0) return new Fx(kind, -tint, x, y, z, a, b, ticks);
            boolean fits = kind == FX_RING || kind == FX_SPIKES || kind == FX_BURST || kind == FX_SLASH || kind == FX_TRAIL;
            return fits && b == 0 ? new Fx(kind, entity, x, y, z, a, tint, ticks) : this;
        }

        /** Рисунок сили: mode - що саме відбувається, what - стихія чи власна навичка, more - друга стихія у злитті; див. client/Essence. */
        public static Fx essence(Entity e, int mode, int what, int more, float size, int ticks) {
            return new Fx(FX_ESSENCE, e.getId(), e.getX(), e.getY(), e.getZ(), size, mode + 10 * what + 1000 * more, ticks);
        }

        /** Те саме, але лишається на місці. */
        public static Fx essence(Vec3d at, int mode, int what, float size, int ticks) {
            return new Fx(FX_ESSENCE, 0, at.x, at.y, at.z, size, mode + 10 * what, ticks);
        }

        public static final int STRIKE = 0, CAST = 1, LINGER = 2, LAND = 3, TURN = 4, RISE = 5, CALL = 6, BLEND = 7, OWN = 8;
        /** Власні навички з рисунком. */
        public static final int SCREAM = 0, SHROUD = 1, CRATER = 2, ROSES = 3, RIFT = 4, UNCHAIN = 5, SOULS = 6, MOON = 7, TWIN = 8, MOUTH = 9, MASTER = 10, BREW = 11;

        /** Ефект, що рухається разом із сутністю. */
        public static Fx on(int kind, Entity e, float a, float b, int ticks) {
            return new Fx(kind, e.getId(), e.getX(), e.getY(), e.getZ(), a, b, ticks);
        }

        public static final Id<Fx> ID = new Id<>(ShadowSelf.id("fx"));
        public static final PacketCodec<RegistryByteBuf, Fx> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.kind);
            b.writeVarInt(v.entity);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.a);
            b.writeFloat(v.b);
            b.writeVarInt(v.ticks);
        }, b -> new Fx(b.readVarInt(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /**
     * Спільний удар. OFFER: who щойно вдарив навичкою what, і left тіків чекає, чи хтось долучиться.
     * DONE: у who разом із with вийшов удар what; left = 1, якщо в самісіньку мить.
     */
    public record Duo(int kind, int who, int what, int with, int left) implements CustomPayload {
        public static final int OFFER = 0, DONE = 1;
        public static final Id<Duo> ID = new Id<>(ShadowSelf.id("duo"));
        public static final PacketCodec<RegistryByteBuf, Duo> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.kind);
            b.writeVarInt(v.who);
            b.writeVarInt(v.what);
            b.writeVarInt(v.with);
            b.writeVarInt(v.left);
        }, b -> new Duo(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Хто в грі «хто з нас не справжній»; порожньо - гру скінчено. fake - це ти. */
    public record Circle(List<Integer> all, boolean fake) implements CustomPayload {
        public static final Id<Circle> ID = new Id<>(ShadowSelf.id("circle"));
        public static final PacketCodec<RegistryByteBuf, Circle> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.all.size());
            for (int i : v.all) b.writeVarInt(i);
            b.writeBoolean(v.fake);
        }, b -> {
            List<Integer> l = new java.util.ArrayList<>();
            for (int i = b.readVarInt(); i > 0; i--) l.add(b.readVarInt());
            return new Circle(l, b.readBoolean());
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Зв'язка ворога: скільки ударів ще попереду й скільки тіків він потім хапатиме повітря. */
    public record Links(int who, int left, int spent) implements CustomPayload {
        public static final Id<Links> ID = new Id<>(ShadowSelf.id("links"));
        public static final PacketCodec<RegistryByteBuf, Links> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.who);
            b.writeVarInt(v.left);
            b.writeVarInt(v.spent);
        }, b -> new Links(b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Ланцюг між двома; ticks 0 - розірвано. */
    /** Слід на землі. side - ліва чи права нога; life 0 - замести все в радіусі depth. */
    public record Tread(double x, double y, double z, float yaw, int side, float depth, int life) implements CustomPayload {
        public static final Id<Tread> ID = new Id<>(ShadowSelf.id("tread"));
        public static final PacketCodec<RegistryByteBuf, Tread> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.yaw);
            b.writeByte(v.side);
            b.writeFloat(v.depth);
            b.writeVarInt(v.life);
        }, b -> new Tread(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readByte(), b.readFloat(), b.readVarInt()));

        public Vec3d at() {
            return new Vec3d(x, y, z);
        }

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Бій бестіаріїв: що триває, скільки лишилось, де коло й що в кожного боку. side - який бік мій, -1 - лише дивлюсь; won - хто переміг. */
    public record Bout(int stage, int left, double x, double y, double z, float yaw, int side, int won, List<Side> sides) implements CustomPayload {
        public record Side(net.minecraft.text.Text name, boolean ready, int energy, int rage, boolean guard, boolean stun, int on, int body, List<Integer> team, List<Integer> hp) {
        }

        public static final Id<Bout> ID = new Id<>(ShadowSelf.id("bout"));
        public static final PacketCodec<RegistryByteBuf, Bout> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.stage);
            b.writeVarInt(v.left);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.yaw);
            b.writeVarInt(v.side + 1);
            b.writeVarInt(v.won + 1);
            for (Side s : v.sides) {
                net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.encode(b, s.name);
                b.writeByte((s.ready ? 1 : 0) | (s.guard ? 2 : 0) | (s.stun ? 4 : 0));
                b.writeVarInt(s.energy);
                b.writeVarInt(s.rage);
                b.writeVarInt(s.on);
                b.writeVarInt(s.body);
                b.writeVarInt(s.team.size());
                for (int i : s.team) b.writeVarInt(i);
                for (int i : s.hp) b.writeVarInt(i);
            }
        }, b -> {
            int stage = b.readVarInt(), left = b.readVarInt();
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            float yaw = b.readFloat();
            int side = b.readVarInt() - 1, won = b.readVarInt() - 1;
            List<Side> two = new java.util.ArrayList<>();
            for (int i = 0; i < 2; i++) {
                net.minecraft.text.Text name = net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.decode(b);
                int bits = b.readByte(), energy = b.readVarInt(), rage = b.readVarInt(), on = b.readVarInt(), body = b.readVarInt(), n = b.readVarInt();
                List<Integer> team = new java.util.ArrayList<>(), hp = new java.util.ArrayList<>();
                for (int j = 0; j < n; j++) team.add(b.readVarInt());
                for (int j = 0; j < n; j++) hp.add(b.readVarInt());
                two.add(new Side(name, (bits & 1) != 0, energy, rage, (bits & 2) != 0, (bits & 4) != 0, on, body, team, hp));
            }
            return new Bout(stage, left, x, y, z, yaw, side, won, two);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Що гравець хоче від бою бестіаріїв; див. {@link ua.shadowself.Bout#hears}. */
    public record Corner(int what, List<Integer> list) implements CustomPayload {
        public static final Id<Corner> ID = new Id<>(ShadowSelf.id("corner"));
        public static final PacketCodec<RegistryByteBuf, Corner> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.what);
            b.writeVarInt(v.list.size());
            for (int i : v.list) b.writeVarInt(i);
        }, b -> {
            int what = b.readVarInt();
            List<Integer> l = new java.util.ArrayList<>();
            for (int i = Math.min(8, b.readVarInt()); i > 0; i--) l.add(b.readVarInt());
            return new Corner(what, l);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Тріщини на кризі: що це (див. {@link Rime}), де, який завбільшки, у який бік, за скільки тіків, і зерно, щоб у всіх однакові. */
    public record Crack(int kind, double x, double y, double z, float r, float yaw, int ticks, int seed) implements CustomPayload {
        public static final Id<Crack> ID = new Id<>(ShadowSelf.id("crack"));
        public static final PacketCodec<RegistryByteBuf, Crack> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.kind);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.r);
            b.writeFloat(v.yaw);
            b.writeVarInt(v.ticks);
            b.writeVarInt(v.seed);
        }, b -> new Crack(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Кинув кості: хто, куди вони котяться і що випало на кожній. */
    public record Roll(int who, double x, double y, double z, float yaw, int a, int b, int seed) implements CustomPayload {
        public static final Id<Roll> ID = new Id<>(ShadowSelf.id("roll"));
        public static final PacketCodec<RegistryByteBuf, Roll> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.who);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.yaw);
            b.writeByte(v.a);
            b.writeByte(v.b);
            b.writeVarInt(v.seed);
        }, b -> new Roll(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readByte(), b.readByte(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Що випало на білій і на чорній і на скільки; -1 - знову все як завжди. */
    public record Rule(int rule, int twist, int ticks) implements CustomPayload {
        public static final Id<Rule> ID = new Id<>(ShadowSelf.id("rule"));
        public static final PacketCodec<RegistryByteBuf, Rule> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeByte(v.rule);
            b.writeByte(v.twist);
            b.writeVarInt(v.ticks);
        }, b -> new Rule(b.readByte(), b.readByte(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Кого шукає компас і де той зараз; порожнє ім'я - нікого. */
    /** Що саме тоне чи виринає на спині Риби-острова: стани блоків, клітинки й номери станів. */
    public record Cargo(int fish, int[] states, int[] cells, int[] ids) implements CustomPayload {
        public static final Id<Cargo> ID = new Id<>(ShadowSelf.id("isle_cargo"));
        public static final PacketCodec<RegistryByteBuf, Cargo> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.fish);
            b.writeIntArray(v.states);
            b.writeIntArray(v.cells);
            b.writeIntArray(v.ids);
        }, b -> new Cargo(b.readVarInt(), b.readIntArray(), b.readIntArray(), b.readIntArray()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record Grudge(String name, double x, double y, double z, boolean here) implements CustomPayload {
        public static final Id<Grudge> ID = new Id<>(ShadowSelf.id("grudge_foe"));
        public static final PacketCodec<RegistryByteBuf, Grudge> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeString(v.name);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeBoolean(v.here);
        }, b -> new Grudge(b.readString(), b.readDouble(), b.readDouble(), b.readDouble(), b.readBoolean()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Небесна подія й тік, з якого вона почалася; -1 - скінчилась. */
    public record Omened(int which, long start) implements CustomPayload {
        public static final Id<Omened> ID = new Id<>(ShadowSelf.id("omen"));
        public static final PacketCodec<RegistryByteBuf, Omened> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeByte(v.which);
            b.writeLong(v.start);
        }, b -> new Omened(b.readByte(), b.readLong()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Стовп місячного світла: спершу warn тіків світлішає земля, тоді він б'є й тримається life. */
    public record Moonbeam(double x, double y, double z, float r, int warn, int life) implements CustomPayload {
        public static final Id<Moonbeam> ID = new Id<>(ShadowSelf.id("moonbeam"));
        public static final PacketCodec<RegistryByteBuf, Moonbeam> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.r);
            b.writeVarInt(v.warn);
            b.writeVarInt(v.life);
        }, b -> new Moonbeam(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** У котрих речей зараз є ніжки. */
    public record Legs(int[] ids) implements CustomPayload {
        public static final Id<Legs> ID = new Id<>(ShadowSelf.id("legs"));
        public static final PacketCodec<RegistryByteBuf, Legs> CODEC = CustomPayload.codecOf((v, b) -> b.writeIntArray(v.ids), b -> new Legs(b.readIntArray()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Коло на землі: звідки й доки розходиться, у який бік і наскільки широко, яким кольором. */
    public record Ripple(double x, double y, double z, float from, float to, float yaw, float arc, int life, int hue) implements CustomPayload {
        public static final Id<Ripple> ID = new Id<>(ShadowSelf.id("ripple"));
        public static final PacketCodec<RegistryByteBuf, Ripple> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.from);
            b.writeFloat(v.to);
            b.writeFloat(v.yaw);
            b.writeFloat(v.arc);
            b.writeVarInt(v.life);
            b.writeInt(v.hue);
        }, b -> new Ripple(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Де зараз друг: туди тягнеться тінь того, хто тримає половинку скла. */
    public record Way(double x, double y, double z, int ticks) implements CustomPayload {
        public static final Id<Way> ID = new Id<>(ShadowSelf.id("way"));
        public static final PacketCodec<RegistryByteBuf, Way> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeVarInt(v.ticks);
        }, b -> new Way(b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record Bond(int one, int two, int hue, int ticks) implements CustomPayload {
        public static final Id<Bond> ID = new Id<>(ShadowSelf.id("bond"));
        public static final PacketCodec<RegistryByteBuf, Bond> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.one);
            b.writeVarInt(v.two);
            b.writeInt(v.hue);
            b.writeVarInt(v.ticks);
        }, b -> new Bond(b.readVarInt(), b.readVarInt(), b.readInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Чиясь тінь робить не те, що тіло. soon більше нуля - попередження самому підміненому, що от-от. */
    public record Tell(int who, int what, int soon, int ticks) implements CustomPayload {
        public static final Id<Tell> ID = new Id<>(ShadowSelf.id("tell"));
        public static final PacketCodec<RegistryByteBuf, Tell> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.who);
            b.writeVarInt(v.what);
            b.writeVarInt(v.soon);
            b.writeVarInt(v.ticks);
        }, b -> new Tell(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Бестіарій: кого вже бачив, по біту на кожного, і скількох здолав. */
    public record Beasts(long seen, List<Integer> kills) implements CustomPayload {
        public static final Id<Beasts> ID = new Id<>(ShadowSelf.id("beasts"));
        public static final PacketCodec<RegistryByteBuf, Beasts> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeLong(v.seen);
            b.writeVarInt(v.kills.size());
            for (int i : v.kills) b.writeVarInt(i);
        }, b -> {
            long seen = b.readLong();
            List<Integer> l = new java.util.ArrayList<>();
            for (int i = b.readVarInt(); i > 0; i--) l.add(b.readVarInt());
            return new Beasts(seen, l);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Наскільки моторошно можна цьому гравцеві. */
    public record Nerve(int value) implements CustomPayload {
        public static final Id<Nerve> ID = new Id<>(ShadowSelf.id("nerve"));
        public static final PacketCodec<RegistryByteBuf, Nerve> CODEC = CustomPayload.codecOf((v, b) -> b.writeVarInt(v.value), b -> new Nerve(b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Запитання від іншого гравця: kind - про що, words - самі слова; ticks 0 - уже не питає. */
    public record Ask(int kind, net.minecraft.text.Text words, int ticks) implements CustomPayload {
        public static final Id<Ask> ID = new Id<>(ShadowSelf.id("ask"));
        public static final PacketCodec<RegistryByteBuf, Ask> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.kind);
            net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.encode(b, v.words);
            b.writeVarInt(v.ticks);
        }, b -> new Ask(b.readVarInt(), net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.decode(b), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Нитка між тінями: хто шив, чиї тіні на ній і скільки їй ще триматись; ticks 0 - порвалась. */
    public record Thread(int owner, List<Integer> all, int ticks) implements CustomPayload {
        public static final Id<Thread> ID = new Id<>(ShadowSelf.id("thread"));
        public static final PacketCodec<RegistryByteBuf, Thread> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.owner);
            b.writeVarInt(v.all.size());
            for (int i : v.all) b.writeVarInt(i);
            b.writeVarInt(v.ticks);
        }, b -> {
            int owner = b.readVarInt(), n = b.readVarInt();
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < n; i++) all.add(b.readVarInt());
            return new Thread(owner, all, b.readVarInt());
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Жива мапа розгорнулась або згорнулась. */
    public record Chart(Relief.Spot spot, boolean on) implements CustomPayload {
        public static final Id<Chart> ID = new Id<>(ShadowSelf.id("chart"));
        public static final PacketCodec<RegistryByteBuf, Chart> CODEC = CustomPayload.codecOf((v, b) -> {
            Relief.Spot s = v.spot;
            b.writeVarInt(s.owner());
            b.writeVec3d(s.at());
            b.writeBlockPos(s.mid());
            b.writeVarInt(s.radius());
            b.writeVarInt(s.base());
            b.writeFloat(s.tall());
            b.writeBoolean(s.deep());
            b.writeBoolean(v.on);
        }, b -> new Chart(new Relief.Spot(b.readVarInt(), b.readVec3d(), b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readBoolean()), b.readBoolean()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Скільки разів ужито навички: which -1 - усі поспіль, інакше лише одна. */
    public record Skillful(List<Integer> points, int which) implements CustomPayload {
        public static final Id<Skillful> ID = new Id<>(ShadowSelf.id("skillful"));
        public static final PacketCodec<RegistryByteBuf, Skillful> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.which + 1);
            b.writeVarInt(v.points.size());
            for (int i : v.points) b.writeVarInt(i);
        }, b -> {
            int which = b.readVarInt() - 1, n = b.readVarInt();
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < n; i++) all.add(b.readVarInt());
            return new Skillful(all, which);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Досвід за завдання: скільки (0 - рівень уже найвищий) і за яке. */
    public record Gain(int xp, String what) implements CustomPayload {
        public static final Id<Gain> ID = new Id<>(ShadowSelf.id("gain"));
        public static final PacketCodec<RegistryByteBuf, Gain> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.xp);
            b.writeString(v.what);
        }, b -> new Gain(b.readVarInt(), b.readString()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Хтось танцює саме цей рух: стільки тіків; звідки брати такт, коли музики немає, кожен екран рахує сам. */
    public record Jig(int entity, int move, int ticks) implements CustomPayload {
        public static final Id<Jig> ID = new Id<>(ShadowSelf.id("jig"));
        public static final PacketCodec<RegistryByteBuf, Jig> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.move);
            b.writeVarInt(v.ticks);
        }, b -> new Jig(b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Позика в завтра: 1 - дві тіні під ногами, 2 - жодної, 0 - усе як завжди; ticks - скільки ще. */
    public record Debt(int entity, int state, int ticks) implements CustomPayload {
        public static final Id<Debt> ID = new Id<>(ShadowSelf.id("debt"));
        public static final PacketCodec<RegistryByteBuf, Debt> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.state);
            b.writeVarInt(v.ticks);
        }, b -> new Debt(b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Сонний параліч: 0 - минулося, 1 - лежиш і не ворухнешся, 2 - вона на грудях, 3 - залазить; part - наскільки вже пручаєшся, від 0 до 100. */
    public record Palsy(int stage, int ticks, int part) implements CustomPayload {
        public static final Id<Palsy> ID = new Id<>(ShadowSelf.id("palsy"));
        public static final PacketCodec<RegistryByteBuf, Palsy> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.stage);
            b.writeVarInt(v.ticks);
            b.writeVarInt(v.part);
        }, b -> new Palsy(b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Хованки: 0 - немає, 1 - лічиш із заплющеними очима, 2 - шукаєш; знайдено, усіх, скільки тіків лишилось. */
    public record Seek(int stage, int found, int all, int ticks) implements CustomPayload {
        public static final Id<Seek> ID = new Id<>(ShadowSelf.id("seek"));
        public static final PacketCodec<RegistryByteBuf, Seek> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.stage);
            b.writeVarInt(v.found);
            b.writeVarInt(v.all);
            b.writeVarInt(v.ticks);
        }, b -> new Seek(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Які голоси тінь уже знає і котрий був останній. */
    public record Choir(int known, int last) implements CustomPayload {
        public static final Id<Choir> ID = new Id<>(ShadowSelf.id("choir"));
        public static final PacketCodec<RegistryByteBuf, Choir> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.known);
            b.writeVarInt(v.last);
        }, b -> new Choir(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Сказати чужим голосом; -1 - останнім. */
    public record Speak(int voice) implements CustomPayload {
        public static final Id<Speak> ID = new Id<>(ShadowSelf.id("speak"));
        public static final PacketCodec<RegistryByteBuf, Speak> CODEC = CustomPayload.codecOf((v, b) -> b.writeVarInt(v.voice + 1), b -> new Speak(b.readVarInt() - 1));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Чия тінь і в кого до світанку; borrower 0 - селянин далеко, ticks 0 - уже вернулась. */
    public record Loan(int owner, int borrower, int ticks, String name) implements CustomPayload {
        public static final Id<Loan> ID = new Id<>(ShadowSelf.id("loan"));
        public static final PacketCodec<RegistryByteBuf, Loan> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.owner);
            b.writeVarInt(v.borrower);
            b.writeVarInt(v.ticks);
            b.writeString(v.name);
        }, b -> new Loan(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readString()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Хід на шахівниці; менше нуля - просто сісти. */
    public record Ply(int table, int move) implements CustomPayload {
        public static final Id<Ply> ID = new Id<>(ShadowSelf.id("ply"));
        public static final PacketCodec<RegistryByteBuf, Ply> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.table);
            b.writeVarInt(v.move + 1);
        }, b -> new Ply(b.readVarInt(), b.readVarInt() - 1));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Скільки вогнів зараз у животі чиєїсь тіні. */
    public record Belly(int owner, int lights) implements CustomPayload {
        public static final Id<Belly> ID = new Id<>(ShadowSelf.id("belly"));
        public static final PacketCodec<RegistryByteBuf, Belly> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.owner);
            b.writeVarInt(v.lights);
        }, b -> new Belly(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Нитки від руки до ляльки натягнуто чи обрізано. */
    public record Strings(int owner, int doll, boolean on) implements CustomPayload {
        public static final Id<Strings> ID = new Id<>(ShadowSelf.id("strings"));
        public static final PacketCodec<RegistryByteBuf, Strings> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.owner);
            b.writeVarInt(v.doll);
            b.writeBoolean(v.on);
        }, b -> new Strings(b.readVarInt(), b.readVarInt(), b.readBoolean()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Яка погода лежить у кишені. */
    public record Pocketed(int kind) implements CustomPayload {
        public static final Id<Pocketed> ID = new Id<>(ShadowSelf.id("pocketed"));
        public static final PacketCodec<RegistryByteBuf, Pocketed> CODEC = CustomPayload.codecOf((v, b) -> b.writeVarInt(v.kind), b -> new Pocketed(b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Двоє пліткують: їхні тіні зливаються. */
    public record Whispers(int one, int two, int ticks) implements CustomPayload {
        public static final Id<Whispers> ID = new Id<>(ShadowSelf.id("whispers"));
        public static final PacketCodec<RegistryByteBuf, Whispers> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.one);
            b.writeVarInt(v.two);
            b.writeVarInt(v.ticks);
        }, b -> new Whispers(b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Мить зупинено: де, хто й на скільки. */
    public record Stop(int owner, Vec3d at, int ticks) implements CustomPayload {
        public static final Id<Stop> ID = new Id<>(ShadowSelf.id("stop"));
        public static final PacketCodec<RegistryByteBuf, Stop> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.owner);
            b.writeVec3d(v.at);
            b.writeVarInt(v.ticks);
        }, b -> new Stop(b.readVarInt(), b.readVec3d(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Випущена хмара; in - навпаки, небо стікає в тінь. */
    public record Cloud(int id, Vec3d at, int kind, float wide, int ticks, boolean in) implements CustomPayload {
        public static final Id<Cloud> ID = new Id<>(ShadowSelf.id("cloud"));
        public static final PacketCodec<RegistryByteBuf, Cloud> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.id);
            b.writeVec3d(v.at);
            b.writeVarInt(v.kind);
            b.writeFloat(v.wide);
            b.writeVarInt(v.ticks);
            b.writeBoolean(v.in);
        }, b -> new Cloud(b.readVarInt(), b.readVec3d(), b.readVarInt(), b.readFloat(), b.readVarInt(), b.readBoolean()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Де відкрився розлом; wave менше нуля - його вже немає. */
    public record Rift(BlockPos pos, int wave) implements CustomPayload {
        public static final Id<Rift> ID = new Id<>(ShadowSelf.id("rift"));
        public static final PacketCodec<RegistryByteBuf, Rift> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeBlockPos(v.pos);
            b.writeVarInt(v.wave + 1);
        }, b -> new Rift(b.readBlockPos(), b.readVarInt() - 1));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record Mark(BlockPos pos, int color) {
    }

    /** Знахідки розвідника, які клієнт підсвічує крізь стіни. */
    /** Пройдені кроки шляху, по біту на кожен. */
    public record Steps(long done, long more, long far, long last) implements CustomPayload {
        public static final Id<Steps> ID = new Id<>(ShadowSelf.id("steps"));
        public static final PacketCodec<RegistryByteBuf, Steps> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeLong(v.done);
            b.writeLong(v.more);
            b.writeLong(v.far);
            b.writeLong(v.last);
        }, b -> new Steps(b.readLong(), b.readLong(), b.readLong(), b.readLong()));

        @Override
        public Id<Steps> getId() {
            return ID;
        }
    }

    /**
     * Справа, що триває просто зараз: донести тіло, наздогнати чужу тінь, догратися уві сні.
     * kind - яка (0 - жодної), left і total - тіки, got і need - скільки зроблено, body - сутність, довкола якої все, x y z - куди йти.
     */
    public record Quest(int kind, int left, int total, int got, int need, int body, double x, double y, double z) implements CustomPayload {
        public static final int CARRY_BED = 1, CARRY_LIGHT = 2, CARRY_RAY = 3, DRAGON = 4, MAN = 5, TOWER = 6, WOLF = 7, CHILD = 8,
                GIANT = 9, ORES = 10, RINGS = 11, CROWD = 12, CHASE = 13, NIGHTMARE = 14, WHO = 15, FAKE = 16, BURDEN = 17, ROOTS = 18, FELL = 19;
        public static final Quest NONE = new Quest(0, 0, 0, 0, 0, 0, 0, 0, 0);
        public static final Id<Quest> ID = new Id<>(ShadowSelf.id("quest"));
        public static final PacketCodec<RegistryByteBuf, Quest> CODEC = CustomPayload.codecOf((v, b) -> {
            for (int i : new int[]{v.kind, v.left, v.total, v.got, v.need, v.body}) b.writeVarInt(i);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
        }, b -> new Quest(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble()));

        /** Чи є куди йти. */
        public boolean aims() {
            return y > -1000 && (x != 0 || y != 0 || z != 0);
        }

        @Override
        public Id<Quest> getId() {
            return ID;
        }
    }

    /** Тінь відповідає на сказане: слова готові, їх лише показати її голосом. */
    public record Reply(net.minecraft.text.Text words, int hue) implements CustomPayload {
        public static final Id<Reply> ID = new Id<>(ShadowSelf.id("reply"));
        public static final PacketCodec<RegistryByteBuf, Reply> CODEC = CustomPayload.codecOf((v, b) -> {
            net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.encode(b, v.words);
            b.writeInt(v.hue);
        }, b -> new Reply(net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.decode(b), b.readInt()));

        @Override
        public Id<Reply> getId() {
            return ID;
        }
    }

    /** Літопис: відкриті й прочитані сторінки, по біту на кожну; fresh - яка відкрилася щойно, або -1. */
    public record Chronicle(long open, long openMore, long read, long readMore, int fresh) implements CustomPayload {
        public static final Id<Chronicle> ID = new Id<>(ShadowSelf.id("chronicle"));
        public static final PacketCodec<RegistryByteBuf, Chronicle> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeLong(v.open);
            b.writeLong(v.openMore);
            b.writeLong(v.read);
            b.writeLong(v.readMore);
            b.writeVarInt(v.fresh + 1);
        }, b -> new Chronicle(b.readLong(), b.readLong(), b.readLong(), b.readLong(), b.readVarInt() - 1));

        @Override
        public Id<Chronicle> getId() {
            return ID;
        }
    }

    /** Сторінки про самого гравця: усі разом (fresh = -1) або одна щойно записана; focus - кого взяти в кадр поруч із героєм. */
    public record Saga(List<ua.shadowself.Saga.Entry> pages, int fresh, Vec3d focus, boolean two) implements CustomPayload {
        public static final Id<Saga> ID = new Id<>(ShadowSelf.id("saga"));
        public static final PacketCodec<RegistryByteBuf, Saga> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.pages.size());
            for (ua.shadowself.Saga.Entry e : v.pages) e.write(b);
            b.writeVarInt(v.fresh + 1);
            b.writeVec3d(v.focus);
            b.writeBoolean(v.two);
        }, b -> {
            int n = b.readVarInt();
            List<ua.shadowself.Saga.Entry> list = new ArrayList<>();
            for (int i = 0; i < n; i++) list.add(ua.shadowself.Saga.Entry.read(b));
            return new Saga(list, b.readVarInt() - 1, b.readVec3d(), b.readBoolean());
        });

        @Override
        public Id<Saga> getId() {
            return ID;
        }
    }

    /** Коли сонце чорніє: повний час доби або -1. */
    public record Sun(long start) implements CustomPayload {
        public static final Id<Sun> ID = new Id<>(ShadowSelf.id("sun"));
        public static final PacketCodec<RegistryByteBuf, Sun> CODEC = CustomPayload.codecOf((v, b) -> b.writeLong(v.start), b -> new Sun(b.readLong()));

        @Override
        public Id<Sun> getId() {
            return ID;
        }
    }

    /** Що з ярмаркового краму цей гравець уже взяв, по біту. */
    public record Cram(int taken) implements CustomPayload {
        public static final Id<Cram> ID = new Id<>(ShadowSelf.id("cram"));
        public static final PacketCodec<RegistryByteBuf, Cram> CODEC = CustomPayload.codecOf((v, b) -> b.writeInt(v.taken), b -> new Cram(b.readInt()));

        @Override
        public Id<Cram> getId() {
            return ID;
        }
    }

    /** Що зграя наробила за ніч. */
    public record Tally(List<net.minecraft.item.ItemStack> list, List<Integer> many, int lost) implements CustomPayload {
        public static final Id<Tally> ID = new Id<>(ShadowSelf.id("tally"));
        public static final PacketCodec<RegistryByteBuf, Tally> CODEC = CustomPayload.codecOf((v, b) -> {
            net.minecraft.item.ItemStack.LIST_PACKET_CODEC.encode(b, v.list);
            b.writeCollection(v.many, net.minecraft.network.PacketByteBuf::writeVarInt);
            b.writeVarInt(v.lost);
        }, b -> new Tally(net.minecraft.item.ItemStack.LIST_PACKET_CODEC.decode(b), b.readList(net.minecraft.network.PacketByteBuf::readVarInt), b.readVarInt()));

        @Override
        public Id<Tally> getId() {
            return ID;
        }
    }

    /** Правила світу: що обрано й чи можна це міняти. */
    public record Laws(List<Integer> values, boolean may) implements CustomPayload {
        public static final Id<Laws> ID = new Id<>(ShadowSelf.id("laws"));
        public static final PacketCodec<RegistryByteBuf, Laws> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.values.size());
            for (int i : v.values) b.writeVarInt(i);
            b.writeBoolean(v.may);
        }, b -> {
            List<Integer> all = new java.util.ArrayList<>();
            for (int n = Math.min(64, b.readVarInt()); n > 0; n--) all.add(b.readVarInt());
            return new Laws(all, b.readBoolean());
        });

        @Override
        public Id<Laws> getId() {
            return ID;
        }
    }

    /** Господар світу міняє правило. */
    public record Tune(int rule, int value) implements CustomPayload {
        public static final Id<Tune> ID = new Id<>(ShadowSelf.id("tune"));
        public static final PacketCodec<RegistryByteBuf, Tune> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.rule);
            b.writeVarInt(v.value);
        }, b -> new Tune(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<Tune> getId() {
            return ID;
        }
    }

    /** Імʼя гончої: сервер просить придумати, гравець відповідає. */
    public record Naming(String name) implements CustomPayload {
        public static final Id<Naming> ID = new Id<>(ShadowSelf.id("naming"));
        public static final PacketCodec<RegistryByteBuf, Naming> CODEC = CustomPayload.codecOf((v, b) -> b.writeString(v.name, 64), b -> new Naming(b.readString(64)));

        @Override
        public Id<Naming> getId() {
            return ID;
        }
    }

    /** Що робити зі своєю сторінкою: 0 - прочитано, 1 - вирвати, 2 - записати нову. */
    public record Leaf(int page, int deed) implements CustomPayload {
        public static final Id<Leaf> ID = new Id<>(ShadowSelf.id("leaf"));
        public static final PacketCodec<RegistryByteBuf, Leaf> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.page);
            b.writeVarInt(v.deed);
        }, b -> new Leaf(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<Leaf> getId() {
            return ID;
        }
    }

    /** Пристань Безодні: чиї озерця де, які спогади пройдено й чи було дно. */
    public record Shore(List<Abyss.Well> wells, int memories, int bottom, int friends, int lair, int stage, int depth, boolean paid) implements CustomPayload {
        public static final Id<Shore> ID = new Id<>(ShadowSelf.id("shore"));
        public static final PacketCodec<RegistryByteBuf, Shore> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.wells.size());
            for (Abyss.Well w : v.wells) {
                b.writeIdentifier(w.world());
                b.writeBlockPos(w.pos());
                b.writeString(w.biome());
            }
            b.writeVarInt(v.memories);
            b.writeVarInt(v.bottom);
            b.writeVarInt(v.friends);
            b.writeVarInt(v.lair);
            b.writeVarInt(v.stage);
            b.writeVarInt(v.depth);
            b.writeBoolean(v.paid);
        }, b -> {
            int n = b.readVarInt();
            List<Abyss.Well> list = new ArrayList<>();
            for (int i = 0; i < n; i++) list.add(new Abyss.Well(b.readIdentifier(), b.readBlockPos(), b.readString()));
            return new Shore(list, b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean());
        });

        @Override
        public Id<Shore> getId() {
            return ID;
        }
    }

    /** Щоденна глибина: поверх (0 - спуску немає), рекорд, умови по біту й скільки чого вже зібрано. */
    public record Depth(int floor, int best, int rules, int essence, int matter, int cores, int hearts) implements CustomPayload {
        public static final Id<Depth> ID = new Id<>(ShadowSelf.id("depth"));
        public static final PacketCodec<RegistryByteBuf, Depth> CODEC = CustomPayload.codecOf((v, b) -> {
            for (int i : new int[]{v.floor, v.best, v.rules, v.essence, v.matter, v.cores, v.hearts}) b.writeVarInt(i);
        }, b -> new Depth(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<Depth> getId() {
            return ID;
        }
    }

    /** Рідина змикається над очима: за стільки тіків. */
    public record Dive(int ticks) implements CustomPayload {
        public static final Id<Dive> ID = new Id<>(ShadowSelf.id("dive"));
        public static final PacketCodec<RegistryByteBuf, Dive> CODEC = CustomPayload.codecOf((v, b) -> b.writeVarInt(v.ticks), b -> new Dive(b.readVarInt()));

        @Override
        public Id<Dive> getId() {
            return ID;
        }
    }

    /** Що діється у спогаді: котрий (-1 - жоден), етап і два числа, які кожен спогад розуміє по-своєму. */
    public record Trial(int memory, int stage, int a, int b) implements CustomPayload {
        public static final Id<Trial> ID = new Id<>(ShadowSelf.id("trial"));
        public static final PacketCodec<RegistryByteBuf, Trial> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeInt(v.memory);
            b.writeVarInt(v.stage);
            b.writeVarInt(v.a);
            b.writeVarInt(v.b);
        }, b -> new Trial(b.readInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Id<Trial> getId() {
            return ID;
        }
    }

    /** Хтось заговорив: номер репліки й варіант. */
    public record Voice(int line, int variant) implements CustomPayload {
        public static final Id<Voice> ID = new Id<>(ShadowSelf.id("voice"));
        public static final PacketCodec<RegistryByteBuf, Voice> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.line);
            b.writeVarInt(v.variant);
        }, b -> new Voice(b.readVarInt(), b.readVarInt()));

        @Override
        public Id<Voice> getId() {
            return ID;
        }
    }

    public record Marks(List<Mark> list) implements CustomPayload {
        public static final Id<Marks> ID = new Id<>(ShadowSelf.id("marks"));
        public static final PacketCodec<RegistryByteBuf, Marks> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.list.size());
            for (Mark m : v.list) {
                b.writeBlockPos(m.pos);
                b.writeInt(m.color);
            }
        }, b -> {
            int n = b.readVarInt();
            List<Mark> list = new ArrayList<>();
            for (int i = 0; i < n; i++) list.add(new Mark(b.readBlockPos(), b.readInt()));
            return new Marks(list);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Картина, у яку зайшов гравець: ширина й висота в блоках (0 - вийти негайно), скільки падав найкращого разу (-1 - ще не проходив). */
    public record Easel(String id, net.minecraft.util.Identifier art, int wide, int high, int best, int many) implements CustomPayload {
        public static final Id<Easel> ID = new Id<>(ShadowSelf.id("easel"));
        public static final PacketCodec<RegistryByteBuf, Easel> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeString(v.id);
            b.writeIdentifier(v.art);
            b.writeVarInt(v.wide);
            b.writeVarInt(v.high);
            b.writeVarInt(v.best + 1);
            b.writeVarInt(v.many);
        }, b -> new Easel(b.readString(), b.readIdentifier(), b.readVarInt(), b.readVarInt(), b.readVarInt() - 1, b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Вийшов із картини. */
    public record Leave(boolean won, int falls) implements CustomPayload {
        public static final Id<Leave> ID = new Id<>(ShadowSelf.id("leave_canvas"));
        public static final PacketCodec<RegistryByteBuf, Leave> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeBoolean(v.won);
            b.writeVarInt(v.falls);
        }, b -> new Leave(b.readBoolean(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Картини, яким повернуто барви. */
    public record Gallery(List<String> done) implements CustomPayload {
        public static final Id<Gallery> ID = new Id<>(ShadowSelf.id("gallery"));
        public static final PacketCodec<RegistryByteBuf, Gallery> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.done.size());
            for (String s : v.done) b.writeString(s);
        }, b -> {
            int n = b.readVarInt();
            List<String> list = new ArrayList<>();
            for (int i = 0; i < n; i++) list.add(b.readString());
            return new Gallery(list);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Поруч грає платівка: де, яка, що саме звучить і скільки тіків уже; порожня назва - тиша. */
    public record Song(BlockPos at, String id, net.minecraft.util.Identifier sound, int ticks) implements CustomPayload {
        public static final Id<Song> ID = new Id<>(ShadowSelf.id("song"));
        public static final PacketCodec<RegistryByteBuf, Song> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeBlockPos(v.at);
            b.writeString(v.id);
            b.writeIdentifier(v.sound);
            b.writeVarInt(v.ticks);
        }, b -> new Song(b.readBlockPos(), b.readString(), b.readIdentifier(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Ким зараз є гравець; порожньо - собою. */
    public record Shape(int entity, String type) implements CustomPayload {
        public static final Id<Shape> ID = new Id<>(ShadowSelf.id("shape"));
        public static final PacketCodec<RegistryByteBuf, Shape> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeString(v.type);
        }, b -> new Shape(b.readVarInt(), b.readString()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }

        public net.minecraft.entity.EntityType<?> shape() {
            return ua.shadowself.Morph.type(type);
        }
    }

    /** Подоби гравців на клієнті, ключ - id сутності. */
    public static final Map<Integer, Shape> SHAPES = new ConcurrentHashMap<>();

    /** Кого вже здолано й скільки разів; last - ким був востаннє. */
    public record Shapes(List<String> types, List<Integer> kills, String last) implements CustomPayload {
        public static final Id<Shapes> ID = new Id<>(ShadowSelf.id("shapes"));
        public static final PacketCodec<RegistryByteBuf, Shapes> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.types.size());
            for (int i = 0; i < v.types.size(); i++) {
                b.writeString(v.types.get(i));
                b.writeVarInt(v.kills.get(i));
            }
            b.writeString(v.last);
        }, b -> {
            int n = b.readVarInt();
            List<String> t = new ArrayList<>();
            List<Integer> k = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                t.add(b.readString());
                k.add(b.readVarInt());
            }
            return new Shapes(t, k, b.readString());
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Стати ним, і саме такого розміру; порожньо - знову собою. */
    public record Become(String type, float size) implements CustomPayload {
        public static final Id<Become> ID = new Id<>(ShadowSelf.id("become"));
        public static final PacketCodec<RegistryByteBuf, Become> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeString(v.type);
            b.writeFloat(v.size);
        }, b -> new Become(b.readString(), b.readFloat()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Силует із памʼяті: хто, що зробив, коли починає рухатись (тіки), на якому кроці це сталося, шлях по пів секунди. */
    public record Ghost(String type, String name, java.util.UUID id, boolean baby, int deed, int start, int beat, BlockPos place, String whom, String victim, net.minecraft.text.Text words, List<float[]> path) {
    }

    /** Тінь показує, що тут було. */
    public record Vision(List<Ghost> all) implements CustomPayload {
        public static final Id<Vision> ID = new Id<>(ShadowSelf.id("vision"));
        public static final PacketCodec<RegistryByteBuf, Vision> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.all.size());
            for (Ghost g : v.all) {
                b.writeString(g.type);
                b.writeString(g.name);
                b.writeBoolean(g.id != null);
                if (g.id != null) b.writeUuid(g.id);
                b.writeBoolean(g.baby);
                b.writeVarInt(g.deed);
                b.writeVarInt(g.start);
                b.writeVarInt(g.beat);
                b.writeBlockPos(g.place);
                b.writeString(g.whom);
                b.writeString(g.victim);
                net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.encode(b, g.words);
                b.writeVarInt(g.path.size());
                for (float[] p : g.path) for (int i = 0; i < 4; i++) b.writeFloat(p[i]);
            }
        }, b -> {
            int n = b.readVarInt();
            List<Ghost> all = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                String type = b.readString(), name = b.readString();
                java.util.UUID id = b.readBoolean() ? b.readUuid() : null;
                boolean baby = b.readBoolean();
                int deed = b.readVarInt(), start = b.readVarInt(), beat = b.readVarInt();
                BlockPos place = b.readBlockPos();
                String whom = b.readString(), victim = b.readString();
                net.minecraft.text.Text words = net.minecraft.text.TextCodecs.REGISTRY_PACKET_CODEC.decode(b);
                int m = b.readVarInt();
                List<float[]> path = new ArrayList<>();
                for (int k = 0; k < m; k++) path.add(new float[]{b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()});
                all.add(new Ghost(type, name, id, baby, deed, start, beat, place, whom, victim, words, path));
            }
            return new Vision(all);
        });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public static void initServer() {
        PayloadTypeRegistry.playS2C().register(Vision.ID, Vision.CODEC);
        PayloadTypeRegistry.playS2C().register(Skillful.ID, Skillful.CODEC);
        PayloadTypeRegistry.playS2C().register(Gain.ID, Gain.CODEC);
        PayloadTypeRegistry.playS2C().register(Jig.ID, Jig.CODEC);
        PayloadTypeRegistry.playS2C().register(Debt.ID, Debt.CODEC);
        PayloadTypeRegistry.playS2C().register(Palsy.ID, Palsy.CODEC);
        PayloadTypeRegistry.playS2C().register(Seek.ID, Seek.CODEC);
        PayloadTypeRegistry.playS2C().register(Duo.ID, Duo.CODEC);
        PayloadTypeRegistry.playS2C().register(Ask.ID, Ask.CODEC);
        PayloadTypeRegistry.playS2C().register(Circle.ID, Circle.CODEC);
        PayloadTypeRegistry.playS2C().register(Tell.ID, Tell.CODEC);
        PayloadTypeRegistry.playS2C().register(Links.ID, Links.CODEC);
        PayloadTypeRegistry.playS2C().register(Bond.ID, Bond.CODEC);
        PayloadTypeRegistry.playS2C().register(Tread.ID, Tread.CODEC);
        PayloadTypeRegistry.playS2C().register(Way.ID, Way.CODEC);
        PayloadTypeRegistry.playS2C().register(Ripple.ID, Ripple.CODEC);
        PayloadTypeRegistry.playS2C().register(Crack.ID, Crack.CODEC);
        PayloadTypeRegistry.playS2C().register(Roll.ID, Roll.CODEC);
        PayloadTypeRegistry.playS2C().register(Rule.ID, Rule.CODEC);
        PayloadTypeRegistry.playS2C().register(Omened.ID, Omened.CODEC);
        PayloadTypeRegistry.playS2C().register(Grudge.ID, Grudge.CODEC);
        PayloadTypeRegistry.playS2C().register(Cargo.ID, Cargo.CODEC);
        PayloadTypeRegistry.playS2C().register(Moonbeam.ID, Moonbeam.CODEC);
        PayloadTypeRegistry.playS2C().register(Legs.ID, Legs.CODEC);
        PayloadTypeRegistry.playS2C().register(Bout.ID, Bout.CODEC);
        PayloadTypeRegistry.playC2S().register(Corner.ID, Corner.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Corner.ID, (m, ctx) -> ua.shadowself.Bout.hears(ctx.player(), m.what(), m.list()));
        PayloadTypeRegistry.playS2C().register(Beasts.ID, Beasts.CODEC);
        PayloadTypeRegistry.playS2C().register(Thread.ID, Thread.CODEC);
        PayloadTypeRegistry.playS2C().register(Chart.ID, Chart.CODEC);
        PayloadTypeRegistry.playS2C().register(Belly.ID, Belly.CODEC);
        PayloadTypeRegistry.playS2C().register(Strings.ID, Strings.CODEC);
        PayloadTypeRegistry.playS2C().register(Pocketed.ID, Pocketed.CODEC);
        PayloadTypeRegistry.playS2C().register(Cloud.ID, Cloud.CODEC);
        PayloadTypeRegistry.playS2C().register(Whispers.ID, Whispers.CODEC);
        PayloadTypeRegistry.playS2C().register(Stop.ID, Stop.CODEC);
        PayloadTypeRegistry.playS2C().register(Loan.ID, Loan.CODEC);
        PayloadTypeRegistry.playS2C().register(Choir.ID, Choir.CODEC);
        PayloadTypeRegistry.playC2S().register(Speak.ID, Speak.CODEC);
        PayloadTypeRegistry.playC2S().register(Ply.ID, Ply.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Ply.ID, (m, ctx) -> ua.shadowself.ChessTable.touch(ctx.player(), m.table(), m.move()));
        ServerPlayNetworking.registerGlobalReceiver(Speak.ID, (m, ctx) -> {
            ServerPlayerEntity p = ctx.player();
            if (p.isAlive() && !p.isSpectator() && !ShadowData.get(p).has(ShadowData.INSIDE | ShadowData.SPIRIT | ShadowData.LENT)) ua.shadowself.Echoes.speak(p, m.voice());
        });
        PayloadTypeRegistry.playS2C().register(Shape.ID, Shape.CODEC);
        PayloadTypeRegistry.playS2C().register(Shapes.ID, Shapes.CODEC);
        PayloadTypeRegistry.playC2S().register(Become.ID, Become.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Become.ID, (m, ctx) -> ua.shadowself.Morph.become(ctx.player(), ShadowData.get(ctx.player()), m.type(), m.size()));
        PayloadTypeRegistry.playS2C().register(Song.ID, Song.CODEC);
        PayloadTypeRegistry.playS2C().register(Easel.ID, Easel.CODEC);
        PayloadTypeRegistry.playS2C().register(Gallery.ID, Gallery.CODEC);
        PayloadTypeRegistry.playC2S().register(Leave.ID, Leave.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Leave.ID, (m, ctx) -> ua.shadowself.Canvas.finish(ctx.player(), m.won(), m.falls()));
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        PayloadTypeRegistry.playC2S().register(Steer.ID, Steer.CODEC);
        PayloadTypeRegistry.playC2S().register(Surface.ID, Surface.CODEC);
        PayloadTypeRegistry.playC2S().register(Ride.ID, Ride.CODEC);
        PayloadTypeRegistry.playC2S().register(Leaf.ID, Leaf.CODEC);
        PayloadTypeRegistry.playS2C().register(Saga.ID, Saga.CODEC);
        PayloadTypeRegistry.playS2C().register(Sun.ID, Sun.CODEC);
        PayloadTypeRegistry.playS2C().register(Cram.ID, Cram.CODEC);
        PayloadTypeRegistry.playS2C().register(Tally.ID, Tally.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.ID, Sync.CODEC);
        PayloadTypeRegistry.playS2C().register(Marks.ID, Marks.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.ID, Fx.CODEC);
        PayloadTypeRegistry.playS2C().register(Limb.ID, Limb.CODEC);
        PayloadTypeRegistry.playS2C().register(Temper.ID, Temper.CODEC);
        PayloadTypeRegistry.playS2C().register(Cooldown.ID, Cooldown.CODEC);
        PayloadTypeRegistry.playS2C().register(Cast.ID, Cast.CODEC);
        PayloadTypeRegistry.playS2C().register(ComboDone.ID, ComboDone.CODEC);
        PayloadTypeRegistry.playS2C().register(Rift.ID, Rift.CODEC);
        PayloadTypeRegistry.playS2C().register(Steps.ID, Steps.CODEC);
        PayloadTypeRegistry.playS2C().register(Chronicle.ID, Chronicle.CODEC);
        PayloadTypeRegistry.playS2C().register(Quest.ID, Quest.CODEC);
        PayloadTypeRegistry.playS2C().register(Reply.ID, Reply.CODEC);
        PayloadTypeRegistry.playS2C().register(Voice.ID, Voice.CODEC);
        PayloadTypeRegistry.playS2C().register(Shore.ID, Shore.CODEC);
        PayloadTypeRegistry.playS2C().register(Dive.ID, Dive.CODEC);
        PayloadTypeRegistry.playS2C().register(Depth.ID, Depth.CODEC);
        PayloadTypeRegistry.playS2C().register(Trial.ID, Trial.CODEC);
        PayloadTypeRegistry.playS2C().register(Naming.ID, Naming.CODEC);
        PayloadTypeRegistry.playS2C().register(Laws.ID, Laws.CODEC);
        PayloadTypeRegistry.playC2S().register(Tune.ID, Tune.CODEC);
        PayloadTypeRegistry.playC2S().register(Nerve.ID, Nerve.CODEC);
        PayloadTypeRegistry.playC2S().register(Naming.ID, Naming.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (m, ctx) -> ShadowLogic.action(ctx.player(), m.action()));
        ServerPlayNetworking.registerGlobalReceiver(Surface.ID, (m, ctx) -> ShadowData.get(ctx.player()).surface = Math.floorMod(m.side(), 7));
        ServerPlayNetworking.registerGlobalReceiver(Nerve.ID, (m, ctx) -> ua.shadowself.Nerve.set(ctx.player(), m.value()));
        ServerPlayNetworking.registerGlobalReceiver(Tune.ID, (m, ctx) -> ua.shadowself.Rules.set(ctx.player(), m.rule(), m.value()));
        ServerPlayNetworking.registerGlobalReceiver(Naming.ID, (m, ctx) -> ua.shadowself.Kennel.call(ctx.player(), m.name()));
        ServerPlayNetworking.registerGlobalReceiver(Leaf.ID, (m, ctx) -> {
            if (m.deed() == 0) ua.shadowself.Saga.read(ctx.player(), m.page());
            else if (m.deed() == 1) ua.shadowself.Saga.tear(ctx.player(), m.page());
            else ua.shadowself.Saga.moment(ctx.player());
        });
        ServerPlayNetworking.registerGlobalReceiver(Ride.ID, (m, ctx) -> {
            if (ctx.player().getVehicle() instanceof ShadowSteed s && ctx.player().getUuid().equals(s.ownerId())) s.report(m.state());
        });
        ServerPlayNetworking.registerGlobalReceiver(Steer.ID, (m, ctx) -> {
            ServerPlayerEntity p = ctx.player();
            if (p.getWorld().getEntityById(m.entity()) instanceof ShadowEntity s && p.getUuid().equals(s.ownerId())) {
                s.steer(p, m.yaw(), m.pitch(), m.keys());
            }
        });
    }
}
