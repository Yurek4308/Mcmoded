package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Нічний маляр. Малює на стінах двері, і вони справді відчиняються, ними він і ходить: вийшов за спиною, хлюпнув фарбою й зник.
 * Малює яму під ногами й власну подобу з картону. Фарба боїться води, і він теж.
 */
public class Limner extends HostileEntity {
    /** Хлюпає фарбою, малює яму, мете пензлем, ставить картонного: ті самі числа, що й у client/Dauber. */
    public static final int SPLASH = 0, PIT = 1, STROKE = 2, FAKE = 3;
    /** Блукає, малює двері, б'ється, тікає до дверей, мокрий, картонний. */
    public static final int SEEKS = 0, PAINTS = 1, FIGHTS = 2, LEAVES = 3, SOAKED = 4, CARD = 5;
    private static final int[] WARN = {17, 24, 16, 18};
    private static final int BRUSH = 34;
    public static final int[] HUES = {0xFF7AA8, 0x7AD8FF, 0xFFD06A, 0xA8F07A, 0xC89AFF};
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Limner.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Limner.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Limner.class, TrackedDataHandlerRegistry.INTEGER), HUE = DataTracker.registerData(Limner.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    /** Його пензель: намалюй двоє дверей, і ходи. */
    public static final Item TOOL = Registry.register(Registries.ITEM, ShadowSelf.id("night_brush"), new Tool(new Item.Settings().maxDamage(40).rarity(Rarity.EPIC)));

    private final Wits.Mind mind = new Wits.Mind(this);
    private final Set<UUID> fought = new HashSet<>();
    private final List<PaintedDoor> doors = new ArrayList<>();
    private int rest = 40, inState, blows, idle, chain, stuck;
    private boolean winded, told;
    private ServerPlayerEntity prey;
    private BlockPos foot;
    private Direction face = Direction.NORTH;
    private PaintedDoor goal;
    private Limner maker;

    public Limner(EntityType<? extends Limner> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 30;
        if (!world.isClient) Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 60).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.3).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("limner_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    public static Limner create(ServerWorld w, Vec3d at, int level) {
        Limner l = new Limner(ModEntities.LIMNER, w);
        l.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(44 + level * 2);
        l.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(4.8 + level * 0.12);
        l.setHealth(l.getMaxHealth());
        Rules.harden(l, w);
        l.dataTracker.set(HUE, HUES[w.random.nextInt(HUES.length)]);
        l.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextInt(360), 0);
        w.spawnEntity(l);
        return l;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(HUE, HUES[0]);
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

    public int hue() {
        return dataTracker.get(HUE);
    }

    public List<PaintedDoor> doors() {
        doors.removeIf(Entity::isRemoved);
        return doors;
    }

    public String plot() {
        return "state " + state() + " t" + inState + " trick " + trick() + " warn " + windup() + " rest " + rest + " doors " + doors().size() + " blows " + blows + " hp " + Math.round(getHealth());
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 120 != 57 || Wonder.off || d.level < 7 || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || !Rifts.night(w) || w.isRaining() || p.getAttachedOrElse(last, -9L) + 6 > day || !Wonder.may(p) || p.getRandom().nextInt(16) != 0) return;
        BlockPos[] out = new BlockPos[1];
        if (wall(w, p.getBlockPos(), 13, 5, null, out) == null) return; // нема на чому малювати
        for (int i = 0; i < 14; i++) {
            double a = Math.toRadians(p.getYaw() + 110 + p.getRandom().nextInt(140)), r = 15 + p.getRandom().nextInt(7);
            Vec3d at = Skills.ground(w, p.getPos().add(-Math.sin(a) * r, 5, Math.cos(a) * r));
            if (Math.abs(at.y - p.getY()) > 8 || !Sense.safe(w, at) || !w.isSpaceEmpty(ModEntities.LIMNER.getDimensions().getBoxAt(at))) continue;
            p.setAttached(last, day);
            create(w, at, d.level);
            return;
        }
    }

    /** Знайти стіну, на якій стануть двері: не ближче за least до центра. out - клітинка перед нею, повертає, куди вона дивиться. */
    private static Direction wall(ServerWorld w, BlockPos c, int r, int least, BlockPos away, BlockPos[] out) {
        for (int i = 0; i < 160; i++) {
            BlockPos at = c.add(w.random.nextInt(r * 2 + 1) - r, w.random.nextInt(5) - 2, w.random.nextInt(r * 2 + 1) - r);
            if (at.isWithinDistance(c, least) || away != null && at.isWithinDistance(away, 5)) continue;
            for (Direction d : Direction.Type.HORIZONTAL) if (PaintedDoor.fits(w, at, d)) {
                out[0] = at;
                return d;
            }
        }
        return null;
    }

    private void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    // ---- Думки ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        inState++;
        if (state() == CARD) {
            getNavigation().stop();
            if (inState > 190 || maker == null || !maker.isAlive()) {
                ShadowLogic.puff(this, 6);
                discard();
            }
            return;
        }
        if (age % 5 == 0 && (isTouchingWater() || w.hasRain(getBlockPos().up()))) soak(null);
        List<ServerPlayerEntity> all = Wits.party(this, 40);
        for (ServerPlayerEntity p : all) if (p.squaredDistanceTo(this) < 20 * 20 && canSee(p) && fought.add(p.getUuid())) {
            ShadowLogic.say(p, "limner_near");
            Lore.open(p, Lore.Page.LIMNER);
            Lore.say(p, Lore.Line.LIMNER);
        }
        idle = all.isEmpty() ? idle + 1 : 0;
        if (idle > 300 || w.isDay() && age > 1200 && age % 20 == 0 && random.nextInt(18) == 0) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "limner_gone");
            doors().forEach(PaintedDoor::wash);
            ShadowLogic.puff(this, 16);
            discard();
            return;
        }
        mind.tick();
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.isSpectator() || prey.isCreative() || prey.squaredDistanceTo(this) > 42 * 42 || age % 80 == 0 && windup() == 0) prey = Wits.pick(this, 40, q -> 0);
        if (prey == null) return;
        switch (state()) {
            case SEEKS -> seeks(w);
            case PAINTS -> paints(w);
            case LEAVES -> leaves(w);
            case SOAKED -> {
                getNavigation().stop();
                if (inState > 64) state(SEEKS);
            }
            default -> fights(w);
        }
    }

    /** Шукає стіну. Спершу подалі від здобичі, а другу - якнайближче до її спини. */
    private void seeks(ServerWorld w) {
        if (doors().size() >= 2 && (doors.size() >= 4 || random.nextBoolean()) || inState > 260) {
            if (doors.size() >= 2 && distanceTo(prey) > 8 && inState < 260) {
                state(LEAVES);
                return;
            }
            state(FIGHTS);
            rest = 20;
            return;
        }
        if (foot == null || inState % 90 == 1) {
            BlockPos[] out = new BlockPos[1];
            boolean near = doors.size() % 2 == 1;
            Direction d = near ? wall(w, prey.getBlockPos(), 9, 2, doors.get(doors.size() - 1).getBlockPos(), out) : wall(w, getBlockPos(), 11, 0, null, out);
            if (d == null) d = wall(w, prey.getBlockPos(), 14, 1, null, out);
            if (d == null) { // стін нема: битися доведеться так
                if (inState > 40) {
                    state(FIGHTS);
                    rest = 20;
                }
                return;
            }
            foot = out[0];
            face = d;
            goal = null;
        }
        Vec3d at = Vec3d.ofBottomCenter(foot).add(Vec3d.of(face.getVector()).multiply(0.6));
        if (getPos().squaredDistanceTo(at) < 2.4) {
            state(PAINTS);
            getNavigation().stop();
            playSound(SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, 1.2f, 1.1f);
            return;
        }
        if (inState % 8 == 0 && !getNavigation().startMovingTo(at.x, at.y, at.z, 1.25) && inState % 40 == 0) foot = null;
        stuck = getVelocity().horizontalLengthSquared() < 0.0008 ? stuck + 1 : 0;
        if (stuck > 50) {
            foot = null;
            stuck = 0;
        }
    }

    /** Мить, коли він спиною до тебе й малює: бий. */
    private void paints(ServerWorld w) {
        getNavigation().stop();
        Vec3d at = Vec3d.ofBottomCenter(foot).subtract(Vec3d.of(face.getVector()));
        face(at, 30);
        if (inState % 9 == 3) {
            playSound(SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, 1, 1 + 0.2f * random.nextFloat());
            w.spawnParticles(new net.minecraft.particle.DustParticleEffect(net.minecraft.util.math.Vec3d.unpackRgb(hue()).toVector3f(), 0.9f), foot.getX() + 0.5 - face.getOffsetX() * 0.4, foot.getY() + 0.4 + inState / (double) BRUSH * 1.3, foot.getZ() + 0.5 - face.getOffsetZ() * 0.4, 5, 0.2, 0.1, 0.2, 0);
        }
        if (inState < BRUSH) return;
        if (PaintedDoor.fits(w, foot, face)) {
            PaintedDoor d = PaintedDoor.paint(w, foot, face, null, hue(), 20 * 60 * 4);
            doors.add(d);
            if (doors.size() % 2 == 0) doors.get(doors.size() - 2).link(d);
            if (!told) for (ServerPlayerEntity p : Wits.party(this, 24)) {
                ShadowLogic.say(p, "limner_door");
                told = true;
            }
        }
        foot = null;
        state(doors().size() >= 2 && random.nextInt(3) > 0 ? LEAVES : SEEKS);
    }

    /** Найближчі двері, у яких є пара, і так, щоб вихід був ближче до здобичі. */
    private void leaves(ServerWorld w) {
        if (goal == null || goal.isRemoved()) {
            double best = 1e9;
            goal = null;
            for (PaintedDoor d : doors()) if (d.linked() && d.wet() == 0) {
                double far = d.distanceTo(this);
                if (far < best) {
                    best = far;
                    goal = d;
                }
            }
            if (goal == null) {
                state(SEEKS);
                return;
            }
        }
        Vec3d at = goal.getPos().add(Vec3d.of(goal.side().getVector()).multiply(0.45));
        if (inState % 6 == 1) getNavigation().startMovingTo(at.x, at.y, at.z, 1.5);
        if (getPos().squaredDistanceTo(at) < 2.2) {
            goal.swing();
            if (goal.pass(w, this, w.getServer().getTicks())) {
                state(FIGHTS);
                rest = 9;
                blows = 0;
                for (ServerPlayerEntity p : Wits.party(this, 9)) if (p.getRotationVec(1).dotProduct(getPos().subtract(p.getPos()).normalize()) < 0) ShadowLogic.say(p, "limner_behind");
            } else state(SEEKS);
            goal = null;
            return;
        }
        if (inState > 130) {
            goal = null;
            state(FIGHTS);
        }
    }

    private void fights(ServerWorld w) {
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        getLookControl().lookAt(prey, 40, 40);
        if (windup() > 0) {
            getNavigation().stop();
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            if (n > 4) face(prey.getPos(), 22);
            if (n > 0) return;
            strike(w);
            mind.learns();
            mind.next();
            blows++;
            if (chain > 0) chain--;
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 44);
        }
        if (chain == 0 && !winded && rest < 20 && (blows > 2 + random.nextInt(2) || hurtTime > 0 && random.nextInt(3) == 0) && !mind.spent()) { // сам не вистоїть: відбіг - намалював - вернувся
            blows = 0;
            state(doors().size() >= 2 && random.nextInt(4) > 0 ? LEAVES : SEEKS);
            return;
        }
        if (rest <= 0 && far < 13 && Math.abs(prey.getY() - getY()) < 3 && canSee(prey)) {
            List<Integer> can = new ArrayList<>();
            if (far < 5.5) can.add(SPLASH);
            if (far < 12) can.add(PIT);
            if (far < 9) can.add(STROKE);
            if (Wits.level(this) > 0 && getHealth() < getMaxHealth() * 0.7f) can.add(FAKE);
            int t = Sense.taste(mind, can, random);
            if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.05f)) {
                chain = 2;
                winded = true;
                mind.opens(2);
            }
            start(t);
            return;
        }
        if (age % 6 == 0) getNavigation().startMovingTo(prey, far > 7 ? 1.3 : 0.9);
        if (far < 2.6 && rest > 14) {
            Vec3d out = getPos().add(getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize().multiply(5));
            getNavigation().startMovingTo(out.x, out.y, out.z, 1.2);
        }
    }

    public void wish(int t) {
        chain = 0;
        winded = false;
        rest = 0;
        if (prey == null) prey = Wits.pick(this, 40, q -> 0);
        state(FIGHTS);
        start(t);
    }

    public void still(int ticks) {
        rest = ticks;
        chain = blows = 0;
        state(FIGHTS);
    }

    /** Для перевірки: намалювати просто тут. */
    public void paints(BlockPos at, Direction side) {
        foot = at;
        face = side;
        state(PAINTS);
    }

    private void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        face(prey.getPos(), 360);
        getNavigation().stop();
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(11, Math.round(WARN[t] * (chain > 0 && winded ? 0.82f : 1))));
        playSound(SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, 1.3f, 0.8f);
    }

    private void strike(ServerWorld w) {
        rest = Wits.rest(this, chain > 0 ? 8 : 34);
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        switch (trick()) {
            case SPLASH -> { // фарба в обличчя: затулись щитом або відвернись
                playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 1, 0.9f);
                spray(w, look);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 6)) {
                    Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    if (to.length() > 5.6 || Math.abs(p.getY() - getY()) > 2.4 || to.lengthSquared() > 0.5 && to.normalize().dotProduct(look) < 0.72) continue;
                    hurts(p, 0.8f, 0.3);
                    boolean eyes = !p.isBlocking() && p.getRotationVec(1).dotProduct(getPos().subtract(p.getPos()).normalize()) > 0.1;
                    if (eyes) p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 46, 0, false, false));
                }
            }
            case PIT -> pit(w);
            case STROKE -> { // мазок землею: липко й слизько
                playSound(SoundEvents.ITEM_BRUSH_BRUSHING_SAND_COMPLETE, 1.3f, 0.7f);
                Vec3d at = getPos();
                Blows.crescent(this, Skills.ground(w, at.add(0, 0.5, 0)), bodyYaw, 1.7f, 16, 0, e -> {
                    if (!(e instanceof ServerPlayerEntity p)) return;
                    hurts(p, 0.9f, 0.5);
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 1, false, false));
                });
            }
            default -> fakes(w);
        }
    }

    private void spray(ServerWorld w, Vec3d look) {
        for (int i = 0; i < 5; i++) {
            Vec3d c = net.minecraft.util.math.Vec3d.unpackRgb(HUES[i]);
            for (int k = 0; k < 7; k++) {
                double a = (random.nextDouble() - 0.5) * 1.3, far = 1 + random.nextDouble() * 4.2;
                Vec3d at = getPos().add(look.rotateY((float) a).multiply(far));
                w.spawnParticles(new net.minecraft.particle.DustParticleEffect(c.toVector3f(), 1.6f), at.x, at.y + 1.3 - far * 0.14, at.z, 1, 0.15, 0.2, 0.15, 0);
            }
        }
    }

    /** Чорний круг під ногами: мить - і це вже справжня яма. Хто не відскочив, провалюється по пояс. */
    private void pit(ServerWorld w) {
        if (prey == null) return;
        Vec3d at = Skills.ground(w, mind.aim(prey, 12).add(0, 0.5, 0));
        Blows.burst(this, at, 1.7f, 22, 0, e -> {
            if (!(e instanceof ServerPlayerEntity p)) return;
            hurts(p, 1.1f, 0);
            p.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, 34), this);
            ShadowLogic.say(p, "limner_pit");
        });
    }

    /** Картонний: пласка подоба, що стоїть і дивиться. Удар - і вона лопає фарбою, а справжній уже позаду. */
    private void fakes(ServerWorld w) {
        if (prey == null) return;
        Vec3d here = getPos();
        for (int i = 0; i < 2 + (Wits.level(this) > 1 ? 1 : 0); i++) {
            double a = random.nextDouble() * MathHelper.TAU;
            Vec3d at = i == 0 ? here : Skills.ground(w, prey.getPos().add(Math.cos(a) * 5, 1.4, Math.sin(a) * 5));
            if (i > 0 && (Math.abs(at.y - prey.getY()) > 3 || !Sense.safe(w, at))) continue;
            Limner c = new Limner(ModEntities.LIMNER, w);
            c.maker = this;
            c.dataTracker.set(STATE, CARD);
            c.dataTracker.set(HUE, hue());
            c.setHealth(1);
            float yaw = Fauna.bearing(prey.getX() - at.x, prey.getZ() - at.z);
            c.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
            c.bodyYaw = c.headYaw = yaw;
            w.spawnEntity(c);
        }
        double a = random.nextDouble() * MathHelper.TAU;
        for (int i = 0; i < 10; i++) {
            Vec3d at = Skills.ground(w, prey.getPos().add(Math.cos(a + i) * 6.5, 1.4, Math.sin(a + i) * 6.5));
            if (Math.abs(at.y - prey.getY()) > 3 || !Sense.safe(w, at) || !w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at))) continue;
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, here, 0.9f, 0, 18));
            refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), 0);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 0.9f, 0, 18));
            break;
        }
        rest = Math.max(rest, 26);
    }

    private void hurts(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part) && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    // ---- Вода ----

    /** Облитий: фарба тече, пензель випав, стоїть і схлипує. */
    public void soak(ServerPlayerEntity by) {
        if (state() == SOAKED || state() == CARD) return;
        state(SOAKED);
        dataTracker.set(WINDUP, 0);
        chain = 0;
        winded = false;
        mind.breaks();
        playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 1, 1.1f);
        playSound(SoundEvents.ENTITY_WANDERING_TRADER_HURT, 1, 0.6f);
        for (ServerPlayerEntity p : Wits.party(this, 24)) ShadowLogic.say(p, "limner_wet");
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack s = player.getStackInHand(hand);
        if (!s.isOf(Items.WATER_BUCKET) || state() == CARD) return super.interactMob(player, hand);
        if (player instanceof ServerPlayerEntity p) {
            soak(p);
            if (!p.isCreative()) p.setStackInHand(hand, new ItemStack(Items.BUCKET));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean hurtByWater() {
        return true; // пляшка з водою теж
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTagsHolder.VOID)) return super.damage(source, amount);
        if (state() == CARD) { // хлюпнуло фарбою просто в очі
            if (!(source.getAttacker() instanceof ServerPlayerEntity p)) return false;
            playSound(SoundEvents.ENTITY_GENERIC_SPLASH, 0.8f, 1.3f);
            spray((ServerWorld) getWorld(), p.getPos().subtract(getPos()).normalize());
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 30, 0, false, false));
            discard();
            return true;
        }
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.DROWN)) {
            soak(null);
            return super.damage(source, amount * 2);
        }
        return super.damage(source, mind.hurts(amount * (state() == SOAKED ? 1.6f : state() == PAINTS ? 1.3f : 1)));
    }

    private static final class DamageTypeTagsHolder {
        static final net.minecraft.registry.tag.TagKey<net.minecraft.entity.damage.DamageType> VOID = net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY;
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (state() == CARD) return;
        for (ServerPlayerEntity p : Wits.party(this, 40)) {
            if (!fought.contains(p.getUuid())) continue;
            Path.done(p, Path.LIMNER);
            ShadowLogic.task(p, "limner", 0.2f);
            ShadowLogic.say(p, "limner_dead");
        }
        dropStack(new ItemStack(TOOL));
        dropStack(new ItemStack(ModItems.ESSENCE, 3 + random.nextInt(3)));
        for (Item i : new Item[]{Items.RED_DYE, Items.BLUE_DYE, Items.YELLOW_DYE}) dropStack(new ItemStack(i, 2));
    }

    @Override
    public boolean shouldSave() {
        return state() != CARD && super.shouldSave();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_WANDERING_TRADER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_WANDERING_TRADER_DEATH;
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
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    // ---- Вигляд ----

    /** Замах, удар, малює, мокрий. */
    private final float[] mood = new float[4], lastMood = new float[4];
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
        mood[0] += ((n > 0 ? 1 : 0) - mood[0]) * (n > 0 ? 0.24f : 0.7f);
        mood[1] += ((blow < 7 ? 1 : 0) - mood[1]) * (blow < 7 ? 0.7f : 0.25f);
        mood[2] += ((state() == PAINTS ? 1 : 0) - mood[2]) * 0.2f;
        mood[3] += ((state() == SOAKED ? 1 : 0) - mood[3]) * 0.16f;
    }

    // ---- Пензель ----

    private static final class Tool extends Item {
        private static final Map<UUID, UUID> LAST = new HashMap<>();

        Tool(Settings s) {
            super(s);
        }

        @Override
        public ActionResult useOnBlock(ItemUsageContext c) {
            if (!c.getSide().getAxis().isHorizontal()) return ActionResult.PASS;
            if (!(c.getPlayer() instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
            ServerWorld w = p.getServerWorld();
            BlockPos foot = c.getBlockPos().offset(c.getSide());
            if (!PaintedDoor.fits(w, foot, c.getSide())) foot = foot.down();
            if (!PaintedDoor.fits(w, foot, c.getSide())) {
                ShadowLogic.say(p, "brush_wall");
                return ActionResult.FAIL;
            }
            PaintedDoor d = PaintedDoor.paint(w, foot, c.getSide(), p.getUuid(), HUES[p.getRandom().nextInt(HUES.length)], -1);
            PaintedDoor o = LAST.get(p.getUuid()) != null && w.getEntity(LAST.get(p.getUuid())) instanceof PaintedDoor e && !e.isRemoved() && !e.linked() ? e : null;
            if (o == null) {
                LAST.put(p.getUuid(), d.getUuid());
                ShadowLogic.say(p, "brush_first");
            } else {
                o.link(d);
                LAST.remove(p.getUuid());
                ShadowLogic.say(p, "brush_second");
            }
            c.getStack().damage(1, p, LivingEntity.getSlotForHand(c.getHand()));
            p.getItemCooldownManager().set(this, 16);
            return ActionResult.SUCCESS;
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "night_brush");
        }
    }
}
