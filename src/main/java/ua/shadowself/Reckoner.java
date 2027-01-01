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
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Лічильник. Над ним висить число: рівно від стількох ударів він і падає. Сила не важить нічого, важить лік.
 * На нулі завмирає, і тоді його чіпати не можна: зайвий удар починає все спочатку. Поранений, пише не число, а приклад.
 */
public class Reckoner extends HostileEntity {
    /** Перо вперед, лінійка по колу, намистини землею, віднімання: ті самі числа, що й у client/Clerk. */
    public static final int PEN = 0, RULER = 1, BEADS = 2, MINUS = 3;
    private static final int[] WARN = {17, 21, 22, 30};
    /** Скільки стоїть на нулі, перш ніж упасти, і скільки тіків мусить минути між двома ударами, щоб вони рахувалися окремо. */
    public static final int HOLD = 56, GAP = 5;
    private static final TrackedData<Integer> LEFT = DataTracker.registerData(Reckoner.class, TrackedDataHandlerRegistry.INTEGER), WHOLE = DataTracker.registerData(Reckoner.class, TrackedDataHandlerRegistry.INTEGER),
            WINDUP = DataTracker.registerData(Reckoner.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Reckoner.class, TrackedDataHandlerRegistry.INTEGER), ZERO = DataTracker.registerData(Reckoner.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> TEXT = DataTracker.registerData(Reckoner.class, TrackedDataHandlerRegistry.STRING);
    private static AttachmentType<Long> last;

    /** Його рахівниця: поки в руці, над кожним ворогом видно, скільки твоїх ударів йому лишилося. */
    public static final Item ABACUS = Curios.plain("abacus", new Item.Settings().maxCount(1).rarity(Rarity.EPIC));

    private final Wits.Mind mind = new Wits.Mind(this);
    private final Set<UUID> fought = new HashSet<>();
    private int rest = 50, chain, idle, resets, busy;
    private long hitAt = -99;
    private boolean winded, done;
    private ServerPlayerEntity prey;

    public Reckoner(EntityType<? extends Reckoner> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 30;
        if (!world.isClient) Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 40).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.75).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("reckoner_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    public static Reckoner create(ServerWorld w, Vec3d at, int level, int number) {
        Reckoner r = new Reckoner(ModEntities.RECKONER, w);
        r.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(5.5 + level * 0.13);
        Rules.harden(r, w);
        r.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextInt(360), 0);
        r.bodyYaw = r.headYaw = r.getYaw();
        r.sets(number > 0 ? number : 7 + w.random.nextInt(6) + Math.min(4, level / 10));
        w.spawnEntity(r);
        return r;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(LEFT, 9);
        b.add(WHOLE, 9);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(ZERO, 0);
        b.add(TEXT, "9");
    }

    @Override
    protected void initGoals() {
    }

    public int left() {
        return dataTracker.get(LEFT);
    }

    public int whole() {
        return dataTracker.get(WHOLE);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    /** Скільки ще стояти на нулі; 0 - не на нулі. */
    public int zero() {
        return dataTracker.get(ZERO);
    }

    /** Що написано над ним: число або приклад. */
    public String text() {
        return dataTracker.get(TEXT);
    }

    public String plot() {
        return "left " + left() + "/" + whole() + " \"" + text() + "\" trick " + trick() + " warn " + windup() + " rest " + rest + " zero " + zero() + " resets " + resets;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 31 || Wonder.off || d.level < 8 || p.isCreative() || p.isSpectator() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling()) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || w.getDifficulty() == Difficulty.PEACEFUL || !Rifts.night(w) || !w.isSkyVisible(p.getBlockPos().up()) || p.getAttachedOrElse(last, -9L) + 5 > day || !Wonder.may(p) || p.getRandom().nextInt(26) != 0) return;
        for (int i = 0; i < 14; i++) {
            double a = Math.toRadians(p.getYaw() + 110 + p.getRandom().nextInt(140)), r = 17 + p.getRandom().nextInt(8);
            Vec3d at = Skills.ground(w, p.getPos().add(-Math.sin(a) * r, 5, Math.cos(a) * r));
            if (Math.abs(at.y - p.getY()) > 8 || !Sense.safe(w, at) || !w.isSpaceEmpty(ModEntities.RECKONER.getDimensions().getBoxAt(at))) continue;
            p.setAttached(last, day);
            create(w, at, d.level, 0);
            return;
        }
    }

    // ---- Лік ----

    private void sets(int n) {
        dataTracker.set(WHOLE, n);
        dataTracker.set(LEFT, n);
        writes();
    }

    /** Що більше його зачепило, то хитріше пише: спершу числом, далі прикладом. */
    private void writes() {
        int n = left(), hard = resets > 0 || n <= whole() / 2 ? Wits.level(this) + (resets > 1 ? 1 : 0) : 0;
        String s = String.valueOf(n);
        if (n > 1 && hard > 0) {
            int k = random.nextInt(hard > 1 ? 4 : 2), a = 1 + random.nextInt(Math.max(1, n - 1));
            if (k == 0) s = a + "+" + (n - a);
            else if (k == 1) s = (n + a) + "-" + a;
            else if (k == 2) {
                int m = n % 3 == 0 ? 3 : n % 2 == 0 ? 2 : 0;
                s = m > 0 && n / m > 1 ? m + "x" + n / m : a + "+" + (n - a);
            } else {
                int m = 2 + random.nextInt(2), q = n / m;
                s = q > 0 ? m + "x" + q + (n % m == 0 ? "" : "+" + n % m) : (n + a) + "-" + a;
            }
        }
        dataTracker.set(TEXT, s);
    }

    private boolean counts(DamageSource source) {
        long now = getWorld().getTime();
        Entity by = source.getAttacker();
        if (done || !(by instanceof ServerPlayerEntity) && !(by instanceof ShadowEntity) || now - hitAt < GAP) return false;
        hitAt = now;
        ServerPlayerEntity p = by instanceof ServerPlayerEntity s ? s : null;
        ServerWorld w = (ServerWorld) getWorld();
        w.sendEntityDamage(this, source);
        if (zero() > 0) { // зайвий. Спочатку!
            resets++;
            dataTracker.set(ZERO, 0);
            sets(Math.min(24, whole() + 2));
            rest = 10;
            playSound(SoundEvents.ENTITY_VILLAGER_NO, 1.4f, 0.5f);
            playSound(SoundEvents.BLOCK_NOTE_BLOCK_DIDGERIDOO.value(), 1.5f, 0.6f);
            for (ServerPlayerEntity q : Wits.party(this, 24)) ShadowLogic.say(q, "reckoner_over");
            Blows.quake(this, getPos(), 6, 16, 0, e -> hurts((ServerPlayerEntity) e, 0.6f, 0.9));
            return true;
        }
        dataTracker.set(LEFT, left() - 1);
        float t = 1 - left() / (float) whole();
        playSound(SoundEvents.BLOCK_NOTE_BLOCK_XYLOPHONE.value(), 1.6f, 0.7f + 0.9f * t);
        mind.hurts(1);
        if (left() > 0) {
            writes();
            return true;
        }
        dataTracker.set(TEXT, "0");
        dataTracker.set(ZERO, HOLD);
        dataTracker.set(WINDUP, 0);
        chain = busy = 0;
        getNavigation().stop();
        playSound(SoundEvents.BLOCK_BELL_RESONATE, 1, 1.2f);
        for (ServerPlayerEntity q : Wits.party(this, 24)) ShadowLogic.say(q, "reckoner_zero");
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) || done) return super.damage(source, amount);
        if (source.getAttacker() == this) return false;
        return counts(source);
    }

    // ---- Думки ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        fallDistance = 0;
        List<ServerPlayerEntity> all = Wits.party(this, 40);
        for (ServerPlayerEntity p : all) if (p.squaredDistanceTo(this) < 22 * 22 && fought.add(p.getUuid())) {
            ShadowLogic.say(p, "reckoner_near");
            Lore.open(p, Lore.Page.RECKONER);
            Lore.say(p, Lore.Line.RECKONER);
        }
        idle = all.isEmpty() ? idle + 1 : 0;
        if (idle > 300 || w.isDay() && age > 1200 && zero() == 0 && age % 20 == 0 && random.nextInt(20) == 0) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "reckoner_gone");
            ShadowLogic.puff(this, 16);
            discard();
            return;
        }
        if (zero() > 0) {
            int z = zero() - 1;
            dataTracker.set(ZERO, z);
            if (z % 14 == 0 && z > 0) playSound(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 1.2f, 0.6f);
            if (z > 0) return;
            done = true; // порахували точно
            ServerPlayerEntity by = all.isEmpty() ? null : all.get(0);
            for (ServerPlayerEntity p : all) if (fought.contains(p.getUuid()) && resets == 0) Path.done(p, Path.RECKONER_EXACT);
            if (by != null) setAttacker(by);
            super.damage(by == null ? getDamageSources().generic() : getDamageSources().playerAttack(by), 9999);
            return;
        }
        mind.tick();
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.isSpectator() || prey.isCreative() || prey.squaredDistanceTo(this) > 42 * 42 || age % 80 == 0 && windup() == 0) prey = Wits.pick(this, 40, q -> 0);
        if (prey == null) return;
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        getLookControl().lookAt(prey, 40, 40);
        if (busy > 0) {
            busy--;
            getNavigation().stop();
            return;
        }
        if (windup() > 0) {
            getNavigation().stop();
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            if (n > 4) face(prey.getPos(), 20);
            if (n > 0) return;
            strike(w);
            mind.learns();
            mind.next();
            if (chain > 0) chain--;
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 46);
        }
        if (rest <= 0 && far < 15 && Math.abs(prey.getY() - getY()) < 3 && canSee(prey)) {
            List<Integer> can = new ArrayList<>();
            if (far < 6) can.add(PEN);
            if (far < 4.4) can.add(RULER);
            if (far > 3) can.add(BEADS);
            if (Wits.level(this) > 0 && left() < whole()) can.add(MINUS);
            if (!can.isEmpty()) {
                int t = Sense.taste(mind, can, random);
                if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.06f)) {
                    chain = 2 + (Wits.level(this) > 1 ? 1 : 0);
                    winded = true;
                    mind.opens(chain);
                }
                start(t);
                return;
            }
        }
        // Не любить, коли близько: рахувати зручніше здалеку
        if (age % 6 != 0) return;
        Vec3d out = getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize();
        Vec3d to = prey.getPos().add(out.rotateY(0.5f * ((age / 70) % 2 == 0 ? 1 : -1)).multiply(rest > 20 ? 6 : 3.2));
        getNavigation().startMovingTo(to.x, prey.getY(), to.z, rest > 20 ? 0.95 : 1.15);
    }

    public void wish(int t) {
        chain = busy = 0;
        winded = false;
        rest = 0;
        if (prey == null) prey = Wits.pick(this, 40, q -> 0);
        start(t);
    }

    public void still(int ticks) {
        rest = ticks;
        chain = 0;
    }

    private void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        face(prey.getPos(), 360);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(11, Math.round(WARN[t] * (chain > 0 && winded ? 0.82f : 1))));
        playSound(t == BEADS ? SoundEvents.BLOCK_AMETHYST_CLUSTER_HIT : t == MINUS ? SoundEvents.ITEM_BOOK_PAGE_TURN : SoundEvents.ENTITY_VILLAGER_WORK_LIBRARIAN, 1.5f, 0.7f);
        if (t == MINUS) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, Skills.ground((ServerWorld) getWorld(), prey.getPos().add(0, 0.5, 0)), 2.1f, 0, 40));
        mark = prey.getPos();
    }

    private Vec3d mark = Vec3d.ZERO;

    private void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void strike(ServerWorld w) {
        rest = Wits.rest(this, chain > 0 ? 8 : 42);
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        switch (trick()) {
            case PEN -> { // тонко й далеко
                busy = 6;
                setVelocity(look.x * 0.55, 0.05, look.z * 0.55);
                velocityModified = true;
                ShadowLogic.sound(this, ModSounds.SWING, 1.6f);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 7)) {
                    Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    double along = to.dotProduct(look), side = to.subtract(look.multiply(along)).length();
                    if (along > -0.3 && along < 5.6 && side < 0.95 && Math.abs(p.getY() - getY()) < 2) hurts(p, 1.1f, 0.4);
                }
            }
            case RULER -> { // лінійкою по ногах: перестрибнути
                busy = 10;
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1.1f);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 4.2f, 0, 9));
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 5)) if (p.getPos().subtract(getPos()).horizontalLength() < 4.2 && p.getY() - getY() < 0.55 && p.getY() - getY() > -1.6) hurts(p, 0.95f, 1);
            }
            case BEADS -> beads(w);
            default -> minus(w);
        }
    }

    /** Намистини котяться землею рядами: стільки рядів, скільки десятків, і стільки в ряду, скільки лишилося. Між ними можна стати. */
    private void beads(ServerWorld w) {
        int n = MathHelper.clamp(3 + left() / 3, 3, 7);
        float yaw = prey == null ? bodyYaw : Fauna.bearing(prey.getX() - getX(), prey.getZ() - getZ());
        Vec3d from = getPos().add(Vec3d.fromPolar(0, yaw).multiply(0.9));
        playSound(SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, 1.3f, 0.8f);
        for (int row = 0; row < (left() < whole() / 2 ? 2 : 1); row++) {
            int wait = row * 12, shift = row;
            ShadowTasks.run(t -> {
                if (t < wait) return true;
                if (isRemoved() || zero() > 0) return false;
                for (int i = 0; i < n; i++) bead(w, from, yaw + (i - (n - 1) / 2f + (shift % 2) * 0.5f) * 17);
                return false;
            });
        }
    }

    private void bead(ServerWorld w, Vec3d from, float yaw) {
        Vec3d way = Vec3d.fromPolar(0, yaw);
        ShadowBolt b = new ShadowBolt(this, w, 0, 0);
        b.becomeBead();
        b.setPosition(from.x, from.y + 0.3, from.z);
        w.spawnEntity(b);
        Set<LivingEntity> touched = new HashSet<>();
        ShadowTasks.run(t -> {
            if (b.isRemoved() || isRemoved() || zero() > 0) {
                b.discard();
                return false;
            }
            Vec3d at = Skills.ground(w, from.add(way.multiply(0.5 + t * 0.44)).add(0, 0.9, 0));
            if (Math.abs(at.y - b.getY()) > 1.6 || t > 34) {
                b.discard();
                return false;
            }
            b.setVelocity(at.add(0, 0.28, 0).subtract(b.getPos()));
            for (ServerPlayerEntity p : Blows.prey(w, at, 1.6)) if (p.getPos().subtract(at).horizontalLength() < 0.72 && p.getY() - at.y < 0.6 && p.getY() - at.y > -1 && touched.add(p)) hurts(p, 0.75f, 0.3);
            return true;
        });
    }

    /** Малює під тобою коло з мінусом. Не вийшов - відняв у тебе й додав собі. */
    private void minus(ServerWorld w) {
        for (ServerPlayerEntity p : Blows.prey(w, mark, 3.4)) {
            if (p.getPos().subtract(mark).horizontalLength() > 2.2 || Math.abs(p.getY() - mark.y) > 2) continue;
            hurts(p, 0.8f, 0);
            dataTracker.set(LEFT, Math.min(24, left() + 2));
            dataTracker.set(WHOLE, Math.max(whole(), left()));
            writes();
            ShadowLogic.say(p, "reckoner_minus");
            playSound(SoundEvents.ENTITY_VILLAGER_YES, 1.2f, 0.5f);
        }
    }

    private void hurts(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part) && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    // ---- Дрібниці ----

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        for (ServerPlayerEntity p : Wits.party(this, 40)) {
            if (!fought.contains(p.getUuid())) continue;
            Path.done(p, Path.RECKONER);
            ShadowLogic.task(p, "reckoner", 0.2f);
            ShadowLogic.say(p, "reckoner_dead");
        }
        dropStack(new ItemStack(ABACUS));
        dropStack(new ItemStack(ModItems.ESSENCE, 3 + random.nextInt(3)));
        dropStack(new ItemStack(net.minecraft.item.Items.GOLD_NUGGET, whole()));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BLOCK_WOOD_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_VILLAGER_DEATH;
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

    /** Замах, удар, на нулі; кожна намистина їде на своє місце. */
    private final float[] mood = new float[3], lastMood = new float[3];
    public float slid, lastSlid;
    private int was, blow = 99;

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    public int blow() {
        return blow;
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
        mood[2] += ((zero() > 0 ? 1 : 0) - mood[2]) * 0.2f;
        lastSlid = slid;
        slid += (whole() - left() - slid) * 0.3f;
    }
}
