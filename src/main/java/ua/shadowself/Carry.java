package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestTypes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Донеси мене. Смертельний удар валить тіло, а гравець стає власною тінню: хвилина, щоб дотягти себе до ліжка, до світла,
 * а як нема ні того, ні того - до променя, що впав неподалік. Не встиг - смерть справжня, з тим самим повідомленням.
 */
public final class Carry {
    public static final int TIME = 20 * 60, REST = 24000, LEVEL = 3;
    /** Скільки тіків забирає кожен удар по тілу. */
    private static final int BLOW = 50;
    /** Стільки треба протягти, щоб світло під самим носом не рятувало задарма. */
    private static final double LEAST = 8;

    public static final class Run {
        final ServerPlayerEntity p;
        final ServerWorld w;
        final DamageSource source;
        final Vec3d from;
        public FallenBody body;
        public Vec3d to;
        public int kind, left = TIME, age;
        private Net.Quest sent = Net.Quest.NONE;

        Run(ServerPlayerEntity p, DamageSource source) {
            this.p = p;
            this.source = source;
            w = p.getServerWorld();
            from = p.getPos();
        }
    }

    /** Для перевірки: старі сценарії мають помирати по-старому. */
    public static boolean off;
    private static final Map<UUID, Run> ON = new HashMap<>();
    private static AttachmentType<Long> last;

    private Carry() {
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("carried"), b -> b.persistent(Codec.LONG).copyOnDeath());
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !fall(p, source));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || of(p) == null || source.isOf(DamageTypes.GENERIC_KILL));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Run r = of(handler.player);
            if (r != null) lose(r); // вийшов посеред дороги - не доніс
        });
        // Тінь не має рук для чужих речей: лише двері відчиняються перед нею, а ворога вона може хіба відштовхнути
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!spirit(player)) return ActionResult.PASS;
            net.minecraft.block.Block b = world.getBlockState(hit.getBlockPos()).getBlock();
            return b instanceof DoorBlock || b instanceof FenceGateBlock || b instanceof TrapdoorBlock ? ActionResult.PASS : ActionResult.FAIL;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> spirit(player) ? TypedActionResult.fail(player.getStackInHand(hand)) : TypedActionResult.pass(player.getStackInHand(hand)));
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> spirit(player) ? ActionResult.FAIL : ActionResult.PASS);
        AttackBlockCallback.EVENT.register((player, world, hand, pos, side) -> spirit(player) ? ActionResult.FAIL : ActionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!spirit(player)) return ActionResult.PASS;
            if (player instanceof ServerPlayerEntity p && entity instanceof LivingEntity e && !(e instanceof FallenBody)) shove(p, e);
            return ActionResult.SUCCESS;
        });
    }

    static void clear() {
        ON.clear();
    }

    public static boolean spirit(PlayerEntity p) {
        return (Net.flags(p) & ShadowData.SPIRIT) != 0;
    }

    public static Run of(ServerPlayerEntity p) {
        return ON.get(p.getUuid());
    }

    private static long now(ServerPlayerEntity p) {
        return p.getServer().getOverworld().getTime();
    }

    /** Чи зможе тінь донести ще раз: по одному разу на добу. */
    public static boolean ready(ServerPlayerEntity p) {
        Long was = p.getAttached(last);
        return was == null || now(p) - was >= REST || now(p) < was;
    }

    /** Для перевірки: наче востаннє це було давно. */
    public static void rested(ServerPlayerEntity p) {
        p.removeAttached(last);
    }

    // ---- Падіння ----

    private static boolean fall(ServerPlayerEntity p, DamageSource source) {
        ShadowData d = ShadowData.get(p);
        if (off || ON.containsKey(p.getUuid()) || p.isCreative() || p.isSpectator() || d.level < LEVEL || Abyss.within(p) || !Rules.on(p.getServerWorld(), Rules.Rule.CARRY) || !ready(p)) return false;
        if (source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD) || p.getY() < p.getWorld().getBottomY() || source.getAttacker() instanceof PlayerEntity) return false;
        if (p.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING) || p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return false;
        if (Lent.away(p)) return false; // нести нікому: вона сьогодні в іншого
        if (d.fighting() || d.lord != null) return false; // бій із собою чи з Володарем вирішується до кінця
        begin(p, d, source);
        return true;
    }

    static void begin(ServerPlayerEntity p, ShadowData d, DamageSource source) {
        Run r = new Run(p, source);
        if (p.hasVehicle()) p.stopRiding();
        if (d.steed != null) d.steed.melt();
        ShadowLogic.dissolve(p, d);
        p.setHealth(1);
        p.extinguish();
        p.clearStatusEffects();
        p.setAir(p.getMaxAir());
        p.hurtTime = 0;
        r.body = FallenBody.of(r.w, p);
        ON.put(p.getUuid(), r);
        d.set(ShadowData.SPIRIT, true);
        aim(r);
        p.setVelocity(Vec3d.fromPolar(0, p.getYaw()).multiply(-0.25).add(0, 0.32, 0));
        p.velocityModified = true;
        ShadowLogic.puddle(r.body, 1.8f, 40);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 2.6f, 0, 14));
        ShadowLogic.sound(p, ModSounds.SOUL, 0.6f);
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.6f);
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(4, 44, 14));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.translatable("carry.shadowself.to." + r.kind).withColor(0xE8D9B0)));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.translatable("carry.shadowself.title").withColor(0xE9DDFF)));
        Lore.say(p, Lore.Line.CARRY);
        for (MobEntity m : r.w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(32), m -> m.getTarget() == p)) m.setTarget(null);
        send(r, true);
    }

    /** Куди тягти: найближче ліжко чи світло, а як немає - промінь падає десь поруч. */
    private static void aim(Run r) {
        BlockPos at = BlockPos.ofFloored(r.from);
        Vec3d best = null;
        double far = Double.MAX_VALUE;
        for (BlockPos b : r.w.getPointOfInterestStorage().getPositions(t -> t.matchesKey(PointOfInterestTypes.HOME), b -> true, at, 48, PointOfInterestStorage.OccupationStatus.ANY).toList()) {
            double q = b.getSquaredDistance(r.from);
            if (q < LEAST * LEAST || q >= far) continue;
            far = q;
            best = Vec3d.ofBottomCenter(b);
            r.kind = Net.Quest.CARRY_BED;
        }
        int wide = 26, high = 9;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) {
            if (x * x + z * z > wide * wide || !r.w.isChunkLoaded(at.getX() + x >> 4, at.getZ() + z >> 4)) continue;
            for (int y = -high; y <= high; y++) {
                m.set(at.getX() + x, at.getY() + y, at.getZ() + z);
                double q = m.getSquaredDistance(r.from);
                if (q < LEAST * LEAST || q >= far) continue;
                BlockState s = r.w.getBlockState(m);
                boolean sleeps = s.getBlock() instanceof BedBlock;
                if (!sleeps && !shines(s)) continue;
                far = q;
                best = Vec3d.ofBottomCenter(m);
                r.kind = sleeps ? Net.Quest.CARRY_BED : Net.Quest.CARRY_LIGHT;
            }
        }
        if (best == null) {
            r.kind = Net.Quest.CARRY_RAY;
            for (int i = 0; i < 24 && best == null; i++) {
                Vec3d to = r.from.add(Vec3d.fromPolar(0, r.w.random.nextFloat() * 360).multiply(26 - i * 0.6)), g = Odd.floor(r.w, to, 7, 7);
                if (g != null && Math.abs(g.y - r.from.y) < 7 && r.w.getFluidState(BlockPos.ofFloored(g)).isEmpty() && r.w.isSpaceEmpty(r.p, r.p.getDimensions(net.minecraft.entity.EntityPose.STANDING).getBoxAt(g.add(0, 0.05, 0)))) best = g;
            }
            if (best == null) best = r.from.add(Vec3d.fromPolar(0, r.p.getYaw()).multiply(12));
        }
        r.to = best;
    }

    /** Світло, що гріє: не вогонь, не лава й не портал. */
    private static boolean shines(BlockState s) {
        return s.getLuminance() >= 10 && s.getFluidState().isEmpty() && !s.isOf(Blocks.FIRE) && !s.isOf(Blocks.SOUL_FIRE) && !s.isOf(Blocks.NETHER_PORTAL) && !s.isOf(Blocks.END_PORTAL);
    }

    // ---- Дорога ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Run r = of(p);
        if (r == null) {
            d.set(ShadowData.SPIRIT, false);
            return;
        }
        if (p.getWorld() != r.w || !p.isAlive()) {
            lose(r);
            return;
        }
        r.age++;
        r.left--;
        if (r.body == null || r.body.isRemoved()) r.body = FallenBody.of(r.w, p);
        d.set(ShadowData.SPIRIT, true);
        for (int f : new int[]{ShadowData.FORM, ShadowData.ARMOR, ShadowData.WINGS, ShadowData.MEDITATE, ShadowData.SHIELD}) d.set(f, false);
        p.fallDistance = 0;
        p.setAir(p.getMaxAir());
        p.extinguish();
        if (p.getHealth() < 1) p.setHealth(1);
        r.body.follow(p);
        if (r.age % 10 == 0) {
            ShadowLogic.fx(p, new Net.Fx(Net.FX_TETHER, r.body.getId(), r.body.getX(), r.body.getY() + 0.3, r.body.getZ(), p.getId(), 0, 14));
            // Те, що тебе вбило, йде добивати: але тіні воно не бачить, лише тіло
            for (MobEntity m : r.w.getEntitiesByClass(MobEntity.class, r.body.getBoundingBox().expand(16, 6, 16), m -> m instanceof Monster && m.isAlive() && !(m instanceof RiftLord)))
                if (m.getTarget() == p || m.getTarget() == null && r.age > 60 && m.canSee(r.body)) m.setTarget(r.body);
        }
        if (r.left < 200 ? r.left % 20 == 0 : r.left % 60 == 0) ShadowLogic.sound(p, ModSounds.HEARTBEAT, r.left < 200 ? 1.25f : 0.9f);
        if (r.age % 4 == 0 && arrived(r)) {
            win(r);
            return;
        }
        if (r.left <= 0) {
            lose(r);
            return;
        }
        send(r, false);
    }

    private static boolean arrived(Run r) {
        Vec3d at = r.body.getPos();
        if (at.squaredDistanceTo(r.to) < 2.6 * 2.6) return true;
        if (at.squaredDistanceTo(r.from) < LEAST * LEAST) return false;
        for (BlockPos b : BlockPos.iterate(BlockPos.ofFloored(at).add(-2, -1, -2), BlockPos.ofFloored(at).add(2, 2, 2))) {
            BlockState s = r.w.getBlockState(b);
            if (s.getBlock() instanceof BedBlock || shines(s)) return true;
        }
        return false;
    }

    private static void send(Run r, boolean now) {
        Net.Quest q = new Net.Quest(r.kind, r.left, TIME, 0, 0, r.body.getId(), r.to.x, r.to.y, r.to.z);
        if (!now && r.left % 10 != 0 && q.body() == r.sent.body() && Math.abs(q.left() - r.sent.left()) < 15) return;
        r.sent = q;
        ServerPlayNetworking.send(r.p, q);
    }

    static void struck(FallenBody b, float amount) {
        for (Run r : ON.values()) if (r.body == b) {
            r.left -= BLOW;
            send(r, true);
        }
    }

    private static void shove(ServerPlayerEntity p, LivingEntity e) {
        Vec3d to = e.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
        e.takeKnockback(1.5, -to.x, -to.z);
        e.addVelocity(0, 0.18, 0);
        e.velocityModified = true;
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUNCH, e.getPos().add(0, e.getHeight() * 0.6, 0), 1, 0, 8));
        ShadowLogic.puff(e, 8);
        ShadowLogic.sound(e, ModSounds.SPLAT, 0.9f);
    }

    // ---- Кінець дороги ----

    private static void end(Run r) {
        ON.remove(r.p.getUuid());
        ShadowData.get(r.p).set(ShadowData.SPIRIT, false);
        r.p.setAttached(last, now(r.p));
        if (!r.p.isDisconnected()) {
            ServerPlayNetworking.send(r.p, Net.Quest.NONE);
            ShadowLogic.fx(r.p, Net.Fx.on(Net.FX_TETHER, r.p, r.p.getId(), 0, 0));
        }
        if (r.body != null) {
            if (r.p.getWorld() == r.w) r.p.requestTeleport(r.body.getX(), r.body.getY() + 0.05, r.body.getZ());
            r.body.discard();
        }
    }

    private static void win(Run r) {
        ServerPlayerEntity p = r.p;
        end(r);
        p.setHealth(Math.max(8, p.getMaxHealth() * 0.4f));
        p.getHungerManager().setFoodLevel(Math.max(8, p.getHungerManager().getFoodLevel()));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 120, 1));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 2, false, false));
        p.setVelocity(Vec3d.ZERO);
        p.velocityModified = true;
        ShadowLogic.puddle(p, 2.2f, 40);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 3.4f, 1, 16));
        ShadowLogic.puff(p, 26);
        r.w.spawnParticles(ModParticles.SPARK, p.getX(), p.getY() + 0.8, p.getZ(), 40, 0.5, 0.7, 0.5, 0.05);
        ShadowLogic.sound(p, ModSounds.AWAKEN, 1.2f);
        ShadowLogic.say(p, "carry_done");
        for (MobEntity m : r.w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(24), m -> m.getTarget() instanceof FallenBody)) m.setTarget(null);
        Lore.say(p, Lore.Line.CARRIED);
        Lore.open(p, Lore.Page.CARRY);
        Path.done(p, Path.CARRY);
        Saga.write(p, Saga.Deed.CARRY, Text.empty(), null);
        ShadowLogic.addXp(p, ShadowData.get(p), 40);
    }

    /** Не доніс: тепер по-справжньому, на тому місці, де лишилося тіло. */
    static void lose(Run r) {
        ServerPlayerEntity p = r.p;
        end(r);
        if (!p.isAlive()) return;
        p.timeUntilRegen = 0;
        p.damage(r.source, Float.MAX_VALUE);
        if (p.isAlive()) p.kill();
    }

    /** Для перевірки: скільки лишилось. */
    public static void hurry(ServerPlayerEntity p, int left) {
        if (of(p) != null) of(p).left = left;
    }
}
