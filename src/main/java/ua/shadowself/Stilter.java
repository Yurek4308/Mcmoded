package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Ходульник. На ходулях вищий за дерева, за спиною мішок із чужим добром. Згори його не дістати, тож рубай ходулі: впаде, і тоді бий.
 * Устане на коротших, а після третього падіння битиметься вже пішки.
 */
public class Stilter extends HostileEntity {
    /** Ступає по тебе тричі; підмітає ходулею по землі; сипле мотлохом із мішка; мчить навпростець; крутить мішком; жбурляє з нього. */
    public static final int STOMP = 0, SWEEP = 1, JUNK = 2, TRAMPLE = 3, FLAIL = 4, TOSS = 5;
    /** На ходулях; падає; лежить; підводиться; пішки. */
    public static final int ALOFT = 0, FALLS = 1, LIES = 2, RISES = 3, FOOT = 4;
    private static final int[] WARN = {18, 20, 22, 16, 18, 17};
    private static final float[] HIGH = {8.6f, 6.2f, 4};
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Stilter.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Stilter.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Stilter.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> TALL = DataTracker.registerData(Stilter.class, TrackedDataHandlerRegistry.FLOAT), LEAN = DataTracker.registerData(Stilter.class, TrackedDataHandlerRegistry.FLOAT);
    private static AttachmentType<Long> last;

    /** Його ходулі, вкорочені під тебе. */
    public static final Item STILTS = Curios.item("stilts", new Item.Settings().maxCount(1).rarity(Rarity.EPIC), 20, (p, s) -> StiltRide.mount(p));
    private static final Item[] GOODS = {Items.SADDLE, Items.NAME_TAG, Items.BELL, Items.CLOCK, Items.SPYGLASS, Items.PAINTING, Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_WARD, Items.LANTERN, Items.GOLDEN_HORSE_ARMOR, Items.LEAD, Items.CAKE, Items.ENDER_PEARL, Items.FLOWER_POT, Items.IRON_BOOTS, Items.GOLDEN_CARROT, Items.EMERALD, Items.WRITABLE_BOOK, Items.JUKEBOX, Items.COMPASS};

    private final Wits.Mind mind = new Wits.Mind(this);
    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.stilter"), BossBar.Color.YELLOW, BossBar.Style.PROGRESS);
    private final Set<UUID> fought = new HashSet<>();
    private final List<ItemStack> sack = new ArrayList<>();
    private final StiltLeg[] legs = new StiltLeg[2];
    private int inState, rest = 60, falls, chain, idle, stomps, rush;
    private boolean winded;
    private Vec3d course = Vec3d.ZERO, tip = Vec3d.ZERO, mark = Vec3d.ZERO;
    private double low;
    private ServerPlayerEntity prey;

    public Stilter(EntityType<? extends Stilter> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
        noClip = true;
        ignoreCameraFrustum = true;
        experiencePoints = 45;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 90).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.29).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.9).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("stilter_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    /** at - точка на землі. */
    public static Stilter create(ServerWorld w, Vec3d at, int level) {
        Stilter s = new Stilter(ModEntities.STILTER, w);
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(54 + level * 2.5);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(5.4 + level * 0.13);
        s.setHealth(s.getMaxHealth());
        Rules.harden(s, w);
        for (int i = 0; i < 4; i++) s.sack.add(new ItemStack(GOODS[w.random.nextInt(GOODS.length)]));
        s.low = at.y;
        s.tall(HIGH[0]);
        s.refreshPositionAndAngles(at.x, at.y + HIGH[0], at.z, w.random.nextInt(360), 0);
        s.bodyYaw = s.headYaw = s.getYaw();
        w.spawnEntity(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(TALL, HIGH[0]);
        b.add(LEAN, 0f);
    }

    @Override
    protected void initGoals() {
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        inState = 0;
        dataTracker.set(STATE, s);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    /** Якої висоти ходулі зараз. */
    public float tall() {
        return dataTracker.get(TALL);
    }

    private void tall(float v) {
        dataTracker.set(TALL, v);
    }

    /** У який бік падає, у градусах. */
    public float lean() {
        return dataTracker.get(LEAN);
    }

    public int falls() {
        return falls;
    }

    public StiltLeg leg(int i) {
        return legs[i];
    }

    public String plot() {
        return "state " + state() + " t" + inState + " tall " + tall() + " falls " + falls + " trick " + trick() + " warn " + windup() + " rest " + rest + " hp " + Math.round(getHealth()) + " legs " + (legs[0] == null ? "-" : Math.round(legs[0].whole)) + "/" + (legs[1] == null ? "-" : Math.round(legs[1].whole)) + " sack " + sack.size();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 71 || Wonder.off || d.level < 8 || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000, tod = w.getTimeOfDay() % 24000;
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || tod < 12300 || tod > 21000 || !w.isSkyVisible(p.getBlockPos().up()) || p.getAttachedOrElse(last, -9L) + 7 > day || !Wonder.may(p) || p.getRandom().nextInt(30) != 0) return;
        for (int i = 0; i < 12; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = 38 + p.getRandom().nextInt(12), x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r;
            if (!w.isChunkLoaded(net.minecraft.util.math.ChunkPos.toLong(MathHelper.floor(x) >> 4, MathHelper.floor(z) >> 4))) continue;
            double y = floor(w, x, z);
            if (Math.abs(y - p.getY()) > 14 || !w.getFluidState(net.minecraft.util.math.BlockPos.ofFloored(x, y - 0.5, z)).isEmpty()) continue;
            p.setAttached(last, day);
            create(w, new Vec3d(x, y, z), d.level);
            return;
        }
    }

    /** Земля під кронами: він їх просто переступає. */
    static double floor(World w, double x, double z) {
        return w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, MathHelper.floor(x), MathHelper.floor(z));
    }

    // ---- Ходулі ----

    /** Де кріпиться ходуля: стегно. */
    public Vec3d hip(int i, float delta) {
        float yaw = MathHelper.lerpAngleDegrees(delta, prevBodyYaw, bodyYaw);
        return getLerpedPos(delta).add(Vec3d.fromPolar(0, yaw + (i == 0 ? -90 : 90)).multiply(0.34)).add(0, 0.15, 0);
    }

    private void stands() {
        for (int i = 0; i < 2; i++) if (legs[i] == null || legs[i].isRemoved()) {
            Vec3d at = hip(i, 1);
            legs[i] = StiltLeg.of(this, i, new Vec3d(at.x, floor(getWorld(), at.x, at.z), at.z), 16 + 0.34f * (float) getAttributeBaseValue(EntityAttributes.GENERIC_MAX_HEALTH) * 0.5f);
        }
    }

    private void drops() {
        for (int i = 0; i < 2; i++) if (legs[i] != null) {
            legs[i].discard();
            legs[i] = null;
        }
    }

    /** Рубонули ходулю. */
    void chopped(StiltLeg leg, DamageSource source, float amount) {
        if (state() != ALOFT || leg.whole <= 0) return;
        ServerWorld w = (ServerWorld) getWorld();
        leg.whole -= amount;
        leg.shook();
        w.playSound(null, leg.getX(), leg.getY() + 1, leg.getZ(), SoundEvents.BLOCK_WOOD_BREAK, SoundCategory.HOSTILE, 1.2f, 0.7f);
        w.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, net.minecraft.block.Blocks.DARK_OAK_PLANKS.getDefaultState()), leg.getX(), leg.getY() + 1.1, leg.getZ(), 14, 0.15, 0.3, 0.15, 0.05);
        if (source.getAttacker() instanceof ServerPlayerEntity p) {
            fought.add(p.getUuid());
            prey = p;
        }
        if (leg.whole > 0) return;
        Vec3d side = leg.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (side.lengthSquared() < 0.1) side = Vec3d.fromPolar(0, bodyYaw + (leg.side() == 0 ? -90 : 90));
        tip = side.normalize();
        low = floor(w, getX() + tip.x * 4, getZ() + tip.z * 4);
        dataTracker.set(LEAN, Fauna.bearing(tip.x, tip.z));
        dataTracker.set(WINDUP, 0);
        chain = stomps = rush = 0;
        state(FALLS);
        mind.breaks();
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.HOSTILE, 1.4f, 0.7f);
        playSound(SoundEvents.ENTITY_PILLAGER_HURT, 2, 0.6f);
        for (ServerPlayerEntity p : Wits.party(this, 30)) ShadowLogic.say(p, "stilter_falls");
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, new Vec3d(getX() + tip.x * 4, low, getZ() + tip.z * 4), 2.6f, 0, 24));
    }

    /** Крок однієї ходулі. Той, на кого вона опустилася, знає про це. */
    void landed(StiltLeg leg, boolean hard) {
        ServerWorld w = (ServerWorld) getWorld();
        Vec3d at = leg.getPos();
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.HOSTILE, hard ? 1.6f : 1, hard ? 0.5f : 0.62f);
        boolean runs = rush > 0 || trick() == TRAMPLE && rest > 30;
        if (runs) ShadowLogic.fx(leg, Net.Fx.at(Net.FX_RING, at, 1.7f, 0, 8));
        if (hard) {
            ShadowLogic.fx(leg, Net.Fx.at(Net.FX_RING, at, 2.2f, 0, 9));
            w.playSound(null, at.x, at.y, at.z, ModSounds.SLAM, SoundCategory.HOSTILE, 0.8f, 1.2f);
        }
        double r = hard ? 1.55 : runs ? 1.5 : 0.85;
        for (ServerPlayerEntity p : Blows.prey(w, at, 3)) if (p.getPos().subtract(at).horizontalLength() < r && Math.abs(p.getY() - at.y) < 1.6) hurts(p, hard ? 1.1f : 0.7f, 0.5);
    }

    // ---- Думки ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        inState++;
        List<ServerPlayerEntity> all = Wits.party(this, 48);
        if (age % 10 == 0) {
            bar.setPercent(getHealth() / getMaxHealth());
            for (ServerPlayerEntity p : List.copyOf(bar.getPlayers())) if (p.squaredDistanceTo(this) > 54 * 54 || p.getWorld() != w) bar.removePlayer(p);
            for (ServerPlayerEntity p : all) {
                double far = p.getPos().subtract(getPos()).horizontalLength();
                if (far < 26 && fought.add(p.getUuid())) {
                    ShadowLogic.say(p, "stilter_near");
                    Lore.open(p, Lore.Page.STILTER);
                    Lore.say(p, Lore.Line.STILTER);
                }
                if (fought.contains(p.getUuid())) bar.addPlayer(p);
            }
            steals(w);
        }
        idle = all.isEmpty() ? idle + 1 : 0;
        if (idle > 400 || w.isDay() && age > 1200 && state() == ALOFT && age % 20 == 0 && random.nextInt(24) == 0) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "stilter_gone");
            drops();
            ShadowLogic.puff(this, 20);
            discard();
            return;
        }
        mind.tick();
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.isSpectator() || prey.isCreative() || flat(prey) > 46 || age % 80 == 0 && windup() == 0) prey = Wits.pick(this, 44, q -> fought.contains(q.getUuid()) ? 0 : 8);
        switch (state()) {
            case ALOFT -> aloft(w);
            case FALLS -> {
                float t = Math.min(1, inState / 15f), high = HIGH[Math.min(2, falls)];
                Vec3d at = getPos().add(tip.multiply(0.28));
                tall(Math.max(0, high * (1 - t * t)));
                setPosition(at.x, low + high * (1 - t * t), at.z);
                if (t < 1) return;
                lands(w);
            }
            case LIES -> {
                if (inState < (Wits.level(this) > 1 ? 88 : 112)) return;
                falls++;
                playSound(SoundEvents.ENTITY_PILLAGER_AMBIENT, 2, 0.6f);
                if (falls >= HIGH.length) {
                    state(FOOT);
                    noClip = false;
                    setNoGravity(false);
                    rest = 20;
                    for (ServerPlayerEntity p : all) ShadowLogic.say(p, "stilter_foot");
                } else state(RISES);
            }
            case RISES -> {
                float t = Math.min(1, inState / 24f), high = HIGH[falls];
                t = t * t * (3 - 2 * t);
                tall(high * t);
                setPosition(getX(), low + high * t, getZ());
                if (inState < 24) return;
                state(ALOFT);
                rest = 26;
                stands();
            }
            default -> foot(w);
        }
    }

    private double flat(Entity e) {
        return e.getPos().subtract(getPos()).horizontalLength();
    }

    private void lands(ServerWorld w) {
        state(LIES);
        tall(0);
        drops();
        setPosition(getX(), low, getZ());
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 0.4, 0), 2.4f, 0, 14));
        Blows.quake(this, getPos(), 5.6f, 14, 0, e -> hurts((ServerPlayerEntity) e, 0.9f, 0.9));
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_BUNDLE_DROP_CONTENTS, SoundCategory.HOSTILE, 2, 0.7f);
        for (int i = 0; i < 2 && !sack.isEmpty(); i++) spill(w, sack.remove(sack.size() - 1)); // сиплеться чуже добро
        for (ServerPlayerEntity p : Wits.party(this, 30)) ShadowLogic.say(p, "stilter_lies");
    }

    private void spill(ServerWorld w, ItemStack s) {
        ItemEntity e = new ItemEntity(w, getX(), getY() + 0.8, getZ(), s, (random.nextDouble() - 0.5) * 0.35, 0.34, (random.nextDouble() - 0.5) * 0.35);
        e.addCommandTag("shadowself_spilt");
        e.setPickupDelay(10);
        w.spawnEntity(e);
    }

    /** Що нагледів на землі: до нього й іде, забувши про бійку. Тож річ - ще й принада. */
    private ItemEntity bait;

    /** Підбирає все, що лежить, і кладе в мішок. Поверне той, хто його здолає. */
    private void steals(ServerWorld w) {
        bait = null;
        if (state() != ALOFT || sack.size() > 22) return;
        Vec3d at = new Vec3d(getX(), getY() - tall(), getZ());
        for (ItemEntity i : w.getEntitiesByClass(ItemEntity.class, net.minecraft.util.math.Box.of(at, 28, 8, 28), i -> i.isAlive() && i.age > 30 && !i.getCommandTags().contains("shadowself_spilt"))) {
            if (i.getPos().subtract(at).horizontalLength() > 2.6) {
                if (bait == null || i.squaredDistanceTo(at) < bait.squaredDistanceTo(at)) bait = i;
                continue;
            }
            sack.add(i.getStack().copy());
            ShadowLogic.fx(i, Net.Fx.at(Net.FX_TRAIL, i.getPos(), 0.6f, 0, 8));
            i.discard();
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BUNDLE_INSERT, SoundCategory.HOSTILE, 1.4f, 0.6f);
            for (ServerPlayerEntity p : Wits.party(this, 24)) ShadowLogic.say(p, "stilter_steals", i.getStack().getName());
            break;
        }
    }

    private void aloft(ServerWorld w) {
        stands();
        double ground = floor(w, getX(), getZ()), y = getY() + MathHelper.clamp(ground + tall() - getY(), -0.3, 0.3);
        if (prey == null) { // іде собі полем
            if (course.lengthSquared() < 0.01 || age % 200 == 0) course = Vec3d.fromPolar(0, random.nextInt(360));
            strides(course.multiply(0.09), y);
            return;
        }
        double far = flat(prey);
        Vec3d to = prey.getPos().subtract(getPos()).multiply(1, 0, 1), dir = far < 0.1 ? Vec3d.fromPolar(0, bodyYaw) : to.normalize();
        face(prey.getPos(), rush > 0 ? 2 : 7);
        if (stomps > 0) { // ступає саме туди, де темніє коло
            strides(dir.multiply(Math.min(0.1, far * 0.03)), y);
            if (--sinceStomp > 0) return;
            stomps--;
            sinceStomp = 15;
            StiltLeg leg = legs[stomps % 2];
            Vec3d at = mind.aim(prey, 13);
            at = new Vec3d(at.x, floor(w, at.x, at.z), at.z);
            if (at.subtract(getPos()).horizontalLength() < 9) {
                ShadowLogic.fx(leg, Net.Fx.at(Net.FX_PUDDLE, at, 1.5f, 0, 20));
                leg.stab(at, 14);
            }
            if (stomps == 0) after();
            return;
        }
        if (rush > 0) { // навпростець, великими кроками
            strides(course.multiply(0.42), y);
            if (--rush == 0) after();
            return;
        }
        if (windup() > 0) {
            strides(Vec3d.ZERO, y);
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            if (n == 0) strike(w, far);
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 50);
        }
        if (rest <= 0 && far < 24 && fought.contains(prey.getUuid())) {
            List<Integer> can = new ArrayList<>();
            if (far < 9) can.add(STOMP);
            if (far < 8) can.add(SWEEP);
            can.add(JUNK);
            if (far > 6) can.add(TRAMPLE);
            int t = Sense.taste(mind, can, random);
            if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.06f)) {
                chain = 2;
                winded = true;
                mind.opens(2);
            }
            start(t);
            return;
        }
        if (bait != null && bait.isAlive()) { // бачить, що лежить, і йде по нього
            face(bait.getPos(), 7);
            strides(bait.getPos().subtract(getPos()).multiply(1, 0, 1).normalize().multiply(0.17), y);
            return;
        }
        boolean near = fought.contains(prey.getUuid());
        Vec3d want = !near ? dir.multiply(0.1) : far > 6.5 ? dir.multiply(0.2) : far < 3.2 ? dir.multiply(-0.13) : dir.rotateY((age / 130) % 2 == 0 ? 1.57f : -1.57f).multiply(0.11);
        strides(want, y);
    }

    private int sinceStomp;

    /** Тіло пливе рівно, а ходулі по черзі його наздоганяють. */
    private void strides(Vec3d v, double y) {
        setVelocity(getVelocity().multiply(0.7).add(v.multiply(0.3)).multiply(1, 0, 1));
        Vec3d go = getVelocity();
        setPosition(getX() + go.x, y, getZ() + go.z);
        for (int i = 0; i < 2; i++) {
            StiltLeg leg = legs[i], other = legs[1 - i];
            if (leg == null || other == null || leg.steps() || other.steps()) continue;
            Vec3d hip = hip(i, 1), off = hip.subtract(leg.getPos()).multiply(1, 0, 1);
            double reach = Math.min(2.6, tall() * 0.34);
            if (off.length() < reach || off.length() < hip(1 - i, 1).subtract(other.getPos()).multiply(1, 0, 1).length()) continue;
            Vec3d at = hip.add(go.multiply(1, 0, 1).multiply(Math.min(13, 2.2 / Math.max(0.05, go.horizontalLength())))).add(off.lengthSquared() > 0 ? off.normalize().multiply(0.5) : Vec3d.ZERO);
            if (rush > 0 && prey != null) { // мчить, але ступити норовить таки на тебе
                Vec3d you = Blows.ahead(prey, 6).subtract(at).multiply(1, 0, 1);
                if (you.length() < 3.2) at = at.add(you);
            }
            leg.step(new Vec3d(at.x, floor(getWorld(), at.x, at.z), at.z), go.horizontalLength() > 0.3 ? 7 : 12);
        }
    }

    private void after() {
        rest = Wits.rest(this, chain > 0 ? 10 : 46);
        mind.learns();
        mind.next();
        if (chain > 0) chain--;
    }

    private void foot(ServerWorld w) {
        if (prey == null) return;
        double far = flat(prey);
        getLookControl().lookAt(prey, 40, 40);
        if (windup() > 0) {
            getNavigation().stop();
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            if (n > 4) face(prey.getPos(), 20);
            if (n == 0) strike(w, far);
            return;
        }
        if (rest > 0) rest--;
        if (rest <= 0 && far < 12 && Math.abs(prey.getY() - getY()) < 3) {
            start(far < 4 ? random.nextInt(4) == 0 ? TOSS : FLAIL : far < 11 && random.nextInt(3) > 0 ? TOSS : FLAIL);
            return;
        }
        if (age % 6 == 0) getNavigation().startMovingTo(prey, far < 5 ? 0.9 : 1.2);
    }

    public void wish(int t) {
        chain = stomps = rush = 0;
        winded = false;
        rest = 0;
        if (prey == null) prey = Wits.pick(this, 44, q -> 0);
        if (prey != null) fought.add(prey.getUuid());
        start(t);
    }

    public void still(int ticks) {
        rest = ticks;
        chain = stomps = rush = 0;
    }

    private void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(11, Math.round(WARN[t] * (chain > 0 && winded ? 0.82f : 1))));
        playSound(SoundEvents.ENTITY_PILLAGER_AMBIENT, 1.8f, 0.55f);
        mark = prey.getPos();
    }

    private void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void strike(ServerWorld w, double far) {
        switch (trick()) {
            case STOMP -> {
                stomps = 3 + (Wits.level(this) > 1 ? 1 : 0);
                sinceStomp = 1;
                return;
            }
            case TRAMPLE -> {
                course = mind.aim(prey, 20).subtract(getPos()).multiply(1, 0, 1).normalize();
                rush = (int) MathHelper.clamp((far + 7) / 0.42, 18, 46);
                playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1, 1.4f);
                return;
            }
            case SWEEP -> { // ходуля креслить коло при самій землі: перестрибнути
                Vec3d at = new Vec3d(getX(), floor(w, getX(), getZ()), getZ());
                w.playSound(null, at.x, at.y, at.z, ModSounds.WHOOSH, SoundCategory.HOSTILE, 1.6f, 0.6f);
                Blows.quake(this, at, 8.5f, 17, 0, e -> hurts((ServerPlayerEntity) e, 1, 1));
            }
            case JUNK -> {
                int n = 4 + Wits.level(this);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || state() != ALOFT || prey == null) return false;
                    if (t % 6 != 0) return true;
                    Vec3d at = t == 0 ? prey.getPos() : Blows.ahead(prey, 14).add((random.nextDouble() - 0.5) * 5, 0, (random.nextDouble() - 0.5) * 5);
                    junk(w, new Vec3d(at.x, floor(w, at.x, at.z), at.z));
                    return t / 6 + 1 < n;
                });
            }
            case FLAIL -> {
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.8f);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 3.6f, 0, 9));
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 4.4)) if (Math.abs(p.getY() - getY()) < 2 && flat(p) < 3.8) hurts(p, 1.15f, 1.4);
            }
            default -> {
                for (int i = 0; i < 3; i++) {
                    int k = i;
                    Vec3d at = Skills.ground(w, mark.add(mind.aim(prey, 16).subtract(mark).multiply(0.5 * i)).add(0, 0.6, 0));
                    ShadowTasks.run(t -> {
                        if (t < k * 5) return true;
                        if (!isRemoved() && isAlive()) junk(w, at);
                        return false;
                    });
                }
            }
        }
        after();
    }

    /** Із мішка летить мотлох: горщик, табуретка, старий чобіт. Упаде туди, де темніє коло. */
    private void junk(ServerWorld w, Vec3d at) {
        int fly = 22;
        Vec3d from = getPos().add(0, 2.2, 0), way = at.subtract(from);
        Item[] what = {Items.FLOWER_POT, Items.LEATHER_BOOTS, Items.IRON_SHOVEL, Items.CAULDRON, Items.BUCKET, Items.BELL, Items.PUMPKIN, Items.LANTERN, Items.ANVIL};
        ShadowBolt b = new ShadowBolt(this, w, 0, 0);
        b.becomeJunk(new ItemStack(what[random.nextInt(what.length)]));
        b.setPosition(from);
        b.setVelocity(way.x / 20, (way.y + 0.5 * 0.05 * fly * fly) / 20, way.z / 20);
        w.spawnEntity(b);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.4f, 0, fly + 8));
        w.playSound(null, from.x, from.y, from.z, ModSounds.WHOOSH, SoundCategory.HOSTILE, 1, 0.9f);
        ShadowTasks.run(t -> {
            if (t < fly) return true;
            b.discard();
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, at.add(0, 0.3, 0), 1.5f, 0, 11));
            w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_DECORATED_POT_SHATTER, SoundCategory.HOSTILE, 1.3f, 0.8f);
            if (isRemoved()) return false;
            for (ServerPlayerEntity p : Blows.prey(w, at, 3.4)) if (p.getPos().subtract(at).horizontalLength() < 1.7 && Math.abs(p.getY() - at.y) < 2.2) hurts(p, 0.85f, 0.4);
            return false;
        });
    }

    private void hurts(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part) && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.IN_WALL) || source.isOf(net.minecraft.entity.damage.DamageTypes.FALL)) return false;
        float k = state() == LIES ? 1.4f : state() == ALOFT ? 0.4f : 1;
        if (source.getAttacker() instanceof ServerPlayerEntity p) fought.add(p.getUuid());
        return super.damage(source, mind.hurts(amount * k));
    }

    // ---- Дрібниці ----

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        for (ServerPlayerEntity p : Wits.party(this, 48)) {
            if (!fought.contains(p.getUuid())) continue;
            Path.done(p, Path.STILTER);
            ShadowLogic.task(p, "stilter", 0.25f);
            ShadowLogic.say(p, "stilter_dead");
        }
        for (ItemStack s : sack) dropStack(s);
        sack.clear();
        dropStack(new ItemStack(STILTS));
        dropStack(new ItemStack(ModItems.ESSENCE, 4 + random.nextInt(3)));
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        drops();
        bar.clearPlayers();
    }

    /** Відійшов, помер або телепортувався далеко: смужка не має залипати на екрані. */
    @Override
    public void onStoppedTrackingBy(net.minecraft.server.network.ServerPlayerEntity p) {
        super.onStoppedTrackingBy(p);
        bar.removePlayer(p);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        drops();
        bar.clearPlayers();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_PILLAGER_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.6f;
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return state() == FOOT;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    // ---- Вигляд ----

    /** Замах, удар, лежить, падає, пішки. */
    private final float[] mood = new float[5], lastMood = new float[5];
    private int was, blow = 99;

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int n = windup();
        if (was > 0 && n == 0) blow = 0;
        else if (blow < 99) blow++;
        was = n;
        mood[0] += ((n > 0 ? 1 : 0) - mood[0]) * (n > 0 ? 0.24f : 0.6f);
        mood[1] += ((blow < 8 ? 1 : 0) - mood[1]) * (blow < 8 ? 0.6f : 0.22f);
        mood[2] += ((state() == LIES ? 1 : 0) - mood[2]) * (state() == LIES ? 0.5f : 0.12f);
        mood[3] += ((state() == FALLS ? 1 : 0) - mood[3]) * 0.3f;
        mood[4] += ((state() == FOOT ? 1 : 0) - mood[4]) * 0.15f;
    }
}
