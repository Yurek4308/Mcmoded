package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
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
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Незримий. Приходить лише до двох і більше: одному він показується, а другий може його вдарити. Хто бачить, той не дістане,
 * хто дістане, той не бачить. Тінь того, хто бачить, витягується землею туди, куди він дивиться, і показує другові, куди бити.
 */
public class Veiled extends HostileEntity {
    /** Навхрест, згори, випад - ті самі числа, що й у client/Unseen; віяло серпів і три випади з трьох боків. */
    public static final int SWEEP = 0, CHOP = 1, THRUST = 2, FAN = 3, THRICE = 4;
    private static final int[] WARN = {23, 27, 21, 26, 21};
    /** Скільки треба тримати на ньому тінь і скільки він потім стоїть спійманий. */
    public static final int HOLD = 14, PINNED = 84;
    private static final TrackedData<Optional<UUID>> SEER = DataTracker.registerData(Veiled.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<Integer> WINDUP = DataTracker.registerData(Veiled.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Veiled.class, TrackedDataHandlerRegistry.INTEGER), CAUGHT = DataTracker.registerData(Veiled.class, TrackedDataHandlerRegistry.INTEGER), HELD = DataTracker.registerData(Veiled.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last;

    /** Половинка його скла: у кожного з двох своя. Поки вона в руці, твоя тінь показує, де друг. */
    public static final Item HALF = Curios.item("veil_half", new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(), 40, (p, s) -> {
        ServerPlayerEntity o = other(p, s);
        if (o == null) {
            ShadowLogic.say(p, mate(s) == null ? "half_empty" : "half_away");
            return true;
        }
        ShadowLogic.say(p, "half_far", o.getDisplayName(), Math.round(o.getPos().distanceTo(p.getPos())));
        ShadowLogic.say(o, "half_calls", p.getDisplayName());
        o.playSoundToPlayer(ModSounds.CHIME, net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 1.2f);
        return true;
    });

    private final Wits.Mind mind = new Wits.Mind(this);
    private final Set<UUID> fought = new HashSet<>();
    private final Set<LivingEntity> touched = new HashSet<>();
    private int rest = 60, again, alone, phase, cool, busy, turn = 1, chain, idle;
    private boolean winded;
    private ServerPlayerEntity prey;
    private Vec3d course = Vec3d.ZERO;

    public Veiled(EntityType<? extends Veiled> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
        experiencePoints = 40;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 110)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("veiled_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    public static Veiled create(ServerWorld w, Vec3d at, int level) {
        Veiled v = new Veiled(ModEntities.VEILED, w);
        v.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(60 + level * 2.6);
        v.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(6.5 + level * 0.13);
        v.setHealth(v.getMaxHealth());
        Rules.harden(v, w);
        v.refreshPositionAndAngles(at.x, at.y + 0.2, at.z, 0, 0);
        w.spawnEntity(v);
        return v;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(SEER, Optional.empty());
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(CAUGHT, 0);
        b.add(HELD, 0);
    }

    /** Хто його бачить; null - ще ніхто. */
    public UUID seer() {
        return dataTracker.get(SEER).orElse(null);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int trick, int left) {
        dataTracker.set(TRICK, trick);
        dataTracker.set(WINDUP, left);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    public int caught() {
        return dataTracker.get(CAUGHT);
    }

    /** Скільки вже втримано тінню, від 0 до 1. */
    public float held() {
        return Math.min(1, dataTracker.get(HELD) / (float) HOLD);
    }

    /** Чи показується він цьому гравцеві зараз. */
    public boolean shown(PlayerEntity p) {
        return caught() > 0 || deathTime > 0 || isAiDisabled() || p.isSpectator() || p.getUuid().equals(seer());
    }

    public int phase() {
        return phase;
    }

    public String plot() {
        return "trick " + trick() + " warn " + windup() + " caught " + caught() + " held " + dataTracker.get(HELD) + " phase " + phase + " rest " + rest + " cool " + cool + " prey " + (prey == null ? null : prey.getName().getString());
    }

    /** Де на землі кінчик витягнутої тіні цього гравця: туди він дивиться. Рахує і сервер, і екран. */
    public static Vec3d finger(PlayerEntity p, float delta) {
        World w = p.getWorld();
        Vec3d eye = p.getCameraPosVec(delta), look = p.getRotationVec(delta);
        HitResult hit = w.raycast(new RaycastContext(eye, eye.add(look.multiply(24)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        Vec3d at = hit.getType() == HitResult.Type.MISS ? eye.add(look.multiply(13)) : hit.getPos().subtract(look.multiply(0.05));
        double y = Slant.top(w, new BlockPos.Mutable(), MathHelper.floor(at.x), MathHelper.floor(at.y + 0.1), MathHelper.floor(at.z), 1, 14);
        return new Vec3d(at.x, Double.isNaN(y) ? p.getY() : y, at.z);
    }

    // ---- Звідки береться ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 10 == 3) points(p);
        if (p.age % 100 != 91 || Wonder.off || d.level < 5 || !fits(p, d)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || !w.isNight() || p.getAttachedOrElse(last, -9L) + 2 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(7) != 0) return;
        ServerPlayerEntity mate = null;
        for (ServerPlayerEntity o : w.getPlayers()) if (o != p && o.squaredDistanceTo(p) < 24 * 24 && fits(o, ShadowData.get(o))) mate = o;
        if (mate == null || !w.getEntitiesByClass(Veiled.class, p.getBoundingBox().expand(80), v -> true).isEmpty()) return;
        Vec3d at = Grudge.place(p, ModEntities.VEILED);
        if (at == null) return;
        p.setAttached(last, day);
        mate.setAttached(last, day);
        create(w, at, (d.level + ShadowData.get(mate).level) / 2);
    }

    private static boolean fits(ServerPlayerEntity p, ShadowData d) {
        return !p.isCreative() && !p.isSpectator() && p.isAlive() && !p.isSleeping() && !d.has(ShadowData.LENT | ShadowData.SPIRIT) && !d.has(ShadowData.INSIDE) && !d.fighting() && !d.dueling();
    }

    // ---- Половинка ----

    private static UUID mate(ItemStack s) {
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        NbtCompound n = c == null ? null : c.copyNbt();
        return n == null || !n.containsUuid("mate") ? null : n.getUuid("mate");
    }

    private static ServerPlayerEntity other(ServerPlayerEntity p, ItemStack s) {
        UUID id = mate(s);
        ServerPlayerEntity o = id == null ? null : p.getServer().getPlayerManager().getPlayer(id);
        return o == null || o.getWorld() != p.getWorld() || !o.isAlive() ? null : o;
    }

    static ItemStack half(ServerPlayerEntity mate) {
        ItemStack s = new ItemStack(HALF);
        NbtCompound n = new NbtCompound();
        n.putUuid("mate", mate.getUuid());
        s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        s.set(DataComponentTypes.CUSTOM_NAME, net.minecraft.text.Text.translatable("item.shadowself.veil_half.of", mate.getName()).styled(x -> x.withItalic(false)));
        return s;
    }

    /** Поки половинка в руці, тінь тягнеться до друга. */
    private static void points(ServerPlayerEntity p) {
        ItemStack s = p.getMainHandStack().isOf(HALF) ? p.getMainHandStack() : p.getOffHandStack().isOf(HALF) ? p.getOffHandStack() : null;
        ServerPlayerEntity o = s == null ? null : other(p, s);
        if (o != null && ServerPlayNetworking.canSend(p, Net.Way.ID)) ServerPlayNetworking.send(p, new Net.Way(o.getX(), o.getY(), o.getZ(), 14));
    }

    // ---- Розум ----

    private ServerPlayerEntity sees(ServerWorld w) {
        UUID id = seer();
        return id != null && w.getPlayerByUuid(id) instanceof ServerPlayerEntity p && p.isAlive() && !p.isSpectator() && !p.isCreative() && p.squaredDistanceTo(this) < 40 * 40 ? p : null;
    }

    /** Тепер бачить інший. */
    public void swap(ServerWorld w, List<ServerPlayerEntity> all) {
        UUID now = seer();
        List<ServerPlayerEntity> can = new ArrayList<>(all);
        if (can.size() > 1) can.removeIf(p -> p.getUuid().equals(now));
        if (can.isEmpty()) return;
        ServerPlayerEntity to = can.get(random.nextInt(can.size()));
        dataTracker.set(SEER, Optional.of(to.getUuid()));
        dataTracker.set(HELD, 0);
        for (ServerPlayerEntity p : all) {
            if (p == to) ShadowLogic.say(p, "veiled_seer");
            else ShadowLogic.say(p, "veiled_blind", to.getDisplayName());
            p.playSoundToPlayer(ModSounds.CHIME, net.minecraft.sound.SoundCategory.HOSTILE, 0.9f, p == to ? 1.3f : 0.7f);
        }
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        fallDistance = 0;
        List<ServerPlayerEntity> all = Wits.party(this, 38);
        for (ServerPlayerEntity p : all) fought.add(p.getUuid());
        alone = all.size() < 2 ? alone + 1 : 0;
        idle = all.isEmpty() ? idle + 1 : 0;
        if (alone > 20 * 14 || idle > 60 || w.isDay() && age > 400 && w.getDimension().hasSkyLight()) {
            for (ServerPlayerEntity p : all) ShadowLogic.say(p, "veiled_leaves");
            fade();
            return;
        }
        ServerPlayerEntity seer = sees(w);
        if (seer == null && !all.isEmpty()) {
            swap(w, all);
            seer = sees(w);
            for (ServerPlayerEntity p : all) {
                Lore.open(p, Lore.Page.VEILED);
                Lore.say(p, Lore.Line.VEILED);
            }
        }
        mind.tick();
        if (cool > 0) cool--;
        if (caught() > 0) {
            dataTracker.set(CAUGHT, caught() - 1);
            dataTracker.set(WINDUP, 0);
            setVelocity(getVelocity().multiply(0.4));
            if (caught() == 0) {
                cool = 90;
                rest = 24;
                blink(w, 6);
            }
            return;
        }
        if (seer != null) pinned(w, seer, all);
        if (caught() > 0) return;
        int now = getHealth() < getMaxHealth() / 3 ? 2 : getHealth() < getMaxHealth() * 2 / 3 ? 1 : 0;
        if (now > phase) {
            phase = now;
            swap(w, all);
            blink(w, 8);
            rest = Math.max(rest, 26);
            return;
        }
        if (busy > 0) {
            thrust(w);
            return;
        }
        // Б'є переважно того, хто його не бачить
        if (prey == null || !prey.isAlive() || prey.getWorld() != w || prey.squaredDistanceTo(this) > 40 * 40 || windup() == 0 && age % 60 == 0) {
            ServerPlayerEntity s = seer;
            prey = Wits.pick(this, 38, q -> q == s ? random.nextInt(4) == 0 ? -2 : 3 : 0);
        }
        if (prey == null) return;
        getLookControl().lookAt(prey, 40, 40);
        double far = prey.getPos().subtract(getPos()).horizontalLength();
        if (windup() > 0) {
            int left = windup() - 1;
            dataTracker.set(WINDUP, left);
            hover(w, Vec3d.ZERO, 0);
            if (left > 4) face(prey.getPos(), 20);
            if (left == 9) w.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, net.minecraft.sound.SoundCategory.HOSTILE, 1.6f, 1.5f); // другий бодай почує, звідки
            if (left > 0) return;
            mind.next();
            strike(w);
            mind.learns();
            if (chain > 0) chain--;
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 40);
        }
        if (rest <= 0 && far < 8) {
            List<Integer> can = new ArrayList<>();
            if (far < 3.4) can.add(SWEEP);
            if (far < 5) can.add(CHOP);
            if (far > 3) can.add(THRUST);
            if (far > 2.4) can.add(FAN);
            if (phase > 0 && Wits.level(this) > 0) can.add(THRICE);
            int t = Sense.taste(mind, can, random);
            if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.08f * phase)) {
                chain = 1 + random.nextInt(1 + phase);
                winded = true;
                mind.opens(chain + 1);
                chain++;
            }
            start(t);
            return;
        }
        roam(w, seer, far);
    }

    /** Тінь лягла на нього й тримається: спійманий, і тепер його видно всім. */
    private void pinned(ServerWorld w, ServerPlayerEntity seer, List<ServerPlayerEntity> all) {
        Vec3d tip = finger(seer, 1);
        int held = dataTracker.get(HELD);
        boolean on = cool == 0 && tip.subtract(getPos()).horizontalLength() < 1.7 && Math.abs(tip.y - getY()) < 3;
        held = on ? held + 1 : Math.max(0, held - 2);
        if (held != dataTracker.get(HELD)) dataTracker.set(HELD, held);
        if (held < HOLD) return;
        dataTracker.set(HELD, 0);
        dataTracker.set(CAUGHT, PINNED);
        dataTracker.set(WINDUP, 0);
        busy = chain = 0;
        winded = false;
        mind.breaks();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BIND, getPos(), 1.6f, 0, PINNED));
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 3, 0, 14));
        ShadowLogic.sound(this, ModSounds.BIND, 1.2f);
        for (ServerPlayerEntity p : all) {
            ShadowLogic.say(p, p == seer ? "veiled_held" : "veiled_strike");
            if (p == seer) Path.done(p, Path.VEILED_SHOW);
        }
    }

    /** Пливе за спину тому, хто не бачить, і сахається від кінчика тіні. */
    private void roam(ServerWorld w, ServerPlayerEntity seer, double far) {
        Vec3d back = prey.getPos().add(Vec3d.fromPolar(0, prey.getYaw() + 180 + 50 * turn).multiply(rest > 14 ? 5 : 2.6)), to = back.subtract(getPos()).multiply(1, 0, 1);
        if (random.nextInt(90) == 0) turn = -turn;
        double speed = far > 10 ? 0.34 : 0.2 + 0.04 * phase;
        if (seer != null && cool == 0 && Wits.level(this) > 0) {
            Vec3d off = getPos().subtract(finger(seer, 1)).multiply(1, 0, 1);
            if (off.length() < 3.6) {
                to = off.lengthSquared() < 0.05 ? Vec3d.fromPolar(0, random.nextInt(360)) : off.normalize().add(to.normalize().multiply(0.7));
                speed = dataTracker.get(HELD) > 4 ? 0.13 : 0.24; // придавлений тінню, він ледь ворушиться
            }
        }
        hover(w, to.lengthSquared() < 0.09 ? Vec3d.ZERO : to.normalize(), speed);
        face(prey.getPos(), 14);
    }

    private void hover(ServerWorld w, Vec3d way, double speed) {
        double y = Slant.top(w, new BlockPos.Mutable(), MathHelper.floor(getX()), MathHelper.floor(getY() + 0.5), MathHelper.floor(getZ()), 2, 8);
        double up = Double.isNaN(y) ? -0.12 : MathHelper.clamp((y + 0.2 - getY()) * 0.3, -0.3, 0.35);
        if (horizontalCollision && way != Vec3d.ZERO) up = 0.3;
        Vec3d v = getVelocity().multiply(0.72).add(way.multiply(speed * 0.28));
        setVelocity(v.x, up, v.z);
    }

    private void face(Vec3d at, float most) {
        Vec3d to = at.subtract(getPos());
        if (to.horizontalLengthSquared() < 0.05) return;
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void blink(ServerWorld w, double r) {
        for (int i = 0; i < 14; i++) {
            double a = random.nextDouble() * MathHelper.TAU;
            Vec3d at = Skills.ground(w, getPos().add(Math.cos(a) * r, 1.4, Math.sin(a) * r));
            if (Math.abs(at.y - getY()) > 4 || !w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at.add(0, 0.2, 0)))) continue;
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 1.6f, 0, 12));
            refreshPositionAndAngles(at.x, at.y + 0.2, at.z, getYaw(), 0);
            ShadowLogic.sound(this, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f);
            return;
        }
    }

    public void wish(int t) {
        chain = again = 0;
        winded = false;
        rest = 0;
        start(t);
    }

    public void still(int ticks) {
        rest = ticks;
    }

    private void start(int t) {
        if (prey != null) mind.eyes(prey);
        mind.tries(t);
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(12, Math.round(WARN[t] * (chain > 0 && winded ? 0.8f : 1))));
        ShadowLogic.sound(this, ModSounds.CHARGE, 1.8f);
    }

    private void strike(ServerWorld w) {
        rest = Wits.rest(this, chain > 0 ? 9 : 44);
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        ShadowLogic.sound(this, ModSounds.SWING, 1.3f);
        switch (trick()) {
            case SWEEP -> {
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 4.2)) {
                    Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    if (to.length() < 3.8 && Math.abs(p.getY() - getY()) < 2.4 && (to.lengthSquared() < 0.4 || to.normalize().dotProduct(look) > 0.1)) hit(p, 1, 0.6);
                }
            }
            case CHOP -> {
                for (int i = 1; i <= 4; i++) ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, Skills.ground(w, getPos().add(look.multiply(1.2 * i)).add(0, 0.5, 0)), 0.9f, 0, 9));
                ShadowLogic.sound(this, ModSounds.SLAM, 1.4f);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 6.4)) {
                    Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    double along = to.dotProduct(look), side = to.subtract(look.multiply(along)).length();
                    if (along > -0.4 && along < 5.6 && side < 1.15 && Math.abs(p.getY() - getY()) < 2.4) hit(p, 1.35f, 0.4);
                }
            }
            case FAN -> { // три серпи, а між ними місце для одного
                Vec3d at = Skills.ground(w, getPos().add(0, 0.5, 0));
                for (int i = -1; i <= 1; i++) Blows.crescent(this, at, bodyYaw + i * 33, 1.5f, 20, 0, e -> {
                    if (e instanceof ServerPlayerEntity p) hit(p, 0.85f, 0.4);
                });
            }
            default -> {
                if (trick() == THRICE && again == 0) again = 3;
                course = (prey == null ? getPos().add(look) : mind.aim(prey, 6)).subtract(getPos()).multiply(1, 0, 1).normalize();
                busy = 9;
                touched.clear();
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1.5f);
            }
        }
    }

    private void thrust(ServerWorld w) {
        busy--;
        setVelocity(course.multiply(0.82));
        for (ServerPlayerEntity p : Blows.prey(w, getPos(), 1.9)) if (Math.abs(p.getY() - getY()) < 2.4 && touched.add(p)) hit(p, 1.1f, 0.8);
        if (horizontalCollision) busy = 0;
        if (busy > 0 || trick() != THRICE || --again <= 0 || prey == null || !prey.isAlive()) {
            if (busy == 0) again = 0;
            return;
        }
        // Зникає й випадає вже з іншого боку. Дзвенить за мить до того
        double a = Math.atan2(getZ() - prey.getZ(), getX() - prey.getX()) + 2.1;
        for (int i = 0; i < 8; i++) {
            Vec3d at = Skills.ground(w, prey.getPos().add(Math.cos(a + i * 0.5) * 4.6, 1.2, Math.sin(a + i * 0.5) * 4.6));
            if (Math.abs(at.y - prey.getY()) > 3 || !w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at.add(0, 0.2, 0)))) continue;
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 1.4f, 0, 10));
            refreshPositionAndAngles(at.x, at.y + 0.2, at.z, getYaw(), 0);
            setVelocity(Vec3d.ZERO);
            face(prey.getPos(), 360);
            w.playSound(null, at.x, at.y + 1, at.z, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, net.minecraft.sound.SoundCategory.HOSTILE, 1.6f, 1.7f);
            break;
        }
        dataTracker.set(WINDUP, 13);
    }

    private void hit(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part)) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    private void fade() {
        ShadowLogic.puff(this, 16);
        discard();
    }

    // ---- Удари по ньому ----

    private long told = -200;

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.IN_WALL) || source.isOf(net.minecraft.entity.damage.DamageTypes.FALL)) return false;
        if (source.getAttacker() instanceof ServerPlayerEntity p) {
            if (caught() == 0 && p.getUuid().equals(seer())) { // хто бачить, той не дістане
                if (age - told > 50) {
                    told = age;
                    ShadowLogic.say(p, "veiled_through");
                }
                ShadowLogic.sound(this, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.6f);
                return false;
            }
            amount *= caught() > 0 ? 1.35f : 0.75f;
        }
        return super.damage(source, mind.hurts(amount));
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        ServerWorld w = (ServerWorld) getWorld();
        List<ServerPlayerEntity> all = Wits.party(this, 40);
        all.removeIf(p -> !fought.contains(p.getUuid()));
        for (int i = 0; i < all.size(); i++) {
            ServerPlayerEntity p = all.get(i);
            Path.done(p, Path.VEILED);
            ShadowLogic.task(p, "veiled", 0.13f);
            if (all.size() > 1) p.giveItemStack(half(all.get((i + 1) % all.size())));
        }
        dropStack(new ItemStack(ModItems.ESSENCE, 5));
        dropStack(new ItemStack(ModItems.DARK_MATTER));
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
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

    private final float[] mood = new float[5], lastMood = new float[5];
    private int was, cuts;

    /** Замах, удар, спійманий, наскільки видно, розгін. */
    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    /** Кому показувати, вирішує екран: він знає, хто дивиться. */
    public void look(boolean visible) {
        want = visible;
    }

    private boolean want;

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int left = windup();
        if (was > 0 && left == 0 && caught() == 0) cuts = 9;
        else if (cuts > 0) cuts--;
        was = left;
        float speed = (float) Math.min(1, Math.hypot(getX() - prevX, getZ() - prevZ) * 4);
        float[] to = {left > 0 ? 1 : 0, cuts > 0 ? 1 : 0, caught() > 0 ? 1 : 0, want ? 1 : 0, speed}, k = {0.16f, cuts > 0 ? 0.6f : 0.16f, 0.3f, 0.16f, 0.2f};
        for (int i = 0; i < 5; i++) mood[i] += (to[i] - mood[i]) * k[i];
    }
}
