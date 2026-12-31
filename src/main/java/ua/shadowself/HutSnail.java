package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.WanderAroundGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Равлик із хатинкою на спині. Повзе у своїх справах, лишає мокрий слід, яким можна ковзати, а в хатинці хтось живе. Постукай. */
public class HutSnail extends PathAwareEntity implements Calm {
    private static final TrackedData<Integer> HIDES = DataTracker.registerData(HutSnail.class, TrackedDataHandlerRegistry.INTEGER), DOOR = DataTracker.registerData(HutSnail.class, TrackedDataHandlerRegistry.INTEGER), HAPPY = DataTracker.registerData(HutSnail.class, TrackedDataHandlerRegistry.INTEGER);
    private static AttachmentType<Long> last, gift;
    /** Скільки тіків слід іще мокрий. */
    private static final int WET = 20 * 30;

    private record Drop(Vec3d at, long when) {
    }

    private final Deque<Drop> trail = new ArrayDeque<>();
    private ServerPlayerEntity guest;
    private boolean fed;
    private int gone;

    public HutSnail(EntityType<? extends HutSnail> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.085)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("snail_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        gift = AttachmentRegistry.create(ShadowSelf.id("snail_gift"), b -> b.persistent(Codec.LONG).copyOnDeath());
    }

    public static HutSnail create(ServerWorld w, Vec3d at, float yaw) {
        HutSnail s = new HutSnail(ModEntities.SNAIL, w);
        s.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        s.setBodyYaw(yaw);
        s.setHeadYaw(yaw);
        w.spawnEntity(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(HIDES, 0);
        b.add(DOOR, 0);
        b.add(HAPPY, 0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(3, new WanderAroundGoal(this, 1, 60));
        goalSelector.add(4, new LookAtEntityGoal(this, PlayerEntity.class, 7));
    }

    public boolean hides() {
        return dataTracker.get(HIDES) > 0;
    }

    public boolean opens() {
        return dataTracker.get(DOOR) > 0;
    }

    public boolean happy() {
        return dataTracker.get(HAPPY) > 0;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 31 || Wonder.off || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (w.getRegistryKey() != World.OVERWORLD || p.getAttachedOrElse(last, -9L) + 2 > day || !w.isSkyVisible(p.getBlockPos().up()) || !Wonder.may(p) || p.getRandom().nextInt(w.isRaining() ? 4 : 11) != 0) return;
        for (int i = 0; i < 20; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = 13 + p.getRandom().nextInt(14);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            BlockPos b = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (!w.getBlockState(b.down()).isIn(net.minecraft.registry.tag.BlockTags.DIRT) || Math.abs(b.getY() - p.getBlockY()) > 10 || Stalker.sees(p, Vec3d.ofBottomCenter(b), 1.2)) continue;
            p.setAttached(last, day);
            create(w, Vec3d.ofBottomCenter(b), p.getRandom().nextInt(360));
            return;
        }
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        for (TrackedData<Integer> c : List.of(HIDES, DOOR, HAPPY)) if (dataTracker.get(c) > 0) dataTracker.set(c, dataTracker.get(c) - 1);
        if (hides() || opens()) getNavigation().stop();
        if (dataTracker.get(DOOR) == 26 && guest != null) give(w);
        if (age % 40 == 0) heal(1);
        if (age % 10 == 0 && !opens() && !w.getEntitiesByClass(MobEntity.class, getBoundingBox().expand(5, 3, 5), m -> m instanceof net.minecraft.entity.mob.Monster && !(m instanceof Calm) && m.isAlive()).isEmpty()) dataTracker.set(HIDES, Math.max(40, dataTracker.get(HIDES))); // чужі поруч: двері на замок
        PlayerEntity near = w.getClosestPlayer(this, 56);
        gone = near == null ? gone + 1 : 0;
        if (gone > 20 * 90 || age > 20 * 60 * 20 && (near == null || near.squaredDistanceTo(this) > 32 * 32)) {
            discard();
            return;
        }
        // Мокрий слід
        long now = w.getTime();
        while (!trail.isEmpty() && now - trail.peekFirst().when > WET) trail.pollFirst();
        if (isOnGround() && (trail.isEmpty() || trail.peekLast().at.squaredDistanceTo(getPos()) > 0.62)) {
            trail.addLast(new Drop(getPos(), now));
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 0.62f, 0, WET));
        }
        if (age % 3 == 0) for (ServerPlayerEntity p : w.getPlayers()) {
            if (!p.isOnGround() || p.isSneaking() || p.squaredDistanceTo(this) > 40 * 40) continue;
            for (Drop d : trail) if (d.at.squaredDistanceTo(p.getPos()) < 0.85) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 14, 3, false, false));
                break;
            }
        }
    }

    private static boolean food(ItemStack s) {
        return s.isOf(Items.BROWN_MUSHROOM) || s.isOf(Items.RED_MUSHROOM) || s.isIn(ItemTags.LEAVES) || s.isOf(Items.SWEET_BERRIES) || s.isOf(Items.LILY_PAD) || s.isOf(Items.MOSS_BLOCK);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        ItemStack s = p.getStackInHand(hand);
        if (food(s) && !fed && !hides()) {
            s.decrementUnlessCreative(1, p);
            fed = true;
            dataTracker.set(HAPPY, 70);
            playSound(SoundEvents.ENTITY_PANDA_EAT, 0.8f, 1.5f);
            ShadowLogic.say(p, "snail_fed");
            return ActionResult.SUCCESS;
        }
        if (opens() || guest != null && dataTracker.get(DOOR) > 0) return ActionResult.CONSUME;
        // Стук-стук
        playSound(SoundEvents.BLOCK_WOOD_HIT, 1, 1.2f);
        ShadowTasks.run(t -> {
            if (t == 4) playSound(SoundEvents.BLOCK_WOOD_HIT, 1, 1.3f);
            return t < 5;
        });
        long day = p.getServer().getOverworld().getTimeOfDay() / 24000;
        if (hides()) {
            ShadowLogic.say(p, "snail_scared");
            return ActionResult.SUCCESS;
        }
        if (p.getAttachedOrElse(gift, -1L) >= day) {
            ShadowLogic.say(p, "snail_later");
            return ActionResult.SUCCESS;
        }
        p.setAttached(gift, day);
        guest = p;
        dataTracker.set(DOOR, 60);
        ShadowTasks.run(t -> {
            if (t == 8) playSound(SoundEvents.BLOCK_WOODEN_DOOR_OPEN, 0.8f, 1.7f);
            if (t == 54) playSound(SoundEvents.BLOCK_WOODEN_DOOR_CLOSE, 0.8f, 1.7f);
            return t < 55;
        });
        return ActionResult.SUCCESS;
    }

    /** З дверей простягають щось маленьке. */
    private void give(ServerWorld w) {
        ServerPlayerEntity p = guest;
        guest = null;
        Item[] all = {ModItems.ESSENCE, ModItems.ESSENCE, Curios.STAR_COOKIE, Curios.HONEY_APPLE, Curios.FOG_CANDY, Curios.UZVAR, HouseCandle.ITEM, Curios.SCRAP, Curios.JAR_ITEM, FalseLight.ITEM, ModItems.PAGE};
        Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(0.75)).add(0, 0.6, 0);
        for (int i = 0; i < (fed ? 2 : 1); i++) {
            Item what = all[random.nextInt(all.length)];
            ItemEntity e = new ItemEntity(w, at.x, at.y, at.z, new ItemStack(what, what == ModItems.ESSENCE ? 2 + random.nextInt(3) : 1));
            Vec3d to = p.getPos().subtract(at).multiply(0.09);
            e.setVelocity(to.x, 0.2, to.z);
            w.spawnEntity(e);
        }
        fed = false;
        playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.6f, 0.7f);
        ShadowLogic.task(p, "snail", 0.05f);
        Path.done(p, Path.SNAIL);
        Lore.open(p, Lore.Page.SNAIL);
        Lore.say(p, Lore.Line.SNAIL);
    }

    /** Ображати нікого не вийде: щойно торкнешся, лишається сама хата. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (!hides()) {
            playSound(SoundEvents.ENTITY_SHULKER_CLOSE, 1, 1.4f);
            if (source.getAttacker() instanceof ServerPlayerEntity p) ShadowLogic.say(p, "snail_scared");
        }
        dataTracker.set(HIDES, 160);
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.BLOCK_HONEY_BLOCK_SLIDE, 0.12f, 1.3f);
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    // ---- Вигляд ----

    private float in, lastIn, door, lastDoor, joy, lastJoy;

    public float in(float delta) {
        return MathHelper.lerp(delta, lastIn, in);
    }

    public float door(float delta) {
        return MathHelper.lerp(delta, lastDoor, door);
    }

    public float joy(float delta) {
        return MathHelper.lerp(delta, lastJoy, joy);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        lastIn = in;
        lastDoor = door;
        lastJoy = joy;
        in = MathHelper.clamp(in + (hides() ? 0.22f : -0.035f), 0, 1);
        door += ((opens() && dataTracker.get(DOOR) < 52 && dataTracker.get(DOOR) > 6 ? 1 : 0) - door) * 0.2f;
        joy += ((happy() ? 1 : 0) - joy) * 0.12f;
        if (age % 11 == 0 && in < 0.5f) {
            Vec3d f = Vec3d.fromPolar(0, bodyYaw), l = f.rotateY(MathHelper.HALF_PI);
            Vec3d at = getPos().add(l.multiply(0.22)).add(f.multiply(-0.28)).add(0, 1.4, 0);
            getWorld().addParticle(ModParticles.WISP, at.x, at.y, at.z, 0, 0.03, 0);
        }
    }
}
