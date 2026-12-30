package ua.shadowself;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Характер зброї: що вона робить на праву кнопку, як перетікає в іншу посеред серії
 * і як прокидається від ядер.
 */
public final class Special {
    private Special() {
    }

    static void use(ServerPlayerEntity p, ShadowWeapon w) {
        ShadowData d = ShadowData.get(p);
        long now = p.getWorld().getTime();
        // Гра повторює дію, поки кнопку тримають: двокрокові прийоми мають чекати на нове натискання
        boolean held = now - d.pressedAt >= 0 && now - d.pressedAt <= 5;
        d.pressedAt = now;
        if (held || d.controlled != null) return;
        d.set(ShadowData.MEDITATE, false);
        float before = d.energy;
        switch (w) {
            case SWORD -> parry(p, d, now);
            case SCYTHE -> release(p, d);
            case SPEAR -> grapple(p, d);
            case DAGGER -> {
                if (!ShadowNail.use(p, d)) mark(p, d, now);
            }
            case JAVELIN -> javelin(p, d);
            default -> {
            }
        }
        if (d.energy < before) Path.done(p, Path.SPECIAL);
    }

    /** Стан для панелі: душі, мітка, застрягле копйо, відповідь після парирування, сусідня зброя. */
    static int state(ServerPlayerEntity p, ShadowData d) {
        long now = p.getWorld().getTime();
        return Math.min(15, d.souls) | (marked(p, d, now) ? 16 : 0) | (stuck(p, d) ? 32 : 0) | (now <= d.riposteUntil ? 64 : 0) | ShadowLogic.other(d) + 1 << 8;
    }

    static void rest(ServerPlayerEntity p, ShadowData d, ShadowWeapon w, int ticks) {
        p.getItemCooldownManager().set(ModItems.WEAPONS[w.ordinal()], Math.max(4, Math.round(ticks * (1 - d.level * 0.005f) * (d.rank(w) >= 1 ? 0.8f : 1))));
    }

    private static boolean pay(ServerPlayerEntity p, ShadowData d, float cost) {
        if (d.spend(cost)) return true;
        ShadowLogic.say(p, "no_energy");
        return false;
    }

    // ---- Меч: відбити удар у потрібну мить ----

    private static void parry(ServerPlayerEntity p, ShadowData d, long now) {
        if (!pay(p, d, 3)) return;
        d.parryUntil = now + 9 + d.rank(ShadowWeapon.SWORD) * 2;
        rest(p, d, ShadowWeapon.SWORD, 30);
        ShadowLogic.act(p, Act.PARRY);
        ShadowLogic.sound(p, ModSounds.SWING, 1.5f);
    }

    /** true - удар відбито. */
    static boolean parried(ServerPlayerEntity p, ShadowData d, DamageSource source, Entity attacker, float amount) {
        if (source.isIn(DamageTypeTags.BYPASSES_SHIELD) || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem w) || w.weapon != ShadowWeapon.SWORD) return false;
        Vec3d from = source.getPosition() != null ? source.getPosition() : attacker.getPos(), to = from.subtract(p.getPos()).multiply(1, 0, 1);
        // Меч захищає спереду й трохи з боків, спина відкрита
        if (to.lengthSquared() > 0.04 && to.normalize().dotProduct(Vec3d.fromPolar(0, p.getYaw())) < -0.15) return false;
        long now = p.getWorld().getTime();
        boolean first = now > d.riposteUntil - 30;
        d.riposteUntil = now + 40;
        d.energy = Math.min(d.maxEnergy(), d.energy + 12);
        Vec3d at = p.getEyePos().add(p.getRotationVector().multiply(0.9)).subtract(0, 0.25, 0);
        if (first) {
            ShadowLogic.fx(p, new Net.Fx(Net.FX_PARRY, p.getId(), at.x, at.y, at.z, p.getYaw(), ShadowData.stage(d.level), 12));
            ShadowLogic.act(p, Act.PARRIED);
            ShadowLogic.sound(p, ModSounds.PARRY, 0.95f + p.getRandom().nextFloat() * 0.12f);
            rest(p, d, ShadowWeapon.SWORD, 10);
            ShadowLogic.addXp(p, d, 2);
        }
        if (source.getSource() instanceof ProjectileEntity shot && shot != attacker) { // снаряд летить назад тому, хто стріляв
            ShadowTasks.run(t -> {
                if (!shot.isRemoved()) shot.discard();
                ShadowBolt back = new ShadowBolt(p, p.getServerWorld(), 4 + amount * 1.5f, 20);
                back.setPosition(at.x, at.y, at.z);
                Vec3d dir = attacker.getPos().add(0, attacker.getHeight() * 0.6, 0).subtract(at).normalize();
                back.setVelocity(dir.multiply(2.2));
                if (attacker instanceof LivingEntity e) back.homing = e;
                p.getServerWorld().spawnEntity(back);
                return false;
            });
        } else if (attacker instanceof LivingEntity enemy && enemy.squaredDistanceTo(p) < 36) {
            enemy.takeKnockback(0.9, p.getX() - enemy.getX(), p.getZ() - enemy.getZ());
            stun(p, enemy, 26 + d.rank(ShadowWeapon.SWORD) * 8);
        }
        return true;
    }

    /** Удар у відкритого ворога після вдалого парирування. */
    static void riposte(ServerPlayerEntity p, ShadowData d, LivingEntity target) {
        d.riposteUntil = -1000;
        Skills.hit(p, target, (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * (1.1f + 0.2f * d.rank(ShadowWeapon.SWORD)));
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, target.getPos().add(0, target.getHeight() * 0.55, 0), 1.7f, 0, 9));
        ShadowLogic.sound(target, ModSounds.SPLAT, 1.1f);
        if (target.isAlive()) ShadowWeaponItem.weigh(p, d, target, true);
    }

    static void stun(ServerPlayerEntity p, LivingEntity e, int ticks) {
        if (e.getMaxHealth() >= 100) ticks /= 3;
        e.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, ticks, 0, false, false, false), p);
        if (e instanceof RiftShade s) s.stagger(ticks);
    }

    // ---- Коса: душі ----

    static int maxSouls(ShadowData d) {
        return 5 + d.rank(ShadowWeapon.SCYTHE);
    }

    /** Душа вбитого або останній зріз серії. */
    static void soul(ServerPlayerEntity p, ShadowData d, LivingEntity from) {
        if (d.souls >= maxSouls(d)) return;
        d.souls++;
        ServerWorld w = p.getServerWorld();
        w.spawnParticles(ModParticles.SPARK, from.getX(), from.getBodyY(0.6), from.getZ(), 10, 0.2, 0.3, 0.2, 0.05);
        ShadowLogic.sound(p, ModSounds.SOUL, 0.8f + 0.08f * d.souls);
    }

    private static void release(ServerPlayerEntity p, ShadowData d) {
        if (d.souls <= 0) {
            ShadowLogic.say(p, "no_souls");
            rest(p, d, ShadowWeapon.SCYTHE, 8);
            return;
        }
        int n = d.souls;
        d.souls = 0;
        List<LivingEntity> targets = ShadowLogic.enemies(p, p.getPos(), 22);
        targets.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(p)));
        float damage = 7 + d.level * 0.22f + d.rank(ShadowWeapon.SCYTHE) * 2;
        ServerWorld w = p.getServerWorld();
        ShadowLogic.act(p, Act.SOULS);
        ShadowLogic.sound(p, ModSounds.SOUL, 0.55f);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 3.5f, 0, 12));
        ShadowTasks.run(t -> {
            if (t < 4) return true;
            if (!p.isAlive() || p.getWorld() != w) return false;
            int i = t - 4;
            double a = Math.toRadians(p.getYaw()) + (i - (n - 1) / 2.0) * 0.7 + Math.PI / 2;
            ShadowBolt b = new ShadowBolt(p, w, damage, 0);
            b.becomeSoul(1.5f);
            b.setPosition(p.getX() + Math.cos(a) * 1.1, p.getEyeY() + 0.6, p.getZ() + Math.sin(a) * 1.1);
            b.setVelocity(Math.cos(a) * 0.45, 0.5, Math.sin(a) * 0.45);
            targets.removeIf(e -> !e.isAlive());
            if (!targets.isEmpty()) b.homing = targets.get(i % targets.size());
            else b.setVelocity(p.getRotationVector().multiply(1.4).add(Math.cos(a) * 0.15, 0.08, Math.sin(a) * 0.15));
            w.spawnEntity(b);
            return i < n - 1;
        });
        rest(p, d, ShadowWeapon.SCYTHE, 24);
    }

    // ---- Спис: встромити й підтягнутись ----

    private static void grapple(ServerPlayerEntity p, ShadowData d) {
        double range = 15 + d.rank(ShadowWeapon.SPEAR) * 2;
        LivingEntity t = ShadowLogic.lookTarget(p, p, range);
        HitResult hit = p.raycast(range, 1, false);
        if (t == null && hit.getType() == HitResult.Type.MISS) {
            ShadowLogic.say(p, "no_reach");
            ShadowLogic.act(p, Act.HOOK);
            rest(p, d, ShadowWeapon.SPEAR, 10);
            return;
        }
        if (!pay(p, d, 7)) return;
        Vec3d point = hit.getPos();
        Vec3d at = t != null ? t.getPos().add(0, t.getHeight() * 0.5, 0) : point;
        ServerWorld w = p.getServerWorld();
        ShadowLogic.fx(p, new Net.Fx(Net.FX_TETHER, t != null ? t.getId() : 0, at.x, at.y, at.z, p.getId(), ShadowData.stage(d.level), 26));
        ShadowLogic.act(p, Act.HOOK);
        ShadowLogic.sound(p, ModSounds.HOOK, 1);
        rest(p, d, ShadowWeapon.SPEAR, 44);
        Vec3d[] last = {null};
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w || t != null && !t.isAlive() || p.hasVehicle()) {
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TETHER, p, p.getId(), 0, 0));
                return false;
            }
            if (i < 3) return true;
            if (i == 3) {
                ShadowLogic.act(p, Act.HAUL);
                if (t != null) stun(p, t, 24);
            }
            p.fallDistance = 0;
            Vec3d to = t != null ? t.getPos().add(0, t.distanceTo(p) > 5 ? 0.5 : 0, 0) : point, way = to.subtract(p.getPos().add(0, t != null ? 0 : 0.9, 0));
            double far = way.length();
            boolean stopped = i > 7 && last[0] != null && last[0].squaredDistanceTo(p.getPos()) < 0.01;
            last[0] = p.getPos();
            if (far > (t != null ? 2 + t.getWidth() * 0.5 : 1.5) && !stopped && i < 24) {
                p.setVelocity(way.multiply(Math.min(1.85, 0.4 + far * 0.2) / far));
                p.velocityModified = true;
                if (i % 2 == 0) ShadowLogic.puff(p, 4);
                return true;
            }
            ShadowLogic.fx(p, Net.Fx.on(Net.FX_TETHER, p, p.getId(), 0, 0)); // линва зникає
            if (t != null) {
                p.setVelocity(way.multiply(0.05).add(0, 0.1, 0));
                if (far < 4.5) {
                    Skills.hit(p, t, 9 + d.level * 0.28f + d.rank(ShadowWeapon.SPEAR) * 2);
                    if (t.isAlive()) ShadowWeaponItem.weigh(p, d, t, true);
                    ShadowLogic.act(p, Act.HOOK);
                    ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, t.getPos().add(0, t.getHeight() * 0.5, 0), 1.6f, 0, 9));
                    ShadowLogic.sound(p, ModSounds.SPLAT, 0.9f);
                }
            } else {
                // Біля краю підкидає, щоб можна було заскочити нагору
                p.setVelocity(way.x * 0.25, Math.max(0.25, Math.min(0.62, 0.42 + way.y * 0.2)), way.z * 0.25);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 30, 0, false, false));
            }
            p.velocityModified = true;
            return false;
        });
    }

    // ---- Кинджал: мітка й стрибок до неї ----

    private static boolean marked(ServerPlayerEntity p, ShadowData d, long now) {
        if (now > d.markUntil || d.markWorld != p.getWorld()) return false;
        if (d.marked != null) return d.marked.isAlive() && !d.marked.isRemoved() && d.marked.squaredDistanceTo(p) < 60 * 60;
        return d.markPos != null;
    }

    private static void mark(ServerPlayerEntity p, ShadowData d, long now) {
        if (marked(p, d, now)) {
            jump(p, d);
            return;
        }
        LivingEntity t = ShadowLogic.lookTarget(p, p, 26);
        HitResult hit = p.raycast(24, 1, false);
        if (t == null && hit.getType() == HitResult.Type.MISS) {
            ShadowLogic.say(p, "no_reach");
            rest(p, d, ShadowWeapon.DAGGER, 8);
            return;
        }
        if (!pay(p, d, 5)) return;
        int ticks = 200 + d.rank(ShadowWeapon.DAGGER) * 60;
        d.marked = t;
        d.markPos = t == null ? stand(p, (BlockHitResult) hit) : null;
        d.markWorld = p.getWorld();
        d.markUntil = now + ticks;
        d.markReused = false;
        Vec3d at = t != null ? t.getPos() : d.markPos;
        ShadowLogic.act(p, Act.MARK);
        ShadowLogic.fx(p, new Net.Fx(Net.FX_MARK, t != null ? t.getId() : 0, at.x, at.y, at.z, p.getId(), ShadowData.stage(d.level), ticks));
        ShadowLogic.sound(p, ModSounds.HOOK, 1.5f);
        ShadowLogic.say(p, "marked");
    }

    /** Де стати біля блока, на який дивились. */
    private static Vec3d stand(ServerPlayerEntity p, BlockHitResult hit) {
        Vec3d at = hit.getPos().add(Vec3d.of(hit.getSide().getVector()).multiply(0.45));
        if (hit.getSide().getOffsetY() > 0) at = new Vec3d(at.x, hit.getPos().y, at.z);
        else if (hit.getSide().getOffsetY() < 0) at = at.subtract(0, p.getHeight(), 0);
        return at;
    }

    private static void jump(ServerPlayerEntity p, ShadowData d) {
        LivingEntity t = d.marked;
        Vec3d to = null;
        if (t == null) {
            for (double up = 0; up <= 2 && to == null; up += 0.5) if (Skills.fits(p, d.markPos.add(0, up, 0))) to = d.markPos.add(0, up, 0);
            if (to == null) {
                ShadowLogic.say(p, "no_space");
                return;
            }
        }
        if (!pay(p, d, 6)) return;
        ShadowLogic.puddle(p, 0.9f, 24);
        if (t != null) Skills.behind(p, t, true);
        else {
            ShadowLogic.puff(p, 8);
            Skills.move(p, to);
        }
        ShadowLogic.act(p, Act.JUMP);
        ShadowLogic.puddle(p, 0.9f, 24);
        ShadowLogic.sound(p, ModSounds.STEP, 1.2f);
        if (t != null && t.squaredDistanceTo(p) < 16) {
            Skills.after(p, 2, () -> {
                if (!t.isAlive()) return;
                Skills.hit(p, t, 9 + d.level * 0.3f + d.rank(ShadowWeapon.DAGGER) * 3);
                p.getServerWorld().spawnParticles(ParticleTypes.CRIT, t.getX(), t.getBodyY(0.6), t.getZ(), 16, 0.3, 0.3, 0.3, 0.3);
                if (t.isAlive()) ShadowWeaponItem.weigh(p, d, t, true);
            });
        }
        // Пробуджена мітка витримує два стрибки
        if (d.rank(ShadowWeapon.DAGGER) >= 2 && !d.markReused) {
            d.markReused = true;
            rest(p, d, ShadowWeapon.DAGGER, 14);
            return;
        }
        d.markUntil = -1000;
        d.marked = null;
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_MARK, p, p.getId(), 0, 0));
        rest(p, d, ShadowWeapon.DAGGER, 46);
    }

    // ---- Рукавиці й лук: кнопку тримають ----

    /** Скільки тіків треба, щоб перетягнута стріла пробила всіх. */
    static final int OVERDRAW = 40;

    static void holding(ServerPlayerEntity p, ShadowWeapon w, int used) {
        ShadowData d = ShadowData.get(p);
        d.set(ShadowData.MEDITATE, false);
        if (w == ShadowWeapon.CHAIN) Chains.spin(p, d, used);
        int full = w == ShadowWeapon.BOW ? OVERDRAW : ShadowWeaponItem.CHARGE;
        if (used == 2 && w == ShadowWeapon.GAUNTLETS || used == 16 && w == ShadowWeapon.BOW) ShadowLogic.sound(p, ModSounds.CHARGE, w == ShadowWeapon.BOW ? 1.25f : 1);
        if (used == full) {
            ShadowLogic.sound(p, ModSounds.COMBO, 1.5f);
            p.getServerWorld().spawnParticles(ModParticles.SPARK, p.getX(), p.getBodyY(0.6), p.getZ(), 14, 0.4, 0.3, 0.4, 0.06);
        }
    }

    static void punch(ServerPlayerEntity p, int used) {
        ShadowData d = ShadowData.get(p);
        float charge = MathHelper.clamp(used / (float) ShadowWeaponItem.CHARGE, 0, 1);
        if (used < 5) return;
        if (!pay(p, d, 4 + 8 * charge)) return;
        int rank = d.rank(ShadowWeapon.GAUNTLETS);
        Vec3d look = p.getRotationVector();
        p.setVelocity(look.x * (0.4 + 1.1 * charge), Math.max(0.08, look.y * 0.8 * charge), look.z * (0.4 + 1.1 * charge));
        p.velocityModified = true;
        ShadowLogic.act(p, Act.PUNCH);
        ShadowLogic.sound(p, ModSounds.WHOOSH, 0.7f);
        rest(p, d, ShadowWeapon.GAUNTLETS, 18);
        ServerWorld w = p.getServerWorld();
        List<LivingEntity> done = new ArrayList<>();
        ShadowTasks.run(t -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            p.fallDistance = 0;
            for (LivingEntity e : Skills.cone(p, 2.7 + charge * 1.4, 0.35)) {
                if (done.contains(e)) continue;
                boolean first = done.isEmpty();
                done.add(e);
                Skills.hit(p, e, (6 + d.level * 0.26f + rank * 2) * (0.6f + 1.7f * charge));
                if (first) impact(p, d, e, charge);
                if (!e.isAlive()) continue;
                ShadowWeaponItem.weigh(p, d, e, charge > 0.5f);
                e.takeKnockback(0.6 + 1.9 * charge, p.getX() - e.getX(), p.getZ() - e.getZ());
                e.addVelocity(0, 0.12 + 0.18 * charge, 0);
                e.velocityModified = true;
                if (charge > 0.6f) wall(p, w, e, 6 + d.level * 0.2f);
            }
            return t < 6;
        });
    }

    private static void impact(ServerPlayerEntity p, ShadowData d, LivingEntity e, float charge) {
        ShadowLogic.fx(p, new Net.Fx(Net.FX_PUNCH, 0, e.getX(), e.getBodyY(0.6), e.getZ(), p.getYaw(), charge * 10 + ShadowData.stage(d.level) * 100, 12));
        ShadowLogic.sound(e, ModSounds.SLAM, 1.25f - 0.35f * charge);
        if (charge < 0.98f) return;
        for (LivingEntity near : ShadowLogic.enemies(p, e.getPos(), 3.4 + 0.5 * d.rank(ShadowWeapon.GAUNTLETS))) { // повний удар розлітається хвилею
            if (near == e) continue;
            Skills.hit(p, near, 6 + d.level * 0.2f);
            near.takeKnockback(0.9, e.getX() - near.getX(), e.getZ() - near.getZ());
        }
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, e.getPos(), 3.6f, 0, 13));
    }

    /** Відкинутий у стіну дістає ще раз. */
    private static void wall(ServerPlayerEntity p, ServerWorld w, LivingEntity e, float damage) {
        ShadowTasks.run(t -> {
            if (t < 2) return true;
            if (!e.isAlive() || t > 12) return false;
            if (!e.horizontalCollision) return true;
            Skills.hit(p, e, damage);
            BlockState under = w.getBlockState(e.getBlockPos().down());
            if (!under.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, under), e.getX(), e.getBodyY(0.5), e.getZ(), 20, 0.3, 0.4, 0.3, 0.1);
            ShadowLogic.sound(e, ModSounds.SLAM, 1.4f);
            return false;
        });
    }

    static void shoot(ServerPlayerEntity p, int used) {
        ShadowData d = ShadowData.get(p);
        float draw = Math.max(8, 20 - d.level * 0.2f); // з рівнем натягується швидше
        float pull = MathHelper.clamp(used / draw, 0, 1);
        if (pull < 0.15f || !pay(p, d, used >= OVERDRAW ? 12 : 6)) return;
        boolean over = used >= OVERDRAW;
        int rank = d.rank(ShadowWeapon.BOW), arrows = d.level >= 40 && !over ? 3 : 1;
        for (int i = 0; i < arrows; i++) {
            ShadowBolt b = new ShadowBolt(p, p.getWorld(), (5 + d.level * 0.22f) * pull * (over ? 2.1f : 1) * (1 + 0.1f * rank), d.level >= 30 ? 20 : 0);
            // Натягнута до кінця стріла пробиває двох, перетягнута - усіх на своєму шляху
            b.pierce = over ? 12 : pull >= 1 ? 1 + rank : 0;
            b.setHeavy(over);
            b.setVelocity(p, p.getPitch(), p.getYaw() + (i - (arrows - 1) / 2f) * 6, 0, over ? 3.9f : 3 * pull, over ? 0 : 0.3f);
            p.getWorld().spawnEntity(b);
        }
        if (over) {
            Vec3d back = p.getRotationVector().multiply(-0.35);
            p.addVelocity(back.x, 0.05, back.z);
            p.velocityModified = true;
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_SHOT, p.getEyePos().add(p.getRotationVector().multiply(1.2)).subtract(0, 0.15, 0), p.getYaw(), p.getPitch(), 10));
            ShadowLogic.sound(p, ModSounds.BURST, 1.3f);
        }
        ShadowLogic.sound(p, SoundEvents.ENTITY_ARROW_SHOOT, over ? 0.45f : 0.7f);
    }

    // ---- Метальне копйо: перенестись туди, де застрягло ----

    private static boolean stuck(ServerPlayerEntity p, ShadowData d) {
        return d.stuck != null && !d.stuck.isRemoved() && d.stuck.getWorld() == p.getWorld();
    }

    private static void javelin(ServerPlayerEntity p, ShadowData d) {
        int rank = d.rank(ShadowWeapon.JAVELIN);
        ServerWorld w = p.getServerWorld();
        if (stuck(p, d)) {
            ShadowBolt b = d.stuck;
            Vec3d back = b.facing().multiply(-1), to = null;
            for (double k = 0.2; k <= 1.5 && to == null; k += 0.3) for (double up : new double[]{-0.9, -1.7, 0, 0.5, 1}) {
                Vec3d at = b.getPos().add(back.multiply(k)).add(0, up, 0);
                if (to == null && Skills.fits(p, at)) to = at;
            }
            if (to == null) {
                ShadowLogic.say(p, "no_space");
                return;
            }
            if (!pay(p, d, 7)) return;
            ShadowLogic.puddle(p, 0.9f, 24);
            ShadowLogic.puff(p, 10);
            Skills.move(p, to);
            b.discard();
            d.stuck = null;
            ShadowLogic.act(p, Act.BLINK);
            Skills.burst(p, p.getPos(), 3.8 + 0.5 * rank, 8 + d.level * 0.26f + rank * 2);
            if (to.y - Skills.ground(w, to).y > 4) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 40, 0, false, false));
            rest(p, d, ShadowWeapon.JAVELIN, 40);
            return;
        }
        if (!pay(p, d, 6)) return;
        ShadowLogic.act(p, Act.THROW);
        rest(p, d, ShadowWeapon.JAVELIN, 6);
        Skills.after(p, 2, () -> { // копйо летить, коли рука вже розігналась
            ShadowBolt b = new ShadowBolt(p, w, 9 + d.level * 0.28f + rank * 2, d.level >= 25 ? 30 : 0);
            b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, d));
            b.anchor = true;
            b.setVelocity(p, p.getPitch(), p.getYaw(), 0, 2.9f, 0);
            w.spawnEntity(b);
            d.stuck = b;
            ShadowLogic.sound(p, SoundEvents.ITEM_TRIDENT_THROW.value(), 0.7f);
        });
    }

    // ---- Перетікання посеред серії ----

    /** Зброя змінилась на льоту, поки триває бій: серія не рветься, а нова форма починає власним ударом. */
    static void morph(ServerPlayerEntity p, ShadowData d, ShadowWeapon to) {
        long now = p.getWorld().getTime();
        if (now - d.lastHitAt > 30 && now - d.arcAt > 14 || now - d.morphAt < 14 || p.isUsingItem()) return;
        d.morphAt = d.arcAt = now;
        Path.done(p, Path.MORPH);
        d.lastHitAt = now;
        d.energy = Math.min(d.maxEnergy(), d.energy + 4);
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVector(), flat = Vec3d.fromPolar(0, p.getYaw());
        float k = d.level, damage = (float) to.damage + k * 0.24f;
        ShadowLogic.act(p, Act.morph(to));
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_MORPH, p, ShadowData.stage(d.level), to.ordinal(), 12));
        ShadowLogic.sound(p, ModSounds.MORPH, 0.95f + p.getRandom().nextFloat() * 0.15f);
        // Удар приходить тоді, коли нова форма вже витекла в руку
        int delay = to == ShadowWeapon.SCYTHE || to == ShadowWeapon.SWORD || to == ShadowWeapon.CHAIN ? 4 : to == ShadowWeapon.SPEAR || to == ShadowWeapon.GAUNTLETS ? 3 : 2;
        LivingEntity prey = to == ShadowWeapon.SWORD || to == ShadowWeapon.CHAIN ? ShadowLogic.lookTarget(p, p, 9) : null;
        if (prey != null && to == ShadowWeapon.CHAIN && prey.distanceTo(p) > 3) Chains.chain(p, prey, 8); // відкинутого ворога вантаж наздоганяє
        if (to == ShadowWeapon.BOW) {
            p.setVelocity(-flat.x * 0.75, 0.42, -flat.z * 0.75);
            p.velocityModified = true;
        } else if (to == ShadowWeapon.GAUNTLETS) {
            p.setVelocity(flat.x * 0.7, 0.25, flat.z * 0.7);
            p.velocityModified = true;
        } else if (to == ShadowWeapon.SPEAR) {
            p.setVelocity(look.x * 0.95, Math.max(0.05, look.y * 0.4), look.z * 0.95);
            p.velocityModified = true;
        } else if (to == ShadowWeapon.SWORD) { // стрибок рівно настільки, щоб меч дістав відкинутого ворога
            double far = prey == null ? 0 : prey.distanceTo(p) - 2.4;
            if (far > 0) {
                double push = Math.min(0.95, 0.12 + far / 3.5);
                p.setVelocity(flat.x * push, 0.24, flat.z * push);
                p.velocityModified = true;
            }
        }
        ShadowTasks.run(t -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (t < delay) return true;
            p.fallDistance = 0;
            List<LivingEntity> hit = new ArrayList<>();
            switch (to) {
                case SCYTHE -> { // широкий оберт, що стягує всіх до себе
                    hit = ShadowLogic.enemies(p, p.getPos(), 5);
                    for (LivingEntity e : hit) {
                        Vec3d in = p.getPos().subtract(e.getPos());
                        if (e.getMaxHealth() < 100 && in.length() > 2) {
                            e.setVelocity(in.multiply(0.16).add(0, 0.15, 0));
                            e.velocityModified = true;
                        }
                    }
                }
                case SWORD -> { // стрибок і розруб, хвиля йде далі
                    hit = Skills.cone(p, 4.2, 0.2);
                    // Сервер бачить стрибок із запізненням, тож ворог, до якого летимо, рахується трохи далі
                    if (prey != null && prey.isAlive() && !hit.contains(prey) && prey.squaredDistanceTo(p) < 36) hit.add(prey);
                    Skills.wave(p, 1.4f, 9, damage * 0.6f);
                }
                case DAGGER -> { // за спину найближчому
                    LivingEntity near = ShadowLogic.lookTarget(p, p, 9);
                    if (near == null) near = ShadowLogic.enemies(p, p.getPos(), 6).stream().min(Comparator.comparingDouble(e -> e.squaredDistanceTo(p))).orElse(null);
                    if (near != null) {
                        ShadowLogic.puddle(p, 0.8f, 20);
                        Skills.behind(p, near, true);
                        ShadowLogic.puddle(p, 0.8f, 20);
                        hit.add(near);
                        Skills.hit(p, near, 5 + k * 0.15f);
                    }
                }
                case SPEAR -> hit = Skills.cone(p, 6.5, 0.8);
                case CHAIN -> { // серп косить поруч, а вантаж дістає далі й підтягує
                    hit = Skills.cone(p, 6, 0.1);
                    if (prey != null && prey.isAlive() && !hit.contains(prey) && prey.squaredDistanceTo(p) < 144) hit.add(prey);
                }
                case GAUNTLETS -> Skills.slam(p, 4.8, damage * 0.9f);
                case JAVELIN -> {
                    ShadowBolt b = new ShadowBolt(p, w, damage + 3, 20);
                    b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, d));
                    b.setVelocity(p, p.getPitch(), p.getYaw(), 0, 2.8f, 0);
                    w.spawnEntity(b);
                }
                case BOW -> {
                    // Тіло ще летить назад, а стріли мають іти туди, куди дивишся
                    LivingEntity near = ShadowLogic.lookTarget(p, p, 24);
                    Vec3d dir = near == null ? p.getRotationVector() : near.getPos().add(0, near.getHeight() * 0.6, 0).subtract(p.getEyePos()).normalize();
                    for (int i = -1; i <= 1; i++) {
                        ShadowBolt b = new ShadowBolt(p, w, 5 + k * 0.2f, 0);
                        b.setVelocity(dir.rotateY((float) Math.toRadians(i * 4)).multiply(3));
                        w.spawnEntity(b);
                    }
                    ShadowLogic.sound(p, SoundEvents.ENTITY_ARROW_SHOOT, 0.9f);
                }
            }
            for (LivingEntity e : hit) {
                Skills.hit(p, e, damage);
                if (e.isAlive()) ShadowWeaponItem.weigh(p, d, e, true);
                Vec3d in = p.getPos().subtract(e.getPos());
                if (to == ShadowWeapon.CHAIN && e == prey && e.isAlive() && e.getMaxHealth() < 100 && in.length() > 3) {
                    e.setVelocity(in.multiply(0.17).add(0, 0.16, 0));
                    e.velocityModified = true;
                }
            }
            if (!hit.isEmpty()) {
                d.hits++;
                d.lastHitAt = w.getTime();
                ShadowLogic.addXp(p, d, 1);
            }
            return false;
        });
    }

    // ---- Ріст і пробудження ----

    /** Тінь доросла до нового покоління зброї. */
    static void grown(ServerPlayerEntity p, int stage) {
        p.sendMessage(Text.translatable("msg.shadowself.grown." + stage).withColor(stage == 1 ? 0xFF7F8E : 0xFFC46A), false);
        ShadowLogic.act(p, Act.AWAKEN);
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_AWAKEN, p, stage, 0, 40));
        ShadowLogic.sound(p, ModSounds.AWAKEN, stage == 1 ? 0.85f : 1.1f);
    }

    static int cores(ServerPlayerEntity p) {
        return p.getInventory().count(ModItems.CORE);
    }

    /** Ядра прокидають зброю, яку обрали в меню або тримають у руці. */
    static boolean awaken(ServerPlayerEntity p, ShadowData d, ShadowWeapon w) {
        int rank = d.rank(w);
        Text name = Text.translatable("item.shadowself.shadow_" + w.id);
        if (d.level < w.level) {
            ShadowLogic.say(p, "locked", w.level);
            return false;
        }
        if (rank >= ShadowData.MAX_RANK) {
            ShadowLogic.say(p, "awake_max", name);
            return false;
        }
        int need = ShadowData.coresFor(rank), have = cores(p);
        if (have < need && !p.getAbilities().creativeMode) {
            ShadowLogic.say(p, "awake_need", name, need, have);
            return false;
        }
        if (!p.getAbilities().creativeMode) {
            for (int i = 0; i < p.getInventory().size() && need > 0; i++) {
                ItemStack s = p.getInventory().getStack(i);
                if (!s.isOf(ModItems.CORE)) continue;
                int take = Math.min(need, s.getCount());
                s.decrement(take);
                need -= take;
            }
        }
        d.awakened = d.awakened & ~(3 << w.ordinal() * 2) | rank + 1 << w.ordinal() * 2;
        p.sendMessage(Text.translatable("msg.shadowself.awake." + (rank + 1), name).withColor(ShadowSelf.VIOLET), false);
        if (ShadowData.stage(d.level) == 2) p.sendMessage(Text.translatable("msg.shadowself.wrath." + (rank + 1)).formatted(Formatting.GOLD), false);
        ShadowLogic.act(p, Act.AWAKEN);
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_AWAKEN, p, ShadowData.stage(d.level), rank + 1, 40));
        ShadowLogic.sound(p, ModSounds.AWAKEN, 0.9f + 0.12f * rank);
        d.energy = d.maxEnergy();
        return true;
    }
}
