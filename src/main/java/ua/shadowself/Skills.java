package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Що робить кожна навичка. Викликається лише на сервері. */
public class Skills {
    /** Перевіряє рівень, набір, перезарядку й енергію, тоді виконує. */
    public static boolean use(ServerPlayerEntity p, Skill s) {
        ShadowData d = ShadowData.get(p);
        long now = p.getWorld().getTime();
        Skill under = s.under();
        if (under != null && p.isSneaking() && !d.has(ShadowData.FORM) && d.controlled == null && d.level >= under.level && !p.getAbilities().flying) {
            if (!allowed(d, s)) return false;
            s = under;
        }
        if (d.level < s.level) {
            ShadowLogic.say(p, "locked", s.level);
            return false;
        }
        if (s.trophy() != null && !s.trophy().in(d.path)) {
            p.sendMessage(net.minecraft.text.Text.translatable("msg.shadowself.trophy_locked", s.trophy().title()).withColor(ShadowSelf.VIOLET), true);
            return false;
        }
        if (s != under && !allowed(d, s)) return false;
        if (now < d.readyAt[s.ordinal()]) { // клієнт поспішив: нагадати, скільки ще чекати
            ServerPlayNetworking.send(p, new Net.Cooldown(s.ordinal(), (int) (d.readyAt[s.ordinal()] - now)));
            return false;
        }
        Mastery.Cast cast = Mastery.begin(p, s);
        float cost = Mastery.cost(cast, s.cost);
        if (!d.canSpend(cost)) {
            ShadowLogic.say(p, "no_energy");
            return false;
        }
        // Стрибки, ривки й кроки крізь тінь робить сам гравець: вистрибує із сідла
        if (LEAPS.contains(s) && ShadowSteed.under(p) != null) p.stopRiding();
        d.set(ShadowData.MEDITATE, d.has(ShadowData.MEDITATE) && (s == Skill.SCOUT || s == Skill.GUARD));
        Combo combo = now - d.lastSkillAt <= Combo.WINDOW ? Combo.of(d.lastSkill, s) : null;
        long before = d.comboUntil;
        if (combo != null) d.comboUntil = now + 70;
        var held = Mastery.before(cast);
        boolean ran;
        Mastery.now = cast;
        try {
            ran = run(p, d, s);
        } finally {
            Mastery.now = null;
        }
        if (!ran) {
            d.comboUntil = before;
            return false;
        }
        Mastery.stretch(cast, held);
        Hush.cast(p);
        d.spend(cost);
        Mastery.done(cast, d);
        d.lastSkill = s;
        d.lastSkillAt = now;
        Net.Cast shown = new Net.Cast(p.getId(), s.ordinal());
        for (ServerPlayerEntity other : PlayerLookup.tracking(p)) if (other != p) ServerPlayNetworking.send(other, shown);
        ServerPlayNetworking.send(p, shown);
        Duet.cast(p, s, now);
        if (combo != null) reward(p, d, combo);
        if (s.twin() > 0 && d.level >= s.twin()) twin(p, d, s);
        // Прокачана тінь перезаряджається швидше, до -35%
        int ticks = Math.round(s.cooldown * (1 - d.level * 0.007f) * (combo != null ? 0.6f : 1) * Mastery.cooldown(cast));
        d.readyAt[s.ordinal()] = now + ticks;
        ServerPlayNetworking.send(p, new Net.Cooldown(s.ordinal(), ticks));
        return true;
    }

    private static final java.util.Set<Skill> LEAPS = java.util.EnumSet.of(Skill.STEP, Skill.RAM, Skill.AIR_DASH, Skill.DIVE, Skill.SWAP, Skill.BACKSTAB, Skill.DANCE, Skill.DASH,
            Skill.SLAM, Skill.METEOR, Skill.BARRAGE, Skill.LUNGE, Skill.UPPERCUT, Skill.DRAGON);

    /** Тінь повторює останній прийом за господарем: те саме ще раз, але вже її руками. Господаря при цьому нікуди не смикає. */
    private static void twin(ServerPlayerEntity p, ShadowData d, Skill s) {
        ServerWorld w = p.getServerWorld();
        float k = d.level;
        int wait = switch (s) {
            case DANCE -> 42;
            case METEOR -> 36;
            case DRAGON -> 34;
            case STARS, GALLOWS -> 44;
            default -> 26;
        };
        after(p, wait - 8, () -> ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.TWIN, 0, 1.1f, 18)));
        after(p, wait, () -> {
            if (!p.isAlive() || p.getWorld() != w) return;
            switch (s) {
                case DANCE -> ShadowTasks.run(t -> {
                    if (!p.isAlive() || p.getWorld() != w) return false;
                    List<LivingEntity> near = ShadowLogic.enemies(p, p.getPos(), 12);
                    if (near.isEmpty()) return false;
                    if (t % 3 != 0) return true;
                    LivingEntity e = near.get(t / 3 % near.size());
                    hit(p, e, 5 + k * 0.16f);
                    ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, t * 1.3f, 0, 7));
                    return t < 24;
                });
                case METEOR -> {
                    slam(p, 7, 10 + k * 0.36f);
                    spikes(p, p.getPos(), 5, 0, 0.25);
                }
                case DRAGON -> {
                    spikeLine(p, 16, 2, 8 + k * 0.3f, 0.6);
                    burst(p, p.getPos(), 5.5, 8 + k * 0.25f);
                }
                default -> run(p, d, s);
            }
            ShadowLogic.sound(p, ModSounds.COMBO, 0.7f);
        });
    }

    private static void reward(ServerPlayerEntity p, ShadowData d, Combo c) {
        boolean fresh = (d.combos >> c.ordinal() & 1) == 0;
        d.combos |= 1 << c.ordinal();
        d.energy = Math.min(d.maxEnergy(), d.energy + d.maxEnergy() * 0.15f);
        if (c == Combo.UNBREAKABLE) p.heal(8);
        ShadowLogic.addXp(p, d, fresh ? 60 : 6);
        ServerPlayNetworking.send(p, new Net.ComboDone(c.ordinal(), fresh));
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_COMBO, p, 1, 0, 18));
        ShadowLogic.sound(p, ModSounds.COMBO, 1);
    }

    /** Множник шкоди, поки діє комбо. */
    static float power(ServerPlayerEntity p) {
        return p.getWorld().getTime() < ShadowData.get(p).comboUntil ? Combo.POWER : 1;
    }

    private static boolean allowed(ShadowData d, Skill s) {
        for (Skill.Set set : Skill.Set.values()) {
            if (!set.available(d.flags, d.weapon, d.controlled != null)) continue;
            for (Skill k : set.skills) if (k == s) return true;
        }
        return false;
    }

    private static boolean run(ServerPlayerEntity p, ShadowData d, Skill s) {
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVector(), flat = Vec3d.fromPolar(0, p.getYaw());
        float k = d.level;
        switch (s) {
            // ---- Тінь ----
            case SCOUT -> {
                return ShadowLogic.scout(p, d);
            }
            case BIND -> {
                return ShadowLogic.bind(p, d);
            }
            case GUARD -> {
                return ShadowLogic.guard(p, d);
            }
            case SEW -> {
                return Seam.sew(p, d);
            }
            case RELIEF -> {
                return Relief.use(p, d);
            }
            case GULP -> {
                return Gulp.use(p, d);
            }
            case LEND -> {
                return Lent.lend(p, d);
            }
            case PUPPET -> {
                return Puppet.use(p, d);
            }
            case WEATHER -> {
                return Sky.use(p, d);
            }
            case SPAN -> {
                return Span.use(p, d);
            }
            case DREAM -> {
                return Fright.use(p, d);
            }
            case STILL -> {
                return Still.use(p, d);
            }
            case LOAN -> {
                return Debt.use(p, d);
            }
            case STEP -> {
                Vec3d there = Relief.aim(p); // дивиться на мапу: крок веде туди, куди вказує погляд
                if (there != null) return Relief.step(p, d, there);
                return step(p, d, Mastery.far(12 + d.level * 0.7), d.level < 30);
            }
            case ABSORB -> {
                return absorb(p, d);
            }

            // ---- Форма тіні ----
            case FEAR -> {
                List<MobEntity> scared = w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(Mastery.wide(9 + k * 0.1)), e -> !(e instanceof ShadowEntity) && !(e instanceof RebelShadow));
                int runs = Mastery.lasts(80);
                ShadowTasks.run(t -> {
                    for (MobEntity m : scared) {
                        if (!m.isAlive()) continue;
                        m.setTarget(null);
                        if (t % 8 == 0) {
                            Vec3d away = m.getPos().add(m.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize().multiply(10));
                            m.getNavigation().startMovingTo(away.x, away.y, away.z, 1.7);
                        }
                    }
                    return t < runs;
                });
                ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.SCREAM, 9 + k * 0.1f, 26));
                ShadowLogic.sound(p, SoundEvents.ENTITY_WITHER_AMBIENT, 0.6f);
            }
            case GLOOM -> {
                for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(Mastery.wide(8)), e -> !(e instanceof ShadowEntity))) {
                    if (m.getTarget() == p) m.setTarget(null);
                    m.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 120, 1), p);
                    m.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 120, 1), p);
                }
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 100, 0, false, false));
                ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.SHROUD, 0, 1.15f, 66));
                ShadowTasks.run(t -> {
                    if (t % 3 == 0) w.spawnParticles(ModParticles.WISP, p.getX(), p.getY() + 1, p.getZ(), 26, 2.6, 0.9, 2.6, 0.02);
                    return t < 60;
                });
            }
            case DECOY -> {
                ShadowEntity decoy = ShadowEntity.release(p, d, ShadowEntity.Mode.DECOY, p.getPos());
                decoy.temporary(Mastery.lasts(200));
                for (int i = Mastery.more(1); i > 0; i--) ShadowEntity.release(p, d, ShadowEntity.Mode.DECOY, p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 120 * i).multiply(3))).temporary(200);
                ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.TWIN, 0, 1.1f, 18));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 60, 0, false, false));
            }
            case BURST -> burst(p, p.getPos(), 7, 12 + k * 0.4f);
            case POWER -> {
                return Morph.power(p, d);
            }
            case POUNCE -> {
                return Morph.pounce(p, d);
            }
            case SHIFT -> {
                return Morph.shift(p, d);
            }
            case GROW -> {
                return Morph.grow(p, d);
            }
            case BROOD -> {
                return Morph.brood(p, d);
            }

            // ---- Броня ----
            case SPIKES -> spikes(p, p.getPos(), 3.8, 6 + k * 0.22f, 0.55);
            case HARDEN -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 3, false, false));
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_DOME, p, 1.35f, 0, Mastery.lasts(100)));
            }
            case RAM -> {
                p.setVelocity(flat.x * 1.7, 0.12, flat.z * 1.7);
                p.velocityModified = true;
                charge(p, 12, 2.2, 7 + k * 0.25f, 1.4, false);
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1.3f, 0, 14));
            }
            case MIRROR -> {
                d.mirrorUntil = p.getWorld().getTime() + Mastery.lasts(120);
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_DOME, p, 1.45f, 1, Mastery.lasts(120)));
            }
            case WILL -> {
                p.heal(8 + k * 0.25f);
                cleanse(p);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 600, 1, false, false));
                ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.UNCHAIN, 0, 0.75f, 28));
            }

            // ---- Крила ----
            case AIR_DASH -> {
                p.setVelocity(look.multiply(1.7 + k * 0.01));
                p.velocityModified = true;
                p.fallDistance = 0;
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1, 0, 14));
                ShadowLogic.puff(p, 12);
                ShadowLogic.sound(p, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.5f);
            }
            case DIVE -> {
                if (p.isOnGround()) {
                    ShadowLogic.say(p, "need_air");
                    return false;
                }
                p.setVelocity(look.x * 0.6, -2.4, look.z * 0.6);
                p.velocityModified = true;
                d.armSlam(4.5, 9 + k * 0.35f);
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1.2f, 0, 18));
            }
            case FEATHERS -> {
                int n = 9 + d.level / 8 + Mastery.more(4);
                for (int i = 0; i < n; i++) bolt(p, 2.5f + k * 0.08f, p.getPitch(), p.getYaw(), 2.4f, 11);
                ShadowLogic.sound(p, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.2f);
            }
            case GUST -> {
                for (LivingEntity e : cone(p, 10, 0.45)) {
                    hit(p, e, 3 + k * 0.1f);
                    e.setVelocity(look.x * 1.8, 0.6, look.z * 1.8);
                    e.velocityModified = true;
                }
                ShadowLogic.fx(p, new Net.Fx(Net.FX_WAVE, 0, p.getX(), p.getY() + 1, p.getZ(), p.getYaw(), 3.4f, 12));
                ShadowLogic.sound(p, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.7f);
            }
            case VORTEX -> {
                Vec3d c = lookPoint(p, 22);
                int spins = Mastery.lasts(100);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_TORNADO, c, 3.2f, 0, spins));
                ShadowTasks.run(t -> {
                    for (LivingEntity e : ShadowLogic.enemies(p, c, 7)) {
                        Vec3d in = c.subtract(e.getPos()).multiply(1, 0, 1);
                        Vec3d side = new Vec3d(-in.z, 0, in.x).normalize().multiply(0.35);
                        double up = e.getY() < c.y + 4 ? 0.28 : -0.05;
                        e.setVelocity(in.multiply(0.12).add(side).add(0, up, 0));
                        e.velocityModified = true;
                        if (t % 10 == 0) hit(p, e, 3 + k * 0.1f);
                    }
                    return t < spins && p.isAlive() && p.getWorld() == w;
                });
            }

            // ---- Керування тінню ----
            case CLAW -> {
                LivingEntity t = ShadowLogic.lookTarget(p, d.controlled, 6);
                Vec3d at = t != null ? t.getPos().add(0, t.getHeight() * 0.55, 0) : d.controlled.getEyePos().add(look.multiply(2));
                ShadowEntity own = d.controlled;
                after(p, 2, () -> {
                    ShadowLogic.fx(own, Net.Fx.at(Net.FX_CLAWS, at, p.getYaw(), 1.5f, 9));
                    if (t != null && t.isAlive()) hit(p, t, 6 + k * 0.28f);
                });
            }
            case SWAP -> {
                ShadowEntity shadow = d.controlled;
                Vec3d a = p.getPos(), b = shadow.getPos();
                if (!fits(p, b)) {
                    ShadowLogic.say(p, "no_space");
                    return false;
                }
                ShadowLogic.puddle(p, 1, 24);
                for (Vec3d at : new Vec3d[]{a, b}) ShadowLogic.fx(p, Net.Fx.essence(at, Net.Fx.OWN, Net.Fx.RIFT, 0.9f, 18));
                move(p, b);
                shadow.refreshPositionAndAngles(a.x, a.y, a.z, p.getYaw(), 0);
                ShadowLogic.puddle(p, 1, 24);
            }
            case SHADOW_BOOM -> {
                ShadowEntity shadow = d.controlled;
                burst(p, shadow.getPos(), 5.5, 10 + k * 0.4f);
                shadow.vanish();
            }
            case RETURN -> {
                return false; // камеру повертає клієнт
            }

            // ---- Зграя ----
            case HUNT -> {
                return d.pack.hunt(p, d);
            }
            case VOLLEY -> {
                return d.pack.volley(p, d);
            }
            case FORMATION -> {
                return d.pack.form(p, d);
            }
            case HOLD -> {
                return d.pack.hold(p, d);
            }
            case RALLY -> {
                return d.pack.rally(p, d);
            }

            // ---- У сідлі ----
            case TRAMPLE, STOMP, SHADE_LEAP, MIRE, HURL -> {
                ShadowSteed steed = ShadowSteed.under(p);
                if (steed == null) return false;
                switch (s) {
                    case TRAMPLE -> steed.charge(16);
                    case STOMP -> {
                        if (!steed.isOnGround() && !steed.onFluid()) {
                            ShadowLogic.say(p, "need_ground");
                            return false;
                        }
                        steed.stomp(p, d);
                    }
                    case SHADE_LEAP -> {
                        return steed.blink(p, Mastery.far(10 + d.level * 0.2));
                    }
                    case MIRE -> steed.mires(Mastery.lasts(160));
                    default -> steed.hurl(p);
                }
            }

            // ---- Кинджал ----
            case BACKSTAB -> {
                LivingEntity t = ShadowLogic.lookTarget(p, p, 8 + k * 0.3);
                if (t == null) {
                    ShadowLogic.say(p, "no_target");
                    return false;
                }
                ShadowLogic.puddle(p, 0.9f, 24);
                ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.8f, 16));
                behind(p, t, true);
                ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.8f, 16));
                after(p, 2, () -> {
                    if (t.isAlive()) hit(p, t, 5 + k * 0.2f);
                });
                ShadowLogic.puddle(p, 0.9f, 24);
            }
            case KNIVES -> {
                after(p, 2, () -> {
                    int n = 7 + 2 * Mastery.more(1);
                    for (int i = 0; i < n; i++) bolt(p, 4 + k * 0.13f, p.getPitch(), p.getYaw() + (i - n / 2) * 7, 2.3f, 0.5f);
                });
            }
            case ROT -> after(p, 2, () -> {
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 5.5)) {
                    hit(p, e, 3 + k * 0.1f);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 140, 1), p);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 1), p);
                }
                ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.ROSES, 5.5f, 60));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, p.getPos(), 4.5f, 0, 60));
            });
            case DANCE -> {
                List<LivingEntity> targets = ShadowLogic.enemies(p, p.getPos(), 12);
                if (targets.isEmpty()) {
                    ShadowLogic.say(p, "no_target");
                    return false;
                }
                targets.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(p)));
                Vec3d start = p.getPos();
                int hits = 5 + d.level / 10;
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, hits * 3 + 10, 4, false, false));
                ShadowTasks.run(t -> {
                    if (!p.isAlive() || p.getWorld() != w) return false;
                    if (t % 3 != 0) return true;
                    int i = t / 3;
                    targets.removeIf(e -> !e.isAlive());
                    if (i >= hits || targets.isEmpty()) {
                        move(p, start);
                        ShadowLogic.puddle(p, 1.2f, 26);
                        return false;
                    }
                    LivingEntity e = targets.get(i % targets.size());
                    behind(p, e, true);
                    hit(p, e, 7 + k * 0.22f);
                    ShadowLogic.fx(p, Net.Fx.on(Net.FX_SLASH, p, (float) Math.toRadians(p.getYaw()), 0, 7));
                    return true;
                });
            }

            // ---- Меч ----
            case DASH -> {
                p.setVelocity(look.x * 1.5, Math.max(0.15, look.y * 0.7), look.z * 1.5);
                p.velocityModified = true;
                charge(p, 8, 2.2, 7 + k * 0.2f, 0.4, false);
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1, 0, 11));
            }
            case BLADE_WAVE -> after(p, 3, () -> wave(p, 1.7f, 16, 8 + k * 0.3f));
            case WHIRL -> after(p, 3, () -> {
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_SLASH, p, (float) Math.toRadians(p.getYaw()), 0, 9));
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 4.2)) {
                    hit(p, e, 8 + k * 0.28f);
                    e.takeKnockback(0.7, p.getX() - e.getX(), p.getZ() - e.getZ());
                }
            });
            case SKY_CLEAVE -> after(p, 3, () -> {
                wave(p, 3.2f, 18, 12 + k * 0.4f);
                spikeLine(p, 15, 1.7, 10 + k * 0.35f, 0.7);
                ShadowLogic.sound(p, ModSounds.BURST, 0.6f);
            });

            // ---- Рукавиці ----
            case SLAM -> after(p, 3, () -> slam(p, 4.8, 6 + k * 0.22f));
            case GRAB -> {
                LivingEntity t = ShadowLogic.lookTarget(p, p, 16);
                if (t == null) {
                    ShadowLogic.say(p, "no_target");
                    return false;
                }
                Vec3d pull = p.getPos().subtract(t.getPos());
                double boss = t.getMaxHealth() >= 100 ? 0.4 : 1;
                ShadowLogic.fx(t, new Net.Fx(Net.FX_BIND, t.getId(), p.getX(), p.getY() + 1, p.getZ(), 0, 0, 22));
                t.setVelocity(pull.multiply(0.24 * boss).add(0, 0.32, 0));
                t.velocityModified = true;
                hit(p, t, 4 + k * 0.15f);
            }
            case BARRAGE -> {
                LivingEntity t = ShadowLogic.lookTarget(p, p, 6);
                if (t == null) {
                    ShadowLogic.say(p, "no_target");
                    return false;
                }
                hold(p, t, 26);
                ShadowTasks.run(i -> {
                    if (!t.isAlive() || !p.isAlive() || t.squaredDistanceTo(p) > 64) return false;
                    if (i % 2 == 0) {
                        hit(p, t, 2.5f + k * 0.09f);
                        w.spawnParticles(ModParticles.DROP, t.getX(), t.getBodyY(0.6), t.getZ(), 5, 0.3, 0.3, 0.3, 0.1);
                        ShadowLogic.sound(t, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 0.7f + i * 0.04f);
                        Vec3d at = t.getPos().add((p.getRandom().nextDouble() - 0.5) * 0.7, t.getHeight() * (0.35 + p.getRandom().nextDouble() * 0.5), (p.getRandom().nextDouble() - 0.5) * 0.7);
                        ShadowLogic.fx(t, Net.Fx.at(Net.FX_BURST, at, 0.9f, 0, 7));
                    }
                    if (i >= 20) {
                        t.takeKnockback(2, p.getX() - t.getX(), p.getZ() - t.getZ());
                        return false;
                    }
                    return true;
                });
            }
            case METEOR -> {
                p.setVelocity(look.x * 0.5, 1.5, look.z * 0.5);
                p.velocityModified = true;
                ShadowTasks.run(t -> {
                    if (!p.isAlive()) return false;
                    p.fallDistance = 0;
                    if (t < 14) return true;
                    p.setVelocity(0, -2.8, 0);
                    p.velocityModified = true;
                    d.armSlam(7, 14 + k * 0.5f);
                    ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1.7f, 0, 20));
                    return false;
                });
            }

            // ---- Спис ----
            case LUNGE -> {
                p.setVelocity(look.x * 1.9, Math.max(0.1, look.y * 0.7), look.z * 1.9);
                p.velocityModified = true;
                charge(p, 8, 2.4, 7 + k * 0.22f, 0.3, false);
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 0.8f, 0, 11));
            }
            case UPPERCUT -> after(p, 2, () -> {
                for (LivingEntity e : cone(p, 6, 0.3)) {
                    hit(p, e, 7 + k * 0.2f);
                    e.setVelocity(0, 1.05, 0);
                    e.velocityModified = true;
                }
                Vec3d at = p.getPos().add(flat.multiply(2.5));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, ground(w, at), 1.6f, 0, 18));
            });
            case SPEAR_FOREST -> {
                Vec3d c = lookPoint(p, 18);
                spikes(p, c, 4.8, 9 + k * 0.3f, 0.35);
                for (LivingEntity e : ShadowLogic.enemies(p, c, 4.8)) hold(p, e, 50);
            }
            case DRAGON -> {
                p.setVelocity(look.x * 1.8, 0.75, look.z * 1.8);
                p.velocityModified = true;
                charge(p, 22, 2.6, 8 + k * 0.25f, 0.5, true);
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1.6f, 0, 26));
                d.armSlam(5.5, 11 + k * 0.35f);
            }

            // ---- Метальне копйо ----
            case THROW -> after(p, 2, () -> javelin(p, d, p.getYaw()));
            case TRIPLE -> {
                after(p, 2, () -> {
                    int side = 1 + Mastery.more(1);
                    for (int i = -side; i <= side; i++) javelin(p, d, p.getYaw() + i * 7);
                });
            }
            case RAIN -> {
                Vec3d c = lookPoint(p, 26);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, c, 4, 0, 46));
                int many = 18 + d.level / 3 + Mastery.more(10);
                ShadowTasks.run(t -> {
                    if (p.getWorld() != w) return false;
                    double a = p.getRandom().nextDouble() * Math.PI * 2, r = Math.sqrt(p.getRandom().nextDouble()) * 4;
                    ShadowBolt b = new ShadowBolt(p, w, 7 + k * 0.22f, 0);
                    b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, d));
                    b.setPosition(c.x + Math.cos(a) * r, c.y + 13, c.z + Math.sin(a) * r);
                    b.setVelocity(0, -1.6, 0);
                    w.spawnEntity(b);
                    return t < many;
                });
            }
            case THUNDER -> {
                ShadowBolt b = javelin(p, d, p.getYaw());
                b.boom = 5;
                b.boomDamage = 18 + k * 0.5f;
                b.thunder = true;
            }

            // ---- Лук ----
            case RAPID -> ShadowTasks.run(t -> {
                if (!p.isAlive()) return false;
                if (t % 3 == 0) {
                    bolt(p, 5 + k * 0.17f, p.getPitch(), p.getYaw(), 3, 1);
                    ShadowLogic.sound(p, SoundEvents.ENTITY_ARROW_SHOOT, 1.1f);
                }
                return t < 15 + 3 * Mastery.more(2);
            });
            case FAN -> {
                int n = 11 + 2 * Mastery.more(2);
                for (int i = 0; i < n; i++) bolt(p, 5 + k * 0.16f, p.getPitch(), p.getYaw() + (i - n / 2) * 6, 2.8f, 0.4f);
            }
            case WEB -> bolt(p, 5, p.getPitch(), p.getYaw(), 2.4f, 0.2f).web = 5;
            case STARS -> {
                List<LivingEntity> targets = ShadowLogic.enemies(p, p.getPos(), 26);
                targets.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(p)));
                int n = 12 + d.level / 8 + Mastery.more(6);
                ShadowTasks.run(t -> {
                    if (!p.isAlive() || p.getWorld() != w) return false;
                    double a = t * Math.PI * 2 / n;
                    ShadowBolt b = new ShadowBolt(p, w, 7 + k * 0.2f, 0);
                    b.setPosition(p.getX() + Math.cos(a) * 1.6, p.getEyeY() + 1, p.getZ() + Math.sin(a) * 1.6);
                    b.setVelocity(Math.cos(a) * 0.35, 0.75, Math.sin(a) * 0.35);
                    if (!targets.isEmpty()) b.homing = targets.get(t % targets.size());
                    w.spawnEntity(b);
                    return t < n - 1;
                });
            }

            // ---- Коса ----
            case REAP -> after(p, 4, () -> {
                ShadowLogic.fx(p, Net.Fx.on(Net.FX_SLASH, p, (float) Math.toRadians(p.getYaw()), 0, 11));
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 5)) hit(p, e, 9 + k * 0.2f);
            });
            case HARVEST -> after(p, 4, () -> {
                float healed = 0;
                for (LivingEntity e : cone(p, 7, 0.25)) {
                    hit(p, e, 8 + k * 0.25f);
                    healed += 2 + k * 0.03f;
                }
                p.heal(healed);
                if (healed > 0) ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.SOULS, 0, 7, 26));
                ShadowLogic.fx(p, new Net.Fx(Net.FX_WAVE, 0, p.getX(), p.getY() + 1, p.getZ(), p.getYaw(), 2.6f, 7));
            });
            case SOUL_PULL -> {
                ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.SOULS, 0, 11, 30));
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 11)) {
                    Vec3d pull = p.getPos().subtract(e.getPos());
                    e.setVelocity(pull.multiply(0.22).add(0, 0.25, 0));
                    e.velocityModified = true;
                    hit(p, e, 3 + k * 0.1f);
                    ShadowLogic.fx(e, new Net.Fx(Net.FX_BIND, e.getId(), p.getX(), p.getY() + 1, p.getZ(), 0, 0, 20));
                }
            }
            // ---- Тіні босів ----
            case SKULLS -> Trophies.skulls(p, d);
            case BREATH -> Trophies.breath(p, d);
            case HEARTBEAT -> Trophies.heartbeat(p, d);
            case CURSE -> {
                if (!Trophies.curse(p, d)) return false;
            }
            case ABYSS -> Trophies.abyss(p, d);
            // ---- Ланцюг ----
            case LASSO -> {
                if (!Chains.lasso(p, d)) return false;
            }
            case MILL -> Chains.mill(p, d);
            case ANCHOR -> {
                if (!Chains.anchor(p, d)) return false;
            }
            case GALLOWS -> {
                if (!Chains.gallows(p, d)) return false;
            }
            case REAPER -> after(p, 4, () -> {
                float healed = 0;
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 7.5)) {
                    boolean weak = e.getHealth() < e.getMaxHealth() * 0.35f && e.getMaxHealth() < 100;
                    hit(p, e, weak ? 1000 : 14 + k * 0.45f);
                    healed += weak ? 5 : 2;
                }
                p.heal(healed);
                burst(p, p.getPos(), 7.5, 0);
                ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.MOON, 0, 7.5f, 24));
                for (int i = 0; i < 2; i++) ShadowLogic.fx(p, Net.Fx.on(Net.FX_SLASH, p, (float) Math.toRadians(p.getYaw() + i * 180), 0, 14));
                ShadowLogic.sound(p, ModSounds.BURST, 0.5f);
            });
        }
        ShadowLogic.sound(p, ModSounds.WHOOSH, 0.8f + p.getRandom().nextFloat() * 0.3f);
        return true;
    }

    // ---- Цеглинки, з яких складені навички ----

    static void hit(ServerPlayerEntity p, LivingEntity e, float amount) {
        if (amount <= 0) return;
        amount = Mastery.hard(amount) * power(p);
        e.timeUntilRegen = 0;
        if (e.damage(p.getDamageSources().playerAttack(p), amount)) Mastery.landed(p, e, amount);
        // Навички зброї теж ріжуть, лише рідше
        if (p.getMainHandStack().getItem() instanceof ShadowWeaponItem w) Limbs.strike(p, ShadowData.get(p), e, w.weapon, false, Agile.NONE, 0.3f);
    }

    /** Рана від дару навички: без множників і без нових дарів. */
    static void wound(ServerPlayerEntity p, LivingEntity e, float amount) {
        e.timeUntilRegen = 0;
        e.damage(p.getDamageSources().playerAttack(p), amount);
    }

    static void hold(ServerPlayerEntity p, LivingEntity e, int ticks) {
        ticks = Mastery.lasts(ticks);
        if (e.getMaxHealth() >= 100) ticks /= 3;
        e.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, ticks), p);
        ShadowLogic.fx(e, new Net.Fx(Net.FX_BIND, e.getId(), p.getX(), p.getY(), p.getZ(), 0, 0, ticks));
    }

    static void cleanse(ServerPlayerEntity p) {
        for (StatusEffectInstance e : new ArrayList<>(p.getStatusEffects())) if (Absorbed.harmful(e)) p.removeStatusEffect(e.getEffectType());
        p.extinguish();
    }

    static List<LivingEntity> cone(ServerPlayerEntity p, double range, double dot) {
        List<LivingEntity> list = ShadowLogic.enemies(p, p.getPos(), range);
        Vec3d look = p.getRotationVector();
        list.removeIf(e -> {
            Vec3d to = e.getPos().add(0, e.getHeight() / 2, 0).subtract(p.getEyePos());
            return to.length() > 1.5 && to.normalize().dotProduct(look) < dot;
        });
        return list;
    }

    static ShadowBolt bolt(ServerPlayerEntity p, float damage, float pitch, float yaw, float speed, float spread) {
        ShadowBolt b = new ShadowBolt(p, p.getServerWorld(), damage, 0);
        b.setVelocity(p, pitch, yaw, 0, speed, spread);
        p.getServerWorld().spawnEntity(b);
        return b;
    }

    private static ShadowBolt javelin(ServerPlayerEntity p, ShadowData d, float yaw) {
        ShadowBolt b = new ShadowBolt(p, p.getServerWorld(), 8 + d.level * 0.25f, d.level >= 25 ? 40 : 0);
        b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, d));
        b.setVelocity(p, p.getPitch(), yaw, 0, 2.4f, 0.4f);
        p.getServerWorld().spawnEntity(b);
        return b;
    }

    static void burst(ServerPlayerEntity p, Vec3d c, double radius, float damage) {
        if (damage > 0) for (LivingEntity e : ShadowLogic.enemies(p, c, radius)) {
            hit(p, e, damage);
            e.takeKnockback(1.1, c.x - e.getX(), c.z - e.getZ());
        }
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, c.add(0, 0.9, 0), (float) radius, 0, 14));
        p.getServerWorld().spawnParticles(ModParticles.DROP, c.x, c.y + 1, c.z, 30, 0.6, 0.6, 0.6, 0.35);
        ShadowLogic.sound(p, ModSounds.BURST, 0.8f + p.getRandom().nextFloat() * 0.25f);
    }

    /** Навичка б'є тоді, коли до ворога долітає лезо чи кулак, а не коли рука лише замахнулась. */
    static void after(ServerPlayerEntity p, int ticks, Runnable what) {
        ServerWorld w = p.getServerWorld();
        ShadowTasks.run(t -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (t < ticks) return true;
            what.run();
            return false;
        });
    }

    static void slam(ServerPlayerEntity p, double radius, float damage) {
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), radius)) {
            hit(p, e, damage);
            e.takeKnockback(1.2, p.getX() - e.getX(), p.getZ() - e.getZ());
        }
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), (float) radius, 0, 14));
        ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.CRATER, (float) radius, 24));
        p.getServerWorld().spawnParticles(ModParticles.DROP, p.getX(), p.getY() + 0.2, p.getZ(), 26, radius * 0.3, 0.1, radius * 0.3, 0.15);
        ShadowLogic.sound(p, ModSounds.SLAM, 0.85f + p.getRandom().nextFloat() * 0.2f);
    }

    static void spikes(ServerPlayerEntity p, Vec3d c, double radius, float damage, double launch) {
        for (LivingEntity e : ShadowLogic.enemies(p, c, radius + 0.5)) {
            hit(p, e, damage);
            if (e.getMaxHealth() < 100) {
                e.setVelocity(e.getVelocity().x, launch, e.getVelocity().z);
                e.velocityModified = true;
            }
        }
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, c, (float) radius, 0, 24));
        ShadowLogic.sound(p, ModSounds.SPIKES, 0.8f + p.getRandom().nextFloat() * 0.3f);
    }

    /** Шипи, що біжать землею вперед. */
    static void spikeLine(ServerPlayerEntity p, int length, double radius, float damage, double launch) {
        Vec3d start = p.getPos(), dir = Vec3d.fromPolar(0, p.getYaw());
        ServerWorld w = p.getServerWorld();
        ShadowTasks.run(t -> {
            if (t % 2 == 0) spikes(p, ground(w, start.add(dir.multiply(1.5 + t))), radius, damage, launch);
            return t < length;
        });
    }

    /** Лезо з рідини, що летить уперед крізь усіх. */
    static void wave(ServerPlayerEntity p, float size, int ticks, float damage) {
        Vec3d start = p.getPos().add(0, 0.2, 0), dir = Vec3d.fromPolar(0, p.getYaw());
        List<LivingEntity> done = new ArrayList<>();
        ShadowLogic.fx(p, new Net.Fx(Net.FX_WAVE, 0, start.x, start.y + 0.8, start.z, p.getYaw(), size, ticks));
        ShadowTasks.run(t -> {
            for (LivingEntity e : ShadowLogic.enemies(p, start.add(dir.multiply(t * WAVE_SPEED)), size + 0.8)) {
                if (done.contains(e)) continue;
                done.add(e);
                hit(p, e, damage);
            }
            return t < ticks;
        });
    }

    public static final double WAVE_SPEED = 0.95;

    static void beam(ServerPlayerEntity p, double length, double width, float damage) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVector();
        List<LivingEntity> done = new ArrayList<>();
        for (double t = 1; t < length; t++) {
            for (LivingEntity e : ShadowLogic.enemies(p, eye.add(look.multiply(t)), width + 0.9)) {
                if (done.contains(e)) continue;
                done.add(e);
                hit(p, e, damage);
            }
        }
        ShadowLogic.fx(p, new Net.Fx(Net.FX_BEAM, (int) length, eye.x, eye.y - 0.3, eye.z, p.getYaw(), p.getPitch(), 14));
        ShadowLogic.sound(p, ModSounds.BURST, 0.7f);
    }

    /** Поки гравець летить, ранить усіх на шляху. */
    private static void charge(ServerPlayerEntity p, int ticks, double radius, float damage, double knock, boolean trail) {
        List<LivingEntity> done = new ArrayList<>();
        ShadowTasks.run(t -> {
            if (!p.isAlive()) return false;
            p.fallDistance = 0;
            for (LivingEntity e : ShadowLogic.enemies(p, p.getPos().add(0, 0.8, 0), radius)) {
                if (done.contains(e)) continue;
                done.add(e);
                hit(p, e, damage);
                e.takeKnockback(knock, p.getX() - e.getX(), p.getZ() - e.getZ());
            }
            if (trail || t % 2 == 0) ShadowLogic.puff(p, 6);
            return t < ticks;
        });
    }

    /** Точка на землі, куди дивиться гравець. */
    static Vec3d lookPoint(ServerPlayerEntity p, double range) {
        HitResult hit = p.raycast(range, 1, false);
        Vec3d at = hit.getPos().subtract(p.getRotationVector().multiply(0.3));
        LivingEntity near = ShadowLogic.lookTarget(p, p, range);
        return ground(p.getServerWorld(), near != null ? near.getPos() : at);
    }

    static Vec3d ground(ServerWorld w, Vec3d at) {
        BlockPos.Mutable pos = new BlockPos.Mutable(at.x, at.y + 1, at.z);
        for (int i = 0; i < 24; i++) {
            if (!w.getBlockState(pos).getCollisionShape(w, pos).isEmpty()) return new Vec3d(at.x, pos.getY() + 1, at.z);
            pos.move(0, -1, 0);
        }
        return at;
    }

    // ---- Переміщення ----

    static boolean fits(ServerPlayerEntity p, Vec3d at) {
        // Під бедроком теж порожньо, але це вже не світ
        if (at.y < p.getWorld().getBottomY() + 1 || !p.getWorld().getWorldBorder().contains(at.x, at.z)) return false;
        double half = p.getWidth() / 2;
        return p.getWorld().isSpaceEmpty(p, new Box(at.x - half, at.y + 0.01, at.z - half, at.x + half, at.y + p.getHeight(), at.z + half));
    }

    static void move(ServerPlayerEntity p, Vec3d at) {
        p.teleport(p.getServerWorld(), at.x, at.y, at.z, p.getYaw(), p.getPitch());
        p.fallDistance = 0;
    }

    static void behind(ServerPlayerEntity p, LivingEntity t, boolean turn) {
        // Найкраще просто за спиною, та якщо там стіна - збоку; у блок не вкидаємо ніколи
        Vec3d to = null;
        for (int turnBy : new int[]{180, 150, 210, 120, 240, 90, 270, 45, 315, 0}) {
            for (double up : new double[]{0, 0.5, 1}) {
                Vec3d at = t.getPos().add(Vec3d.fromPolar(0, t.getYaw() + turnBy).multiply(1 + t.getWidth() * 0.5)).add(0, up, 0);
                if (to == null && fits(p, at)) to = at;
            }
        }
        ShadowLogic.puff(p, 8);
        if (to != null) {
            Vec3d face = t.getPos().subtract(to);
            float yaw = (float) Math.toDegrees(Math.atan2(-face.x, face.z));
            p.teleport(p.getServerWorld(), to.x, to.y, to.z, turn ? yaw : p.getYaw(), 0);
            // Ціль у небі: м'яко опустити, а не впустити
            if (to.y - ground(p.getServerWorld(), to).y > 4) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 60, 0, false, false));
        }
        p.fallDistance = 0;
    }

    /** Крок крізь тіні: темрява потрібна і тут, і там. */
    static boolean step(ServerPlayerEntity p, ShadowData d, double range, boolean needsDark) {
        ServerWorld w = p.getServerWorld();
        HitResult hit = p.raycast(range, 1, false);
        Vec3d at = hit.getPos();
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            at = at.add(Vec3d.of(block.getSide().getVector()).multiply(0.45));
            if (block.getSide().getAxis().isVertical()) at = new Vec3d(at.x, block.getSide().getOffsetY() > 0 ? block.getPos().getY() + 1 : at.y - p.getHeight(), at.z);
        }
        Vec3d floor = ground(w, at.subtract(0, 1, 0));
        if (at.y - floor.y < 5) at = new Vec3d(at.x, Math.max(floor.y, at.y - 1.6), at.z);
        Vec3d found = null;
        for (double up = 0; up <= 2 && found == null; up += 0.5) if (fits(p, at.add(0, up, 0))) found = at.add(0, up, 0);
        if (found == null) {
            ShadowLogic.say(p, "no_space");
            return false;
        }
        if (needsDark && (!ShadowLogic.isDark(p) || w.getLightLevel(BlockPos.ofFloored(found)) > 7)) {
            ShadowLogic.say(p, "need_dark");
            return false;
        }
        ShadowLogic.puddle(p, 1.1f, 28);
        ShadowLogic.puff(p, 14);
        ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.9f, 18));
        move(p, found);
        ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.9f, 18));
        ShadowLogic.puddle(p, 1.1f, 28);
        ShadowLogic.puff(p, 14);
        ShadowLogic.sound(p, ModSounds.STEP, 1);
        return true;
    }

    // ---- Поглинання ----

    private static boolean absorb(ServerPlayerEntity p, ShadowData d) {
        LivingEntity t = ShadowLogic.lookTarget(p, p, 7);
        if (t != null && Absorbed.edible(d, t)) {
            eat(p, d, t);
            return true;
        }
        Absorbed has = Absorbed.byName(d.absorbed);
        if (has == null || d.charges <= 0) {
            ShadowLogic.say(p, t == null ? "nothing_absorbed" : "too_strong");
            return false;
        }
        if (!has.use(p, d)) return false;
        if (--d.charges <= 0) d.absorbed = "";
        return true;
    }

    /** Калюжа розступається, щупальця тягнуть моба вниз. */
    private static void eat(ServerPlayerEntity p, ShadowData d, LivingEntity t) {
        d.absorbed = Absorbed.of(t).name();
        d.absorbedFrom = Registries.ENTITY_TYPE.getId(t.getType()).toString();
        Echoes.eaten(p, t);
        d.charges = 3 + d.level / 10 + Mastery.more(2);
        Path.done(p, Path.ABSORB);
        t.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, 60));
        t.setInvulnerable(true);
        t.addCommandTag(EATEN); // якщо світ закриють посеред трапези, надкушений моб не лишиться назавжди
        t.noClip = true;
        t.setNoGravity(true);
        ShadowLogic.fx(t, new Net.Fx(Net.FX_BIND, t.getId(), p.getX(), p.getY(), p.getZ(), 0, 0, 40));
        ShadowLogic.fx(t, Net.Fx.at(Net.FX_JAWS, t.getPos(), t.getWidth() * 0.75f + 0.45f, t.getHeight(), 40));
        ShadowLogic.sound(p, ModSounds.ABSORB, 1);
        ShadowLogic.addXp(p, d, Math.min(150, 6 + (int) (t.getMaxHealth() / 3)));
        p.sendMessage(net.minecraft.text.Text.translatable("msg.shadowself.absorbed", t.getType().getName(),
                net.minecraft.text.Text.translatable("absorbed.shadowself." + d.absorbed.toLowerCase(java.util.Locale.ROOT)), d.charges)
                .withColor(ShadowSelf.VIOLET), false);
        ShadowTasks.run(i -> {
            if (t.isRemoved()) return false;
            if (i > 6) t.setPosition(t.getX(), t.getY() - t.getHeight() / 20, t.getZ());
            if (i < 28) return true;
            t.discard();
            return false;
        });
    }

    static final String EATEN = "shadowself_eaten";

    static void lightning(ServerWorld w, Vec3d at) {
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(w);
        if (bolt == null) return;
        bolt.refreshPositionAfterTeleport(at);
        bolt.setCosmetic(true);
        w.spawnEntity(bolt);
    }
}
