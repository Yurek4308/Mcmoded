package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Чужа тінь із розлому. Перед кожним ударом вона завмирає і спалахує, тож його видно заздалегідь:
 * відскочити, відбити чи випередити - вибір гравця.
 */
public class RiftShade extends HostileEntity {
    /** Швидкий переслідувач, важкий громило, лучник і вартовий останньої хвилі. */
    public enum Kind {
        STALKER(ShadowWeapon.DAGGER, 13, 0.5f, 2.5f, 0.07f, 0.32, 0.95),
        BRUTE(ShadowWeapon.GAUNTLETS, 30, 1.3f, 4.5f, 0.12f, 0.25, 1.35),
        ARCHER(ShadowWeapon.BOW, 11, 0.45f, 2.5f, 0.07f, 0.29, 1.0),
        GUARDIAN(ShadowWeapon.SCYTHE, 65, 5.5f, 6, 0.15f, 0.29, 1.65);

        public final ShadowWeapon weapon;
        final float health, healthUp, damage, damageUp;
        final double speed, size;

        Kind(ShadowWeapon weapon, float health, float healthUp, float damage, float damageUp, double speed, double size) {
            this.weapon = weapon;
            this.health = health;
            this.healthUp = healthUp;
            this.damage = damage;
            this.damageUp = damageUp;
            this.speed = speed;
            this.size = size;
        }

        float health(int level) {
            return health + healthUp * level;
        }
    }

    /**
     * Прийоми. warn - скільки тіків видно замах, lead - за скільки до удару починається сам рух, rest - скільки потім
     * перепочинку, near і far - з якої відстані він має сенс, level - з якого рівня розлому його знають.
     */
    private enum Trick {
        CLAW(Kind.STALKER, 13, 2, 28, 0, 2.5, 0, 3), DART(Kind.STALKER, 11, 0, 34, 3, 9.5, 7, 2), FLURRY(Kind.STALKER, 15, 0, 40, 0, 3, 10, 2), POUNCE(Kind.STALKER, 15, 0, 34, 4, 9.5, 0, 3), VAULT(Kind.STALKER, 12, 0, 30, 2, 6, 6, 2), HEELS(Kind.STALKER, 16, 3, 46, 4, 15, 9, 2),
        FIST(Kind.BRUTE, 22, 3, 42, 0, 3.1, 0, 3), CLAP(Kind.BRUTE, 19, 2, 44, 0, 4.4, 7, 1), QUAKE(Kind.BRUTE, 27, 3, 48, 0, 6.5, 8, 2), CHARGE(Kind.BRUTE, 21, 0, 44, 5, 15, 0, 3), ROCK(Kind.BRUTE, 24, 4, 52, 7, 22, 14, 2), TOSS(Kind.BRUTE, 20, 4, 40, 4, 17, 5, 4), GRAB(Kind.BRUTE, 20, 2, 50, 0, 3.2, 10, 2), RAKE(Kind.BRUTE, 25, 3, 48, 3, 12, 9, 2),
        SHOT(Kind.ARCHER, 28, 0, 40, 0, 24, 0, 3), PIN(Kind.ARCHER, 24, 0, 40, 4, 22, 10, 2), FAN(Kind.ARCHER, 33, 0, 48, 0, 15, 12, 2), RAIN(Kind.ARCHER, 30, 0, 58, 5, 24, 18, 2), SNIPE(Kind.ARCHER, 46, 0, 56, 9, 26, 25, 1), GLIDE(Kind.ARCHER, 16, 0, 34, 3, 14, 6, 3), CROSS(Kind.ARCHER, 31, 0, 54, 4, 23, 13, 2),
        REAP(Kind.GUARDIAN, 19, 4, 32, 0, 4.3, 0, 3), SPIN(Kind.GUARDIAN, 22, 1, 44, 0, 5, 10, 2), FURROW(Kind.GUARDIAN, 24, 3, 40, 3, 15, 0, 2), LEAP(Kind.GUARDIAN, 16, 0, 30, 6, 18, 0, 2), GRASP(Kind.GUARDIAN, 20, 2, 46, 4, 16, 18, 1), HURL(Kind.GUARDIAN, 21, 3, 46, 4, 17, 0, 3), FADE(Kind.GUARDIAN, 13, 0, 20, 3, 17, 8, 3), NOOSE(Kind.GUARDIAN, 23, 2, 50, 2, 13, 11, 2);

        final Kind kind;
        final int warn, lead, rest, level, often;
        final double near, far;

        Trick(Kind kind, int warn, int lead, int rest, double near, double far, int level, int often) {
            this.kind = kind;
            this.warn = warn;
            this.lead = lead;
            this.rest = rest;
            this.near = near;
            this.far = far;
            this.level = level;
            this.often = often;
        }
    }

    private static final TrackedData<Integer> KIND = DataTracker.registerData(RiftShade.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> WINDUP = DataTracker.registerData(RiftShade.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> GUARDED = DataTracker.registerData(RiftShade.class, TrackedDataHandlerRegistry.BOOLEAN);

    private int rest = 20, dazed, turn, stepIn = 90, stepping, level = 20;
    private Vec3d stepTo;
    /** Що готується чи вже робиться і скільки тіків це ще триватиме. */
    private Trick trick;
    private int doing;
    private Vec3d course = Vec3d.ZERO;
    private boolean touched;
    /** Наступний прийом на замовлення: для перевірки в грі. */
    private Trick wish;
    private int circling = 1;
    /** Коли вже можна знову відскочити вбік; скільки ударів прийняв на руки; скільки разів схоплений ударив у відповідь. */
    private int slip = 40, braced, pried;
    /** Лише вдає удар; що зробить, щойно вирине. */
    private boolean bluff, asked;
    /** Котрий це мах коси поспіль: кожен наступний слабший, щоб три підряд не вбивали одразу. */
    private int swing;
    private Trick after;
    /** Решта зв'язки; чи треба після неї віддихатись. */
    private final java.util.Deque<Trick> plan = new java.util.ArrayDeque<>();
    private boolean winded;
    /** Скільки ударів зв'язки вже позаду: кожен наступний слабший за перший. */
    private int run;
    final Wits.Mind mind = new Wits.Mind(this);

    /** Зв'язки кожного роду: перший удар обирає відстань, решта йде слідом. */
    private static final Trick[][] COMBOS = {
            {Trick.CLAW, Trick.FLURRY, Trick.VAULT}, {Trick.POUNCE, Trick.CLAW, Trick.VAULT}, {Trick.DART, Trick.DART, Trick.DART}, {Trick.VAULT, Trick.CLAW, Trick.DART}, {Trick.HEELS, Trick.POUNCE, Trick.CLAW},
            {Trick.FIST, Trick.FIST, Trick.QUAKE}, {Trick.CHARGE, Trick.FIST}, {Trick.CLAP, Trick.GRAB}, {Trick.ROCK, Trick.CHARGE, Trick.QUAKE}, {Trick.RAKE, Trick.CHARGE, Trick.FIST},
            {Trick.SHOT, Trick.SHOT, Trick.FAN}, {Trick.PIN, Trick.RAIN}, {Trick.GLIDE, Trick.SNIPE}, {Trick.PIN, Trick.SHOT, Trick.SHOT}, {Trick.CROSS, Trick.SHOT, Trick.GLIDE},
            {Trick.REAP, Trick.REAP, Trick.LEAP}, {Trick.FURROW, Trick.LEAP, Trick.SPIN}, {Trick.GRASP, Trick.REAP, Trick.SPIN}, {Trick.HURL, Trick.FADE, Trick.FURROW}, {Trick.NOOSE, Trick.LEAP, Trick.REAP}};
    /** Чужа воля: у спогадах тінню керує саме випробування. Повертає true, якщо власний розум цього разу мовчить. */
    public interface Will {
        boolean rule(RiftShade s, ServerWorld w);
    }

    public Will will;
    /** Такого не поранити: він лише памʼять. */
    boolean eternal;

    public RiftShade(EntityType<? extends RiftShade> type, World world) {
        super(type, world);
        setPersistent();
        Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_SCALE, 1);
    }

    /** Виходить із розлому. */
    static RiftShade step(RiftEntity rift, ServerWorld w, Kind kind, int level) {
        Vec3d out = Vec3d.fromPolar(0, rift.getYaw() + (w.random.nextFloat() - 0.5f) * 90);
        RiftShade s = create(w, kind, level, rift.getPos().add(out.multiply(0.7)).add(0, 0.2, 0));
        if (!w.isSpaceEmpty(s, s.getBoundingBox())) s.refreshPositionAndAngles(rift.getX(), rift.getY() + 0.1, rift.getZ(), 0, 0);
        s.setYaw(rift.getYaw());
        w.spawnEntity(s);
        s.setVelocity(out.multiply(0.55).add(0, 0.28, 0));
        ShadowLogic.sound(s, ModSounds.FLOW_OUT, 0.7f);
        ShadowLogic.puff(s, 14);
        return s;
    }

    public static RiftShade create(ServerWorld w, Kind kind, int level, Vec3d at) {
        RiftShade s = new RiftShade(ModEntities.SHADE, w);
        s.dataTracker.set(KIND, kind.ordinal());
        s.level = level;
        s.base(EntityAttributes.GENERIC_MAX_HEALTH, kind.health(level));
        s.base(EntityAttributes.GENERIC_ATTACK_DAMAGE, kind.damage + kind.damageUp * level);
        s.base(EntityAttributes.GENERIC_MOVEMENT_SPEED, kind.speed);
        s.base(EntityAttributes.GENERIC_SCALE, kind.size);
        s.base(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, kind == Kind.GUARDIAN ? 0.8 : kind == Kind.BRUTE ? 0.45 : 0);
        s.setHealth(s.getMaxHealth());
        Rules.harden(s, w);
        s.experiencePoints = kind == Kind.GUARDIAN ? 40 : 8;
        s.equipStack(EquipmentSlot.MAINHAND, ShadowWeaponItem.forged(kind.weapon, 3, 0));
        s.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        s.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        return s;
    }

    private void base(RegistryEntry<EntityAttribute> a, double v) {
        EntityAttributeInstance i = getAttributeInstance(a);
        if (i != null) i.setBaseValue(v);
    }

    /** Обвід, коли її видно крізь стіни, у барві розлому, а не білий. */
    @Override
    public int getTeamColorValue() {
        return getScoreboardTeam() == null ? 0x2CE8B4 : super.getTeamColorValue();
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(KIND, 0);
        b.add(WINDUP, 0);
        b.add(GUARDED, false);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public Kind kind() {
        return Kind.values()[Math.floorMod(dataTracker.get(KIND), Kind.values().length)];
    }

    /** Скільки лишилось до удару; 0 - не замахується. */
    public int windup() {
        return dataTracker.get(WINDUP);
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int left) {
        dataTracker.set(WINDUP, left);
    }

    /** Громило йде, затулившись руками: спереду його майже не дістати. */
    public boolean guarded() {
        return dataTracker.get(GUARDED);
    }

    private void guard(boolean on) {
        if (guarded() != on) dataTracker.set(GUARDED, on);
        if (!on) braced = 0;
    }

    /** Парирування чи пастка збиває замах. */
    void stagger(int ticks) {
        dazed = Math.max(dazed, kind() == Kind.GUARDIAN ? ticks / 2 : ticks);
        dataTracker.set(WINDUP, 0);
        doing = 0;
        bluff = false;
        plan.clear();
        winded = false;
        run = 0;
        mind.breaks();
        guard(false);
        clearActiveItem();
    }

    /** Замовити прийом за назвою. */
    public void wish(String name) {
        wish = Trick.valueOf(name);
        rest = Math.min(rest, 4);
    }

    public static List<String> tricks(Kind kind) {
        List<String> names = new ArrayList<>();
        for (Trick t : Trick.values()) if (t.kind == kind) names.add(t.name());
        return names;
    }

    void vanish() {
        ShadowLogic.puff(this, 18);
        discard();
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        setAttacking(getTarget() != null);
        if (!(getWorld() instanceof ServerWorld w)) return;
        if (will != null && will.rule(this, w)) return;
        LivingEntity t = choose(w);
        setTarget(t);
        if (t == null) {
            getNavigation().stop();
            dataTracker.set(WINDUP, 0);
            guard(false);
            return;
        }
        if (slip > 0) slip--;
        mind.tick();
        getLookControl().lookAt(t, 40, 40);
        if (dazed > 0) {
            dazed--;
            getNavigation().stop();
            return;
        }
        if (doing > 0) {
            act(w, t);
            return;
        }
        if (stepping > 0) {
            if (--stepping == 0 && stepTo != null) {
                ShadowLogic.puddle(this, 0.9f, 20);
                refreshPositionAndAngles(stepTo.x, stepTo.y, stepTo.z, getYaw(), 0);
                ShadowLogic.puddle(this, 0.9f, 20);
                ShadowLogic.sound(this, ModSounds.STEP, 0.9f);
                rest = kind() == Kind.ARCHER ? 14 : 4;
                if (after != null) { // виринув уже з занесеною зброєю
                    face(t);
                    begin(after);
                    dataTracker.set(WINDUP, 10);
                    after = null;
                }
            }
            return;
        }
        Kind k = fights();
        int warn = windup();
        double far = distanceTo(t);
        if (warn > 0) {
            getNavigation().stop();
            // Останні миті перед прицільним пострілом чи тараном напрям уже не міняється: саме тоді й відскакують
            if (!(trick == Trick.SNIPE && warn < 9 || trick == Trick.CHARGE && warn < 6)) face(t);
            if (trick == Trick.CHARGE && warn == 6) { // куди бігти, вирішує тепер: і якщо знає, куди ти відскочиш, то туди
                Vec3d to = mind.aim(t, 9).subtract(getPos());
                setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                bodyYaw = headYaw = getYaw();
            }
            dataTracker.set(WINDUP, --warn);
            if (bluff && warn == trick.warn - 9) { // удав замах - і вже збоку
                bluff = false;
                dataTracker.set(WINDUP, 0);
                slide(t, 0.5);
                rest = 6;
                return;
            }
            if (trick == Trick.SHOT && far < 15) { // цілячись, пливе вбік: по такому важче влучити
                Vec3d out = getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize();
                go(new Vec3d(-out.z, 0, out.x).multiply(0.13 * circling));
            }
            if (trick == Trick.SNIPE && warn == trick.warn - 1) ShadowLogic.fx(this, Net.Fx.on(Net.FX_AIM, this, 0, 2, warn));
            if (warn == trick.lead) show();
            if (warn == 0) {
                mind.next();
                strike(w, t);
                mind.learns();
            }
            return;
        }
        if (rest > 0) rest--;
        if (!plan.isEmpty() && fainting(k)) { // поранений: не до зв'язки
            plan.clear();
            mind.breaks();
            winded = false;
            run = 0;
        }
        if (!plan.isEmpty()) { // зв'язка: дихати ніколи
            flows(t, far);
            return;
        }
        if (winded) { // остання крапля впала: стоїть і хапає повітря
            winded = false;
            run = 0;
            mind.tires(Wits.BREATH);
            dazed = kind() == Kind.GUARDIAN ? 22 : 32;
            rest = Math.max(rest, 20);
            ShadowLogic.sound(this, SoundEvents.ENTITY_PLAYER_BREATH, 0.7f);
            return;
        }
        if (evade(t, far)) return;
        if (wise() && ponders(w, t, k, far)) return;
        if (rest > 4 && Wits.level(this) > 0 && Wits.eats(t) && !crowded(w) && canSee(t)) { // їси просто в бою - він уже летить
            Trick punish = switch (k) {
                case STALKER -> Trick.POUNCE;
                case BRUTE -> Trick.CHARGE;
                case ARCHER -> Trick.SNIPE;
                default -> Trick.LEAP;
            };
            if (far >= punish.near && far <= punish.far) {
                Wits.notes(t, "eat");
                begin(punish);
                asked = true;
                return;
            }
        }
        if (k == Kind.ARCHER) {
            boolean sees = canSee(t);
            if (far < 4.2 && --stepIn <= 0 && level >= 12) { // притиснутий, він розтікається й виринає далеко
                Vec3d away = getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize();
                if (sink(w, t.getPos().add(away.rotateY((random.nextFloat() - 0.5f) * 2.2f).multiply(10)), t.getY(), 10)) {
                    stepIn = 130 + random.nextInt(60);
                    return;
                }
            }
            // Відходить недовго: хто наздогнав, той має право вдарити
            if (far < 6 && rest > 0 && age % 140 < 45) {
                Vec3d back = getPos().add(getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize().multiply(6));
                if (age % 6 == 0) getNavigation().startMovingTo(back.x, back.y, back.z, 0.95);
            } else if (far > 17 || !sees) {
                if (age % 8 == 0) getNavigation().startMovingTo(t, 1.05);
            } else if (rest > 0 || wise() && Sense.blocked(this, t, RiftShade.class)) circle(t, far, 0.8); // у спину своєму не стріляє
            else {
                getNavigation().stop();
                Trick next = pick(k, far);
                if (!combo(next, far)) begin(next);
                setCurrentHand(Hand.MAIN_HAND);
            }
            return;
        }
        if (k == Kind.STALKER && --stepIn <= 0 && far > 4 && far < 18 // крок крізь тінь за спину; калюжа видає місце
                && sink(w, t.getPos().add(Vec3d.fromPolar(0, t.getYaw() + 180 + random.nextInt(80) - 40).multiply(2.2)), t.getY(), 13)) {
            stepIn = 110 + random.nextInt(60);
            return;
        }
        if (rest <= 0 && (Math.abs(t.getY() - getY()) < 2.6 || wise() && k == Kind.BRUTE && mind.perched(t)) && canSee(t)) {
            Trick next = pick(k, far - t.getWidth() * 0.5);
            if (next != null && Math.abs(t.getY() - getY()) >= 2.6) next = Trick.ROCK; // до того, хто заліз на стовп, долетить брила
            if (next != null) {
                if (k != Kind.GUARDIAN && crowded(w)) { // водночас б'ють не більше двох: інші чекають своєї черги
                    rest = 6;
                    return;
                }
                if (!combo(next, far)) begin(next);
                return;
            }
        }
        if (k == Kind.BRUTE) guard(level >= 4 && far > 3 && far < 10 && rest < 30 && getHealth() > getMaxHealth() * 0.15f && (Limbs.mask(this) & Limbs.ARMS) == 0);
        double reach = (k == Kind.STALKER ? 2.5 : k == Kind.BRUTE ? 3.1 : 4.3) + t.getWidth() * 0.5;
        if (rest > 8 && far < (k == Kind.STALKER ? 7 : 5)) circle(t, far, k == Kind.STALKER ? 1.05 : 0.7); // не стовбичить, а обходить здобич
        else if (far > reach * 0.75) {
            // Переслідувач петляє, решта розходиться, щоб підійти з різних боків
            if (age % 6 == 0) {
                Vec3d in = t.getPos().subtract(getPos()).multiply(1, 0, 1).normalize(), side = new Vec3d(-in.z, 0, in.x);
                double off = k == Kind.STALKER ? (far > 5 ? 3.2 : 1.4) * ((age / 13 + getId()) % 2 == 0 ? 1 : -1) : far > 6 ? wing(w, t) * 3.4 : 0;
                Vec3d to = off == 0 ? t.getPos() : getPos().add(in.multiply(Math.min(5, far * 0.7))).add(side.multiply(off));
                if (off == 0 || !getNavigation().startMovingTo(to.x, t.getY(), to.z, k == Kind.STALKER ? 1.3 : guarded() ? 0.85 : 1.1)) getNavigation().startMovingTo(t, k == Kind.STALKER ? 1.25 : 1.1);
            }
        } else getNavigation().stop();
    }

    // ---- Розсуд ----

    /** Скільки ще ховається поранений; чи вже ховався; куди. */
    private int hides, seeks;
    private boolean hid;
    private Vec3d nook;

    private boolean wise() {
        return Wits.level(this) > 0 && level >= 6;
    }

    /** Уже пора рятуватися, і цього бою він ще не тікав. */
    private boolean fainting(Kind k) {
        return !hid && wise() && k != Kind.GUARDIAN && will == null && getHealth() < getMaxHealth() * 0.32f;
    }

    /** Чи ховається зараз: для перевірки й для громила, що стане перед ним. */
    public boolean hiding() {
        return hides > 0;
    }

    /** Що робити поміж ударами: сховатися пораненому, прикрити свого, не стояти під стрілою, шукати того, хто зник. true - рішення вже прийнято. */
    private boolean ponders(ServerWorld w, LivingEntity t, Kind k, double far) {
        int blind = mind.blind(t);
        if (hides > 0) {
            if (--hides == 0 || far < 3.2 && hides < 82 || nook == null) {
                // Не наздогнали: зникає зовсім, а потім вертається вже з іменем
                if (hides == 0 && far > 9 && nook != null && !canSee(t) && t instanceof ServerPlayerEntity p && random.nextInt(3) == 0 && Feud.fled(this, p)) {
                    vanish();
                    return true;
                }
                hides = 0;
                nook = null;
                rest = 0;
                return false;
            }
            guard(false);
            if (nook.squaredDistanceTo(getPos()) > 1.4) {
                if (age % 6 == 0) getNavigation().startMovingTo(nook.x, nook.y, nook.z, 1.45);
            } else {
                getNavigation().stop();
                if (age % 12 == 0 && getHealth() < getMaxHealth() * 0.55f) { // зализує рани: не дай йому часу
                    heal(getMaxHealth() * 0.03f);
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 0.8f, 2, 16));
                }
                if (age % 20 == 0 && canSee(t)) nook = Sense.cover(this, t, 4, 12);
            }
            return true;
        }
        if (fainting(k) && isOnGround()) {
            hid = true;
            boolean alone = w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(20), e -> e != this && e.isAlive()).isEmpty();
            nook = alone ? null : Sense.cover(this, t, 5, 13); // сам на сам ховатися нема за ким
            if (nook != null) {
                hides = 110;
                getNavigation().startMovingTo(nook.x, nook.y, nook.z, 1.45);
                ShadowLogic.sound(this, ModSounds.FLOW_IN, 1.4f);
                return true;
            }
        }
        if (k == Kind.BRUTE && far > 3.4) for (RiftShade s : w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(14), e -> e != this && e.isAlive() && e.hiding())) { // заступає пораненого собою
            Vec3d at = Sense.screen(s, t, 3);
            guard((Limbs.mask(this) & Limbs.ARMS) == 0);
            if (age % 6 == 0 && at.squaredDistanceTo(getPos()) > 1.5) getNavigation().startMovingTo(at.x, at.y, at.z, 1.15);
            return at.squaredDistanceTo(getPos()) > 1.5 || rest > 0;
        }
        if (Sense.aimed(this, t)) {
            if (k == Kind.STALKER && far > 5) stepIn = Math.min(stepIn, 8); // розтечеться, перш ніж стріла злетить
            if (k == Kind.BRUTE && far > 4) guard((Limbs.mask(this) & Limbs.ARMS) == 0);
            if (k == Kind.ARCHER && slip <= 0 && far > 6) {
                slip = 40;
                slide(t, 0.5);
                return true;
            }
        }
        if (k == Kind.STALKER && mind.perched(t) && far < 16 && --seeks <= 0) { // стовп не рятує: виринає просто поруч
            seeks = 70;
            for (int i = 0; i < 8; i++) if (sink(w, t.getPos().add(Vec3d.fromPolar(0, i * 45).multiply(1.1)), t.getY(), 15)) {
                stepIn = 120;
                return true;
            }
            nook = Sense.cover(this, t, 4, 12);
            if (nook != null) {
                hides = 60;
                return true;
            }
        }
        if (blind > 26 && blind < 170 && mind.seen() != null && far > 4) { // зник з очей: розходяться й шукають там, де бачили востаннє
            guard(false);
            if (age % 10 == 0) {
                double turn = getId() * 2.4 + blind * 0.02, r = Math.min(6, 0.8 + (blind - 26) * 0.07);
                Vec3d at = mind.seen().add(Math.cos(turn) * r, 0, Math.sin(turn) * r);
                getNavigation().startMovingTo(at.x, at.y, at.z, 1.1);
            }
            getLookControl().lookAt(getX() + Math.cos(age * 0.12 + getId()) * 6, getEyeY(), getZ() + Math.sin(age * 0.12 + getId()) * 6, 20, 20);
            return true;
        }
        return false;
    }

    private void go(Vec3d v) {
        setVelocity(v.x, getVelocity().y, v.z);
    }

    /** З якого боку заходити: перші двоє беруть краї, третій іде посередині. */
    private double wing(ServerWorld w, LivingEntity t) {
        int i = 0;
        for (RiftShade s : w.getEntitiesByClass(RiftShade.class, t.getBoundingBox().expand(14), e -> e != this && e.kind() != Kind.ARCHER)) if (s.getId() < getId()) i++;
        return i % 3 == 2 ? 0 : i % 3 == 0 ? 1 : -1;
    }

    /** Відскік убік: ліворуч чи праворуч - де вільно. */
    private void slide(LivingEntity t, double speed) {
        Vec3d in = t.getPos().subtract(getPos()).multiply(1, 0, 1).normalize(), side = new Vec3d(-in.z, 0, in.x);
        boolean right = random.nextBoolean();
        for (int i = 0; i < 2; i++, right = !right) {
            Vec3d go = side.multiply(right ? 1 : -1);
            if (!Fauna.clear(getWorld(), getX(), getY(), getZ(), Fauna.bearing(go.x, go.z), 2.4, false) || !Sense.safe(this, go, 3)) continue;
            setVelocity(go.x * speed * 1.7, 0.22, go.z * speed * 1.7);
            ShadowLogic.act(this, right ? Act.DASH_RIGHT : Act.DASH_LEFT);
            ShadowLogic.sound(this, ModSounds.WHOOSH, 1.5f);
            return;
        }
    }

    /** Побачив, що б'ють, - відскакує. Не щоразу й не двічі поспіль, тож замах навмання теж змусить його схибити. */
    private boolean evade(LivingEntity t, double far) {
        Kind k = kind();
        if (slip > 0 || k != Kind.STALKER && k != Kind.ARCHER || far > 4.4 || !isOnGround() || !(t instanceof ServerPlayerEntity p) || level < 5) return false;
        if (!p.handSwinging || p.handSwingTicks > 2) return false;
        Vec3d to = getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
        if (to.dotProduct(Vec3d.fromPolar(0, p.getYaw())) < 0.75) return false;
        slip = 24;
        if (random.nextFloat() > Math.min(0.42f, 0.16f + level * 0.009f)) return false;
        slip = 90 + random.nextInt(50);
        slide(p, 0.56);
        rest = Math.min(rest, 7);
        return true;
    }

    /** Зі спогаду нічого не винесеш. */
    void poor() {
        experiencePoints = 0;
    }

    /** Показати замах, що триватиме стільки тіків. */
    void warn(int ticks) {
        dataTracker.set(WINDUP, ticks);
    }

    /** Обрати прийом, що дістане з такої відстані; двічі поспіль той самий трапляється рідко. */
    private Trick pick(Kind k, double far) {
        asked = wish != null;
        if (wish != null) {
            Trick t = wish;
            wish = null;
            return t;
        }
        List<Trick> can = new ArrayList<>();
        for (Trick t : Trick.values()) if ((t != Trick.TOSS || ally() != null) && t.kind == k && level >= t.level && far >= t.near && far <= t.far) for (int i = 0; i < (t == trick ? 1 : t.often + 1); i++) can.add(t);
        if (getTarget() != null && Wits.level(this) > 0 && Wits.hides(getTarget())) { // сховався за щит: валять щит або заходять зі спини
            if (can.contains(Trick.CLAP)) can.addAll(List.of(Trick.CLAP, Trick.CLAP, Trick.CLAP, Trick.CLAP));
            if (can.contains(Trick.VAULT)) can.addAll(List.of(Trick.VAULT, Trick.VAULT, Trick.VAULT, Trick.VAULT));
        }
        return can.isEmpty() ? null : Sense.taste(mind, can, random);
    }

    /** Чи не почати з цього цілу зв'язку. Довкола засвітяться краплі: скільки ударів, стільки й крапель. */
    private boolean combo(Trick first, double far) {
        if (first == null || asked || after != null || level < 6 || random.nextFloat() > Wits.eager(this, Math.min(0.26f, 0.06f + level * 0.006f))) return false;
        List<Trick[]> can = new ArrayList<>();
        for (Trick[] c : COMBOS) if (c[0] == first && level >= c[c.length - 1].level) can.add(c);
        if (can.isEmpty()) return false;
        plays(can.get(random.nextInt(can.size())));
        LivingEntity t = getTarget();
        if (kind() == Kind.STALKER && t != null) for (RiftShade s : getWorld().getEntitiesByClass(RiftShade.class, t.getBoundingBox().expand(9), e -> e != this && e.kind() == Kind.STALKER && e.getTarget() == t && e.windup() == 0 && e.doing == 0 && e.plan.isEmpty() && e.dazed == 0)) {
            s.wish = Trick.VAULT; // напарник заходить зі спини тієї ж миті
            s.rest = 9;
            break;
        }
        return true;
    }

    private void plays(Trick[] c) {
        plan.clear();
        run = 0;
        mind.opens(c.length);
        for (int i = 1; i < c.length; i++) plan.add(c[i]);
        begin(c[0]);
        winded = true;
    }

    /** Скільки зв'язок знає цей рід: для перевірки. */
    public static int rows(Kind k) {
        int n = 0;
        for (Trick[] c : COMBOS) if (c[0].kind == k) n++;
        return n;
    }

    /** Посеред удару: перебивати його чужою волею не можна. */
    boolean acting() {
        return windup() > 0 || doing > 0 || stepping > 0 || !plan.isEmpty();
    }

    /** Що зараз коїться в голові: для перевірки. */
    public String plot() {
        return trick + " warn " + windup() + " doing " + doing + " rest " + rest + " dazed " + dazed + " plan " + plan + " winded " + winded + " stepping " + stepping + " after " + after;
    }

    public boolean gasps() {
        return mind.spent();
    }

    /** Замовити зв'язку за номером: для перевірки. */
    public void combo(int i) {
        List<Trick[]> mine = new ArrayList<>();
        for (Trick[] c : COMBOS) if (c[0].kind == kind()) mine.add(c);
        plays(mine.get(i % mine.size()));
    }

    /** Наступний удар зв'язки: коротший замах, а як здобич відбігла - щось, що її дістане. */
    private void flows(LivingEntity t, double far) {
        getNavigation().stop();
        face(t);
        if (rest > 6) rest = 6;
        if (rest > 0) return;
        Trick n = plan.poll();
        if (far < n.near || far > n.far + 1.5) {
            n = switch (kind()) {
                case STALKER -> far > 4 ? Trick.POUNCE : Trick.CLAW;
                case BRUTE -> far > 5 ? Trick.CHARGE : Trick.QUAKE;
                case ARCHER -> Trick.SHOT;
                default -> far > 4.9 ? Trick.LEAP : Trick.REAP;
            };
            if (far > n.far + 1.5) { // утік: зв'язка розпалась
                plan.clear();
                mind.breaks();
                winded = false;
                run = 0;
                return;
            }
        }
        begin(n);
        run++;
        bluff = false;
        dataTracker.set(WINDUP, Math.max(9, Math.round(n.warn * (Wits.level(this) > 1 ? 0.6f : 0.72f))));
        if (kind() == Kind.ARCHER) setCurrentHand(Hand.MAIN_HAND);
    }

    private void begin(Trick t) {
        if (t == null) return;
        if (getTarget() != null) mind.eyes(getTarget());
        mind.tries(t);
        trick = t;
        guard(false);
        pried = 0;
        bluff = !asked && after == null && level >= 12 && (kind() == Kind.STALKER || kind() == Kind.GUARDIAN) && t.warn >= 13 && random.nextInt(7) == 0;
        turn++;
        swing = 0;
        touched = false;
        dataTracker.set(WINDUP, t.warn);
        getNavigation().stop();
        ShadowLogic.sound(this, ModSounds.CHARGE, switch (kind()) {
            case STALKER -> 1.7f;
            case BRUTE -> 0.9f;
            case ARCHER -> 1.5f;
            default -> 0.7f;
        });
        if (t == Trick.QUAKE || t == Trick.SPIN) ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), t == Trick.SPIN ? 3.4f : 2.4f, 2, t.warn + 8));
    }

    /** Ходить довкола, тримаючи відстань, і час від часу міняє бік. */
    private void circle(LivingEntity t, double far, double speed) {
        if (random.nextInt(50) == 0) circling = -circling;
        if (age % 5 != 0) return;
        Vec3d out = getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize();
        double want = kind() == Kind.STALKER ? 4.6 : kind() == Kind.ARCHER ? Math.max(9, far) : 3.8;
        Vec3d to = t.getPos().add(out.rotateY(0.6f * circling).multiply(want));
        if (getWorld() instanceof ServerWorld w && kind() != Kind.ARCHER) { // тримаються якнайдалі одне від одного, тож здобич завжди в кільці
            for (RiftShade s : w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(3.4), e -> e != this && e.kind() != Kind.ARCHER)) {
                Vec3d off = getPos().subtract(s.getPos()).multiply(1, 0, 1);
                double d = Math.max(0.3, off.length());
                to = to.add(off.multiply(2.2 / (d * d)));
            }
        }
        getNavigation().startMovingTo(to.x, t.getY(), to.z, speed);
    }

    /** Розтектися й виринути в іншому місці; false - там не вміститься. */
    private boolean sink(ServerWorld w, Vec3d to, double y, int ticks) {
        Vec3d at = Skills.ground(w, to);
        if (Math.abs(at.y - y) >= 3 || !w.isSpaceEmpty(this, getBoundingBox().offset(at.subtract(getPos())))) return false;
        stepTo = at;
        stepping = ticks;
        getNavigation().stop();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.1f, 2, ticks + 17));
        return true;
    }

    /** Лучник без руки лука не натягне й кидається врукопаш. */
    private Kind fights() {
        Kind k = kind();
        return k == Kind.ARCHER && (Limbs.mask(this) & Limbs.ARMS) != 0 ? Kind.STALKER : k;
    }

    private boolean crowded(ServerWorld w) {
        int busy = 0;
        for (RiftShade s : w.getEntitiesByClass(RiftShade.class, getBoundingBox().expand(9), e -> e != this && e.kind() != Kind.ARCHER)) if (s.windup() > 0) busy++;
        return busy >= 1 + Math.max(1, Wits.level(this)) + Math.max(0, Wits.party(this, 24).size() - 1);
    }

    private LivingEntity choose(ServerWorld w) {
        if (getTarget() instanceof ServerPlayerEntity p && p.isAlive() && !p.isSpectator() && !p.isCreative() && p.getWorld() == w && (windup() > 0 || doing > 0 || !plan.isEmpty() || age % 30 != 0) && squaredDistanceTo(p) < 64 * 64) return p; // посеред удару не роздивляється
        return Wits.pick(this, 64, p -> { // коли вас кілька, на кожного хтось та знайдеться
            int n = 0;
            for (RiftShade s : w.getEntitiesByClass(RiftShade.class, p.getBoundingBox().expand(20), e -> e != this && e.getTarget() == p)) n++;
            return n;
        });
    }

    private void face(LivingEntity t) {
        face(t.getPos());
    }

    void face(Vec3d at) {
        Vec3d to = at.subtract(getPos());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    void pose(Skill pose) {
        Net.Cast cast = new Net.Cast(getId(), pose.ordinal());
        for (ServerPlayerEntity p : PlayerLookup.tracking(this)) ServerPlayNetworking.send(p, cast);
        ShadowLogic.sound(this, ModSounds.SWING, 0.7f);
    }

    /** Рух удару починається трохи раніше за саму шкоду. */
    private void show() {
        switch (trick) {
            case CLAW -> pose(turn % 2 == 0 ? Skill.BACKSTAB : Skill.ROT);
            case FIST -> pose(turn % 2 == 0 ? Skill.SLAM : Skill.BARRAGE);
            case QUAKE -> pose(Skill.SLAM);
            case ROCK -> pose(Skill.THROW);
            case REAP -> pose(turn % 3 == 2 ? Skill.REAPER : Skill.HARVEST);
            case SPIN -> pose(Skill.REAP);
            case FURROW -> pose(Skill.REAPER);
            case GRASP, GRAB -> pose(Skill.SOUL_PULL);
            case PIN -> {
            }
            case TOSS -> pose(Skill.THROW);
            case HURL, NOOSE -> pose(Skill.HARVEST);
            case HEELS -> pose(Skill.MIRE);
            case RAKE -> pose(Skill.SLAM);
            default -> {
            }
        }
    }

    private float power() {
        return (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * (run > 0 ? 0.8f : 1);
    }

    /** Поранений вартовий лютішає: перепочиває вдвічі менше. */
    private int rests() {
        return Wits.rest(this, Math.round((trick.rest + random.nextInt(12)) * (kind() == Kind.GUARDIAN && getHealth() < getMaxHealth() * 0.5f ? 0.55f : 1)));
    }

    private void strike(ServerWorld w, LivingEntity t) {
        rest = rests();
        Vec3d look = Vec3d.fromPolar(0, getYaw()), to = t.getPos().subtract(getPos()).multiply(1, 0, 1);
        double far = to.length();
        switch (trick) {
            case CLAW -> {
                hurt(t, 3.0, 0.2, 1, 0.35);
                if (!chain(Trick.VAULT, far) && random.nextInt(5) < 2) hop();
            }
            case DART -> { // крізь здобич і далі, калюжею по землі
                course = mind.aim(t, 4).subtract(getPos()).multiply(1, 0, 1).normalize();
                doing = 10;
                ShadowLogic.act(this, Act.HIT_DASH);
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1.7f);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 0.8f, 2, 11));
            }
            case CLAP -> { // долоні сходяться: хто сховався за щит, того вмить без щита
                pose(Skill.SOUL_PULL);
                Vec3d at = getPos().add(look.multiply(1.6));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, at.add(0, 1.2, 0), 2.2f, 2, 12));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at, 4.6f, 2, 12));
                ShadowLogic.sound(this, ModSounds.SLAM, 1.3f);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 5.2)) {
                    Vec3d in = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    if (in.length() > 5 || in.lengthSquared() > 0.4 && in.normalize().dotProduct(look) < 0.25) continue;
                    if (p.isBlocking()) {
                        p.disableShield();
                        ShadowLogic.sound(p, SoundEvents.ITEM_SHIELD_BREAK, 0.9f);
                    }
                    blow(p, 0.7f, getPos(), 1.2);
                }
            }
            case PIN -> { // стріла прибиває до землі твою тінь
                clearActiveItem();
                Vec3d at = Skills.ground(w, mind.aim(t, 13));
                ShadowBolt b = new ShadowBolt(this, w, 0, 0);
                Vec3d go = at.add(0, 0.1, 0).subtract(getEyePos());
                b.setVelocity(go.normalize().multiply(Math.max(0.7, go.length() / 11)));
                w.spawnEntity(b);
                ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.6f);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 1.5f, 2, 30));
                ShadowTasks.run(i -> {
                    if (isRemoved() || !isAlive()) return false;
                    if (i < 13) return true;
                    b.discard();
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, at, 0.9f, 2, 26));
                    ShadowLogic.sound(this, ModSounds.BIND, 1.3f);
                    for (ServerPlayerEntity p : Blows.prey(w, at, 3)) if (p.getPos().subtract(at).horizontalLength() < 1.6 && Math.abs(p.getY() - at.y) < 1.2 && w.getTime() > ShadowData.get(p).dodgeUntil && blow(p, 0.35f, at, 0)) {
                        p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(ModEffects.BOUND, 28), this);
                        ShadowLogic.fx(p, new Net.Fx(Net.FX_BIND, p.getId(), at.x, at.y, at.z, 0, 2, 28));
                    }
                    return false;
                });
            }
            case FLURRY -> {
                doing = 17;
                rest += 6;
            }
            case POUNCE -> { // падає туди, де гравець буде, а не де був
                Vec3d aim = mind.aim(t, 6).subtract(getPos()).multiply(1, 0, 1);
                setVelocity(aim.x * 0.165, 0.44, aim.z * 0.165);
                doing = 20;
                ShadowLogic.act(this, Act.HIT_DASH);
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1.4f);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1, 2, 12));
            }
            case VAULT -> { // перестрибує здобич і бʼє вже зі спини
                Vec3d over = t.getPos().add(to.normalize().multiply(2.3)).subtract(getPos());
                setVelocity(over.x * 0.135, 0.62, over.z * 0.135);
                doing = 26;
                ShadowLogic.act(this, Act.WALL_JUMP);
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1.2f);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 0.9f, 2, 14));
            }
            case TOSS -> {
                RiftShade a = ally();
                if (a == null) break;
                a.refreshPositionAndAngles(getX() + look.x * 0.4, getY() + getHeight() + 0.1, getZ() + look.z * 0.4, getYaw(), 0);
                a.thrown(t);
                ShadowLogic.sound(this, SoundEvents.ENTITY_RAVAGER_ROAR, 1.5f);
            }
            case GRAB -> {
                if (far < 3.2 && Math.abs(t.getY() - getY()) < 1.8 && to.normalize().dotProduct(look) > 0.2 && blow(t, 0.4f, getPos(), 0)) {
                    doing = 26;
                    ShadowLogic.sound(this, ModSounds.BIND, 0.7f);
                } else dazed = 14; // схопив саме повітря
            }
            case GLIDE -> {
                doing = 38;
                if (random.nextBoolean()) circling = -circling;
            }
            case HURL -> { // коса летить уперед серпом і вертається тією ж дорогою
                Vec3d from = getPos().add(look.multiply(0.8));
                float yaw = getYaw();
                int fly = 15;
                Blows.crescent(this, from, yaw, 2.1f, fly, 2, e -> blow(e, 0.95f, from, 0.4));
                Vec3d end = from.add(look.multiply(fly * Skills.WAVE_SPEED));
                ShadowTasks.run(i -> {
                    if (isRemoved() || !isAlive()) return false;
                    if (i < fly + 9) return true;
                    Vec3d back = getPos().subtract(end).multiply(1, 0, 1);
                    Blows.crescent(this, end, Fauna.bearing(back.x, back.z), 2.1f, (int) Math.min(26, back.length() / Skills.WAVE_SPEED), 2, e -> blow(e, 0.6f, end, 0.4));
                    return false;
                });
            }
            case FADE -> { // стікає в калюжу й виринає за спиною вже із замахом
                after = Trick.REAP;
                if (!sink(w, t.getPos().add(Vec3d.fromPolar(0, t.getYaw() + 180 + random.nextInt(70) - 35).multiply(3)), t.getY(), 16)) {
                    after = null;
                    rest = 6;
                } else ShadowLogic.puddle(this, 1.5f, 26);
            }
            case FIST -> {
                hurt(t, 4.0, -0.1, 1, 1.1);
                chain(Trick.QUAKE, far);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(look.multiply(1.2)), 3.4f, 2, 13));
                ShadowLogic.sound(this, ModSounds.SLAM, 0.9f);
            }
            case QUAKE -> {
                Vec3d at = getPos();
                hurt(t, 2.6, -2, 1, 1);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, at, 1.8f, 2, 16));
                Blows.quake(this, at, 8.5f, 20, 2, e -> blow(e, 0.85f, at, 0.9));
            }
            case CHARGE -> {
                course = look;
                doing = 24;
                ShadowLogic.act(this, Act.HIT_RUN);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.6f, 2, 24));
                ShadowLogic.sound(this, SoundEvents.ENTITY_RAVAGER_ROAR, 1.3f);
            }
            case ROCK -> {
                Vec3d at = Skills.ground(w, mind.aim(t, 12));
                Blows.lump(this, at, 2.2f, 2, e -> blow(e, 1.05f, at, 0.8));
            }
            case HEELS -> { // калюжа біжить слідом за здобиччю
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1.5f, 2, 30));
                if (t instanceof ServerPlayerEntity p) Blows.heels(this, p, 4 + (level > 20 ? 2 : 0), 8, 1.2f, 2, e -> blow(e, 0.7f, e.getPos(), 0));
            }
            case RAKE -> {
                Vec3d at = getPos();
                hurt(t, 2.6, 0, 1, 1);
                ShadowLogic.sound(this, ModSounds.SLAM, 0.8f);
                Blows.rake(this, at, getYaw(), level > 20 ? 5 : 3, level > 20 ? 24 : 30, 8, 2, e -> blow(e, 0.9f, at, 0.7));
            }
            case CROSS -> { // стріли лягають хрестом, а він ще й повертається
                clearActiveItem();
                Vec3d mid = Skills.ground(w, mind.aim(t, 12));
                double turned = random.nextDouble() * Math.PI;
                List<Vec3d> spots = new ArrayList<>();
                for (int i = 0; i <= 3; i++) for (int k = 0; k < (i == 0 ? 1 : 4); k++) {
                    double a = turned + k * Math.PI / 2 + i * 0.13;
                    spots.add(Skills.ground(w, mid.add(Math.cos(a) * i * 1.9, 0.6, Math.sin(a) * i * 1.9)));
                }
                ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.6f);
                Blows.rain(this, spots, 20, power() * 0.8f, 2, null);
            }
            case NOOSE -> Blows.noose(this, Skills.ground(w, t.getPos().add(0, 0.5, 0)), 7.5f, random.nextInt(360), 140, 10, 26, 0xC48CFF, e -> blow(e, 0.95f, getPos(), 0.3));
            case SHOT -> shoot(w, t, 0, 1.9f, 1);
            case FAN -> {
                for (int i = -2; i <= 2; i++) shoot(w, t, i * 9, 1.8f, 0.7f);
            }
            case SNIPE -> {
                ShadowBolt b = new ShadowBolt(this, w, power() * 1.9f, 0);
                b.setHeavy(true);
                b.setVelocity(Vec3d.fromPolar(getPitch(), getYaw()).multiply(3.4));
                w.spawnEntity(b);
                clearActiveItem();
                ShadowLogic.sound(this, ModSounds.BURST, 1.4f);
            }
            case RAIN -> {
                clearActiveItem();
                List<Vec3d> spots = new ArrayList<>();
                Vec3d lead = mind.aim(t, 14);
                for (int i = 0; i < 6; i++) {
                    double a = random.nextDouble() * Math.PI * 2, r = i == 0 ? 0 : 1.9 + random.nextDouble() * 2.6;
                    spots.add(Skills.ground(w, (i == 1 ? lead : t.getPos()).add(Math.cos(a) * r * (i == 1 ? 0 : 1), 0, Math.sin(a) * r * (i == 1 ? 0 : 1))));
                }
                for (int i = 0; i < 3; i++) { // стріли справді йдуть угору
                    ShadowBolt up = new ShadowBolt(this, w, 0, 0);
                    up.setVelocity(look.x * 0.2 + (i - 1) * 0.1, 2.2, look.z * 0.2);
                    w.spawnEntity(up);
                    ShadowTasks.run(j -> {
                        if (j < 9) return true;
                        up.discard();
                        return false;
                    });
                }
                ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.7f);
                Blows.rain(this, spots, 24, power() * 0.9f, 2, null);
            }
            case REAP -> {
                hurt(t, 5.4, -0.3, swing == 0 ? 1 : 0.6f, 0.8);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_SLASH, this, (float) Math.toRadians(getYaw()), 2, 9));
                ShadowLogic.sound(this, ModSounds.WHOOSH, 0.6f);
                if (plan.isEmpty() && turn % 3 != 0 && random.nextInt(5) < 2 && far < 6) { // одразу другий мах
                    turn++;
                    swing++;
                    dataTracker.set(WINDUP, 11);
                }
            }
            case SPIN -> doing = 27;
            case FURROW -> {
                Set<LivingEntity> done = new HashSet<>();
                Vec3d from = getPos();
                int side = level >= 20 || getHealth() < getMaxHealth() * 0.5f ? 1 : 0;
                for (int i = -side; i <= side; i++) Blows.furrow(this, from, getYaw() + i * 26, 9, 1.55, 1, 2, done, e -> {
                    blow(e, 0.85f, from, 0.2);
                    e.addVelocity(0, 0.5, 0);
                    e.velocityModified = true;
                });
                ShadowLogic.sound(this, ModSounds.SLAM, 0.8f);
            }
            case LEAP -> {
                doing = 34;
                rest = 30;
                setVelocity(to.x * 0.085, 0.85, to.z * 0.085);
                ShadowLogic.act(this, Act.MORPH_SWORD);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.4f, 2, 22));
            }
            case GRASP -> {
                Vec3d at = Skills.ground(w, mind.aim(t, 8));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 2.1f, 2, 34));
                ShadowTasks.run(i -> {
                    if (isRemoved() || !isAlive()) return false;
                    if (i < 18) return true;
                    for (ServerPlayerEntity p : Blows.prey(w, at, 4)) if (p.getPos().subtract(at).horizontalLength() < 2.2 && p.getY() - at.y < 1 && blow(p, 0.35f, at, 0)) {
                        seize(p);
                        if (!Wits.many(this)) continue;
                        ServerPlayerEntity o = null; // схопив одного - жбурне в іншого
                        for (ServerPlayerEntity q : Wits.party(this, 18)) if (q != p && (o == null || q.squaredDistanceTo(p) < o.squaredDistanceTo(p))) o = q;
                        if (o == null) continue;
                        ServerPlayerEntity other = o;
                        ShadowTasks.run(j -> {
                            if (!isAlive() || !p.isAlive() || !other.isAlive()) return false;
                            if (j < 14) return true;
                            p.removeStatusEffect(ModEffects.BOUND);
                            pose(Skill.THROW);
                            ShadowLogic.say(p, "blind_flung");
                            Blows.toss(this, p, other, power() * 0.7f);
                            return false;
                        });
                    }
                    return false;
                });
            }
        }
    }

    /** Одразу за цим - інше: чим глибший розлом, тим частіше удари йдуть звʼязкою. */
    private boolean chain(Trick next, double far) {
        if (wish != null || !plan.isEmpty() || level < next.level || far > next.far || random.nextFloat() > Math.min(0.5f, 0.15f + level * 0.009f)) return false;
        wish = next;
        rest = 5;
        return true;
    }

    /** Кого з переслідувачів можна підкинути. */
    private RiftShade ally() {
        for (RiftShade s : getWorld().getEntitiesByClass(RiftShade.class, getBoundingBox().expand(5), e -> e != this && e.kind() == Kind.STALKER && e.isAlive() && e.windup() == 0 && e.doing == 0 && e.stepping == 0 && e.dazed == 0 && e.will == null)) return s;
        return null;
    }

    /** Громило жбурнув: летить кігтями вперед. */
    private void thrown(LivingEntity t) {
        trick = Trick.POUNCE;
        touched = false;
        doing = 26;
        rest = 30;
        getNavigation().stop();
        Vec3d aim = Blows.ahead(t, 9).subtract(getPos()).multiply(1, 0, 1);
        setVelocity(aim.x * 0.115, 0.42, aim.z * 0.115);
        velocityDirty = true;
        ShadowLogic.act(this, Act.HIT_DASH);
        ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.2f, 2, 16));
        ShadowLogic.sound(this, ModSounds.WHOOSH, 1.1f);
    }

    private void shoot(ServerWorld w, LivingEntity t, float aside, float speed, float part) {
        clearActiveItem();
        Vec3d at = t.getPos().add(0, t.getHeight() * 0.62, 0).add(Blows.ahead(t, 1).subtract(t.getPos()).multiply(distanceTo(t) * 0.35)), to = at.subtract(getEyePos());
        ShadowBolt b = new ShadowBolt(this, w, power() * part, 0);
        b.setVelocity(to.normalize().add(0, 0.004 * to.length(), 0).rotateY((float) Math.toRadians(aside)).multiply(speed));
        w.spawnEntity(b);
        ShadowLogic.sound(this, SoundEvents.ENTITY_ARROW_SHOOT, 0.8f);
    }

    /** Відскок назад після удару: наступним буде стрибок. */
    private void hop() {
        Vec3d back = Vec3d.fromPolar(0, getYaw()).multiply(-0.72);
        setVelocity(back.x, 0.32, back.z);
        ShadowLogic.act(this, Act.DASH_BACK);
        rest = 12;
    }

    /** Щупальця тримають гравця й тягнуть до вартового. */
    private void seize(ServerPlayerEntity p) {
        ShadowLogic.fx(p, new Net.Fx(Net.FX_BIND, p.getId(), getX(), getY() + 1, getZ(), 0, 0, 24));
        ShadowLogic.sound(p, ModSounds.BIND, 0.8f);
        rest = Math.min(rest, 16);
        ShadowTasks.run(i -> {
            if (!isAlive() || !p.isAlive() || p.getWorld() != getWorld() || getWorld().getTime() < ShadowData.get(p).dodgeUntil) return false; // перекат звільняє
            Vec3d way = getPos().subtract(p.getPos()).multiply(1, 0, 1);
            if (way.length() < 2.6) return false;
            way = way.normalize().multiply(0.34);
            p.setVelocity(way.x, Math.min(0.1, p.getVelocity().y), way.z);
            p.velocityModified = true;
            return i < 20;
        });
    }

    /** Прийом триває: серія кігтів, політ, таран чи вихор. */
    private void act(ServerWorld w, LivingEntity t) {
        doing--;
        fallDistance = 0;
        Vec3d to = t.getPos().subtract(getPos()).multiply(1, 0, 1);
        double far = to.length();
        switch (trick) {
            case DART -> {
                setVelocity(course.x * 1.02, getVelocity().y, course.z * 1.02);
                setYaw((float) Math.toDegrees(Math.atan2(-course.x, course.z)));
                bodyYaw = headYaw = getYaw();
                if (!touched && far < 1.6 && Math.abs(t.getY() - getY()) < 1.8) {
                    touched = true;
                    blow(t, 0.8f, getPos().subtract(course), 0.25);
                    ShadowLogic.fx(t, Net.Fx.on(Net.FX_SLASH, t, (float) Math.toRadians(getYaw()), 2, 8));
                    ShadowLogic.sound(this, ModSounds.CUT, 1.3f);
                }
                if (horizontalCollision || wise() && !Sense.safe(getWorld(), getPos().add(course.multiply(1.8)))) doing = 0;
                if (doing == 0) setVelocity(getVelocity().multiply(0.2, 1, 0.2));
            }
            case FLURRY -> {
                face(t);
                if (doing % 6 == 3) pose(doing > 12 ? Skill.ROT : doing > 6 ? Skill.BACKSTAB : Skill.DANCE);
                if (doing % 6 == 1) {
                    if (far > 1.6) setVelocity(to.normalize().multiply(0.42).add(0, 0.05, 0));
                    hurt(t, 3.1, 0.1, 0.62f, 0.12);
                }
                if (doing == 0 && random.nextInt(2) == 0) hop();
            }
            case POUNCE -> {
                if (!touched && far < 1.7 && Math.abs(t.getY() - getY()) < 1.9) {
                    touched = true;
                    blow(t, 1.15f, getPos(), 0.6);
                    setVelocity(getVelocity().multiply(-0.25, 0.6, -0.25));
                    doing = Math.min(doing, 5);
                } else if (isOnGround() && doing < 16) {
                    doing = 0;
                    if (!touched) { // промахнувся: мить на ногах не стоїть
                        dazed = 16;
                        ShadowLogic.puff(this, 6);
                    }
                }
            }
            case VAULT -> {
                if (!touched && isOnGround() && doing < 20) {
                    touched = true;
                    doing = 7;
                    face(t);
                    pose(Skill.BACKSTAB);
                } else if (touched && doing == 1) hurt(t, 3.2, -0.1, 1.05f, 0.4);
            }
            case GRAB -> {
                if (!(t instanceof ServerPlayerEntity p) || !p.isAlive() || w.getTime() < ShadowData.get(p).dodgeUntil || pried >= 2 || far > 5) { // вирвався
                    doing = 0;
                    dazed = 22;
                    return;
                }
                getNavigation().stop();
                face(t);
                Vec3d hold = getPos().add(Vec3d.fromPolar(0, getYaw()).multiply(1.35)).add(0, doing > 9 ? 0.9 : 0.4, 0).subtract(p.getPos());
                p.setVelocity(hold.multiply(0.35));
                p.velocityModified = true;
                p.fallDistance = 0;
                if (doing == 9) pose(Skill.SLAM);
                if (doing == 4) { // об землю
                    doing = 0;
                    blow(p, 1.25f, getPos(), 0);
                    Vec3d go = Vec3d.fromPolar(0, getYaw());
                    p.setVelocity(go.x * 0.75, 0.28, go.z * 0.75);
                    p.velocityModified = true;
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, p.getPos(), 3.2f, 2, 13));
                    ShadowLogic.sound(this, ModSounds.SLAM, 0.8f);
                }
            }
            case GLIDE -> { // ковзає дугою довкола й шле стрілу за стрілою
                face(t);
                Vec3d out = to.normalize().multiply(-1), side = new Vec3d(-out.z, 0, out.x).multiply(circling);
                Vec3d go = side.multiply(0.33).add(out.multiply(far < 7 ? 0.1 : -0.05));
                if (Fauna.clear(w, getX(), getY(), getZ(), Fauna.bearing(go.x, go.z), 1.6, false)) go(go);
                else circling = -circling;
                if (doing % 11 == 8) setCurrentHand(Hand.MAIN_HAND);
                if (doing % 11 == 1) shoot(w, t, 0, 1.75f, 0.55f);
            }
            case CHARGE -> {
                setVelocity(course.x * 0.62, getVelocity().y, course.z * 0.62);
                setYaw((float) Math.toDegrees(Math.atan2(-course.x, course.z)));
                bodyYaw = headYaw = getYaw();
                if (doing % 5 == 0) ShadowLogic.sound(this, ModSounds.SPLAT, 0.6f);
                if (!touched && far < 2 && Math.abs(t.getY() - getY()) < 2.2) {
                    touched = true;
                    blow(t, 1.3f, getPos().subtract(course), 1.7);
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, t.getPos().add(0, 1, 0), 1.8f, 2, 11));
                    ShadowLogic.sound(this, ModSounds.SLAM, 1);
                    doing = Math.min(doing, 6);
                }
                if (wise() && !Sense.safe(getWorld(), getPos().add(course.multiply(2)))) { // перед прірвою гальмує
                    doing = 0;
                    setVelocity(getVelocity().multiply(0.1, 1, 0.1));
                } else if (horizontalCollision && doing < 21) { // влетів у стіну: стоїть приголомшений
                    doing = 0;
                    dazed = 46;
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 3, 2, 12));
                    ShadowLogic.sound(this, ModSounds.SLAM, 0.7f);
                    ShadowLogic.puff(this, 16);
                }
                if (doing == 0) setVelocity(Vec3d.ZERO);
            }
            case SPIN -> { // вихор іде слідом: рятує відстань
                face(t);
                if (far > 1.2) setVelocity(to.normalize().multiply(0.19).add(0, getVelocity().y, 0));
                if (doing % 8 == 2) {
                    ShadowLogic.fx(this, Net.Fx.on(Net.FX_SLASH, this, (float) Math.toRadians(getYaw()), 2, 9));
                    ShadowLogic.sound(this, ModSounds.WHOOSH, 0.8f);
                    hurt(t, 4.6, -2, 0.55f, 0.5);
                    if (doing > 8) pose(Skill.REAP);
                }
            }
            case LEAP -> {
                if (doing > 28 || !isOnGround() && doing > 0) return;
                doing = 0;
                rest = 30;
                Vec3d at = getPos();
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_SPIKES, at, 3.4f, 2, 20));
                hurt(t, 3.9, -2, 1.15f, 1);
                Blows.quake(this, at, 7, 17, 2, e -> blow(e, 0.6f, at, 0.7));
            }
            default -> doing = 0;
        }
    }

    /** Удар, що вже влучив: шкода й поштовх від точки from. */
    boolean blow(LivingEntity t, float part, Vec3d from, double knock) {
        if (!t.damage(getDamageSources().mobAttack(this), power() * part)) return false;
        if (knock > 0) t.takeKnockback(knock, from.x - t.getX(), from.z - t.getZ());
        return true;
    }

    private void hurt(LivingEntity t, double radius, double dot, float power, double knock) {
        Vec3d to = t.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (to.length() > radius || Math.abs(t.getY() - getY()) > 2.8) return;
        if (to.lengthSquared() > 0.3 && to.normalize().dotProduct(Vec3d.fromPolar(0, getYaw())) < dot) return;
        if (t.damage(getDamageSources().mobAttack(this), power() * power)) t.takeKnockback(knock, getX() - t.getX(), getZ() - t.getZ());
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.getAttacker() instanceof RiftShade) return false; // удар гравця гра спершу приміряє в себе на екрані
        if (eternal) {
            if (source.getAttacker() != null && age % 4 == 0) ShadowLogic.sound(this, ModSounds.PARRY, 0.6f);
            return false;
        }
        if (guarded() && source.getAttacker() instanceof LivingEntity by && !source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL)) {
            Vec3d to = by.getPos().subtract(getPos()).multiply(1, 0, 1).normalize();
            if (to.dotProduct(Vec3d.fromPolar(0, bodyYaw)) > 0.35) { // удар прийшовся на руки; третій поспіль розведе їх
                amount *= 0.35f;
                ShadowLogic.sound(this, ModSounds.PARRY, 0.7f);
                Vec3d f = Vec3d.fromPolar(0, bodyYaw);
                ShadowLogic.fx(this, new Net.Fx(Net.FX_PARRY, 0, getX() + f.x * 0.7, getEyeY() - 0.2, getZ() + f.z * 0.7, bodyYaw, 2, 10));
                if (++braced >= 3) stagger(34);
            }
        }
        if (doing > 0 && trick == Trick.GRAB) pried++;
        if (hides > 0 && source.getAttacker() instanceof ServerPlayerEntity) hides = 1; // знайшли: далі ховатися марно
        return super.damage(source, mind.hurts(amount));
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (!byPlayer || will != null) return;
        if (kind() == Kind.GUARDIAN || random.nextFloat() < 0.04f) dropStack(new ItemStack(ModItems.CORE));
        if (random.nextFloat() < (kind() == Kind.GUARDIAN ? 0.3f : 0.03f)) dropStack(new ItemStack(ModItems.PAGE));
        if (attackingPlayer instanceof ServerPlayerEntity p) Lore.fell(p, kind());
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }
}
