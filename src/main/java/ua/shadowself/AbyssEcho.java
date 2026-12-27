package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Locale;

/** Відлуння людини зі спогаду: світла постать, якою керує саме випробування. Її не можна ні вдарити, ні зіштовхнути. */
public class AbyssEcho extends MobEntity implements Calm {
    public enum Who {
        BOY, YAR, VILHA, HLOD, TUR, VERES, ZORYA, SELF, LITTLE,
        /** Ті, хто торгує на ярмарку, ті, хто прийшов подивитися, і нічний помічник по господарству. */
        TAILOR, LAMPLIGHTER, CLOCKMAKER, FISHER, PEDLAR, READER, GUEST_A, GUEST_B, GUEST_C, GUEST_D, HELPER,
        /** Кухарка, іграшковик, силач, шахрай зі стаканчиками, стрілець, заводій перегонів, ворожка, музики й ще гості. */
        COOK, TOYMAKER, STRONGMAN, THIMBLE, SHOOTER, BOOKIE, SEER, DRUMMER, LUTIST, PIPER, GUEST_E, GUEST_F, GUEST_G, GUEST_H;

        /** Люд із ярмарку: тіні, а не золоті спогади. */
        public boolean folk() {
            return ordinal() >= TAILOR.ordinal() && this != HELPER;
        }

        public boolean child() {
            return this == BOY || this == ZORYA || this == LITTLE || this == PEDLAR || this == GUEST_D || this == GUEST_G;
        }
    }

    /** Що робить постать. */
    public enum Pose {
        STAND, WAVE, GUARD, AIM, KNEEL, SIT,
        /** Мала тінь: сидить на цямринні, стрибає лічилку, спить, згорнувшись. */
        RIM, HOP, SLEEP,
        /** Помічник: жне, копає, несе щось над головою; торговець показує крам. */
        HOE, DIG, CARRY, OFFER,
        /** Ярмарок: їсть, плещуть у долоні, радіє, танцює, бʼє в бубон, грає на лютні й сопілці, їде верхи, тримає щось на жердині, жонглює, дивиться вгору, балакає. */
        EAT, CLAP, CHEER, DANCE, DRUM, LUTE, PIPE, RIDE, HOLD, JUGGLE, SKY, CHAT, LAUGH
    }

    /** Що при собі: нічого, вʼязка кульок, паперовий ліхтар на жердині, кухоль, вата, ходулі, жердина паперового кита, одна кулька. */
    public static final int BALLOONS = 1, LAMP = 2, MUG = 3, CANDY = 4, STILTS = 5, POLE = 6, BALLOON = 7;

    private static final TrackedData<Integer> WHO = DataTracker.registerData(AbyssEcho.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> POSE_OF = DataTracker.registerData(AbyssEcho.class, TrackedDataHandlerRegistry.INTEGER);
    /** Чиє обличчя в постаті: номер гравця, коли це його власна тінь. */
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(AbyssEcho.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> GEAR = DataTracker.registerData(AbyssEcho.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> GOING = DataTracker.registerData(AbyssEcho.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Загублена, що чогось просить: її можна торкнутися. */
    private static final TrackedData<Boolean> ASKS = DataTracker.registerData(AbyssEcho.class, TrackedDataHandlerRegistry.BOOLEAN);
    static final int FADE = 24;

    private int left = -1;
    /** Лише на екрані: скільки вже тане. */
    public int fading, shown;

    public AbyssEcho(EntityType<? extends AbyssEcho> type, World world) {
        super(type, world);
        setInvulnerable(true);
        setSilent(true);
        setNoGravity(true);
        setPersistent();
        noClip = true;
    }

    static AbyssEcho come(ServerWorld w, Who who, Pose pose, Vec3d at, float yaw) {
        AbyssEcho e = new AbyssEcho(ModEntities.ECHO, w);
        e.setAiDisabled(true);
        e.dataTracker.set(WHO, who.ordinal());
        e.pose(pose);
        e.getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(who.child() ? 0.64 : who == Who.TUR ? 1.18 : who == Who.HLOD || who == Who.FISHER ? 1.08 : who == Who.STRONGMAN ? 1.24 : who == Who.HELPER ? 0.72 : 1);
        e.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        e.bodyYaw = e.headYaw = e.prevBodyYaw = e.prevHeadYaw = yaw;
        w.spawnEntity(e);
        return e;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_SCALE, 1);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(WHO, 0);
        b.add(POSE_OF, 0);
        b.add(GOING, false);
        b.add(ASKS, false);
        b.add(OWNER, 0);
        b.add(GEAR, 0);
    }

    public Who who() {
        return Who.values()[MathHelper.clamp(dataTracker.get(WHO), 0, Who.values().length - 1)];
    }

    public Pose stance() {
        return Pose.values()[MathHelper.clamp(dataTracker.get(POSE_OF), 0, Pose.values().length - 1)];
    }

    public int owner() {
        return dataTracker.get(OWNER);
    }

    void owner(LivingEntity p) {
        dataTracker.set(OWNER, p.getId());
    }

    public int gear() {
        return dataTracker.get(GEAR);
    }

    AbyssEcho gear(int g) {
        dataTracker.set(GEAR, g);
        return this;
    }

    void pose(Pose p) {
        dataTracker.set(POSE_OF, p.ordinal());
    }

    public boolean asks() {
        return dataTracker.get(ASKS);
    }

    void asks(boolean yes) {
        dataTracker.set(ASKS, yes);
    }

    public boolean going() {
        return dataTracker.get(GOING);
    }

    /** Розтанути, а не зникнути. */
    void fade() {
        if (left >= 0) return;
        dataTracker.set(GOING, true);
        left = FADE;
    }

    /** Ступити в іншу точку, дивлячись туди, куди йде. */
    void walk(double x, double y, double z) {
        double dx = x - getX(), dz = z - getZ();
        if (dx * dx + dz * dz > 1e-4) look((float) Math.toDegrees(Math.atan2(-dx, dz)), 0.4f);
        setPosition(x, y, z);
    }

    void look(float yaw, float k) {
        float to = getYaw() + MathHelper.wrapDegrees(yaw - getYaw()) * k;
        setYaw(to);
        bodyYaw = headYaw = to;
    }

    void look(LivingEntity at) {
        look((float) Math.toDegrees(Math.atan2(getX() - at.getX(), at.getZ() - getZ())), 0.2f);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            shown++;
            if (going()) fading++;
            if (random.nextInt(who() == Who.LITTLE ? 12 : 4) == 0) getWorld().addParticle(who() == Who.LITTLE ? ModParticles.RISE : ModParticles.SPARK, getParticleX(0.6), getRandomBodyY(), getParticleZ(0.6), 0, 0.015, 0);
        } else if (left > 0 && --left == 0) discard();
        else if (age % 100 == 0 && getWorld() instanceof ServerWorld w && w.getPlayers(p -> p.squaredDistanceTo(this) < 140 * 140).isEmpty()) discard();
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return who() == Who.LITTLE || asks(); // решти не торкнутися
    }

    @Override
    protected net.minecraft.util.ActionResult interactMob(net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.Hand hand) {
        if (who() != Who.LITTLE && !asks() || hand != net.minecraft.util.Hand.MAIN_HAND) return net.minecraft.util.ActionResult.PASS;
        if (asks()) {
            if (player instanceof net.minecraft.server.network.ServerPlayerEntity p) Lost.touch(p, this);
            return net.minecraft.util.ActionResult.SUCCESS;
        }
        if (player instanceof net.minecraft.server.network.ServerPlayerEntity p) Hearth.touch(p, this);
        return net.minecraft.util.ActionResult.SUCCESS;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushAway(net.minecraft.entity.Entity entity) {
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    public String id() {
        return who().name().toLowerCase(Locale.ROOT);
    }
}
