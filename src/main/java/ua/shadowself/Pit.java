package ua.shadowself;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Difficulty;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Щоденна глибина: шахта помостів, що тануть під ногами. Відбився - обираєш краплю й падаєш глибше або несеш здобич додому.
 * Умови дня однакові в усіх, хто спускається цього дня; що глибше заходив раніше, то глибше й починаєш.
 */
public final class Pit {
    /** Умови: щодня дві, глибоко внизу більше. */
    public enum Rule {
        FOG, LIGHT, SPARKS, SPLIT, THIRST, CRUMBLE, STRANGE, HASTE;

        public MutableText title() {
            return Text.translatable("depth.shadowself.rule." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** Дари між поверхами; останній - вихід. */
    public enum Gift {
        HEAL, BLADE, HIDE, STEP, SIPHON, SPRING, GREED, VEIL, HOME;

        public MutableText title() {
            return Text.translatable("depth.shadowself.gift." + name().toLowerCase(Locale.ROOT));
        }

        public MutableText about() {
            return Text.translatable("depth.shadowself.gift." + name().toLowerCase(Locale.ROOT) + ".tip");
        }
    }

    private static final Item[] LOOT = {ModItems.ESSENCE, ModItems.DARK_MATTER, ModItems.CORE, ModItems.HEART};
    private static final List<Run> RUNS = new ArrayList<>();

    private enum Phase {FALL, WAKE, FIGHT, CHOICE, MELT}

    private Pit() {
    }

    static void init() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!(e instanceof RiftShade) || !(source.getAttacker() instanceof ServerPlayerEntity p)) return;
            Run r = of(p);
            if (r != null && r.has(Gift.SIPHON) > 0) p.heal(Math.min(3, taken * 0.05f * r.has(Gift.SIPHON)));
        });
    }

    static void clear() {
        RUNS.clear();
    }

    public static boolean inside(double x, double z) {
        return x < -AbyssLand.FAR;
    }

    static Run of(ServerPlayerEntity p) {
        for (Run r : RUNS) if (r.p == p) return r;
        return null;
    }

    /** Скільки таких дарів зібрано за цей спуск. */
    static int gifts(ServerPlayerEntity p, Gift g) {
        Run r = of(p);
        return r == null ? 0 : r.has(g);
    }

    static boolean ruled(ServerPlayerEntity p, Rule k) {
        Run r = of(p);
        return r != null && r.rules(k);
    }

    public static long today() {
        return LocalDate.now().toEpochDay();
    }

    /** Умови дня в порядку, в якому вони вступають у гру. */
    public static List<Rule> rules(long day) {
        List<Rule> all = new ArrayList<>(List.of(Rule.values())), list = new ArrayList<>();
        Random r = Random.create(day * 6364136223846793005L + 1442695040888963407L);
        for (int i = 0; i < 4; i++) list.add(all.remove(r.nextInt(all.size())));
        return list;
    }

    /** З якого поверху почнеться спуск. */
    public static int first(Abyss.Data a) {
        return Math.max(1, a.depth * 2 / 3);
    }

    // ---- Увійти й вийти ----

    public static boolean enter(ServerPlayerEntity p) {
        Abyss.Data a = Abyss.get(p);
        ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
        if (w == null || of(p) != null) return false;
        if (a.bottom == 0 && !p.isCreative()) {
            a.busyUntil = p.getWorld().getTime() + 60;
            ShadowLogic.say(p, "depth_shut");
            return false;
        }
        if (w.getDifficulty() == Difficulty.PEACEFUL) {
            a.busyUntil = p.getWorld().getTime() + 60;
            ShadowLogic.say(p, "memory_peaceful");
            return false;
        }
        int slot = 0;
        while (taken(slot)) slot++;
        Memories.leave(p);
        Run r = new Run(p, w, slot, first(a));
        Abyss.dive(p, () -> {
            RUNS.add(r);
            r.start();
        });
        return true;
    }

    private static boolean taken(int slot) {
        for (Run r : RUNS) if (r.slot == slot) return true;
        return false;
    }

    static void leave(ServerPlayerEntity p) {
        Run r = of(p);
        if (r != null) r.close();
    }

    /** Упав без сил: половина здобичі лишається внизу. */
    static void fail(ServerPlayerEntity p) {
        Run r = of(p);
        if (r == null) return;
        r.pay(0.5f);
        p.sendMessage(Text.translatable("msg.shadowself.depth_lost", r.floor).withColor(0xFF9F9F), false);
        r.close();
    }

    /** Повертає true, якщо гравець у шахті: решта Безодні його тоді не обходить. */
    static boolean tick(ServerPlayerEntity p, ShadowData d, Abyss.Data a) {
        if (!inside(p.getX(), p.getZ())) return false;
        Run r = of(p);
        if (r != null) r.tick(d, a);
        else if (p.getWorld().getTime() > a.busyUntil) { // повернувся в гру посеред спуску, якого вже немає
            Abyss.back(p, new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5), 180);
        }
        return true;
    }

    /** Для перевірки в грі. */
    public static String state(ServerPlayerEntity p) {
        Run r = of(p);
        return r == null ? "none" : "floor " + r.floor + " " + r.phase + " t" + r.time + " foes " + (r.foes.size() + r.coming.size());
    }

    public static int floor(ServerPlayerEntity p) {
        Run r = of(p);
        return r == null ? 0 : r.floor;
    }

    public static void test(ServerPlayerEntity p, String what) {
        Run r = of(p);
        if (r == null) return;
        if (what.equals("clear")) {
            r.coming.clear();
            for (RiftShade s : r.foes) s.discard();
        } else if (what.startsWith("rule ")) r.on = 1 << Rule.valueOf(what.substring(5)).ordinal();
        else if (what.startsWith("gift ")) r.choose(Gift.valueOf(what.substring(5)));
    }

    // ---- Один спуск ----

    static final class Run {
        final ServerPlayerEntity p;
        private final ServerWorld w;
        private final int slot;
        private final int[] o;
        private final Random random = Random.create();
        private final ServerBossBar bar = new ServerBossBar(Text.empty(), BossBar.Color.PURPLE, BossBar.Style.NOTCHED_10);
        private final List<RiftShade> foes = new ArrayList<>();
        private final List<RiftShade> small = new ArrayList<>();
        private final Deque<RiftShade.Kind> coming = new ArrayDeque<>();
        private final List<PitGift> gifts = new ArrayList<>();
        private final int[] got = new int[Gift.values().length], loot = new int[LOOT.length];
        private final boolean paid;
        private Phase phase = Phase.FALL;
        private int floor, step, kind, time, waves, on, crumbled;
        private float total = 1, thirst;
        private Net.Depth last;

        Run(ServerPlayerEntity p, ServerWorld w, int slot, int floor) {
            this.p = p;
            this.w = w;
            this.slot = slot;
            this.floor = floor;
            o = PitLand.origin(slot);
            paid = Abyss.get(p).depthDay == today();
        }

        int has(Gift g) {
            return got[g.ordinal()];
        }

        boolean rules(Rule k) {
            return (on >> k.ordinal() & 1) != 0;
        }

        private double y() {
            return PitLand.y(step) + 1;
        }

        private Vec3d mid() {
            return new Vec3d(o[0] + 0.5, y(), o[1] + 0.5);
        }

        void start() {
            ShadowData d = ShadowData.get(p);
            d.set(ShadowData.WINGS, false);
            if (d.steed != null) d.steed.melt();
            if (p.hasVehicle()) p.stopRiding();
            step = 0;
            kind = 0;
            build(0);
            build(1);
            Vec3d at = mid();
            p.teleport(w, at.x, at.y + 15, at.z, 180, 30);
            fall();
            thirst = d.energy;
            obey();
            title(Text.translatable("depth.shadowself.floor", floor), Text.translatable("depth.shadowself.today", names()));
            Lore.say(p, Lore.Line.DEPTH);
            Lore.open(p, Lore.Page.DEPTH);
            Path.done(p, Path.DEPTH);
        }

        private MutableText names() {
            MutableText t = Text.empty();
            boolean first = true;
            for (Rule k : Rule.values()) if (rules(k)) {
                if (!first) t.append(" · ");
                t.append(k.title());
                first = false;
            }
            return t;
        }

        /** Котрі з умов дня чинні на цьому поверсі. */
        private void obey() {
            List<Rule> day = Pit.rules(today());
            int n = floor >= 20 ? 4 : floor >= 10 ? 3 : 2;
            on = 0;
            for (int i = 0; i < n; i++) on |= 1 << day.get(i).ordinal();
        }

        private int shape(int step) {
            return (int) (AbyssLand.rnd((int) today() + floor - this.step + step, 821, 3) * PitLand.KINDS);
        }

        private void build(int step) {
            int y = PitLand.y(step), k = shape(step);
            if (step == this.step) kind = k;
            wipe(step);
            PitLand.build(k, 900 + k, (x, up, z, m) -> w.setBlockState(new BlockPos(o[0] + x, y + up, o[1] + z), AbyssGenerator.state(m), Block.NOTIFY_LISTENERS | Block.FORCE_STATE));
        }

        private void wipe(int step) {
            int y = PitLand.y(step);
            BlockPos.Mutable at = new BlockPos.Mutable();
            for (int x = -PitLand.R; x <= PitLand.R; x++) for (int z = -PitLand.R; z <= PitLand.R; z++) for (int up = -4; up <= 7; up++)
                if (!w.getBlockState(at.set(o[0] + x, y + up, o[1] + z)).isAir()) w.setBlockState(at, net.minecraft.block.Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        }

        private void to(Phase next) {
            phase = next;
            time = 0;
        }

        private void fall() {
            to(Phase.FALL);
            Abyss.Data a = Abyss.get(p);
            a.falling = false;
            a.safe = mid();
        }

        void tick(ShadowData d, Abyss.Data a) {
            time++;
            if (p.getWorld() != w) {
                close();
                return;
            }
            a.safe = mid();
            a.sunk = 0;
            if (d.has(ShadowData.WINGS)) {
                d.set(ShadowData.WINGS, false);
                ShadowLogic.say(p, "memory_wings");
            }
            for (int i = 0; i < has(Gift.SPRING); i++) d.energy = Math.min(d.maxEnergy(), d.energy + 0.22f);
            if (rules(Rule.THIRST)) { // сама енергія не повертається, лише з переможених
                if (d.energy > thirst) d.energy = thirst;
                thirst = d.energy;
            }
            if (rules(Rule.HASTE) && time % 40 == 1) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0, true, false, false));
            switch (phase) {
                case FALL -> falling();
                case WAKE -> {
                    if (time == 1) wave();
                    if (time > 16) to(Phase.FIGHT);
                }
                case FIGHT -> fight(d);
                case CHOICE -> choice();
                case MELT -> melt();
            }
            if (phase != Phase.FALL && phase != Phase.MELT && p.getY() < y() - 7) { // зірвався з помосту
                Vec3d m = mid();
                Abyss.back(p, m, p.getYaw());
                ServerPlayNetworking.send(p, new Net.Dive(4));
                p.damage(w.getDamageSources().magic(), 4);
            }
            if (time % 5 == 0) tell();
        }

        private void falling() {
            p.fallDistance = 0;
            Vec3d in = mid().subtract(p.getPos());
            if (time % 4 == 0 && in.horizontalLength() > 2.5 && !p.isOnGround()) { // шахта сама зносить до середини
                Vec3d v = p.getVelocity();
                p.setVelocity(in.x * 0.05, Math.max(v.y, -1.3), in.z * 0.05);
                p.velocityModified = true;
            }
            if (p.getY() < y() - 5) p.teleport(w, mid().x, mid().y + 3, mid().z, p.getYaw(), p.getPitch());
            if (!(p.isOnGround() && Math.abs(p.getY() - y()) < 3.5)) return;
            ShadowLogic.puddle(p, 1.8f, 24);
            ShadowLogic.sound(p, ModSounds.SLAM, 0.8f);
            crumbled = 0;
            waves = floor >= 4 && floor % 2 == 0 ? 2 : 1;
            if (has(Gift.VEIL) > 0) p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 20 * 120, has(Gift.VEIL) - 1, true, false));
            if (rules(Rule.STRANGE)) strange();
            if (step + 1 < PitLand.FLOORS) build(step + 1);
            to(Phase.WAKE);
        }

        /** Чужа зброя: на кожному поверсі в руках опиняється інша. */
        private void strange() {
            ShadowData d = ShadowData.get(p);
            List<ShadowWeapon> can = new ArrayList<>();
            for (ShadowWeapon k : ShadowWeapon.values()) if (d.level >= k.level && k.ordinal() != d.weapon) can.add(k);
            if (!can.isEmpty()) ShadowLogic.action(p, Net.WEAPON + can.get(random.nextInt(can.size())).ordinal());
        }

        private int level() {
            return Math.round(Math.min(95, 5 + ShadowData.get(p).level * 0.5f + floor * 1.7f));
        }

        private void wave() {
            waves--;
            int n = Math.min(12, 3 + floor * 2 / 3);
            if (waves > 0 || floor >= 4 && floor % 2 == 0) n = Math.max(3, n * 2 / 3);
            for (int i = 0; i < n; i++) {
                float r = random.nextFloat();
                coming.add(floor >= 2 && r < 0.26f ? RiftShade.Kind.ARCHER : floor >= 3 && r < 0.46f ? RiftShade.Kind.BRUTE : RiftShade.Kind.STALKER);
            }
            if (floor % 5 == 0 && waves == 0) for (int i = 0; i < 1 + floor / 10; i++) coming.add(RiftShade.Kind.GUARDIAN);
            total = 0.01f;
            for (RiftShade.Kind k : coming) total += k.health(level()) * (k == RiftShade.Kind.GUARDIAN ? 1.8f : 1);
            bar.addPlayer(p);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, mid(), 12, 4, 20));
            w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.RIFT, net.minecraft.sound.SoundCategory.HOSTILE, 0.8f, 0.8f);
        }

        private RiftShade rise(RiftShade.Kind k) {
            Vec3d at = null;
            for (int i = 0; i < 30 && at == null; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = 3 + random.nextDouble() * 10, x = o[0] + 0.5 + Math.cos(a) * r, z = o[1] + 0.5 + Math.sin(a) * r, y = Fauna.floor(w, x, y(), z, 1.6);
                if (!Double.isNaN(y) && p.squaredDistanceTo(x, y, z) > 20) at = new Vec3d(x, y, z);
            }
            if (at == null) at = mid();
            RiftShade s = RiftShade.create(w, k, level(), at);
            s.poor();
            if (k == RiftShade.Kind.GUARDIAN) { // страж глибини
                s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(k.health(level()) * 1.8);
                s.setHealth(s.getMaxHealth());
                s.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(k.size * 1.25);
                s.setCustomName(Text.translatable("depth.shadowself.warden"));
            }
            if (rules(Rule.HASTE)) s.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 600, 1, true, false));
            if (rules(Rule.LIGHT)) s.getAttributeInstance(EntityAttributes.GENERIC_GRAVITY).setBaseValue(0.03);
            w.spawnEntity(s);
            ShadowLogic.puddle(s, 1.3f, 26);
            ShadowLogic.puff(s, 10);
            return s;
        }

        private void fight(ShadowData d) {
            for (RiftShade s : List.copyOf(foes)) {
                if (s.isAlive() && s.getY() > y() - 9) continue;
                foes.remove(s);
                if (s.isAlive()) s.vanish(); // сам зірвався
                fell(s, d);
            }
            if (!coming.isEmpty() && foes.size() < 6 && time % 11 == 1) foes.add(rise(coming.poll()));
            if (rules(Rule.SPARKS) && time % 46 == 20) sparks();
            if (rules(Rule.CRUMBLE) && time % 130 == 129 && crumbled < 6) crumble();
            float left = 0;
            for (RiftShade s : foes) left += s.getHealth();
            for (RiftShade.Kind k : coming) left += k.health(level());
            bar.setPercent(Math.max(0, Math.min(1, left / total)));
            bar.setName(Text.translatable("depth.shadowself.bar", floor, foes.size() + coming.size()));
            if (!foes.isEmpty() || !coming.isEmpty()) return;
            if (waves > 0) {
                to(Phase.WAKE);
                return;
            }
            won();
        }

        private void fell(RiftShade s, ShadowData d) {
            if (rules(Rule.THIRST)) {
                d.energy = Math.min(d.maxEnergy(), d.energy + d.maxEnergy() * 0.18f);
                thirst = d.energy;
            }
            if (rules(Rule.SPLIT) && !small.remove(s) && s.kind() != RiftShade.Kind.GUARDIAN) for (int i = 0; i < 2; i++) {
                RiftShade k = RiftShade.create(w, s.kind(), level(), s.getPos().add(i * 1.2 - 0.6, 0.1, 0.4 - i * 0.8));
                k.poor();
                k.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(s.getMaxHealth() * 0.3);
                k.setHealth(k.getMaxHealth());
                k.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(s.kind().size * 0.62);
                w.spawnEntity(k);
                ShadowLogic.puddle(k, 0.8f, 20);
                foes.add(k);
                small.add(k);
            }
        }

        /** Дощ іскор: спершу коло на підлозі, тоді спалах. */
        private void sparks() {
            for (int i = 0; i < 3; i++) {
                Vec3d at = p.getPos().add(i == 0 ? 0 : (random.nextDouble() - 0.5) * 9, 0, i == 0 ? 0 : (random.nextDouble() - 0.5) * 9);
                Vec3d on = new Vec3d(at.x, y(), at.z);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, on, 1.9f, 4, 24));
                ShadowTasks.run(t -> {
                    if (t < 22 && t % 3 == 0) w.spawnParticles(ModParticles.SPARK, on.x, on.y + 9 - t * 0.4, on.z, 3, 0.1, 0.4, 0.1, 0);
                    if (t < 24) return true;
                    w.spawnParticles(ModParticles.SPARK, on.x, on.y + 0.4, on.z, 26, 0.5, 0.3, 0.5, 0.12);
                    ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, on.add(0, 0.6, 0), 1.8f, 4, 10));
                    w.playSound(null, on.x, on.y, on.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, net.minecraft.sound.SoundCategory.HOSTILE, 0.8f, 0.7f);
                    if (p.isAlive() && p.getWorld() == w && p.squaredDistanceTo(on) < 3.4) p.damage(w.getDamageSources().magic(), 4 + floor * 0.15f);
                    return false;
                });
            }
        }

        /** Крихка земля: край помосту осипається кільцем. */
        private void crumble() {
            double from = PitLand.R + 0.5 - ++crumbled * 1.6;
            int y = PitLand.y(step);
            BlockPos.Mutable at = new BlockPos.Mutable();
            for (int x = -PitLand.R; x <= PitLand.R; x++) for (int z = -PitLand.R; z <= PitLand.R; z++) {
                if (Math.hypot(x, z) < from) continue;
                for (int up = -4; up <= 6; up++) {
                    if (w.getBlockState(at.set(o[0] + x, y + up, o[1] + z)).isAir()) continue;
                    w.setBlockState(at, net.minecraft.block.Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                    if (up == 0 && random.nextInt(3) == 0) w.spawnParticles(ModParticles.DROP, at.getX() + 0.5, y + 0.5, at.getZ() + 0.5, 2, 0.4, 0.2, 0.4, 0.02);
                }
            }
            w.playSound(null, o[0], y, o[1], SoundEvents.BLOCK_DEEPSLATE_BREAK, net.minecraft.sound.SoundCategory.BLOCKS, 2, 0.6f);
        }

        // ---- Між поверхами ----

        private void won() {
            Abyss.Data a = Abyss.get(p);
            bar.clearPlayers();
            float greed = 1 + 0.5f * has(Gift.GREED);
            add(0, (1 + floor / 4f) * greed);
            if (!paid) {
                if (floor % 2 == 0) add(1, greed);
                if (floor % 3 == 0) add(2, (1 + floor / 12) * greed);
                if (floor % 10 == 0) add(3, 1);
            }
            ShadowLogic.addXp(p, ShadowData.get(p), 14 + floor * 5);
            if (floor > a.depth) {
                a.depth = floor;
                Abyss.send(p);
                if (floor >= 10) Path.done(p, Path.DEEP);
            }
            p.heal(p.getMaxHealth() * 0.12f);
            List<Gift> all = new ArrayList<>(List.of(Gift.values()));
            all.remove(Gift.HOME);
            double turn = random.nextDouble() * Math.PI * 2;
            for (int i = 0; i < 4; i++) {
                Gift g = i == 3 ? Gift.HOME : all.remove(random.nextInt(all.size()));
                double c = turn + i * Math.PI / 2;
                PitGift e = new PitGift(ModEntities.GIFT, w).of(g.ordinal());
                e.setPosition(o[0] + 0.5 + Math.cos(c) * 3.1, y() + 0.5, o[1] + 0.5 + Math.sin(c) * 3.1);
                w.spawnEntity(e);
                gifts.add(e);
            }
            ShadowLogic.say(p, "depth_clear");
            ShadowLogic.sound(p, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f);
            to(Phase.CHOICE);
        }

        private void add(int i, float much) {
            loot[i] += (int) much + (random.nextFloat() < much - (int) much ? 1 : 0);
        }

        private void choice() {
            if (time < 25) return; // щоб не взяти випадково те, на чому стоїш
            for (PitGift g : gifts) if (!g.isRemoved() && g.squaredDistanceTo(p.getPos().add(0, 0.6, 0)) < 1.45) {
                choose(g.kind());
                return;
            }
        }

        void choose(Gift g) {
            gifts.forEach(Entity::discard);
            gifts.clear();
            ShadowLogic.sound(p, ModSounds.ABSORB, 1.1f);
            if (g == Gift.HOME) {
                Vec3d dock = new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5);
                int reached = floor;
                pay(1);
                title(Text.translatable("depth.shadowself.home"), Text.translatable("depth.shadowself.reached", reached));
                Abyss.dive(p, () -> {
                    close();
                    Abyss.back(p, dock, 180);
                });
                return;
            }
            got[g.ordinal()]++;
            if (g == Gift.HEAL) p.heal(p.getMaxHealth() * 0.6f);
            p.sendMessage(g.title().withColor(0xFFD98A), true);
            to(Phase.MELT);
        }

        /** Поміст тане від краю до середини. */
        private void melt() {
            int y = PitLand.y(step);
            double from = PitLand.R + 1 - time * 1.1;
            BlockPos.Mutable at = new BlockPos.Mutable();
            for (int x = -PitLand.R; x <= PitLand.R; x++) for (int z = -PitLand.R; z <= PitLand.R; z++) {
                double q = Math.hypot(x, z);
                if (q < from || q > from + 1.6 && time > 2) continue;
                for (int up = -4; up <= 7; up++) if (!w.getBlockState(at.set(o[0] + x, y + up, o[1] + z)).isAir()) w.setBlockState(at, net.minecraft.block.Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                if (random.nextInt(6) == 0) w.spawnParticles(ModParticles.DROP, o[0] + x + 0.5, y + 0.8, o[1] + z + 0.5, 1, 0.3, 0.2, 0.3, 0.02);
            }
            if (time == 1) ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.6f);
            if (from > 0) return;
            wipe(step);
            floor++;
            obey();
            title(Text.translatable("depth.shadowself.floor", floor), names());
            if (step + 1 < PitLand.FLOORS) {
                step++;
                kind = shape(step);
                fall();
                return;
            }
            // Нижче вже дно: знову згори, та гравець про це не здогадується, бо очі закрила рідина
            step = 0;
            build(0);
            ServerPlayNetworking.send(p, new Net.Dive(3));
            p.teleport(w, mid().x, mid().y + 16, mid().z, p.getYaw(), p.getPitch());
            fall();
        }

        void pay(float share) {
            Abyss.Data a = Abyss.get(p);
            boolean any = false;
            for (int i = 0; i < loot.length; i++) {
                int n = (int) Math.floor(loot[i] * share);
                loot[i] = 0;
                while (n > 0) {
                    any = true;
                    ItemStack s = new ItemStack(LOOT[i], Math.min(n, LOOT[i].getMaxCount()));
                    n -= s.getCount();
                    if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
                }
            }
            if (any) a.depthDay = today();
        }

        private void title(Text big, Text under) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(6, 40, 14));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(under.copy().withColor(0xB9A6DC)));
            p.networkHandler.sendPacket(new TitleS2CPacket(big.copy().withColor(0xE4D6FF)));
        }

        private void tell() {
            Net.Depth m = new Net.Depth(floor, Abyss.get(p).depth, on, loot[0], loot[1], loot[2], loot[3]);
            if (m.equals(last)) return;
            last = m;
            ServerPlayNetworking.send(p, m);
        }

        void close() {
            RUNS.remove(this);
            bar.clearPlayers();
            for (RiftShade s : foes) if (!s.isRemoved()) s.discard();
            gifts.forEach(Entity::discard);
            for (int i = 0; i < PitLand.FLOORS; i++) if (i >= step - 1 && i <= step + 1 || i == 0) wipe(i);
            if (!p.isDisconnected()) ServerPlayNetworking.send(p, new Net.Depth(0, Abyss.get(p).depth, 0, 0, 0, 0, 0));
        }
    }
}
