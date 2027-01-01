package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Місяць дивиться. Раз на багато ночей він розплющує око. Хто стоїть просто неба, поки воно відкрите, того позначено.
 * Поки кліпає, можна бігти, і саме тоді з нього падають сльози.
 */
public final class Lune {
    /** Скільки тіків погляду треба, щоб тебе помітили, і скільки падає промінь. */
    private static final int NOTICE = 11, FALLS = 17;

    private static final class Watch {
        int seen, marks, tears, out;
        boolean now;
    }

    private record Tear(ItemEntity item, int[] looks) {
    }

    private static final Map<UUID, Watch> WATCHED = new HashMap<>();
    private static final List<Tear> TEARS = new ArrayList<>();
    private static boolean was, told;

    /** Сльоза місяця: розбив об землю, і дванадцять секунд там місячний круг. Свої в ньому гояться, ворогів видно крізь стіни, і ноги в них важкі. */
    public static final Item TEAR = Curios.item("moon_tear", new Item.Settings().maxCount(16).rarity(Rarity.RARE), 20, (p, s) -> {
        s.decrementUnlessCreative(1, p);
        pool(p, Skills.ground(p.getServerWorld(), p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(1.4)).add(0, 0.6, 0)));
        return true;
    });

    private Lune() {
    }

    /** Річ має зареєструватися, поки світ ще не почався. */
    static void init() {
    }

    static void clear() {
        WATCHED.clear();
        TEARS.clear();
        was = told = false;
    }

    // ---- Око ----

    private static float hash(long i) {
        long h = i * 0x9E3779B97F4A7C15L;
        h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
        return (h >>> 40 & 0xFFFF) / 65536f;
    }

    /** {скільки ще до зміни, відкрите чи ні, скільки вже триває}: для будь-якої миті однаково в усіх. */
    private static int[] turn(long t) {
        long at = 110;
        if (t < at) return new int[]{(int) (at - t), 0, (int) t};
        for (int i = 0; ; i++) {
            int open = 52 + (int) (44 * hash(i * 2 + 5)), shut = 74 + (int) (64 * hash(i * 2 + 6));
            if (t < at + open) return new int[]{(int) (at + open - t), 1, (int) (t - at)};
            at += open;
            if (t < at + shut) return new int[]{(int) (at + shut - t), 0, (int) (t - at)};
            at += shut;
        }
    }

    /** Наскільки розплющене: 0 - спить, 1 - дивиться просто на тебе. */
    public static float lid(World w, float delta) {
        long t = Omen.MOON.age(w);
        if (t < 0 || t > Omen.MOON.length - 60) return 0;
        int[] k = turn(t);
        float in = k[2] + delta, left = k[0] - delta;
        if (k[1] == 1) return MathHelper.clamp(Math.min(in / 7, 1), 0, 1);
        float shut = MathHelper.clamp(1 - in / 5, 0, 1) * (t < 110 ? 0 : 1), stir = left < 18 ? 0.10f * (1 - left / 18) * (0.6f + 0.4f * MathHelper.sin(left * 1.7f)) : 0; // перед тим як глянути, повіка здригається
        return Math.max(shut, stir);
    }

    /** Скільки тіків лишилось до наступного погляду, або, якщо вже дивиться, зі знаком мінус - доки кліпне. */
    public static int next(World w) {
        long t = Omen.MOON.age(w);
        if (t < 0) return 0;
        int[] k = turn(t);
        return k[1] == 1 ? -k[0] : k[0];
    }

    public static boolean looks(World w) {
        return lid(w, 0) > 0.6f;
    }

    /** Чи видно його з неба: ні даху, ні парасолі, ні калюжі. */
    public static boolean bare(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        return p.getWorld().getRegistryKey() == World.OVERWORLD && p.getWorld().isSkyVisible(BlockPos.ofFloored(p.getEyePos())) && !Brolly.over(p) && !d.has(ShadowData.PUDDLE | ShadowData.SPIRIT | ShadowData.INSIDE);
    }

    public static int marks(ServerPlayerEntity p) {
        Watch a = WATCHED.get(p.getUuid());
        return a == null ? 0 : a.marks;
    }

    public static int tears(ServerPlayerEntity p) {
        Watch a = WATCHED.get(p.getUuid());
        return a == null ? 0 : a.tears;
    }

    static void tick(MinecraftServer server) {
        ServerWorld w = server.getOverworld();
        long tod = w.getTimeOfDay() % 24000;
        if (!Omen.MOON.on(w) || tod < 13000 || tod > 23000) {
            if (told) ends(w);
            Omen.MOON.stop(server);
            if (server.getTicks() % 100 == 23 && !Wonder.off && w.getTimeOfDay() / 24000 >= 5 && Omen.MOON.since(server) >= 11 && tod > 13700 && tod < 15600 && !w.isRaining() && w.getMoonPhase() != 4 && !w.getPlayers().isEmpty() && Wonder.may(w.getPlayers().get(0)) && w.random.nextInt(85) == 0) Omen.MOON.begin(server);
            return;
        }
        List<ServerPlayerEntity> all = new ArrayList<>(w.getPlayers());
        if (!told) {
            told = true;
            WATCHED.clear();
            for (ServerPlayerEntity p : all) {
                ShadowLogic.say(p, "lune");
                toll(p, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.5f);
            }
        }
        boolean looks = looks(w);
        if (looks != was) {
            was = looks;
            for (ServerPlayerEntity p : all) toll(p, looks ? SoundEvents.ENTITY_WARDEN_NEARBY_CLOSE : SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, looks ? 0.7f : 0.6f);
            if (looks) fade(w);
            else weeps(w, all);
        }
        for (ServerPlayerEntity p : all) {
            Watch a = WATCHED.computeIfAbsent(p.getUuid(), k -> new Watch());
            if (!p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            boolean bare = bare(p);
            if (bare) {
                a.out++;
                if (a.out == 40) {
                    Lore.open(p, Lore.Page.LUNE);
                    Lore.say(p, Lore.Line.LUNE);
                }
            }
            if (!looks) {
                a.seen = 0;
                a.now = false;
            } else if (bare && !a.now && ++a.seen >= NOTICE) {
                a.now = true;
                mark(w, p, a);
            }
        }
        for (Tear t : new ArrayList<>(TEARS)) {
            ItemEntity i = t.item;
            if (i.isRemoved()) {
                TEARS.remove(t);
                for (ServerPlayerEntity p : all) if (p.squaredDistanceTo(i) < 9 && p.isAlive()) {
                    Watch a = WATCHED.computeIfAbsent(p.getUuid(), k -> new Watch());
                    if (++a.tears == 5) Path.done(p, Path.LUNE_TEARS);
                    p.playSoundToPlayer(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1, 1.3f);
                    break;
                }
                continue;
            }
            if (!i.isOnGround()) i.setVelocity(i.getVelocity().multiply(0.4, 1, 0.4).withAxis(net.minecraft.util.math.Direction.Axis.Y, -0.42)); // падає рівно, мов крапля воску
            if (i.age % 4 == 0) w.spawnParticles(ModParticles.RISE, i.getX(), i.getY() + 0.3, i.getZ(), 1, 0.05, 0.05, 0.05, 0.005);
        }
    }

    private static void toll(ServerPlayerEntity p, SoundEvent s, float pitch) {
        p.playSoundToPlayer(s, SoundCategory.AMBIENT, 1, pitch);
    }

    /** Помітило. Спершу лише знак, а далі щоразу боляче. */
    private static void mark(ServerWorld w, ServerPlayerEntity p, Watch a) {
        a.marks++;
        ShadowLogic.say(p, a.marks == 1 ? "lune_mark" : a.marks == 2 ? "lune_mark2" : "lune_mark3");
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 25, 0, false, false));
        toll(p, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 0.7f);
        for (HostileEntity m : w.getEntitiesByClass(HostileEntity.class, p.getBoundingBox().expand(40, 20, 40), m -> m.isAlive() && m.getMaxHealth() < 100)) { // усім довкола видно, на кого показало
            m.setTarget(p);
            m.getNavigation().startMovingTo(p, 1.1);
        }
        int n = Math.min(4, a.marks);
        ShadowTasks.run(t -> {
            if (p.isRemoved() || !p.isAlive() || p.getWorld() != w) return false;
            if (t % 11 != 0) return true;
            strike(w, Skills.ground(w, Blows.ahead(p, t == 0 ? 5 : 9).add(0, 0.6, 0)), 3 + 2.2f * n);
            return t / 11 + 1 < n;
        });
        if (a.marks != 2 && a.marks != 4) return;
        for (int i = 0; i < a.marks; i++) { // на світло злітаються
            double d = w.random.nextDouble() * MathHelper.TAU;
            Vec3d at = Skills.ground(w, p.getPos().add(Math.cos(d) * 9, 1.5, Math.sin(d) * 9));
            if (Math.abs(at.y - p.getY()) > 5) continue;
            RiftShade s = RiftShade.create(w, RiftShade.Kind.STALKER, Math.max(6, ShadowData.get(p).level), at);
            w.spawnEntity(s);
            s.setTarget(p);
            ShadowLogic.puddle(s, 1.1f, 24);
        }
    }

    /** Стовп місячного світла б'є туди, де за мить до того посвітлішала земля. */
    private static void strike(ServerWorld w, Vec3d at, float harm) {
        Net.Moonbeam m = new Net.Moonbeam(at.x, at.y, at.z, 1.5f, FALLS, 14);
        for (ServerPlayerEntity q : PlayerLookup.around(w, at, 72)) if (ServerPlayNetworking.canSend(q, Net.Moonbeam.ID)) ServerPlayNetworking.send(q, m);
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.HOSTILE, 1, 1.6f);
        ShadowTasks.run(t -> {
            if (t < FALLS) return true;
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.HOSTILE, 0.7f, 1.6f);
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, net.minecraft.util.math.Box.of(at.add(0, 1.2, 0), 4, 4, 4), e -> e.isAlive() && e.getPos().subtract(at).horizontalLength() < 1.75)) {
                if (e instanceof ServerPlayerEntity p && (p.isCreative() || p.isSpectator() || Brolly.over(p))) continue;
                e.damage(w.getDamageSources().indirectMagic(null, null), e instanceof ServerPlayerEntity ? harm : harm * 2);
                e.takeKnockback(0.4, at.x - e.getX(), at.z - e.getZ());
            }
            return false;
        });
    }

    /** Кліпнув, і покотилася сльоза. Добігти до неї вистачить, якщо не барилися. */
    private static void weeps(ServerWorld w, List<ServerPlayerEntity> all) {
        for (ServerPlayerEntity p : all) {
            if (!p.isAlive() || p.isSpectator() || !w.isSkyVisible(p.getBlockPos().up()) && w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) - p.getY() > 24) continue;
            for (int i = 0; i < 12; i++) {
                double a = w.random.nextDouble() * MathHelper.TAU, r = 8 + w.random.nextDouble() * 8, x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r;
                int y = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
                if (Math.abs(y - p.getY()) > 7 || !w.getFluidState(new BlockPos(MathHelper.floor(x), y - 1, MathHelper.floor(z))).isEmpty()) continue;
                ItemEntity e = new ItemEntity(w, x, y + 17, z, new ItemStack(TEAR), 0, -0.4, 0);
                e.setNoGravity(true);
                e.setGlowing(true);
                e.setPickupDelay(0);
                w.spawnEntity(e);
                TEARS.add(new Tear(e, new int[1]));
                break;
            }
        }
    }

    /** Під поглядом сльози сохнуть: другого разу не переживуть. */
    private static void fade(ServerWorld w) {
        for (Tear t : TEARS) if (!t.item.isRemoved() && ++t.looks[0] > 1) {
            w.spawnParticles(ModParticles.RISE, t.item.getX(), t.item.getY() + 0.2, t.item.getZ(), 10, 0.15, 0.1, 0.15, 0.03);
            t.item.discard();
        }
        TEARS.removeIf(t -> t.item.isRemoved());
    }

    private static void ends(ServerWorld w) {
        told = was = false;
        for (Tear t : TEARS) t.item.setGlowing(false);
        TEARS.clear();
        for (ServerPlayerEntity p : w.getPlayers()) {
            Watch a = WATCHED.get(p.getUuid());
            if (a == null) continue;
            ShadowLogic.say(p, a.marks == 0 && a.tears > 0 ? "lune_clean" : "lune_over");
            if (a.marks == 0 && a.tears > 0) Path.done(p, Path.LUNE);
            if (a.tears > 0) ShadowLogic.task(p, "lune", 0.06f * Math.min(4, a.tears));
        }
        WATCHED.clear();
    }

    /** Місячний круг із розбитої сльози. */
    static void pool(ServerPlayerEntity p, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        double r = 5.5;
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1, 1.5f);
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.8f, 1.7f);
        Net.Moonbeam m = new Net.Moonbeam(at.x, at.y, at.z, (float) r, 4, 240);
        for (ServerPlayerEntity q : PlayerLookup.around(w, at, 72)) if (ServerPlayNetworking.canSend(q, Net.Moonbeam.ID)) ServerPlayNetworking.send(q, m);
        Set<UUID> eased = new HashSet<>();
        ShadowTasks.run(t -> {
            if (t % 20 == 0) for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, net.minecraft.util.math.Box.of(at, r * 2, 6, r * 2), e -> e.isAlive() && e.getPos().subtract(at).horizontalLength() < r)) {
                boolean foe = ShadowLogic.enemies(p, e.getPos(), 0.6).contains(e);
                if (foe) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 60, 0, false, false), p);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1, false, false), p);
                } else if (e.getHealth() < e.getMaxHealth()) {
                    e.heal(1.5f);
                    eased.add(e.getUuid());
                }
            }
            return t < 240 && !p.isDisconnected();
        });
    }

    /** Для перевірки: пересунути час так, щоб до наступного погляду лишилося стільки тіків. */
    public static void skip(MinecraftServer server) {
        if (!told) Omen.MOON.begin(server);
    }
}
