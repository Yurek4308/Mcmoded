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
            SHIELD = 7, FLAP = 8, GUARD = 9, WEAPON_LAST = 10, BIGGER = 11, SMALLER = 12, STOP_CONTROL = 13, SWIMMING = 14, POCKET = 15, REBEL = 16, WEAPON_OTHER = 17, WEAPON_NEXT = 18, STEED = 19, WEAPON = 20, AWAKEN = 40, PACK = 50, PACK_FORM = 51, MOVE = 60, STRIKE = 80, SKILL = 100, READ = 500;

    // Види ефектів у світі
    public static final int FX_PUDDLE = 0, FX_BIND = 1, FX_BLOCK = 2, FX_RING = 3, FX_SLASH = 4,
            FX_SPIKES = 5, FX_WAVE = 6, FX_BEAM = 7, FX_BURST = 8, FX_TORNADO = 9, FX_DOME = 10,
            FX_TRAIL = 11, FX_CLAWS = 13, FX_JAWS = 14, FX_COMBO = 15, FX_HIT = 16,
            FX_PARRY = 17, FX_TETHER = 18, FX_MARK = 19, FX_PUNCH = 20, FX_MORPH = 21, FX_AWAKEN = 22, FX_SHOT = 23, FX_DODGE = 24, FX_FINISH = 25, FX_PACK = 26, FX_CHAIN = 27, FX_BOSS = 28, FX_GAZE = 29, FX_FANG = 30, FX_BLAZE = 31, FX_BITE = 32, FX_AIM = 33;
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
    public record Steps(long done) implements CustomPayload {
        public static final Id<Steps> ID = new Id<>(ShadowSelf.id("steps"));
        public static final PacketCodec<RegistryByteBuf, Steps> CODEC = CustomPayload.codecOf((v, b) -> b.writeLong(v.done), b -> new Steps(b.readLong()));

        @Override
        public Id<Steps> getId() {
            return ID;
        }
    }

    /** Літопис: відкриті й прочитані сторінки, по біту на кожну; fresh - яка відкрилася щойно, або -1. */
    public record Chronicle(long open, long read, int fresh) implements CustomPayload {
        public static final Id<Chronicle> ID = new Id<>(ShadowSelf.id("chronicle"));
        public static final PacketCodec<RegistryByteBuf, Chronicle> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeLong(v.open);
            b.writeLong(v.read);
            b.writeVarInt(v.fresh + 1);
        }, b -> new Chronicle(b.readLong(), b.readLong(), b.readVarInt() - 1));

        @Override
        public Id<Chronicle> getId() {
            return ID;
        }
    }

    /** Пристань Безодні: чиї озерця де, які спогади пройдено й чи було дно. */
    public record Shore(List<Abyss.Well> wells, int memories, int bottom) implements CustomPayload {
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
        }, b -> {
            int n = b.readVarInt();
            List<Abyss.Well> list = new ArrayList<>();
            for (int i = 0; i < n; i++) list.add(new Abyss.Well(b.readIdentifier(), b.readBlockPos(), b.readString()));
            return new Shore(list, b.readVarInt(), b.readVarInt());
        });

        @Override
        public Id<Shore> getId() {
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

    public static void initServer() {
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        PayloadTypeRegistry.playC2S().register(Steer.ID, Steer.CODEC);
        PayloadTypeRegistry.playC2S().register(Surface.ID, Surface.CODEC);
        PayloadTypeRegistry.playC2S().register(Ride.ID, Ride.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.ID, Sync.CODEC);
        PayloadTypeRegistry.playS2C().register(Marks.ID, Marks.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.ID, Fx.CODEC);
        PayloadTypeRegistry.playS2C().register(Limb.ID, Limb.CODEC);
        PayloadTypeRegistry.playS2C().register(Cooldown.ID, Cooldown.CODEC);
        PayloadTypeRegistry.playS2C().register(Cast.ID, Cast.CODEC);
        PayloadTypeRegistry.playS2C().register(ComboDone.ID, ComboDone.CODEC);
        PayloadTypeRegistry.playS2C().register(Rift.ID, Rift.CODEC);
        PayloadTypeRegistry.playS2C().register(Steps.ID, Steps.CODEC);
        PayloadTypeRegistry.playS2C().register(Chronicle.ID, Chronicle.CODEC);
        PayloadTypeRegistry.playS2C().register(Voice.ID, Voice.CODEC);
        PayloadTypeRegistry.playS2C().register(Shore.ID, Shore.CODEC);
        PayloadTypeRegistry.playS2C().register(Dive.ID, Dive.CODEC);
        PayloadTypeRegistry.playS2C().register(Trial.ID, Trial.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (m, ctx) -> ShadowLogic.action(ctx.player(), m.action()));
        ServerPlayNetworking.registerGlobalReceiver(Surface.ID, (m, ctx) -> ShadowData.get(ctx.player()).surface = Math.floorMod(m.side(), 7));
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
