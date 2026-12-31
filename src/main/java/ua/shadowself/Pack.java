package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Зграя: тіні-охоронці тримають стрій, беруть ворога в кільце, де останньою ланкою є сам гравець,
 * і б'ють у ту саму мить, коли його зброя торкається цілі.
 */
public final class Pack {
    /** Клин б'є сильніше, кільце закриває від ударів, півмісяць хапає тих, хто йде назустріч. */
    public enum Formation {
        WEDGE, RING, CRESCENT;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Order {FOLLOW, HUNT, HOLD}

    /** Далі від власника зграя не полює, а в кільці стоять щонайбільше стільки. */
    private static final double LEASH = 44;
    private static final int CLAWS = 8;

    private Order order = Order.FOLLOW;
    private LivingEntity prey;
    private Vec3d hold, last, trail = Vec3d.ZERO;
    private float heading;
    private long struckAt = -100, tauntAt = -200;
    private boolean closed;
    private int ringed, whirl;
    private long featAt = -100, groupAt = -200;
    /** Прийом на замовлення: для перевірки в грі. */
    private Feats.Group wish;

    public void wish(String name) {
        wish = Feats.Group.valueOf(name);
    }
    private float ringTurn;
    private Vec3d preyAt;
    /** Скільки разів тіні вдарили разом із гравцем і скільки їх було останнього разу: для перевірки в грі. */
    public int together, joined;

    public Order order() {
        return order;
    }

    public LivingEntity prey() {
        return prey;
    }

    public boolean closed() {
        return closed;
    }

    void reset() {
        order = Order.FOLLOW;
        prey = null;
        hold = last = null;
        closed = false;
    }

    static Formation formation(ShadowData d) {
        return Formation.values()[(d.awakened >> 24 & 3) % 3];
    }

    private static List<ShadowEntity> team(ShadowData d) {
        List<ShadowEntity> list = new ArrayList<>();
        for (ShadowEntity s : d.shadows) if (s.mode == ShadowEntity.Mode.GUARD && !s.isRemoved()) list.add(s);
        return list;
    }

    // ---- Щотіку ----

    void tick(ServerPlayerEntity p, ShadowData d) {
        List<ShadowEntity> team = team(d), all = List.copyOf(team);
        d.set(ShadowData.PACK, !team.isEmpty());
        if (team.isEmpty()) {
            reset();
            return;
        }
        Entity body = p.getRootVehicle();
        Vec3d at = body.getPos(), moved = last == null || last.squaredDistanceTo(at) > 16 ? Vec3d.ZERO : at.subtract(last);
        last = at;
        trail = trail.lerp(moved, 0.4);
        // Стрій повертається за власником плавно, а не смикається за кожним рухом миші
        float off = MathHelper.wrapDegrees(p.getYaw() - heading);
        if (trail.horizontalLength() > 0.05 || Math.abs(off) > 55) heading += MathHelper.clamp(off * 0.2f, -11, 11);

        Formation form = formation(d);
        choose(p, d, form);
        double pace = Math.max(d.shadowSpeed(), trail.length() * 1.3 + 0.1);
        boolean fuse = minds(p, all, pace); // хто вже має свою справу, той у строю не стоїть
        team.removeIf(s -> own.contains(s));
        if (prey != null && !team.isEmpty()) surround(p, d, team, pace);
        else if (prey == null) {
            closed = false;
            Vec3d base = order == Order.HOLD && hold != null ? hold : at;
            double wide = body == p ? 1 : 1.3;
            for (int i = 0; i < team.size(); i++) {
                ShadowEntity s = team.get(i);
                float[] yaw = new float[1];
                Vec3d spot = spot(form, i, team.size(), heading, wide, yaw, p.age);
                s.march(floor(p.getServerWorld(), base.add(spot), base.y, s), yaw[0], pace);
            }
        }
        if (fuse) return;
        team = all;
        feats(p, d, team);
        // Поодинокі удари між спільними
        for (ShadowEntity s : team) {
            LivingEntity t = prey != null ? prey : nearest(p, s.getPos(), 3);
            if (t != null && s.rested() && !s.dashing() && s.distanceTo(t) < 3 + t.getWidth() / 2) strike(p, d, s, t, 0, 0.75f, 1);
        }
    }

    /** Поміж звичайних ударів тіні показують, що вміють: кожна своє, а замкнене коло - разом. */
    private void feats(ServerPlayerEntity p, ShadowData d, List<ShadowEntity> team) {
        if (whirl > 0) whirl--;
        if (prey == null || !prey.isAlive()) return;
        long now = p.getWorld().getTime();
        if (closed && whirl == 0 && (now - groupAt > 150 || wish != null) && d.level >= 16) {
            List<ShadowEntity> ring = new ArrayList<>();
            for (ShadowEntity s : team) if (s.ready() && !s.dashing() && s.distanceTo(prey) < 5 + prey.getWidth() / 2 && ring.size() < CLAWS) ring.add(s);
            Feats.Group g = wish != null ? wish : Feats.Group.values()[p.getRandom().nextInt(Feats.Group.values().length)];
            if (ring.size() >= (g == Feats.Group.SCISSORS ? 2 : 3)) {
                wish = null;
                groupAt = featAt = now;
                int lasts = Feats.perform(p, d, ring, prey, g);
                if (g == Feats.Group.CAROUSEL) whirl = lasts;
                for (ShadowEntity s : ring) s.rest(lasts);
                return;
            }
        }
        if (whirl > 0 || now - featAt < 12) return;
        for (ShadowEntity s : team) {
            if (s.featRest > 0 || !s.rested() || s.dashing() || !Feats.perform(p, d, s, prey, team.size())) continue;
            featAt = now;
            s.featRest = 90 + p.getRandom().nextInt(70);
            s.rest(26);
            return;
        }
    }

    /** Наскільки цей зараз небезпечний: стрілець, той, хто впритул, і той, кого вже майже добито. */
    private static double threat(ServerPlayerEntity p, LivingEntity e) {
        double v = 10 - 0.5 * Math.min(12, e.distanceTo(p)) + 4 * (1 - e.getHealth() / e.getMaxHealth());
        if (e.getMainHandStack().getItem() instanceof net.minecraft.item.RangedWeaponItem || e instanceof net.minecraft.entity.ai.RangedAttackMob) v += 4;
        if (e instanceof net.minecraft.entity.mob.CreeperEntity) v -= 3; // до цього тіні впритул не лізуть
        return Math.max(0.1, v);
    }

    /** Власний розум кожної: відступити від вибуху, стати між пораненим господарем і тим, хто на нього йде. */
    private final java.util.Set<ShadowEntity> own = new java.util.HashSet<>();

    private boolean minds(ServerPlayerEntity p, List<ShadowEntity> team, double pace) {
        own.clear();
        net.minecraft.entity.mob.CreeperEntity bomb = null;
        for (net.minecraft.entity.mob.CreeperEntity c : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.CreeperEntity.class, p.getBoundingBox().expand(12, 5, 12), c -> c.isAlive() && (c.getFuseSpeed() > 0 || c.isIgnited()))) bomb = c;
        if (bomb != null) {
            for (ShadowEntity s : team) {
                Vec3d off = s.getPos().subtract(bomb.getPos()).multiply(1, 0, 1);
                if (off.length() > 5.5) continue;
                Vec3d at = bomb.getPos().add((off.lengthSquared() < 0.01 ? new Vec3d(1, 0, 0) : off.normalize()).multiply(6.5));
                own.add(s);
                s.march(floor(p.getServerWorld(), at, p.getY(), s), s.getYaw(), pace * 2.6);
            }
            if (bomb.squaredDistanceTo(p) < 25 && p.age - warned > 200) {
                warned = p.age;
                ShadowLogic.speak(p, "pack_bomb", ShadowSelf.VIOLET);
            }
            return true;
        }
        if (p.getHealth() > p.getMaxHealth() * 0.35f || team.size() < 2) return false;
        LivingEntity by = p.getAttacker() != null && p.getAttacker().isAlive() && p.getAttacker().squaredDistanceTo(p) < 100 ? p.getAttacker() : prey;
        if (by == null) return false;
        for (int i = 0; i < Math.min(2, team.size() - 1); i++) { // двоє затуляють, решта б'ється далі
            ShadowEntity s = team.get(team.size() - 1 - i);
            if (s.dashing()) continue;
            Vec3d in = by.getPos().subtract(p.getPos()).multiply(1, 0, 1), side = new Vec3d(-in.z, 0, in.x).normalize().multiply(i == 0 ? 0.55 : -0.55);
            Vec3d at = Sense.screen(p, by, 1.5).add(side);
            own.add(s);
            s.march(floor(p.getServerWorld(), at, p.getY(), s), (float) Math.toDegrees(Math.atan2(-in.x, in.z)), pace * 2);
        }
        shields++;
        return false;
    }

    private int warned = -999;
    /** Скільки тіків тіні затуляли собою господаря: для перевірки. */
    public int shields;

    /** Кого зараз оточувати. */
    private void choose(ServerPlayerEntity p, ShadowData d, Formation form) {
        boolean lost = prey == null || !prey.isAlive() || prey.isRemoved() || prey.getWorld() != p.getWorld() || prey.squaredDistanceTo(p) > LEASH * LEASH;
        if (order == Order.HUNT) {
            if (!lost) return;
            // Здобич упала: кидаються на наступного поруч, а як нікого - назад у стрій
            Vec3d from = prey == null ? p.getPos() : prey.getPos();
            prey = nearest(p, from, 10);
            closed = false;
            if (prey != null && prey.squaredDistanceTo(p) <= LEASH * LEASH) return;
            prey = null;
            order = Order.FOLLOW;
            ShadowLogic.say(p, "pack_done");
            return;
        }
        if (order == Order.HOLD) {
            if (lost || prey.squaredDistanceTo(hold) > 12 * 12) prey = nearest(p, hold, 9);
            return;
        }
        LivingEntity want = null;
        for (LivingEntity e : new LivingEntity[]{p.getAttacking(), p.getAttacker()}) {
            if (e == null || !e.isAlive() || e == p || e instanceof ShadowEntity || e instanceof ShadowSteed || Grudge.peace(e) || e.getWorld() != p.getWorld()) continue;
            int ago = p.age - (e == p.getAttacking() ? p.getLastAttackTime() : p.getLastAttackedTime());
            if (ago > 200 || e.squaredDistanceTo(p) > 24 * 24) continue;
            want = e;
            break;
        }
        if (want == null && p.age % 10 == 0) {
            double most = 0;
            for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 12)) if (e instanceof MobEntity m && m.getTarget() == p) { // найперше тих, від кого найбільше біди
                double v = threat(p, e);
                if (v > most) {
                    most = v;
                    want = e;
                }
            }
        } else if (want == null && !lost && prey.squaredDistanceTo(p) < 16 * 16) want = prey;
        if (form == Formation.CRESCENT && want == null) for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 6.5)) {
            // Хто зайшов між роги півмісяця, той уже здобич
            if (e.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize().dotProduct(Vec3d.fromPolar(0, heading)) > 0.45) want = e;
        }
        // Кільце не розбігається: рубає лише те, що підійшло впритул
        if (form == Formation.RING && want != null && want.squaredDistanceTo(p) > 5 * 5) want = null;
        if (want != prey) closed = false;
        prey = want;
    }

    private static LivingEntity nearest(ServerPlayerEntity p, Vec3d at, double radius) {
        return ShadowLogic.enemies(p, at, radius).stream().filter(e -> !(e instanceof RebelShadow)).min(Comparator.comparingDouble(e -> e.squaredDistanceTo(at))).orElse(null);
    }

    // ---- Кільце довкола здобичі ----

    private void surround(ServerPlayerEntity p, ShadowData d, List<ShadowEntity> team, double pace) {
        // Коло йде разом зі здобиччю, а не наздоганяє її
        Vec3d drift = preyAt == null || preyAt.squaredDistanceTo(prey.getPos()) > 4 ? Vec3d.ZERO : prey.getPos().subtract(preyAt).multiply(1, 0, 1), c = prey.getPos().add(drift.multiply(3));
        preyAt = prey.getPos();
        double r = prey.getWidth() / 2 + 1.3;
        int first = MathHelper.clamp((int) (MathHelper.TAU * r / 1.15), 4, CLAWS), i = 0, near = 0;
        Vec3d to = p.getPos().subtract(c).multiply(1, 0, 1);
        boolean link = to.length() < r + 4; // гравець поруч: сам замикає коло
        float want = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        // Коло повертається за гравцем плавно: тіні не перебігають крізь здобич
        ringTurn = closed || ringed > 0 ? ringTurn + MathHelper.wrapDegrees(want - ringTurn) * 0.14f : want;
        if (whirl > 0) ringTurn += 17; // карусель
        float from = ringTurn;
        for (int ring = 0; i < team.size(); ring++) {
            int m = Math.min(team.size() - i, first + ring * 5);
            for (int j = 0; j < m; j++, i++) {
                ShadowEntity s = team.get(i);
                // Рівномірно по дузі, вільній від гравця; лише один - навпроти нього
                float gap = link ? Math.max(72, 360f / m) : 360f / m, part = gap / 2 + (360 - gap) * (m == 1 ? 0.5f : j / (m - 1f)), sway = 5 * MathHelper.sin(p.age * 0.07f + i * 1.9f);
                Vec3d spot = c.add(Vec3d.fromPolar(0, from + part + sway).multiply(r + ring * 1.35 + 0.12 * MathHelper.sin(p.age * 0.11f + i * 2.3f)));
                Vec3d face = c.subtract(s.getPos());
                s.march(floor(p.getServerWorld(), spot, c.y, s), (float) Math.toDegrees(Math.atan2(-face.x, face.z)), pace * (whirl > 0 ? 3.4 : 1.6));
                if (ring == 0 && s.squaredDistanceTo(spot) < 1.5 * 1.5) near++;
            }
        }
        ringed = near;
        boolean now = near >= Math.min(3, team.size()) && team.size() >= 2;
        if (now && !closed) {
            ShadowLogic.sound(prey, ModSounds.BIND, 1.3f);
            tauntAt = Math.min(tauntAt, p.getWorld().getTime() - 90);
        }
        closed = now;
        if (!closed) return;
        boolean boss = prey.getMaxHealth() >= 100;
        if (p.age % 8 == 0) prey.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 14, boss ? 0 : MathHelper.clamp(near / 2, 1, 3), false, false, false), p);
        if (p.age % 16 == 0) ShadowLogic.fx(p, new Net.Fx(Net.FX_PACK, prey.getId(), c.x, c.y, c.z, (float) r + 0.25f, tone(d), 26));
        // Оточений озирається на тіней і забуває про гравця, та не назавжди
        long time = p.getWorld().getTime();
        if (!boss && prey instanceof MobEntity m && m.getTarget() == p && time - tauntAt > 100) {
            tauntAt = time;
            m.setTarget(team.get(0));
        }
    }

    private static float tone(ShadowData d) {
        int stage = ShadowData.stage(d.level);
        return stage == 1 ? 1 : stage == 2 ? 3 : 0;
    }

    /** Місце тримається землі поруч, а над прірвою тінь просто висить на висоті строю. */
    private static Vec3d floor(ServerWorld w, Vec3d at, double y, ShadowEntity s) {
        if ((s.age + s.getId()) % 3 != 0 && s.spot() != null) return new Vec3d(at.x, MathHelper.clamp(s.spot().y, y - 3, y + 2.5), at.z);
        Vec3d g = Skills.ground(w, new Vec3d(at.x, y + 1.2, at.z));
        return new Vec3d(at.x, g.y > y - 3 && g.y < y + 2.4 ? g.y : y, at.z);
    }

    /** Місце в строю відносно середини; кут погляду пише в yaw. Просто перед очима гравця нікого не буває. */
    static Vec3d spot(Formation form, int i, int n, float heading, double wide, float[] yaw, int age) {
        int side = i % 2 == 0 ? 1 : -1, k = i / 2;
        yaw[0] = heading;
        switch (form) {
            case WEDGE -> {
                int arm = k % 6, row = k / 6;
                double x = side * (1.65 + arm * 0.95) * wide, z = -(0.35 + arm * 0.95 + row * 1.7) * wide;
                return turned(heading, x, z);
            }
            case RING -> {
                int ring = 0, at = i, size = 7;
                while (at >= size) {
                    at -= size;
                    ring++;
                    size += 6;
                }
                int m = Math.min(size, n - (i - at));
                float a = 38 + 284 * (m == 1 ? 0.5f : at / (m - 1f)) + (ring > 0 ? 4 * MathHelper.sin(age * 0.05f) : 0);
                yaw[0] = heading + a; // дивляться назовні
                return Vec3d.fromPolar(0, heading + a).multiply((2.05 + ring * 1.3) * wide);
            }
            default -> {
                int horn = Math.max(1, (n + 1) / 2), arm = k % 7, row = k / 7;
                float a = 112 - 74 * (Math.min(horn, 7) <= 1 ? 0.35f : arm / (Math.min(horn, 7) - 1f));
                yaw[0] = heading - side * 18;
                return Vec3d.fromPolar(0, heading + side * a).multiply((2.7 + 0.16 * arm + row * 1.4) * wide);
            }
        }
    }

    private static Vec3d turned(float yaw, double side, double ahead) {
        return Vec3d.fromPolar(0, yaw + 90).multiply(side).add(Vec3d.fromPolar(0, yaw).multiply(ahead));
    }

    // ---- Спільний удар ----

    /** Гравець замахнувся: contact - за скільки тіків його лезо торкнеться ворога. Тіні б'ють у ту саму мить. */
    void joint(ServerPlayerEntity p, ShadowData d, int contact) {
        long now = p.getWorld().getTime();
        if (prey == null || !prey.isAlive() || now - struckAt < 9 || prey.distanceTo(p) > 7.5) return;
        List<ShadowEntity> near = new ArrayList<>();
        for (ShadowEntity s : team(d)) if (s.ready() && !s.dashing() && s.distanceTo(prey) < 3.6 + prey.getWidth() / 2 && near.size() < CLAWS) near.add(s);
        if (near.isEmpty()) return;
        struckAt = now;
        together++;
        joined = near.size();
        boolean last = d.hits % 4 == 3 && now - d.lastHitAt < 34; // завершальний удар серії
        float power = (last ? 1.5f : 0.7f) * (formation(d) == Formation.WEDGE ? 1.2f : 1);
        for (ShadowEntity s : near) strike(p, d, s, prey, contact, power, near.size());
        if (last) {
            LivingEntity t = prey;
            ShadowTasks.run(i -> {
                if (i < contact) return true;
                if (t.isAlive()) ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, t.getPos(), 3.2f, tone(d), 12));
                return false;
            });
        }
    }

    /** Одна тінь б'є так, щоб лезо торкнулось ворога за contact тіків або щойно встигне. Що більше тіней, то слабша кожна окремо. */
    private static void strike(ServerPlayerEntity p, ShadowData d, ShadowEntity s, LivingEntity t, int contact, float power, int many) {
        int own = s.getMainHandStack().getItem() instanceof ShadowWeaponItem w ? w.weapon.contact() : 2, wait = Math.max(0, contact - own), due = Math.max(contact, own);
        s.rest(24 + p.getRandom().nextInt(9));
        float amount = (2 + d.level * 0.2f) * power * (float) Math.pow(many, -0.4);
        ShadowTasks.run(i -> {
            if (s.isRemoved() || !t.isAlive() || p.isRemoved()) return false;
            if (i == wait) {
                s.gaze(t);
                s.swingHand(Hand.MAIN_HAND);
            }
            if (i < due) return true;
            if (s.distanceTo(t) < 4.4 + t.getWidth() / 2) {
                t.timeUntilRegen = 0;
                Vec3d v = t.getVelocity();
                t.damage(p.getDamageSources().playerAttack(p), amount);
                t.setVelocity(v.multiply(0.5, 1, 0.5)); // удари зграї тримають здобич на місці, а не виштовхують із кола
            }
            return false;
        });
    }

    // ---- Накази ----

    private boolean none(ServerPlayerEntity p, ShadowData d) {
        if (!team(d).isEmpty()) return false;
        ShadowLogic.say(p, "pack_none");
        return true;
    }

    /** Хвиля від гравця: зграя почула. */
    private static void call(ServerPlayerEntity p, ShadowData d, String what, Object... args) {
        ShadowLogic.say(p, what, args);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 2.4f, tone(d), 10));
        ShadowLogic.sound(p, ModSounds.WHOOSH, 1.4f);
    }

    boolean hunt(ServerPlayerEntity p, ShadowData d) {
        if (none(p, d)) return false;
        LivingEntity t = ShadowLogic.lookTarget(p, p, 26 + d.level * 0.3);
        if (t == null) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        order = Order.HUNT;
        prey = t;
        closed = false;
        call(p, d, "pack_hunt", t.getDisplayName());
        for (ShadowEntity s : team(d)) ShadowLogic.puff(s, 5);
        return true;
    }

    boolean form(ServerPlayerEntity p, ShadowData d) {
        if (none(p, d)) return false;
        int next = (formation(d).ordinal() + 1) % 3;
        d.awakened = d.awakened & ~(3 << 24) | next << 24;
        call(p, d, "pack_form", net.minecraft.text.Text.translatable("formation.shadowself." + Formation.values()[next].id()));
        return true;
    }

    boolean hold(ServerPlayerEntity p, ShadowData d) {
        if (none(p, d)) return false;
        if (order == Order.HOLD) {
            order = Order.FOLLOW;
            hold = null;
            prey = null;
            call(p, d, "pack_follow");
            return true;
        }
        hold = Skills.lookPoint(p, 32);
        order = Order.HOLD;
        prey = null;
        heading = p.getYaw();
        call(p, d, "pack_hold");
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, hold, 1.8f, tone(d), 40));
        return true;
    }

    /** Словом, а не клавішею: знову поруч, стояти там, де стоять. */
    boolean back(ServerPlayerEntity p, ShadowData d) {
        if (team(d).isEmpty()) return false;
        if (order == Order.HOLD) return hold(p, d);
        order = Order.FOLLOW;
        prey = null;
        closed = false;
        call(p, d, "pack_follow");
        return true;
    }

    boolean stay(ServerPlayerEntity p, ShadowData d) {
        return !team(d).isEmpty() && (order == Order.HOLD || hold(p, d));
    }

    int size(ShadowData d) {
        return team(d).size();
    }

    /** Усі одразу до власника: перетікають крізь тінь і відкидають тих, хто його тисне. */
    boolean rally(ServerPlayerEntity p, ShadowData d) {
        if (none(p, d)) return false;
        order = Order.FOLLOW;
        prey = null;
        closed = false;
        p.setAttacking(null);
        p.setAttacker(null);
        List<ShadowEntity> team = team(d);
        heading = p.getYaw();
        for (int i = 0; i < team.size(); i++) {
            ShadowEntity s = team.get(i);
            float[] yaw = new float[1];
            Vec3d at = p.getRootVehicle().getPos().add(spot(formation(d), i, team.size(), heading, 1, yaw, p.age));
            if (i < 12) ShadowLogic.puddle(s, 0.9f, 20);
            s.leap(at, yaw[0]);
            if (i < 12) ShadowLogic.puddle(s, 0.9f, 20);
        }
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 4.6)) {
            Skills.hit(p, e, 2 + d.level * 0.08f);
            e.takeKnockback(1.1, p.getX() - e.getX(), p.getZ() - e.getZ());
        }
        call(p, d, "pack_rally");
        return true;
    }

    /** Зграя кидається врозтіч крізь тінь: у кожного ворога поруч виринає своя тінь, і всі б'ють разом. */
    boolean volley(ServerPlayerEntity p, ShadowData d) {
        if (none(p, d)) return false;
        LivingEntity first = ShadowLogic.lookTarget(p, p, 24);
        if (first == null) first = prey;
        if (first == null) first = nearest(p, p.getPos(), 9);
        if (first == null) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        Vec3d c = first.getPos();
        LivingEntity head = first;
        List<LivingEntity> foes = ShadowLogic.enemies(p, c, 8);
        foes.remove(head);
        foes.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(c)));
        foes.add(0, head);
        List<ShadowEntity> team = team(d);
        int n = Math.min(team.size(), 16), hit = Math.min(n, foes.size());
        struckAt = p.getWorld().getTime();
        for (int i = 0; i < n; i++) {
            ShadowEntity s = team.get(i);
            LivingEntity t = foes.get(i % hit);
            int many = n / hit + (i % hit < n % hit ? 1 : 0), turn = i / hit;
            Vec3d at = t.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180f / Math.max(1, many) + 360f * turn / Math.max(1, many)).multiply(t.getWidth() / 2 + 1.25));
            ShadowLogic.puddle(s, 0.8f, 18);
            Vec3d face = t.getPos().subtract(at);
            s.leap(at, (float) Math.toDegrees(Math.atan2(-face.x, face.z)));
            ShadowLogic.puddle(s, 1, 22);
            strike(p, d, s, t, 7, 2.1f, many);
        }
        ShadowTasks.run(i -> {
            if (i < 7) return true;
            for (int j = 0; j < hit; j++) {
                LivingEntity t = foes.get(j);
                if (!t.isAlive()) continue;
                t.setVelocity(t.getVelocity().x * 0.4, 0.42, t.getVelocity().z * 0.4);
                t.velocityModified = true;
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, t.getPos(), 2.2f, tone(d), 12));
            }
            ShadowLogic.sound(head, ModSounds.SLAM, 1.1f);
            return false;
        });
        if (order == Order.FOLLOW && head instanceof Monster) p.onAttacking(head);
        call(p, d, "pack_volley");
        return true;
    }

    /** Одна кнопка на всі випадки: на ворога - оточити, у порожнечу - назад у стрій. */
    void quick(ServerPlayerEntity p, ShadowData d) {
        if (ShadowLogic.lookTarget(p, p, 26 + d.level * 0.3) != null) hunt(p, d);
        else if (order != Order.FOLLOW) {
            order = Order.FOLLOW;
            prey = null;
            hold = null;
            call(p, d, "pack_follow");
        } else form(p, d);
    }

    /** Тінь із кільця ловить удар на себе. Кожна може це зробити раз на кілька секунд. */
    boolean shield(ServerPlayerEntity p, ShadowData d, Entity attacker) {
        if (formation(d) != Formation.RING || order != Order.FOLLOW || !d.canSpend(6)) return false;
        ShadowEntity best = null;
        for (ShadowEntity s : team(d)) if (s.ready() && s.mayShield() && s.squaredDistanceTo(p) < 5 * 5 && (best == null || s.squaredDistanceTo(attacker) < best.squaredDistanceTo(attacker))) best = s;
        if (best == null) return false;
        d.spend(6);
        Vec3d to = attacker.getPos().subtract(p.getPos()).multiply(1, 0, 1);
        to = to.lengthSquared() < 1e-3 ? Vec3d.fromPolar(0, p.getYaw()) : to.normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        best.leap(p.getRootVehicle().getPos().add(to.multiply(1.15)), yaw);
        best.shielded(260 - d.level * 2);
        best.swingHand(Hand.MAIN_HAND);
        ShadowLogic.fx(p, new Net.Fx(Net.FX_BLOCK, p.getId(), attacker.getX(), attacker.getY(), attacker.getZ(), yaw, 0, 18));
        ShadowLogic.puff(best, 10);
        ShadowLogic.sound(p, ModSounds.SHIELD, 1.15f);
        return true;
    }

    /** Для клієнта: стрій, наказ, чи замкнулось кільце, скільки тіней у зграї. */
    int state(ShadowData d) {
        return formation(d).ordinal() | order.ordinal() << 2 | (closed ? 16 : 0) | Math.min(255, team(d).size()) << 5;
    }
}
