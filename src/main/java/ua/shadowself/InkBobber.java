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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/** Поплавець у власній калюжі. Сутність стоїть посеред калюжі, а поплавець і те, що під ним, ходять довкола. */
public class InkBobber extends Entity {
    /** Чекає, легенько клює, клюнуло, риба тягне, риба втомилася й виринула, кінець. */
    public static final int WAIT = 0, NIBBLE = 1, BITE = 2, FIGHT = 3, TIRED = 4, GONE = 5;
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(InkBobber.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> PHASE = DataTracker.registerData(InkBobber.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> SHAPE = DataTracker.registerData(InkBobber.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> X = DataTracker.registerData(InkBobber.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> Z = DataTracker.registerData(InkBobber.class, TrackedDataHandlerRegistry.FLOAT);
    private int timer, rounds, strain, left = -1;
    Angling.Catch what;
    /** Для екрана: згладжене місце поплавця, розмір калюжі, глибина поплавця. */
    public float bx, bz, lastBx, lastBz, open, lastOpen, dip, lastDip;
    public int since;

    public InkBobber(EntityType<? extends InkBobber> type, World world) {
        super(type, world);
        setNoGravity(true);
        ignoreCameraFrustum = true;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(OWNER, 0);
        b.add(PHASE, WAIT);
        b.add(SHAPE, 0);
        b.add(X, 0f);
        b.add(Z, 0f);
    }

    void owner(ServerPlayerEntity p) {
        dataTracker.set(OWNER, p.getId());
        timer = wait(p);
    }

    public PlayerEntity owner() {
        return getWorld().getEntityById(dataTracker.get(OWNER)) instanceof PlayerEntity p ? p : null;
    }

    public int ownerId() {
        return dataTracker.get(OWNER);
    }

    public int phase() {
        return dataTracker.get(PHASE);
    }

    /** Що видно під водою: 0 - нічого, 1..3 - риба від малої до велетенської, 4 - щось кутасте. */
    public int shape() {
        return dataTracker.get(SHAPE);
    }

    public float wantX() {
        return dataTracker.get(X);
    }

    public float wantZ() {
        return dataTracker.get(Z);
    }

    private void phase(int k, int ticks) {
        dataTracker.set(PHASE, k);
        timer = ticks;
    }

    private void place(float far) {
        float a = random.nextFloat() * MathHelper.TAU;
        dataTracker.set(X, MathHelper.sin(a) * far);
        dataTracker.set(Z, MathHelper.cos(a) * far);
    }

    /** Як далеко від середини може смикати: велетенській тісно. */
    private float room() {
        return shape() == 4 ? 0.68f : 0.87f - 0.12f * shape();
    }

    private int wait(ServerPlayerEntity p) {
        return Math.max(30, (int) ((70 + random.nextInt(130)) * (1 - 0.18f * Angling.lure(p))));
    }

    /** Для перевірки: клює просто зараз, і саме це. */
    public void test(Angling.Catch c) {
        what = c;
        dataTracker.set(SHAPE, c.shape());
        bite();
    }

    private void bite() {
        rounds = what.rounds;
        strain = 0;
        phase(BITE, 24);
        ShadowLogic.sound(this, SoundEvents.ENTITY_FISHING_BOBBER_SPLASH, 0.8f);
        if (getWorld() instanceof ServerWorld w) w.spawnParticles(ModParticles.DROP, getX() + wantX(), getY() + 0.1, getZ() + wantZ(), 12, 0.1, 0.05, 0.1, 0.06);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            screen();
            return;
        }
        if (left >= 0) {
            if (left-- == 0) discard();
            return;
        }
        if (!(owner() instanceof ServerPlayerEntity p) || !p.isAlive() || !Angling.holds(p) || p.squaredDistanceTo(this) > 6.5 * 6.5) {
            end();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        timer--;
        switch (phase()) {
            case WAIT -> {
                if (timer == 40) { // щось підпливає
                    what = Angling.pick(p, random);
                    dataTracker.set(SHAPE, what.shape());
                }
                if (timer <= 0) phase(NIBBLE, 14 + random.nextInt(34));
            }
            case NIBBLE -> {
                if (timer % 13 == 6) {
                    w.playSound(null, getX(), getY(), getZ(), ModSounds.SPLAT, getSoundCategory(), 0.35f, 1.7f);
                    w.spawnParticles(ModParticles.DROP, getX() + wantX(), getY() + 0.08, getZ() + wantZ(), 2, 0.05, 0.02, 0.05, 0.02);
                }
                if (timer <= 0) bite();
            }
            case BITE -> {
                if (timer <= 0) lost(p, "fish_missed");
            }
            case FIGHT -> {
                if (timer % 7 == 0) {
                    place(room() * (0.6f + 0.4f * random.nextFloat()));
                    w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_FISH_SWIM, getSoundCategory(), 0.6f, 0.7f);
                }
                if (timer <= 0) {
                    phase(TIRED, 15);
                    w.playSound(null, getX(), getY(), getZ(), ModSounds.CHIME, getSoundCategory(), 0.5f, 1.5f);
                    w.spawnParticles(ModParticles.SPARK, getX() + wantX(), getY() + 0.1, getZ() + wantZ(), 6, 0.1, 0.05, 0.1, 0.03);
                }
            }
            case TIRED -> {
                if (timer <= 0) strained(p);
            }
            default -> {
            }
        }
    }

    /** Права кнопка. */
    void pull(ServerPlayerEntity p) {
        switch (phase()) {
            case BITE, TIRED -> {
                ShadowLogic.sound(this, SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, 0.7f + 0.1f * rounds);
                if (rounds-- > 0) {
                    phase(FIGHT, 18 + random.nextInt(16));
                    place(room());
                } else {
                    Angling.land(p, this, what);
                    end();
                }
            }
            case FIGHT -> strained(p);
            default -> {
                ShadowLogic.sound(this, SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, 1);
                end();
            }
        }
    }

    /** Смикнув не тоді: волосінь тріщить, утретє рветься. */
    private void strained(ServerPlayerEntity p) {
        ShadowLogic.sound(this, SoundEvents.ENTITY_LEASH_KNOT_BREAK, 1.4f);
        if (++strain >= 3) lost(p, "fish_snapped");
        else phase(FIGHT, 16 + random.nextInt(12));
    }

    private void lost(ServerPlayerEntity p, String why) {
        p.sendMessage(net.minecraft.text.Text.translatable("msg.shadowself." + why).withColor(0x9F8CC4), true);
        dataTracker.set(SHAPE, 0);
        what = null;
        phase(WAIT, wait(p));
        place(0.2f);
    }

    void end() {
        if (left >= 0) return;
        left = 12;
        dataTracker.set(PHASE, GONE);
        dataTracker.set(SHAPE, 0);
    }

    /** Те, що бачить око: калюжа розтікається, поплавець пливе до свого місця й пірнає. */
    private void screen() {
        since++;
        lastBx = bx;
        lastBz = bz;
        lastOpen = open;
        lastDip = dip;
        int k = phase();
        float quick = k == FIGHT ? 0.35f : 0.12f;
        bx += (wantX() - bx) * quick;
        bz += (wantZ() - bz) * quick;
        open = MathHelper.clamp(open + (k == GONE ? -0.1f : 0.09f), 0, 1);
        float want = k == BITE ? 0.16f + 0.05f * MathHelper.sin(age * 1.4f) : k == FIGHT ? 0.2f : k == NIBBLE && age % 13 < 4 ? 0.07f : 0;
        dip += (want - dip) * 0.45f;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 48 * 48;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
