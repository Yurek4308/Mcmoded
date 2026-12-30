package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CarvedPumpkinBlock;
import net.minecraft.block.FireBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.SoulFireBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * З'їсти світло: тінь ковтає смолоскипи, ліхтарі, свічки й багаття довкола, темніє, важчає, а тоді випльовує все одним спалахом.
 * Проковтнуте лишається в гравця на збереженні: хоч би що сталося, кожен вогник вернеться на своє місце.
 */
public final class Gulp {
    record Light(RegistryKey<World> world, BlockPos pos, BlockState was) {
        static final Codec<Light> CODEC = RecordCodecBuilder.create(i -> i.group(World.CODEC.fieldOf("world").forGetter(Light::world), BlockPos.CODEC.fieldOf("pos").forGetter(Light::pos),
                BlockState.CODEC.fieldOf("was").forGetter(Light::was)).apply(i, Light::new));
    }

    /** Живе лише в памʼяті: коли почала, що ще летить до рота, скільки вогнів не з блоків. */
    private static final class Meal {
        final List<Light> table = new ArrayList<>();
        int since, sparks, sent = -1;
    }

    /** Скільки тіків тримає в собі, доки сама не випустить; не чіпати сусідів і не сипати предметами. */
    static final int HOLDS = 20 * 45, QUIET = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
    private static AttachmentType<List<Light>> belly;
    private static final Map<UUID, Meal> ON = new HashMap<>();

    private Gulp() {
    }

    static void init() {
        belly = AttachmentRegistry.create(ShadowSelf.id("belly"), b -> b.persistent(Light.CODEC.listOf()).copyOnDeath());
    }

    static void clear() {
        ON.clear();
    }

    private static List<Light> eaten(ServerPlayerEntity p) {
        return p.getAttachedOrElse(belly, List.of());
    }

    public static int count(ServerPlayerEntity p) {
        Meal m = ON.get(p.getUuid());
        return eaten(p).size() + (m == null ? 0 : m.sparks);
    }

    static int most(ShadowData d) {
        return 6 + d.level / 2;
    }

    /** На що перетворюється вогник, коли його з'їли; null - це не їжа. */
    static BlockState without(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof TorchBlock && !(b instanceof net.minecraft.block.RedstoneTorchBlock) || b instanceof LanternBlock) return s.getFluidState().isEmpty() ? Blocks.AIR.getDefaultState() : s.getFluidState().getBlockState();
        if (b instanceof AbstractCandleBlock && s.contains(AbstractCandleBlock.LIT) && s.get(AbstractCandleBlock.LIT)) return s.with(AbstractCandleBlock.LIT, false);
        if (b instanceof CampfireBlock && s.get(CampfireBlock.LIT)) return s.with(CampfireBlock.LIT, false);
        if (b == Blocks.JACK_O_LANTERN) return Blocks.CARVED_PUMPKIN.getDefaultState().with(CarvedPumpkinBlock.FACING, s.get(CarvedPumpkinBlock.FACING));
        if (b instanceof FireBlock || b instanceof SoulFireBlock) return Blocks.AIR.getDefaultState();
        return null;
    }

    /** Яким кольором світитиме крапля. */
    private static int hue(BlockState s) {
        return s.isOf(Blocks.SOUL_TORCH) || s.isOf(Blocks.SOUL_WALL_TORCH) || s.isOf(Blocks.SOUL_LANTERN) || s.isOf(Blocks.SOUL_CAMPFIRE) || s.isOf(Blocks.SOUL_FIRE) ? 1 : 0;
    }

    // ---- Їсти ----

    /** Перше натискання - бенкет, друге - спалах. */
    static boolean use(ServerPlayerEntity p, ShadowData d) {
        if (count(p) > 0 || ON.containsKey(p.getUuid())) {
            flare(p, d);
            return true;
        }
        if (!p.getAbilities().allowModifyWorld) return false;
        ServerWorld w = p.getServerWorld();
        int r = 7 + d.level / 7;
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos b : BlockPos.iterate(p.getBlockPos().add(-r, -5, -r), p.getBlockPos().add(r, 7, r))) {
            BlockState s = w.getBlockState(b);
            if (s.isAir() || s.getLuminance() < 2 && !(s.getBlock() instanceof FireBlock) || without(s) == null || b.getSquaredDistance(p.getPos()) > r * r || !w.canPlayerModifyAt(p, b)) continue;
            found.add(b.toImmutable());
        }
        List<LivingEntity> burning = w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r), e -> e.isOnFire() && !e.isFireImmune() && (e == p || !(e instanceof net.minecraft.entity.mob.Monster)));
        if (found.isEmpty() && burning.isEmpty()) {
            ShadowLogic.say(p, "gulp_none");
            return false;
        }
        found.sort(Comparator.comparingDouble(b -> b.getSquaredDistance(p.getPos())));
        Meal m = new Meal();
        for (BlockPos b : found.subList(0, Math.min(found.size(), most(d)))) m.table.add(new Light(w.getRegistryKey(), b, w.getBlockState(b)));
        for (LivingEntity e : burning) { // чужий вогонь теж світло
            e.extinguish();
            m.sparks++;
            fly(p, e.getPos().add(0, e.getHeight() * 0.5, 0), 0);
        }
        ON.put(p.getUuid(), m);
        ShadowLogic.sound(p, ModSounds.ABSORB, 0.75f);
        ShadowLogic.puddle(p, 1.6f, 40);
        ShadowLogic.say(p, "gulp");
        Lore.say(p, Lore.Line.GULP);
        Lore.open(p, Lore.Page.GULP);
        return true;
    }

    private static void fly(ServerPlayerEntity p, Vec3d from, int hue) {
        ShadowLogic.fx(p, new Net.Fx(Net.FX_GULP, p.getId(), from.x, from.y, from.z, hue, 0, 15));
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Meal m = ON.get(p.getUuid());
        if (m == null) {
            if (!eaten(p).isEmpty()) back(p.getServer(), p); // світ закрили з повним животом: усе повертається
            return;
        }
        m.since++;
        ServerWorld w = p.getServerWorld();
        // Один по одному, від найближчого: темрява розходиться колами
        for (int i = 0; i < 1 + m.table.size() / 12 && m.since > 4 && m.since % 2 == 0 && !m.table.isEmpty(); i++) {
            Light l = m.table.remove(0);
            BlockState now = w.getBlockState(l.pos);
            if (w.getRegistryKey() != l.world || !now.equals(l.was)) continue;
            List<Light> all = new ArrayList<>(eaten(p));
            all.add(l);
            p.setAttached(belly, List.copyOf(all)); // спершу записати, а тоді гасити: загубити нічого не можна
            w.setBlockState(l.pos, without(now), QUIET);
            fly(p, Vec3d.ofCenter(l.pos), hue(now));
            w.playSound(null, l.pos, SoundEvents.BLOCK_CANDLE_EXTINGUISH, net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 0.7f + 0.03f * all.size());
        }
        int n = count(p);
        if (n != m.sent) {
            m.sent = n;
            tell(p, n);
        }
        if (n >= 20) Path.done(p, Path.GULP_ALL);
        if (n > 0 && p.age % 20 == 0) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 240, 0, true, false, false));
        if (n == 0 && m.table.isEmpty() || m.since > HOLDS || !p.isAlive() || d.has(ShadowData.LENT)) {
            if (m.since > HOLDS && p.isAlive()) flare(p, d);
            else stop(p);
        }
    }

    private static void tell(ServerPlayerEntity p, int n) {
        Net.Belly m = new Net.Belly(p.getId(), n);
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
    }

    /** Без спалаху: просто все на місця. */
    static void stop(ServerPlayerEntity p) {
        ON.remove(p.getUuid());
        back(p.getServer(), p);
        tell(p, 0);
    }

    private static void back(MinecraftServer server, ServerPlayerEntity p) {
        List<Light> all = eaten(p);
        p.removeAttached(belly);
        for (Light l : all) {
            ServerWorld w = server.getWorld(l.world);
            if (w == null) continue;
            BlockState now = w.getBlockState(l.pos), empty = without(l.was);
            boolean free = now.equals(empty) || now.isAir() || now.isReplaceable() && now.getFluidState().isEmpty();
            if (free && l.was.canPlaceAt(w, l.pos)) w.setBlockState(l.pos, l.was, QUIET);
            else if (empty != null && empty.isAir() && !(l.was.getBlock() instanceof net.minecraft.block.AbstractFireBlock)) { // місце зайняли: вогник дістанеться господареві
                ItemStack s = new ItemStack(l.was.getBlock().asItem());
                if (!s.isEmpty() && !p.getInventory().insertStack(s)) Block.dropStack(w, l.pos, s);
            }
        }
    }

    // ---- Спалах ----

    static void flare(ServerPlayerEntity p, ShadowData d) {
        int n = count(p);
        ServerWorld w = p.getServerWorld();
        List<Light> all = eaten(p);
        for (Light l : all) if (l.world == w.getRegistryKey()) ShadowLogic.fx(p, new Net.Fx(Net.FX_GULP, p.getId(), l.pos.getX() + 0.5, l.pos.getY() + 0.5, l.pos.getZ() + 0.5, hue(l.was), 1, 12));
        stop(p);
        if (n <= 0) return;
        double r = Math.min(20, 5 + n * 0.55);
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_FLARE, p, (float) r, n, 26));
        ShadowLogic.sound(p, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 1.5f);
        ShadowLogic.sound(p, ModSounds.AWAKEN, 1.3f);
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), r)) {
            double near = 1 - Math.sqrt(e.squaredDistanceTo(p)) / r * 0.6;
            // Тим, хто боїться сонця, і чужим тіням світло болить дужче
            boolean dark = e.getType().isIn(EntityTypeTags.UNDEAD) || e instanceof RiftShade || e instanceof RebelShadow || e instanceof LooseShade || e.getType() == net.minecraft.entity.EntityType.WARDEN || e.getType() == net.minecraft.entity.EntityType.ENDERMAN;
            Skills.hit(p, e, (float) ((4 + n * 0.8 + d.level * 0.12) * near * (dark ? 1.7 : 1)));
            if (!e.isAlive()) continue;
            boolean boss = e.getMaxHealth() >= 100;
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100), p);
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 100, 0, false, false), p);
            if (dark && !e.isFireImmune()) e.setOnFireForTicks(60);
            if (e instanceof MobEntity m && !boss) {
                m.setTarget(null);
                m.getNavigation().stop();
                Special.stun(p, m, 24);
            }
            e.takeKnockback(boss ? 0.3 : 0.9 * near, p.getX() - e.getX(), p.getZ() - e.getZ());
        }
        Path.done(p, Path.GULP);
        ShadowLogic.say(p, "gulp_flare", n);
    }

    /** Вийшов зі світу: вогники вертаються просто зараз. */
    static void leave(ServerPlayerEntity p) {
        ON.remove(p.getUuid());
        back(p.getServer(), p);
    }
}
