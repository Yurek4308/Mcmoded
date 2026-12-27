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
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Крам, що висить над килимом. Дивишся на нього - видно ціну, права кнопка міняє. */
public class FairGood extends Entity {
    private static final TrackedData<ItemStack> GOOD = DataTracker.registerData(FairGood.class, TrackedDataHandlerRegistry.ITEM_STACK),
            FIRST = DataTracker.registerData(FairGood.class, TrackedDataHandlerRegistry.ITEM_STACK), SECOND = DataTracker.registerData(FairGood.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static final TrackedData<Integer> PLACE = DataTracker.registerData(FairGood.class, TrackedDataHandlerRegistry.INTEGER);
    /** Лише на екрані: скільки вже висить, наскільки ближче підплив під поглядом. */
    public float near, lastNear;
    public int shown;

    public FairGood(EntityType<? extends FairGood> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    FairGood of(int place, Fair.Deal d) {
        dataTracker.set(PLACE, place);
        dataTracker.set(GOOD, d.good().copy());
        dataTracker.set(FIRST, d.first().copy());
        dataTracker.set(SECOND, d.second().copy());
        return this;
    }

    /** Ятка й місце на ній: ятка * 3 + місце. */
    public int place() {
        return dataTracker.get(PLACE);
    }

    public ItemStack good() {
        return dataTracker.get(GOOD);
    }

    public ItemStack first() {
        return dataTracker.get(FIRST);
    }

    public ItemStack second() {
        return dataTracker.get(SECOND);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(GOOD, ItemStack.EMPTY);
        b.add(FIRST, ItemStack.EMPTY);
        b.add(SECOND, ItemStack.EMPTY);
        b.add(PLACE, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        shown++;
        lastNear = near;
        if (random.nextInt(14) == 0) getWorld().addParticle(ModParticles.SPARK, getX() + (random.nextDouble() - 0.5) * 0.6, getY() + 0.2, getZ() + (random.nextDouble() - 0.5) * 0.6, 0, 0.015, 0);
    }

    @Override
    public boolean canHit() {
        return true;
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p) Fair.trade(p, this);
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
