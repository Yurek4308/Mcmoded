package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Гральні кості. Біла міняє правило бою, чорна - світ довкола, і обидва тримаються хвилину.
 * Випали однакові - дві хвилини, та ще й стається щось одразу.
 */
public final class Dice {
    /** Стріли вертаються до того, хто пустив; стрибок утричі вищий; тінь б'ється замість тебе; болить тому, хто б'є; кожен удар відкидає вчетверо далі; смерть хибить. */
    public enum Rule {
        ARROWS(0x9AD8F4), JUMP(0xA6EE74), SHADOW(0xB08CFF), PAIN(0xFF6A78), SHOVE(0xFFC04A), LUCK(0xFFF4D8);

        public final int hue;

        Rule(int hue) {
            this.hue = hue;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Чорна кість: вороги в'язнуть; здобич подвійна; ти малий; ти великий; усе летить до рук; сліди цвітуть. */
    public enum Twist {
        SLOW(0x8FC7FF), GOLD(0xFFD65A), SMALL(0xFF9AD2), GIANT(0xFF8A4A), PULL(0x7CF0D0), BLOOM(0xB6F06A);

        public final int hue;

        Twist(int hue) {
            this.hue = hue;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final class Now {
        final Rule rule;
        final Twist twist;
        final int until;
        /** Де ступив востаннє: там уже цвіте. */
        net.minecraft.util.math.BlockPos step;

        Now(Rule rule, Twist twist, int until) {
            this.rule = rule;
            this.twist = twist;
            this.until = until;
        }
    }

    /** Скільки котяться, перш ніж правило зміниться; скільки тримається; скільки чекати на новий кидок. */
    public static final int ROLL = 26, LASTS = 20 * 60, WAIT = 20 * 105;
    private static final Map<UUID, Now> ON = new HashMap<>();
    private static final Map<UUID, Rule> BEFORE = new HashMap<>();
    /** Хто зараз кружляє. */
    private static final java.util.Set<UUID> DANCES = new java.util.HashSet<>();
    private static AttachmentType<Integer> seen, seenDark;
    private static boolean busy;
    private static final Identifier JUMP = ShadowSelf.id("dice_jump"), FALL = ShadowSelf.id("dice_fall"), SHOVE = ShadowSelf.id("dice_shove"), WEAK = ShadowSelf.id("dice_weak"), SIZE = ShadowSelf.id("dice_size"), FAR = ShadowSelf.id("dice_far");

    public static final Item BONES = Registry.register(Registries.ITEM, ShadowSelf.id("bone_dice"), new Bones(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));

    private Dice() {
    }

    static void init() {
        seen = AttachmentRegistry.create(ShadowSelf.id("dice_seen"), a -> a.persistent(Codec.INT).copyOnDeath());
        seenDark = AttachmentRegistry.create(ShadowSelf.id("dice_seen_dark"), a -> a.persistent(Codec.INT).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (e instanceof PlayerEntity || !(source.getAttacker() instanceof ServerPlayerEntity p) || twist(p) != Twist.GOLD || !(e.getWorld() instanceof ServerWorld w)) return;
            Vec3d at = e.getPos();
            ShadowTasks.run(t -> { // здобич уже на землі: кожної речі стає двоє
                if (t < 1) return true;
                List<net.minecraft.entity.ItemEntity> all = w.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, net.minecraft.util.math.Box.of(at, 5, 5, 5), i -> i.age < 4 && i.getOwner() == null);
                for (net.minecraft.entity.ItemEntity i : all) w.spawnEntity(new net.minecraft.entity.ItemEntity(w, i.getX(), i.getY() + 0.3, i.getZ(), i.getStack().copy()));
                w.spawnEntity(new net.minecraft.entity.ItemEntity(w, at.x, at.y + 0.5, at.z, new ItemStack(net.minecraft.item.Items.GOLD_NUGGET, 1 + w.random.nextInt(4))));
                w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.PLAYERS, 0.8f, 1.6f);
                return false;
            });
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> DANCES.isEmpty() || !(source.getAttacker() instanceof net.minecraft.entity.mob.MobEntity by) || !DANCES.contains(by.getUuid())); // хто танцює, той не б'є
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !misses(p));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (busy || taken <= 0 || !(e instanceof ServerPlayerEntity p)) return;
            Rule r = rule(p);
            LivingEntity by = source.getAttacker() instanceof LivingEntity l && l != p ? l : null;
            if (by == null) return;
            if (r == Rule.PAIN) { // половину вертає тобі, а решту, і ще стільки ж, забирає той, хто вдарив
                busy = true;
                p.heal(taken * 0.5f);
                by.timeUntilRegen = 0;
                by.damage(p.getDamageSources().thorns(p), Math.min(40, taken * 1.5f));
                busy = false;
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, by.getPos().add(0, by.getHeight() * 0.6, 0), 0.9f, 1, 10));
            } else if (r == Rule.SHOVE) { // правило одне для всіх: тебе теж відкине
                Vec3d off = p.getPos().subtract(by.getPos()).multiply(1, 0, 1);
                off = off.lengthSquared() < 0.01 ? Vec3d.ZERO : off.normalize();
                p.setVelocity(off.x * 1.5, 0.55, off.z * 1.5);
                p.velocityModified = true;
            }
        });
    }

    static void clear() {
        ON.clear();
        DANCES.clear();
        BEFORE.clear();
    }

    /** Яке правило зараз діє для цього гравця; null - жодне. */
    public static Rule rule(PlayerEntity p) {
        Now n = ON.isEmpty() ? null : ON.get(p.getUuid());
        return n == null ? null : n.rule;
    }

    /** Що зробила зі світом чорна; null - нічого. */
    public static Twist twist(PlayerEntity p) {
        Now n = ON.isEmpty() ? null : ON.get(p.getUuid());
        return n == null ? null : n.twist;
    }

    private static boolean misses(ServerPlayerEntity p) {
        if (rule(p) != Rule.LUCK) return false;
        ends(p, false);
        p.setHealth(p.getMaxHealth() * 0.5f);
        p.timeUntilRegen = 40;
        ServerWorld w = p.getServerWorld();
        Vec3d at = p.getPos();
        for (int i = 0; i < 3; i++) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, 0.4f, 7 - 1.6f * i, 0, 180, 16 + 5 * i, Rule.LUCK.hue));
        for (LivingEntity e : ShadowLogic.enemies(p, at, 5)) e.takeKnockback(1.3, at.x - e.getX(), at.z - e.getZ());
        w.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.7f, 1.4f);
        ShadowLogic.say(p, "dice_missed");
        return true;
    }

    /** rule - номер грані білої від нуля; -1 - як випаде. */
    public static void roll(ServerPlayerEntity p, int rule, boolean twin) {
        roll(p, rule, twin ? -2 : -1);
    }

    /** dark - грань чорної: -1 - як випаде, -2 - така сама, як на білій. */
    public static void roll(ServerPlayerEntity p, int rule, int dark) {
        ServerWorld w = p.getServerWorld();
        ends(p, false);
        Rule before = BEFORE.get(p.getUuid());
        int a = rule;
        while (a < 0 || rule < 0 && before != null && before.ordinal() == a) a = p.getRandom().nextInt(6);
        int b = dark == -2 ? a : dark >= 0 ? dark : p.getRandom().nextInt(6);
        Rule r = Rule.values()[a];
        Twist u = Twist.values()[b];
        BEFORE.put(p.getUuid(), r);
        Vec3d look = Vec3d.fromPolar(0, p.getYaw()), at = Skills.ground(w, p.getPos().add(look.multiply(2.4)).add(0, 1, 0));
        if (Math.abs(at.y - p.getY()) > 2.2) at = p.getPos().add(look.multiply(0.8));
        Net.Roll m = new Net.Roll(p.getId(), at.x, at.y, at.z, p.getYaw(), a, b, p.getRandom().nextInt(9999));
        for (ServerPlayerEntity q : PlayerLookup.around(w, at, 48)) if (ServerPlayNetworking.canSend(q, Net.Roll.ID)) ServerPlayNetworking.send(q, m);
        Vec3d spot = at;
        boolean same = a == b;
        ShadowTasks.run(t -> {
            if (t == 7 || t == 14 || t == 19 || t == 23) w.playSound(null, spot.x, spot.y, spot.z, SoundEvents.BLOCK_BONE_BLOCK_HIT, SoundCategory.PLAYERS, 1.1f - t * 0.03f, 1.3f + t * 0.02f);
            if (t < ROLL) return true;
            if (p.isRemoved() || !p.isAlive() || p.isDisconnected()) return false;
            begins(p, r, u, same ? LASTS * 2 : LASTS);
            if (same) {
                ShadowLogic.say(p, "dice_twin_" + (r.ordinal() + 1));
                event(p, r.ordinal());
                Path.done(p, Path.DICE_TWIN);
            }
            return false;
        });
    }

    private static void begins(ServerPlayerEntity p, Rule r, Twist u, int ticks) {
        ON.put(p.getUuid(), new Now(r, u, p.getServer().getTicks() + ticks));
        tell(p, r, u, ticks);
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.2f, 0.7f + 0.12f * r.ordinal());
        Hush.send(w, new Net.Ripple(p.getX(), p.getY(), p.getZ(), 0.3f, 4, 0, 180, 18, r.hue));
        Path.done(p, Path.DICE);
        Lore.open(p, Lore.Page.DICE);
        Lore.say(p, Lore.Line.DICE);
        int bits = p.getAttachedOrElse(seen, 0) | 1 << r.ordinal();
        p.setAttached(seen, bits);
        int dark = p.getAttachedOrElse(seenDark, 0) | 1 << u.ordinal();
        p.setAttached(seenDark, dark);
        if (bits == 63 && dark == 63) Path.done(p, Path.DICE_ALL);
        if (u == Twist.GIANT) {
            mod(p, EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE, FAR, 1.6, EntityAttributeModifier.Operation.ADD_VALUE);
            mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, SIZE, 0.25, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        switch (r) {
            case JUMP -> {
                mod(p, EntityAttributes.GENERIC_JUMP_STRENGTH, JUMP, 0.74, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                mod(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, FALL, 14, EntityAttributeModifier.Operation.ADD_VALUE);
            }
            case SHOVE -> mod(p, EntityAttributes.GENERIC_ATTACK_KNOCKBACK, SHOVE, 3.4, EntityAttributeModifier.Operation.ADD_VALUE);
            case SHADOW -> {
                mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, WEAK, -0.75, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                ShadowData d = ShadowData.get(p);
                for (int i = 0; i < 3; i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos()).temporary(ticks);
            }
            default -> {
            }
        }
    }

    private static void mod(ServerPlayerEntity p, RegistryEntry<EntityAttribute> a, Identifier id, double k, EntityAttributeModifier.Operation how) {
        EntityAttributeInstance i = p.getAttributeInstance(a);
        if (i == null) return;
        i.removeModifier(id);
        if (k != 0) i.addTemporaryModifier(new EntityAttributeModifier(id, k, how));
    }

    private static void tell(ServerPlayerEntity p, Rule r, Twist u, int ticks) {
        if (ServerPlayNetworking.canSend(p, Net.Rule.ID)) ServerPlayNetworking.send(p, new Net.Rule(r == null ? -1 : r.ordinal(), u == null ? -1 : u.ordinal(), ticks));
    }

    private static void ends(ServerPlayerEntity p, boolean loud) {
        Now n = ON.remove(p.getUuid());
        if (n == null) return;
        mod(p, EntityAttributes.GENERIC_JUMP_STRENGTH, JUMP, 0, null);
        mod(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, FALL, 0, null);
        mod(p, EntityAttributes.GENERIC_ATTACK_KNOCKBACK, SHOVE, 0, null);
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, WEAK, 0, null);
        mod(p, EntityAttributes.GENERIC_ATTACK_DAMAGE, SIZE, 0, null);
        mod(p, EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE, FAR, 0, null);
        if (n.rule == Rule.JUMP) p.fallDistance = Math.min(p.fallDistance, 1); // скінчилось у повітрі: не карати
        tell(p, null, null, 0);
        if (!loud) return;
        ShadowLogic.say(p, "dice_over");
        p.playSoundToPlayer(SoundEvents.BLOCK_BONE_BLOCK_BREAK, SoundCategory.PLAYERS, 0.7f, 1.2f);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 5 == 0) sizes(p);
        Now n = ON.isEmpty() ? null : ON.get(p.getUuid());
        if (n == null) return;
        if (!p.isAlive() || p.getServer().getTicks() > n.until) {
            ends(p, true);
            return;
        }
        twists(p, n);
        if (n.rule == Rule.JUMP && p.isOnGround() && p.age % 10 == 0) p.fallDistance = 0;
        if (n.rule != Rule.ARROWS) return;
        ServerWorld w = p.getServerWorld();
        for (ProjectileEntity a : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(5), a -> !a.isRemoved() && !(a instanceof net.minecraft.entity.projectile.FishingBobberEntity))) {
            Entity from = a.getOwner();
            Vec3d v = a.getVelocity();
            if (from == p || v.lengthSquared() < 0.04 || p.getBoundingBox().getCenter().subtract(a.getPos()).normalize().dotProduct(v.normalize()) < 0.35) continue;
            double pace = Math.max(1.1, v.length() * 1.15);
            Vec3d to = from == null ? v.multiply(-1) : from.getBoundingBox().getCenter().add(0, a instanceof PersistentProjectileEntity ? 0.035 * from.distanceTo(p) : 0, 0).subtract(a.getPos());
            a.setOwner(p);
            a.setVelocity(to.normalize().multiply(pace));
            a.velocityModified = true;
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, a.getPos(), 0.8f, 0, 9));
            w.playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 0.6f, 1.7f);
        }
        if (p.age % 4 == 0) for (PersistentProjectileEntity a : w.getEntitiesByClass(PersistentProjectileEntity.class, p.getBoundingBox().expand(48), a -> a.getOwner() == p && a.pickupType == PersistentProjectileEntity.PickupPermission.ALLOWED && a.age > 14 && a.getVelocity().lengthSquared() < 0.01)) {
            ItemStack s = a.getItemStack(); // свої вертаються теж: просто в сагайдак
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, a.getPos(), 0.5f, 0, 8));
            a.discard();
            if (!p.isCreative()) p.getInventory().offerOrDrop(s);
            p.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.3f, 1.6f);
        }
    }

    // ---- Чорна кість ----

    /** Який завбільшки має бути просто зараз. Вертає справжній зріст лише там, де він уміститься. */
    private static void size(ServerPlayerEntity p, double k) {
        EntityAttributeInstance i = p.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (i == null) return;
        EntityAttributeModifier had = i.getModifier(SIZE);
        double now = had == null ? 0 : had.value();
        if (now == k) return;
        if (k > now) { // росте: чи є куди
            net.minecraft.entity.EntityDimensions d = p.getDimensions(p.getPose());
            float s = (float) ((1 + k) / (1 + now));
            if (!p.getWorld().isSpaceEmpty(p, d.scaled(s).getBoxAt(p.getPos().add(0, 0.01, 0)).contract(0.03))) return;
        }
        i.removeModifier(SIZE);
        if (k != 0) i.addTemporaryModifier(new EntityAttributeModifier(SIZE, k, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        p.calculateDimensions();
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 2, 0, 12));
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_PUFFER_FISH_BLOW_UP, SoundCategory.PLAYERS, 0.8f, k < 0 ? 1.5f : 0.7f);
    }

    /** Зменшений не вміщається на повний зріст у норі: там таким і лишиться, аж поки вилізе. */
    private static void sizes(ServerPlayerEntity p) {
        Twist u = twist(p);
        size(p, u == Twist.SMALL ? -0.58 : u == Twist.GIANT ? 0.75 : 0);
    }

    private static void twists(ServerPlayerEntity p, Now n) {
        ServerWorld w = p.getServerWorld();
        switch (n.twist) {
            case SLOW -> {
                if (p.age % 10 == 0) for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 15)) e.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 24, 2, false, false), p);
                for (ProjectileEntity a : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(12), a -> a.getOwner() != p && a.getVelocity().lengthSquared() > 0.12)) {
                    a.setVelocity(a.getVelocity().multiply(0.8));
                    a.velocityModified = true;
                }
            }
            case PULL -> {
                for (Entity e : w.getOtherEntities(p, p.getBoundingBox().expand(11), e -> e instanceof net.minecraft.entity.ItemEntity || e instanceof net.minecraft.entity.ExperienceOrbEntity)) {
                    Vec3d to = p.getPos().add(0, 0.5, 0).subtract(e.getPos());
                    e.setVelocity(e.getVelocity().multiply(0.7).add(to.normalize().multiply(0.14)));
                    e.velocityDirty = true;
                }
            }
            case BLOOM -> {
                if (!p.isOnGround() || p.getBlockPos().equals(n.step)) break;
                net.minecraft.util.math.BlockPos b = p.getBlockPos();
                if (n.step != null && p.getHealth() < p.getMaxHealth()) p.heal(0.6f);
                if (n.step != null && w.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_GRIEFING)) blooms(w, n.step, p.getRandom());
                n.step = b;
            }
            default -> {
            }
        }
    }

    private static final net.minecraft.block.Block[] FLOWERS = {net.minecraft.block.Blocks.POPPY, net.minecraft.block.Blocks.DANDELION, net.minecraft.block.Blocks.CORNFLOWER, net.minecraft.block.Blocks.OXEYE_DAISY, net.minecraft.block.Blocks.AZURE_BLUET, net.minecraft.block.Blocks.ALLIUM, net.minecraft.block.Blocks.PINK_TULIP};

    private static void blooms(ServerWorld w, net.minecraft.util.math.BlockPos at, net.minecraft.util.math.random.Random r) {
        for (net.minecraft.util.math.BlockPos b : net.minecraft.util.math.BlockPos.iterate(at.add(-1, 0, -1), at.add(1, 0, 1))) {
            net.minecraft.block.BlockState s = w.getBlockState(b);
            if (s.getBlock() instanceof net.minecraft.block.Fertilizable f && !s.isOf(net.minecraft.block.Blocks.GRASS_BLOCK) && f.isFertilizable(w, b, s) && r.nextInt(2) == 0) {
                f.grow(w, r, b.toImmutable(), s);
                w.syncWorldEvent(net.minecraft.world.WorldEvents.BONE_MEAL_USED, b.toImmutable(), 5);
            }
        }
        net.minecraft.block.BlockState flower = FLOWERS[r.nextInt(FLOWERS.length)].getDefaultState();
        if (w.getBlockState(at).isAir() && flower.canPlaceAt(w, at) && r.nextInt(6) > 0) {
            w.setBlockState(at, flower);
            w.syncWorldEvent(net.minecraft.world.WorldEvents.BONE_MEAL_USED, at, 4);
        }
    }

    // ---- Однакові ----

    /** k - грань від нуля: дощ зі стріл, усі вгору, шестеро тіней, обмін здоров'ям, танець, джекпот. */
    public static void event(ServerPlayerEntity p, int k) {
        ServerWorld w = p.getServerWorld();
        List<LivingEntity> foes = ShadowLogic.enemies(p, p.getPos(), 18);
        Hush.send(w, new Net.Ripple(p.getX(), p.getY(), p.getZ(), 0.5f, 12, 0, 180, 26, 0xFFF0C0));
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.4f);
        switch (k) {
            case 0 -> ShadowTasks.run(t -> { // кожному ворогові своя стріла, і ще раз, і ще
                if (p.isRemoved() || p.getWorld() != w) return false;
                if (t % 9 == 0) for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 20)) {
                    net.minecraft.entity.projectile.ArrowEntity a = new net.minecraft.entity.projectile.ArrowEntity(w, p, new ItemStack(net.minecraft.item.Items.ARROW), null);
                    a.setPosition(e.getX() + (w.random.nextDouble() - 0.5) * 0.7, e.getY() + 12, e.getZ() + (w.random.nextDouble() - 0.5) * 0.7);
                    a.setVelocity(0, -2.2, 0);
                    a.setDamage(2.6);
                    a.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
                    w.spawnEntity(a);
                }
                return t < 160;
            });
            case 1 -> {
                for (LivingEntity e : foes) {
                    e.setVelocity(e.getVelocity().x * 0.3, 1.15, e.getVelocity().z * 0.3);
                    e.velocityModified = true;
                    e.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.LEVITATION, 70, 1, false, false), p);
                }
            }
            case 2 -> {
                ShadowData d = ShadowData.get(p);
                for (int i = 0; i < 6; i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos()).temporary(20 * 75);
            }
            case 3 -> {
                LivingEntity most = null;
                for (LivingEntity e : foes) if (e.getMaxHealth() < 400 && (most == null || e.getHealth() > most.getHealth())) most = e;
                float mine = p.getHealth() / p.getMaxHealth();
                if (most == null) p.setHealth(p.getMaxHealth());
                else {
                    float his = most.getHealth() / most.getMaxHealth();
                    p.setHealth(Math.max(2, p.getMaxHealth() * Math.max(mine, his)));
                    most.setHealth(Math.max(1, most.getMaxHealth() * Math.min(mine, his)));
                    ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, most.getPos().add(0, 1, 0), 1.6f, 1, 14));
                }
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, p.getPos().add(0, 1, 0), 1.4f, 2, 14));
            }
            case 4 -> dance(p, w);
            default -> jackpot(p, w);
        }
    }

    /** Усі довкола забувають про бійку й кружляють. */
    private static void dance(ServerPlayerEntity p, ServerWorld w) {
        List<net.minecraft.entity.mob.MobEntity> all = w.getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, p.getBoundingBox().expand(16), e -> e.isAlive() && e.getMaxHealth() < 150 && !(e instanceof ShadowEntity));
        for (net.minecraft.entity.mob.MobEntity e : all) DANCES.add(e.getUuid());
        int[] tune = {0, 4, 7, 12, 7, 4, 2, 5, 9, 14, 9, 5};
        ShadowTasks.run(t -> {
            if (p.isRemoved() || p.getWorld() != w || t >= 200) {
                for (net.minecraft.entity.mob.MobEntity e : all) DANCES.remove(e.getUuid());
                return false;
            }
            if (t % 4 == 0) w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_NOTE_BLOCK_BIT.value(), SoundCategory.RECORDS, 1, (float) Math.pow(2, (tune[t / 4 % tune.length] - 6) / 12.0));
            for (net.minecraft.entity.mob.MobEntity e : all) {
                if (!e.isAlive() || e.isRemoved()) continue;
                e.setTarget(null);
                e.getNavigation().stop();
                float yaw = e.getYaw() + (e.getId() % 2 == 0 ? 19 : -19);
                e.setYaw(yaw);
                e.bodyYaw = e.headYaw = yaw;
                if (e.isOnGround() && t % 12 == e.getId() % 6) {
                    e.setVelocity(Math.cos(t * 0.3 + e.getId()) * 0.1, 0.3, Math.sin(t * 0.3 + e.getId()) * 0.1);
                    e.velocityModified = true;
                }
                if (t % 10 == e.getId() % 10) w.spawnParticles(net.minecraft.particle.ParticleTypes.NOTE, e.getX(), e.getY() + e.getHeight() + 0.3, e.getZ(), 1, 0.2, 0.1, 0.2, 1);
            }
            return true;
        });
    }

    private static void jackpot(ServerPlayerEntity p, ServerWorld w) {
        net.minecraft.item.Item[] pot = {net.minecraft.item.Items.GOLD_INGOT, net.minecraft.item.Items.GOLDEN_CARROT, net.minecraft.item.Items.EMERALD, ModItems.ESSENCE, net.minecraft.item.Items.GOLD_NUGGET, net.minecraft.item.Items.EXPERIENCE_BOTTLE, net.minecraft.item.Items.COOKIE, ModItems.DARK_MATTER, net.minecraft.item.Items.LAPIS_LAZULI, net.minecraft.item.Items.PUMPKIN_PIE};
        Vec3d at = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(1.6));
        ShadowTasks.run(t -> {
            if (t % 3 != 0) return true;
            net.minecraft.item.Item i = pot[w.random.nextInt(pot.length)];
            double a = w.random.nextDouble() * Math.PI * 2;
            net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(w, at.x, at.y + 0.6, at.z, new ItemStack(i, i == net.minecraft.item.Items.GOLD_NUGGET || i == net.minecraft.item.Items.LAPIS_LAZULI ? 3 : 1), Math.cos(a) * 0.14, 0.42, Math.sin(a) * 0.14);
            e.setPickupDelay(12);
            w.spawnEntity(e);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.6f, 0.8f + 0.03f * t);
            return t < 45;
        });
    }

    private static final class Bones extends Item {
        Bones(Settings s) {
            super(s);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack s = user.getStackInHand(hand);
            if (!(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
            p.getItemCooldownManager().set(this, WAIT);
            p.incrementStat(net.minecraft.stat.Stats.USED.getOrCreateStat(this));
            roll(p, -1, false);
            return TypedActionResult.success(s, true);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "bone_dice");
        }
    }
}
