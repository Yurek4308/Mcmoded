package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleState;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.entity.mob.AbstractPiglinEntity;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.mob.PhantomEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.FoxEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Чужі голоси. Тінь слухає тих, хто поруч, і з часом говорить їхніми голосами: де скажеш, там і пролунає.
 * Моби вірять голосу: одні тікають, інші йдуть на нього, а хтось просто заспокоюється.
 */
public final class Echoes {
    public enum Voice {
        CREEPER(EntityType.CREEPER, 3, SoundEvents.ENTITY_CREEPER_PRIMED, 0.55f, 1.6f),
        WOLF(EntityType.WOLF, 3, SoundEvents.ENTITY_WOLF_HOWL, 1, 2.2f),
        CAT(EntityType.CAT, 3, SoundEvents.ENTITY_CAT_AMBIENT, 1, 1.4f),
        VILLAGER(EntityType.VILLAGER, 3, SoundEvents.ENTITY_VILLAGER_AMBIENT, 0.95f, 1.6f),
        ZOMBIE(EntityType.ZOMBIE, 5, SoundEvents.ENTITY_ZOMBIE_AMBIENT, 0.85f, 1.6f),
        COW(EntityType.COW, 3, SoundEvents.ENTITY_COW_AMBIENT, 0.95f, 1.5f),
        SHEEP(EntityType.SHEEP, 3, SoundEvents.ENTITY_SHEEP_AMBIENT, 0.95f, 1.5f),
        PIG(EntityType.PIG, 3, SoundEvents.ENTITY_PIG_AMBIENT, 0.95f, 1.5f),
        CHICKEN(EntityType.CHICKEN, 3, SoundEvents.ENTITY_CHICKEN_AMBIENT, 0.95f, 1.4f),
        HORSE(EntityType.HORSE, 5, SoundEvents.ENTITY_HORSE_AMBIENT, 0.95f, 1.8f),
        ENDERMAN(EntityType.ENDERMAN, 9, SoundEvents.ENTITY_ENDERMAN_STARE, 0.8f, 1.2f),
        PIGLIN(EntityType.PIGLIN, 9, SoundEvents.ENTITY_PIGLIN_ADMIRING_ITEM, 0.9f, 1.6f),
        GHAST(EntityType.GHAST, 12, SoundEvents.ENTITY_GHAST_SCREAM, 0.7f, 1.8f),
        WARDEN(EntityType.WARDEN, 25, SoundEvents.ENTITY_WARDEN_ROAR, 0.9f, 2.4f);

        public final EntityType<?> who;
        public final int level;
        final SoundEvent sound;
        final float pitch, loud;

        Voice(EntityType<?> who, int level, SoundEvent sound, float pitch, float loud) {
            this.who = who;
            this.level = level;
            this.sound = sound;
            this.pitch = pitch;
            this.loud = loud;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public boolean in(int mask) {
            return (mask & 1 << ordinal()) != 0;
        }
    }

    /** Скільки секунд поруч треба, щоб перейняти голос; навприсядки тінь слухає втричі пильніше. */
    public static final int LISTEN = 24;
    private static final int REST = 50, FAR = 9;

    private static AttachmentType<Integer> known, last;
    private static final Map<UUID, int[]> HEARD = new HashMap<>();
    private static final Map<UUID, Long> READY = new HashMap<>();
    /** Кого яким голосом обдурено й доки: мертві мають за свого, пігліни не чіпають. */
    private static final Map<UUID, long[]> TRUST = new HashMap<>();

    private Echoes() {
    }

    static void init() {
        known = AttachmentRegistry.create(ShadowSelf.id("voices"), b -> b.persistent(Codec.INT).copyOnDeath());
        last = AttachmentRegistry.create(ShadowSelf.id("voice"), b -> b.persistent(Codec.INT).copyOnDeath());
    }

    static void clear() {
        HEARD.clear();
        READY.clear();
        TRUST.clear();
    }

    public static int known(ServerPlayerEntity p) {
        return p.getAttachedOrElse(known, 0);
    }

    static void send(ServerPlayerEntity p) {
        ServerPlayNetworking.send(p, new Net.Choir(known(p), p.getAttachedOrElse(last, 0)));
    }

    // ---- Вчитися ----

    public static void learn(ServerPlayerEntity p, Voice v) {
        int mask = known(p);
        if (v.in(mask)) return;
        p.setAttached(known, mask | 1 << v.ordinal());
        p.setAttached(last, v.ordinal());
        send(p);
        p.sendMessage(net.minecraft.text.Text.translatable("msg.shadowself.voice_learnt", net.minecraft.text.Text.translatable("echo.shadowself." + v.id()), net.minecraft.text.Text.keybind("key.shadowself.voice")).withColor(ShadowSelf.VIOLET), false);
        ShadowLogic.sound(p, ModSounds.COMBO, 0.8f);
        ShadowLogic.task(p, "voice", 0.06f);
        Path.done(p, Path.VOICE);
        Lore.open(p, Lore.Page.VOICE);
        Lore.say(p, Lore.Line.VOICE);
        if (Integer.bitCount(known(p)) >= 10) Path.done(p, Path.ALL_VOICES);
    }

    /** Проковтнута тінь віддає й голос. */
    static void eaten(ServerPlayerEntity p, LivingEntity e) {
        for (Voice v : Voice.values()) if (matches(v, e)) learn(p, v);
    }

    private static boolean matches(Voice v, LivingEntity e) {
        return e.getType() == v.who || v == Voice.ZOMBIE && e instanceof ZombieEntity || v == Voice.CAT && e.getType() == EntityType.OCELOT || v == Voice.VILLAGER && e.getType() == EntityType.WANDERING_TRADER;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 20 != 3 || p.isSpectator()) return;
        int mask = known(p);
        if (Integer.bitCount(mask) == Voice.values().length) return;
        int[] all = HEARD.computeIfAbsent(p.getUuid(), k -> new int[Voice.values().length]);
        List<MobEntity> near = p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(FAR, 5, FAR), e -> e.isAlive() && !e.isSilent());
        for (Voice v : Voice.values()) {
            if (v.in(mask) || d.level < v.level) continue;
            MobEntity who = null;
            for (MobEntity e : near) if (matches(v, e)) who = e;
            if (who == null) continue;
            if (v == Voice.CREEPER) { // мовчун: говорить лише раз, і це треба пережити
                if (who instanceof CreeperEntity c && c.getFuseSpeed() > 0) learn(p, v);
                continue;
            }
            boolean keen = p.isSneaking() || d.has(ShadowData.MEDITATE);
            all[v.ordinal()] += keen ? 3 : 1;
            if (all[v.ordinal()] >= LISTEN) learn(p, v);
            else if (keen) ShadowLogic.say(p, "voice_hears", who.getType().getName(), Math.round(100f * all[v.ordinal()] / LISTEN));
        }
    }

    // ---- Говорити ----

    public static void speak(ServerPlayerEntity p, int which) {
        ShadowData d = ShadowData.get(p);
        int mask = known(p), v0 = which < 0 ? p.getAttachedOrElse(last, 0) : which;
        if (mask == 0) {
            ShadowLogic.say(p, "voice_none");
            return;
        }
        if (v0 >= Voice.values().length || !Voice.values()[v0].in(mask)) v0 = Integer.numberOfTrailingZeros(mask);
        p.setAttached(last, v0);
        long now = p.getWorld().getTime();
        if (now < READY.getOrDefault(p.getUuid(), 0L)) return;
        if (!d.spend(8)) {
            ShadowLogic.say(p, "no_energy");
            return;
        }
        READY.put(p.getUuid(), now + REST);
        Voice v = Voice.values()[v0];
        // Голос лунає там, куди дивишся; навприсядки - просто з тебе
        Vec3d at = p.getPos();
        if (!p.isSneaking() || Sightless.near(p)) { // крадешся повз Сліпого, то голос усе одно лунає там, а не в тебе
            at = p.raycast(8 + d.level * 0.45, 1, false).getPos().subtract(p.getRotationVector().multiply(0.6));
            LivingEntity seen = ShadowLogic.lookTarget(p, p, 8 + d.level * 0.45);
            if (seen != null && seen.squaredDistanceTo(p) < at.squaredDistanceTo(p.getPos())) at = seen.getPos().add(seen.getPos().subtract(p.getPos()).normalize().multiply(-1.6));
        }
        say(p, d, v, at);
    }

    static void say(ServerPlayerEntity p, ShadowData d, Voice v, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        w.playSound(null, at.x, at.y + 1, at.z, v.sound, SoundCategory.PLAYERS, v.loud, v.pitch);
        w.playSound(null, at.x, at.y + 1, at.z, ModSounds.WHISPER, SoundCategory.PLAYERS, 0.5f, 1.3f);
        Net.Fx fx = Net.Fx.essence(at, Net.Fx.OWN, Net.Fx.MOUTH, v == Voice.WARDEN ? 2.4f : 1.3f, 30);
        ShadowLogic.fx(p, fx);
        react(p, d, v, at);
        Lore.open(p, Lore.Page.VOICE);
    }

    private static <T extends MobEntity> List<T> around(ServerPlayerEntity p, Class<T> kind, Vec3d at, double far, Predicate<T> who) {
        return p.getServerWorld().getEntitiesByClass(kind, net.minecraft.util.math.Box.of(at, far * 2, far * 1.2, far * 2), e -> e.isAlive() && !(e instanceof ShadowEntity) && !(e instanceof Calm) && e.getMaxHealth() < 100 && e != p.getVehicle() && who.test(e));
    }

    private static void react(ServerPlayerEntity p, ShadowData d, Voice v, Vec3d at) {
        double far = 12 + d.level * 0.16;
        int fooled = Sightless.voice(p, v, at);
        switch (v) {
            case CREEPER -> fooled += flee(p, around(p, MobEntity.class, at, far, e -> !(e instanceof CreeperEntity) && (e instanceof MerchantEntity || e instanceof AnimalEntity || e instanceof IllagerEntity || e instanceof ZombieEntity || e instanceof AbstractPiglinEntity)), at, 110, 0.75);
            case WOLF -> {
                fooled += flee(p, around(p, MobEntity.class, at, far + 4, e -> e instanceof AbstractSkeletonEntity || e instanceof RabbitEntity || e instanceof FoxEntity || e.getType() == EntityType.SHEEP), at, 130, 0.7);
                fooled += come(p, around(p, WolfEntity.class, at, far + 14, e -> !e.isSitting()), at, 160, 1.2);
            }
            case CAT -> fooled += flee(p, around(p, MobEntity.class, at, far + 2, e -> e instanceof CreeperEntity || e instanceof PhantomEntity || e instanceof RabbitEntity), at, 140, 0.8);
            case VILLAGER -> {
                fooled += come(p, around(p, MobEntity.class, at, far + 8, e -> e instanceof ZombieEntity || e instanceof IllagerEntity || e.getType() == EntityType.VEX), at, 140, 1.1);
                come(p, around(p, MerchantEntity.class, at, far, e -> true), at, 120, 0.6);
            }
            case ZOMBIE -> {
                TRUST.put(p.getUuid(), new long[]{Voice.ZOMBIE.ordinal(), p.getWorld().getTime() + 300});
                fooled += calm(around(p, MobEntity.class, p.getPos(), 32, e -> e.getType().isIn(EntityTypeTags.UNDEAD)), p);
                flee(p, around(p, MobEntity.class, at, far, e -> e instanceof MerchantEntity), at, 100, 0.7);
            }
            case COW, SHEEP, PIG, CHICKEN, HORSE -> {
                Class<? extends MobEntity> kind = v == Voice.HORSE ? AbstractHorseEntity.class : AnimalEntity.class;
                List<? extends MobEntity> own = around(p, kind, at, far + 10, e -> v == Voice.HORSE || e.getType() == v.who);
                fooled += come(p, own, at, 200, 1.25);
                fooled += come(p, around(p, MobEntity.class, at, far, e -> e instanceof WolfEntity w && !w.isTamed() || e instanceof FoxEntity), at, 120, 1.1);
            }
            case ENDERMAN -> {
                List<MobEntity> all = around(p, MobEntity.class, at, far, e -> e instanceof Monster);
                fooled += calm(all, p);
                for (MobEntity e : all) if (!(e instanceof EndermanEntity)) freeze(p, e, at, 46);
            }
            case PIGLIN -> {
                TRUST.put(p.getUuid(), new long[]{Voice.PIGLIN.ordinal(), p.getWorld().getTime() + 400});
                fooled += calm(around(p, MobEntity.class, p.getPos(), 32, e -> e instanceof AbstractPiglinEntity || e.getType() == EntityType.ZOMBIFIED_PIGLIN || e.getType() == EntityType.HOGLIN), p);
            }
            case GHAST -> {
                fooled += calm(around(p, MobEntity.class, p.getPos(), 64, e -> e instanceof GhastEntity || e.getType() == EntityType.BLAZE || e.getType() == EntityType.MAGMA_CUBE), p);
                TRUST.put(p.getUuid(), new long[]{Voice.GHAST.ordinal(), p.getWorld().getTime() + 240});
                fooled += flee(p, around(p, MobEntity.class, at, far, e -> e instanceof AbstractPiglinEntity || e instanceof MerchantEntity), at, 110, 0.8);
            }
            case WARDEN -> {
                fooled += flee(p, around(p, MobEntity.class, at, far + 8, e -> !(e instanceof WardenEntity)), at, 150, 1.25);
                for (MobEntity e : around(p, MobEntity.class, at, far + 8, e -> e instanceof Monster)) e.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.WEAKNESS, 200, 1), p);
            }
        }
        if (fooled > 0) Path.done(p, Path.VOICE_FOOL);
        ShadowLogic.say(p, fooled > 0 ? "voice_works" : "voice_empty", net.minecraft.text.Text.translatable("echo.shadowself." + v.id()), fooled);
    }

    /** Мобові видається, що гравець свій: доки діє голос і доки сам не вдарив. */
    public static boolean fools(MobEntity e, ServerPlayerEntity p) {
        if (TRUST.isEmpty()) return false;
        long[] t = TRUST.get(p.getUuid());
        if (t == null || p.getWorld().getTime() > t[1] || e.getMaxHealth() >= 100) return false;
        if (e.getAttacker() == p || p.age - p.getLastAttackTime() < 100 && p.getLastAttackTime() > 0) return false;
        return switch (Voice.values()[(int) t[0]]) {
            case ZOMBIE -> e.getType().isIn(EntityTypeTags.UNDEAD) && !(e instanceof PhantomEntity);
            case PIGLIN -> e instanceof AbstractPiglinEntity || e.getType() == EntityType.ZOMBIFIED_PIGLIN || e.getType() == EntityType.HOGLIN;
            case GHAST -> e instanceof GhastEntity || e.getType() == EntityType.BLAZE || e.getType() == EntityType.MAGMA_CUBE;
            default -> false;
        };
    }

    // ---- Як моби слухаються ----

    private static void forget(MobEntity e) {
        e.setTarget(null);
        Brain<?> b = e.getBrain();
        b.forget(MemoryModuleType.ATTACK_TARGET);
        b.forget(MemoryModuleType.ANGRY_AT);
        if (e instanceof net.minecraft.entity.mob.Angerable a) a.stopAnger();
    }

    /** Рушити туди: одні ходять за навігацією, інші лише за власною пам'яттю. */
    static void walk(MobEntity e, Vec3d to, double speed) {
        Brain<?> b = e.getBrain();
        if (b.isMemoryInState(MemoryModuleType.WALK_TARGET, MemoryModuleState.REGISTERED)) b.remember(MemoryModuleType.WALK_TARGET, new WalkTarget(to, (float) speed, 1));
        else e.getNavigation().startMovingTo(to.x, to.y, to.z, speed * 1.6);
    }

    private static int task(ServerPlayerEntity p, List<? extends MobEntity> who, int ticks, Consumer<MobEntity> each) {
        ServerWorld w = p.getServerWorld();
        List<MobEntity> all = new ArrayList<>(who);
        ShadowTasks.run(t -> {
            for (MobEntity e : all) if (e.isAlive() && e.getWorld() == w && (t + e.getId()) % 6 == 0) each.accept(e);
            return t < ticks;
        });
        for (MobEntity e : all) each.accept(e);
        return all.size();
    }

    static int flee(ServerPlayerEntity p, List<? extends MobEntity> who, Vec3d from, int ticks, double speed) {
        for (MobEntity e : who) if (e.squaredDistanceTo(from) < 100) e.getWorld().sendEntityStatus(e, (byte) (e instanceof MerchantEntity ? 42 : 0)); // з селянина аж піт котиться
        return task(p, who, ticks, e -> {
            forget(e);
            if (e instanceof CreeperEntity c) c.setFuseSpeed(-1);
            Vec3d way = e.getPos().subtract(from).multiply(1, 0, 1);
            if (way.lengthSquared() > 22 * 22) return;
            double turn = MathHelper.atan2(way.z, way.x) + (e.getId() % 7 - 3) * 0.12;
            Vec3d to = e.getPos().add(Math.cos(turn) * 9, 0, Math.sin(turn) * 9);
            if (e instanceof PathAwareEntity a) {
                Vec3d good = net.minecraft.entity.ai.NoPenaltyTargeting.findFrom(a, 12, 5, from);
                if (good != null && good.squaredDistanceTo(from) > e.squaredDistanceTo(from)) to = good;
            }
            if (e instanceof PhantomEntity) e.setVelocity(way.normalize().multiply(0.6).add(0, 0.25, 0));
            else walk(e, to, speed);
        });
    }

    private static int come(ServerPlayerEntity p, List<? extends MobEntity> who, Vec3d at, int ticks, double speed) {
        return task(p, who, ticks, e -> {
            if (e instanceof Monster) forget(e);
            if (e.squaredDistanceTo(at) > 4) walk(e, at, speed * 0.62);
            e.getLookControl().lookAt(at.x, at.y + 1, at.z);
        });
    }

    private static int calm(List<? extends MobEntity> who, ServerPlayerEntity p) {
        int n = 0;
        for (MobEntity e : who) {
            if (e.getTarget() == p) n++;
            forget(e);
        }
        return n;
    }

    /** Завмер і озирається на голос. */
    private static void freeze(ServerPlayerEntity p, MobEntity e, Vec3d at, int ticks) {
        task(p, List.of(e), ticks, m -> {
            forget(m);
            m.getNavigation().stop();
            m.getLookControl().lookAt(at.x, at.y + 1.2, at.z, 40, 40);
        });
    }

    /** Для перевірки. */
    public static void test(ServerPlayerEntity p, int mask) {
        p.setAttached(known, mask);
        READY.remove(p.getUuid());
        send(p);
    }
}
