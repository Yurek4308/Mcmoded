package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/** Велика річ на ярмарку: карусель, колесо, сцена, тир, стіл чи човен. Сама лише показує, а що відбувається, вирішує {@link FairGames}. */
public class FairPiece extends Entity {
    public enum Kind {
        CAROUSEL, WHEEL, BAND, GALLERY, STRIKER, CUPS, RACE, GATE, TABLE, BOAT, HEAP, DANCE, SEER, WHALE, LIGHTS
    }

    private static final TrackedData<Integer> KIND = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.INTEGER),
            NUMBER = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.INTEGER),
            A = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.INTEGER), B = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.INTEGER),
            C = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.INTEGER);
    /** Коли почалося те, що зараз триває: час світу. */
    private static final TrackedData<Long> SINCE = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.LONG);
    private static final TrackedData<Boolean> GOING = DataTracker.registerData(FairPiece.class, TrackedDataHandlerRegistry.BOOLEAN);
    private int left = -1;
    /** Лише на екрані. */
    public int shown, fading;

    public FairPiece(EntityType<? extends FairPiece> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        ignoreCameraFrustum = true;
    }

    FairPiece of(Kind k, int number) {
        dataTracker.set(KIND, k.ordinal());
        dataTracker.set(NUMBER, number);
        return this;
    }

    public Kind kind() {
        return Kind.values()[Math.floorMod(dataTracker.get(KIND), Kind.values().length)];
    }

    public int number() {
        return dataTracker.get(NUMBER);
    }

    public int a() {
        return dataTracker.get(A);
    }

    public int b() {
        return dataTracker.get(B);
    }

    public int c() {
        return dataTracker.get(C);
    }

    public long since() {
        return dataTracker.get(SINCE);
    }

    void tell(int a, int b, int c, long since) {
        dataTracker.set(A, a);
        dataTracker.set(B, b);
        dataTracker.set(C, c);
        dataTracker.set(SINCE, since);
    }

    void fold() {
        if (left >= 0) return;
        dataTracker.set(GOING, true);
        left = 30;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(KIND, 0);
        b.add(NUMBER, 0);
        b.add(A, 0);
        b.add(B, 0);
        b.add(C, 0);
        b.add(SINCE, 0L);
        b.add(GOING, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            shown++;
            if (dataTracker.get(GOING)) fading++;
        } else if (left > 0 && --left == 0) discard();
    }

    @Override
    public boolean shouldRender(double distance) {
        double far = switch (kind()) {
            case WHEEL, LIGHTS -> 200;
            case CAROUSEL, BOAT, WHALE, GALLERY -> 120;
            default -> 64;
        };
        return distance < far * far;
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
