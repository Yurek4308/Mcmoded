package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Сарна: живе гуртом, стереже своїх, грається, мірятися рогами вміє, а скривдиш - відповість. */
public class AbyssDeer extends AbyssBeast {
    /** Що робить: стоїть, пасеться, чатує, лежить, біжить, риє копитом, летить рогами вперед, міряється рогами. */
    public static final int STAND = 0, GRAZE = 1, WATCH = 2, REST = 3, RUN = 4, PAW = 5, CHARGE = 6, SPAR = 7;
    /** Роги: немає, маленькі, розлогі. */
    public static final int FAWN = 0, DOE = 1, STAG = 2;

    Herd herd;
    private long shed = -1;
    private int lasts = 40, delay, ran, angry, hits, playing, sparring;
    private Vec3d goal, course;
    private Entity foe;
    private AbyssDeer rival;

    public AbyssDeer(EntityType<? extends AbyssDeer> type, World world) {
        super(type, world);
        byHand();
    }

    void grow(int looks) {
        looks(looks);
        getAttributeInstance(EntityAttributes.GENERIC_SCALE).setBaseValue(looks == FAWN ? 0.62 : looks == DOE ? 0.92 : 1.06);
    }

    static boolean treat(PlayerEntity p) {
        return p.getMainHandStack().isOf(AbyssBlocks.BLOOM.asItem()) || p.getOffHandStack().isOf(AbyssBlocks.BLOOM.asItem());
    }

    /** Для плівок і перевірки: просто зараз робити саме це. */
    public void test(int what) {
        ServerWorld w = (ServerWorld) getWorld();
        switch (what) {
            case RUN -> {
                if (!w.getPlayers().isEmpty()) herd.bolt(w, w.getPlayers().get(0));
            }
            case SPAR -> {
                herd.mode = Herd.Mode.GRAZE;
                herd.time = 0;
                spar(herd.other(this, STAG));
            }
            case CHARGE -> provoke(close(60));
            case REST -> {
                herd.mode = Herd.Mode.REST;
                herd.time = 0;
                herd.lasts = 900;
            }
            default -> state(what);
        }
    }

    // ---- Щотіка ----

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld w) || isRemoved()) return;
        if (herd == null) new Herd().add(this);
        herd.think(w);
        if (angry > 0) angry--;
        apart(w);
        if (foe != null) {
            attack(w);
            return;
        }
        if (herd.mode == Herd.Mode.BOLT) {
            playing = 0;
            bolt(w);
            return;
        }
        if (rival != null) {
            duel(w);
            return;
        }
        if (playing > 0 && herd.mode != Herd.Mode.ALERT) {
            play(w);
            return;
        }
        switch (herd.mode) {
            case DRIFT -> follow(w);
            case REST -> rest(w);
            case ALERT, LOOK -> stare();
            case COME -> come(w);
            default -> graze(w);
        }
    }

    /** Не стояти одне в одному. */
    private void apart(ServerWorld w) {
        if (pace > 0.15) return;
        for (AbyssDeer o : herd.all) {
            double x = getX() - o.getX(), z = getZ() - o.getZ(), d = Math.hypot(x, z);
            if (o == this || d > 0.95 || o == rival) continue;
            double nx = getX() + x / Math.max(0.05, d) * 0.03, nz = getZ() + z / Math.max(0.05, d) * 0.03, y = Fauna.floor(w, nx, getY(), nz, 1.2);
            if (!Double.isNaN(y) && Math.abs(y - getY()) < 0.6) setPosition(nx, y, nz);
        }
    }

    private void graze(ServerWorld w) {
        if (herd.guard == this) { // чатовий: голова високо, роздивляється навсібіч
            if (goal != null) goal = null;
            halt();
            state(WATCH);
            double a = Math.toRadians(getYaw()) + 1.1 * Math.sin(age * 0.021 + getId()) + 0.5 * Math.sin(age * 0.053);
            gaze(getX() - Math.sin(a) * 6, getEyeY() + 0.4, getZ() + Math.cos(a) * 6, 0.12f);
            return;
        }
        if (goal != null) { // кілька кроків до свіжішої трави
            state(STAND);
            double left = run(w, goal, 0.075, 7);
            ahead(0.15f);
            if (left < 0.5 || inState > 120) goal = null;
            if (goal == null) lasts = 60 + random.nextInt(120);
            return;
        }
        halt();
        if (state() != GRAZE) {
            if (inState < 14 + getId() % 20) return;
            if (state() == STAND || state() == WATCH || state() == REST || state() == RUN) state(GRAZE);
        }
        ahead(0.1f);
        if (inState < lasts) return;
        int roll = random.nextInt(12);
        if (looks() == FAWN && roll < 5 && herd.other(this, DOE) != null) playing = 160 + random.nextInt(160);
        else if (looks() == STAG && roll < 3 && herd.other(this, STAG) != null) spar(herd.other(this, STAG));
        else {
            goal = somewhere(w, getPos(), 1.4, 3.6);
            if (goal != null && goal.distanceTo(herd.middle()) > 9) goal = herd.middle();
            state(STAND);
        }
        lasts = 60 + random.nextInt(140);
    }

    /** Мандрують низкою: перша веде, інші ступають слідом; малеча то відстає, то забігає вперед. */
    private void follow(ServerWorld w) {
        state(STAND);
        goal = null;
        ahead(0.12f);
        AbyssDeer b = herd.before(this);
        if (b == null) {
            if (herd.time < 12) {
                gaze(herd.goal.x, herd.goal.y + 1, herd.goal.z, 0.2f);
                turnTo(herd.goal.x, herd.goal.z, 5);
            } else run(w, herd.goal, 0.105, 5);
            return;
        }
        Vec3d at = b.getPos().add(Vec3d.fromPolar(0, b.getYaw()).multiply(-2.1 * b.getScale()));
        if (looks() == FAWN) at = at.add(Vec3d.fromPolar(0, b.getYaw() + 90).multiply(1.7 * Math.sin(age * 0.05))).add(Vec3d.fromPolar(0, b.getYaw()).multiply(2.2 * Math.sin(age * 0.023)));
        double far = at.subtract(getPos()).horizontalLength();
        if (far < 0.5) halt();
        else run(w, at, MathHelper.clamp(0.06 + far * 0.035, 0.05, looks() == FAWN ? 0.24 : 0.19), 8);
        if (looks() == FAWN && pace > 0.13 && random.nextInt(26) == 0) bound(0.55, 9);
    }

    private void rest(ServerWorld w) {
        halt();
        goal = null;
        if (herd.guard == this) {
            state(WATCH);
            double a = Math.toRadians(getYaw()) + 0.9 * Math.sin(age * 0.017 + getId());
            gaze(getX() - Math.sin(a) * 6, getEyeY(), getZ() + Math.cos(a) * 6, 0.08f);
        } else {
            if (herd.time > 10 + getId() % 5 * 14) state(REST);
            ahead(0.05f);
        }
    }

    private void stare() {
        halt();
        goal = null;
        Entity e = herd.who;
        if (e == null) return;
        if (herd.time < getId() % 7 + (herd.guard == this ? 0 : 3)) return;
        state(WATCH);
        gaze(e, 0.35f);
        if (herd.mode == Herd.Mode.LOOK || Math.abs(MathHelper.wrapDegrees(headYaw - getYaw())) > 50) turnTo(e.getX(), e.getZ(), 9);
        if (herd.mode == Herd.Mode.ALERT && herd.guard == this && herd.time % 46 == 40) stamp();
    }

    /** Тупає копитом: чую тебе. */
    void stamp() {
        state(WATCH);
        getWorld().sendEntityStatus(this, (byte) 70);
        getWorld().playSound(null, getX(), getY(), getZ(), net.minecraft.sound.SoundEvents.ENTITY_HORSE_STEP, getSoundCategory(), 0.9f, 0.75f);
        if (random.nextInt(2) == 0) getWorld().playSound(null, getX(), getY(), getZ(), ModSounds.DEER, getSoundCategory(), 0.7f, getSoundPitch() * 1.15f);
    }

    // ---- Утеча ----

    void flee(int delay) {
        this.delay = delay;
        ran = 0;
        rival = null;
        goal = null;
        if (foe == null) state(WATCH);
    }

    boolean fleeing() {
        return state() == RUN || delay > 0;
    }

    private void bolt(ServerWorld w) {
        if (delay > 0) {
            delay--;
            if (herd.who != null) gaze(herd.who, 0.5f);
            return;
        }
        if (herd.goal == null || ran > 125 || herd.goal.subtract(getPos()).horizontalLength() < 2.2 + herd.all.indexOf(this) * 0.5) {
            halt();
            if (ran > 0 && herd.who != null) turnTo(herd.who.getX(), herd.who.getZ(), 11);
            state(WATCH);
            return;
        }
        state(RUN);
        ahead(0.3f);
        if (run(w, herd.lane(this, ran), looks() == FAWN ? 0.37 : 0.42, 9.5f) < 0) ran += 6;
        ran++;
        // Високі стрибки з усіх чотирьох: так сарна каже, що бачить тебе й наздоганяти марно
        if (pace > 0.24 && !airborne() && (ran < 40 && ran % 13 == getId() % 13 || random.nextInt(24) == 0)) bound(looks() == FAWN ? 0.9 : 1.15, 12);
    }

    // ---- Гра й роги ----

    /** Мале ганяє колами довкола матері, стрибає боком і раптом завмирає. */
    private void play(ServerWorld w) {
        AbyssDeer mother = herd.other(this, DOE);
        if (--playing == 0 || mother == null) {
            playing = 0;
            state(STAND);
            return;
        }
        if (playing % 70 < 14) {
            halt();
            state(WATCH);
            gaze(mother, 0.3f);
            return;
        }
        state(RUN);
        double turn = (playing / 70 % 2 == 0 ? 1 : -1), a = Math.atan2(getZ() - mother.getZ(), getX() - mother.getX()) + 0.9 * turn, r = 2.4 + 0.9 * Math.sin(playing * 0.11);
        run(w, mother.getPos().add(Math.cos(a) * r, 0, Math.sin(a) * r), 0.27, 15);
        ahead(0.3f);
        if (!airborne() && random.nextInt(15) == 0) bound(0.8, 10);
    }

    private void spar(AbyssDeer o) {
        if (o == null || o.rival != null || rival != null) return;
        rival = o;
        o.rival = this;
        sparring = o.sparring = 0;
    }

    /** Двоє самців сходяться, зчіплюються рогами, тиснуть, розходяться - і так кілька разів. */
    private void duel(ServerWorld w) {
        if (rival.isRemoved() || rival.rival != this || herd.mode == Herd.Mode.ALERT || sparring > 330) {
            if (rival.rival == this) rival.rival = null;
            rival = null;
            state(STAND);
            return;
        }
        int t = sparring++ % 110;
        gaze(rival, 0.3f);
        double far = getPos().subtract(rival.getPos()).horizontalLength(), touch = 2.02;
        Vec3d back = getPos().subtract(rival.getPos()).multiply(1, 0, 1).normalize();
        turnTo(rival.getX(), rival.getZ(), 12);
        if (t < 46) { // відходять, дивляться одне на одного, риють землю
            state(t > 24 ? PAW : WATCH);
            if (far < 4.6) slide(w, back.multiply(0.055));
            else if (far > 6.5) slide(w, back.multiply(-0.09));
            return;
        }
        state(SPAR);
        if (far > touch + 0.15) {
            slide(w, back.multiply(-Math.min(0.17, (far - touch) * 0.4)));
            return;
        }
        boolean older = getId() > rival.getId();
        if (t < 60 && older && t % 7 == 0 || older && t % 23 == 0) {
            Vec3d at = getPos().lerp(rival.getPos(), 0.5).add(0, 1.05, 0);
            w.spawnParticles(ModParticles.SPARK, at.x, at.y, at.z, 7, 0.15, 0.15, 0.15, 0.05);
            w.playSound(null, at.x, at.y, at.z, net.minecraft.sound.SoundEvents.BLOCK_BONE_BLOCK_HIT, getSoundCategory(), 0.8f, 0.8f + random.nextFloat() * 0.3f);
        }
        // Хто кого перетисне: сила ходить туди й сюди
        double push = 0.035 * Math.sin(sparring * 0.09 + Math.min(getId(), rival.getId())) * (older ? 1 : -1);
        slide(w, back.multiply(push).add(-back.z * 0.012, 0, back.x * 0.012));
        if (Math.abs(far - touch) > 0.05) slide(w, back.multiply((touch - far) * 0.3));
    }

    private void slide(ServerWorld w, Vec3d by) {
        double x = getX() + by.x, z = getZ() + by.z, y = Fauna.floor(w, x, getY(), z, 1.3);
        if (!Double.isNaN(y)) setPosition(x, MathHelper.lerp(0.5, getY(), y), z);
    }

    // ---- Оборона ----

    @Override
    protected void struck(Entity by) {
        if (herd == null || !(getWorld() instanceof ServerWorld w)) return;
        hits++;
        AbyssDeer s = looks() == STAG ? this : herd.other(this, STAG);
        if (kept()) return;
        if (s != null && s.angry == 0 && by instanceof LivingEntity) s.provoke(by); // за скривджену заступається старший
        herd.bolt(w, by);
    }

    /** Нахилити роги й піти на кривдника. */
    void provoke(Entity e) {
        if (e == null || foe != null) return;
        foe = e;
        rival = null;
        goal = null;
        angry = 220;
        pace = 0;
        state(PAW);
        ShadowLogic.sound(this, ModSounds.DEER, 0.72f);
    }

    boolean ready() {
        return looks() == STAG && angry == 0 && foe == null && !kept();
    }

    private void attack(ServerWorld w) {
        if (foe == null || foe.isRemoved() || foe.getWorld() != w || foe.squaredDistanceTo(this) > 26 * 26) {
            foe = null;
            state(STAND);
            return;
        }
        if (state() == PAW) { // двічі гребе землю: є час відійти
            halt();
            turnTo(foe.getX(), foe.getZ(), 14);
            gaze(foe, 0.4f);
            if (inState == 7 || inState == 17) {
                getWorld().sendEntityStatus(this, (byte) 70);
                Vec3d at = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(0.7));
                w.spawnParticles(ModParticles.DROP, at.x, at.y + 0.1, at.z, 6, 0.15, 0.05, 0.15, 0.06);
                w.playSound(null, at.x, at.y, at.z, net.minecraft.sound.SoundEvents.ENTITY_HORSE_STEP, getSoundCategory(), 1, 0.6f);
            }
            if (inState > 26) {
                Vec3d to = foe.getPos().subtract(getPos()).multiply(1, 0, 1);
                course = getPos().add(to.normalize().multiply(to.length() + 4.5));
                hits = 0;
                state(CHARGE);
            }
            return;
        }
        ahead(0.4f);
        double left = run(w, course, 0.52, 3.2f);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(0.7, 0.2, 0.7), k -> k.isAlive() && (k == foe || k instanceof AbyssHound))) {
            if (hits > 0) break;
            hits++;
            Vec3d go = Vec3d.fromPolar(0, getYaw());
            if (e instanceof ServerPlayerEntity p) {
                if (p.isCreative() || p.isSpectator()) break;
                p.damage(getDamageSources().mobAttack(this), 3);
            } else e.damage(getDamageSources().mobAttack(this), 7);
            e.setVelocity(go.x * 0.95, 0.42, go.z * 0.95);
            e.velocityModified = true;
            w.spawnParticles(ModParticles.SPARK, e.getX(), e.getBodyY(0.5), e.getZ(), 10, 0.2, 0.2, 0.2, 0.08);
            ShadowLogic.sound(this, ModSounds.SLAM, 1.4f);
            pace *= 0.5;
        }
        if (left < 1 || inState > 44 || inState > 8 && pace < 0.1) {
            state(WATCH);
            foe = null;
            herd.bolt(w, herd.who == null ? this : herd.who);
        }
    }

    // ---- Люди ----

    /** Іде на квітку: крок, спинилась, понюхала повітря, ще крок. */
    private void come(ServerWorld w) {
        if (!(herd.who instanceof PlayerEntity p)) return;
        double far = getPos().subtract(p.getPos()).horizontalLength();
        gaze(p.getX(), p.getEyeY() - 0.5, p.getZ(), 0.25f);
        int beat = (age + getId() * 17) % 64;
        double stop = 1.9 + herd.all.indexOf(this) * 0.7;
        if (far > stop && (beat < 40 || far > 9)) {
            state(STAND);
            run(w, p.getPos(), far > 9 ? 0.15 : 0.085, 7);
        } else {
            halt();
            turnTo(p.getX(), p.getZ(), 5);
            state(far <= stop + 0.4 ? STAND : WATCH);
        }
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack s = player.getStackInHand(hand);
        if (!(player instanceof ServerPlayerEntity p)) return s.isOf(AbyssBlocks.BLOOM.asItem()) || s.isEmpty() ? ActionResult.SUCCESS : ActionResult.PASS;
        if (s.isOf(AbyssBlocks.BLOOM.asItem())) {
            s.decrementUnlessCreative(1, p);
            state(GRAZE);
            ShadowLogic.sound(this, net.minecraft.sound.SoundEvents.ENTITY_GOAT_EAT, 0.9f);
            Fauna.glad(this);
            Fauna.befriend(p, species());
            return ActionResult.CONSUME;
        }
        if (!s.isEmpty() || !Fauna.friend(p, species())) return ActionResult.PASS;
        // Погладжена сарна струшує з рогів бруньку: раз на день
        Fauna.glad(this);
        long day = Rifts.day(p.getServer().getOverworld());
        if (looks() == STAG && shed != day) {
            shed = day;
            dropStack(new ItemStack(ModItems.ESSENCE), getHeight());
        }
        ShadowLogic.sound(this, ModSounds.DEER, 1.25f);
        if (herd != null && !kept()) { // погладив одну - пів хвилини за тобою ходить увесь гурт
            herd.who = p;
            herd.mode = Herd.Mode.COME;
            herd.time = 0;
            herd.lasts = 20 * 30;
            herd.petted = getWorld().getTime() + 20 * 30;
        }
        return ActionResult.CONSUME;
    }

    // ---- Вигляд ----

    /** Скільки ще тупає: лише на екрані. */
    private int stomp;

    @Override
    public void handleStatus(byte status) {
        if (status == 70) stomp = 12;
        else super.handleStatus(status);
    }

    @Override
    protected void feel() {
        int s = state();
        float moving = limbAnimator.getSpeed();
        if (stomp > 0) stomp--;
        lean(0, s == GRAZE && moving < 0.15f ? 1 : 0, 0.09f);
        lean(1, moving > 0.85f ? 1 : 0, 0.16f);
        lean(2, s == REST ? 1 : 0, 0.055f);
        lean(3, s == WATCH ? 1 : 0, 0.16f);
        lean(4, s == CHARGE || s == SPAR ? 1 : s == PAW ? 0.75f : 0, 0.14f);
        lean(5, stomp > 5 ? 1 : 0, 0.45f);
        lean(6, MathHelper.clamp(MathHelper.wrapDegrees(getYaw() - prevYaw) * 0.05f, -0.4f, 0.4f) * moving, 0.18f);
        // У повітрі ноги підібрані, униз - тягнуться до землі
        float up = (float) (getY() - prevY);
        lean(7, moving > 0.5f ? MathHelper.clamp(up * 6, -1, 1) : 0, 0.35f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.DEER;
    }

    @Override
    public int getMinAmbientSoundDelay() {
        return 340;
    }

    @Override
    protected float getSoundVolume() {
        return 0.55f;
    }

    @Override
    public float getSoundPitch() {
        return (looks() == FAWN ? 1.5f : looks() == DOE ? 1.1f : 0.9f) + (random.nextFloat() - 0.5f) * 0.12f;
    }

    @Override
    protected void startled() {
        ShadowLogic.sound(this, ModSounds.DEER, 1.4f);
    }

    @Override
    public Fauna.Species species() {
        return Fauna.Species.DEER;
    }
}
