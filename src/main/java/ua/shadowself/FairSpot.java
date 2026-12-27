package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Місце, якого можна торкнутися: бігун перед стартом, стаканчик, наковальня силоміра, прилавок тиру. Само невидиме. */
public class FairSpot extends Entity {
    public enum What {
        RUNNER, CUP, THIMBLE, STRIKER, GALLERY, SEER
    }

    private static final TrackedData<Integer> WHAT = DataTracker.registerData(FairSpot.class, TrackedDataHandlerRegistry.INTEGER), NUMBER = DataTracker.registerData(FairSpot.class, TrackedDataHandlerRegistry.INTEGER);
    /** Чи є зараз сенс торкатися: інакше підпис мовчить. */
    private static final TrackedData<Boolean> OPEN = DataTracker.registerData(FairSpot.class, TrackedDataHandlerRegistry.BOOLEAN);

    public FairSpot(EntityType<? extends FairSpot> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    FairSpot of(What w, int number) {
        dataTracker.set(WHAT, w.ordinal());
        dataTracker.set(NUMBER, number);
        return this;
    }

    public What what() {
        return What.values()[Math.floorMod(dataTracker.get(WHAT), What.values().length)];
    }

    public int number() {
        return dataTracker.get(NUMBER);
    }

    public boolean open() {
        return dataTracker.get(OPEN);
    }

    void open(boolean on) {
        if (open() != on) dataTracker.set(OPEN, on);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(WHAT, 0);
        b.add(NUMBER, 0);
        b.add(OPEN, true);
    }

    @Override
    public boolean canHit() {
        return open();
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p) FairGames.touch(p, this);
        return ActionResult.SUCCESS;
    }

    /** Лівою кнопкою теж можна: по силоміру так навіть природніше. */
    @Override
    public boolean handleAttack(Entity attacker) {
        if (attacker instanceof ServerPlayerEntity p) FairGames.touch(p, this);
        return true;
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
