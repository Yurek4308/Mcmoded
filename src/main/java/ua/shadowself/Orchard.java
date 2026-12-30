package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Плоди з тіні. Труси не дерево, а його тінь: присядь порожньою рукою, і вона проступить на землі, а права кнопка її струсить.
 * У кожної породи свій плід. Опівночі, у тіні від місяця, падає таке, чого вдень на жодному дереві нема.
 */
public final class Orchard {
    public enum Fruit {
        ACORN("dusk_acorn", 3, 0.10f, new StatusEffectInstance(StatusEffects.ABSORPTION, 20 * 90, 1)),
        PEAR("coal_pear", 5, 0.12f, new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 40), new StatusEffectInstance(StatusEffects.NIGHT_VISION, 20 * 120)),
        NUT("pale_nut", 3, 0.10f, new StatusEffectInstance(StatusEffects.SPEED, 20 * 60, 1)),
        CONE("frost_cone", 2, 0.10f, new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 45), new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 20 * 90)),
        FIG("vine_fig", 4, 0.10f, new StatusEffectInstance(StatusEffects.JUMP_BOOST, 20 * 60, 2), new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 60)),
        PLUM("amber_plum", 4, 0.12f, new StatusEffectInstance(StatusEffects.HASTE, 20 * 90, 1)),
        CHERRY("dream_cherry", 3, 0.12f, new StatusEffectInstance(StatusEffects.REGENERATION, 20 * 12, 1)),
        MANGO("tide_mango", 5, 0.12f, new StatusEffectInstance(StatusEffects.WATER_BREATHING, 20 * 120), new StatusEffectInstance(StatusEffects.DOLPHINS_GRACE, 20 * 60)),
        BERRY("bell_berry", 2, 0.10f, new StatusEffectInstance(StatusEffects.LUCK, 20 * 240, 1)),
        PEPPER("cinder_pepper", 3, 0.15f, new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 20 * 120), new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 25, 1)),
        /** Опівнічний: щоразу інше диво. */
        MOONFRUIT("midnight_fruit", 4, 1);

        public final String id;
        public Item item;
        final int food;
        final float energy;
        final StatusEffectInstance[] effects;

        Fruit(String id, int food, float energy, StatusEffectInstance... effects) {
            this.id = id;
            this.food = food;
            this.energy = energy;
            this.effects = effects;
        }
    }

    /** Що стається з тим, хто з'їв опівнічний плід. */
    public enum Oddity {
        TINY, HUGE, FLOAT, CROWD, TREES, HOLLOW, STARS, TWICE
    }

    /** Скільки разів за день одна тінь щось дає. */
    private static final int A_DAY = 3;
    /** Хто коли яке дерево трусив: місце стовбура, день і скільки разів. */
    private static AttachmentType<List<Long>> shaken;
    private static AttachmentType<Integer> tasted;
    private static final Map<UUID, Integer> READY = new HashMap<>();
    private static final Map<UUID, Integer> SIZED = new HashMap<>();
    /** Для перевірки: яке диво буде наступним; -1 - як випаде. */
    public static int next = -1;

    private Orchard() {
    }

    static void init() {
        shaken = AttachmentRegistry.create(ShadowSelf.id("shaken"), b -> b.persistent(Codec.LONG.listOf()).copyOnDeath());
        tasted = AttachmentRegistry.create(ShadowSelf.id("fruits"), b -> b.persistent(Codec.INT).copyOnDeath());
        for (Fruit f : Fruit.values()) f.item = make(f);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand != Hand.MAIN_HAND || !player.isSneaking() || !player.getMainHandStack().isEmpty() || player.isSpectator() || hit.getSide().getOffsetY() <= 0) return ActionResult.PASS;
            BlockPos leaf = above(world, hit.getPos());
            if (leaf == null) return ActionResult.PASS;
            if (player instanceof ServerPlayerEntity p) shake(p, leaf, hit.getPos());
            return ActionResult.success(world.isClient);
        });
    }

    static void clear() {
        READY.clear();
        SIZED.clear();
    }

    private static Item make(Fruit f) {
        net.minecraft.component.type.FoodComponent.Builder b = new net.minecraft.component.type.FoodComponent.Builder().nutrition(f.food).saturationModifier(0.5f).alwaysEdible().snack();
        for (StatusEffectInstance e : f.effects) b.statusEffect(e, 1);
        return Registry.register(Registries.ITEM, ShadowSelf.id(f.id), new Item(new Item.Settings().food(b.build()).rarity(f == Fruit.MOONFRUIT ? Rarity.EPIC : Rarity.UNCOMMON)) {
            @Override
            public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
                ItemStack left = super.finishUsing(stack, world, user);
                if (user instanceof ServerPlayerEntity p) eat(p, f);
                return left;
            }

            @Override
            public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
                ModItems.lore(tooltip, f.id);
            }
        });
    }

    // ---- Чия це тінь ----

    public static boolean leafy(BlockState s) {
        return s.getBlock() instanceof LeavesBlock || s.isIn(BlockTags.LEAVES) || s.isIn(BlockTags.WART_BLOCKS);
    }

    public static boolean woody(BlockState s) {
        return s.isIn(BlockTags.LOGS);
    }

    /** Крона, чия тінь падає сюди: іти від землі назустріч світлу, доки не впрешся в листя. */
    public static BlockPos above(World w, Vec3d at) {
        float[] way = Slant.of(w, at, 1);
        if (way == null) return null;
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (float h = 0.6f; h < 26; h += 0.4f) {
            b.set(MathHelper.floor(at.x - way[0] * h), MathHelper.floor(at.y + h), MathHelper.floor(at.z - way[1] * h));
            BlockState s = w.getBlockState(b);
            if (leafy(s) || woody(s)) return b.toImmutable();
            if (s.isOpaqueFullCube(w, b)) return null; // світло сюди не доходить
        }
        return null;
    }

    /** Уся тінь дерева з'їхалася б на один стовбур: його найнижче поліно і є дерево. null - листя без стовбура. */
    public static BlockPos trunk(World w, BlockPos from) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(from));
        Set<BlockPos> seen = new HashSet<>(queue);
        BlockPos log = woody(w.getBlockState(from)) ? from : null;
        while (log == null && !queue.isEmpty() && seen.size() < 700) {
            BlockPos b = queue.poll();
            for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values()) {
                BlockPos q = b.offset(d);
                if (!q.isWithinDistance(from, 8) || !seen.add(q)) continue;
                BlockState s = w.getBlockState(q);
                if (woody(s)) {
                    log = q;
                    break;
                }
                if (leafy(s)) queue.add(q);
            }
        }
        if (log == null) return null;
        for (int i = 0; i < 40; i++) { // донизу, хоч би й навскіс, як в акації
            BlockPos down = null;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if ((down == null || x == 0 && z == 0) && woody(w.getBlockState(log.add(x, -1, z)))) down = log.add(x, -1, z);
            if (down == null) break;
            log = down;
        }
        return log;
    }

    public static Fruit of(World w, BlockState leaf) {
        Block b = leaf.getBlock();
        String id = Registries.BLOCK.getId(b).getPath();
        if (leaf.isIn(BlockTags.WART_BLOCKS) || id.contains("crimson") || id.contains("warped")) return Fruit.PEPPER;
        if (id.contains("dark_oak")) return Fruit.PEAR;
        if (id.contains("birch")) return Fruit.NUT;
        if (id.contains("spruce")) return Fruit.CONE;
        if (id.contains("jungle")) return Fruit.FIG;
        if (id.contains("acacia")) return Fruit.PLUM;
        if (id.contains("cherry")) return Fruit.CHERRY;
        if (id.contains("mangrove")) return Fruit.MANGO;
        if (id.contains("azalea")) return Fruit.BERRY;
        if (b == Blocks.OAK_LEAVES || id.contains("oak")) return Fruit.ACORN;
        Fruit[] all = Fruit.values();
        return all[Math.floorMod(id.hashCode(), all.length - 1)]; // дерева з інших модів теж родять, і завжди те саме
    }

    public static boolean midnight(World w) {
        long t = w.getTimeOfDay() % 24000;
        return w.getDimension().hasSkyLight() && !w.getDimension().hasFixedTime() && t > 16800 && t < 19200;
    }

    // ---- Трусити ----

    private static void shake(ServerPlayerEntity p, BlockPos leaf, Vec3d at) {
        ServerWorld w = p.getServerWorld();
        if (p.age < READY.getOrDefault(p.getUuid(), 0) || Lent.away(p)) return;
        BlockState s = w.getBlockState(leaf);
        BlockPos trunk = trunk(w, leaf);
        if (trunk == null) {
            ShadowLogic.say(p, "fruit_bare");
            return;
        }
        if (woody(s)) { // влучив у стовбур: порода та сама, але листя шукаємо поруч
            for (BlockPos b : BlockPos.iterate(leaf.add(-2, 0, -2), leaf.add(2, 6, 2))) if (leafy(w.getBlockState(b))) {
                s = w.getBlockState(b);
                break;
            }
            if (woody(s)) {
                ShadowLogic.say(p, "fruit_bare");
                return;
            }
        }
        if (s.getBlock() instanceof LeavesBlock && s.contains(LeavesBlock.PERSISTENT) && s.get(LeavesBlock.PERSISTENT)) { // садив не вітер, а чиясь рука з листям
            ShadowLogic.say(p, "fruit_bare");
            return;
        }
        READY.put(p.getUuid(), p.age + 16);
        p.swingHand(Hand.MAIN_HAND, true);
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_AZALEA_LEAVES_HIT, SoundCategory.BLOCKS, 1, 0.6f);
        w.playSound(null, leaf, SoundEvents.BLOCK_GRASS_BREAK, SoundCategory.BLOCKS, 0.8f, 0.7f);
        w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), leaf.getX() + 0.5, leaf.getY(), leaf.getZ() + 0.5, 14, 1.1, 0.3, 1.1, 0);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_SHAKE, Vec3d.ofBottomCenter(trunk), 1, 0, 24));
        Lore.open(p, Lore.Page.FRUIT);
        Lore.say(p, Lore.Line.FRUIT);
        int left = left(p, w, trunk);
        if (left <= 0) {
            ShadowLogic.say(p, "fruit_empty");
            return;
        }
        boolean moon = midnight(w);
        if (w.random.nextFloat() < 0.25f && left < A_DAY) return; // не щоразу падає
        spent(p, w, trunk, A_DAY - left + 1);
        Fruit f = moon && w.random.nextFloat() < 0.6f ? Fruit.MOONFRUIT : of(w, s);
        int n = f == Fruit.MOONFRUIT ? 1 : 1 + w.random.nextInt(2);
        for (int i = 0; i < n; i++) drop(p, f, at.add((w.random.nextDouble() - 0.5) * 1.6, 0, (w.random.nextDouble() - 0.5) * 1.6), 4 + i * 5);
        ShadowLogic.addXp(p, ShadowData.get(p), 2);
        Path.done(p, Path.FRUIT);
        int mask = p.getAttachedOrElse(tasted, 0) | 1 << f.ordinal();
        p.setAttached(tasted, mask);
        if (Integer.bitCount(mask & (1 << Fruit.PEPPER.ordinal()) - 1) >= 7 && (mask >> Fruit.MOONFRUIT.ordinal() & 1) != 0) Path.done(p, Path.ALL_FRUIT);
    }

    /** Плід не падає згори: він випірнає з тіні, наче з води. */
    private static void drop(ServerPlayerEntity p, Fruit f, Vec3d at, int wait) {
        ServerWorld w = p.getServerWorld();
        Vec3d floor = Skills.ground(w, at.add(0, 1, 0));
        Skills.after(p, wait, () -> {
            ItemEntity e = new ItemEntity(w, floor.x, floor.y + 0.1, floor.z, new ItemStack(f.item));
            e.setVelocity((w.random.nextDouble() - 0.5) * 0.08, 0.3, (w.random.nextDouble() - 0.5) * 0.08);
            e.setToDefaultPickupDelay();
            w.spawnEntity(e);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, floor, 0.55f, 0, 20));
            w.spawnParticles(f == Fruit.MOONFRUIT ? ModParticles.SPARK : ModParticles.DROP, floor.x, floor.y + 0.15, floor.z, 8, 0.12, 0.1, 0.12, 0.08);
            w.playSound(null, floor.x, floor.y, floor.z, SoundEvents.ENTITY_CHICKEN_EGG, SoundCategory.BLOCKS, 0.7f, f == Fruit.MOONFRUIT ? 0.6f : 1.2f);
        });
    }

    private static long day(ServerWorld w) {
        return w.getServer().getOverworld().getTimeOfDay() / 24000;
    }

    private static int left(ServerPlayerEntity p, ServerWorld w, BlockPos trunk) {
        List<Long> all = p.getAttachedOrElse(shaken, List.of());
        for (int i = 0; i + 1 < all.size(); i += 2) if (all.get(i) == trunk.asLong() && all.get(i + 1) >> 4 == day(w)) return A_DAY - (int) (all.get(i + 1) & 15);
        return A_DAY;
    }

    private static void spent(ServerPlayerEntity p, ServerWorld w, BlockPos trunk, int times) {
        List<Long> all = p.getAttachedOrElse(shaken, List.of()), now = new ArrayList<>();
        for (int i = 0; i + 1 < all.size(); i += 2) if (all.get(i) != trunk.asLong() && all.get(i + 1) >> 4 == day(w)) {
            now.add(all.get(i));
            now.add(all.get(i + 1));
        }
        now.add(trunk.asLong());
        now.add(day(w) << 4 | times);
        while (now.size() > 160) now.remove(0);
        if (now.size() % 2 == 1) now.remove(0);
        p.setAttached(shaken, List.copyOf(now));
    }

    // ---- Їсти ----

    private static void eat(ServerPlayerEntity p, Fruit f) {
        ShadowData d = ShadowData.get(p);
        d.energy = Math.min(d.maxEnergy(), d.energy + d.maxEnergy() * f.energy);
        ShadowLogic.puddle(p, 0.9f, 24);
        if (f == Fruit.MOONFRUIT) wonder(p, d, Oddity.values()[next >= 0 ? next % Oddity.values().length : p.getRandom().nextInt(Oddity.values().length)]);
    }

    static void wonder(ServerPlayerEntity p, ShadowData d, Oddity o) {
        ServerWorld w = p.getServerWorld();
        ShadowLogic.say(p, "odd_fruit." + o.name().toLowerCase(java.util.Locale.ROOT));
        ShadowLogic.sound(p, ModSounds.AWAKEN, 1.5f);
        Lore.say(p, Lore.Line.FRUIT_ODD);
        switch (o) {
            case TINY -> size(p, -0.72, 20 * 60);
            case HUGE -> {
                size(p, 1.1, 20 * 45);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 45, 1));
            }
            case FLOAT -> { // земля відпускає, а потім бережно ставить назад
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.LEVITATION, 60, 2));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 30));
            }
            case CROWD -> { // з тіні виходять ті, кого ніхто не кликав, і хвилину стоять за тебе
                for (int i = 0; i < 4; i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos()).temporary(20 * 60);
            }
            case TREES -> { // дерево, до якого тебе перенесе його власна тінь
                List<BlockPos> tops = new ArrayList<>();
                for (int i = 0; i < 160 && tops.size() < 6; i++) {
                    BlockPos b = p.getBlockPos().add(w.random.nextInt(81) - 40, 0, w.random.nextInt(81) - 40);
                    if (!w.isChunkLoaded(b)) continue;
                    BlockPos top = w.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, b);
                    if (leafy(w.getBlockState(top.down())) && top.getSquaredDistance(p.getPos()) > 100) tops.add(top);
                }
                if (!tops.isEmpty()) {
                    ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.OWN, Net.Fx.RIFT, 0.9f, 18));
                    Skills.move(p, Vec3d.ofBottomCenter(tops.get(w.random.nextInt(tops.size()))));
                    ShadowLogic.sound(p, ModSounds.STEP, 0.8f);
                }
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 20));
            }
            case HOLLOW -> { // хвилину тебе наче немає
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 20 * 60));
                for (MobEntity m : w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(32), m -> m.getTarget() == p)) m.setTarget(null);
            }
            case STARS -> { // дощ зірок на ворогів довкола
                ShadowTasks.run(t -> {
                    if (!p.isAlive() || p.getWorld() != w) return false;
                    if (t % 5 == 0) {
                        List<LivingEntity> foes = ShadowLogic.enemies(p, p.getPos(), 18);
                        Vec3d to = foes.isEmpty() ? p.getPos().add((w.random.nextDouble() - 0.5) * 14, 0, (w.random.nextDouble() - 0.5) * 14) : foes.get(w.random.nextInt(foes.size())).getPos();
                        ShadowBolt b = new ShadowBolt(p, w, 8 + d.level * 0.2f, 0);
                        b.setPosition(to.x + 3, to.y + 14, to.z + 2);
                        b.setVelocity(to.subtract(b.getPos()).normalize().multiply(1.4));
                        w.spawnEntity(b);
                    }
                    return t < 100;
                });
            }
            case TWICE -> { // усе добре, що на тобі є, триватиме вдвічі довше, а сила знову повна
                d.energy = d.maxEnergy();
                java.util.Arrays.fill(d.readyAt, 0);
                for (StatusEffectInstance e : List.copyOf(p.getStatusEffects())) if (e.getEffectType().value().isBeneficial() && !e.isInfinite()) p.addStatusEffect(new StatusEffectInstance(e.getEffectType(), e.getDuration() * 2, e.getAmplifier()));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 1));
            }
        }
    }

    private static void size(ServerPlayerEntity p, double by, int ticks) {
        var scale = p.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (scale == null) return;
        var id = ShadowSelf.id("odd_fruit");
        scale.removeModifier(id);
        scale.addTemporaryModifier(new EntityAttributeModifier(id, by, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        int until = p.age + ticks;
        SIZED.put(p.getUuid(), until);
        ShadowTasks.run(t -> {
            if (p.isRemoved() || SIZED.getOrDefault(p.getUuid(), 0) != until) return false;
            if (t < ticks) return true;
            var now = p.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
            if (now != null) now.removeModifier(id);
            SIZED.remove(p.getUuid());
            ShadowLogic.puff(p, 14);
            return false;
        });
    }

    /** Для перевірки: забути, що й коли трусили. */
    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(shaken);
        p.removeAttached(tasted);
        READY.remove(p.getUuid());
    }
}
