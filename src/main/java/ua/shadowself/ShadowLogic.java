package ua.shadowself;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import net.minecraft.world.Difficulty;

import java.util.Comparator;
import java.util.List;

/** Уся серверна логіка здібностей. */
public class ShadowLogic {
    public static void init() {
        Trophies.init();
        tasks = net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.create(ShadowSelf.id("tasks"), b -> b.persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.INT)).copyOnDeath());
        calm = net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.create(ShadowSelf.id("calm"), b -> b.persistent(com.mojang.serialization.Codec.LONG).copyOnDeath());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ShadowTasks.tick();
            server.getWorlds().forEach(Wrath::tick);
            server.getWorlds().forEach(Witness::watch);
            Eclipse.tick(server);
            Uprain.tick(server);
            Lune.tick(server);
            Nameless.tick(server);
            for (net.minecraft.server.world.ServerWorld w : server.getWorlds()) Whistle.tick(w);
            Fair.tick(server);
            Seam.tick(server);
            Sky.tick(server);
            NightTrain.tick();
            Still.tick();
            Plea.tick(server);
            Impostor.tick(server);
            Keeper.tick(server);
            for (ServerPlayerEntity p : List.copyOf(server.getPlayerManager().getPlayerList())) tick(p);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Eclipse.open(server);
            Omen.open(server);
            Islet.open(server);
            Fair.open(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ShadowTasks.clear();
            AbyssWhale.forget();
            Memories.clear();
            Depths.clear();
            Fauna.clear();
            Chimes.clear();
            Lost.clear();
            Lair.clear();
            Commune.clear();
            Duet.clear();
            Plea.clear();
            Rope.clear();
            Impostor.clear();
            Wits.clear();
            Pit.clear();
            Carry.clear();
            Odd.clear();
            Dreams.clear();
            Angling.clear();
            Canvas.clear();
            Music.clear();
            Morph.clear();
            ShadowNail.clear();
            Seam.clear();
            Relief.clear();
            Echoes.clear();
            Lent.clear();
            Gulp.clear();
            Orchard.clear();
            Puppet.clear();
            Sky.clear();
            Stars.clear();
            NightTrain.clear();
            Fright.clear();
            UnderBed.clear();
            Gossip.clear();
            Stranger.clear();
            Still.clear();
            Mastery.clear();
            Debt.clear();
            Palsy.clear();
            HideSeek.clear();
            Dread.clear();
            Grudge.clear();
            Feud.clear();
            Tracker.clear();
            Siege.clear();
            Pals.clear();
            Hollow.clear();
            Sightless.clear();
            Hush.clear();
            Straw.clear();
            Dice.clear();
            Omen.clear();
            Uprain.clear();
            Nameless.clear();
            Gloam.clear();
            Lune.clear();
            Brolly.clear();
            Whistle.clear();
            PaintedDoor.clear();
            Burden.clear();
            Bout.clear();
            Stalker.clear();
            Sight.clear();
            Witness.clear();
            Visits.clear();
            Hearth.clear();
            Eclipse.clear();
            Fair.clear();
            Curios.clear();
            Chores.clear();
            Wrath.clear();
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.player;
            ShadowData d = ShadowData.get(p);
            reset(d);
            Path.join(p, d);
            Lore.join(p, d);
            Saga.join(p);
            Eclipse.join(p);
            Omen.join(p);
            Islet.join(p);
            Fair.join(p);
            Echoes.send(p);
            Mastery.send(p);
            Abyss.send(p);
            Keeper.join(p);
            Beast.send(p);
            if (!d.greeted) {
                d.greeted = true;
                p.sendMessage(Text.translatable("msg.shadowself.welcome", Text.keybind("key.shadowself.menu")).withColor(ShadowSelf.VIOLET), false);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ShadowData d = ShadowData.get(handler.player);
            Gulp.leave(handler.player);
            Keeper.leave(handler.player);
            for (ShadowEntity s : d.shadows) s.discard();
            if (d.boss != null) d.boss.discard();
            if (d.lord != null) {
                RiftLord lord = d.lord;
                RiftLord.refund(handler.player);
                lord.discard();
            }
            Palsy.leave(handler.player);
            HideSeek.leave(handler.player);
            Mastery.forget(handler.player);
            if (d.rift != null) d.rift.vanish();
            if (d.steed != null) {
                if (handler.player.getVehicle() == d.steed) handler.player.stopRiding();
                d.steed.discard();
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            ShadowData d = ShadowData.get(newPlayer);
            reset(d);
            if (alive) return;
            d.energy = d.maxEnergy() / 2;
            Lore.back(newPlayer);
            Gulp.leave(newPlayer);
        });
        EntityTrackingEvents.START_TRACKING.register((entity, watcher) -> {
            if (entity instanceof ServerPlayerEntity p) ServerPlayNetworking.send(watcher, packet(p, ShadowData.get(p)));
        });

        // Досвід і есенція за вбивства (удари тіней-охоронців теж рахуються власнику)
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, killer, killed) -> {
            if (!(killer instanceof ServerPlayerEntity p) || killed instanceof ShadowEntity || killed instanceof RebelShadow r && r.isClone()) return;
            ShadowData d = ShadowData.get(p);
            boolean usesShadow = d.active() || d.weapon >= 0 || !d.shadows.isEmpty();
            int xp = Math.min(150, 3 + (int) (killed.getMaxHealth() / 5));
            addXp(p, d, usesShadow ? xp * 3 / 2 : xp);
            if (p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.SCYTHE) Special.soul(p, d, killed);
            if (killed instanceof Monster) {
                float chance = isDark(p) ? 0.15f : 0.07f;
                if (killed.getMaxHealth() >= 100) chance = 1;
                if (world.random.nextFloat() < chance) killed.dropStack(new ItemStack(ModItems.ESSENCE));
            }
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.getCommandTags().contains(Skills.EATEN)) entity.discard();
        });
        // Звичайним мечем чи кулаком: тіні все одно б'ють услід за власником
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (player instanceof ServerPlayerEntity p && !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem) && target instanceof LivingEntity) {
                ShadowData d = ShadowData.get(p);
                d.pack.joint(p, d, 0);
            }
            return ActionResult.PASS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayerEntity p) || allowDamage(p, source, amount));
    }

    private static void reset(ShadowData d) {
        for (ShadowEntity s : d.shadows) s.discard();
        d.shadows.clear();
        d.controlled = null;
        d.flags = 0;
        d.weapon = -1;
        d.sentFlags = -1;
        d.blockedAt = d.flapAt = -1000;
        d.mirrorUntil = 0;
        d.slamRadius = 0;
        d.pressedAt = d.parryUntil = d.riposteUntil = d.markUntil = d.morphAt = -1000;
        d.souls = 0;
        d.marked = null;
        d.stuck = null;
        if (d.steed != null) d.steed.discard();
        d.steed = null;
        d.pack.reset();
        java.util.Arrays.fill(d.readyAt, 0);
    }

    // ---- Захист ----

    private static boolean allowDamage(ServerPlayerEntity p, DamageSource source, float amount) {
        ShadowData d = ShadowData.get(p);
        long now = p.getWorld().getTime();
        Entity attacker = source.getAttacker();
        if (!p.isInvulnerableTo(source) && !Agile.allowDamage(p, d, source, amount)) return false;
        if (attacker == null || attacker == p || p.isInvulnerableTo(source)) return true;
        if (now <= d.parryUntil && Special.parried(p, d, source, attacker, amount)) return false;

        if (!source.isIn(DamageTypeTags.BYPASSES_SHIELD) && d.pack.shield(p, d, attacker)) return false; // тінь зі строю закрила собою
        // Авто-щит ловить удар сам, без кнопок
        if (d.has(ShadowData.SHIELD) && !source.isIn(DamageTypeTags.BYPASSES_SHIELD)) {
            long since = now - d.blockedAt;
            if (since >= 0 && since < 10) return false;
            if ((since < 0 || since >= 70 - d.level) && d.spend(8 + amount * 2)) {
                d.blockedAt = now;
                sound(p, ModSounds.SHIELD, 0.85f + p.getRandom().nextFloat() * 0.3f);
                Vec3d from = source.getPosition() != null ? source.getPosition() : attacker.getPos();
                Vec3d to = from.subtract(p.getPos());
                fx(p, new Net.Fx(Net.FX_BLOCK, p.getId(), from.x, from.y, from.z, (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0, 18));
                Vec3d at = p.getPos().add(to.multiply(1, 0, 1).normalize().multiply(1.1)).add(0, p.getHeight() * 0.55, 0);
                p.getServerWorld().spawnParticles(ModParticles.DROP, at.x, at.y, at.z, 14, 0.25, 0.35, 0.25, 0.08);
                return false;
            }
        }
        // Дзеркало тіні повертає удар
        if (now < d.mirrorUntil && attacker instanceof LivingEntity enemy && !source.isOf(DamageTypes.THORNS)) {
            enemy.timeUntilRegen = 0;
            enemy.damage(p.getDamageSources().thorns(p), amount * 1.5f);
            puff(enemy, 8);
            if (p.getRandom().nextFloat() < 0.5f) return false;
        }
        // Броня 5-го ступеня сковує нападника
        if (d.has(ShadowData.ARMOR) && d.armorTier() >= 5 && attacker instanceof MobEntity mob && p.getRandom().nextFloat() < 0.3f) {
            mob.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, 40));
        }
        return true;
    }

    /** Скільки досвіду на день дає спокій сповна: вісім хвилин по одиниці що півтори секунди. Далі лише крихти. */
    private static final int CALM = 320;
    private static net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> calm;

    private static boolean pays(int today) {
        return today < CALM || today % 12 == 0;
    }

    /** Для перевірки: скільки досвіду дадуть стільки митей спокою за один день. */
    public static int quiet(ServerPlayerEntity p, int beats) {
        int all = 0;
        for (int i = 0; i < beats; i++) if (pays(i)) all++;
        return all;
    }

    private static void calm(ServerPlayerEntity p, ShadowData d) {
        long day = Rifts.day(p.getServer().getOverworld()), was = p.getAttachedOrElse(calm, 0L);
        int today = was >>> 20 == day ? (int) (was & 0xFFFFF) : 0;
        p.setAttached(calm, day << 20 | Math.min(0xFFFFF, today + 1));
        if (pays(today)) addXp(p, d, 1);
        if (today == CALM) say(p, "calm_spent");
    }

    // ---- Щотіка ----

    private static void tick(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        d.shadows.removeIf(Entity::isRemoved);
        if (p.age % 5 == 0) for (ShadowEntity s : d.shadows) s.stray(p);
        RiftLord.watch(p, d);
        if (d.fighting() && (d.boss.getWorld() != p.getWorld() || d.boss.squaredDistanceTo(p) > 72 * 72)) {
            say(p, "rebel_left");
            Lore.say(p, Lore.Line.REBEL_LEFT);
            d.boss.discard();
        }
        Vec3d here = p.getPos();
        d.drift = d.wasAt == null || d.wasAt.squaredDistanceTo(here) > 9 ? Vec3d.ZERO : d.drift.lerp(here.subtract(d.wasAt), 0.35);
        d.wasAt = here;
        if (!p.isAlive() || p.isSpectator()) {
            if (d.active() || d.weapon >= 0) dissolve(p, d);
            sync(p, d);
            return;
        }
        boolean dark = isDark(p);
        ServerWorld w = p.getServerWorld();

        if (d.has(ShadowData.MEDITATE)) {
            if (p.getPos().squaredDistanceTo(d.meditatePos) > 0.1 || p.hurtTime > 0) {
                d.set(ShadowData.MEDITATE, false);
                say(p, "meditate_off");
            } else {
                if (p.age % 30 == 0) calm(p, d);
                if (p.age % 6 == 0) w.spawnParticles(ModParticles.SPARK, p.getX(), p.getY() + 0.4, p.getZ(), 2, 0.7, 0.3, 0.7, 0.01);
            }
        }

        if (d.steed != null && (d.steed.isRemoved() || d.steed.melting())) d.steed = null;
        ShadowSteed steed = ShadowSteed.under(p);
        d.set(ShadowData.STEED, steed != null);
        d.pack.tick(p, d);
        boolean wings = d.has(ShadowData.WINGS);
        d.set(ShadowData.SWIM_READY, d.swim && d.level >= ShadowData.LV_SWIM && !d.has(ShadowData.LENT));
        // У воді руки й ноги самі стають тіньовими, крила для цього не потрібні
        d.set(ShadowData.SWIM, d.has(ShadowData.SWIM_READY) && !d.has(ShadowData.FORM) && p.isTouchingWater()
                && (p.isSubmergedInWater() || p.isSwimming() || !p.isOnGround()));

        d.set(ShadowData.TAMED, d.tamed);
        d.set(ShadowData.TROPHY, Trophies.any(d));
        d.set(ShadowData.TRICKS, d.level >= ShadowData.LV_TRICKS);
        d.set(ShadowData.RESTLESS, d.level == ShadowData.LV_REBEL && !d.tamed);
        puddleForm(p, d);
        if (d.has(ShadowData.PUDDLE)) Abyss.seep(p, d);
        Abyss.tick(p, d);
        Agile.tick(p, d);
        landing(p, d);

        // Витрати й відновлення
        float drain = 0;
        if (d.has(ShadowData.FORM)) drain += d.has(ShadowData.PUDDLE) ? 0.15f : 0.30f;
        if (d.has(ShadowData.ARMOR)) drain += 0.05f + d.armorTier() * 0.02f;
        if (wings) drain += 0.05f;
        if (d.has(ShadowData.MORPH)) drain += 0.06f + 0.05f * Math.max(0, d.size - 1);
        if (d.has(ShadowData.SWIM)) drain += 0.05f;
        if (d.has(ShadowData.SHIELD)) drain += 0.05f;
        if (d.weapon >= 0) drain += 0.04f;
        drain += Math.min(40, d.shadows.size()) * 0.03f;
        if (steed != null) drain += 0.07f + (steed.gallops() ? 0.09f : 0) + (steed.wall() != null ? 0.2f : 0) + (steed.onFluid() ? 0.05f : 0);
        if (d.infinite()) {
            d.energy = d.maxEnergy();
        } else {
            d.energy = MathHelper.clamp(d.energy + d.regen(dark) * Music.lift(p, d) - d.cost(drain), 0, d.maxEnergy());
            if (d.energy <= 0 && drain > 0) {
                dissolve(p, d);
                say(p, "exhausted");
            }
        }

        // Зброю викинули чи сховали в скриню: тінь більше не тримає цієї форми
        if (d.weapon >= 0 && p.age % 5 == 0 && !holds(p, d.weapon) && !p.currentScreenHandler.getCursorStack().isOf(ModItems.WEAPONS[d.weapon])) d.weapon = -1;
        attributes(p, d);
        Rifts.tick(p, d);
        if (p.age % 10 == 0) effects(p, d);
        if (wings) p.fallDistance = 0;
        if (d.has(ShadowData.FORM)) {
            p.fallDistance = 0;
            if (p.age % 5 == 0 && (dark || d.level >= 30 || d.has(ShadowData.PUDDLE))) {
                for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(24), m -> m.getTarget() == p)) m.setTarget(null);
            }
        }
        Carry.tick(p, d);
        Odd.tick(p, d);
        Palsy.tick(p, d);
        Dreams.tick(p, d);
        Angling.tick(p, d);
        Canvas.tick(p);
        Music.tick(p, d);
        Morph.tick(p, d);
        Relief.tick(p, d);
        Echoes.tick(p, d);
        Debt.tick(p, d);
        HideSeek.tick(p, d);
        Sight.tick(p, d);
        Grudge.tick(p, d);
        Feud.tick(p, d);
        Tracker.tick(p, d);
        Brood.tick(p, d);
        Veiled.tick(p, d);
        Hush.tick(p, d);
        Rime.tick(p, d);
        Straw.tick(p, d);
        Dice.tick(p, d);
        Reckoner.tick(p, d);
        Limner.tick(p, d);
        Brolly.tick(p, d);
        Gloam.tick(p, d);
        Vane.tick(p);
        Stilter.tick(p, d);
        Diver.tick(p, d);
        Isle.tick(p, d);
        Twain.tick(p, d);
        Smithy.tick(p, d);
        Squall.tick(p, d);
        Curator.tick(p, d);
        Tug.tick(p, d);
        Balloon.tick(p, d);
        Burden.tick(p, d);
        Siege.tick(p, d);
        Pals.tick(p, d);
        Hollow.tick(p, d);
        Sightless.tick(p, d);
        Stalker.tick(p, d);
        Beast.tick(p);
        FalseLight.tick(p, d);
        Changeling.tick(p, d);
        Swarm.tick(p, d);
        HutSnail.tick(p, d);
        Lent.tick(p, d);
        Gulp.tick(p, d);
        Puppet.tick(p, d);
        Stars.tick(p, d);
        NightTrain.tick(p, d);
        Fright.tick(p, d);
        UnderBed.tick(p, d);
        Gossip.tick(p, d);
        Stranger.tick(p, d);
        Witness.tick(p, d);
        Visits.tick(p);
        Path.tick(p, d);
        Lore.tick(p, d);
        Saga.tick(p, d);
        Curios.tick(p);
        sync(p, d);
    }

    /** У формі тіні присів - розтікся калюжею. Назад лише там, де вистачає місця. */
    private static void puddleForm(ServerPlayerEntity p, ShadowData d) {
        boolean was = d.has(ShadowData.PUDDLE);
        boolean now = d.has(ShadowData.FORM) && p.isSneaking() && !p.getAbilities().flying;
        if (was && !now && !fitsHuman(p, p.getPos())) {
            Vec3d free = nearestRoom(p);
            if (free == null) now = true; // під дверима чи в щілині лишається калюжею
            else p.requestTeleport(free.x, free.y, free.z);
        }
        if (now && p.age % 3 == 0 && Seep.inside(p) != null) Path.done(p, Path.SLIT);
        if (was == now) return;
        d.set(ShadowData.PUDDLE, now);
        p.calculateDimensions();
        puddle(p, 1.2f, 22);
        puff(p, 10);
        sound(p, now ? ModSounds.FLOW_OUT : ModSounds.FLOW_IN, now ? 0.8f : 1.15f);
    }

    private static boolean fitsHuman(ServerPlayerEntity p, Vec3d at) {
        // На стелі й стіні одразу шукаємо місце на повен зріст, на підлозі досить проповзти
        int side = ShadowData.get(p).surface;
        return roomy(p, at, side > 1 ? 1.8 : 0.6);
    }

    private static boolean roomy(ServerPlayerEntity p, Vec3d at, double height) {
        return p.getWorld().isSpaceEmpty(null, new Box(at.x - 0.299, at.y + 0.01, at.z - 0.299, at.x + 0.299, at.y + height, at.z + 0.299));
    }

    /** Найближче місце, де можна знову стати людиною: трохи вбік, а зі стелі - вниз. */
    private static Vec3d nearestRoom(ServerPlayerEntity p) {
        for (double height : new double[]{1.8, 0.6}) {
            for (double down = 0; down <= 1.7; down += 0.17) for (double r = 0; r <= 0.55; r += 0.18) for (int i = 0; i < 8; i++) {
                Vec3d at = p.getPos().add(Math.cos(i * Math.PI / 4) * r, -down, Math.sin(i * Math.PI / 4) * r);
                if (roomy(p, at, height)) return at;
                if (r == 0) break;
            }
        }
        return null;
    }

    /** Приземлення після піке, метеора чи стрибка дракона. */
    private static void landing(ServerPlayerEntity p, ShadowData d) {
        if (d.slamRadius <= 0) return;
        p.fallDistance = 0;
        if (!p.isOnGround()) d.slamAirborne = true;
        if (d.slamAirborne && (p.isOnGround() || p.isTouchingWater())) {
            Mastery.with(d.slamCast, () -> {
                Skills.slam(p, d.slamRadius, d.slamDamage);
                Skills.spikes(p, p.getPos(), d.slamRadius * 0.7, 0, 0.2);
            });
            d.slamRadius = 0;
        } else if (++d.slamTicks > 80) {
            d.slamRadius = 0;
        }
    }

    /** Енергія скінчилась: усе розсіюється. */
    static void dissolve(ServerPlayerEntity p, ShadowData d) {
        d.flags = d.has(ShadowData.PUDDLE) && !fitsHuman(p, p.getPos()) ? ShadowData.PUDDLE : 0;
        d.weapon = -1;
        removeWeapons(p);
        for (ShadowEntity s : d.shadows) s.mode = ShadowEntity.Mode.RETURN;
        if (d.steed != null) d.steed.melt();
        attributes(p, d);
        puff(p, 25);
    }

    static void attributes(ServerPlayerEntity p, ShadowData d) {
        boolean form = d.has(ShadowData.FORM), armor = d.has(ShadowData.ARMOR), swim = d.has(ShadowData.SWIM);
        int tier = d.armorTier();
        boolean weapon = p.getMainHandStack().getItem() instanceof ShadowWeaponItem;
        var add = EntityAttributeModifier.Operation.ADD_VALUE;
        var mul = EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE;

        mod(p, EntityAttributes.GENERIC_SCALE, "form_size", (form || d.has(ShadowData.MORPH)) && !d.has(ShadowData.PUDDLE) ? d.size - 1 : 0, add);
        double[] shape = Morph.body(p, d);
        mod(p, EntityAttributes.GENERIC_MAX_HEALTH, "shape_health", shape[0], add);
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, "shape_damage", shape[1], add);
        mod(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, "shape_speed", shape[2], mul);
        mod(p, EntityAttributes.GENERIC_JUMP_STRENGTH, "shape_jump", shape[3], add);
        mod(p, EntityAttributes.GENERIC_STEP_HEIGHT, "shape_step", shape[4], add);
        mod(p, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, "shape_weight", shape[5], add);
        mod(p, EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE, "shape_reach", shape[6], add);
        mod(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, "shape_fall", shape[7], add);
        mod(p, EntityAttributes.PLAYER_SNEAKING_SPEED, "puddle_speed", d.has(ShadowData.PUDDLE) ? 0.9 : 0, add);
        mod(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, "form_speed", form ? 0.25 + d.level * 0.012 : 0, mul);
        mod(p, EntityAttributes.GENERIC_STEP_HEIGHT, "form_step", form && !d.has(ShadowData.PUDDLE) ? 0.6 : 0, add);

        // Унизу все легше: стрибок вищий, падіння довше
        boolean deep = Abyss.within(p);
        mod(p, EntityAttributes.GENERIC_GRAVITY, "abyss_gravity", deep ? -0.38 : 0, mul);
        mod(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, "abyss_fall", deep ? 12 : 0, add);

        // Дари Погаслих, чиї спогади вже повернуто
        Abyss.Data a = Abyss.get(p);
        d.gift = (a.has(AbyssLand.VERES) ? 1.3f : 1) * Commune.gift(p);
        mod(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, "gift_yar", a.has(AbyssLand.YAR) ? 0.08 : 0, mul);
        mod(p, EntityAttributes.GENERIC_MAX_HEALTH, "gift_tur", a.has(AbyssLand.TUR) ? 6 : 0, add);
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, "gift_hlod", a.has(AbyssLand.HLOD) && weapon ? 0.1 : 0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        // Дари щоденної глибини діють, доки триває спуск
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, "pit_blade", 0.15 * Pit.gifts(p, Pit.Gift.BLADE), EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        mod(p, EntityAttributes.GENERIC_MAX_HEALTH, "pit_hide", 4 * Pit.gifts(p, Pit.Gift.HIDE), add);
        mod(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, "pit_step", 0.07 * Pit.gifts(p, Pit.Gift.STEP), mul);
        mod(p, EntityAttributes.GENERIC_GRAVITY, "dream_gravity", Dreams.lift(p), add);
        mod(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, "spirit", d.has(ShadowData.SPIRIT) ? -0.08 : 0, mul);
        mod(p, EntityAttributes.GENERIC_STEP_HEIGHT, "spirit_step", d.has(ShadowData.SPIRIT) ? 0.5 : 0, add);
        mod(p, EntityAttributes.GENERIC_GRAVITY, "pit_gravity", Pit.ruled(p, Pit.Rule.LIGHT) ? -0.3 : 0, mul);

        mod(p, EntityAttributes.GENERIC_ARMOR, "armor", armor ? tier * 3.5 : 0, add);
        mod(p, EntityAttributes.GENERIC_ARMOR_TOUGHNESS, "toughness", armor ? tier * 2 : 0, add);
        mod(p, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, "armor_kb", armor ? tier * 0.1 : 0, add);

        mod(p, EntityAttributes.GENERIC_WATER_MOVEMENT_EFFICIENCY, "swim", swim ? 1 : 0, add);
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, "weapon_level", weapon && d.weapon >= 0 && d.weapon != ShadowWeapon.BOW.ordinal() ? d.level * 0.16 + Math.round(ShadowWeapon.values()[d.weapon].damage * d.rank(ShadowWeapon.values()[d.weapon]) * 10) / 100.0 : 0, add);
    }

    private static void mod(ServerPlayerEntity p, RegistryEntry<EntityAttribute> attribute, String name, double value, EntityAttributeModifier.Operation op) {
        EntityAttributeInstance inst = p.getAttributeInstance(attribute);
        if (inst == null) return;
        var id = ShadowSelf.id(name);
        EntityAttributeModifier current = inst.getModifier(id);
        if (current != null && current.value() == value) return;
        if (current != null) inst.removeModifier(id);
        if (value != 0) inst.addTemporaryModifier(new EntityAttributeModifier(id, value, op));
    }

    private static void effects(ServerPlayerEntity p, ShadowData d) {
        if (d.has(ShadowData.ARMOR)) {
            int tier = d.armorTier();
            if (tier >= 2) effect(p, StatusEffects.SPEED, 30, 0);
            if (tier >= 3) effect(p, StatusEffects.FIRE_RESISTANCE, 30, 0);
            if (tier >= 4) effect(p, StatusEffects.NIGHT_VISION, 240, 0);
            if (tier >= 6) {
                effect(p, StatusEffects.STRENGTH, 30, 1);
                if (p.getHealth() < p.getMaxHealth() && p.age % 40 == 0) p.heal(1);
            }
        }
        if (d.has(ShadowData.SWIM)) {
            effect(p, StatusEffects.DOLPHINS_GRACE, 30, 0);
            if (d.level >= 20) effect(p, StatusEffects.WATER_BREATHING, 30, 0);
        }
        if (d.controlled != null) effect(p, StatusEffects.NIGHT_VISION, 240, 0);
    }

    private static void effect(ServerPlayerEntity p, RegistryEntry<StatusEffect> e, int ticks, int amplifier) {
        p.addStatusEffect(new StatusEffectInstance(e, ticks, amplifier, true, false, false));
    }

    private static void sync(ServerPlayerEntity p, ShadowData d) {
        boolean changed = d.flags != d.sentFlags || d.level != d.sentLevel || d.surface != d.sentSurface;
        if (!changed && p.age % 4 != 0) return;
        Net.Sync m = packet(p, d);
        ServerPlayNetworking.send(p, m);
        if (changed) {
            d.sentFlags = d.flags;
            d.sentLevel = d.level;
            d.sentSurface = d.surface;
            for (ServerPlayerEntity other : PlayerLookup.tracking(p)) if (other != p) ServerPlayNetworking.send(other, m);
        }
    }

    private static Net.Sync packet(ServerPlayerEntity p, ShadowData d) {
        return new Net.Sync(p.getId(), d.flags, d.level, d.xp, d.energy, d.shadows.size(), d.size, d.weapon, d.absorbed, d.absorbedFrom, d.charges, d.has(ShadowData.PUDDLE) ? d.surface : 0, d.combos, d.awakened, Special.state(p, d), d.pack.state(d));
    }

    // ---- Дії гравця ----

    public static void action(ServerPlayerEntity p, int a) {
        if (a >= Net.READ) {
            Lore.read(p, a - Net.READ);
            return;
        }
        if (!p.isAlive() || p.isSpectator()) return;
        if (a == Net.BURDEN_PUSH || a == Net.BURDEN_THROW) {
            if (a == Net.BURDEN_PUSH) Burden.push(p);
            else Burden.toss(p);
            return;
        }
        if (Burden.carries(p) && a != Net.YES && a != Net.NO) { // руки зайняті серцем
            if (a >= Net.SKILL || a >= Net.WEAPON && a < Net.YES || a == Net.FORM || a == Net.WINGS || a == Net.STEED) say(p, "burden_hands");
            return;
        }
        ShadowData d = ShadowData.get(p);
        if (a == Net.WRIGGLE) {
            Palsy.wriggle(p);
            return;
        }
        if (d.has(ShadowData.INSIDE)) return; // його тут немає: він у картині
        if (d.has(ShadowData.SPIRIT) && !(a >= Net.MOVE && a < Net.STRIKE)) return; // поки тягне власне тіло, вміє лише ривок
        if (d.has(ShadowData.LENT) && !(a >= Net.MOVE && a < Net.STRIKE)) { // сьогодні ти просто людина
            say(p, Debt.pays(p) ? "debt_away" : HideSeek.hides(p) ? "hide_away" : "lend_away");
            return;
        }
        // Бій і перевтілення переривають медитацію, а посилати тіні можна й сидячи
        if (a == Net.FORM || a == Net.WINGS || a == Net.WEAPON_LAST || a == Net.WEAPON_OTHER || a == Net.WEAPON_NEXT || a >= Net.WEAPON && a < Net.SKILL) d.set(ShadowData.MEDITATE, false);
        if (a == Net.FAIR_SHOT) {
            FairGames.shoot(p);
            return;
        }
        if (a >= Net.MOVE && a < Net.STRIKE) {
            Agile.move(p, d, a - Net.MOVE);
            return;
        }
        if (a >= Net.STRIKE && a < Net.SKILL) {
            Agile.strike(p, d, a - Net.STRIKE);
            return;
        }
        switch (a) {
            // У меню ці дії - ті самі навички, що й на кнопках
            case Net.SCOUT -> Skills.use(p, Skill.SCOUT);
            case Net.GUARD -> Skills.use(p, Skill.GUARD);
            case Net.POCKET -> pocket(p, d);
            case Net.REBEL -> rebel(p, d);
            case Net.RECALL -> {
                for (ShadowEntity s : d.shadows) s.mode = ShadowEntity.Mode.RETURN;
                say(p, "recall");
            }
            case Net.BIND -> Skills.use(p, Skill.BIND);
            case Net.FORM -> toggle(p, d, ShadowData.FORM, ShadowData.LV_FORM, 10, "form");
            case Net.ARMOR -> toggle(p, d, ShadowData.ARMOR, ShadowData.LV_ARMOR, 15, "armor");
            case Net.WINGS -> toggle(p, d, ShadowData.WINGS, ShadowData.LV_WINGS, 10, "wings");
            case Net.SHIELD -> toggle(p, d, ShadowData.SHIELD, ShadowData.LV_SHIELD, 15, "shield");
            case Net.MEDITATE -> {
                if (d.has(ShadowData.PUDDLE) && Abyss.get(p).bottom > 0 && !Abyss.within(p)) {
                    Abyss.seepAnywhere(p, d);
                    return;
                }
                if (!d.has(ShadowData.MEDITATE) && !p.isOnGround()) return;
                d.meditatePos = p.getPos();
                toggle(p, d, ShadowData.MEDITATE, 1, 0, "meditate");
            }
            case Net.FLAP -> {
                if (!d.has(ShadowData.WINGS) || p.isOnGround()) return;
                long now = p.getWorld().getTime();
                if (now - d.flapAt < 5) return;
                d.flapAt = now;
                // Рух робить клієнт, тут лише оплата і ефекти
                if (!d.spend(8)) d.energy = 0;
                p.fallDistance = 0;
                sound(p, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 1.3f);
                puff(p, 10);
            }
            case Net.BIGGER -> resize(p, d, 1.2f);
            case Net.SMALLER -> resize(p, d, 1 / 1.2f);
            case Net.SWIMMING -> {
                if (locked(p, d, ShadowData.LV_SWIM)) return;
                d.swim = !d.swim;
                say(p, d.swim ? "swim_on" : "swim_off");
            }
            case Net.WEAPON_LAST -> weapon(p, d, d.weapon >= 0 ? d.weapon : d.lastWeapon);
            case Net.WEAPON_OTHER -> {
                int other = other(d);
                if (other >= 0) weapon(p, d, other);
            }
            case Net.WEAPON_NEXT -> {
                int n = ShadowWeapon.values().length, next = d.weapon >= 0 ? d.weapon : d.lastWeapon;
                for (int i = 1; i < n; i++) if (d.level >= ShadowWeapon.values()[(next + i) % n].level) {
                    weapon(p, d, (next + i) % n);
                    break;
                }
            }
            case Net.STOP_CONTROL -> d.controlled = null;
            case Net.STEED -> steed(p, d);
            case Net.PACK -> d.pack.quick(p, d);
            case Net.PACK_FORM -> d.pack.form(p, d);
            case Net.DANCE -> Music.join(p, d);
            case Net.MASK -> {
                if (!locked(p, d, Morph.LEVEL)) Morph.toggle(p, d);
            }
            case Net.RHYTHM -> Music.rhythm(p, d);
            case Net.VIAL -> Brew.sling(p, d);
            case Net.SIGHT -> Sight.toggle(p, d);
            case Net.POKE -> Sight.poke(p, d);
            case Net.PING -> Relief.ping(p);
            case Net.YES -> Plea.answer(p, true);
            case Net.NO -> Plea.answer(p, false);
            default -> {
                if (a >= Net.JIG) {
                    Music.jig(p, d, a - Net.JIG);
                    return;
                }
                if (a >= Net.SKILL) {
                    if (a - Net.SKILL < Skill.values().length) Skills.use(p, Skill.values()[a - Net.SKILL]);
                    return;
                }
                if (a >= Net.AWAKEN && a < Net.AWAKEN + ShadowWeapon.values().length) {
                    Special.awaken(p, d, ShadowWeapon.values()[a - Net.AWAKEN]);
                    return;
                }
                int w = a - Net.WEAPON;
                if (w >= 0 && w < ShadowWeapon.values().length) weapon(p, d, w);
            }
        }
    }

    private static boolean locked(ServerPlayerEntity p, ShadowData d, int level) {
        if (d.level >= level) return false;
        say(p, "locked", level);
        return true;
    }

    private static boolean pay(ServerPlayerEntity p, ShadowData d, float cost) {
        if (d.spend(cost)) return true;
        say(p, "no_energy");
        return false;
    }

    private static void toggle(ServerPlayerEntity p, ShadowData d, int flag, int level, float cost, String name) {
        boolean on = !d.has(flag);
        if (on && (locked(p, d, level) || !pay(p, d, cost))) return;
        d.set(flag, on);
        say(p, name + (on ? "_on" : "_off"));
        sound(p, on ? ModSounds.FLOW_IN : ModSounds.FLOW_OUT, 0.9f + p.getRandom().nextFloat() * 0.2f);
        if (flag != ShadowData.MEDITATE && p.isOnGround()) puddle(p, 1.1f, 26);
        puff(p, 16);
    }

    private static boolean full(ShadowData d) {
        return d.shadows.size() >= d.maxShadows();
    }

    private static boolean noRoom(ServerPlayerEntity p, ShadowData d) {
        if (d.shadows.size() < d.maxShadows()) return false;
        say(p, "limit", d.maxShadows());
        return true;
    }

    static boolean scout(ServerPlayerEntity p, ShadowData d) {
        if (disobeys(p, d) || noRoom(p, d)) return false;
        // Летить туди, куди дивишся, на 60% дальності; далі нишпорить сама
        Vec3d where = p.getEyePos().add(p.getRotationVector().multiply(d.scoutRange() * 0.6));
        ShadowEntity.release(p, d, ShadowEntity.Mode.SCOUT, where);
        for (int i = Mastery.more(1); i > 0 && !full(d); i--) ShadowEntity.release(p, d, ShadowEntity.Mode.SCOUT, p.getEyePos().add(Vec3d.fromPolar(0, p.getYaw() + (i % 2 == 0 ? -70 : 70)).multiply(d.scoutRange() * 0.6))); // досвідчена шле ще одну вбік
        Scent only = Scent.of(p.getOffHandStack());
        if (only != null) say(p, "scout_for", only.name);
        else say(p, "scout");
        sound(p, ModSounds.FLOW_IN, 0.7f);
        return true;
    }

    static boolean guard(ServerPlayerEntity p, ShadowData d) {
        if (disobeys(p, d)) return false;
        int count = (d.infinite() ? 5 : 1) + Mastery.more(1); // на максимумі - цілий загін за раз
        for (int i = 0; i < count; i++) {
            if (noRoom(p, d)) return i > 0;
            ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos());
        }
        say(p, "guard");
        if ((d.awakened & 1 << 26) == 0) {
            d.awakened |= 1 << 26;
            p.sendMessage(Text.translatable("msg.shadowself.pack_hint", Text.keybind("key.pickItem"), Text.keybind("key.shadowself.next_set")).withColor(ShadowSelf.VIOLET), false);
        }
        sound(p, ModSounds.FLOW_IN, 0.7f);
        return true;
    }

    /** Скакун здіймається просто під гравцем, а друге натискання повертає його в калюжу. */
    private static void steed(ServerPlayerEntity p, ShadowData d) {
        ShadowSteed now = ShadowSteed.under(p);
        if (now != null) {
            now.melt();
            say(p, "steed_off");
            return;
        }
        if (locked(p, d, ShadowData.LV_STEED) || disobeys(p, d)) return;
        if (p.hasVehicle() || d.has(ShadowData.PUDDLE)) return;
        Vec3d at = null;
        for (double r = 0; r <= 0.7 && at == null; r += 0.35) for (int i = 0; i < (r == 0 ? 1 : 8) && at == null; i++) {
            Vec3d c = p.getPos().add(Math.cos(i * Math.PI / 4) * r, 0.01, Math.sin(i * Math.PI / 4) * r);
            Box box = new Box(c.x - ShadowSteed.HALF, c.y, c.z - ShadowSteed.HALF, c.x + ShadowSteed.HALF, c.y + 1.9, c.z + ShadowSteed.HALF);
            if (p.getWorld().isSpaceEmpty(p, box)) at = c;
        }
        if (at == null) {
            say(p, "no_space");
            return;
        }
        if (!pay(p, d, 20)) return;
        if (d.steed != null) d.steed.melt();
        d.set(ShadowData.MEDITATE, false);
        ShadowSteed.raise(p, d, at);
        say(p, "steed_on");
        if ((d.awakened & 1 << 27) == 0) { // уперше: коротко, на що він здатний
            d.awakened |= 1 << 27;
            p.sendMessage(Text.translatable("msg.shadowself.steed_hint", Text.keybind("key.sprint"), Text.keybind("key.jump"), Text.keybind("key.sneak")).withColor(ShadowSelf.VIOLET), false);
        }
    }

    /** Під час бунту чужі тіні на боці ворога. */
    private static boolean disobeys(ServerPlayerEntity p, ShadowData d) {
        if (!d.fighting()) return false;
        say(p, "rebel_fight");
        return true;
    }

    private static void pocket(ServerPlayerEntity p, ShadowData d) {
        if (locked(p, d, ShadowData.LV_POCKET)) return;
        int rows = d.pocketRows();
        ScreenHandlerType<?>[] types = {ScreenHandlerType.GENERIC_9X1, ScreenHandlerType.GENERIC_9X2, ScreenHandlerType.GENERIC_9X3,
                ScreenHandlerType.GENERIC_9X4, ScreenHandlerType.GENERIC_9X5, ScreenHandlerType.GENERIC_9X6};
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory((id, inventory, player) ->
                new GenericContainerScreenHandler(types[rows - 1], id, inventory, d.pocket, rows), Text.translatable("menu.shadowself.pocket")));
        puddle(p, 1.1f, 30);
        sound(p, ModSounds.FLOW_IN, 0.75f);
        Path.done(p, Path.POCKET);
    }

    /** Викликати власну тінь на бій. */
    private static void rebel(ServerPlayerEntity p, ShadowData d) {
        if (locked(p, d, ShadowData.LV_REBEL)) return;
        if (d.tamed) {
            say(p, "rebel_tamed");
            return;
        }
        if (d.fighting()) return;
        if (p.getWorld().getDifficulty() == Difficulty.PEACEFUL) {
            say(p, "rebel_peaceful");
            return;
        }
        for (ShadowEntity s : d.shadows) s.vanish();
        d.shadows.clear();
        Vec3d at = Skills.ground(p.getServerWorld(), p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(6)));
        d.boss = RebelShadow.rise(p, at, false);
        p.sendMessage(Text.translatable("msg.shadowself.rebel_start").withColor(ShadowSelf.VIOLET), false);
        Lore.say(p, Lore.Line.REBEL_START);
        sound(p, SoundEvents.ENTITY_WITHER_SPAWN, 0.5f);
    }

    /** Перемога над бунтівною тінню. */
    static void tame(ServerPlayerEntity p) {
        ShadowData d = ShadowData.get(p);
        d.tamed = true;
        d.boss = null;
        d.energy = d.maxEnergy();
        p.sendMessage(Text.translatable("msg.shadowself.rebel_won").withColor(ShadowSelf.VIOLET), false);
        sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7f);
        fx(p, Net.Fx.on(Net.FX_TORNADO, p, 1.6f, 0, 60));
        addXp(p, d, 1);
    }

    static boolean bind(ServerPlayerEntity p, ShadowData d) {
        // Якщо керуєш тінню, сковує вона, а не ти
        LivingEntity from = d.controlled != null && !d.controlled.isRemoved() ? d.controlled : p;
        LivingEntity first = lookTarget(p, from, 10 + d.level * 0.5);
        if (first == null) {
            say(p, "no_target");
            return false;
        }
        int count = 1 + d.level / 10 + Mastery.more(2);
        List<LivingEntity> targets = enemies(p, first.getPos(), 7);
        targets.remove(first);
        targets.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(first)));
        targets.add(0, first);
        for (LivingEntity t : targets.subList(0, Math.min(count, targets.size()))) {
            int ticks = Mastery.lasts(60 + d.level * 5);
            if (t.getMaxHealth() >= 100) ticks /= 3; // боси вириваються швидше
            t.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, ticks), p);
            fx(t, new Net.Fx(Net.FX_BIND, t.getId(), from.getX(), from.getY(), from.getZ(), 0, 0, ticks));
        }
        sound(p, ModSounds.BIND, 1);
        Path.done(p, Path.BIND);
        return true;
    }

    private static void resize(ServerPlayerEntity p, ShadowData d, float k) {
        if (locked(p, d, ShadowData.LV_FORM)) return;
        float next = MathHelper.clamp(d.size * k, d.minSize(), d.maxSize());
        if (Math.abs(next - 1) < 0.08f) next = 1;
        if (d.has(ShadowData.FORM | ShadowData.MORPH) && next > d.size) {
            double half = p.getWidth() / d.size * next / 2, height = p.getHeight() / d.size * next;
            Box box = new Box(p.getX() - half, p.getY() + 0.01, p.getZ() - half, p.getX() + half, p.getY() + height, p.getZ() + half);
            if (!p.getWorld().isSpaceEmpty(p, box)) {
                say(p, "no_space");
                return;
            }
        }
        d.size = next;
        say(p, "size", Math.round(next * 100));
    }

    private static void weapon(ServerPlayerEntity p, ShadowData d, int index) {
        ShadowWeapon type = ShadowWeapon.values()[index];
        boolean had = d.weapon == index && holds(p, index);
        int before = d.weapon;
        boolean fighting = before >= 0 && before != index && p.getMainHandStack().getItem() instanceof ShadowWeaponItem;
        if (!had) { // замкнене чи задороге не має забирати те, що вже в руці
            if (locked(p, d, type.level)) return;
            if (!d.canSpend(8)) {
                say(p, "no_energy");
                return;
            }
        }
        removeWeapons(p);
        d.weapon = -1;
        if (had) {
            say(p, "weapon_off");
            return;
        }
        ItemStack held = p.getMainHandStack();
        if (!held.isEmpty()) {
            int free = p.getInventory().getEmptySlot();
            if (free < 0) {
                say(p, "full");
                return;
            }
            if (!pay(p, d, 8)) return;
            p.getInventory().setStack(free, held.copy());
        } else if (!pay(p, d, 8)) {
            return;
        }
        if (d.lastWeapon != index) d.other = d.lastWeapon;
        d.weapon = d.lastWeapon = index;
        p.setStackInHand(Hand.MAIN_HAND, ShadowWeaponItem.forged(type, d));
        if (fighting) Special.morph(p, d, type);
        if (!d.hinted(type)) { // уперше взяв цю зброю: коротко, на що вона здатна
            d.awakened |= ShadowData.hint(type);
            p.sendMessage(Text.translatable("msg.shadowself.hint", Text.translatable("item.shadowself.shadow_" + type.id), Text.translatable("special.shadowself." + type.id), Text.keybind("key.swapOffhand")).withColor(ShadowSelf.VIOLET), false);
        }
        if ((d.awakened & 1 << 23) == 0) { // і один раз про рухи
            d.awakened |= 1 << 23;
            p.sendMessage(Text.translatable("msg.shadowself.moves", Text.keybind("key.shadowself.dodge"), Text.keybind("key.shadowself.menu")).withColor(ShadowSelf.VIOLET), false);
        }
        sound(p, ModSounds.FLOW_IN, 1.35f);
        puff(p, 15);
    }

    private static boolean holds(ServerPlayerEntity p, int index) {
        for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(ModItems.WEAPONS[index])) return true;
        return false;
    }

    /** На що перетече зброя швидкою клавішею: попередня, а якщо її ще не було - наступна відкрита. */
    static int other(ShadowData d) {
        int n = ShadowWeapon.values().length, now = d.weapon >= 0 ? d.weapon : d.lastWeapon;
        if (d.other >= 0 && d.other != now && d.level >= ShadowWeapon.values()[d.other].level) return d.other;
        for (int i = 1; i < n; i++) if (d.level >= ShadowWeapon.values()[(now + i) % n].level) return (now + i) % n;
        return -1;
    }

    private static void removeWeapons(ServerPlayerEntity p) {
        for (int i = 0; i < p.getInventory().size(); i++) {
            if (p.getInventory().getStack(i).getItem() instanceof ShadowWeaponItem) p.getInventory().setStack(i, ItemStack.EMPTY);
        }
    }

    // ---- Досвід ----

    /** Скільки чого зроблено за сьогодні: у ключі «день» сам день. */
    private static net.fabricmc.fabric.api.attachment.v1.AttachmentType<java.util.Map<String, Integer>> tasks;

    /** Мала нагорода за завдання: частка теперішнього рівня, тож важить однаково й на п'ятому, й на сорок п'ятому. Те саме вдруге за день дає менше. */
    public static void task(ServerPlayerEntity p, String what, float part) {
        ShadowData d = ShadowData.get(p);
        int day = (int) Rifts.day(p.getServer().getOverworld());
        java.util.Map<String, Integer> all = new java.util.HashMap<>(p.getAttachedOrElse(tasks, java.util.Map.of()));
        if (all.getOrDefault("day", -1) != day) {
            all.clear();
            all.put("day", day);
        }
        int n = all.merge(what, 1, Integer::sum) - 1;
        p.setAttached(tasks, all);
        int xp = Math.max(2, Math.round(ShadowData.xpNeeded(d.level) * part * Math.max(0.15f, 1 / (1 + 0.5f * n))));
        ServerPlayNetworking.send(p, new Net.Gain(d.level >= ShadowData.MAX_LEVEL ? 0 : xp, what));
        addXp(p, d, xp);
    }

    public static void addXp(ServerPlayerEntity p, ShadowData d, int amount) {
        if (d.level >= ShadowData.MAX_LEVEL) { // рости далі є куди: у навички
            Mastery.feed(p, d, amount);
            return;
        }
        if (p.hasStatusEffect(ModEffects.GROWTH)) {
            amount = amount == 1 ? 1 + p.getRandom().nextInt(2) : amount * 3 / 2;
        }
        float fast = Rules.part(p.getServerWorld(), Rules.Rule.XP);
        if (fast != 1) amount = MathHelper.floor(amount * fast + p.getRandom().nextFloat());
        d.xp += amount;
        boolean up = false;
        while (d.level < ShadowData.MAX_LEVEL && d.xp >= ShadowData.xpNeeded(d.level)) {
            if (d.level == ShadowData.LV_REBEL && !d.tamed) { // далі лише через бій
                d.xp = ShadowData.xpNeeded(d.level);
                break;
            }
            if (d.level == ShadowData.LV_LORD && !Path.LORD.in(d.path)) { // остання межа: за нею стоїть Володар розломів
                d.xp = ShadowData.xpNeeded(d.level);
                break;
            }
            d.xp -= ShadowData.xpNeeded(d.level);
            d.level++;
            up = true;
            unlocks(p, d.level);
        }
        if (d.level >= ShadowData.MAX_LEVEL) d.xp = 0;
        if (up) {
            d.energy = d.maxEnergy();
            p.getWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.7f, 0.5f); // повз sound: тінь росте мовчки, Сліпому цього не чути
            puddle(p, 1.7f, 44);
            fx(p, Net.Fx.on(Net.FX_TORNADO, p, 0.8f, 0, 26)); // тінь підводиться навколо й осідає більшою
        }
    }

    /** Усе нове одним рядком у чат; що до чого й на якій клавіші, показує картка на екрані. */
    private static void unlocks(ServerPlayerEntity p, int level) {
        List<String> all = new java.util.ArrayList<>();
        String[] names = {"form", "swim", "armor", "pocket", "wings", "shield", "steed"};
        int[] levels = {ShadowData.LV_FORM, ShadowData.LV_SWIM, ShadowData.LV_ARMOR, ShadowData.LV_POCKET, ShadowData.LV_WINGS, ShadowData.LV_SHIELD, ShadowData.LV_STEED};
        for (int i = 0; i < names.length; i++) if (levels[i] == level) all.add("menu.shadowself." + names[i]);
        for (ShadowWeapon w : ShadowWeapon.values()) if (w.level == level) all.add("item.shadowself.shadow_" + w.id);
        for (Skill k : Skill.values()) {
            boolean kit = k.ordinal() >= Skill.HUNT.ordinal() && k.ordinal() <= Skill.HURL.ordinal() && (level == ShadowData.LV_GUARD || level == ShadowData.LV_STEED); // відкриваються разом: досить назви набору
            if (k.level == level && level > 1 && !kit) all.add("skill.shadowself." + k.id());
            if (k.twin() == level) p.sendMessage(Text.translatable("msg.shadowself.twin", Text.translatable("skill.shadowself." + k.id())).withColor(ShadowSelf.VIOLET), false);
        }
        if (level == ShadowData.LV_GUARD) all.add("set.shadowself.pack");
        if (level == ShadowData.LV_TRICKS) all.add("set.shadowself.tricks");
        if (!all.isEmpty()) {
            net.minecraft.text.MutableText t = Text.empty();
            for (int i = 0; i < all.size(); i++) t.append(i == 0 ? "" : ", ").append(Text.translatable(all.get(i)));
            p.sendMessage(Text.translatable("msg.shadowself.unlocked", t).withColor(ShadowSelf.VIOLET), false);
        }
        if (level == ShadowData.LV_PREDATOR || level == ShadowData.LV_SHARDS) Special.grown(p, ShadowData.stage(level));
        if (level == ShadowData.LV_RIFT) p.sendMessage(Text.translatable("msg.shadowself.rifts").withColor(ShadowSelf.TEAL), false);
        if (level == ShadowData.LV_DEEP) p.sendMessage(Text.translatable("msg.shadowself.deep").withColor(ShadowSelf.TEAL), false);
        if (level == ShadowData.LV_LORD && !Path.LORD.in(ShadowData.get(p).path)) p.sendMessage(Text.translatable("msg.shadowself.lord_gate").withColor(ShadowSelf.TEAL), false);
        if (level == ShadowData.LV_REBEL) p.sendMessage(Text.translatable("msg.shadowself.restless").formatted(Formatting.RED), false);
        if (level == ShadowData.MAX_LEVEL) p.sendMessage(Text.translatable("msg.shadowself.max").withColor(ShadowSelf.VIOLET), false);
    }

    // ---- Допоміжне ----

    public static boolean isDark(ServerPlayerEntity p) {
        if (Curios.lantern(p) || Brolly.over(p) || Eclipse.dark(p.getWorld()) && p.getWorld().isSkyVisible(p.getBlockPos())) return true; // ліхтар навпаки світить темрявою, а затемнення й саме темне
        return Abyss.get(p).bottom > 0 || p.getWorld().getLightLevel(p.getBlockPos()) <= 7; // хто домовився з першим світлом, тому воно не заважає
    }

    /** Моби, яких можна бити здібностями: вороги та ті, хто полює на гравця. */
    public static List<LivingEntity> enemies(ServerPlayerEntity p, Vec3d center, double reach) {
        double radius = Mastery.wide(reach);
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, Box.of(center, radius * 2, radius * 2, radius * 2),
                e -> e.isAlive() && !(e instanceof ShadowEntity) && !Grudge.peace(e) && e.squaredDistanceTo(center) <= radius * radius
                        && (e instanceof Monster || e instanceof LooseShade s && s.wild() || e instanceof MobEntity m && m.getTarget() == p));
    }

    /** Моб, на якого дивиться from (з невеликою допомогою у прицілюванні). */
    public static LivingEntity lookTarget(ServerPlayerEntity p, LivingEntity from, double reach) {
        double range = Mastery.far(reach);
        Vec3d eye = from.getEyePos(), look = from.getRotationVector();
        LivingEntity best = null;
        double bestScore = 0.94;
        for (MobEntity e : p.getServerWorld().getEntitiesByClass(MobEntity.class, from.getBoundingBox().expand(range),
                e -> e.isAlive() && !(e instanceof ShadowEntity) && !(e instanceof Calm) && !Pals.ours(e) && e != p.getVehicle() && !(e instanceof Tameable t && p.getUuid().equals(t.getOwnerUuid())))) {
            Vec3d to = e.getPos().add(0, e.getHeight() * 0.5, 0).subtract(eye);
            double dist = to.length();
            if (dist > range) continue;
            double score = dist < 0.5 ? 1 : to.multiply(1 / dist).dotProduct(look);
            if (score > bestScore && (from instanceof ShadowEntity || from.canSee(e))) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    /** Останнє сказане: для перевірки. */
    public static String said = "", spoke = "";

    public static void say(ServerPlayerEntity p, String key, Object... args) {
        said = key;
        p.sendMessage(Text.translatable("msg.shadowself." + key, args).withColor(ShadowSelf.VIOLET), true);
    }

    /** Чужий голос: слова зʼявляються, як мова тіні, але іншим кольором. */
    static void speak(ServerPlayerEntity p, String key, int hue, Object... args) {
        spoke = key;
        ServerPlayNetworking.send(p, new Net.Reply(Text.translatable("say.shadowself." + key, args), hue));
    }

    public static void sound(Entity e, SoundEvent sound, float pitch) {
        e.getWorld().playSound(null, e.getX(), e.getY(), e.getZ(), sound, SoundCategory.PLAYERS, 0.7f, pitch);
        if (e instanceof ServerPlayerEntity) Sightless.noise(e.getWorld(), e.getPos(), 13, e); // навички теж чути
    }

    public static void puff(Entity e, int count) {
        if (e.getWorld() instanceof ServerWorld w) {
            double wide = e.getWidth() * 0.45;
            w.spawnParticles(ModParticles.WISP, e.getX(), e.getBodyY(0.45), e.getZ(), count, wide, e.getHeight() * 0.25, wide, 0.015);
            w.spawnParticles(ModParticles.SPARK, e.getX(), e.getBodyY(0.5), e.getZ(), count / 3, wide, e.getHeight() * 0.25, wide, 0.04);
        }
    }

    /** Показати ефект усім, хто бачить сутність. */
    public static void fx(Entity near, Net.Fx m) {
        if (near.getWorld().isClient) return;
        m = Mastery.look(m);
        if (near instanceof ServerPlayerEntity p && p.getMainHandStack().getItem() instanceof ShadowWeaponItem) m = m.tinted(ShadowData.stage(ShadowData.get(p).level));
        for (ServerPlayerEntity other : PlayerLookup.tracking(near)) if (other != near) ServerPlayNetworking.send(other, m);
        if (near instanceof ServerPlayerEntity p) ServerPlayNetworking.send(p, m);
    }

    /** Показати рух, що не є навичкою. */
    static void act(Entity e, Act a) {
        Net.Cast m = new Net.Cast(e.getId(), Net.ACT + a.ordinal());
        for (ServerPlayerEntity other : PlayerLookup.tracking(e)) if (other != e) ServerPlayNetworking.send(other, m);
        if (e instanceof ServerPlayerEntity p) ServerPlayNetworking.send(p, m);
    }

    public static void puddle(Entity e, float radius, int ticks) {
        fx(e, new Net.Fx(Net.FX_PUDDLE, 0, e.getX(), e.getY(), e.getZ(), radius, 0, ticks));
    }
}
