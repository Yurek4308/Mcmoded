package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Мурена: довга тінь, що плаває в повітрі довкола диких островів. Тіло йде слідом за головою точнісінько тією ж дорогою,
 * тож куди пливе голова, там за мить буде й решта. Кожен напад видно з того, як вона вигинається перед ним.
 */
public class AbyssEel extends HostileEntity {
    /** Пливе довкола; виринає й дивиться; відводить голову назад; летить стрілою; бере в кільце; пірнає в землю; виринає з-під ніг; плює; мете хвостом; лежить приголомшена; тікає. */
    public static final int CRUISE = 0, STARE = 1, AIM = 2, STRIKE = 3, RING = 4, PLUNGE = 5, UNDER = 6, BREACH = 7, SPIT = 8, SWEEP = 9, STUN = 10, LEAVE = 11;
    /** Довжина тіла в блоках. */
    public static final double LONG = 11.5;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(AbyssEel.class, TrackedDataHandlerRegistry.INTEGER);

    /** Де щойно була голова: свіжі точки спочатку. Свій слід веде і сервер, і екран. */
    public final List<Vec3d> trail = new ArrayList<>();
    private final List<EelLink> links = new ArrayList<>();
    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.abyss_eel"), BossBar.Color.GREEN, BossBar.Style.PROGRESS);
    private Vec3d home = Vec3d.ZERO, course = Vec3d.ZERO, mark = Vec3d.ZERO;
    private double wide = 18, pace = 0.2, swim;
    private float yaw, pitch, posture;
    private int inState, level = 10, rest = 60, last = -1, turn = 1, bored, wish = -1;
    private boolean touched;
    private ServerPlayerEntity prey;
    private static final int[][] COMBOS = {{AIM, AIM, SWEEP}, {SWEEP, RING}, {AIM, SPIT}, {PLUNGE, AIM}, {SWEEP, AIM, PLUNGE}, {RING, PLUNGE, AIM}};
    private final java.util.Deque<Integer> plan = new java.util.ArrayDeque<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private boolean winded;
    private double loop = 6;

    public AbyssEel(EntityType<? extends AbyssEel> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
        noClip = true;
        ignoreCameraFrustum = true;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 90).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5).add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 60);
    }

    static AbyssEel come(ServerWorld w, AbyssLand.Isle s, int level) {
        AbyssEel e = new AbyssEel(ModEntities.EEL, w);
        e.level = level;
        e.home = new Vec3d(s.x() + 0.5, s.top() + 1, s.z() + 0.5);
        e.wide = s.r();
        e.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(70 + 4.5 * level);
        e.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(4 + 0.14 * level);
        e.setHealth(e.getMaxHealth());
        Rules.harden(e, w);
        e.experiencePoints = 45;
        double a = w.random.nextDouble() * 6.28;
        e.swim = a;
        Vec3d at = e.home.add(Math.cos(a) * (s.r() + 9), -9, Math.sin(a) * (s.r() + 9));
        e.yaw = Fauna.bearing(-Math.sin(a), Math.cos(a));
        e.refreshPositionAndAngles(at.x, at.y, at.z, e.yaw, 0);
        w.spawnEntity(e);
        return e;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
    }

    @Override
    protected void initGoals() {
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        inState = 0;
        touched = false;
        dataTracker.set(STATE, s);
    }

    /** Для плівок і перевірки: наступним буде саме це. */
    public void wish(int what) {
        wish = what;
        rest = 0;
        if (state() != LEAVE) {
            state(CRUISE);
        }
        rest = 0;
    }

    /** Замовити зв'язку: для перевірки. */
    public void combo(int i) {
        int[] c = COMBOS[i % COMBOS.length];
        plays(c);
        state(CRUISE);
        begin(c[0]);
    }

    private void plays(int[] c) {
        plan.clear();
        mind.opens(c.length);
        for (int i = 1; i < c.length; i++) plan.add(c[i]);
        winded = true;
    }

    public boolean gasps() {
        return mind.spent();
    }

    public int left() {
        return mind.left();
    }

    public String mood() {
        return "s" + state() + " t" + inState + " hp" + Math.round(getHealth());
    }

    // ---- Слід ----

    /** Точка тіла за s блоків від голови. */
    public Vec3d body(double s) {
        Vec3d a = getPos();
        for (Vec3d b : trail) {
            double d = a.distanceTo(b);
            if (d >= s && d > 1e-6) return a.lerp(b, s / d);
            s -= d;
            a = b;
        }
        return a.subtract(Vec3d.fromPolar(0, getYaw()).multiply(s));
    }

    private void keep() {
        trail.add(0, new Vec3d(prevX, prevY, prevZ));
        double sum = 0;
        for (int i = 1; i < trail.size(); i++) {
            sum += trail.get(i).distanceTo(trail.get(i - 1));
            if (sum > LONG + 3 || i > 160) {
                trail.subList(i, trail.size()).clear();
                break;
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        keep();
        if (getWorld().isClient) {
            shown++;
            lean();
            return;
        }
        if (isRemoved() || !isAlive()) {
            links.forEach(Entity::discard);
            links.clear();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        if (links.isEmpty() && age > 3) for (int i = 0; i < 5; i++) {
            EelLink k = new EelLink(ModEntities.EEL_LINK, w).of(this, this::body, 1.9 + i * 1.75);
            k.refreshPositionAndAngles(getX(), getY(), getZ(), 0, 0);
            w.spawnEntity(k);
            links.add(k);
        }
        think(w);
    }

    // ---- Плавання ----

    /** Повертає до точки й пливе: agile - градусів за тік. */
    private void swim(Vec3d to, double top, float agile) {
        Vec3d go = to.subtract(getPos());
        float wantYaw = Fauna.bearing(go.x, go.z), wantPitch = (float) -Math.toDegrees(Math.atan2(go.y, go.horizontalLength()));
        if (go.horizontalLengthSquared() > 0.05) yaw += MathHelper.clamp(MathHelper.wrapDegrees(wantYaw - yaw), -agile, agile);
        pitch += MathHelper.clamp(wantPitch - pitch, -agile * 0.8f, agile * 0.8f);
        pace += (top - pace) * 0.14;
        move();
    }

    private void move() {
        // Хвилею, як усе довге: голова ледь гуляє з боку в бік
        float wave = state() == STRIKE || state() == BREACH || state() == PLUNGE ? 0 : 13 * MathHelper.sin(age * 0.23f) * (float) Math.min(1, pace * 3);
        Vec3d f = Vec3d.fromPolar(MathHelper.clamp(pitch, -89, 89), yaw + wave);
        setPosition(getPos().add(f.multiply(pace)));
        setYaw(yaw + wave * 0.6f);
        bodyYaw = headYaw = getYaw();
        setPitch(pitch);
        setVelocity(Vec3d.ZERO);
    }

    private double ground(ServerWorld w, Vec3d at) {
        double y = Fauna.floor(w, at.x, at.y, at.z, 9);
        return Double.isNaN(y) ? home.y : y;
    }

    // ---- Думки ----

    private void think(ServerWorld w) {
        inState++;
        mind.tick();
        if (age % 10 == 0) {
            if (prey == null || !fair(prey)) {
                prey = null;
                for (ServerPlayerEntity p : w.getPlayers()) if (fair(p) && (prey == null || p.squaredDistanceTo(home) < prey.squaredDistanceTo(home))) prey = p;
                if (prey != null) {
                    bored = 0;
                    Lore.say(prey, Lore.Line.EEL);
                }
            }
            if (state() == CRUISE && plan.isEmpty() && age % 40 == 0) { // коли вас кілька, щоразу вибирає наново
                List<ServerPlayerEntity> all = Wits.party(this, 48);
                all.removeIf(p -> !fair(p));
                if (all.size() > 1) prey = all.get(random.nextInt(all.size()));
            }
            bar.setPercent(getHealth() / getMaxHealth());
            for (ServerPlayerEntity p : List.copyOf(bar.getPlayers())) if (p.squaredDistanceTo(this) > 50 * 50 || p.getWorld() != w) bar.removePlayer(p);
            for (ServerPlayerEntity p : Wits.party(this, 48)) if (fair(p)) bar.addPlayer(p);
            if (w.getPlayers(p -> p.squaredDistanceTo(home) < 90 * 90).isEmpty()) discard();
        }
        if (prey == null) {
            if (state() != CRUISE && state() != LEAVE) state(CRUISE);
            if (++bored > 1200) leave();
        }
        if (posture > 0) posture -= getMaxHealth() * 0.0004f;
        switch (state()) {
            case CRUISE -> cruise(w);
            case STARE -> stare(w);
            case AIM -> aim(w);
            case STRIKE -> strike(w);
            case RING -> ring(w);
            case PLUNGE -> plunge(w);
            case UNDER -> under(w);
            case BREACH -> breach(w);
            case SPIT -> spit(w);
            case SWEEP -> sweep(w);
            case STUN -> stunned(w);
            default -> {
                swim(home.add(Math.cos(swim) * (wide + 40), -30, Math.sin(swim) * (wide + 40)), 0.5, 4);
                if (inState > 90) discard();
            }
        }
    }

    private boolean fair(ServerPlayerEntity p) {
        return p.isAlive() && !p.isRemoved() && p.getWorld() == getWorld() && !p.isCreative() && !p.isSpectator() && !Curios.quiet(p) && Math.hypot(p.getX() - home.x, p.getZ() - home.z) < wide + 7 && Math.abs(p.getY() - home.y) < 16;
    }

    private void leave() {
        if (state() != LEAVE) state(LEAVE);
    }

    /** Кружляє довкола острова: то визирає над краєм, то ховається під ним, то пропливає крізь самісінький острів. */
    private void cruise(ServerWorld w) {
        swim += 0.0125 * turn * Math.min(1.4, pace * 3.4);
        double r = wide + 4.5 + 2.5 * Math.sin(swim * 3.1), y = home.y + 2 + 4.4 * Math.sin(swim * 2.3 + 1);
        if (prey != null && mind.spent()) { // видихлась: пливе над самою землею поруч, саме час бити
            Vec3d off = getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize().rotateY(0.3f * turn);
            swim(prey.getPos().add(off.multiply(4.5)).add(0, 1.1, 0), 0.13, 8);
            rest--;
            return;
        }
        if (prey != null) { // ближче до здобичі - вужчі кола
            r = MathHelper.lerp(0.45, r, Math.hypot(prey.getX() - home.x, prey.getZ() - home.z) + 8);
            y = MathHelper.lerp(0.6, y, prey.getY() + 3.4);
        }
        swim(home.add(Math.cos(swim + 0.35 * turn) * r, y - home.y, Math.sin(swim + 0.35 * turn) * r), prey == null ? 0.27 : 0.34, 7);
        if (inState % 170 == 60) call(0.9f);
        if (prey == null || --rest > 0) return;
        double far = distanceTo(prey);
        if (wish >= 0) {
            int s = wish;
            wish = -1;
            begin(s);
            return;
        }
        if (far > 30) return;
        List<Integer> can = new ArrayList<>(List.of(STARE, STARE, AIM, SWEEP));
        if (level >= 10 || getHealth() < getMaxHealth() * 0.75f) can.addAll(List.of(RING, SPIT));
        if (level >= 16 || getHealth() < getMaxHealth() * 0.5f) can.addAll(List.of(PLUNGE, PLUNGE));
        can.removeIf(k -> k == last);
        int first = Sense.taste(mind, can, random);
        if (random.nextFloat() < Wits.eager(this, 0)) {
            List<int[]> all = new ArrayList<>();
            for (int[] c : COMBOS) {
                boolean knows = c[0] == first;
                for (int k : c) knows &= can.contains(k) || k == last;
                if (knows) all.add(c);
            }
            if (!all.isEmpty()) plays(all.get(random.nextInt(all.size())));
        }
        begin(first);
    }

    private void begin(int s) {
        last = s;
        state(s);
        if (prey != null) mind.eyes(prey);
        mind.tries(s);
        if (s == SWEEP) call(1.25f);
        if (s == PLUNGE) call(0.75f);
        if (s == RING) turn = random.nextBoolean() ? 1 : -1;
    }

    private void calm() {
        mind.next();
        mind.learns();
        if (!plan.isEmpty() && prey != null && distanceTo(prey) < 30) { // не відпливає, а вертає просто з розгону
            int s = plan.poll();
            List<ServerPlayerEntity> all = Wits.party(this, 30);
            all.removeIf(p -> !fair(p) || p == prey);
            if (!all.isEmpty()) prey = all.get(random.nextInt(all.size()));
            begin(s);
            return;
        }
        plan.clear();
        boolean out = winded;
        winded = false;
        if (out) mind.tires(Wits.BREATH + 24);
        state(CRUISE);
        swim = Math.atan2(getZ() - home.z, getX() - home.x);
        rest = Wits.rest(this, 34 + random.nextInt(40));
        if (out) rest = Math.max(rest, 74);
        if (getHealth() < getMaxHealth() * 0.4f) rest /= 2;
    }

    /** Здіймається перед тобою, як кобра, погойдується й дивиться. Далі буде випад. */
    private void stare(ServerWorld w) {
        if (prey == null) {
            calm();
            return;
        }
        Vec3d off = getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize();
        Vec3d at = prey.getPos().add(off.multiply(8.5)).add(-off.z * 1.8 * Math.sin(inState * 0.11), 3.2 + 0.7 * Math.sin(inState * 0.17), off.x * 1.8 * Math.sin(inState * 0.11));
        double far = at.distanceTo(getPos());
        if (far > 2.6 && inState < 80) {
            swim(at, 0.42, 9);
            return;
        }
        // Голова стоїть у повітрі, а тіло доганяє й складається кільцями
        pace += (Math.min(0.1, far * 0.06) - pace) * 0.2;
        setPosition(getPos().lerp(at, 0.07));
        look(prey.getEyePos(), 12);
        if (inState == 82) call(1.1f);
        if (inState > 96) {
            state(AIM);
        }
        if (inState < 80) inState = Math.max(inState, 66);
    }

    private void look(Vec3d at, float agile) {
        Vec3d go = at.subtract(getPos());
        yaw += MathHelper.clamp(MathHelper.wrapDegrees(Fauna.bearing(go.x, go.z) - yaw), -agile, agile);
        pitch += MathHelper.clamp((float) -Math.toDegrees(Math.atan2(go.y, go.horizontalLength())) - pitch, -agile, agile);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
        setPitch(pitch);
        setVelocity(Vec3d.ZERO);
    }

    /** Відводить голову назад, паща розкривається: ось зараз. */
    private void aim(ServerWorld w) {
        if (prey == null) {
            calm();
            return;
        }
        double far = distanceTo(prey);
        if (inState < 4 && far > 12.5) { // спершу підпливти; почала відводити голову - вже не передумає
            swim(prey.getPos().add(0, 3, 0), 0.5, 10);
            inState = 1;
            if (++bored > 140) {
                bored = 0;
                calm();
            }
            return;
        }
        bored = 0;
        if (inState == 4) {
            ShadowLogic.sound(this, ModSounds.CHARGE, 0.8f);
            ShadowLogic.fx(this, Net.Fx.on(Net.FX_AIM, this, 0, 2, 18));
        }
        if (inState < 15) look((inState == 14 ? mind.aim(prey, 8) : Blows.ahead(prey, 8)).add(0, 0.9, 0), 16);
        setPosition(getPos().subtract(Vec3d.fromPolar(pitch, yaw).multiply(0.13)));
        if (inState < 21) return;
        course = Vec3d.fromPolar(pitch, yaw);
        state(STRIKE);
        pace = 1.05;
        call(1.4f);
        ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.5f, 2, 20));
    }

    /** Летить стрілою крізь те місце, де ти мав бути, і пропливає далі. Врізалась у камінь - лежить приголомшена. */
    private void strike(ServerWorld w) {
        yaw = Fauna.bearing(course.x, course.z);
        double y = ground(w, getPos()) + 0.7;
        Vec3d at = getPos().add(course.multiply(pace));
        if (inState > 5 && at.y < y + 0.6) course = new Vec3d(course.x, Math.max(course.y, 0.02), course.z);
        if (at.y < y) at = new Vec3d(at.x, y, at.z);
        setPosition(at);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
        pitch = (float) -Math.toDegrees(Math.atan2(course.y, course.horizontalLength()));
        setPitch(pitch);
        if (!touched) for (ServerPlayerEntity p : Blows.prey(w, getPos().subtract(course.multiply(0.5)), 1.7)) {
            touched = true;
            if (wound(p, 1.25f, 0.9)) ShadowLogic.sound(this, ModSounds.SLAM, 1.1f);
        }
        if (inState > 2 && wall(w)) {
            stun(w, 62);
            return;
        }
        if (inState > 17) {
            pace = 0.5;
            // Після промаху часто вертається ще раз
            if (plan.isEmpty() && !touched && random.nextInt(level > 20 ? 2 : 3) == 0 && prey != null && last != AIM) {
                last = AIM;
                state(AIM);
            } else calm();
        }
    }

    private boolean wall(ServerWorld w) {
        Vec3d nose = getPos().add(course.multiply(0.9)).add(0, 0.25, 0);
        net.minecraft.util.math.BlockPos b = net.minecraft.util.math.BlockPos.ofFloored(nose);
        return !w.getBlockState(b).getCollisionShape(w, b).isEmpty() && !w.getBlockState(b.up()).getCollisionShape(w, b.up()).isEmpty();
    }

    /** Кільце: стискається довкола тебе. Вихід - там, де хвіст іще не наздогнав голову, або вгору. */
    private void ring(ServerWorld w) {
        if (prey == null) {
            calm();
            return;
        }
        if (inState == 1) {
            mark = prey.getPos();
            loop = 6;
            if (Wits.level(this) > 0) { // усіх, хто стоїть поруч, бере в одне кільце
                List<ServerPlayerEntity> in = Wits.party(this, 40);
                in.removeIf(p -> p.squaredDistanceTo(prey) > 11 * 11);
                if (in.size() > 1) {
                    mark = Vec3d.ZERO;
                    for (ServerPlayerEntity p : in) mark = mark.add(p.getPos().multiply(1.0 / in.size()));
                    for (ServerPlayerEntity p : in) {
                        loop = Math.max(loop, p.getPos().subtract(mark).horizontalLength() + 3);
                        ShadowLogic.say(p, "eel_all");
                    }
                }
            }
            Vec3d off = getPos().subtract(mark);
            swim = Math.atan2(off.z, off.x);
        }
        double r = inState < 26 ? loop : Math.max(2.5, loop - (inState - 26) * (loop - 2.5) / 67), y = ground(w, mark) + 0.75 + 0.18 * Math.sin(inState * 0.3);
        if (inState < 60) mark = mark.lerp(prey.getPos(), 0.03);
        Vec3d here = getPos().subtract(mark).multiply(1, 0, 1);
        double ang = Math.atan2(here.z, here.x) + turn * 0.62;
        swim(new Vec3d(mark.x + Math.cos(ang) * r, y, mark.z + Math.sin(ang) * r), 0.62, 22);
        if (inState == 26) call(0.95f);
        if (inState > 24 && inState % 7 == 0) for (ServerPlayerEntity p : Blows.prey(w, mark, 9)) if (touches(p, 0.95)) {
            // Боки жалять і штовхають назад досередини
            if (wound(p, 0.5f, 0)) push(p, mark.subtract(p.getPos()), 0.42, 0.16);
        }
        if (inState == 92 && prey.getPos().subtract(mark).horizontalLength() < r + 0.8) {
            // Стиснулась до краю: згори падає паща
            Vec3d at = Skills.ground(w, prey.getPos());
            Blows.burst(this, at, 2.1f, 17, 2, p -> {
                wound((ServerPlayerEntity) p, 1.2f, 0);
                push(p, p.getPos().subtract(at), 0.5, 0.75);
            });
            call(1.3f);
        }
        if (inState > 108 || inState > 30 && prey.getPos().subtract(mark).horizontalLength() > r + 3.5) calm();
    }

    /** Чи торкається хтось тіла. */
    private boolean touches(LivingEntity p, double wide) {
        for (double s = 1; s < LONG - 1; s += 0.8) {
            Vec3d b = body(s);
            if (Math.hypot(b.x - p.getX(), b.z - p.getZ()) < wide && b.y > p.getY() - 0.7 && b.y < p.getY() + 1.9) return true;
        }
        return false;
    }

    /** Угору - і вниз головою просто в землю. */
    private void plunge(ServerWorld w) {
        if (prey == null) {
            calm();
            return;
        }
        if (inState < 34) {
            swim(prey.getPos().add(3 * Math.cos(age * 0.1), 13, 3 * Math.sin(age * 0.1)), 0.6, 13);
            if (inState == 33 && getY() < prey.getY() + 7 && bored++ < 3) inState = 12;
            return;
        }
        bored = 0;
        if (inState == 34) {
            mark = Skills.ground(w, Blows.ahead(prey, 9));
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, mark, 2.3f, 2, 34));
            ShadowLogic.sound(this, ModSounds.CHARGE, 0.7f);
        }
        if (inState < 48) {
            look(mark, 20);
            setPosition(getPos().add(0, 0.05, 0));
            return;
        }
        course = mark.subtract(getPos()).normalize();
        pace = 1.15;
        setPosition(getPos().add(course.multiply(pace)));
        pitch = (float) -Math.toDegrees(Math.atan2(course.y, course.horizontalLength()));
        yaw = Fauna.bearing(course.x, course.z);
        setYaw(yaw);
        setPitch(pitch);
        if (getY() > mark.y + 0.6 && inState < 80) return;
        for (ServerPlayerEntity p : Blows.prey(w, mark, 2.4)) if (wound(p, 1.3f, 0)) push(p, p.getPos().subtract(mark), 0.6, 0.6);
        Vec3d at = mark;
        Blows.quake(this, at, 7.5f, 20, 2, p -> {
            wound((ServerPlayerEntity) p, 0.6f, 0);
            push(p, p.getPos().subtract(at), 0.4, 0.4);
        });
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, mark.add(0, 0.4, 0), 3, 2, 14));
        state(UNDER);
    }

    /** Під землею: поверхнею біжить темна пляма. Де стане й потемніє - звідти й вирине. */
    private void under(ServerWorld w) {
        if (prey == null) {
            calm();
            return;
        }
        if (inState < 46) {
            Vec3d go = prey.getPos().subtract(mark).multiply(1, 0, 1);
            double far = go.length(), step = Math.min(far, 0.27);
            if (far > 0.1) mark = Skills.ground(w, mark.add(go.multiply(step / far)));
            if (inState % 4 == 0) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, mark, 1.0f, 2, 14));
            if (inState % 9 == 0) w.playSound(null, mark.x, mark.y, mark.z, ModSounds.SPLAT, SoundCategory.HOSTILE, 0.7f, 0.6f);
        } else if (inState == 46) {
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, mark, 2.2f, 2, 34));
            w.playSound(null, mark.x, mark.y, mark.z, ModSounds.CHARGE, SoundCategory.HOSTILE, 1, 0.6f);
        }
        // Саме тіло тим часом іде глибше й розвертається
        Vec3d deep = mark.add(0, -7, 0);
        if (inState < 58) swim(deep, 0.6, 24);
        else setPosition(getPos().lerp(deep, 0.4));
        if (inState < 66) return;
        setPosition(deep);
        trail.clear();
        Vec3d f = Vec3d.fromPolar(0, random.nextFloat() * 360).multiply(0.3);
        course = new Vec3d(f.x, 1, f.z).normalize();
        state(BREACH);
        call(1.2f);
    }

    /** Свічкою вгору з-під ніг, а далі дугою. */
    private void breach(ServerWorld w) {
        course = course.add(course.x * 0.055, -0.036, course.z * 0.055).normalize();
        pace = 0.95;
        setPosition(getPos().add(course.multiply(pace)));
        pitch = (float) -Math.toDegrees(Math.atan2(course.y, course.horizontalLength()));
        yaw = Fauna.bearing(course.x, course.z);
        setYaw(yaw);
        setPitch(pitch);
        if (!touched && getY() > mark.y - 1) {
            touched = true;
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, mark, 2, 2, 18));
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, mark.add(0, 0.5, 0), 2.6f, 2, 14));
            ShadowLogic.sound(this, ModSounds.SLAM, 0.8f);
            for (ServerPlayerEntity p : Blows.prey(w, mark, 2.3)) if (wound(p, 1.35f, 0)) push(p, p.getPos().subtract(mark), 0.35, 1.0);
        }
        if (inState > 34) calm();
    }

    /** Тримається віддалік і плює чорними згустками: три рази по три. */
    private void spit(ServerWorld w) {
        if (prey == null || inState > 108) {
            calm();
            return;
        }
        Vec3d off = getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize().rotateY(0.24f * turn);
        swim(prey.getPos().add(off.multiply(11)).add(0, 4.6, 0), 0.3, 9);
        int t = (inState - 26) % 28;
        if (inState < 26 || inState > 100) return;
        look(prey.getEyePos(), 14);
        if (t == 0) ShadowLogic.sound(this, ModSounds.CHARGE, 1.2f);
        if (t >= 12 && t <= 18 && t % 3 == 0) {
            int i = (t - 12) / 3;
            List<ServerPlayerEntity> all = Wits.party(this, 26);
            ServerPlayerEntity aim = all.size() > 1 && Wits.level(this) > 0 ? all.get(i % all.size()) : prey; // кожному свій згусток
            Vec3d at = Skills.ground(w, Blows.ahead(aim, 6 + i * 7).add((random.nextDouble() - 0.5) * 2.2 * i, 0, (random.nextDouble() - 0.5) * 2.2 * i));
            Blows.lump(this, at, 1.6f, 2, p -> wound((ServerPlayerEntity) p, 0.8f, 0.3));
        }
    }

    /** Пролітає низько боком, і все довге тіло мете землю: перестрибнути або припасти до неї. */
    private void sweep(ServerWorld w) {
        if (prey == null) {
            calm();
            return;
        }
        if (inState < 30) { // заходить збоку
            Vec3d off = getPos().subtract(prey.getPos()).multiply(1, 0, 1).normalize();
            swim(prey.getPos().add(off.multiply(12)).add(0, 1.6, 0), 0.62, 14);
            if (distanceTo(prey) < 9 || inState < 29) return;
        }
        if (inState == 30) {
            Vec3d go = Blows.ahead(prey, 12).subtract(getPos()).multiply(1, 0, 1).normalize();
            course = go;
            ShadowLogic.sound(this, ModSounds.CHARGE, 0.9f);
        }
        if (inState < 42) {
            look(getPos().add(course), 16);
            double y = ground(w, getPos()) + 0.75;
            setPosition(getX(), MathHelper.lerp(0.2, getY(), y), getZ());
            return;
        }
        // Голова йде прямо, а потім круто завертає: хвіст замітає цілий сектор
        float bend = inState > 52 ? 9.5f * turn : 0;
        yaw = Fauna.bearing(course.x, course.z) + bend;
        course = Vec3d.fromPolar(0, yaw);
        pace = 0.74;
        Vec3d at = getPos().add(course.multiply(pace));
        double y = Fauna.floor(w, at.x, at.y, at.z, 4);
        pitch = 0;
        setPosition(at.x, MathHelper.lerp(0.25, getY(), (Double.isNaN(y) ? home.y : y) + 0.75), at.z);
        setYaw(yaw);
        setPitch(0);
        if (inState % 5 == 0) for (ServerPlayerEntity p : Blows.prey(w, body(5), 9)) if (touches(p, 1.1) && p.getY() - body(1).y < 0.75 && !p.isInSneakingPose() && wound(p, 0.85f, 0)) push(p, course, 0.7, 0.45);
        if (inState > 84) calm();
    }

    private void stun(ServerWorld w, int ticks) {
        plan.clear();
        winded = false;
        mind.breaks();
        state(STUN);
        inState = -ticks;
        posture = 0;
        mark = getPos();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 3.4f, 2, 13));
        ShadowLogic.sound(this, ModSounds.SLAM, 0.6f);
        ShadowLogic.puff(this, 18);
        call(0.7f);
    }

    /** Лежить і звивається: бий, поки не отямилась. */
    private void stunned(ServerWorld w) {
        double y = ground(w, getPos()) + 0.35;
        yaw += 3.4f * MathHelper.sin(age * 0.3f);
        pitch = 12 * MathHelper.sin(age * 0.21f);
        Vec3d f = Vec3d.fromPolar(0, yaw + 70 * MathHelper.sin(age * 0.17f)).multiply(0.035);
        setPosition(getX() + f.x, MathHelper.lerp(0.16, getY(), y), getZ() + f.z);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
        setPitch(pitch);
        if (inState > 0) calm();
    }

    private boolean wound(ServerPlayerEntity p, float part, double knock) {
        if (!p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part)) return false;
        if (knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
        return true;
    }

    private static void push(LivingEntity p, Vec3d way, double flat, double up) {
        Vec3d go = way.multiply(1, 0, 1).normalize();
        p.setVelocity(go.x * flat, up, go.z * flat);
        p.velocityModified = true;
    }

    private void call(float pitch) {
        getWorld().playSound(null, getX(), getY(), getZ(), ModSounds.EEL, SoundCategory.HOSTILE, 1.8f, pitch + (random.nextFloat() - 0.5f) * 0.08f);
    }

    // ---- Рани ----

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.IN_WALL) || source.isOf(net.minecraft.entity.damage.DamageTypes.FALL) || state() == UNDER && !source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL)) return false;
        boolean ok = super.damage(source, state() == STUN ? amount * 1.35f : mind.hurts(amount));
        if (ok && getWorld() instanceof ServerWorld w && isAlive() && state() != STUN) {
            posture += amount;
            // Збити її можна й силою: досить завдати багато шкоди за короткий час
            if (posture > getMaxHealth() * 0.2f && state() != BREACH && state() != PLUNGE) stun(w, 54);
        }
        return ok;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        bar.clearPlayers();
        if (!(getWorld() instanceof ServerWorld w)) return;
        for (double s = 0; s < LONG; s += 0.9) { // тіло опадає краплями від голови до хвоста
            Vec3d at = body(s);
            int when = (int) (s * 1.6);
            ShadowTasks.run(t -> {
                if (t < when) return true;
                w.spawnParticles(ModParticles.DROP, at.x, at.y, at.z, 9, 0.25, 0.25, 0.25, 0.05);
                w.spawnParticles(ModParticles.SPARK, at.x, at.y, at.z, 5, 0.25, 0.25, 0.25, 0.04);
                return false;
            });
        }
        if (attackingPlayer instanceof ServerPlayerEntity p) {
            Lore.open(p, Lore.Page.EEL);
            Path.done(p, Path.EEL);
            Saga.write(p, Saga.Deed.EEL, getName(), this);
        }
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (!byPlayer) return;
        // Падає на острів, а не в море
        Vec3d at = attackingPlayer != null ? attackingPlayer.getPos() : home;
        List<ItemStack> all = new ArrayList<>(List.of(new ItemStack(ModItems.ESSENCE, 4 + random.nextInt(4)), new ItemStack(Curios.SCRAP, 2 + random.nextInt(3)), new ItemStack(ModItems.CORE)));
        if (random.nextInt(3) == 0) all.add(new ItemStack(ModItems.PAGE));
        if (random.nextInt(4) == 0) all.add(new ItemStack(ModItems.HEART));
        for (ItemStack s : all) {
            net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(getWorld(), at.x, at.y + 0.6, at.z, s, (random.nextDouble() - 0.5) * 0.2, 0.25, (random.nextDouble() - 0.5) * 0.2);
            e.setToDefaultPickupDelay();
            getWorld().spawnEntity(e);
        }
    }

    @Override
    public void onRemoved() {
        super.onRemoved();
        bar.clearPlayers();
        links.forEach(Entity::discard);
        links.clear();
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bar.removePlayer(player);
    }

    // ---- Вигляд ----

    /** Лише на екрані: паща, наскільки під землею, наскільки приголомшена. */
    public float gape, lastGape, dim, lastDim;
    public int shown;

    private void lean() {
        lastGape = gape;
        lastDim = dim;
        int s = state();
        float open = s == AIM || s == STRIKE || s == BREACH || s == PLUNGE ? 1 : s == SPIT ? 0.6f + 0.4f * MathHelper.sin(age * 0.45f) : s == STARE ? 0.28f + 0.1f * MathHelper.sin(age * 0.2f) : s == STUN ? 0.7f : 0.12f;
        gape += (open - gape) * 0.3f;
        dim += ((s == STUN ? 1 : 0) - dim) * 0.2f;
        if (random.nextInt(2) == 0) {
            Vec3d at = body(random.nextDouble() * LONG);
            getWorld().addParticle(random.nextInt(3) == 0 ? ModParticles.SPARK : ModParticles.DROP, at.x + (random.nextDouble() - 0.5) * 0.6, at.y + (random.nextDouble() - 0.5) * 0.6, at.z + (random.nextDouble() - 0.5) * 0.6, 0, 0, 0);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.EEL;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.EEL;
    }

    @Override
    public float getSoundPitch() {
        return (isDead() ? 0.6f : 1.6f) + random.nextFloat() * 0.15f;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 110 * 110;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushAway(Entity entity) {
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    protected boolean isDisallowedInPeaceful() {
        return true;
    }
}
