package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Дві голови на одному тілі, і кожна знає краще. Ліва тримає ліву руку, права - праву. Кинеш кожній різне, заздритимуть і битимуть одна одну;
 * кинеш однакове, помиряться на твою голову; даси лише одній, друга образиться, і її рука повисне.
 */
public class Twain extends Brute {
    /** Ліва: довбня згори, довбня навідліг. Права: брила, жменя. Разом: оплеск, тупіт, лобами. */
    public static final int CLUB = 0, SWEEP = 1, ROCK = 2, SCOOP = 3, CLAP = 4, STAMP = 5, BUTT = 6;
    /** Б'ється; гризуться між собою; помирились і лютують. */
    public static final int FIGHTS = 0, BICKERS = 1, AGREES = 2;
    private static final int[] WARN = {20, 18, 21, 16, 19, 20, 17};
    private static final int LINES = 8;
    private static final TrackedData<Integer> LEFT = DataTracker.registerData(Twain.class, TrackedDataHandlerRegistry.INTEGER), RIGHT = DataTracker.registerData(Twain.class, TrackedDataHandlerRegistry.INTEGER), SULK = DataTracker.registerData(Twain.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<ItemStack> HAS_LEFT = DataTracker.registerData(Twain.class, TrackedDataHandlerRegistry.ITEM_STACK), HAS_RIGHT = DataTracker.registerData(Twain.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static AttachmentType<Long> last;

    /** Яблуко розбрату: кинь між ворогів, і їм стане не до тебе. */
    public static final Item APPLE = Curios.item("discord_apple", new Item.Settings().maxDamage(24).rarity(Rarity.EPIC), 20 * 40, Twain::discord);

    private int sulks, full, alone, talk = 130, round, butt, hushed;
    private Vec3d course = Vec3d.ZERO;
    private final List<LivingEntity> bumped = new ArrayList<>();

    public Twain(EntityType<? extends Twain> type, World world) {
        super(type, world, "twain", BossBar.Color.RED, 4);
        experiencePoints = 50;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 120).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.6).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 20);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("twain_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 23 || !time(p, d, 9, 12600, 21500, 7, last, 30)) return;
        Vec3d at = spot(p, 30, 12, (w, b) -> w.isAir(b.up(3)) || w.getBlockState(b.up(3)).getBlock() instanceof LeavesBlock);
        if (at == null) return;
        p.setAttached(last, p.getServerWorld().getServer().getOverworld().getTimeOfDay() / 24000);
        create(p.getServerWorld(), at, d.level);
    }

    public static Twain create(ServerWorld w, Vec3d at, int level) {
        return place(new Twain(ModEntities.TWAIN, w), w, at, 72 + level * 3, 5.8 + level * 0.14, w.random.nextInt(360));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(LEFT, -1);
        b.add(RIGHT, -1);
        b.add(SULK, 0);
        b.add(HAS_LEFT, ItemStack.EMPTY);
        b.add(HAS_RIGHT, ItemStack.EMPTY);
    }

    /** Що зараз каже ця голова: номер рядка, -1 - мовчить. */
    public int line(int head) {
        return dataTracker.get(head == 0 ? LEFT : RIGHT);
    }

    private void line(int head, int n) {
        dataTracker.set(head == 0 ? LEFT : RIGHT, n);
        if (n >= 0) playSound(head == 0 ? SoundEvents.ENTITY_PIGLIN_BRUTE_AMBIENT : SoundEvents.ENTITY_PILLAGER_AMBIENT, 1.7f, head == 0 ? 0.45f : 0.6f);
    }

    /** Чия рука висить: 0 - нічия, 1 - ліва, 2 - права. */
    public int sulk() {
        return dataTracker.get(SULK);
    }

    public ItemStack has(int head) {
        return dataTracker.get(head == 0 ? HAS_LEFT : HAS_RIGHT);
    }

    private void has(int head, ItemStack s) {
        dataTracker.set(head == 0 ? HAS_LEFT : HAS_RIGHT, s);
    }

    @Override
    public String plot() {
        return super.plot() + " sulk " + sulk() + " left " + has(0) + " right " + has(1) + " full " + full + " lines " + line(0) + "/" + line(1);
    }

    /** Де голова, у світі. */
    public Vec3d head(int i, float delta) {
        float yaw = MathHelper.lerpAngleDegrees(delta, prevBodyYaw, bodyYaw);
        return getLerpedPos(delta).add(Vec3d.fromPolar(0, yaw + (i == 0 ? -90 : 90)).multiply(0.75)).add(Vec3d.fromPolar(0, yaw).multiply(0.35)).add(0, 3.45, 0);
    }

    // ---- Сварка ----

    @Override
    protected boolean busy(ServerWorld w, List<ServerPlayerEntity> all) {
        talks();
        if (age % 4 == 0) leaves(w);
        if (full > 0) full--;
        if (sulks > 0 && --sulks == 0) dataTracker.set(SULK, 0);
        if (state() == BICKERS) {
            bickers(w, all);
            return true;
        }
        if (state() == AGREES && inState > 220) {
            state(FIGHTS);
            full = 260;
        }
        if (butt > 0) {
            rams(w);
            return true;
        }
        if (full > 0) return false;
        if (age % 4 == 0) feeds(w, all);
        boolean left = !has(0).isEmpty(), right = !has(1).isEmpty();
        if (left && right) shares(all);
        else if (left || right) {
            if (++alone > 130) { // другій так нічого й не дали
                int poor = left ? 1 : 0;
                dataTracker.set(SULK, poor + 1);
                sulks = 300;
                full = 360;
                eaten(w, left ? 0 : 1);
                breaks();
                line(poor, 40 + random.nextInt(3));
                hushed = 90;
                for (ServerPlayerEntity p : all) {
                    ShadowLogic.say(p, poor == 0 ? "twain_sulk_left" : "twain_sulk_right");
                    Path.done(p, Path.TWAIN_SULK);
                }
            }
        }
        // Бачить щось на землі, і бійка може зачекати
        if (windup() == 0 && !(left && right)) {
            ItemEntity i = lies(w, 9);
            if (i != null && (left || right ? has(left ? 0 : 1).getItem() != i.getStack().getItem() || random.nextInt(3) == 0 : true)) {
                face(i.getPos(), 9);
                if (age % 5 == 0) getNavigation().startMovingTo(i, 1.1);
                return true;
            }
        }
        return false;
    }

    private ItemEntity lies(ServerWorld w, double r) {
        return w.getEntitiesByClass(ItemEntity.class, getBoundingBox().expand(r, 4, r), i -> i.isAlive() && i.age > 8 && i.getOwner() instanceof ServerPlayerEntity).stream().min(Comparator.comparingDouble(this::squaredDistanceTo)).orElse(null);
    }

    /** Підбирає та голова, з чийого боку лежить; якщо в неї вже є, то друга. */
    private void feeds(ServerWorld w, List<ServerPlayerEntity> all) {
        ItemEntity i = lies(w, 2.2);
        if (i == null) return;
        Vec3d to = i.getPos().subtract(getPos()), side = Vec3d.fromPolar(0, bodyYaw - 90);
        int head = to.dotProduct(side) > 0 ? 0 : 1;
        if (!has(head).isEmpty()) head = 1 - head;
        if (!has(head).isEmpty()) return;
        has(head, i.getStack().copyWithCount(1));
        i.getStack().decrement(1);
        if (i.getStack().isEmpty()) i.discard();
        alone = 0;
        playSound(SoundEvents.ENTITY_ITEM_PICKUP, 1.4f, 0.6f);
        line(head, 30 + random.nextInt(3));
        hushed = 60;
        if (has(1 - head).isEmpty()) for (ServerPlayerEntity p : all) ShadowLogic.say(p, head == 0 ? "twain_has_left" : "twain_has_right");
    }

    private void shares(List<ServerPlayerEntity> all) {
        boolean same = has(0).isOf(has(1).getItem());
        breaks();
        getNavigation().stop();
        line(0, same ? 46 : 43);
        line(1, same ? 46 : 43);
        hushed = 70;
        state(same ? AGREES : BICKERS);
        for (ServerPlayerEntity p : all) {
            ShadowLogic.say(p, same ? "twain_agree" : "twain_bicker");
            if (!same) Path.done(p, Path.TWAIN_BICKER);
        }
        if (!same) return;
        eaten((ServerWorld) getWorld(), 0);
        eaten((ServerWorld) getWorld(), 1);
        rest = 10;
    }

    private void eaten(ServerWorld w, int head) {
        if (has(head).isEmpty()) return;
        Vec3d at = head(head, 1);
        w.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, has(head)), at.x, at.y - 0.3, at.z, 14, 0.15, 0.1, 0.15, 0.08);
        playSound(SoundEvents.ENTITY_GENERIC_EAT, 1.6f, 0.5f);
        has(head, ItemStack.EMPTY);
    }

    /** Лупцюють одна одну: стоїть на місці, сам собі ворог. */
    private void bickers(ServerWorld w, List<ServerPlayerEntity> all) {
        getNavigation().stop();
        int every = 15;
        if (inState % every == every - 1) {
            int who = inState / every % 2;
            selfish = true;
            timeUntilRegen = 0;
            super.damage(getDamageSources().mobAttack(this), getMaxHealth() * 0.032f);
            selfish = false;
            Vec3d at = head(1 - who, 1);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.HOSTILE, 1.6f, 0.6f);
            w.spawnParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 12, 0.25, 0.25, 0.25, 0.3);
            if (inState % (every * 2) == every - 1) line(who, 50 + random.nextInt(4));
        }
        if (inState < 170 || isDead()) return;
        eaten(w, 0);
        eaten(w, 1);
        full = 320;
        rest = 40;
        mind.tires(Wits.BREATH);
        state(FIGHTS);
    }

    /** Сперечаються завжди, навіть коли б'ються: ліва каже, права відповідає. */
    private void talks() {
        if (hushed > 0) {
            if (--hushed == 0) {
                line(0, -1);
                line(1, -1);
            }
            return;
        }
        if (state() != FIGHTS) return;
        talk--;
        if (talk == 62) line(1, round);
        if (talk == 110) line(0, round);
        if (talk == 30) {
            line(0, -1);
            line(1, -1);
        }
        if (talk <= 0) {
            round = (round + 1 + random.nextInt(LINES - 1)) % LINES;
            talk = 190 + random.nextInt(120);
        }
    }

    /** Продирається крізь листя, не крізь стіни. */
    private void leaves(ServerWorld w) {
        if (!w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) return;
        for (BlockPos b : BlockPos.iterate(BlockPos.ofFloored(getX() - 1.4, getY() + 1, getZ() - 1.4), BlockPos.ofFloored(getX() + 1.4, getY() + 4, getZ() + 1.4))) if (w.getBlockState(b).getBlock() instanceof LeavesBlock) w.breakBlock(b, false, this);
    }

    // ---- Удари ----

    @Override
    protected int[] warn() {
        return WARN;
    }

    @Override
    protected void can(ServerWorld w, List<Integer> can, double far) {
        boolean left = sulk() != 1, right = sulk() != 2, both = left && right;
        if (left && far < 6.5) can.add(CLUB);
        if (left && far < 5) can.add(SWEEP);
        if (right && far > 5) can.add(ROCK);
        if (right && far < 4.4) can.add(SCOOP);
        if (both && far < 8) can.add(CLAP);
        if (far < 7) can.add(STAMP);
        if (both && far > 4.5 && Wits.level(this) > 0 || state() == AGREES && far > 4) can.add(BUTT);
    }

    @Override
    protected void start(int t) {
        super.start(t);
        playSound(t == CLUB || t == SWEEP ? SoundEvents.ENTITY_PIGLIN_BRUTE_ANGRY : SoundEvents.ENTITY_RAVAGER_ROAR, 1.3f, 0.55f);
    }

    @Override
    protected void after() {
        super.after();
        if (state() == AGREES) rest = Math.round(rest * 0.45f); // удвох і батька легше бити
    }

    @Override
    protected void strike(ServerWorld w, int trick, double far) {
        Vec3d dir = ahead();
        switch (trick) {
            case CLUB -> {
                Vec3d at = Skills.ground(w, getPos().add(dir.multiply(Math.min(5, Math.max(2.4, far)))).add(0, 1, 0));
                w.playSound(null, at.x, at.y, at.z, ModSounds.SLAM, SoundCategory.HOSTILE, 1.2f, 0.6f);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at, 3, 0, 9));
                dust(w, at, 30);
                for (ServerPlayerEntity p : Blows.prey(w, at, 4)) if (p.getPos().subtract(at).horizontalLength() < 2.3 && Math.abs(p.getY() - at.y) < 2.5) hurts(p, 1.3f, 0.6);
                Blows.furrow(this, getPos(), bodyYaw, 7, 1.3, 0.9f, 0, new java.util.HashSet<>(), e -> hurts(e, 0.7f, 0.3));
            }
            case SWEEP -> {
                w.playSound(null, getX(), getY(), getZ(), ModSounds.WHOOSH, SoundCategory.HOSTILE, 1.5f, 0.5f);
                arc(w, 5.4, 95, 1.05f, 1.3);
            }
            case ROCK -> {
                int n = state() == AGREES || Wits.level(this) > 1 ? 3 : 1 + Wits.level(this);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || prey == null || state() == BICKERS) return false;
                    if (t % 8 != 0) return true;
                    Blows.lump(this, Skills.ground(w, mind.aim(prey, t == 0 ? 18 : 10).add(0, 0.6, 0)), 1.9f, 0, e -> hurts(e, 0.85f, 0.5));
                    return t / 8 + 1 < n;
                });
            }
            case SCOOP -> {
                w.playSound(null, getX(), getY(), getZ(), ModSounds.WHOOSH, SoundCategory.HOSTILE, 1.3f, 0.8f);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 5)) {
                    Vec3d t = p.getPos().subtract(getPos());
                    if (t.horizontalLength() > 4.3 || Math.abs(t.y) > 3 || t.multiply(1, 0, 1).normalize().dotProduct(dir) < 0.35 || !hurts(p, 0.7f, 0)) continue;
                    ServerPlayerEntity other = Blows.prey(w, getPos(), 16).stream().filter(q -> q != p).findFirst().orElse(null);
                    if (other != null) Blows.toss(this, p, other, power() * 0.7f);
                    else fling(p, new Vec3d(dir.x * 0.5, 1.05, dir.z * 0.5));
                    ShadowLogic.say(p, "twain_scoop");
                }
            }
            case CLAP -> {
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 0.9f, 1.3f);
                Blows.crescent(this, getPos().add(dir.multiply(1.4)), bodyYaw, 2.6f, 15, 0, e -> hurts(e, 0.95f, 1.1));
                if (Wits.level(this) > 0) for (int i = -1; i <= 1; i += 2) Blows.crescent(this, getPos().add(dir.multiply(1.4)), bodyYaw + i * 42, 1.6f, 12, 0, e -> hurts(e, 0.8f, 0.8));
            }
            case STAMP -> {
                int n = state() == AGREES ? 3 : 2;
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || state() == BICKERS) return false;
                    if (t % 11 != 0) return true;
                    Blows.quake(this, getPos(), 8, 16, 0, e -> hurts(e, 0.8f, 0.6));
                    dust(w, getPos(), 20);
                    return t / 11 + 1 < n;
                });
            }
            default -> { // нахиляється й летить лобами вперед
                butt = 24;
                course = dir;
                bumped.clear();
                playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.6f, 0.8f);
            }
        }
    }

    private void rams(ServerWorld w) {
        butt--;
        getNavigation().stop();
        setVelocity(course.x * 0.62, getVelocity().y, course.z * 0.62);
        float yaw = Fauna.bearing(course.x, course.z);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
        if (butt % 4 == 0) w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_RAVAGER_STEP, SoundCategory.HOSTILE, 1.5f, 0.6f);
        for (ServerPlayerEntity p : Blows.prey(w, getPos(), 4)) if (!bumped.contains(p) && getBoundingBox().expand(0.5, 0, 0.5).intersects(p.getBoundingBox())) {
            bumped.add(p);
            hurts(p, 1.1f, 1.5);
        }
        if (horizontalCollision && butt < 20) { // гепнувся об стіну: обидві голови дзвенять
            butt = 0;
            selfish = true;
            super.damage(getDamageSources().mobAttack(this), getMaxHealth() * 0.05f);
            selfish = false;
            mind.tires(60);
            rest = 70;
            w.playSound(null, getX(), getY(), getZ(), ModSounds.SLAM, SoundCategory.HOSTILE, 1.4f, 0.6f);
            line(0, 54);
            line(1, 54);
            hushed = 70;
        }
    }

    private void dust(ServerWorld w, Vec3d at, int n) {
        var s = w.getBlockState(BlockPos.ofFloored(at.x, at.y - 0.4, at.z));
        if (!s.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), at.x, at.y + 0.1, at.z, n, 0.9, 0.1, 0.9, 0.2);
    }

    @Override
    protected float took(DamageSource source, float amount) {
        return state() == BICKERS ? amount * 1.35f : amount;
    }

    // ---- Хто що дістане ----

    @Override
    protected void meets(ServerPlayerEntity p) {
        ShadowLogic.say(p, "twain_near");
        Lore.open(p, Lore.Page.TWAIN);
        Lore.say(p, Lore.Line.TWAIN);
    }

    @Override
    protected void falls(ServerPlayerEntity p) {
        Path.done(p, Path.TWAIN);
        ShadowLogic.task(p, "twain", 0.28f);
        ShadowLogic.say(p, "twain_dead");
    }

    @Override
    protected void gives() {
        super.gives();
        dropStack(new ItemStack(APPLE));
        dropStack(new ItemStack(Items.GOLDEN_APPLE));
        dropStack(new ItemStack(Items.LEATHER, 2 + random.nextInt(4)));
        dropStack(new ItemStack(Items.BONE, 2 + random.nextInt(4)));
    }

    @Override
    protected String leaves() {
        return "twain_gone";
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.block.BlockState state) {
        playSound(SoundEvents.ENTITY_RAVAGER_STEP, 0.9f, 0.6f);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return random.nextBoolean() ? SoundEvents.ENTITY_PIGLIN_BRUTE_HURT : SoundEvents.ENTITY_RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_RAVAGER_DEATH;
    }

    /** Гризуться, помирились, образилась ліва, образилась права. */
    @Override
    protected float goal(int i) {
        return i == 0 ? state() == BICKERS ? 1 : 0 : i == 1 ? state() == AGREES ? 1 : 0 : sulk() == i - 1 ? 1 : 0;
    }

    @Override
    protected int hold(int trick) {
        return trick == BUTT ? 24 : trick == STAMP ? 20 : 8;
    }

    // ---- Яблуко розбрату ----

    private static boolean discord(ServerPlayerEntity p, ItemStack s) {
        ServerWorld w = p.getServerWorld();
        HitResult hit = p.raycast(20, 1, false);
        Vec3d end = hit.getPos(), eye = p.getEyePos(), look = p.getRotationVec(1);
        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(20), LivingEntity::isAlive)) { // хто на шляху, біля того й упаде
            Vec3d t = m.getBoundingBox().getCenter().subtract(eye);
            double along = t.dotProduct(look);
            if (along > 1 && along < eye.distanceTo(end) && t.subtract(look.multiply(along)).length() < 1) end = m.getPos();
        }
        Vec3d at = Skills.ground(w, end.add(0, 0.8, 0));
        List<MobEntity> all = new ArrayList<>(w.getEntitiesByClass(MobEntity.class, new net.minecraft.util.math.Box(at, at).expand(8, 4, 8), m -> m.isAlive() && m instanceof net.minecraft.entity.mob.Monster && !Pals.ours(m) && !(m instanceof Brute)));
        if (all.size() < 2) {
            ShadowLogic.say(p, "apple_few");
            return false;
        }
        ItemEntity apple = new ItemEntity(w, p.getX(), p.getEyeY() - 0.2, p.getZ(), new ItemStack(APPLE));
        Vec3d v = at.subtract(apple.getPos());
        apple.setVelocity(v.x / 16, 0.32 + v.y / 16, v.z / 16);
        apple.setPickupDelayInfinite();
        apple.setNeverDespawn();
        w.spawnEntity(apple);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_WITCH_THROW, SoundCategory.PLAYERS, 1, 0.7f);
        ShadowTasks.run(t -> {
            if (t < 14) return true;
            if (t == 14) {
                apple.setVelocity(Vec3d.ZERO);
                apple.setPosition(at.add(0, 0.1, 0));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, at, 7, 1, 16));
                w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 1, 1.5f);
            }
            if (t % 10 == 4) {
                all.removeIf(m -> !m.isAlive() || m.isRemoved());
                for (MobEntity m : all) {
                    MobEntity foe = all.stream().filter(q -> q != m).min(Comparator.comparingDouble(m::squaredDistanceTo)).orElse(null);
                    if (foe == null) continue;
                    m.setTarget(foe);
                    m.getLookControl().lookAt(foe);
                    if (m.squaredDistanceTo(foe) > 5) m.getNavigation().startMovingTo(foe, 1.1);
                    else if (t % 20 == 4) {
                        m.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                        foe.damage(w.getDamageSources().mobAttack(m), 4 + (m.getAttributes().hasAttribute(EntityAttributes.GENERIC_ATTACK_DAMAGE) ? (float) m.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) : 2));
                    }
                }
                w.spawnParticles(ParticleTypes.ANGRY_VILLAGER, at.x, at.y + 1.1, at.z, 3, 0.6, 0.3, 0.6, 0);
            }
            if (t < 214 && all.size() > 1) return true;
            for (MobEntity m : all) m.setTarget(null);
            apple.discard();
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, at.add(0, 0.3, 0), 1, 1, 10));
            return false;
        });
        s.damage(1, p, net.minecraft.entity.EquipmentSlot.MAINHAND);
        Path.done(p, Path.APPLE);
        return true;
    }
}
