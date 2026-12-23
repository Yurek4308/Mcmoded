package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Пакети між клієнтом і сервером. */
public class Net {
    // Дії гравця
    public static final int SCOUT = 0, RECALL = 1, BIND = 2, FORM = 3, ARMOR = 4, WINGS = 5, MEDITATE = 6,
            SHIELD = 7, FLAP = 8, GUARD = 9, WEAPON_LAST = 10, BIGGER = 11, SMALLER = 12, STOP_CONTROL = 13, SWIMMING = 14, WEAPON = 20;

    // Види ефектів у світі
    public static final int FX_PUDDLE = 0, FX_BIND = 1, FX_BLOCK = 2, FX_RING = 3, FX_SLASH = 4;

    /** Стани гравців на клієнті, ключ - id сутності. */
    public static final Map<Integer, Sync> CLIENT = new ConcurrentHashMap<>();

    public static int flags(Entity e) {
        if (e.getWorld().isClient) {
            Sync s = CLIENT.get(e.getId());
            return s == null ? 0 : s.flags();
        }
        return e instanceof ServerPlayerEntity p ? ShadowData.get(p).flags : 0;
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

    public record Sync(int entity, int flags, int level, int xp, float energy, int shadows, float size) implements CustomPayload {
        public static final Id<Sync> ID = new Id<>(ShadowSelf.id("sync"));
        public static final PacketCodec<RegistryByteBuf, Sync> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.entity);
            b.writeVarInt(v.flags);
            b.writeVarInt(v.level);
            b.writeVarInt(v.xp);
            b.writeFloat(v.energy);
            b.writeVarInt(v.shadows);
            b.writeFloat(v.size);
        }, b -> new Sync(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readVarInt(), b.readFloat()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Ефект у світі. a - розмір або кут, залежно від виду. */
    public record Fx(int kind, int entity, double x, double y, double z, float a, int ticks) implements CustomPayload {
        public static final Id<Fx> ID = new Id<>(ShadowSelf.id("fx"));
        public static final PacketCodec<RegistryByteBuf, Fx> CODEC = CustomPayload.codecOf((v, b) -> {
            b.writeVarInt(v.kind);
            b.writeVarInt(v.entity);
            b.writeDouble(v.x);
            b.writeDouble(v.y);
            b.writeDouble(v.z);
            b.writeFloat(v.a);
            b.writeVarInt(v.ticks);
        }, b -> new Fx(b.readVarInt(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readVarInt()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record Mark(BlockPos pos, int color) {
    }

    /** Знахідки розвідника, які клієнт підсвічує крізь стіни. */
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
        PayloadTypeRegistry.playS2C().register(Sync.ID, Sync.CODEC);
        PayloadTypeRegistry.playS2C().register(Marks.ID, Marks.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.ID, Fx.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (m, ctx) -> ShadowLogic.action(ctx.player(), m.action()));
        ServerPlayNetworking.registerGlobalReceiver(Steer.ID, (m, ctx) -> {
            ServerPlayerEntity p = ctx.player();
            if (p.getWorld().getEntityById(m.entity()) instanceof ShadowEntity s && p.getUuid().equals(s.ownerId())) {
                s.steer(p, m.yaw(), m.pitch(), m.keys());
            }
        });
    }
}
