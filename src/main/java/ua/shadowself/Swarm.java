package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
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
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

/**
 * Рій. Сотня чорних метеликів, що думають одну думку. Меч проходить крізь них, стріла теж. Зате вони все одно метелики:
 * де горить вогонь, туди вони й летять, навіть коли знають, чим це скінчиться.
 */
public class Swarm extends HostileEntity {
    /** Кружляє, складається в обличчя, кидається, летить на світло. */
    public static final int CLOUD = 0, FACE = 1, RUSH = 2, LIGHT = 3, HAND = 4, RING = 5;
    /** Скільки кільце стоїть і скільки стискається; який завширшки розрив (у градусах від середини). */
    public static final int HOLDS = 24, CLOSES = 28, GAP = 40;
    public static final float WIDE = 5.4f;
    public static final int SHOWS = 46;
    private static final TrackedData<Integer> FORM = DataTracker.registerData(Swarm.class, TrackedDataHandlerRegistry.INTEGER), PREY = DataTracker.registerData(Swarm.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    private int t, rest = 60, idle, held;
    private BlockPos lamp;
    private Vec3d course = Vec3d.ZERO;
    private boolean hit, told, wished, circle;
    private final Wits.Mind mind = new Wits.Mind(this);
    /** Скільки ще разів розвернеться й кинеться; скільки висить перед розворотом. */
    private int turns, pause, flies = 24;
    private ServerPlayerEntity quarry;
    private Vec3d mark = Vec3d.ZERO;

    public Swarm(EntityType<? extends Swarm> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
        experiencePoints = 14;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("swarm_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    public static Swarm create(ServerWorld w, Vec3d at, int level) {
        Swarm s = new Swarm(ModEntities.SWARM, w);
        s.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(30 + level * 1.3);
        s.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(4 + level * 0.1);
        s.setHealth(s.getMaxHealth());
        Rules.harden(s, w);
        s.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        w.spawnEntity(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(FORM, CLOUD);
        b.add(PREY, 0);
    }

    @Override
    protected void initGoals() {
    }

    public int form() {
        return dataTracker.get(FORM);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int form, Entity at) {
        form(form);
        dataTracker.set(PREY, at == null ? 0 : at.getId());
    }

    public Entity prey() {
        return getWorld().getEntityById(dataTracker.get(PREY));
    }

    private void form(int f) {
        if (f == form()) return;
        dataTracker.set(FORM, f);
        t = 0;
    }

    /** Для перевірки: скластися в долоню, або кинутися стільки разів поспіль. */
    public void hand() {
        wished = true;
        rest = 0;
        form(FACE);
    }

    /** Для перевірки: стати кільцем. */
    public void circle() {
        circle = true;
        hand();
    }

    public void rush(int n) {
        turns = n - 1;
        mind.opens(n);
        rest = 0;
        form(FACE);
        t = SHOWS - 8;
    }

    public boolean gasps() {
        return mind.spent();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 23 || Wonder.off || d.level < 8 || p.isCreative() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling() || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || !w.isNight() || w.isRaining() || p.getAttachedOrElse(last, -9L) + 3 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(10) != 0) return;
        double a = p.getRandom().nextDouble() * MathHelper.TAU;
        Vec3d at = p.getPos().add(Math.cos(a) * 19, 6, Math.sin(a) * 19);
        if (!w.isSkyVisible(BlockPos.ofFloored(at))) return;
        p.setAttached(last, day);
        create(w, at, d.level);
    }

    // ---- Розум ----

    private static boolean flame(BlockState s) {
        return s.getBlock() instanceof AbstractFireBlock || s.getBlock() instanceof CampfireBlock && s.get(Properties.LIT) || s.isOf(net.minecraft.block.Blocks.LAVA);
    }

    private void seek(ServerWorld w) {
        lamp = null;
        double best = 1e9;
        for (BlockPos b : BlockPos.iterate(getBlockPos().add(-13, -7, -13), getBlockPos().add(13, 4, 13))) {
            BlockState s = w.getBlockState(b);
            boolean hot = flame(s);
            if (!hot && !Hollow.lamp(s)) continue;
            double k = b.getSquaredDistance(getPos()) * (hot ? 0.3 : 1);
            if (k >= best) continue;
            best = k;
            lamp = b.toImmutable();
        }
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        t++;
        if (rest > 0) rest--;
        mind.tick();
        ServerPlayerEntity p = w.getClosestPlayer(getX(), getY(), getZ(), 40, e -> e instanceof ServerPlayerEntity s && !s.isCreative() && !s.isSpectator() && s.isAlive()) instanceof ServerPlayerEntity s ? s : null;
        idle = p == null ? idle + 1 : 0;
        if (idle > 20 * 40 || age % 40 == 0 && w.isDay() && w.isSkyVisible(getBlockPos())) { // розвиднілось: розлетілися хто куди
            ShadowLogic.puff(this, 20);
            discard();
            return;
        }
        dataTracker.set(PREY, p == null ? 0 : p.getId());
        if (age % 9 == 0) playSound(SoundEvents.ENTITY_BAT_TAKEOFF, 0.25f, 1.5f + random.nextFloat() * 0.4f);
        if (age % 14 == 0 && form() != RUSH && form() != FACE && form() != HAND && form() != RING) seek(w);
        if (p != null && !told && p.squaredDistanceTo(this) < 20 * 20) {
            told = true;
            Lore.say(p, Lore.Line.SWARM);
        }
        if (form() == RUSH) {
            rush(w);
            return;
        }
        if (pause > 0) { // збивається докупи й розвертається
            steer(getPos().add(0, 0.6, 0), 0.05);
            if (--pause == 0) dive(w, next(w));
            return;
        }
        if (form() == HAND) {
            hand(w, p);
            return;
        }
        if (form() == RING) {
            ring(w, p);
            return;
        }
        if (form() == FACE) {
            steer(p == null ? getPos() : p.getPos().add(p.getRotationVec(1).multiply(1, 0, 1).normalize().multiply(5.5)).add(0, 2.2, 0), 0.05);
            if (t == 4) playSound(SoundEvents.ENTITY_PHANTOM_AMBIENT, 1.4f, 0.5f);
            if (t < SHOWS) return;
            if (p == null) {
                form(CLOUD);
                return;
            }
            if (wished || mind.left() == 0 && Wits.level(this) > 0 && random.nextInt(3) == 0) {
                boolean round = circle || !wished && random.nextBoolean();
                wished = circle = false;
                form(round ? RING : HAND);
                playSound(SoundEvents.ENTITY_PHANTOM_AMBIENT, 1.6f, 0.4f);
                return;
            }
            if (mind.left() == 0) {
                turns = Wits.level(this) == 0 ? 0 : (random.nextFloat() < Wits.eager(this, 0) ? Wits.level(this) : 0) + Math.min(3, Wits.party(this, 24).size() - 1);
                if (turns > 0) mind.opens(turns + 1);
            }
            quarry = null;
            dive(w, p);
            return;
        }
        if (lamp != null) { // світло. Інших думок у них нема
            form(LIGHT);
            burn(w, p);
            return;
        }
        form(CLOUD);
        if (p == null) {
            steer(getPos().add(0, 0.2 * MathHelper.sin(age * 0.05f), 0), 0.02);
            return;
        }
        double a = age * 0.045;
        steer(p.getPos().add(Math.cos(a) * 6.5, (mind.spent() ? 0.5 : 3) + Math.sin(age * 0.07) * 0.7, Math.sin(a) * 6.5), mind.spent() ? 0.02 : 0.045); // видихлися: ледь тримаються над травою
        if (rest == 0 && squaredDistanceTo(p) < 13 * 13) form(FACE);
    }

    private void steer(Vec3d to, double k) {
        Vec3d v = to.subtract(getPos()).multiply(k);
        double far = v.length();
        if (far > 0.42) v = v.multiply(0.42 / far);
        setVelocity(getVelocity().multiply(0.8).add(v.multiply(0.2 / 0.2 * 0.35)));
    }

    /** Кого цього разу: по черзі кожного. */
    private ServerPlayerEntity next(ServerWorld w) {
        java.util.List<ServerPlayerEntity> all = Wits.party(this, 26);
        if (all.isEmpty()) return null;
        return all.get((all.indexOf(quarry) + 1) % all.size());
    }

    private void dive(ServerWorld w, ServerPlayerEntity p) {
        if (p == null) {
            turns = 0;
            mind.breaks();
            form(CLOUD);
            return;
        }
        quarry = p;
        dataTracker.set(PREY, p.getId());
        flies = (int) MathHelper.clamp(distanceTo(p) / 0.6 + 7, 24, 46);
        course = Blows.ahead(p, 6).add(0, 0.7, 0).subtract(getPos()).normalize().multiply(0.56 + 0.04 * Wits.level(this));
        hit = false;
        mind.next();
        form(CLOUD);
        form(RUSH);
        playSound(SoundEvents.ENTITY_PHANTOM_SWOOP, 1.4f, 0.7f);
    }

    /** Кільце з крил довкола тебе: стоїть, тоді стискається. Вийти можна там, де крил нема, або перестрибнути низько над травою. */
    private void ring(ServerWorld w, ServerPlayerEntity p) {
        if (t <= 1) {
            if (p == null) {
                form(CLOUD);
                return;
            }
            mark = Skills.ground(w, p.getPos().add(0, 0.5, 0));
            float gap = random.nextInt(360);
            setYaw(gap);
            bodyYaw = headYaw = gap;
            Blows.noose(this, mark, WIDE, gap, 180 - GAP, HOLDS, CLOSES, 0xB9A6E8, e -> {
                if (lamp == null && e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 1.2f)) e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 36, 0, false, false), this);
            });
        }
        steer(mark.add(0, 0.1, 0), 0.2);
        if (t < HOLDS + CLOSES + 4) return;
        mind.tires(Wits.BREATH);
        rest = Wits.rest(this, 80);
        form(CLOUD);
    }

    /** Долоня з сотні крил висить над головою й падає пласко. */
    private void hand(ServerWorld w, ServerPlayerEntity p) {
        if (p == null && t < 40) {
            form(CLOUD);
            return;
        }
        if (t < 40) {
            steer((t < 34 ? p.getPos() : mark).add(0, 5.2, 0), 0.11);
            if (t < 34) mark = Skills.ground(w, Blows.ahead(p, 4));
            if (t == 33) {
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, mark, 2.7f, 1, 26));
                ShadowLogic.sound(this, ModSounds.CHARGE, 0.7f);
            }
            return;
        }
        if (t < 47) {
            setVelocity((mark.x - getX()) * 0.3, 0.12, (mark.z - getZ()) * 0.3); // замах
            return;
        }
        setVelocity((mark.x - getX()) * 0.3, -0.95, (mark.z - getZ()) * 0.3);
        velocityModified = true;
        if (getY() > mark.y + 0.35 && t < 60 && !verticalCollision) return;
        for (ServerPlayerEntity q : Blows.prey(w, mark, 2.8)) {
            if (!q.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 1.5f)) continue;
            q.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 40, 0, false, false), this);
            q.setVelocity(q.getVelocity().multiply(0.2, 0, 0.2));
            q.velocityModified = true;
        }
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, mark.add(0, 0.05, 0), 3.4f, 1, 12));
        ShadowLogic.sound(this, ModSounds.SLAM, 0.9f);
        setVelocity(Vec3d.ZERO);
        mind.tires(Wits.BREATH + 10);
        rest = Wits.rest(this, 90);
        form(CLOUD);
    }

    private void rush(ServerWorld w) {
        setVelocity(course);
        velocityModified = true;
        if (!hit) for (PlayerEntity e : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(0.3), e -> e.isAlive() && !e.isSpectator())) {
            hit = true;
            if (!e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE))) continue;
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 45, 0, false, false), this);
            if (e instanceof ServerPlayerEntity p) ShadowLogic.say(p, "swarm_eyes");
        }
        if (t < flies && !horizontalCollision) return;
        form(CLOUD);
        if (turns-- > 0) {
            pause = 13 - 2 * Wits.level(this);
            setVelocity(course.multiply(0.3));
            return;
        }
        if (turns < -1 || mind.left() == 0 && turns == -1 && quarry != null && Wits.level(this) > 0) mind.tires(Wits.BREATH);
        turns = 0;
        rest = Wits.rest(this, 70 + random.nextInt(40));
    }

    private void burn(ServerWorld w, ServerPlayerEntity p) {
        BlockState s = w.getBlockState(lamp);
        boolean hot = flame(s);
        if (!hot && !Hollow.lamp(s)) {
            lamp = null;
            held = 0;
            return;
        }
        Vec3d at = Vec3d.ofCenter(lamp).add(0, 0.7, 0);
        steer(at, 0.06);
        if (squaredDistanceTo(at.x, at.y - 0.4, at.z) > 2.2 * 2.2) return;
        held++;
        if (held % 10 == 0) {
            super.damage(getDamageSources().onFire(), hot ? 2.5f + getMaxHealth() * 0.05f : 1);
            w.spawnParticles(ModParticles.EMBER, getX(), getY() + 0.7, getZ(), hot ? 12 : 3, 0.5, 0.4, 0.5, 0.02);
            if (hot && isAlive() && p != null && held == 10) {
                ShadowLogic.say(p, "swarm_burns");
                Path.done(p, Path.SWARM);
                Lore.open(p, Lore.Page.SWARM);
            }
            if (!isAlive() && p != null) won(p);
        }
        if (!hot && held > 90 && isAlive() && w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) { // забили крильми
            if (s.getBlock() instanceof TorchBlock || s.getBlock() instanceof LanternBlock) w.breakBlock(lamp, true, this);
            else if (s.contains(Properties.LIT)) w.setBlockState(lamp, s.with(Properties.LIT, false));
            w.playSound(null, lamp, SoundEvents.BLOCK_CANDLE_EXTINGUISH, SoundCategory.HOSTILE, 1, 0.8f);
            lamp = null;
            held = 0;
        }
    }

    /** Самі не займаються, щоб не горіти ванільним полумʼям, а пекти їх пече. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.isIn(DamageTypeTags.IS_FIRE) && super.isInvulnerableTo(source);
    }

    private static boolean torch(ItemStack s) {
        return s.getItem() instanceof BlockItem b && Hollow.lamp(b.getBlock().getDefaultState()) || s.isOf(Items.FLINT_AND_STEEL) || s.isOf(Items.LAVA_BUCKET);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isIn(DamageTypeTags.IS_FALL)) return false;
        ServerPlayerEntity p = source.getAttacker() instanceof ServerPlayerEntity s ? s : null;
        boolean lit = p != null && source.getSource() == p && torch(p.getMainHandStack()), fire = source.isIn(DamageTypeTags.IS_FIRE) || source.getSource() != null && source.getSource().isOnFire();
        float k = lit ? 1 : fire ? 2 : source.isIn(DamageTypeTags.IS_EXPLOSION) ? 1.3f : Mastery.now != null ? 0.7f : 0.18f;
        boolean done = super.damage(source, mind.hurts(lit ? Math.max(9, getMaxHealth() * 0.16f) : amount * k));
        if (p == null || !done) return done;
        if (lit) {
            ((ServerWorld) getWorld()).spawnParticles(ModParticles.EMBER, getX(), getY() + 0.6, getZ(), 24, 0.6, 0.5, 0.6, 0.05);
            Path.done(p, Path.SWARM);
        } else if (k < 0.5f && p.age % 3 == 0) ShadowLogic.say(p, "swarm_through");
        return true;
    }

    private void won(ServerPlayerEntity p) {
        ShadowLogic.say(p, "swarm_dead");
        ShadowLogic.task(p, "swarm", 0.12f);
        Path.done(p, Path.SWARM);
        Lore.open(p, Lore.Page.SWARM);
        for (ItemStack s : new ItemStack[]{new ItemStack(ModItems.ESSENCE, 3 + random.nextInt(3)), new ItemStack(Curios.JAR_ITEM)}) dropStack(s);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!getWorld().isClient && source.getAttacker() instanceof ServerPlayerEntity p) won(p);
    }

    // ---- Дрібниці ----

    @Override
    public void travel(Vec3d input) {
        move(MovementType.SELF, getVelocity());
        if (form() != RUSH) setVelocity(getVelocity().multiply(0.94));
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluids() {
        return false;
    }

    @Override
    public boolean canHaveStatusEffect(StatusEffectInstance effect) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_BAT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_BAT_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.7f + random.nextFloat() * 0.3f;
    }
}
