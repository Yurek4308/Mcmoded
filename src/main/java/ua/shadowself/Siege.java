package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Облога. Володар веде своїх на село з кількох боків одразу, і біля кожного стоїть стяг: хто його підняв, той і тримає цей бік.
 * Впав стяг - чужі йдуть по селян. Три хвилі, а тоді туди, де найслабше, сходить він сам.
 */
public final class Siege {
    public static final int PREPARE = 0, WAVE = 1, BREATHE = 2, LORD = 3, OVER = 4;
    static final int WAVES = 3, READY = 20 * 45, PAUSE = 20 * 14;
    private static final BossBar.Color[] COLORS = {BossBar.Color.PURPLE, BossBar.Color.GREEN, BossBar.Color.YELLOW, BossBar.Color.PINK};
    private static AttachmentType<Long> last;
    private static Siege now;

    /** Ріг облоги: засурмиш серед села, і вони прийдуть. */
    public static final Item HORN = Curios.item("siege_horn", new Item.Settings().maxCount(1).rarity(Rarity.RARE), 100, (p, s) -> {
        if (!begin(p, false)) return false;
        s.decrementUnlessCreative(1, p);
        return true;
    });

    /** Один бік: стяг, хто його тримає і хто на нього йде. */
    public static final class Side {
        final int id;
        final Vec3d at, out;
        final String way;
        final List<RiftShade> foes = new ArrayList<>();
        final ServerBossBar bar;
        Standard flag;
        UUID owner;
        float hold = 1;
        int raising;
        boolean fell;

        Side(int id, Vec3d at, Vec3d out, String way) {
            this.id = id;
            this.at = at;
            this.out = out;
            this.way = way;
            bar = new ServerBossBar(Text.empty(), COLORS[id % COLORS.length], BossBar.Style.NOTCHED_10);
        }

        public Vec3d at() {
            return at;
        }

        public float hold() {
            return hold;
        }

        public boolean fallen() {
            return hold <= 0;
        }

        public int foes() {
            return foes.size();
        }

        public UUID owner() {
            return owner;
        }
    }

    private final ServerWorld w;
    private final Vec3d heart;
    private final int level;
    private final List<Side> sides = new ArrayList<>();
    private final ServerBossBar bar = new ServerBossBar(Text.empty(), BossBar.Color.BLUE, BossBar.Style.PROGRESS);
    private final Set<UUID> folk = new HashSet<>(), robbed = new HashSet<>(), heroes = new HashSet<>();
    private final Map<RiftShade, Integer> hot = new HashMap<>();
    private int stage = PREPARE, clock = READY, wave, whole, lostFor;
    private RiftLord lord;

    private Siege(ServerWorld w, Vec3d heart, int level) {
        this.w = w;
        this.heart = heart;
        this.level = level;
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("siege_day"), b -> b.persistent(Codec.LONG));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (now != null && !now.tick()) now = null;
        });
    }

    static void clear() {
        now = null;
    }

    public static Siege now() {
        return now;
    }

    public int stage() {
        return stage;
    }

    public int wave() {
        return wave;
    }

    public List<Side> sides() {
        return sides;
    }

    public RiftLord lord() {
        return lord;
    }

    public int robbed() {
        return robbed.size();
    }

    Vec3d heart() {
        return heart;
    }

    boolean alive() {
        return now == this && stage != OVER;
    }

    public String plot() {
        StringBuilder b = new StringBuilder("stage " + stage + " wave " + wave + " clock " + clock + " folk " + folk.size() + " robbed " + robbed.size());
        for (Side s : sides) b.append(" | ").append(s.way).append(" hold ").append(Math.round(s.hold * 100)).append(" foes ").append(s.foes.size()).append(" owner ").append(s.owner != null);
        return b.toString();
    }

    // ---- Початок ----

    private static List<VillagerEntity> folk(ServerWorld w, Vec3d at, double r) {
        return w.getEntitiesByClass(VillagerEntity.class, Box.of(at, r * 2, 60, r * 2), v -> v.isAlive());
    }

    /** Гурт у селі вночі може й сам діждатися гостей. */
    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 200 != 151 || Wonder.off || now != null || d.level < 10 || p.isCreative() || p.isSpectator() || !Wonder.may(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000, t = w.getTimeOfDay() % 24000;
        if (w.getRegistryKey() != World.OVERWORLD || t < 12500 || t > 16000 || w.getAttachedOrElse(last, -9L) + 5 > day || p.getRandom().nextInt(9) != 0 || Rules.get(w.getServer(), Rules.Rule.RIFTS) == 0) return;
        int near = 0;
        for (ServerPlayerEntity o : w.getPlayers()) if (o.isAlive() && !o.isSpectator() && !o.isCreative() && o.squaredDistanceTo(p) < 48 * 48) near++;
        if (near < 2 || folk(w, p.getPos(), 40).size() < 4) return;
        begin(p, true);
    }

    public static boolean begin(ServerPlayerEntity p, boolean own) {
        ServerWorld w = p.getServerWorld();
        ShadowData d = ShadowData.get(p);
        String no = now != null ? "siege_already" : w.getDifficulty() == Difficulty.PEACEFUL ? "rebel_peaceful" : d.level < ShadowData.LV_RIFT ? "siege_young" : null;
        List<VillagerEntity> people = folk(w, p.getPos(), 48);
        if (no == null && people.size() < 3) no = "siege_nobody";
        if (no != null) {
            if (!own) ShadowLogic.say(p, no, ShadowData.LV_RIFT);
            return false;
        }
        Vec3d mid = Vec3d.ZERO;
        for (VillagerEntity v : people) mid = mid.add(v.getPos());
        mid = mid.multiply(1.0 / people.size());
        List<ServerPlayerEntity> all = new ArrayList<>();
        int level = 0;
        for (ServerPlayerEntity o : w.getPlayers()) if (o.isAlive() && !o.isSpectator() && o.squaredDistanceTo(p) < 80 * 80) {
            all.add(o);
            level += ShadowData.get(o).level;
        }
        Siege s = new Siege(w, new Vec3d(mid.x, p.getY(), mid.z), Math.max(ShadowData.LV_RIFT, level / Math.max(1, all.size())));
        if (!s.sets(MathHelper.clamp(all.size(), 2, 4))) {
            ShadowLogic.say(p, "siege_cramped");
            return false;
        }
        for (VillagerEntity v : people) s.folk.add(v.getUuid());
        now = s;
        w.setAttached(last, w.getServer().getOverworld().getTimeOfDay() / 24000);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 60, 0.7f);
        for (ServerPlayerEntity o : all) {
            ShadowLogic.say(o, "siege_begins", READY / 20);
            Lore.open(o, Lore.Page.SIEGE);
            Lore.say(o, Lore.Line.SIEGE);
        }
        return true;
    }

    /** Розставити стяги довкола села: на рівному, подалі від хат. */
    private boolean sets(int n) {
        double turn = w.random.nextDouble() * MathHelper.TAU;
        for (int i = 0; i < n; i++) {
            Vec3d best = null, out = null;
            double least = 1e9;
            for (int k = 0; k < 40; k++) {
                double a = turn + (i + (w.random.nextDouble() - 0.5) * 0.5) * MathHelper.TAU / n, r = 20 + w.random.nextDouble() * 12;
                Vec3d o = new Vec3d(Math.cos(a), 0, Math.sin(a)), at = heart.add(o.multiply(r));
                if (!w.isChunkLoaded(MathHelper.floor(at.x) >> 4, MathHelper.floor(at.z) >> 4)) continue;
                at = top(at);
                Vec3d far = top(at.add(o.multiply(13)));
                if (!w.getFluidState(net.minecraft.util.math.BlockPos.ofFloored(at.x, at.y - 0.5, at.z)).isEmpty() || !w.isSpaceEmpty(new Box(at.x - 0.6, at.y + 0.1, at.z - 0.6, at.x + 0.6, at.y + 3, at.z + 0.6))) continue;
                double bad = Math.abs(at.y - heart.y) * 1.5 + Math.abs(far.y - at.y) * 2 + 4 * w.random.nextDouble();
                if (bad >= least) continue;
                least = bad;
                best = at;
                out = o;
            }
            if (best == null) return false;
            sides.add(new Side(i, best, out, way(out)));
        }
        for (Side s : sides) s.flag = Standard.plant(w, s.at, s.id, (float) Math.toDegrees(Math.atan2(-s.out.x, s.out.z)));
        return true;
    }

    private Vec3d top(Vec3d at) {
        int x = MathHelper.floor(at.x), z = MathHelper.floor(at.z);
        return new Vec3d(at.x, w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), at.z);
    }

    static String way(Vec3d o) {
        String[] all = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};
        return all[Math.floorMod(Math.round((float) (Math.toDegrees(Math.atan2(-o.x, o.z)) / 45)), 8)];
    }

    private MutableText named(Side s) {
        return Text.translatable("siege.shadowself." + s.way);
    }

    // ---- Хід ----

    private List<ServerPlayerEntity> near(double r) {
        List<ServerPlayerEntity> all = new ArrayList<>();
        for (ServerPlayerEntity p : w.getPlayers()) if (!p.isSpectator() && p.getPos().subtract(heart).horizontalLength() < r) all.add(p);
        return all;
    }

    private void tell(String key, Object... args) {
        for (ServerPlayerEntity p : near(90)) ShadowLogic.say(p, key, args);
    }

    private boolean tick() {
        List<ServerPlayerEntity> all = near(90);
        bars(all);
        if (stage == OVER) return false;
        lostFor = all.isEmpty() ? lostFor + 1 : 0;
        if (lostFor > 20 * 40) {
            end(false);
            return false;
        }
        for (ServerPlayerEntity p : all) if (p.isAlive()) heroes.add(p.getUuid());
        for (Side s : sides) side(s, all);
        if (clock > 0) clock--;
        switch (stage) {
            case PREPARE -> {
                if (lord == null && clock < READY - 60) appears();
                boolean ready = true;
                for (Side s : sides) ready &= s.owner != null;
                if (ready && clock > 100 && sides.size() <= all.size()) clock = 100; // усі на місцях: чого чекати
                if (clock <= 0) launch();
            }
            case WAVE -> {
                int left = 0;
                for (Side s : sides) left += s.foes.size();
                if (left == 0 && clock <= 0 || clock < -1) {
                    if (wave >= WAVES) descends();
                    else {
                        stage = BREATHE;
                        clock = PAUSE;
                        tell("siege_breathe", PAUSE / 20);
                    }
                } else if (clock <= 0) clock = 0;
            }
            case BREATHE -> {
                if (clock <= 0) launch();
            }
            default -> {
                if (lord == null || lord.isRemoved()) {
                    end(true);
                    return false;
                }
            }
        }
        if (stage != PREPARE && lost()) {
            end(false);
            return false;
        }
        return true;
    }

    private boolean lost() {
        boolean down = true;
        for (Side s : sides) down &= s.fallen();
        return down && robbed.size() * 2 >= folk.size();
    }

    private void appears() {
        Side s = sides.get(w.random.nextInt(sides.size()));
        Vec3d at = top(s.at.add(s.out.multiply(24)));
        lord = RiftLord.commander(w, this, at, heart, 110 + 4.2f * level + 70 * Math.max(0, near(90).size() - 1));
        tell("siege_lord_seen", named(s));
    }

    private void launch() {
        wave++;
        stage = WAVE;
        clock = 60;
        whole = 0;
        int players = Math.max(1, near(90).size());
        Side press = wave > 1 ? sides.get(w.random.nextInt(sides.size())) : null;
        for (Side s : sides) {
            int n = 1 + wave + level / 18 + (s == press ? 2 : 0) + (players > sides.size() ? 1 : 0);
            for (int i = 0; i < n; i++) {
                RiftShade.Kind k = i % 4 == 3 ? RiftShade.Kind.ARCHER : wave > 1 && i == 0 && level >= 12 ? RiftShade.Kind.BRUTE : RiftShade.Kind.STALKER;
                int when = 4 + i * 14;
                whole++;
                ShadowTasks.run(t -> {
                    if (!alive()) return false;
                    if (t < when) return true;
                    comes(s, k);
                    return false;
                });
            }
        }
        clock = 4 + 14 * 8;
        if (lord != null && !lord.isRemoved()) ShadowLogic.act(lord, Act.ROAR);
        w.playSound(null, heart.x, heart.y + 8, heart.z, SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 50, 0.8f);
        for (VillagerEntity v : folk(w, heart, 60)) v.getBrain().doExclusively(net.minecraft.entity.ai.brain.Activity.RAID);
        if (press == null) tell("siege_wave", wave, WAVES);
        else tell("siege_press", wave, WAVES, named(press));
    }

    private void comes(Side s, RiftShade.Kind k) {
        Vec3d side = new Vec3d(-s.out.z, 0, s.out.x), at = top(s.at.add(s.out.multiply(13 + w.random.nextInt(5))).add(side.multiply((w.random.nextDouble() - 0.5) * 12)));
        RiftShade e = RiftShade.create(w, k, level, at);
        e.will = (me, world) -> marches(s, me);
        e.poor();
        w.spawnEntity(e);
        ShadowLogic.fx(e, Net.Fx.at(Net.FX_PUDDLE, at, 1.3f, 2, 30));
        ShadowLogic.sound(e, ModSounds.FLOW_OUT, 0.8f);
        s.foes.add(e);
    }

    /** Іде до стяга, гризе його, а як той упав - до селян. На гравця поруч відволікається. true - б'ється не зараз. */
    private boolean marches(Side s, RiftShade e) {
        if (!alive()) {
            e.vanish();
            return true;
        }
        if (e.acting()) return false;
        int angry = hot.merge(e, -1, Integer::sum);
        if (e.hurtTime > 0) hot.put(e, 90);
        double sees = angry > 0 ? 18 : e.kind() == RiftShade.Kind.ARCHER ? 13 : 7.5;
        for (ServerPlayerEntity p : w.getPlayers()) if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.squaredDistanceTo(e) < sees * sees) return false;
        e.setTarget(null);
        if (!s.fallen()) {
            double far = e.getPos().subtract(s.at).horizontalLength();
            if (far > 1.9) {
                if (e.age % 8 == 0) e.getNavigation().startMovingTo(s.at.x, s.at.y, s.at.z, 1.1);
            } else {
                e.getNavigation().stop();
                e.face(s.at);
                if (e.age % 22 == 0) {
                    e.pose(e.age % 44 == 0 ? Skill.BACKSTAB : Skill.ROT);
                    gnaw(s, e.kind() == RiftShade.Kind.BRUTE ? 0.07f : 0.035f);
                }
            }
            return true;
        }
        VillagerEntity v = null;
        double best = 1e9;
        for (VillagerEntity o : folk(w, heart, 60)) if (!robbed.contains(o.getUuid()) && o.squaredDistanceTo(e) < best) {
            best = o.squaredDistanceTo(e);
            v = o;
        }
        if (v == null) return false;
        if (best > 2.4 * 2.4) {
            if (e.age % 8 == 0) e.getNavigation().startMovingTo(v, 1.15);
        } else if (e.age % 30 == 0) {
            e.face(v.getPos());
            e.pose(Skill.SOUL_PULL);
            robbed.add(v.getUuid()); // не вбиває: краде тінь
            v.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20 * 60, 1, false, false));
            v.playSound(SoundEvents.ENTITY_VILLAGER_HURT, 1, 0.9f);
            ShadowLogic.fx(e, Net.Fx.on(Net.FX_TRAIL, v, 1, 2, 20));
            tell("siege_robbed", robbed.size(), folk.size());
        }
        return true;
    }

    private void gnaw(Side s, float by) {
        boolean stood = s.hold > 0;
        s.hold = Math.max(0, s.hold - by);
        s.flag.hold(s.hold);
        w.playSound(null, s.at.x, s.at.y, s.at.z, SoundEvents.BLOCK_WOOD_HIT, SoundCategory.HOSTILE, 1.2f, 0.7f);
        if (!stood || s.hold > 0) return;
        s.fell = true;
        s.raising = 0;
        w.playSound(null, s.at.x, s.at.y, s.at.z, SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.HOSTILE, 3, 0.6f);
        tell("siege_fell", named(s));
    }

    private void side(Side s, List<ServerPlayerEntity> all) {
        s.foes.removeIf(e -> {
            if (e.isRemoved() || !e.isAlive()) {
                hot.remove(e);
                return true;
            }
            return false;
        });
        boolean calm = s.foes.stream().noneMatch(e -> e.getPos().squaredDistanceTo(s.at) < 36);
        ServerPlayerEntity here = null;
        for (ServerPlayerEntity p : all) if (p.isAlive() && p.squaredDistanceTo(s.at) < 9 && (here == null || p.getUuid().equals(s.owner))) here = p;
        // Стяг піднімає той, хто стоїть поруч: спершу займає бік, а згодом лагодить
        if (here != null && calm && (s.owner == null || s.hold < 1)) {
            if (s.owner == null || s.fallen()) {
                if (++s.raising >= 36) claim(s, here);
            } else if (w.getTime() % 10 == 0) {
                s.hold = Math.min(1, s.hold + 0.02f);
                s.flag.hold(s.hold);
            }
        } else if (s.raising > 0) s.raising--;
        s.flag.raise(s.owner == null || s.fallen() ? s.raising / 36f : 1);
        if (s.owner != null && !s.fallen() && w.getTime() % 20 == 0) for (ServerPlayerEntity p : all) if (p.getUuid().equals(s.owner) && p.squaredDistanceTo(s.at) < 11 * 11) { // на своєму боці стоїш міцніше
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 50, 0, true, false));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 50, 0, true, false));
        }
    }

    public void claim(Side s, ServerPlayerEntity p) {
        boolean fell = s.fallen();
        s.raising = 0;
        s.hold = fell ? 0.5f : 1;
        s.owner = p.getUuid();
        s.flag.owned(p.getName().getString());
        s.flag.hold(s.hold);
        for (Side o : sides) if (o != s && p.getUuid().equals(o.owner) && sides.size() <= near(90).size()) {
            o.owner = null;
            o.flag.owned("");
        }
        w.playSound(null, s.at.x, s.at.y, s.at.z, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 2, 0.8f);
        w.playSound(null, s.at.x, s.at.y, s.at.z, SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 2, 1.1f);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, s.at, 5, 0, 16));
        tell(fell ? "siege_raised" : "siege_claimed", p.getDisplayName(), named(s));
    }

    private void descends() {
        stage = LORD;
        Side weak = sides.stream().min(Comparator.comparingDouble(s -> s.hold)).orElse(sides.get(0));
        Vec3d at = top(weak.at.add(weak.out.multiply(6)));
        if (lord == null || lord.isRemoved()) lord = RiftLord.commander(w, this, at, heart, 110 + 4.2f * level);
        lord.charge(at);
        w.playSound(null, heart.x, heart.y + 8, heart.z, SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 60, 0.6f);
        tell("siege_descends", named(weak));
    }

    /** Досить із нього: відступає сам і забирає своїх. */
    void yields(RiftLord l) {
        for (ServerPlayerEntity p : near(90)) ShadowLogic.speak(p, "siege_yields", 0x9FD0FF);
        ShadowLogic.fx(l, Net.Fx.at(Net.FX_BURST, l.getPos().add(0, 2, 0), 7, 4, 24));
        ShadowLogic.fx(l, Net.Fx.at(Net.FX_PUDDLE, l.getPos(), 5, 4, 60));
        l.discard();
    }

    private void bars(List<ServerPlayerEntity> all) {
        if (w.getTime() % 10 != 0 && stage != OVER) return;
        int left = 0;
        for (Side s : sides) left += s.foes.size();
        bar.setName(switch (stage) {
            case PREPARE -> Text.translatable("siege.shadowself.prepare", Math.max(0, clock / 20));
            case WAVE -> Text.translatable("siege.shadowself.wave", wave, WAVES, left);
            case BREATHE -> Text.translatable("siege.shadowself.breathe", Math.max(0, clock / 20));
            default -> Text.translatable("siege.shadowself.lord");
        });
        bar.setPercent(MathHelper.clamp(stage == PREPARE ? clock / (float) READY : stage == WAVE ? left / (float) Math.max(1, whole) : stage == BREATHE ? clock / (float) PAUSE : 1, 0, 1));
        track(bar, all, stage != OVER && stage != LORD);
        for (Side s : sides) {
            ServerPlayerEntity o = s.owner == null ? null : w.getServer().getPlayerManager().getPlayer(s.owner);
            s.bar.setName(s.fallen() ? Text.translatable("siege.shadowself.side.fallen", named(s)) : o == null ? Text.translatable("siege.shadowself.side.free", named(s)) : Text.translatable("siege.shadowself.side.held", named(s), o.getName(), s.foes.size()));
            s.bar.setPercent(s.hold);
            track(s.bar, all, stage != OVER);
        }
    }

    private static void track(ServerBossBar b, List<ServerPlayerEntity> all, boolean on) {
        for (ServerPlayerEntity p : new ArrayList<>(b.getPlayers())) if (!on || !all.contains(p)) b.removePlayer(p);
        if (on) for (ServerPlayerEntity p : all) b.addPlayer(p);
    }

    private void end(boolean won) {
        stage = OVER;
        boolean clean = true;
        for (Side s : sides) {
            clean &= !s.fell;
            for (RiftShade e : new ArrayList<>(s.foes)) e.vanish();
            s.bar.clearPlayers();
            if (s.flag != null) s.flag.fade(won);
        }
        bar.clearPlayers();
        if (lord != null && !lord.isRemoved()) lord.discard();
        for (VillagerEntity v : folk(w, heart, 60)) {
            v.getBrain().refreshActivities(w.getTimeOfDay(), w.getTime());
            if (won) v.removeStatusEffect(StatusEffects.SLOWNESS);
        }
        for (UUID id : heroes) {
            if (!(w.getPlayerByUuid(id) instanceof ServerPlayerEntity p) || p.getPos().subtract(heart).horizontalLength() > 120) continue;
            ShadowLogic.say(p, won ? clean ? "siege_won_clean" : "siege_won" : "siege_lost");
            if (!won) continue;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.HERO_OF_THE_VILLAGE, 20 * 60 * 40, clean ? 1 : 0, false, false, true));
            p.giveItemStack(new ItemStack(ModItems.ESSENCE, clean ? 10 : 7));
            p.giveItemStack(new ItemStack(ModItems.DARK_MATTER, 2));
            p.giveItemStack(new ItemStack(ModItems.CORE, clean ? 2 : 1));
            ShadowLogic.task(p, "siege", clean ? 0.3f : 0.22f);
            Path.done(p, Path.SIEGE);
            if (clean) Path.done(p, Path.SIEGE_CLEAN);
        }
        if (won) w.playSound(null, heart.x, heart.y + 4, heart.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 6, 1);
    }

    // ---- Для перевірки ----

    public void skip() {
        clock = Math.min(clock, 2);
    }

    public void clean() {
        for (Side s : sides) for (RiftShade e : new ArrayList<>(s.foes)) e.vanish();
        clock = Math.min(clock, 0);
    }

    public static void stop() {
        if (now != null) now.end(false);
        now = null;
    }
}
