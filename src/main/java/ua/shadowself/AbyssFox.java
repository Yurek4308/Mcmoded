package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Лис-поводир: чекає, а щойно підійдеш - веде туди, куди варто. Але він лис: дорогою нюшить, полює на нічниць,
 * кличе погратися, оббігає тебе колом. Відстанеш - сяде й озирнеться.
 */
public class AbyssFox extends AbyssBeast {
    public static final int SIT = 0, TROT = 1, RUN = 2, SPIN = 3, SNIFF = 4, STALK = 5, WIGGLE = 6, POUNCE = 7, NOSE = 8, SHAKE = 9, SLEEP = 10, STRETCH = 11, BOW = 12, SCRATCH = 13;

    private final List<Vec3d> way = new ArrayList<>();
    private int step, wait, calm = 120, since;
    private ServerPlayerEntity guest;
    private Vec3d prey, round;
    private AbyssCrane bird;
    private boolean found;
    /** До якого спогаду кличе; -1 - до скрині. */
    int aim = -1;

    public AbyssFox(EntityType<? extends AbyssFox> type, World world) {
        super(type, world);
        byHand();
    }

    /** Дорога, якою поведе; остання точка - те, заради чого йшли. */
    void lead(List<Vec3d> points) {
        way.clear();
        way.addAll(points);
        step = 0;
    }

    /** Ще нікого не веде. */
    boolean idle() {
        return guest == null;
    }

    /** Для плівок і перевірки. */
    public void test(int what) {
        if (what == POUNCE) hunt((ServerWorld) getWorld(), null);
        else state(what);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld w) || isRemoved()) return;
        if (hopping()) return;
        since++;
        if (busy(w)) return;
        if (kept() || way.isEmpty()) {
            wander(w);
            return;
        }
        if (guest != null && (guest.isRemoved() || guest.getWorld() != w || guest.squaredDistanceTo(this) > 70 * 70)) guest = null;
        if (guest == null) {
            guest = close(9) instanceof ServerPlayerEntity p ? p : null;
            PlayerEntity seen = close(18);
            if (guest != null) {
                wait = 24;
                state(SIT);
                yip(1.1f);
                Lore.say(guest, Lore.Line.FOX);
            } else if (seen != null) {
                state(SIT);
                halt();
                turnTo(seen.getX(), seen.getZ(), 6);
                gaze(seen, 0.15f);
            } else idly(w, false);
            return;
        }
        if (wait > 0) {
            wait--;
            halt();
            turnTo(guest.getX(), guest.getZ(), 12);
            gaze(guest, 0.3f);
            return;
        }
        if (step >= way.size()) {
            arrive();
            return;
        }
        guide(w);
    }

    /** Дорогою: біжить уперед, а як гість поруч - не втримається й щось утне. */
    private void guide(ServerWorld w) {
        double far = Math.sqrt(guest.squaredDistanceTo(this));
        if (round != null) { // оббігає гостя колом
            state(RUN);
            double a = Math.atan2(getZ() - guest.getZ(), getX() - guest.getX()) + 0.8;
            Vec3d to = guest.getPos().add(Math.cos(a) * 2.6, 0, Math.sin(a) * 2.6);
            if (run(w, to, 0.36, 19) < 0 || inState > 46) round = null;
            ahead(0.3f);
            return;
        }
        if (far > 13) { // чекає, поки наздоженуть: сяде, озирнеться, а набридне - почухається
            halt();
            if (state() != SIT && state() != SCRATCH) state(SIT);
            turnTo(guest.getX(), guest.getZ(), 9);
            gaze(guest, 0.2f);
            if (inState % 70 == 40) yip(1.2f);
            if (state() == SIT && inState > 170) state(SCRATCH);
            return;
        }
        if (state() == SIT && far > 7 && inState < 30) return;
        Vec3d to = way.get(step);
        // Широкий острів, гість поруч, давно не бешкетував
        if (since > 130 && far < 9 && step < way.size() - 1 && random.nextInt(24) == 0 && broad(w)) {
            since = 0;
            switch (random.nextInt(4)) {
                case 0 -> hunt(w, null);
                case 1 -> {
                    state(RUN);
                    round = guest.getPos();
                }
                case 2 -> state(BOW);
                default -> state(SNIFF);
            }
            return;
        }
        state(guest.isSprinting() || far < 5 ? RUN : TROT);
        ahead(0.25f);
        double top = state() == RUN ? 0.38 : 0.22;
        if (broad(w)) { // петляє, як справжній лис
            Vec3d go = to.subtract(getPos()).multiply(1, 0, 1);
            double left = go.length();
            if (left < 1.1) {
                step++;
                return;
            }
            Vec3d side = new Vec3d(-go.z / left, 0, go.x / left).multiply(1.6 * Math.sin(age * 0.09) * Math.min(1, left / 5));
            if (run(w, to.add(side), top, 13) >= 0) return;
        }
        pace += (top - pace) * 0.2;
        if (walk(w, to, Math.max(0.12, pace))) step++;
    }

    /** Чи довкола досить землі, щоб гасати. */
    private boolean broad(ServerWorld w) {
        for (int i = 0; i < 8; i++) if (!Fauna.clear(w, getX(), getY(), getZ(), i * 45, 2.2, false)) return false;
        return true;
    }

    /** Те, що вже почав, доробляє до кінця. Повертає true, поки зайнятий. */
    private boolean busy(ServerWorld w) {
        switch (state()) {
            case STALK -> { // черевом по землі, крок за кроком
                Vec3d at = bird != null && !bird.isRemoved() ? bird.getPos() : prey;
                gaze(at.x, at.y + 0.3, at.z, 0.4f);
                double left = run(w, at, 0.045, 8);
                if (left < 0 || inState > 90 && left > 5) state(SIT);
                else if (left < 3.1 && inState > 22) {
                    prey = bird == null ? prey : at.add(getPos().subtract(at).multiply(1, 0, 1).normalize().multiply(1.3));
                    state(WIGGLE);
                }
                return true;
            }
            case WIGGLE -> {
                halt();
                turnTo(prey.x, prey.z, 10);
                if (inState > 18) {
                    double y = Fauna.floor(w, prey.x, getY(), prey.z, 2);
                    if (Double.isNaN(y)) state(SIT);
                    else {
                        state(POUNCE);
                        spring(new Vec3d(prey.x, y, prey.z), 13, 1.75);
                        yip(1.5f);
                    }
                }
                return true;
            }
            case POUNCE -> { // приземлився носом у траву
                state(NOSE);
                w.spawnParticles(ModParticles.DROP, getX(), getY() + 0.1, getZ(), 14, 0.3, 0.05, 0.3, 0.08);
                w.spawnParticles(ModParticles.SPARK, getX(), getY() + 0.3, getZ(), 6, 0.2, 0.1, 0.2, 0.05);
                ShadowLogic.sound(this, ModSounds.SPLAT, 1.5f);
                if (bird != null && !bird.isRemoved()) bird.tease(this);
                bird = null;
                return true;
            }
            case NOSE -> {
                if (inState > 20) state(SHAKE);
                return true;
            }
            case SHAKE -> {
                if (inState % 4 == 0) w.spawnParticles(ModParticles.DROP, getX(), getY() + 0.5, getZ(), 3, 0.25, 0.15, 0.25, 0.12);
                if (inState > 18) state(SIT);
                return true;
            }
            case SNIFF -> { // носом по землі, зиґзаґом
                Vec3d to = getPos().add(Vec3d.fromPolar(0, getYaw() + 38 * MathHelper.sin(inState * 0.16f)).multiply(2));
                run(w, to, 0.06, 6);
                if (inState > 54) state(SIT);
                return true;
            }
            case BOW -> { // «пограймося»: передні лапи на землі, хвіст угорі
                halt();
                PlayerEntity p = close(10);
                if (p != null) {
                    turnTo(p.getX(), p.getZ(), 14);
                    gaze(p, 0.4f);
                }
                if (inState == 6) yip(1.35f);
                if (inState > 34) {
                    state(RUN);
                    if (guest != null) round = guest.getPos();
                }
                return true;
            }
            case SPIN -> { // ганяється за власним хвостом
                if (found) return false;
                setYaw(getYaw() + 21);
                bodyYaw = headYaw = getYaw();
                if (inState > 46) state(SIT);
                return true;
            }
            case SCRATCH -> {
                halt();
                if (inState > 44) state(SIT);
                return true;
            }
            case STRETCH -> {
                if (inState > 40) state(SIT);
                return true;
            }
            case SLEEP -> {
                PlayerEntity p = close(kept() ? 2.6 : 11);
                if (inState > 1200 || p != null && !p.isSneaking()) state(STRETCH);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Почув щось у траві чи примітив журавля: скрадеться, поведе задом і стрибне. */
    private void hunt(ServerWorld w, AbyssCrane bird) {
        prey = bird != null ? bird.getPos() : somewhere(w, getPos(), 3.6, 5.5);
        if (prey == null) return;
        this.bird = bird;
        state(STALK);
    }

    private void arrive() {
        if (!found) {
            found = true;
            state(SPIN);
            yip(1.35f);
            Vec3d at = way.get(way.size() - 1);
            for (int i = 0; i < 3; i++) ((ServerWorld) getWorld()).spawnParticles(ModParticles.SPARK, at.x, at.y + 0.6 + i * 0.4, at.z, 10, 0.4, 0.2, 0.4, 0.03);
            Fauna.befriend(guest, species());
            Fauna.glad(this);
        }
        if (state() == SPIN) { // кружляє довкола знахідки
            setYaw(getYaw() + 24);
            bodyYaw = headYaw = getYaw();
            if (inState > 40) state(SIT);
            return;
        }
        halt();
        turnTo(guest.getX(), guest.getZ(), 8);
        gaze(guest, 0.2f);
        if (state() != SIT) state(SIT);
        if (inState > 160) melt();
    }

    /** Коли нікого вести: чухається, нюшить, полює, куняє. */
    private void idly(ServerWorld w, boolean home) {
        if (round != null) { // іде кудись у справах
            state(TROT);
            ahead(0.2f);
            double left = run(w, round, 0.17, 9);
            if (left < 0.7 || inState > 160) {
                round = null;
                state(SIT);
            }
            return;
        }
        halt();
        state(SIT);
        ahead(0.03f);
        if (--calm > 0) return;
        calm = 70 + random.nextInt(170);
        switch (random.nextInt(9)) {
            case 0, 1 -> {
                List<AbyssCrane> near = w.getEntitiesByClass(AbyssCrane.class, getBoundingBox().expand(9, 3, 9), c -> c.state() < AbyssCrane.BOW);
                hunt(w, near.isEmpty() || random.nextInt(3) != 0 ? null : near.get(0));
            }
            case 2 -> state(SCRATCH);
            case 3 -> state(SNIFF);
            case 4 -> state(SPIN);
            case 5 -> state(home || close(14) == null ? SLEEP : STRETCH);
            default -> round = somewhere(w, this.home, 1, home ? 9 : 4);
        }
    }

    /** У Лігві: живе своїм життям, а як господар ходить - іде слідом і напрошується на гру. */
    private void wander(ServerWorld w) {
        PlayerEntity p = close(14);
        if (p != null && kept() && p.getUuid().equals(keeper) && p.isOnGround()) {
            double far = p.squaredDistanceTo(this);
            if (far > 25) {
                state(far > 64 ? RUN : TROT);
                round = null;
                ahead(0.2f);
                if (run(w, p.getPos(), state() == RUN ? 0.35 : 0.2, 14) < 0) walk(w, p.getPos(), 0.18);
                return;
            }
            if (since > 400 && random.nextInt(90) == 0) {
                since = 0;
                state(BOW);
                return;
            }
            if (state() == SIT && round == null) gaze(p, 0.1f);
        }
        idly(w, true);
    }

    @Override
    protected void feel() {
        int s = state();
        float moving = limbAnimator.getSpeed();
        lean(0, s == RUN && moving > 0.4f ? 1 : 0, 0.2f);
        lean(1, (s == SIT || s == SCRATCH) && moving < 0.1f ? 1 : 0, 0.13f);
        lean(2, s == SPIN || s == BOW ? 1 : 0, 0.2f);
        lean(3, s == STALK || s == WIGGLE ? 1 : 0, 0.16f);
        lean(4, s == WIGGLE ? 1 : 0, 0.3f);
        float up = (float) (getY() - prevY);
        lean(5, s == POUNCE ? MathHelper.clamp(up * 3.2f, -1, 1) : 0, s == POUNCE ? 0.4f : 0.3f);
        lean(6, s == NOSE ? 1 : 0, 0.35f);
        lean(7, s == SHAKE ? 1 : 0, 0.3f);
        lean(8, s == SLEEP ? 1 : 0, 0.07f);
        lean(9, s == STRETCH || s == BOW ? 1 : 0, 0.14f);
        lean(10, s == SCRATCH ? 1 : 0, 0.2f);
        lean(11, s == SNIFF ? 1 : 0, 0.16f);
        lean(12, MathHelper.clamp(MathHelper.wrapDegrees(getYaw() - prevYaw) * 0.045f, -0.45f, 0.45f) * Math.min(1, moving), 0.2f);
    }

    private void yip(float pitch) {
        getWorld().playSound(null, getX(), getY(), getZ(), ModSounds.FOX, net.minecraft.sound.SoundCategory.NEUTRAL, 0.9f, pitch + (random.nextFloat() - 0.5f) * 0.1f);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (!player.getStackInHand(hand).isEmpty()) return ActionResult.PASS;
        if (!(player instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (!Fauna.friend(p, species())) return ActionResult.PASS;
        Fauna.glad(this);
        yip(1.3f);
        // Щоразу інша витівка
        switch (state() == SLEEP ? 3 : random.nextInt(4)) {
            case 0 -> state(SPIN);
            case 1 -> state(BOW);
            case 2 -> hunt(p.getServerWorld(), null);
            default -> state(STRETCH);
        }
        return ActionResult.CONSUME;
    }

    @Override
    protected void startled() {
        yip(1.6f);
        if (!kept()) melt();
    }

    @Override
    public Fauna.Species species() {
        return Fauna.Species.FOX;
    }
}
