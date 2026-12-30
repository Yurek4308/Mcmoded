package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * Гість з іншого світу: твоя ж тінь зі старого збереження, у тодішній броні й зі звичками звідти. Приходить увечері, до ранку робить те,
 * до чого звикла там, сидить біля вогню, розповідає про той світ, а на світанку махає рукою й тане.
 */
public class Guest extends PathAwareEntity implements Calm {
    private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(Guest.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<Boolean> SITS = DataTracker.registerData(Guest.class, TrackedDataHandlerRegistry.BOOLEAN), GOING = DataTracker.registerData(Guest.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> WAVES = DataTracker.registerData(Guest.class, TrackedDataHandlerRegistry.INTEGER);

    Visits.Postcard from;
    private BlockPos job, fire;
    private int greeted, work, rest = 60, done, talk, bows, leaving, wave;
    private boolean gave;
    /** Для екрана. */
    public float shown, lastShown;

    public Guest(EntityType<? extends Guest> type, World world) {
        super(type, world);
        setPersistent();
        setInvulnerable(true);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 40).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.05);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(OWNER, Optional.empty());
        b.add(SITS, false);
        b.add(GOING, false);
        b.add(WAVES, 0);
    }

    static Guest arrive(ServerPlayerEntity p, Visits.Postcard c, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        Guest g = new Guest(ModEntities.GUEST, w);
        g.from = c;
        g.dataTracker.set(OWNER, Optional.of(p.getUuid()));
        c.dress(g);
        g.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        w.spawnEntity(g);
        ShadowLogic.puddle(g, 1.4f, 36);
        return g;
    }

    public UUID ownerId() {
        return dataTracker.get(OWNER).orElse(null);
    }

    public boolean sits() {
        return dataTracker.get(SITS);
    }

    public boolean going() {
        return dataTracker.get(GOING);
    }

    /** Коли востаннє махав: рахується від цього віку. */
    public int waved() {
        return dataTracker.get(WAVES);
    }

    private void sit(boolean yes) {
        if (sits() != yes) dataTracker.set(SITS, yes);
    }

    private void wave() {
        dataTracker.set(WAVES, dataTracker.get(WAVES) + 1);
        wave = 34;
    }

    private void say(ServerPlayerEntity p, String key, Object... args) {
        if (p.squaredDistanceTo(this) < 24 * 24) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new Net.Reply(Text.translatable("guest.shadowself." + key, args), 0));
    }

    public Visits.Habit habit() {
        return from == null ? Visits.Habit.WANDERER : from.habit();
    }

    public String home() {
        return from == null ? "" : from.name();
    }

    @Override
    public void tick() {
        super.tick();
        tickHandSwing();
        if (getWorld().isClient) {
            lastShown = shown;
            shown = MathHelper.clamp(shown + (going() ? -0.05f : 0.05f), 0, 1);
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        ServerPlayerEntity p = ownerId() == null ? null : w.getServer().getPlayerManager().getPlayer(ownerId());
        if (p == null || from == null || p.getWorld() != w || squaredDistanceTo(p) > 100 * 100) {
            discard();
            return;
        }
        if (leaving > 0) {
            if (--leaving == 24) {
                dataTracker.set(GOING, true);
                ShadowLogic.puddle(this, 1.3f, 30);
                ShadowLogic.sound(this, ModSounds.FLOW_OUT, 0.8f);
            }
            if (leaving == 0) discard();
            return;
        }
        if (wave > 0) wave--;
        double far = distanceTo(p);
        // Доки поруч, повторює дрібниці: присів господар - присяде й він
        setSneaking(p.isSneaking() && far < 7 && !sits());
        if (greeted == 0) {
            getNavigation().startMovingTo(p, far > 14 ? 1.15 : 0.95);
            if (age % 40 == 0 && getNavigation().isIdle() && far > 6) follow(w, p);
            if (far < 5.5) {
                greeted = 1;
                getNavigation().stop();
                wave();
                say(p, "hello", from.name(), from.days());
                Path.done(p, Path.GUEST);
                ShadowLogic.task(p, "guest", 0.05f);
                Lore.open(p, Lore.Page.GUEST);
                Lore.say(p, Lore.Line.GUEST);
            }
            getLookControl().lookAt(p);
            return;
        }
        long time = w.getTimeOfDay() % 24000;
        if (greeted < 100) {
            greeted++;
            getLookControl().lookAt(p);
            if (greeted == 100) say(p, "habit." + habit().id());
            return;
        }
        if (time > 23200 || time < 9000 || age > 14000) { // світає
            say(p, "bye");
            wave();
            Lore.say(p, Lore.Line.GUEST_BYE);
            sit(false);
            getNavigation().stop();
            leaving = 70;
            return;
        }
        if (far > 30) {
            sit(false);
            follow(w, p);
            return;
        }
        if (far < 9 && getNavigation().isIdle() && work <= 0) getLookControl().lookAt(p, 12, 30);
        if (work > 0) {
            work(w, p);
            return;
        }
        if (--rest > 0) {
            relax(w, p, far);
            return;
        }
        if (habit() == Visits.Habit.FIGHTER) {
            fight(w, p);
            return;
        }
        if (done >= habit().most) {
            rest = 400;
            return;
        }
        job = seek(w, p);
        if (job == null) {
            rest = 260;
            return;
        }
        sit(false);
        work = 260;
        getNavigation().startMovingTo(job.getX() + 0.5, job.getY() + 1, job.getZ() + 0.5, 0.9);
    }

    /** Загубився дорогою: виринає ближче, наче крок крізь тінь. */
    private void follow(ServerWorld w, ServerPlayerEntity p) {
        for (int i = 0; i < 12; i++) {
            double a = random.nextFloat() * MathHelper.TAU, r = 8 + random.nextInt(4);
            BlockPos at = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, BlockPos.ofFloored(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r));
            if (Math.abs(at.getY() - p.getY()) > 8 || !w.getFluidState(at.down()).isEmpty()) continue;
            ShadowLogic.puddle(this, 1, 20);
            refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, getYaw(), 0);
            ShadowLogic.puddle(this, 1, 20);
            return;
        }
    }

    /** Між справами сидить біля багаття, а як його немає, то неподалік від господаря. */
    private void relax(ServerWorld w, ServerPlayerEntity p, double far) {
        if (age % (fire == null ? 15 : 60) == 0) {
            fire = null;
            for (BlockPos b : BlockPos.iterateOutwards(p.getBlockPos(), 9, 4, 9)) if (w.getBlockState(b).getBlock() instanceof CampfireBlock) {
                fire = b.toImmutable();
                break;
            }
        }
        Vec3d to = fire != null ? Vec3d.ofBottomCenter(fire) : p.getPos();
        double off = Math.hypot(getX() - to.x, getZ() - to.z), near = fire != null ? 2.6 : 5;
        if (off > near + 1.5) {
            sit(false);
            if (age % 12 == 0) getNavigation().startMovingTo(to.x, to.y, to.z, 0.85);
        } else if (off < 1.5) {
            sit(false);
            Vec3d away = getPos().subtract(to).multiply(1, 0, 1).normalize().multiply(2.4);
            if (age % 12 == 0) getNavigation().startMovingTo(to.x + away.x, to.y, to.z + away.z, 0.85);
        } else if (wave <= 0) {
            getNavigation().stop();
            sit(true);
            if (fire != null) getLookControl().lookAt(to.x, to.y + 0.6, to.z);
        }
    }

    private BlockPos find(ServerWorld w, BlockPos from, int r, int up, BiPredicate<BlockState, BlockPos> good) {
        BlockPos best = null;
        int seen = 0;
        for (BlockPos b : BlockPos.iterateOutwards(from, r, up, r)) if (good.test(w.getBlockState(b), b) && random.nextInt(++seen) == 0) {
            best = b.toImmutable();
            if (seen > 14) break;
        }
        return best;
    }

    private BlockPos seek(ServerWorld w, ServerPlayerEntity p) {
        BlockPos at = p.getBlockPos();
        return switch (habit()) {
            case MINER -> {
                BlockPos ore = find(w, getBlockPos(), 9, 4, (s, b) -> (s.isIn(BlockTags.COAL_ORES) || s.isIn(BlockTags.IRON_ORES) || s.isIn(BlockTags.COPPER_ORES) || s.isIn(BlockTags.GOLD_ORES)) && open(w, b));
                yield ore != null ? ore : find(w, getBlockPos(), 9, 4, (s, b) -> s.isIn(BlockTags.BASE_STONE_OVERWORLD) && open(w, b));
            }
            case FARMER -> find(w, at, 12, 4, (s, b) -> s.getBlock() instanceof CropBlock c && !c.isMature(s));
            case FISHER -> find(w, at, 14, 5, (s, b) -> s.getFluidState().isIn(FluidTags.WATER) && s.getFluidState().isStill() && w.getBlockState(b.up()).isAir());
            case BUILDER -> find(w, at, 10, 3, (s, b) -> s.isAir() && w.getLightLevel(LightType.BLOCK, b) < 5 && w.isSkyVisible(b) && w.getBlockState(b.down()).isSideSolidFullSquare(w, b.down(), net.minecraft.util.math.Direction.UP) && (w.getBlockState(b.down()).isIn(BlockTags.DIRT) || w.getBlockState(b.down()).isIn(BlockTags.BASE_STONE_OVERWORLD)));
            default -> at;
        };
    }

    private static boolean open(ServerWorld w, BlockPos b) {
        for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values()) if (w.getBlockState(b.offset(d)).isAir()) return true;
        return false;
    }

    private void work(ServerWorld w, ServerPlayerEntity p) {
        work--;
        if (job == null) {
            work = 0;
            return;
        }
        Vec3d at = Vec3d.ofCenter(job);
        double reach = habit() == Visits.Habit.FISHER ? 3.4 : habit() == Visits.Habit.WANDERER ? 6 : 2.9;
        if (squaredDistanceTo(at) > reach * reach) {
            if (age % 15 == 0) getNavigation().startMovingTo(at.x, at.y, at.z, 0.95);
            if (work == 0) rest = 80;
            else if (work > 100) return;
            else if (work % 20 != 0) return;
        }
        getNavigation().stop();
        getLookControl().lookAt(at.x, at.y, at.z);
        if (work > 70) work = 70;
        BlockState s = w.getBlockState(job);
        switch (habit()) {
            case MINER -> {
                if (work % 8 == 0) {
                    swingHand(Hand.MAIN_HAND);
                    w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), at.x, at.y + 0.4, at.z, 7, 0.3, 0.3, 0.3, 0.05);
                    w.playSound(null, job, s.getSoundGroup().getHitSound(), SoundCategory.NEUTRAL, 0.7f, 0.8f);
                }
                if (work == 1) { // сам блок лишається: гість нічого тут не ламає
                    Item[] found = {Items.RAW_IRON, Items.COAL, Items.RAW_COPPER, Items.FLINT, Items.RAW_GOLD};
                    drop(w, p, new ItemStack(found[random.nextInt(random.nextInt(4) == 0 ? 5 : 3)], 1 + random.nextInt(3)));
                }
            }
            case FARMER -> {
                if (work % 12 == 0) swingHand(Hand.MAIN_HAND);
                if (work == 1 && s.getBlock() instanceof CropBlock c && !c.isMature(s)) {
                    for (BlockPos b : BlockPos.iterateOutwards(job, 2, 1, 2)) {
                        BlockState q = w.getBlockState(b);
                        if (q.getBlock() instanceof CropBlock k && !k.isMature(q)) {
                            k.applyGrowth(w, b.toImmutable(), q);
                            w.syncWorldEvent(net.minecraft.world.WorldEvents.BONE_MEAL_USED, b.toImmutable(), 0);
                        }
                    }
                }
            }
            case FISHER -> {
                if (work == 60 || work == 4) {
                    swingHand(Hand.MAIN_HAND);
                    w.playSound(null, getBlockPos(), work == 60 ? SoundEvents.ENTITY_FISHING_BOBBER_THROW : SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.NEUTRAL, 0.6f, 0.7f);
                }
                if (work < 58 && work % 6 == 0) w.spawnParticles(ParticleTypes.FISHING, at.x, job.getY() + 1, at.z, 3, 0.2, 0, 0.2, 0.02);
                if (work == 2) drop(w, p, new ItemStack(random.nextInt(3) == 0 ? Items.SALMON : random.nextInt(9) == 0 ? Items.PUFFERFISH : Items.COD));
            }
            case BUILDER -> {
                if (work == 6) {
                    swingHand(Hand.MAIN_HAND);
                    if (s.isAir() && Blocks.TORCH.getDefaultState().canPlaceAt(w, job)) {
                        w.setBlockState(job, Blocks.TORCH.getDefaultState());
                        w.playSound(null, job, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.8f, 0.9f);
                    }
                }
            }
            default -> {
                if (work == 30) {
                    swingHand(Hand.MAIN_HAND);
                    BlockPos v = w.locateStructure(StructureTags.VILLAGE, getBlockPos(), 48, false);
                    if (v == null) say(p, "far");
                    else {
                        lookAt(net.minecraft.command.argument.EntityAnchorArgumentType.EntityAnchor.EYES, Vec3d.ofCenter(v));
                        say(p, "village", Words.side(p, Vec3d.ofCenter(v)), (int) Math.sqrt(v.getSquaredDistance(getBlockPos()) - Math.pow(v.getY() - getY(), 2)));
                    }
                }
            }
        }
        if (work == 0) {
            done++;
            rest = 300 + random.nextInt(260);
            job = null;
        }
    }

    private void drop(ServerWorld w, ServerPlayerEntity p, ItemStack s) {
        ItemEntity i = new ItemEntity(w, getX(), getEyeY() - 0.3, getZ(), s);
        Vec3d to = p.getPos().subtract(getPos());
        i.setVelocity(MathHelper.clamp(to.x * 0.07, -0.4, 0.4), 0.26, MathHelper.clamp(to.z * 0.07, -0.4, 0.4));
        w.spawnEntity(i);
        swingHand(Hand.MAIN_HAND);
    }

    /** Воїн за звичкою не сідає, доки довкола є кого бити. */
    private void fight(ServerWorld w, ServerPlayerEntity p) {
        LivingEntity foe = null;
        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(15, 6, 15), e -> e instanceof Monster && !(e instanceof Calm) && e.isAlive() && canSee(e))) if (foe == null || m.squaredDistanceTo(this) < foe.squaredDistanceTo(this)) foe = m;
        if (foe == null) {
            rest = 40;
            return;
        }
        sit(false);
        getLookControl().lookAt(foe, 40, 40);
        double far = distanceTo(foe);
        if (age % 8 == 0) getNavigation().startMovingTo(foe, 1.25);
        if (far < 2.4 + foe.getWidth() / 2 && age % 14 == 0) {
            swingHand(Hand.MAIN_HAND);
            foe.damage(getDamageSources().mobAttack(this), 7);
            ShadowLogic.sound(this, ModSounds.WHOOSH, 1);
        }
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (!(player instanceof ServerPlayerEntity p) || hand != Hand.MAIN_HAND) return ActionResult.SUCCESS;
        if (going() || leaving > 0 || from == null || greeted == 0) return ActionResult.SUCCESS;
        getLookControl().lookAt(p);
        if (!gave && talk >= 2) { // листівка: єдине, що тінь може пронести між світами
            gave = true;
            drop(p.getServerWorld(), p, from.card());
            p.getInventory().offerOrDrop(new ItemStack(ModItems.ESSENCE, 3));
            say(p, "gift");
            return ActionResult.SUCCESS;
        }
        switch (talk++ % 7) {
            case 0 -> say(p, "talk.days", from.name(), from.days());
            case 1 -> say(p, from.deaths() == 0 ? "talk.never" : "talk.deaths", from.deaths());
            case 2 -> say(p, "talk.habit." + habit().id(), from.many());
            case 3 -> say(p, from.shadow() > 0 ? "talk.shadow" : "talk.none", from.shadow());
            case 4 -> say(p, "talk.kills", from.kills());
            case 5 -> say(p, "talk.walk", from.walked());
            default -> say(p, "talk.last." + random.nextInt(3));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double d) {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    /** Для перевірки. */
    public String state() {
        return habit() + " from " + home() + " greeted " + greeted + " work " + work + " rest " + rest + " done " + done + " sits " + sits() + " leaving " + leaving;
    }

    void hurry() {
        rest = 0;
    }
}
