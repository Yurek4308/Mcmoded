package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Equipment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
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
 * Водолаз. Виходить із моря в мідному скафандрі, а шланг тягнеться в глибину. Поки шланг цілий, мідь майже не пробити.
 * Перерубаєш, і повітря б'є з нього, мов із кульки: бий, поки він не дістався до обірваного кінця.
 */
public class Diver extends HostileEntity {
    /** Якір на ланцюгу; свинцеві чоботи; пара з клапана; шмагає шлангом по всій довжині; море з-під ніг - ті самі числа, що й у client/Copper. */
    public static final int ANCHOR = 0, STOMP = 1, STEAM = 2, LASH = 3, GEYSER = 4;
    /** Ходить на шлангу; свистить повітрям; задихається на колінах; іде по обірваний кінець; без шланга зовсім. */
    public static final int FED = 0, BLOWS = 1, GASPS = 2, REACHES = 3, EMPTY = 4;
    private static final int[] WARN = {19, 20, 20, 18, 20};
    private static final int LINKS = 7;
    public static final double REACH = 30;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.INTEGER), CAST = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> AX = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.FLOAT), AY = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.FLOAT), AZ = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<BlockPos> DEEP = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.BLOCK_POS);
    /** Скільки петель шланга ще при ньому: решта лишилась лежати. */
    private static final TrackedData<Integer> CUT = DataTracker.registerData(Diver.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    /** Його шолом: дихаєш під водою, бачиш дно й ходиш ним, як по землі. */
    public static final Item HELMET = Registry.register(Registries.ITEM, ShadowSelf.id("diver_helmet"), new Helmet(new Item.Settings().maxCount(1).maxDamage(600).rarity(Rarity.EPIC)));

    private final Wits.Mind mind = new Wits.Mind(this);
    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.diver"), BossBar.Color.GREEN, BossBar.Style.PROGRESS);
    private final Set<UUID> fought = new HashSet<>();
    private final HoseLink[] hose = new HoseLink[LINKS];
    private Vec3d deep = Vec3d.ZERO, end = Vec3d.ZERO, blown = Vec3d.ZERO;
    private float whole, most;
    private int inState, rest = 50, cuts, chain, idle, steam;
    private float steamYaw;
    private boolean winded;
    private ServerPlayerEntity prey;

    public Diver(EntityType<? extends Diver> type, World world) {
        super(type, world);
        setPersistent();
        setPathfindingPenalty(PathNodeType.WATER, 0);
        setPathfindingPenalty(PathNodeType.WATER_BORDER, 0);
        experiencePoints = 45;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 90).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.235).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 40);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("diver_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    /** at - де стає на дно; deep - звідки тягнеться шланг. */
    public static Diver create(ServerWorld w, Vec3d at, Vec3d deep, int level) {
        Diver d = new Diver(ModEntities.DIVER, w);
        d.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(56 + level * 2.5);
        d.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(5.4 + level * 0.13);
        d.setHealth(d.getMaxHealth());
        Rules.harden(d, w);
        d.deep = deep;
        d.most = d.whole = 18 + level * 0.9f;
        d.dataTracker.set(DEEP, BlockPos.ofFloored(deep));
        d.refreshPositionAndAngles(at.x, at.y, at.z, Fauna.bearing(at.x - deep.x, at.z - deep.z), 0);
        d.bodyYaw = d.headYaw = d.getYaw();
        w.spawnEntity(d);
        return d;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(CAST, 0);
        b.add(AX, 0f);
        b.add(AY, 0f);
        b.add(AZ, 0f);
        b.add(DEEP, BlockPos.ORIGIN);
        b.add(CUT, LINKS);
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

    /** Політ якоря: скільки тіків ще лишилося з FLY. */
    public static final int FLY = 34;

    public int cast() {
        return dataTracker.get(CAST);
    }

    public Vec3d aim() {
        return new Vec3d(dataTracker.get(AX), dataTracker.get(AY), dataTracker.get(AZ));
    }

    public Vec3d deep() {
        return Vec3d.ofBottomCenter(dataTracker.get(DEEP));
    }

    /** Петлі від нуля до цього числа лежать при морі, решта при ньому; LINKS - шланг цілий. */
    public int cut() {
        return dataTracker.get(CUT);
    }

    public boolean fed() {
        return state() == FED;
    }

    public HoseLink link(int i) {
        return hose[i];
    }

    public String plot() {
        return "state " + state() + " t" + inState + " hose " + Math.round(whole) + "/" + Math.round(most) + " cuts " + cuts + " trick " + trick() + " warn " + windup() + " rest " + rest + " hp " + Math.round(getHealth());
    }

    // ---- Поява ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        helmet(p);
        if (p.age % 100 != 37 || Wonder.off || d.level < 7 || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000, tod = w.getTimeOfDay() % 24000;
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || (tod < 12800 || tod > 22200) && !w.isRaining() || !w.isSkyVisible(p.getBlockPos().up()) || p.getAttachedOrElse(last, -9L) + 7 > day || !Wonder.may(p) || p.getRandom().nextInt(14) != 0) return;
        if (comes(p, d.level) != null) p.setAttached(last, day);
    }

    /** Шукає море поруч і виходить із нього. */
    public static Diver comes(ServerPlayerEntity p, int level) {
        ServerWorld w = p.getServerWorld();
        for (int i = 0; i < 22; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = 13 + p.getRandom().nextInt(15);
            Vec3d at = bottom(w, p.getX() + Math.cos(a) * r, p.getZ() + Math.sin(a) * r, 3);
            if (at == null || Math.abs(at.y - p.getY()) > 18) continue;
            Vec3d out = new Vec3d(Math.cos(a), 0, Math.sin(a)), deep = null;
            for (int k = 14; k >= 4 && deep == null; k -= 2) deep = bottom(w, at.x + out.x * k, at.z + out.z * k, 3);
            if (deep == null) continue;
            return create(w, at, deep, level);
        }
        return null;
    }

    /** Дно, над яким принаймні стільки води. */
    private static Vec3d bottom(ServerWorld w, double x, double z, int depth) {
        int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
        if (!w.isChunkLoaded(net.minecraft.util.math.ChunkPos.toLong(bx >> 4, bz >> 4))) return null;
        int floor = w.getTopY(Heightmap.Type.OCEAN_FLOOR, bx, bz), top = w.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
        if (top - floor < depth || !w.getFluidState(new BlockPos(bx, top - 1, bz)).isIn(FluidTags.WATER)) return null;
        return new Vec3d(bx + 0.5, floor, bz + 0.5);
    }

    // ---- Шланг ----

    /** Клапан на спині. */
    public Vec3d valve(float delta) {
        float yaw = MathHelper.lerpAngleDegrees(delta, prevBodyYaw, bodyYaw);
        return getLerpedPos(delta).add(Vec3d.fromPolar(0, yaw + 180).multiply(0.5)).add(0, 1.55, 0);
    }

    /** Де лежить шланг на частці t від моря до спини. */
    private Vec3d lies(double t, Vec3d from, Vec3d to) {
        Vec3d way = to.subtract(from), at = from.add(way.multiply(t));
        double far = way.horizontalLength(), wave = Math.sin(t * 9 + getId()) * Math.min(1.5, Math.max(0, 17 - far) * 0.14) * Math.sin(t * Math.PI);
        if (far > 0.1) at = at.add(-way.z / far * wave, 0, way.x / far * wave);
        double y = getWorld().getTopY(Heightmap.Type.OCEAN_FLOOR, MathHelper.floor(at.x), MathHelper.floor(at.z)), up = Math.max(0, t - 0.86) / 0.14;
        if (Math.abs(y - at.y) > 7) y = at.y;
        return new Vec3d(at.x, MathHelper.lerp(up, y, to.y - 0.6), at.z);
    }

    private void hose(ServerWorld w) {
        int n = cut();
        for (int i = 0; i < LINKS; i++) {
            if (i >= n) { // цей кінець теліпається за спиною
                if (hose[i] != null) hose[i].discard();
                hose[i] = null;
                continue;
            }
            Vec3d at = n < LINKS ? lies((i + 1.0) / (n + 0.01), deep, end) : lies((i + 1.0) / (LINKS + 1), deep, valve(1));
            if (hose[i] == null || hose[i].isRemoved()) hose[i] = HoseLink.of(this, i, at);
            hose[i].setPosition(hose[i].getPos().add(at.subtract(hose[i].getPos()).multiply(0.35)));
        }
    }

    private void drops() {
        for (int i = 0; i < LINKS; i++) if (hose[i] != null) {
            hose[i].discard();
            hose[i] = null;
        }
    }

    /** Рубонули шланг. */
    void chopped(HoseLink l, DamageSource source, float amount) {
        if (state() != FED || l.index() == 0) return;
        ServerWorld w = (ServerWorld) getWorld();
        if (source.isIn(DamageTypeTags.IS_PROJECTILE)) amount *= 0.5f;
        whole -= amount;
        l.shook();
        w.playSound(null, l.getX(), l.getY(), l.getZ(), SoundEvents.ENTITY_SHULKER_HURT_CLOSED, SoundCategory.HOSTILE, 1.2f, 0.6f);
        w.spawnParticles(ModParticles.BUBBLE, l.getX(), l.getY() + 0.3, l.getZ(), 12, 0.2, 0.2, 0.2, 0.1);
        if (source.getAttacker() instanceof ServerPlayerEntity p) {
            fought.add(p.getUuid());
            prey = p;
        }
        if (whole > 0) return;
        cuts++;
        end = l.getPos();
        dataTracker.set(CUT, Math.max(1, l.index()));
        dataTracker.set(WINDUP, 0);
        dataTracker.set(CAST, 0);
        chain = steam = 0;
        mind.breaks();
        state(BLOWS);
        blown = Vec3d.fromPolar(0, random.nextInt(360));
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_BREEZE_SHOOT, SoundCategory.HOSTILE, 2, 0.5f);
        w.playSound(null, end.x, end.y, end.z, SoundEvents.ENTITY_LEASH_KNOT_BREAK, SoundCategory.HOSTILE, 1.5f, 0.6f);
        for (ServerPlayerEntity p : Wits.party(this, 30)) ShadowLogic.say(p, "diver_cut");
    }

    // ---- Думки ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        inState++;
        List<ServerPlayerEntity> all = Wits.party(this, 44);
        if (age % 10 == 0) {
            bar.setPercent(getHealth() / getMaxHealth());
            for (ServerPlayerEntity p : List.copyOf(bar.getPlayers())) if (p.squaredDistanceTo(this) > 50 * 50 || p.getWorld() != w) bar.removePlayer(p);
            for (ServerPlayerEntity p : all) {
                if (distanceTo(p) < 20 && fought.add(p.getUuid())) {
                    ShadowLogic.say(p, "diver_near");
                    Lore.open(p, Lore.Page.DIVER);
                    Lore.say(p, Lore.Line.DIVER);
                }
                if (fought.contains(p.getUuid())) bar.addPlayer(p);
            }
        }
        idle = all.isEmpty() ? idle + 1 : 0;
        if (idle > 400 || w.isDay() && !w.isRaining() && age > 1600 && state() == FED && age % 20 == 0 && random.nextInt(20) == 0) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "diver_gone");
            drops();
            ShadowLogic.puff(this, 20);
            discard();
            return;
        }
        mind.tick();
        hose(w);
        if (cast() > 0) dataTracker.set(CAST, cast() - 1);
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.isSpectator() || prey.isCreative() || distanceTo(prey) > 44 || age % 80 == 0 && windup() == 0) prey = Wits.pick(this, 42, q -> fought.contains(q.getUuid()) ? 0 : 8);
        switch (state()) {
            case BLOWS -> { // повітря б'є зі спини, і його носить берегом, мов кульку
                getNavigation().stop();
                if (age % 7 == 0) blown = blown.rotateY((random.nextFloat() - 0.5f) * 2.6f);
                Vec3d go = blown.multiply(0.42 * (1 - inState / 46.0));
                if (!Sense.safe(this, blown, 2)) blown = blown.multiply(-1);
                setVelocity(go.x, inState % 9 == 1 ? 0.24 : getVelocity().y, go.z);
                float yaw = getYaw() + 31;
                setYaw(yaw);
                bodyYaw = headYaw = yaw;
                Vec3d v = valve(1);
                w.spawnParticles(ModParticles.STEAM, v.x, v.y, v.z, 4, 0.06, 0.06, 0.06, 0.16);
                if (age % 5 == 0) w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_BREEZE_SLIDE, SoundCategory.HOSTILE, 0.9f, 1.4f);
                if (inState > 46) state(GASPS);
            }
            case GASPS -> {
                getNavigation().stop();
                if (inState == 1) for (ServerPlayerEntity p : all) ShadowLogic.say(p, "diver_gasps");
                if (age % 14 == 0) {
                    playSound(SoundEvents.ENTITY_PLAYER_HURT_DROWN, 1.2f, 0.5f);
                    w.spawnParticles(ModParticles.BUBBLE, getX(), getY() + 1.7, getZ(), 5, 0.25, 0.2, 0.25, 0.04);
                }
                if (inState < (Wits.level(this) > 1 ? 84 : 104)) return;
                if (cuts >= 3) {
                    state(EMPTY);
                    rest = 20;
                    for (ServerPlayerEntity p : all) ShadowLogic.say(p, "diver_empty");
                } else {
                    state(REACHES);
                    for (ServerPlayerEntity p : all) ShadowLogic.say(p, "diver_reaches");
                }
            }
            case REACHES -> { // ступає до обірваного кінця; не пустиш - так і лишиться
                double far = end.subtract(getPos()).horizontalLength();
                face(end, 12);
                if (far < 1.5 || inState > 260) {
                    whole = most * (0.8f - 0.15f * cuts);
                    dataTracker.set(CUT, LINKS);
                    state(FED);
                    rest = 24;
                    w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_IRON_GOLEM_REPAIR, SoundCategory.HOSTILE, 1.4f, 0.7f);
                    for (ServerPlayerEntity p : all) ShadowLogic.say(p, "diver_plugs");
                    return;
                }
                if (age % 6 == 0 && !getNavigation().startMovingTo(end.x, end.y, end.z, 0.95)) {
                    Vec3d go = end.subtract(getPos()).multiply(1, 0, 1).normalize().multiply(0.11);
                    addVelocity(go.x, 0, go.z);
                }
            }
            default -> fights(w, all);
        }
    }

    private void fights(ServerWorld w, List<ServerPlayerEntity> all) {
        if (state() == EMPTY && age % 20 == 0) super.damage(getDamageSources().drown(), getMaxHealth() * 0.012f);
        if (state() == FED && age % 30 == 0 && getHealth() < getMaxHealth()) heal(1);
        if (steam > 0) {
            steams(w);
            return;
        }
        if (prey == null) return;
        double far = prey.getPos().subtract(getPos()).horizontalLength(), leash = getPos().subtract(deep).horizontalLength();
        getLookControl().lookAt(prey, 30, 30);
        if (windup() > 0) {
            getNavigation().stop();
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            if (n > 6) {
                face(prey.getPos(), 16);
                if (trick() == ANCHOR) aim(mind.aim(prey, 13));
            }
            if (n == 0) strike(w);
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 48);
        }
        if (rest <= 0 && far < 17 && fought.contains(prey.getUuid()) && Math.abs(prey.getY() - getY()) < 6) {
            List<Integer> can = new ArrayList<>();
            if (far > 4) can.add(ANCHOR);
            if (far < 6.5) can.add(STOMP);
            if (far < 7) can.add(STEAM);
            if (fed() && near(prey) < 3.2) can.add(LASH);
            if (Wits.level(this) > 0) can.add(GEYSER);
            if (!can.isEmpty()) {
                int t = Sense.taste(mind, can, random);
                if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.06f)) {
                    chain = 2;
                    winded = true;
                    mind.opens(2);
                }
                start(t);
                return;
            }
        }
        if (age % 7 != 0) return;
        Vec3d to = prey.getPos();
        if (leash > REACH && to.subtract(deep).horizontalLength() > leash) { // шланг натягнувся
            getNavigation().stop();
            if (age % 70 == 0) {
                playSound(SoundEvents.ENTITY_LEASH_KNOT_PLACE, 1.4f, 0.5f);
                if (hose[LINKS - 1] != null) hose[LINKS - 1].shook();
            }
            return;
        }
        if (far > 2.6) getNavigation().startMovingTo(to.x, to.y, to.z, state() == EMPTY ? 0.8 : far > 9 ? 1.15 : 0.9);
        else getNavigation().stop();
    }

    /** Як близько він до шланга. */
    private double near(ServerPlayerEntity p) {
        double best = 99;
        for (HoseLink l : hose) if (l != null) best = Math.min(best, l.distanceTo(p));
        return best;
    }

    private void aim(Vec3d at) {
        Vec3d g = Skills.ground((ServerWorld) getWorld(), at.add(0, 1.2, 0));
        dataTracker.set(AX, (float) g.x);
        dataTracker.set(AY, (float) g.y);
        dataTracker.set(AZ, (float) g.z);
    }

    private void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    public void wish(int t) {
        chain = steam = 0;
        winded = false;
        rest = 0;
        if (prey == null) prey = Wits.pick(this, 42, q -> 0);
        if (prey != null) fought.add(prey.getUuid());
        start(t);
    }

    /** Для перевірки: повітря скінчилося просто зараз. */
    public void burst() {
        cuts = 3;
        end = getPos();
        dataTracker.set(CUT, 1);
        state(EMPTY);
    }

    public void still(int ticks) {
        rest = ticks;
        chain = 0;
    }

    private void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        if (t == ANCHOR) aim(prey.getPos());
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(11, Math.round(WARN[t] * (chain > 0 && winded ? 0.82f : 1))));
        playSound(SoundEvents.ENTITY_DROWNED_AMBIENT_WATER, 1.6f, 0.5f);
    }

    private void after() {
        rest = Wits.rest(this, chain > 0 ? 10 : 44);
        mind.learns();
        mind.next();
        if (chain > 0) chain--;
    }

    private void strike(ServerWorld w) {
        switch (trick()) {
            case ANCHOR -> { // летить туди, де темніє коло; зачепив, і тягне до себе
                Vec3d at = aim();
                dataTracker.set(CAST, FLY);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.7f, 0, 20));
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.HOSTILE, 1.4f, 0.5f);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || state() != FED && state() != EMPTY) return false;
                    if (t < 11) return true;
                    w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.8f, 0.6f);
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at, 2.2f, 0, 9));
                    for (ServerPlayerEntity p : Blows.prey(w, at, 4)) if (p.getPos().subtract(at).horizontalLength() < 1.9 && Math.abs(p.getY() - at.y) < 2) {
                        hurts(p, 1.05f, 0);
                        Vec3d pull = getPos().subtract(p.getPos()).multiply(1, 0, 1);
                        double d = pull.length();
                        if (d > 2) {
                            pull = pull.normalize().multiply(Math.min(1.5, 0.35 + d * 0.11));
                            p.setVelocity(pull.x, 0.34, pull.z);
                            p.velocityModified = true;
                            ShadowLogic.say(p, "diver_hook");
                        }
                    }
                    return false;
                });
            }
            case STOMP -> {
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 1, 0.5f);
                Blows.quake(this, getPos(), 7, 15, 0, e -> hurts((ServerPlayerEntity) e, 1.05f, 0.9));
            }
            case STEAM -> {
                steam = 26;
                steamYaw = bodyYaw;
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.HOSTILE, 1.6f, 0.6f);
                return;
            }
            case LASH -> { // шланг підлітає й хльоскає по всій довжині
                w.playSound(null, getX(), getY(), getZ(), ModSounds.WHOOSH, SoundCategory.HOSTILE, 1.5f, 0.6f);
                for (int i = 1; i < LINKS; i++) if (hose[i] != null) {
                    hose[i].shook();
                    Vec3d a = hose[i].getPos(), b = i + 1 < LINKS && hose[i + 1] != null ? hose[i + 1].getPos() : a;
                    Blows.burst(this, a, 1.25f, 11, 0, e -> hurts((ServerPlayerEntity) e, 0.85f, 0.5));
                    if (a.squaredDistanceTo(b) > 4) Blows.burst(this, a.lerp(b, 0.5), 1.1f, 13, 0, e -> hurts((ServerPlayerEntity) e, 0.85f, 0.5));
                }
            }
            default -> {
                int n = 3 + Wits.level(this);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || prey == null || state() != FED && state() != EMPTY) return false;
                    if (t % 9 != 0) return true;
                    geyser(w, Skills.ground(w, (t == 0 ? prey.getPos() : Blows.ahead(prey, 12)).add(0, 0.6, 0)));
                    return t / 9 + 1 < n;
                });
            }
        }
        after();
    }

    /** Море б'є з-під ніг стовпом і підкидає. */
    private void geyser(ServerWorld w, Vec3d at) {
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.5f, 0, 24));
        ShadowTasks.run(t -> {
            if (t < 16) return true;
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.HOSTILE, 1.2f, 0.7f);
            w.spawnParticles(ModParticles.SPRAY, at.x, at.y + 0.3, at.z, 60, 0.5, 0.2, 0.5, 0.4);
            w.spawnParticles(ModParticles.SPRAY, at.x, at.y + 1.6, at.z, 40, 0.35, 1.2, 0.35, 0);
            w.spawnParticles(ModParticles.STEAM, at.x, at.y + 0.5, at.z, 10, 0.3, 0.8, 0.3, 0.06);
            if (isRemoved()) return false;
            for (ServerPlayerEntity p : Blows.prey(w, at, 3.4)) if (p.getPos().subtract(at).horizontalLength() < 1.7 && Math.abs(p.getY() - at.y) < 2) {
                hurts(p, 0.8f, 0);
                p.setVelocity(p.getVelocity().x, 0.85, p.getVelocity().z);
                p.velocityModified = true;
            }
            return false;
        });
    }

    /** Пара б'є конусом і повільно веде вбік: обійти збоку. */
    private void steams(ServerWorld w) {
        getNavigation().stop();
        steam--;
        if (prey != null) steamYaw = MathHelper.stepUnwrappedAngleTowards(steamYaw, Fauna.bearing(prey.getX() - getX(), prey.getZ() - getZ()), 1.6f + Wits.level(this) * 0.5f);
        setYaw(steamYaw);
        bodyYaw = headYaw = steamYaw;
        Vec3d dir = Vec3d.fromPolar(0, steamYaw), from = getPos().add(0, 1.35, 0).add(dir.multiply(0.6));
        for (int i = 0; i < 7; i++) {
            Vec3d v = Vec3d.fromPolar((random.nextFloat() - 0.45f) * 16, steamYaw + (random.nextFloat() - 0.5f) * 34);
            w.spawnParticles(ModParticles.STEAM, from.x, from.y, from.z, 0, v.x, v.y, v.z, 0.5 + random.nextDouble() * 0.12);
        }
        if (steam % 4 == 0) {
            w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.HOSTILE, 0.7f, 1.1f);
            for (ServerPlayerEntity p : Blows.prey(w, getPos(), 7.4)) {
                Vec3d t = p.getPos().subtract(getPos());
                if (t.horizontalLength() > 6.8 || Math.abs(t.y) > 2.4 || t.horizontalLength() > 1 && t.multiply(1, 0, 1).normalize().dotProduct(dir) < 0.9) continue;
                hurts(p, 0.4f, 0.25);
            }
        }
        if (steam == 0) after();
    }

    private void hurts(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part) && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.DROWN) || source.isOf(net.minecraft.entity.damage.DamageTypes.IN_WALL)) return false;
        float k = state() == FED ? 0.28f : state() == GASPS ? 1.35f : 1;
        if (source.getAttacker() instanceof ServerPlayerEntity p) {
            fought.add(p.getUuid());
            if (state() == FED) {
                playSound(SoundEvents.BLOCK_COPPER_HIT, 1.2f, 0.7f);
                if (age % 30 < 8) ShadowLogic.say(p, "diver_copper");
            }
        }
        return super.damage(source, mind.hurts(amount * k));
    }

    // ---- Дрібниці ----

    /** Іде дном, як по землі. */
    @Override
    protected boolean shouldSwimInFluids() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ENTITY_IRON_GOLEM_STEP, 0.7f, 0.6f);
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        for (ServerPlayerEntity p : Wits.party(this, 44)) {
            if (!fought.contains(p.getUuid())) continue;
            Path.done(p, Path.DIVER);
            ShadowLogic.task(p, "diver", 0.25f);
            ShadowLogic.say(p, "diver_dead");
        }
        dropStack(new ItemStack(HELMET));
        dropStack(new ItemStack(Items.COPPER_INGOT, 5 + random.nextInt(5)));
        dropStack(new ItemStack(random.nextBoolean() ? Items.NAUTILUS_SHELL : Items.PRISMARINE_CRYSTALS, 2));
        dropStack(new ItemStack(Items.TROPICAL_FISH_BUCKET)); // той, хто насправді був усередині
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
        return SoundEvents.BLOCK_COPPER_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_DROWNED_DEATH_WATER;
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    // ---- Вигляд ----

    /** Замах, удар, задихається, крутить повітрям, порожній шолом. */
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
        int hold = trick() == STEAM ? 26 : trick() == ANCHOR ? 22 : 8;
        mood[0] += ((n > 0 ? 1 : 0) - mood[0]) * (n > 0 ? 0.24f : 0.6f);
        mood[1] += ((blow < hold ? 1 : 0) - mood[1]) * (blow < hold ? 0.6f : 0.2f);
        mood[2] += ((state() == GASPS ? 1 : 0) - mood[2]) * 0.16f;
        mood[3] += ((state() == BLOWS ? 1 : 0) - mood[3]) * 0.3f;
        mood[4] += ((state() == EMPTY ? 1 : 0) - mood[4]) * 0.08f;
        if (state() == BLOWS || isTouchingWater() && age % 3 == 0) {
            Vec3d v = valve(1);
            getWorld().addParticle(ModParticles.BUBBLE, v.x, v.y, v.z, (random.nextDouble() - 0.5) * 0.1, 0.2, (random.nextDouble() - 0.5) * 0.1);
        }
    }

    // ---- Шолом ----

    private static final EntityAttributeModifier WADE = new EntityAttributeModifier(ShadowSelf.id("diver_helmet"), 0.75, EntityAttributeModifier.Operation.ADD_VALUE), DIG = new EntityAttributeModifier(ShadowSelf.id("diver_helmet"), 0.8, EntityAttributeModifier.Operation.ADD_VALUE);

    public static boolean wears(LivingEntity e) {
        return e.getEquippedStack(EquipmentSlot.HEAD).isOf(HELMET);
    }

    /** У шоломі під водою: повітря, світло, важкі ноги й швидкі руки. */
    private static void helmet(ServerPlayerEntity p) {
        boolean on = wears(p), deep = on && p.isSubmergedIn(FluidTags.WATER);
        var wade = p.getAttributeInstance(EntityAttributes.GENERIC_WATER_MOVEMENT_EFFICIENCY);
        var dig = p.getAttributeInstance(EntityAttributes.PLAYER_SUBMERGED_MINING_SPEED);
        if (wade != null && wade.hasModifier(WADE.id()) != on) {
            if (on) {
                wade.addTemporaryModifier(WADE);
                dig.addTemporaryModifier(DIG);
            } else {
                wade.removeModifier(WADE.id());
                dig.removeModifier(DIG.id());
            }
        }
        if (!deep) return;
        if (p.age % 20 == 0 || p.getAir() < p.getMaxAir()) p.setAir(p.getMaxAir());
        if (p.age % 40 == 0 || !p.hasStatusEffect(StatusEffects.NIGHT_VISION)) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 260, 0, false, false));
        if (p.age % 400 == 0) p.getEquippedStack(EquipmentSlot.HEAD).damage(1, p, EquipmentSlot.HEAD);
        if (p.isOnGround() && p.age % 20 == 0 && p.getServerWorld().getTopY(Heightmap.Type.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) - p.getY() > 6) Path.done(p, Path.DIVER_WALK);
    }

    private static final class Helmet extends Item implements Equipment {
        Helmet(Settings s) {
            super(s);
        }

        @Override
        public EquipmentSlot getSlotType() {
            return EquipmentSlot.HEAD;
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            return equipAndSwap(this, world, user, hand);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "diver_helmet");
        }
    }
}
