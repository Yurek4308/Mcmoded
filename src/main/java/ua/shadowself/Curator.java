package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ProfileComponent;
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
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Колекціонер. За спиною в нього полиця з головами, і одне місце порожнє, з твоїм іменем. Голови він міняє просто в бою, і кожна вміє своє.
 * Поки міняє, беззахисний: вибий голову з рук, і цього він уже не вміє. А переможе, то твоя голова стане на полицю, доки не забереш.
 */
public class Curator extends Brute {
    /** Яка голова, такий і удар: стріли віялом; іржавий меч; руки з-під землі; шипуча голова; біг з іклами; подих; твій власний ривок; а без голови ножиці. */
    public static final int BONE = 0, ASH = 1, ROT = 2, FUSE = 3, TUSK = 4, BREATH = 5, MINE = 6, SNIP = 7;
    /** Б'ється; міняє голову; голів більше нема. */
    public static final int FIGHTS = 0, SWAPS = 1, BARE = 2;
    public static final Item[] HEADS = {Items.SKELETON_SKULL, Items.WITHER_SKELETON_SKULL, Items.ZOMBIE_HEAD, Items.CREEPER_HEAD, Items.PIGLIN_HEAD, Items.DRAGON_HEAD, Items.PLAYER_HEAD};
    private static final int[] WARN = {20, 18, 18, 20, 17, 20, 15, 14};
    private static final int SWAP = 46;
    private static final TrackedData<Integer> WORN = DataTracker.registerData(Curator.class, TrackedDataHandlerRegistry.INTEGER), SHELF = DataTracker.registerData(Curator.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<ItemStack> TROPHY = DataTracker.registerData(Curator.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static AttachmentType<Long> last;
    /** Твоя голова стоїть у нього на полиці. */
    private static AttachmentType<Boolean> taken;

    /** Лупа: позначений моб лишає по собі вдвічі більше, ще й голову, якщо така буває. */
    public static final Item LENS = Curios.item("collector_lens", new Item.Settings().maxDamage(40).rarity(Rarity.EPIC), 30, Curator::marks);

    private int worn, wearing, charge, breath, next;
    private float hurt, breathYaw;
    private Vec3d course = Vec3d.ZERO;
    private final List<LivingEntity> bumped = new ArrayList<>();

    public Curator(EntityType<? extends Curator> type, World world) {
        super(type, world, "curator", BossBar.Color.PURPLE, 2);
        experiencePoints = 55;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 100).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 20);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("curator_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
        taken = AttachmentRegistry.create(ShadowSelf.id("curator_head"), a -> a.persistent(Codec.BOOL).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (e instanceof ServerPlayerEntity p && source.getAttacker() instanceof Curator c) c.takes(p);
            else if (e.getCommandTags().contains("shadowself_marked") && e.getWorld() instanceof ServerWorld w) twice(w, e, source);
        });
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 63 || !time(p, d, 10, 12800, 21000, p.getAttachedOrElse(taken, false) ? 3 : 7, last, 30)) return;
        Vec3d at = spot(p, 26, 12, (w, b) -> w.isAir(b.up(2)));
        if (at == null) return;
        p.setAttached(last, p.getServerWorld().getServer().getOverworld().getTimeOfDay() / 24000);
        create(p.getServerWorld(), at, d.level, p);
    }

    public static Curator create(ServerWorld w, Vec3d at, int level, ServerPlayerEntity whose) {
        Curator c = new Curator(ModEntities.CURATOR, w);
        List<Integer> all = new ArrayList<>(List.of(BONE, ASH, ROT, FUSE, TUSK, BREATH));
        int shelf = 0;
        for (int i = 0; i < 4; i++) shelf |= 1 << all.remove(w.random.nextInt(all.size()));
        if (whose != null && whose.getAttachedOrElse(taken, false)) {
            shelf |= 1 << MINE;
            ItemStack s = new ItemStack(Items.PLAYER_HEAD);
            s.set(DataComponentTypes.PROFILE, new ProfileComponent(whose.getGameProfile()));
            c.dataTracker.set(TROPHY, s);
            c.owner = whose.getUuid();
        }
        c.dataTracker.set(SHELF, shelf);
        place(c, w, at, 58 + level * 2.5, 5.2 + level * 0.13, w.random.nextInt(360));
        c.wears(c.pick());
        return c;
    }

    private UUID owner;

    public static boolean has(ServerPlayerEntity p) {
        return p.getAttachedOrElse(taken, false);
    }

    /** Для перевірки. */
    public static void has(ServerPlayerEntity p, boolean v) {
        p.setAttached(taken, v);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(WORN, -1);
        b.add(SHELF, 0);
        b.add(TROPHY, ItemStack.EMPTY);
    }

    /** Котра голова зараз на ньому; -1 - жодної. */
    public int worn() {
        return dataTracker.get(WORN);
    }

    /** Котрі ще є: по біту на голову, разом із тією, що на ньому. */
    public int shelf() {
        return dataTracker.get(SHELF);
    }

    public ItemStack head(int i) {
        return i == MINE && !dataTracker.get(TROPHY).isEmpty() ? dataTracker.get(TROPHY) : new ItemStack(HEADS[i]);
    }

    public void shelf(int bits, int worn) {
        dataTracker.set(SHELF, bits);
        wears(worn);
    }

    @Override
    public String plot() {
        return super.plot() + " worn " + worn() + " shelf " + Integer.toBinaryString(shelf()) + " wearing " + wearing;
    }

    private int pick() {
        List<Integer> can = new ArrayList<>();
        for (int i = 0; i < HEADS.length; i++) if ((shelf() >> i & 1) != 0 && i != worn()) can.add(i);
        return can.isEmpty() ? shelf() == 0 ? -1 : worn() : can.get(random.nextInt(can.size()));
    }

    private void wears(int i) {
        dataTracker.set(WORN, i);
        wearing = 0;
    }

    // ---- Міняє голови ----

    @Override
    protected boolean busy(ServerWorld w, List<ServerPlayerEntity> all) {
        if (charge > 0) {
            runs(w);
            return true;
        }
        if (breath > 0) {
            breathes(w);
            return true;
        }
        if (state() == SWAPS) {
            swaps(w, all);
            return true;
        }
        if (state() == BARE || worn() < 0) return false;
        if (++wearing > 230 && windup() == 0 && Integer.bitCount(shelf()) > 0) {
            breaks();
            hurt = 0;
            next = pick();
            state(SWAPS);
            getNavigation().stop();
            w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_BARREL_OPEN, SoundCategory.HOSTILE, 1.5f, 0.7f);
            for (ServerPlayerEntity p : all) if (fought.contains(p.getUuid())) ShadowLogic.say(p, "curator_swaps");
            return true;
        }
        return false;
    }

    private void swaps(ServerWorld w, List<ServerPlayerEntity> all) {
        getNavigation().stop();
        if (prey != null) face(prey.getPos(), 6);
        if (hurt > getMaxHealth() * 0.075f) { // вибили з рук
            int lost = worn();
            ItemStack s = lost == MINE ? dataTracker.get(TROPHY).copy() : new ItemStack(HEADS[lost]);
            Vec3d at = getPos().add(ahead().multiply(0.8)).add(0, 1.8, 0);
            ItemEntity i = new ItemEntity(w, at.x, at.y, at.z, s, ahead().x * 0.2, 0.3, ahead().z * 0.2);
            i.setPickupDelay(10);
            w.spawnEntity(i);
            dataTracker.set(SHELF, shelf() & ~(1 << lost));
            if (lost == MINE && owner != null && w.getPlayerByUuid(owner) instanceof ServerPlayerEntity p) {
                p.setAttached(taken, false);
                Path.done(p, Path.CURATOR_MINE);
                ShadowLogic.say(p, "curator_mine");
            }
            w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_SKELETON_HURT, SoundCategory.HOSTILE, 1.5f, 0.6f);
            boolean bare = shelf() == 0;
            wears(-1);
            for (ServerPlayerEntity p : all) if (fought.contains(p.getUuid())) {
                if (lost != MINE) ShadowLogic.say(p, bare ? "curator_bare" : "curator_lost");
                Path.done(p, Path.CURATOR_HEAD);
            }
            mind.tires(50);
            rest = 50;
            state(bare ? BARE : FIGHTS);
            if (!bare) {
                wears(pick());
                wearing = 40;
            }
            return;
        }
        if (inState < SWAP) return;
        wears(next < 0 ? worn() : next);
        state(FIGHTS);
        rest = 6;
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ITEM_FRAME_ADD_ITEM, SoundCategory.HOSTILE, 1.5f, 0.6f);
    }

    /** Для перевірки: міняй зараз. */
    public void swap() {
        wearing = 999;
    }

    private void takes(ServerPlayerEntity p) {
        if (has(p)) return;
        p.setAttached(taken, true);
        ItemStack s = new ItemStack(Items.PLAYER_HEAD);
        s.set(DataComponentTypes.PROFILE, new ProfileComponent(p.getGameProfile()));
        dataTracker.set(TROPHY, s);
        dataTracker.set(SHELF, shelf() | 1 << MINE);
        owner = p.getUuid();
        ShadowLogic.say(p, "curator_took");
    }

    // ---- Удари ----

    @Override
    protected int[] warn() {
        return WARN;
    }

    @Override
    protected void can(ServerWorld w, List<Integer> can, double far) {
        int h = worn();
        if (h < 0) {
            if (far < 6) can.add(SNIP);
            return;
        }
        boolean close = h == ASH || h == BREATH || h == MINE;
        if (!close || far < (h == MINE ? 8 : 6)) can.add(h);
        if (far < 3.4) can.add(SNIP);
    }

    @Override
    protected void start(int t) {
        super.start(t);
        playSound(t == SNIP ? SoundEvents.ENTITY_SHEEP_SHEAR : t == ROT ? SoundEvents.ENTITY_ZOMBIE_AMBIENT : t == BONE || t == ASH ? SoundEvents.ENTITY_SKELETON_AMBIENT : t == FUSE ? SoundEvents.ENTITY_CREEPER_PRIMED : t == TUSK ? SoundEvents.ENTITY_PIGLIN_ANGRY : t == BREATH ? SoundEvents.ENTITY_ENDER_DRAGON_GROWL : SoundEvents.ENTITY_PLAYER_BREATH, t == BREATH ? 0.6f : 1.5f, 0.6f);
    }

    @Override
    protected void after() {
        super.after();
        if (state() == BARE) rest = Math.round(rest * 0.45f); // голів нема, лишилася злість
    }

    @Override
    protected void strike(ServerWorld w, int trick, double far) {
        Vec3d dir = ahead(), eye = getPos().add(0, 2.2, 0);
        switch (trick) {
            case BONE -> {
                int n = 5 + 2 * Wits.level(this);
                Vec3d to = mind.aim(prey, 8).add(0, 1, 0).subtract(eye);
                double base = Math.toRadians(Fauna.bearing(to.x, to.z));
                for (int i = 0; i < n; i++) {
                    double a = base + (i - (n - 1) / 2.0) * 0.16;
                    ArrowEntity e = new ArrowEntity(w, this, new ItemStack(Items.ARROW), null);
                    e.setPosition(eye.add(dir.multiply(0.6)));
                    e.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
                    e.setDamage(power() * 0.28);
                    e.setVelocity(-Math.sin(a), to.y / Math.max(1, to.horizontalLength()) + 0.06, Math.cos(a), 1.7f, 0.4f);
                    w.spawnEntity(e);
                }
                playSound(SoundEvents.ENTITY_SKELETON_SHOOT, 1.4f, 0.7f);
            }
            case ASH -> {
                w.playSound(null, getX(), getY(), getZ(), ModSounds.WHOOSH, SoundCategory.HOSTILE, 1.3f, 0.6f);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 6)) {
                    Vec3d t = p.getPos().subtract(getPos());
                    if (t.horizontalLength() > 4.8 || Math.abs(t.y) > 3 || t.multiply(1, 0, 1).normalize().dotProduct(dir) < 0.1) continue;
                    if (hurts(p, 1.05f, 0.9)) p.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 70, 1));
                }
                Blows.crescent(this, getPos().add(dir.multiply(1.5)), bodyYaw, 1.8f, 13, 0, e -> hurts(e, 0.7f, 0.5));
            }
            case ROT -> Blows.heels(this, prey, 4 + Wits.level(this), 10, 1.5f, 0, e -> {
                if (hurts(e, 0.65f, 0)) e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 3, false, false));
            });
            case FUSE -> {
                int n = 1 + Wits.level(this);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || prey == null) return false;
                    if (t % 10 != 0) return true;
                    Vec3d at = Skills.ground(w, mind.aim(prey, 20).add(0, 0.6, 0));
                    Blows.lump(this, at, 2.5f, 3, e -> hurts(e, 1.15f, 1.2));
                    ShadowTasks.run(k -> {
                        if (k < 20) return true;
                        w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.HOSTILE, 1, 1.2f);
                        w.spawnParticles(net.minecraft.particle.ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 3, 0.5, 0.3, 0.5, 0);
                        return false;
                    });
                    return t / 10 + 1 < n;
                });
            }
            case TUSK -> {
                charge = 26;
                course = mind.aim(prey, 10).subtract(getPos()).multiply(1, 0, 1).normalize();
                bumped.clear();
            }
            case BREATH -> {
                breath = 30;
                breathYaw = bodyYaw;
            }
            case MINE -> { // твій власний ривок, тільки проти тебе
                int n = 2 + Wits.level(this) / 2;
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || prey == null) return false;
                    if (t % 13 != 0) return true;
                    Vec3d in = mind.aim(prey, 5).subtract(getPos()).multiply(1, 0, 1);
                    double go = Math.min(7, in.length() + 1.4);
                    Vec3d from = getPos(), to = Skills.ground(w, from.add(in.normalize().multiply(go)).add(0, 1, 0));
                    face(prey.getPos(), 180);
                    ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.4f, 0, 12));
                    playSound(ModSounds.WHOOSH, 1.2f, 1.2f);
                    for (ServerPlayerEntity p : Blows.prey(w, from, go + 3)) {
                        Vec3d q = p.getPos().subtract(from).multiply(1, 0, 1);
                        double along = q.dotProduct(in.normalize());
                        if (along > -0.5 && along < go + 1 && q.subtract(in.normalize().multiply(along)).length() < 1.3 && Math.abs(p.getY() - getY()) < 2.5) hurts(p, 0.85f, 0.5);
                    }
                    if (w.isSpaceEmpty(this, getBoundingBox().offset(to.subtract(from)))) requestTeleport(to.x, to.y, to.z);
                    return t / 13 + 1 < n;
                });
            }
            default -> {
                playSound(SoundEvents.ENTITY_SHEEP_SHEAR, 1.8f, 0.5f);
                setVelocity(dir.x * 0.7, 0.1, dir.z * 0.7);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 5)) {
                    Vec3d t = p.getPos().subtract(getPos());
                    if (t.horizontalLength() > 4.3 || Math.abs(t.y) > 2.6 || t.horizontalLength() > 0.8 && t.multiply(1, 0, 1).normalize().dotProduct(dir) < 0.6) continue;
                    if (!hurts(p, 1.1f, 0.3)) continue;
                    ShadowTasks.run(k -> { // поріз ще трохи болить
                        if (!p.isAlive() || p.isDisconnected()) return false;
                        if (k % 16 == 15) p.damage(getDamageSources().magic(), 1);
                        return k < 48;
                    });
                }
            }
        }
    }

    private void runs(ServerWorld w) {
        charge--;
        getNavigation().stop();
        setVelocity(course.x * 0.6, getVelocity().y, course.z * 0.6);
        float yaw = Fauna.bearing(course.x, course.z);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
        for (ServerPlayerEntity p : Blows.prey(w, getPos(), 4)) if (!bumped.contains(p) && getBoundingBox().expand(0.5, 0, 0.5).intersects(p.getBoundingBox())) {
            bumped.add(p);
            hurts(p, 1, 1.4);
        }
        if (horizontalCollision) charge = 0;
        if (charge == 0) rest = Wits.rest(this, 40);
    }

    private void breathes(ServerWorld w) {
        getNavigation().stop();
        breath--;
        if (prey != null) breathYaw = MathHelper.stepUnwrappedAngleTowards(breathYaw, Fauna.bearing(prey.getX() - getX(), prey.getZ() - getZ()), 1.8f);
        setYaw(breathYaw);
        bodyYaw = headYaw = breathYaw;
        Vec3d dir = ahead(), from = getPos().add(0, 2.3, 0).add(dir.multiply(0.8));
        for (int i = 0; i < 6; i++) {
            Vec3d v = Vec3d.fromPolar(6 + (random.nextFloat() - 0.5f) * 16, breathYaw + (random.nextFloat() - 0.5f) * 36);
            w.spawnParticles(i % 2 == 0 ? ModParticles.WISP : ModParticles.SPARK, from.x, from.y, from.z, 0, v.x, v.y, v.z, 0.5 + random.nextDouble() * 0.14);
        }
        if (breath % 4 == 0) for (ServerPlayerEntity p : Blows.prey(w, getPos(), 8)) {
            Vec3d t = p.getPos().subtract(getPos());
            if (t.horizontalLength() > 7 || Math.abs(t.y) > 3 || t.horizontalLength() > 1 && t.multiply(1, 0, 1).normalize().dotProduct(dir) < 0.9) continue;
            p.damage(getDamageSources().indirectMagic(this, this), power() * 0.35f);
        }
        if (breath == 0) rest = Wits.rest(this, 40);
    }

    @Override
    protected float took(DamageSource source, float amount) {
        if (state() == SWAPS) hurt += amount;
        return state() == SWAPS ? amount * 1.3f : amount;
    }

    // ---- Хто що дістане ----

    @Override
    protected void meets(ServerPlayerEntity p) {
        ShadowLogic.say(p, has(p) ? "curator_again" : "curator_near");
        Lore.open(p, Lore.Page.CURATOR);
        Lore.say(p, Lore.Line.CURATOR);
    }

    @Override
    protected void falls(ServerPlayerEntity p) {
        Path.done(p, Path.CURATOR);
        ShadowLogic.task(p, "curator", 0.28f);
        ShadowLogic.say(p, "curator_dead");
        if (has(p)) {
            p.setAttached(taken, false);
            Path.done(p, Path.CURATOR_MINE);
        }
    }

    @Override
    protected void gives() {
        super.gives();
        dropStack(new ItemStack(LENS));
        for (int i = 0; i < HEADS.length; i++) if ((shelf() >> i & 1) != 0 && (i == MINE || random.nextInt(3) == 0 && i != BREATH)) dropStack(head(i).copy());
        dropStack(new ItemStack(Items.BOOK, 1 + random.nextInt(3)));
        dropStack(new ItemStack(Items.GLASS_BOTTLE, 1 + random.nextInt(3)));
    }

    @Override
    protected String leaves() {
        return "curator_gone";
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_ILLUSIONER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_ILLUSIONER_DEATH;
    }

    /** Міняє голову; без жодної. */
    @Override
    protected float goal(int i) {
        return i == 0 ? state() == SWAPS ? 1 : 0 : worn() < 0 ? 1 : 0;
    }

    @Override
    protected int hold(int trick) {
        return trick == TUSK ? 26 : trick == BREATH ? 30 : trick == ROT ? 20 : 8;
    }

    // ---- Лупа ----

    private static boolean marks(ServerPlayerEntity p, ItemStack s) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1);
        MobEntity best = null;
        double near = 9;
        for (MobEntity m : p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(24), m -> m.isAlive() && !(m instanceof Brute) && !Pals.ours(m) && p.canSee(m))) {
            Vec3d t = m.getBoundingBox().getCenter().subtract(eye);
            double along = t.dotProduct(look), off = t.subtract(look.multiply(along)).length();
            if (along < 0.5 || along > 22 || off > 0.6 + m.getWidth() * 0.5 || off > near) continue;
            near = off;
            best = m;
        }
        if (best == null) {
            ShadowLogic.say(p, "lens_nobody");
            return false;
        }
        if (!best.addCommandTag("shadowself_marked")) {
            ShadowLogic.say(p, "lens_already");
            return false;
        }
        best.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 30, 0, false, false));
        s.damage(1, p, net.minecraft.entity.EquipmentSlot.MAINHAND);
        ShadowLogic.say(p, "lens_marked", best.getName(), Math.round(best.getHealth()), Math.round(best.getMaxHealth()));
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_SPYGLASS_USE, SoundCategory.PLAYERS, 1, 0.8f);
        Path.done(p, Path.LENS);
        return true;
    }

    private static void twice(ServerWorld w, LivingEntity e, DamageSource source) {
        PlayerEntity by = source.getAttacker() instanceof PlayerEntity p ? p : null;
        LootTable table = w.getServer().getReloadableRegistries().getLootTable(e.getLootTable());
        LootContextParameterSet.Builder b = new LootContextParameterSet.Builder(w).add(LootContextParameters.THIS_ENTITY, e).add(LootContextParameters.ORIGIN, e.getPos()).add(LootContextParameters.DAMAGE_SOURCE, source).addOptional(LootContextParameters.ATTACKING_ENTITY, source.getAttacker()).addOptional(LootContextParameters.DIRECT_ATTACKING_ENTITY, source.getSource());
        if (by != null) b = b.add(LootContextParameters.LAST_DAMAGE_PLAYER, by).luck(by.getLuck() + 1);
        table.generateLoot(b.build(LootContextTypes.ENTITY), e.getLootTableSeed(), e::dropStack);
        Item head = e.getType() == EntityType.SKELETON ? Items.SKELETON_SKULL : e.getType() == EntityType.WITHER_SKELETON ? Items.WITHER_SKELETON_SKULL : e.getType() == EntityType.ZOMBIE ? Items.ZOMBIE_HEAD : e.getType() == EntityType.CREEPER ? Items.CREEPER_HEAD : e.getType() == EntityType.PIGLIN ? Items.PIGLIN_HEAD : null;
        if (head != null) e.dropStack(new ItemStack(head));
        w.spawnParticles(ModParticles.SPARK, e.getX(), e.getBodyY(0.5), e.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        return ActionResult.PASS;
    }
}
