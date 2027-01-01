package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.List;

/**
 * Підмінок. Пасеться з усіма, і корова як корова, тільки мовчить, решта череди обходить її десятою дорогою, а тінь на траві в неї чужа.
 * Хто здогадався першим, той і б'є першим. Хто ні, той підійде подоїти.
 */
public class Changeling extends HostileEntity {
    public static final int HIDES = 0, BREAKS = 1, FIGHTS = 2;
    public static final int STAB = 10, SPRING = 11, BREAK = 20;
    public static final List<EntityType<? extends AnimalEntity>> SHAPES = List.of(EntityType.COW, EntityType.PIG, EntityType.SHEEP);
    private static final TrackedData<Integer> STAGE = DataTracker.registerData(Changeling.class, TrackedDataHandlerRegistry.INTEGER), SHAPE = DataTracker.registerData(Changeling.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Changeling.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    private int breaks, rest = 20, near, roam = 40, idle;
    private boolean spring, air;
    /** Порожня шкура: ходить і скубе, а торкнешся - лопне. */
    private static final TrackedData<Boolean> HUSK = DataTracker.registerData(Changeling.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Штрикає, стрибає, відскакує; крутиться на всіх ногах; втикає ноги в землю, і вони лізуть із неї в тебе під п'ятами. */
    public static final int JAB = 0, LEAP = 1, BACK = 2, SWIRL = 3, ROOTS = 4;
    private static final int[][] COMBOS = {{JAB, JAB, BACK, LEAP}, {LEAP, JAB, JAB}, {JAB, BACK, LEAP}, {JAB, JAB}, {JAB, SWIRL, BACK, LEAP}};
    private static final TrackedData<Integer> MOVE = DataTracker.registerData(Changeling.class, TrackedDataHandlerRegistry.INTEGER);
    private final java.util.Deque<Integer> plan = new java.util.ArrayDeque<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private final java.util.List<Changeling> husks = new java.util.ArrayList<>();
    private Changeling core;
    private boolean winded, molted;
    private int feint, waits;

    public Changeling(EntityType<? extends Changeling> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 12;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.2)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.4)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("changeling_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    public static Changeling create(ServerWorld w, Vec3d at, float yaw, int shape, int level) {
        Changeling c = new Changeling(ModEntities.CHANGELING, w);
        c.dataTracker.set(SHAPE, MathHelper.clamp(shape, 0, SHAPES.size() - 1));
        c.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(28 + level * 1.7);
        c.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(4.5 + level * 0.11);
        c.setHealth(c.getMaxHealth());
        Rules.harden(c, w);
        c.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        c.setBodyYaw(yaw);
        c.setHeadYaw(yaw);
        w.spawnEntity(c);
        return c;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STAGE, HIDES);
        b.add(SHAPE, 0);
        b.add(HUSK, false);
        b.add(WINDUP, 0);
        b.add(MOVE, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int left) {
        dataTracker.set(STAGE, FIGHTS);
        dataTracker.set(WINDUP, left);
    }

    public EntityType<? extends AnimalEntity> shape() {
        return SHAPES.get(MathHelper.clamp(dataTracker.get(SHAPE), 0, SHAPES.size() - 1));
    }

    /** Чим саме замахнувся: {@link #SWIRL}, {@link #ROOTS} або нуль. */
    public int move() {
        return dataTracker.get(MOVE);
    }

    public void wish(int move) {
        plan.clear();
        winded = spring = false;
        rest = feint = 0;
        dataTracker.set(STAGE, FIGHTS);
        special(move);
    }

    private void special(int move) {
        spring = false;
        feint = 0;
        mind.tries(move);
        dataTracker.set(MOVE, move);
        dataTracker.set(WINDUP, move == SWIRL ? 16 : 20);
        playSound(SoundEvents.ENTITY_SPIDER_AMBIENT, 1.2f, move == SWIRL ? 0.8f : 0.45f);
    }

    /** Колом по низу: перестрибнути. Із землі: бігти й міняти бік. */
    private void special(ServerWorld w, ServerPlayerEntity p) {
        boolean swirl = move() == SWIRL;
        rest = plan.isEmpty() ? Wits.rest(this, swirl ? 26 : 44) : 4;
        if (swirl) {
            playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.3f, 0.8f);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 3.8f, 1, 10));
            for (ServerPlayerEntity e : Blows.prey(w, getPos(), 4.6)) {
                double high = e.getY() - getY();
                if (e.getPos().subtract(getPos()).horizontalLength() < 3.7 && high < 0.55 && high > -1.6 && e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 0.95f)) e.takeKnockback(1, getX() - e.getX(), getZ() - e.getZ());
            }
            return;
        }
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, getPos(), 1.2f, 1, 14));
        playSound(SoundEvents.ENTITY_SPIDER_HURT, 1, 0.5f);
        Blows.heels(this, p, 5, 8, 1.15f, 1, e -> e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 0.75f));
    }

    public boolean husk() {
        return dataTracker.get(HUSK);
    }

    public boolean gasps() {
        return mind.spent();
    }

    /** Замовити зв'язку: для перевірки. */
    public void combo(int i) {
        plan.clear();
        int[] c = COMBOS[i % COMBOS.length];
        for (int k : c) plan.add(k);
        mind.opens(c.length);
        winded = true;
        rest = 0;
    }

    public java.util.List<Changeling> husks() {
        return husks;
    }

    // ---- Як потрапляє в череду ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 11 || Wonder.off || d.level < 3 || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || !w.isDay() || w.isRaining() || p.getAttachedOrElse(last, -9L) + 3 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(9) != 0) return;
        List<AnimalEntity> all = w.getEntitiesByClass(AnimalEntity.class, p.getBoundingBox().expand(40, 12, 40), a -> SHAPES.contains(a.getType()) && a.squaredDistanceTo(p) > 11 * 11 && w.isSkyVisible(a.getBlockPos().up()));
        for (AnimalEntity a : all) {
            int same = 0;
            for (AnimalEntity o : all) if (o.getType() == a.getType() && o.squaredDistanceTo(a) < 100) same++;
            if (same < 3) continue;
            double r = p.getRandom().nextDouble() * MathHelper.TAU;
            int x = MathHelper.floor(a.getX() + Math.cos(r) * 4), z = MathHelper.floor(a.getZ() + Math.sin(r) * 4);
            BlockPos b = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            Vec3d at = Vec3d.ofBottomCenter(b);
            if (!w.getBlockState(b.down()).isSolidBlock(w, b.down()) || Stalker.sees(p, at, 1.4)) continue;
            p.setAttached(last, day);
            create(w, at, p.getRandom().nextInt(360), SHAPES.indexOf(a.getType()), d.level);
            return;
        }
    }

    // ---- Розум ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        ServerPlayerEntity p = w.getClosestPlayer(getX(), getY(), getZ(), 48, e -> e instanceof ServerPlayerEntity s && !s.isCreative() && !s.isSpectator() && s.isAlive()) instanceof ServerPlayerEntity s ? s : null;
        idle = p == null ? idle + 1 : 0;
        mind.tick();
        if (husk() && (core == null || core.isRemoved() || !core.isAlive() || core.stage() != HIDES || age > 20 * 60)) {
            pop(null);
            return;
        }
        if (molted && !husk() && stage() == HIDES && ++waits > 20 * 11 && p != null && p.squaredDistanceTo(this) < 9 * 9) { // сам дочекався
            ambush(p);
            return;
        }
        if (idle > 20 * 60 || stage() == HIDES && age > 20 * 60 * 12 && (p == null || p.squaredDistanceTo(this) > 30 * 30)) {
            discard();
            return;
        }
        if (stage() == HIDES) hides(w, p);
        else if (stage() == BREAKS) {
            getNavigation().stop();
            if (p != null) getLookControl().lookAt(p, 60, 60);
            if (breaks % 5 == 0) playSound(SoundEvents.ENTITY_TURTLE_EGG_CRACK, 1.5f, 0.55f);
            if (--breaks <= 0) {
                dataTracker.set(STAGE, FIGHTS);
                getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.33);
                rest = 6;
                if (molted && Wits.level(this) > 0) combo(1);
            }
        } else fights(w, p);
    }

    private void hides(ServerWorld w, ServerPlayerEntity p) {
        if (age % 20 == 0) for (AnimalEntity a : w.getEntitiesByClass(AnimalEntity.class, getBoundingBox().expand(3.4, 2, 3.4), a -> !a.hasVehicle())) { // худоба знає
            Vec3d way = a.getPos().subtract(getPos()).multiply(1, 0, 1);
            Vec3d to = a.getPos().add((way.lengthSquared() < 0.01 ? new Vec3d(1, 0, 0) : way.normalize()).multiply(5));
            a.getNavigation().startMovingTo(to.x, to.y, to.z, 1.2);
        }
        if (p != null) {
            Vec3d to = getPos().add(0, 1, 0).subtract(p.getEyePos());
            double far = to.length();
            boolean looks = far < 30 && to.normalize().dotProduct(p.getRotationVec(1)) > 0.86 && p.canSee(this);
            if (looks) getLookControl().lookAt(getX() + Vec3d.fromPolar(0, bodyYaw).x * 2, getY() - 0.6, getZ() + Vec3d.fromPolar(0, bodyYaw).z * 2, 12, 30); // скубе траву, нічого не було
            else if (far < 26) getLookControl().lookAt(p, 40, 40); // а щойно відвернешся, знову дивиться
            if (looks && far < 20 && age % 40 == 0 && Slant.of(w, getPos(), 1) != null && random.nextInt(4) == 0) Lore.say(p, Lore.Line.CHANGELING);
            near = far < 3 ? near + 1 : Math.max(0, near - 1);
            if (!husk() && near > (looks ? 90 : 26)) {
                ambush(p);
                return;
            }
        }
        if (--roam > 0) return;
        roam = 90 + random.nextInt(120);
        Vec3d to = getPos().add((random.nextDouble() - 0.5) * 9, 0, (random.nextDouble() - 0.5) * 9);
        List<AnimalEntity> own = w.getEntitiesByClass(AnimalEntity.class, getBoundingBox().expand(18, 6, 18), a -> a.getType() == shape());
        if (!own.isEmpty()) to = to.lerp(own.get(random.nextInt(own.size())).getPos(), 0.45);
        getNavigation().startMovingTo(to.x, to.y, to.z, 1);
    }

    /** Поранений скидає шкуру: довкола вже кілька однакових, і лише в одного тінь на чужих ногах. */
    private void molt(ServerWorld w, ServerPlayerEntity p) {
        molted = true;
        waits = near = 0;
        plan.clear();
        winded = air = false;
        mind.breaks();
        dataTracker.set(WINDUP, 0);
        int n = 2 + Math.min(3, Math.max(0, Wits.party(this, 24).size() - 1) * 2);
        double from = random.nextDouble() * MathHelper.TAU;
        Vec3d mid = p == null ? getPos() : p.getPos();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 0.8, 0), 4, 1, 16));
        ShadowLogic.sound(this, ModSounds.BURST, 0.6f);
        int mine = random.nextInt(n + 1);
        for (int i = 0; i <= n; i++) {
            double a = from + i * MathHelper.TAU / (n + 1), r = 4.6 + random.nextDouble() * 1.4;
            Vec3d at = Skills.ground(w, mid.add(Math.cos(a) * r, 0.2, Math.sin(a) * r));
            if (!w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at).contract(0.05))) at = getPos().add(Math.cos(a) * 0.8, 0, Math.sin(a) * 0.8);
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.2f, 1, 24));
            ShadowLogic.puff(this, 8);
            float yaw = random.nextInt(360);
            if (i == mine) {
                refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
                continue;
            }
            Changeling c = create(w, at, yaw, dataTracker.get(SHAPE), 1);
            c.dataTracker.set(HUSK, true);
            c.core = this;
            c.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(4);
            c.setHealth(4);
            c.experiencePoints = 0;
            husks.add(c);
        }
        dataTracker.set(STAGE, HIDES);
        getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.2);
        getNavigation().stop();
        setTarget(null);
        setAttacking(false);
        for (ServerPlayerEntity q : Wits.party(this, 24)) ShadowLogic.say(q, "changeling_molt");
    }

    /** Шкура лопається чорною рідиною тому, хто вдарив. */
    private void pop(ServerPlayerEntity by) {
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.5f, 1, 34));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 0.7, 0), 1.8f, 1, 12));
        ShadowLogic.sound(this, ModSounds.SPLAT, 0.8f);
        ShadowLogic.puff(this, 14);
        if (by != null) {
            by.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 60, 2, false, false));
            ShadowLogic.say(by, "changeling_husk");
            if (core != null && core.isAlive() && core.stage() == HIDES) core.ambush(by);
        }
        discard();
    }

    private void ambush(ServerPlayerEntity p) {
        reveal();
        breaks = 11;
        ShadowLogic.say(p, "changeling_late");
        Lore.open(p, Lore.Page.CHANGELING);
    }

    /** Підмінок, що ховався в людській тіні: виходить одразу на своїх ногах. */
    static Changeling risen(ServerWorld w, Vec3d at, float yaw, int level) {
        Changeling c = create(w, at, yaw, 0, level);
        c.dataTracker.set(STAGE, FIGHTS);
        c.playSound(SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE, 0.8f, 0.5f);
        ShadowLogic.fx(c, Net.Fx.at(Net.FX_PUDDLE, at, 1.6f, 1, 50));
        return c;
    }

    /** Шкура тріщить, і корова перекидається догори ногами. На інших ногах. */
    public void reveal() {
        if (stage() != HIDES) return;
        dataTracker.set(STAGE, BREAKS);
        breaks = BREAK;
        getNavigation().stop();
        playSound(SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE, 0.7f, 0.5f);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.2f, 1, 40));
        for (AnimalEntity a : getWorld().getEntitiesByClass(AnimalEntity.class, getBoundingBox().expand(12, 4, 12), a -> !a.hasVehicle())) {
            Vec3d to = a.getPos().add(a.getPos().subtract(getPos()).multiply(1, 0, 1).normalize().multiply(12));
            a.getNavigation().startMovingTo(to.x, to.y, to.z, 1.9);
        }
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (stage() != HIDES) return super.interactMob(player, hand);
        if (player instanceof ServerPlayerEntity p && !p.isCreative()) {
            if (husk()) pop(p);
            else ambush(p); // підійшов подоїти
        }
        return ActionResult.success(getWorld().isClient);
    }

    private void fights(ServerWorld w, ServerPlayerEntity p) {
        if (rest > 0) rest--;
        ServerPlayerEntity best = windup() > 0 || air || !plan.isEmpty() ? null : Wits.pick(this, 32, q -> 0);
        if (best != null) p = best;
        if (p == null) {
            getNavigation().stop();
            return;
        }
        if (!molted && !air && windup() == 0 && Wits.level(this) > 0 && getHealth() < getMaxHealth() * 0.5f && isOnGround()) {
            molt(w, p);
            return;
        }
        setAttacking(true);
        getLookControl().lookAt(p, 60, 60);
        if (air) {
            for (PlayerEntity e : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(0.4), e -> e.isAlive() && !e.isSpectator())) {
                if (e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 1.2f)) e.takeKnockback(0.8, getX() - e.getX(), getZ() - e.getZ());
                air = false;
            }
            if (isOnGround() && getVelocity().y <= 0) air = false;
            return;
        }
        if (windup() > 0) {
            int left = windup() - 1;
            getNavigation().stop();
            if (!spring && left == 4 && feint > 0) { // завмер із занесеною лапою
                feint--;
                turn(p);
                return;
            }
            dataTracker.set(WINDUP, left);
            if (left > 3) turn(p);
            if (left > 0) return;
            mind.next();
            mind.learns();
            if (move() != 0) {
                special(w, p);
                dataTracker.set(MOVE, 0);
                return;
            }
            if (spring) {
                Vec3d to = mind.aim(p, 8).subtract(getPos());
                setVelocity(to.multiply(1, 0, 1).multiply(0.125).add(0, 0.46, 0));
                velocityModified = true;
                air = true;
                setOnGround(false);
                rest = plan.isEmpty() ? Wits.rest(this, 34) : 3;
                playSound(SoundEvents.ENTITY_SPIDER_HURT, 1, 0.6f);
                return;
            }
            rest = plan.isEmpty() ? Wits.rest(this, 20) : 2;
            playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1, 1.4f);
            Vec3d look = Vec3d.fromPolar(0, bodyYaw);
            for (PlayerEntity e : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(2.6), e -> e.isAlive() && !e.isSpectator())) {
                Vec3d to = e.getPos().subtract(getPos()).multiply(1, 0, 1);
                if (to.length() > 3 || to.length() > 0.8 && to.normalize().dotProduct(look) < 0.4) continue;
                if (e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE))) e.takeKnockback(0.4, -to.x, -to.z);
            }
            return;
        }
        double far = distanceTo(p);
        if (!plan.isEmpty()) {
            getNavigation().stop();
            if (rest > 0 || !isOnGround()) return;
            int k = plan.poll();
            if (k == JAB && far > 3.4) k = far < 9 ? LEAP : BACK;
            if (far > 11) {
                plan.clear();
                return;
            }
            mind.eyes(p);
            if (k == BACK) { // відскакує, щоб одразу стрибнути
                Vec3d back = getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
                setVelocity(back.x * 0.62, 0.34, back.z * 0.62);
                velocityModified = true;
                mind.next();
                rest = 9;
                return;
            }
            if (k == SWIRL) {
                special(k);
                return;
            }
            spring = k == LEAP;
            feint = 0;
            dataTracker.set(WINDUP, spring ? 8 : 7);
            return;
        }
        if (winded && isOnGround()) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = 42;
            getNavigation().stop();
            playSound(SoundEvents.ENTITY_SPIDER_AMBIENT, 1.2f, 0.4f);
        }
        if (mind.spent() && rest > 6) {
            getNavigation().stop();
            return;
        }
        if (rest == 0 && isOnGround() && far < 2.7) {
            spring = false;
            mind.eyes(p);
            feint = random.nextFloat() < 0.2f * Wits.level(this) ? 6 + random.nextInt(6) : 0;
            if (random.nextFloat() < Wits.eager(this, 0)) combo(new int[]{0, 2, 3, 4}[random.nextInt(4)]);
            else if (Wits.level(this) > 0 && random.nextInt(4) == 0) special(SWIRL);
            else dataTracker.set(WINDUP, STAB);
        } else if (rest == 0 && isOnGround() && far > 4 && far < 9 && canSee(p) && random.nextInt(12) == 0) {
            spring = true;
            mind.eyes(p);
            if (random.nextFloat() < Wits.eager(this, 0)) combo(1);
            else dataTracker.set(WINDUP, SPRING);
            playSound(SoundEvents.ENTITY_SPIDER_AMBIENT, 1.2f, 0.5f);
        } else if (rest == 0 && isOnGround() && Wits.level(this) > 0 && far > 3 && far < 13 && canSee(p) && random.nextInt(26) == 0) {
            mind.eyes(p);
            special(ROOTS);
        } else if (far > 2.1 && age % 5 == 0) getNavigation().startMovingTo(p, rest > 12 ? 0.7 : 1);
        else if (far <= 2.1) getNavigation().stop();
    }

    private void turn(LivingEntity t) {
        float yaw = (float) Math.toDegrees(MathHelper.atan2(-(t.getX() - getX()), t.getZ() - getZ()));
        setYaw(yaw);
        setBodyYaw(yaw);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) || stage() == FIGHTS) return super.damage(source, mind.hurts(amount));
        if (husk()) {
            pop(source.getAttacker() instanceof ServerPlayerEntity p ? p : null);
            return true;
        }
        if (stage() == HIDES && source.getAttacker() instanceof ServerPlayerEntity p) { // розкрив першим
            boolean done = super.damage(source, amount * 1.6f);
            if (!isAlive()) return done;
            reveal();
            ShadowLogic.say(p, "changeling_caught");
            Path.done(p, Path.CHANGELING);
            Lore.open(p, Lore.Page.CHANGELING);
            return done;
        }
        return super.damage(source, amount);
    }

    // ---- Дрібниці ----

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld().isClient || !(source.getAttacker() instanceof ServerPlayerEntity p)) return;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.4f, 1, 50));
        ShadowLogic.say(p, "changeling_dead");
        ShadowLogic.task(p, "changeling", 0.12f);
        Path.done(p, Path.CHANGELING);
        Lore.open(p, Lore.Page.CHANGELING);
    }

    @Override
    protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
        if (!causedByPlayer || husk()) return;
        dropStack(new ItemStack(ModItems.ESSENCE, 3 + random.nextInt(3)));
        dropStack(new ItemStack(shape() == EntityType.COW ? Items.LEATHER : shape() == EntityType.PIG ? Items.PORKCHOP : Items.WHITE_WOOL, 1 + random.nextInt(2)));
        if (random.nextInt(3) == 0) dropStack(new ItemStack(ModItems.DARK_MATTER));
    }

    /** Мовчить, доки ховається: це теж прикмета. */
    @Override
    protected SoundEvent getAmbientSound() {
        return stage() == FIGHTS ? SoundEvents.ENTITY_SPIDER_AMBIENT : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return stage() == HIDES ? SoundEvents.ENTITY_GENERIC_HURT : SoundEvents.ENTITY_SPIDER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_SPIDER_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.55f + random.nextFloat() * 0.12f;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (stage() == HIDES) return; // ступає нечутно
        playSound(SoundEvents.ENTITY_SPIDER_STEP, 0.5f, 0.6f);
    }

    // ---- Вигляд ----

    private float turned, lastTurned, stab, lastStab;
    private int whirl, had, hadWarn;
    /** Скільки вже обкрутився. */
    public float turn, lastTurn;

    /** 0 - тварина, 1 - перекинулась. */
    public float turned(float delta) {
        return MathHelper.lerp(delta, lastTurned, turned);
    }

    public float stab(float delta) {
        return MathHelper.lerp(delta, lastStab, stab);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        lastTurned = turned;
        turned = MathHelper.clamp(turned + (stage() == HIDES ? -0.1f : 0.075f), 0, 1);
        lastStab = stab;
        int m = move();
        if (had == SWIRL && m == 0 && hadWarn <= 2) whirl = 10;
        else if (whirl > 0) whirl--;
        had = m;
        hadWarn = windup();
        lastTurn = whirl > 0 || turn > 0 ? turn : 0;
        turn = whirl > 0 ? turn + 36 : 0;
        if (turn == 0) lastTurn = 0;
        stab += ((windup() > 0 ? windup() > 3 ? -1 : 1 : 0) - stab) * (windup() > 3 ? 0.3f : 0.6f);
    }
}
