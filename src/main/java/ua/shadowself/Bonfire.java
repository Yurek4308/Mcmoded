package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/** Вогнище спільного Лігва. Несе клієнтові все, що видно довкола: силу вогню, прапор, переможених і тих, хто зараз не в грі. */
public class Bonfire extends Entity implements Calm {
    private static final TrackedData<Integer> STAGE = DataTracker.registerData(Bonfire.class, TrackedDataHandlerRegistry.INTEGER), SHADES = DataTracker.registerData(Bonfire.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> HEAT = DataTracker.registerData(Bonfire.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<ItemStack> BANNER = DataTracker.registerData(Bonfire.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final TrackedData<NbtCompound> FOLK = DataTracker.registerData(Bonfire.class, TrackedDataHandlerRegistry.NBT_COMPOUND);
    /** Лише на екрані: спалах, коли вогонь підріс. */
    public float flare, lastFlare, heat, lastHeat;
    private float known = -1;

    public Bonfire(EntityType<? extends Bonfire> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STAGE, 0);
        b.add(SHADES, 0);
        b.add(HEAT, 0f);
        b.add(BANNER, ItemStack.EMPTY);
        b.add(FOLK, new NbtCompound());
    }

    void tell(int stage, int shades, float heat, ItemStack banner, NbtCompound folk) {
        dataTracker.set(STAGE, stage);
        dataTracker.set(SHADES, shades);
        dataTracker.set(HEAT, heat);
        if (!ItemStack.areItemsAndComponentsEqual(dataTracker.get(BANNER), banner)) dataTracker.set(BANNER, banner.copy());
        if (!dataTracker.get(FOLK).equals(folk)) dataTracker.set(FOLK, folk);
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public boolean shade(int i) {
        return (dataTracker.get(SHADES) >> i & 1) != 0;
    }

    /** Покоління й частка до наступного: 1..6. */
    public float warmth() {
        return dataTracker.get(HEAT);
    }

    public ItemStack banner() {
        return dataTracker.get(BANNER);
    }

    public NbtCompound folk() {
        return dataTracker.get(FOLK);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld() instanceof ServerWorld w) {
            if (age % 60 == 0 && w.getPlayers(p -> p.squaredDistanceTo(this) < 180 * 180).isEmpty()) discard();
            return;
        }
        lastFlare = flare;
        lastHeat = heat;
        float now = warmth();
        if (known >= 0 && now > known + 0.001f) flare = 1;
        known = now;
        flare *= 0.955f;
        heat = heat == 0 ? now : heat + (now - heat) * 0.05f;
        if (lastHeat == 0) lastHeat = heat;
        if (random.nextInt(14) == 0) getWorld().playSound(getX(), getY() + 0.5, getZ(), net.minecraft.sound.SoundEvents.BLOCK_CAMPFIRE_CRACKLE, net.minecraft.sound.SoundCategory.BLOCKS, 0.7f + random.nextFloat() * 0.5f, 0.5f + random.nextFloat() * 0.3f, false);
        if (random.nextInt(3) == 0) getWorld().addParticle(ModParticles.EMBER, getX() + random.nextGaussian() * 0.6, getY() + 0.6 + random.nextFloat(), getZ() + random.nextGaussian() * 0.6, random.nextGaussian() * 0.01, 0.05 + random.nextFloat() * 0.05, random.nextGaussian() * 0.01);
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p) Commune.touch(p, p.getStackInHand(hand));
        return ActionResult.success(getWorld().isClient);
    }

    @Override
    public boolean canHit() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 180 * 180;
    }

    @Override
    public Box getVisibilityBoundingBox() {
        return new Box(getX() - 24, getY() - 4, getZ() - 24, getX() + 24, getY() + 24, getZ() + 24);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
