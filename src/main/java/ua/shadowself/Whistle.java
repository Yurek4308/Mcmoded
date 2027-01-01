package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Свисток для речей. Усе, що ти впустив чи лишив, коли загинув, відрощує ніжки й приповзає на свист. */
public final class Whistle {
    private record Lost(String world, double x, double y, double z, long when) {
        static final Codec<Lost> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("world").forGetter(Lost::world), Codec.DOUBLE.fieldOf("x").forGetter(Lost::x), Codec.DOUBLE.fieldOf("y").forGetter(Lost::y), Codec.DOUBLE.fieldOf("z").forGetter(Lost::z), Codec.LONG.fieldOf("when").forGetter(Lost::when)).apply(i, Lost::new));
    }

    private static final class Walk {
        final ItemEntity item;
        final UUID to;
        int age, stuck, wait;
        Vec3d was;

        Walk(ItemEntity item, UUID to, int wait) {
            this.item = item;
            this.to = to;
            this.wait = wait;
            was = item.getPos();
        }
    }

    private static final int NEAR = 72;
    private static AttachmentType<Lost> lost;
    private static final Map<UUID, Walk> WALKS = new HashMap<>();
    private static final Map<UUID, Integer> CAME = new HashMap<>();

    public static final Item ITEM = Curios.item("thing_whistle", new Item.Settings().maxCount(1).rarity(Rarity.RARE), 20 * 8, (p, s) -> {
        blow(p);
        return true;
    });

    private Whistle() {
    }

    static void init() {
        lost = AttachmentRegistry.create(ShadowSelf.id("whistle_lost"), a -> a.persistent(Lost.CODEC).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (!(e instanceof ServerPlayerEntity p)) return;
            int n = 0;
            for (ItemEntity i : p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(4), i -> i.age < 3)) {
                i.addCommandTag(tag(p));
                n++;
            }
            if (n > 0) p.setAttached(lost, new Lost(p.getWorld().getRegistryKey().getValue().toString(), p.getX(), p.getY(), p.getZ(), p.getServer().getOverworld().getTime()));
        });
    }

    static void clear() {
        WALKS.clear();
        CAME.clear();
    }

    private static String tag(ServerPlayerEntity p) {
        return "shadowself_lost_" + p.getUuidAsString();
    }

    private static boolean mine(ItemEntity i, ServerPlayerEntity p) {
        return i.isAlive() && !WALKS.containsKey(i.getUuid()) && (i.getOwner() == p || i.getCommandTags().contains(tag(p)));
    }

    /** Скільки речей зараз іде до нього: для перевірки. */
    public static int follow(ServerPlayerEntity p) {
        int n = 0;
        for (Walk a : WALKS.values()) if (a.to.equals(p.getUuid())) n++;
        return n;
    }

    public static boolean walks(Entity e) {
        return WALKS.containsKey(e.getUuid());
    }

    static void blow(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (int i = 0; i < 2; i++) {
            int when = i * 7;
            float pitch = i == 0 ? 1.45f : 1.9f;
            ShadowTasks.run(t -> {
                if (t < when) return true;
                w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BLOCK_NOTE_BLOCK_FLUTE.value(), SoundCategory.PLAYERS, 1.6f, pitch);
                return false;
            });
        }
        Hush.send(w, new Net.Ripple(p.getX(), p.getY(), p.getZ(), 0.4f, 9, 0, 180, 24, 0xFFE2A0));
        CAME.put(p.getUuid(), 0);
        List<ItemEntity> all = w.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(NEAR), i -> mine(i, p));
        all.sort(java.util.Comparator.comparingDouble(i -> i.squaredDistanceTo(p)));
        for (int i = 0; i < all.size(); i++) calls(all.get(i), p, 8 + i * 3);
        Lost at = p.getAttached(lost);
        boolean far = at != null && p.getPos().squaredDistanceTo(at.x, at.y, at.z) > NEAR * NEAR;
        if (at != null && !at.world.equals(w.getRegistryKey().getValue().toString())) ShadowLogic.say(p, all.isEmpty() ? "whistle_world" : "whistle_come", all.size());
        else if (far) fetch(w, p, new Vec3d(at.x, at.y, at.z), all.size());
        else ShadowLogic.say(p, all.isEmpty() ? "whistle_none" : "whistle_come", all.size());
        if (all.isEmpty() && !far) return;
        Path.done(p, Path.WHISTLE);
        Lore.open(p, Lore.Page.WHISTLE);
        Lore.say(p, Lore.Line.WHISTLE);
    }

    private static void calls(ItemEntity i, ServerPlayerEntity p, int wait) {
        WALKS.put(i.getUuid(), new Walk(i, p.getUuid(), wait));
        i.removeCommandTag(tag(p));
        i.setPickupDelay(32767);
        i.setNeverDespawn();
        i.setInvulnerable(true);
        ServerWorld w = (ServerWorld) i.getWorld();
        ShadowLogic.fx(i, Net.Fx.at(Net.FX_PUDDLE, i.getPos(), 0.4f, 0, 14));
        w.playSound(null, i.getX(), i.getY(), i.getZ(), SoundEvents.ENTITY_CHICKEN_STEP, SoundCategory.PLAYERS, 0.5f, 1.8f);
    }

    /** Лишилося далеко: свист розбудить той клапоть світу, а речі пірнуть у тінь і вигулькнуть неподалік. */
    private static void fetch(ServerWorld w, ServerPlayerEntity p, Vec3d at, int near) {
        ChunkPos c = new ChunkPos(BlockPos.ofFloored(at));
        w.getChunkManager().addTicket(ChunkTicketType.PORTAL, c, 3, BlockPos.ofFloored(at));
        ShadowTasks.run(t -> {
            if (p.isRemoved() || p.getWorld() != w) return false;
            if (t < 20 || t % 10 != 0) return true;
            List<ItemEntity> all = w.getEntitiesByClass(ItemEntity.class, Box.of(at, 24, 16, 24), i -> mine(i, p));
            if (all.isEmpty() && t < 120) return true;
            for (int i = 0; i < all.size(); i++) {
                ItemEntity e = all.get(i);
                Vec3d spot = spot(w, p, 15 + i * 0.5, i);
                e.refreshPositionAndAngles(spot.x, spot.y + 0.1, spot.z, 0, 0);
                e.setVelocity(0, 0.2, 0);
                calls(e, p, 4 + i * 3);
            }
            p.removeAttached(lost);
            ShadowLogic.say(p, all.isEmpty() && near == 0 ? "whistle_none" : "whistle_come", all.size() + near);
            return false;
        });
    }

    /** Місце на землі десь довкола, краще за спиною. */
    private static Vec3d spot(ServerWorld w, ServerPlayerEntity p, double r, int i) {
        for (int k = 0; k < 10; k++) {
            double a = Math.toRadians(p.getYaw() + 180 + (k - 5) * 18 + (i % 5 - 2) * 5);
            Vec3d at = Skills.ground(w, p.getPos().add(-Math.sin(a) * r * (1 - k * 0.07), 3, Math.cos(a) * r * (1 - k * 0.07)));
            if (Math.abs(at.y - p.getY()) < 7 && w.getFluidState(BlockPos.ofFloored(at)).isEmpty()) return at;
        }
        return p.getPos();
    }

    static void tick(ServerWorld w) {
        if (WALKS.isEmpty()) return;
        List<Integer> ids = w.getTime() % 10 == 0 ? new ArrayList<>() : null;
        for (Walk a : new ArrayList<>(WALKS.values())) {
            ItemEntity i = a.item;
            if (i.getWorld() != w) continue;
            ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(a.to);
            if (i.isRemoved() || p == null || p.getWorld() != w || !p.isAlive() || ++a.age > 20 * 75) {
                lets(i);
                continue;
            }
            if (ids != null) ids.add(i.getId());
            if (a.wait-- > 0) continue;
            Vec3d to = p.getPos().subtract(i.getPos());
            double far = to.horizontalLength();
            if (far < 1.5 && Math.abs(to.y) < 2.6) {
                arrives(w, i, p);
                continue;
            }
            if (i.isOnGround() || i.isTouchingWater()) { // дріботить, а перед сходинкою підстрибує
                Vec3d dir = to.multiply(1, 0, 1).normalize();
                double k = Math.min(0.34, 0.2 + far * 0.008);
                boolean wall = !w.isSpaceEmpty(i, i.getBoundingBox().offset(dir.multiply(0.45)));
                i.setVelocity(dir.x * k, wall ? 0.46 : 0.13, dir.z * k);
                i.velocityModified = true;
                if (a.age % 6 == 0) w.playSound(null, i.getX(), i.getY(), i.getZ(), SoundEvents.ENTITY_CHICKEN_STEP, SoundCategory.PLAYERS, 0.18f, 1.7f);
            }
            if (a.age % 30 != 0) continue;
            a.stuck = i.getPos().distanceTo(a.was) < 1.3 ? a.stuck + 1 : 0;
            a.was = i.getPos();
            if (a.stuck < 2 && far < 40) continue;
            a.stuck = 0; // стіна чи прірва: пірне й вигулькне ближче
            Vec3d at = spot(w, p, Math.max(3, Math.min(9, far * 0.5)), i.getId());
            ShadowLogic.fx(i, Net.Fx.at(Net.FX_PUDDLE, i.getPos(), 0.5f, 0, 14));
            i.refreshPositionAndAngles(at.x, at.y + 0.1, at.z, 0, 0);
            ShadowLogic.fx(i, Net.Fx.at(Net.FX_PUDDLE, at, 0.5f, 0, 14));
        }
        if (ids == null) return;
        int[] all = ids.stream().mapToInt(Integer::intValue).toArray();
        for (ServerPlayerEntity p : w.getPlayers()) if (ServerPlayNetworking.canSend(p, Net.Legs.ID)) ServerPlayNetworking.send(p, new Net.Legs(all));
    }

    private static void arrives(ServerWorld w, ItemEntity i, ServerPlayerEntity p) {
        WALKS.remove(i.getUuid());
        ItemStack s = i.getStack().copy();
        i.discard();
        p.getInventory().offerOrDrop(s);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4f, 1.2f + 0.05f * Math.min(12, CAME.merge(p.getUuid(), 1, Integer::sum)));
        if (CAME.get(p.getUuid()) == 12) Path.done(p, Path.WHISTLE_ALL);
    }

    private static void lets(ItemEntity i) {
        WALKS.remove(i.getUuid());
        if (i.isRemoved()) return;
        i.setInvulnerable(false);
        i.resetPickupDelay();
    }
}
