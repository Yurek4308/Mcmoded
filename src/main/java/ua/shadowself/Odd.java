package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Чужа тінь. Інколи вдень хтось поруч відкидає не свою тінь: курка драконячу, дерево людську, корова вежу, вівця вовчу, селянин дитячу.
 * Хто помітив і присів на ній, для того починається пригода, у кожної своя.
 */
public final class Odd {
    /** Скільки тіків між чужими тінями: від дванадцяти до двадцяти хвилин. */
    private static final int REST = 14400, MORE = 9600, STAYS = 20 * 300;

    static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("next", -1L).forGetter(d -> d.next), Codec.INT.optionalFieldOf("done", 0).forGetter(d -> d.done)).apply(i, Data::new));
        long next = -1;
        int done;

        Data() {
        }

        private Data(long next, int done) {
            this.next = next;
            this.done = done;
        }
    }

    public static boolean off;
    private static AttachmentType<Data> type;
    private static final Map<UUID, Run> ON = new HashMap<>();

    private Odd() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("odd"), b -> b.persistent(Data.CODEC).initializer(Data::new).copyOnDeath());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> drop(handler.player));
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || hand != Hand.MAIN_HAND || !p.getStackInHand(hand).isEmpty()) return ActionResult.PASS;
            Run r = ON.get(p.getUuid());
            if (r == null || r.begun || r.s.host() != entity) return ActionResult.PASS;
            r.start();
            return ActionResult.SUCCESS;
        });
    }

    static void clear() {
        ON.clear();
    }

    private static Data get(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(type);
    }

    private static void drop(ServerPlayerEntity p) {
        Run r = ON.remove(p.getUuid());
        if (r != null) r.close();
    }

    /** Чи чужа тінь зараз поруч і що з нею: для перевірки. */
    public static String state(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? "none" : r.s.kind() + (r.begun ? " begun t" + r.time + " got " + r.got : " waits");
    }

    /** Для плівок: торкнутися, не присідаючи. */
    public static void touch(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        if (r != null) r.start();
    }

    public static OddShadow shadow(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.s;
    }

    public static Vec3d aim(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.to;
    }

    /** Для перевірки: наступна чужа тінь уже може лягти. */
    public static void hurry(ServerPlayerEntity p, int done) {
        get(p).next = 0;
        get(p).done = done;
    }

    public static int done(ServerPlayerEntity p) {
        return get(p).done;
    }

    /** Для перевірки: ця тінь лягає просто зараз під цим мобом чи на цьому місці. */
    public static OddShadow test(ServerPlayerEntity p, OddShadow.Kind k, Entity host, Vec3d at) {
        drop(p);
        ON.put(p.getUuid(), run(p, k, host, at));
        return shadow(p);
    }

    // ---- Щотіка ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Run r = ON.get(p.getUuid());
        if (r != null) {
            if (r.tick()) return;
            ON.remove(p.getUuid());
            r.close();
            return;
        }
        if (off || p.age % 40 != 7 || d.level < 2 || p.isSpectator() || Carry.of(p) != null) return;
        ServerWorld w = p.getServerWorld();
        Data a = get(p);
        long now = w.getServer().getOverworld().getTime();
        if (a.next < 0 || a.next > now + REST + MORE) a.next = now + 2400 + w.random.nextInt(2400); // перша не забариться
        if (now < a.next || !sunny(w) || p.getAttacker() != null || d.rift != null || p.hasVehicle()) return;
        seek(p, a);
    }

    static boolean sunny(ServerWorld w) {
        long t = w.getTimeOfDay() % 24000;
        return w.getRegistryKey() == World.OVERWORLD && t > 700 && t < 11300 && !w.isRaining() && !Eclipse.dark(w);
    }

    /** Хто поруч годиться; спершу ті, чиєї пригоди ще не було. */
    private static void seek(ServerPlayerEntity p, Data a) {
        ServerWorld w = p.getServerWorld();
        List<Entity> hosts = new ArrayList<>();
        List<OddShadow.Kind> kinds = new ArrayList<>();
        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(26, 8, 26), m -> m.isAlive() && !m.isBaby() && m.isOnGround() && !m.hasVehicle() && m.squaredDistanceTo(p) > 49)) {
            EntityType<?> t = m.getType();
            OddShadow.Kind k = t == EntityType.CHICKEN ? OddShadow.Kind.DRAGON : t == EntityType.COW || t == EntityType.PIG ? OddShadow.Kind.TOWER : t == EntityType.SHEEP ? OddShadow.Kind.WOLF : t == EntityType.VILLAGER ? OddShadow.Kind.CHILD : null;
            if (k == null || !w.isSkyVisible(m.getBlockPos().up()) || !flat(w, m.getPos())) continue;
            hosts.add(m);
            kinds.add(k);
        }
        Vec3d tree = tree(w, p);
        if (tree != null) {
            hosts.add(null);
            kinds.add(OddShadow.Kind.MAN);
        }
        if (kinds.isEmpty()) return;
        int pick = w.random.nextInt(kinds.size());
        for (int i = 0; i < kinds.size(); i++) if ((a.done >> kinds.get(i).ordinal() & 1) == 0) {
            pick = i;
            if (w.random.nextInt(3) == 0) break;
        }
        ON.put(p.getUuid(), run(p, kinds.get(pick), hosts.get(pick), hosts.get(pick) == null ? tree : hosts.get(pick).getPos()));
    }

    /** Довкола має бути рівно: на схилі силует не прочитати. */
    private static boolean flat(ServerWorld w, Vec3d at) {
        int bad = 0;
        for (int i = 0; i < 8; i++) {
            Vec3d f = floor(w, at.add(Vec3d.fromPolar(0, i * 45).multiply(3)), 4, 5);
            if (f == null || Math.abs(f.y - at.y) > 1.2) bad++;
        }
        return bad < 3;
    }

    private static Vec3d tree(ServerWorld w, ServerPlayerEntity p) {
        for (int i = 0; i < 30; i++) {
            BlockPos at = p.getBlockPos().add(w.random.nextInt(44) - 22, 0, w.random.nextInt(44) - 22);
            BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, at).down();
            if (!w.getBlockState(top).isIn(BlockTags.LOGS) || !w.getBlockState(top.up()).isIn(BlockTags.LEAVES)) continue;
            BlockPos low = top;
            while (w.getBlockState(low.down()).isIn(BlockTags.LOGS)) low = low.down();
            if (top.getY() - low.getY() < 2 || !w.getBlockState(low.down()).isIn(BlockTags.DIRT) || Math.abs(low.getY() - p.getY()) > 7) continue;
            Vec3d base = Vec3d.ofBottomCenter(low);
            if (flat(w, base) && base.squaredDistanceTo(p.getPos()) > 36) return base;
        }
        return null;
    }

    /** Земля під точкою: шукає згори донизу; null - там стіна або прірва. */
    static Vec3d floor(ServerWorld w, Vec3d at, int up, int down) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int i = up; i >= -down; i--) {
            m.set(at.x, Math.floor(at.y) + i, at.z);
            net.minecraft.util.shape.VoxelShape s = w.getBlockState(m).getCollisionShape(w, m);
            if (s.isEmpty() || !w.getBlockState(m.up()).getCollisionShape(w, m.up()).isEmpty()) continue;
            return new Vec3d(at.x, m.getY() + s.getMax(net.minecraft.util.math.Direction.Axis.Y), at.z);
        }
        return null;
    }

    private static Run run(ServerPlayerEntity p, OddShadow.Kind k, Entity host, Vec3d at) {
        return switch (k) {
            case DRAGON -> new Dragon(p, host, at);
            case MAN -> new Man(p, host, at);
            case TOWER -> new Tower(p, host, at);
            case WOLF -> new Wolf(p, host, at);
            default -> new Child(p, host, at);
        };
    }

    // ---- Пригода ----

    private abstract static class Run {
        final ServerPlayerEntity p;
        final ServerWorld w;
        final Random random;
        final OddShadow s;
        final int quest, lasts;
        boolean begun, over;
        int age, time, got, need = 1;
        Vec3d to;
        private boolean noticed;

        Run(ServerPlayerEntity p, OddShadow.Kind k, Entity host, Vec3d at, int quest, int lasts) {
            this.p = p;
            this.quest = quest;
            this.lasts = lasts;
            w = p.getServerWorld();
            random = w.random;
            s = OddShadow.cast(w, k, host, at, OddShadow.CAST);
        }

        /** false - скінчилося. */
        final boolean tick() {
            age++;
            if (p.getWorld() != w || !p.isAlive() || over) return false;
            if (!begun) {
                double far = p.squaredDistanceTo(s);
                if (s.isRemoved() || s.state() == OddShadow.GOING || age > STAYS || far > 70 * 70 || !sunny(w) && age > 100) return false;
                if (far < 15 * 15 && !noticed) {
                    noticed = true;
                    Lore.say(p, Lore.Line.ODD);
                    ShadowLogic.sound(s, ModSounds.WHISPER, 0.8f);
                }
                if (far < 6 * 6 && age % 20 == 0) p.sendMessage(Text.translatable("msg.shadowself.odd_near").withColor(ShadowSelf.VIOLET), true);
                if (p.isSneaking() && p.isOnGround() && s.under(p.getPos())) start();
                return true;
            }
            time++;
            play();
            if (time > lasts && !over) lose();
            if (time % 10 == 0) send();
            return !over;
        }

        final void start() {
            if (begun) return;
            begun = true;
            ShadowLogic.sound(s, ModSounds.FLOW_OUT, 0.6f);
            ShadowLogic.sound(s, ModSounds.SOUL, 0.7f);
            ShadowLogic.fx(s, Net.Fx.at(Net.FX_RING, s.getPos(), 3, 0, 14));
            p.sendMessage(Text.translatable("odd.shadowself." + s.kind().id()).withColor(0xE9DDFF), true);
            Lore.open(p, Lore.Page.ODD);
            begin();
            send();
        }

        abstract void begin();

        abstract void play();

        /** Прибрати за собою. */
        void clean() {
        }

        final void send() {
            Vec3d at = to == null ? Vec3d.ZERO : to;
            ServerPlayNetworking.send(p, new Net.Quest(quest, Math.max(0, lasts - time), lasts, got, need, s.getId(), at.x, at.y, at.z));
        }

        final void win(Item[] gifts, int... many) {
            if (over) return;
            over = true;
            for (int i = 0; i < gifts.length; i++) if (many[i] > 0) {
                ItemStack k = new ItemStack(gifts[i], many[i]);
                if (!p.getInventory().insertStack(k)) p.dropItem(k, false);
            }
            Data a = get(p);
            a.done |= 1 << s.kind().ordinal();
            w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.COMBO, SoundCategory.PLAYERS, 0.8f, 1.1f);
            ShadowLogic.puff(p, 14);
            ShadowLogic.addXp(p, ShadowData.get(p), 60);
            Path.done(p, Path.ODD);
            if (a.done == 31) Path.done(p, Path.ALL_ODD);
            p.sendMessage(Text.translatable("odd.shadowself." + s.kind().id() + ".done").withColor(0xFFE9B0), true);
            Lore.say(p, Lore.Line.ODD_DONE);
        }

        final void lose() {
            if (over) return;
            over = true;
            p.sendMessage(Text.translatable("msg.shadowself.odd_gone").withColor(0x9F8CC4), true);
        }

        final void close() {
            if (!s.isRemoved()) s.fade();
            clean();
            Data a = get(p);
            a.next = w.getServer().getOverworld().getTime() + (begun ? REST + random.nextInt(MORE) : REST / 3);
            if (!p.isDisconnected()) ServerPlayNetworking.send(p, Net.Quest.NONE);
        }
    }

    /** Курка з тінню дракона: тінь підхоплює гравця й несе, куди він дивиться. */
    private static final class Dragon extends Run {
        private boolean landing;
        private Vec3d v = Vec3d.ZERO;

        Dragon(ServerPlayerEntity p, Entity host, Vec3d at) {
            super(p, OddShadow.Kind.DRAGON, host, at, Net.Quest.DRAGON, 20 * 45);
            need = 7;
        }

        @Override
        void begin() {
            Entity bird = s.host();
            if (bird instanceof net.minecraft.entity.passive.ChickenEntity c) c.playAmbientSound();
            s.free();
            s.state(OddShadow.FLY);
            s.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
            ShadowData.get(p).set(ShadowData.WINGS, false);
            p.startRiding(s, true);
            w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ENDER_DRAGON_FLAP, SoundCategory.NEUTRAL, 1.6f, 0.7f);
            next();
        }

        /** Наступна іскра: трохи попереду, трохи вбік. */
        private void next() {
            Vec3d from = to == null ? s.getPos().add(0, 14, 0) : to;
            Vec3d a = from.add(Vec3d.fromPolar(0, (to == null ? p.getYaw() : s.getYaw()) + (random.nextFloat() - 0.5f) * 80).multiply(20 + random.nextInt(8))).add(0, random.nextInt(9) - 4, 0);
            double low = w.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(a.x), MathHelper.floor(a.z)) + 7;
            to = new Vec3d(a.x, MathHelper.clamp(a.y, low, low + 22), a.z);
        }

        @Override
        void play() {
            boolean rides = p.getVehicle() == s;
            if (!rides) { // зіскочив сам
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 200, 0, false, false, true));
                if (got >= 3) reward();
                else lose();
                return;
            }
            p.fallDistance = 0;
            s.released |= !p.isSneaking();
            Vec3d look = p.getRotationVector();
            if (time < 26) v = v.lerp(new Vec3d(look.x * 0.2, 0.62, look.z * 0.2), 0.2);
            else if (!landing) v = v.lerp(look.multiply(0.82), 0.12);
            else v = v.lerp(new Vec3d(look.x * 0.3, -0.42, look.z * 0.3), 0.1);
            Vec3d was = s.getPos();
            s.soar(v);
            v = s.getPos().subtract(was).lerp(v, 0.7);
            float want = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
            if (v.horizontalLength() > 0.08) s.setYaw(s.getYaw() + MathHelper.wrapDegrees(want - s.getYaw()) * 0.2f);
            s.setPitch(MathHelper.lerp(0.2f, s.getPitch(), (float) -v.y * 40));
            if (time % 13 == 0) w.playSound(null, s.getX(), s.getY(), s.getZ(), SoundEvents.ENTITY_ENDER_DRAGON_FLAP, SoundCategory.NEUTRAL, 0.7f, 0.9f);
            if (to != null && p.squaredDistanceTo(to) < 3.6 * 3.6) {
                got++;
                w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.CHIME, SoundCategory.PLAYERS, 0.9f, (float) Math.pow(2, new int[]{0, 2, 4, 7, 9, 12, 14}[(got - 1) % 7] / 12.0));
                w.spawnParticles(ModParticles.SPARK, to.x, to.y, to.z, 24, 0.5, 0.5, 0.5, 0.08);
                if (got < need) next();
                else to = null;
                send();
            }
            if (!landing && (got >= need || time > lasts - 140)) {
                landing = true;
                to = null;
                send();
            }
            if (landing) {
                Vec3d f = floor(w, s.getPos(), 0, 2);
                if (s.isOnGround() || s.isTouchingWater() || f != null && s.getY() - f.y < 0.7 || time >= lasts - 2) {
                    p.stopRiding();
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 80, 0, false, false, false));
                    if (got >= 3) reward();
                    else lose();
                }
            }
        }

        private void reward() {
            win(new Item[]{ModItems.ESSENCE, Items.DRAGON_BREATH, ModItems.DARK_MATTER}, got, 1, got >= need ? 2 : 1);
        }

        @Override
        void clean() {
            if (p.getVehicle() == s) p.stopRiding();
        }
    }

    /** Дерево з тінню людини: вона встає, веде за собою й лягає там, де колись щось сховала. */
    private static final class Man extends Run {
        private BlockPos chest;
        private int waits;

        Man(ServerPlayerEntity p, Entity host, Vec3d at) {
            super(p, OddShadow.Kind.MAN, host, at, Net.Quest.MAN, 20 * 150);
        }

        @Override
        void begin() {
            s.state(OddShadow.WALK);
            float yaw = random.nextFloat() * 360;
            for (int i = 0; i < 26 && to == null; i++) {
                Vec3d a = s.getPos().add(Vec3d.fromPolar(0, yaw + i * 47).multiply(40 - i * 0.7));
                if (!w.isChunkLoaded(MathHelper.floor(a.x) >> 4, MathHelper.floor(a.z) >> 4)) continue;
                BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, BlockPos.ofFloored(a));
                BlockState g = w.getBlockState(top.down());
                if (Math.abs(top.getY() - s.getY()) > 14 || !soft(g) || !w.getFluidState(top).isEmpty()) continue;
                to = Vec3d.ofBottomCenter(top);
            }
            if (to == null) to = s.getPos();
        }

        private static boolean soft(BlockState s) {
            return s.isIn(BlockTags.DIRT) || s.isIn(BlockTags.SAND) || s.isOf(Blocks.GRAVEL) || s.isOf(Blocks.SNOW_BLOCK);
        }

        private static boolean loose(BlockState s) {
            return soft(s) || s.isIn(BlockTags.BASE_STONE_OVERWORLD) || s.isOf(Blocks.SANDSTONE);
        }

        @Override
        void play() {
            if (chest != null) { // чекаємо, доки викопає
                if (time % 20 == 0) w.spawnParticles(ModParticles.RISE, chest.getX() + 0.5, to.y + 0.1, chest.getZ() + 0.5, 6, 0.5, 0.05, 0.5, 0.01);
                if (!(w.getBlockEntity(chest) instanceof ChestBlockEntity c) || ChestBlockEntity.getPlayersLookingInChestCount(w, chest) > 0) {
                    win(new Item[0]);
                } else if (c.isEmpty()) win(new Item[0]);
                return;
            }
            Vec3d way = to.subtract(s.getPos()).multiply(1, 0, 1);
            double left = way.length();
            if (left < 0.7) {
                if (++waits == 24) bury();
                return;
            }
            if (p.squaredDistanceTo(s) > 9 * 9) { // озирається й чекає
                if (time % 60 == 0) ShadowLogic.sound(s, ModSounds.WHISPER, 1);
                return;
            }
            Vec3d step = way.normalize().multiply(Math.min(left, 0.2));
            Vec3d at = s.getPos().add(step), f = floor(w, at, 6, 10);
            if (f == null) f = at;
            float want = (float) Math.toDegrees(Math.atan2(-step.x, step.z));
            s.setYaw(s.getYaw() + MathHelper.wrapDegrees(want - s.getYaw()) * 0.15f);
            s.setPosition(f.x, f.y, f.z);
            if (time % 9 == 0) w.spawnParticles(ModParticles.WISP, f.x, f.y + 0.1, f.z, 2, 0.3, 0.02, 0.3, 0);
        }

        private void bury() {
            BlockPos at = BlockPos.ofFloored(to);
            int deep = 1;
            while (deep < 3 && loose(w.getBlockState(at.down(deep + 1)))) deep++;
            BlockPos in = loose(w.getBlockState(at.down(deep))) ? at.down(deep) : at;
            w.setBlockState(in, Blocks.CHEST.getDefaultState());
            if (w.getBlockEntity(in) instanceof ChestBlockEntity c) {
                Object[][] all = {{ModItems.ESSENCE, 3, 7}, {ModItems.DARK_MATTER, 1, 3}, {Items.GOLD_INGOT, 2, 6}, {Items.EMERALD, 1, 4}, {Items.GOLDEN_APPLE, 1, 1}, {Items.EXPERIENCE_BOTTLE, 2, 5}, {Items.NAME_TAG, 1, 1}, {Items.CLOCK, 1, 1}, {Items.DIAMOND, 1, 2}, {Curios.SCRAP, 1, 2}};
                for (Object[] k : all) if (k[0] == ModItems.ESSENCE || random.nextFloat() < 0.55f)
                    c.setStack(random.nextInt(27), new ItemStack((Item) k[0], (int) k[1] + random.nextInt((int) k[2] - (int) k[1] + 1)));
            }
            chest = in;
            s.fade();
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, to, 1.6f, 0, 40));
            w.playSound(null, at, SoundEvents.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.BLOCKS, 1, 0.6f);
            p.sendMessage(Text.translatable("msg.shadowself.odd_dig").withColor(0xFFE9B0), true);
            time = Math.max(time, lasts - 20 * 90);
        }
    }

    /** Корова з тінню вежі: тінь здіймається сходами, а нагорі щось лежить. Сходи тануть знизу. */
    private static final class Tower extends Run {
        private static final int STEPS = 52;
        private final List<ItemEntity> gifts = new ArrayList<>();
        private int built;

        Tower(ServerPlayerEntity p, Entity host, Vec3d at) {
            super(p, OddShadow.Kind.TOWER, host, at, Net.Quest.TOWER, 20 * 50);
        }

        private BlockPos base;

        @Override
        void begin() {
            // Хто на вежі, той не розібʼється, хоч би коли вона розтанула
            ShadowTasks.run(t -> {
                if (p.isRemoved() || p.getWorld() != w || t > 1300) return false;
                if (base != null && t % 10 == 0 && p.getY() > base.getY() + 3 && Math.hypot(p.getX() - base.getX(), p.getZ() - base.getZ()) < 9) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 60, 0, false, false, true));
                return true;
            });
            float[] lie = s.lie(1);
            Vec3d m = s.getPos().add(Vec3d.fromPolar(0, lie[0]).multiply(5));
            Vec3d f = floor(w, m, 4, 6);
            base = BlockPos.ofFloored(f == null ? m : f);
            s.free();
            s.fade();
            to = Vec3d.ofBottomCenter(base.up(STEPS / 2 + 1));
        }

        /** Кільце з дванадцяти клітинок: сходинка за сходинкою вгору. */
        private static final int[][] RING = {{2, -1}, {2, 0}, {2, 1}, {1, 2}, {0, 2}, {-1, 2}, {-2, 1}, {-2, 0}, {-2, -1}, {-1, -2}, {0, -2}, {1, -2}};

        @Override
        void play() {
            for (int k = 0; k < 2 && built < STEPS; k++) {
                int[] c = RING[built % 12];
                BlockPos at = base.add(c[0], built / 2, c[1]);
                int lasts = 20 * 16 + built * 9;
                ShadeStep.put(w, at, built % 2, lasts);
                if (built % 12 % 3 == 2) ShadeStep.put(w, base.add(c[0] > 0 ? 2 : c[0] < 0 ? -2 : c[1] > 0 ? 2 : -2, built / 2, c[1] > 0 ? 2 : c[1] < 0 ? -2 : 2), built % 2, lasts);
                w.spawnParticles(ModParticles.DROP, at.getX() + 0.5, at.getY() + 0.4, at.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.02);
                if (built % 4 == 0) w.playSound(null, at, ModSounds.SPLAT, SoundCategory.BLOCKS, 0.5f, 0.7f + built * 0.012f);
                if (++built == STEPS) roof();
            }
            if (built < STEPS) return;
            if (p.getY() > to.y - 1.2 && p.squaredDistanceTo(to) < 3.4 * 3.4) {
                for (ItemEntity i : gifts) i.discard();
                win(new Item[]{ModItems.CORE, ModItems.DARK_MATTER, ModItems.ESSENCE, Items.EMERALD}, 1, 2, 5, 2 + random.nextInt(3));
            }
        }

        private void roof() {
            int y = STEPS / 2;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) ShadeStep.put(w, base.add(x, y, z), 0, 20 * 16 + STEPS * 9 + 120);
            Item[] all = {ModItems.CORE, ModItems.DARK_MATTER, ModItems.ESSENCE};
            for (int i = 0; i < all.length; i++) {
                ItemEntity e = new ItemEntity(w, to.x + (i - 1) * 0.5, to.y + 0.4, to.z, new ItemStack(all[i]), 0, 0, 0);
                e.setPickupDelayInfinite();
                e.setNoGravity(true);
                e.setGlowing(true);
                w.spawnEntity(e);
                gifts.add(e);
            }
        }

        @Override
        void clean() {
            for (ItemEntity i : gifts) i.discard();
        }
    }

    /** Вівця з тінню вовка: насправді це вовк у її тіні. */
    private static final class Wolf extends Run {
        private LooseShade foe;
        private Entity sheep;

        Wolf(ServerPlayerEntity p, Entity host, Vec3d at) {
            super(p, OddShadow.Kind.WOLF, host, at, Net.Quest.WOLF, 20 * 120);
        }

        @Override
        void begin() {
            sheep = s.host();
            Vec3d at = s.getPos().add(Vec3d.fromPolar(0, s.lie(1)[0]).multiply(2.4)), f = floor(w, at, 3, 4);
            s.free();
            s.fade();
            int level = ShadowData.get(p).level;
            foe = LooseShade.wolf(w, f == null ? s.getPos() : f, 24 + level * 1.4, 3 + level * 0.12);
            foe.setTarget(p);
            ShadowLogic.puddle(foe, 2.4f, 40);
            ShadowLogic.sound(foe, ModSounds.HOUND, 0.8f);
            Skills.after(p, 14, () -> ShadowLogic.sound(foe, ModSounds.HOWL, 0.9f));
        }

        @Override
        void play() {
            if (foe.isRemoved() || !foe.isAlive()) {
                if (foe.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK) {
                    lose();
                    return;
                }
                if (sheep != null && sheep.isAlive()) w.spawnParticles(net.minecraft.particle.ParticleTypes.HEART, sheep.getX(), sheep.getY() + 1.4, sheep.getZ(), 6, 0.4, 0.3, 0.4, 0);
                win(new Item[]{ModItems.CORE, Curios.SCRAP, ModItems.ESSENCE}, 1, 2, 4);
                return;
            }
            to = foe.getPos();
            if (foe.getTarget() == null && time % 20 == 0) foe.setTarget(p);
            if (foe.squaredDistanceTo(p) > 44 * 44) lose();
        }

        @Override
        void clean() {
            if (foe != null && !foe.isRemoved()) foe.home(null);
        }
    }

    /** Селянин із тінню дитини: вона хоче, щоб із нею погралися в доганялки. */
    private static final class Child extends Run {
        private Entity folk;
        private Vec3d run = Vec3d.ZERO;
        private int safe;

        Child(ServerPlayerEntity p, Entity host, Vec3d at) {
            super(p, OddShadow.Kind.CHILD, host, at, Net.Quest.CHILD, 20 * 60);
            need = 3;
        }

        @Override
        void begin() {
            folk = s.host();
            s.free();
            s.state(OddShadow.WALK);
            safe = 20;
            ShadowLogic.sound(s, ModSounds.GIGGLE, 1.2f);
        }

        @Override
        void play() {
            Vec3d off = s.getPos().subtract(p.getPos()).multiply(1, 0, 1);
            double far = off.length();
            safe--;
            if (far < 1.15 && safe <= 0 && Math.abs(p.getY() - s.getY()) < 1.6) {
                got++;
                ShadowLogic.sound(s, ModSounds.GIGGLE, 1.1f + 0.1f * got);
                ShadowLogic.puddle(s, 1, 18);
                w.playSound(null, s.getX(), s.getY(), s.getZ(), ModSounds.CHIME, SoundCategory.NEUTRAL, 0.8f, 0.9f + 0.25f * got);
                if (got >= need) {
                    win(new Item[]{Items.EMERALD, Items.COOKIE, ModItems.ESSENCE}, 3 + random.nextInt(3), 8, 4);
                    if (folk != null && folk.isAlive()) w.sendEntityStatus(folk, net.minecraft.entity.EntityStatuses.ADD_VILLAGER_HAPPY_PARTICLES);
                    return;
                }
                safe = 26;
                run = Vec3d.fromPolar(0, random.nextFloat() * 360).multiply(0.5);
                send();
            }
            // Біжить від гравця, але не далеко від свого селянина; коли відстав - підманює
            Vec3d home = folk == null ? Vec3d.ZERO : folk.getPos().subtract(s.getPos()).multiply(1, 0, 1), want = far > 9 ? off.multiply(-0.03 / Math.max(1, far) * 4) : far < 0.01 ? run : off.normalize().multiply(far < 5 ? 0.262 : 0.12);
            if (home.length() > 14) want = want.add(home.normalize().multiply(0.16));
            double sway = MathHelper.sin(time * 0.13f) * 0.9;
            want = want.rotateY((float) sway);
            run = run.lerp(want, safe > 0 ? 0.06 : 0.2);
            Vec3d at = s.getPos().add(run), f = floor(w, at, 2, 4);
            if (f == null || Math.abs(f.y - s.getY()) > 1.6) {
                run = run.rotateY(1.9f);
                return;
            }
            s.setPosition(f.x, f.y, f.z);
            if (run.length() > 0.03) s.setYaw(s.getYaw() + MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-run.x, run.z)) - s.getYaw()) * 0.25f);
            if (time % 90 == 40) ShadowLogic.sound(s, ModSounds.GIGGLE, 1.2f);
        }
    }
}
