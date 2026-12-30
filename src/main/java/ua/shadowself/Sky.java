package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.block.Fertilizable;
import net.minecraft.block.SaplingBlock;
import net.minecraft.block.StemBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;

/**
 * Погода в кишені. Під час дощу, снігу, грози чи ранкового туману тінь стягує небо собі в кишеню, і надворі розвиднюється,
 * а потім випускає його там, де глянеш: над полем, над ворогами чи над пожежею.
 */
public final class Sky {
    public enum Kind {
        NONE, RAIN, STORM, SNOW, FOG;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final class Cloud {
        ServerWorld w;
        Vec3d at;
        Kind kind;
        double r;
        int age, id;
        ServerPlayerEntity by;
        float hit;
    }

    static final int LASTS = 20 * 40;
    /** Як високо над землею висить хмара. */
    public static final float HIGH = 7.6f;
    private static AttachmentType<Integer> pocket;
    private static final List<Cloud> ALL = new ArrayList<>();
    private static int count;

    private Sky() {
    }

    static void init() {
        pocket = AttachmentRegistry.create(ShadowSelf.id("sky"), b -> b.persistent(Codec.INT).copyOnDeath());
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> server.execute(() -> send(h.player)));
    }

    /** Розігнати всі хмари з кишень. */
    public static void stop() {
        for (Cloud c : ALL) c.age = LASTS + 400;
    }

    static void clear() {
        ALL.clear();
    }

    public static Kind has(ServerPlayerEntity p) {
        return Kind.values()[Math.min(p.getAttachedOrElse(pocket, 0) & 7, Kind.values().length - 1)];
    }

    /** Друга погода, під першою: від {@link ShadowData#LV_SKY}. */
    public static Kind second(ServerPlayerEntity p) {
        return Kind.values()[Math.min(p.getAttachedOrElse(pocket, 0) >> 3 & 7, Kind.values().length - 1)];
    }

    public static void put(ServerPlayerEntity p, Kind k, Kind under) {
        p.setAttached(pocket, k.ordinal() | under.ordinal() << 3);
        send(p);
    }

    static void send(ServerPlayerEntity p) {
        ServerPlayNetworking.send(p, new Net.Pocketed(p.getAttachedOrElse(pocket, 0)));
    }

    /** Що зараз у небі над цим місцем. */
    static Kind above(ServerWorld w, BlockPos b) {
        if (!w.getDimension().hasSkyLight() || w.getDimension().hasFixedTime()) return Kind.NONE;
        if (w.isRaining()) {
            Biome.Precipitation what = w.getBiome(b).value().getPrecipitation(b);
            if (what == Biome.Precipitation.SNOW) return Kind.SNOW;
            if (what == Biome.Precipitation.RAIN) return w.isThundering() ? Kind.STORM : Kind.RAIN;
        }
        long t = Math.floorMod(w.getTimeOfDay(), 24000L);
        return !w.isRaining() && (t > 22300 || t < 1200) && w.getBiome(b).value().hasPrecipitation() ? Kind.FOG : Kind.NONE; // досвітня мла
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        Kind has = has(p);
        boolean more = has != Kind.NONE && p.isSneaking() && d.level >= ShadowData.LV_SKY && second(p) == Kind.NONE;
        if (has != Kind.NONE && !more) {
            Vec3d at = p.raycast(36, 1, true).getPos();
            LivingEntity t = ShadowLogic.lookTarget(p, p, 36);
            if (t != null) at = t.getPos();
            loose(p, d, has, Skills.ground(w, at.add(0, 0.5, 0)));
            put(p, second(p), Kind.NONE);
            return true;
        }
        BlockPos b = p.getBlockPos();
        if (!w.isSkyVisible(b.up())) {
            ShadowLogic.say(p, "sky_roof");
            return false;
        }
        Kind k = above(w, b);
        if (k == Kind.NONE) {
            ShadowLogic.say(p, w.isRaining() ? "sky_dry" : "sky_clear");
            return false;
        }
        put(p, k, has);
        if (k != Kind.FOG && w.getGameRules().getBoolean(GameRules.DO_WEATHER_CYCLE)) w.getServer().getOverworld().setWeather(20 * 60 * 8, 0, false, false);
        cast(w, new Net.Cloud(++count, p.getPos(), k.ordinal(), 9, 46, true));
        ShadowLogic.puddle(p, 1.8f, 50);
        ShadowLogic.sound(p, ModSounds.ABSORB, 0.6f);
        ShadowLogic.say(p, "sky_caught." + k.id());
        Path.done(p, Path.SKY);
        Lore.open(p, Lore.Page.SKY);
        return true;
    }

    private static void cast(ServerWorld w, Net.Cloud m) {
        for (ServerPlayerEntity o : w.getPlayers()) if (o.squaredDistanceTo(m.at()) < 110 * 110) ServerPlayNetworking.send(o, m);
    }

    static void loose(ServerPlayerEntity p, ShadowData d, Kind k, Vec3d at) {
        Cloud c = new Cloud();
        c.w = p.getServerWorld();
        c.at = at;
        c.kind = k;
        c.r = 7 + d.level * 0.08;
        c.by = p;
        c.id = ++count;
        c.hit = 8 + d.level * 0.34f;
        ALL.add(c);
        cast(c.w, new Net.Cloud(c.id, at, k.ordinal(), (float) c.r, LASTS, false));
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.6f);
        c.w.playSound(null, at.x, at.y + 6, at.z, k == Kind.STORM ? SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER : SoundEvents.WEATHER_RAIN_ABOVE, net.minecraft.sound.SoundCategory.WEATHER, k == Kind.STORM ? 1.2f : 0.7f, 1);
        ShadowLogic.say(p, "sky_loose." + k.id());
        Path.done(p, Path.SKY_LOOSE);
    }

    static void tick(MinecraftServer server) {
        ALL.removeIf(c -> {
            if (c.age++ > LASTS || c.by.isRemoved() && c.by.isDisconnected()) return true;
            work(c);
            return false;
        });
    }

    private static List<LivingEntity> inside(Cloud c) {
        return c.w.getEntitiesByClass(LivingEntity.class, net.minecraft.util.math.Box.of(c.at.add(0, 3, 0), c.r * 2, 12, c.r * 2), e -> e.isAlive() && e.getPos().subtract(c.at).horizontalLengthSquared() < c.r * c.r);
    }

    private static BlockPos spot(Cloud c) {
        double a = c.w.random.nextDouble() * Math.PI * 2, r = c.r * Math.sqrt(c.w.random.nextDouble());
        BlockPos b = BlockPos.ofFloored(c.at.x + Math.cos(a) * r, c.at.y, c.at.z + Math.sin(a) * r);
        for (int y = 4; y >= -4; y--) if (!c.w.getBlockState(b.up(y)).isAir()) return b.up(y);
        return b;
    }

    private static void work(Cloud c) {
        if (c.age < 24 || c.by.getWorld() != c.w) return; // спершу хмара має розкритись
        boolean wet = c.kind == Kind.RAIN || c.kind == Kind.STORM;
        if (wet) for (int i = 0; i < 5; i++) water(c, spot(c));
        if ((wet || c.kind == Kind.SNOW) && c.age % 12 == 0) { // пожежу під такою хмарою не розпалиш
            int r = (int) Math.ceil(c.r);
            BlockPos mid = BlockPos.ofFloored(c.at);
            for (BlockPos b : BlockPos.iterate(mid.add(-r, -4, -r), mid.add(r, 5, r))) if (c.w.getBlockState(b).getBlock() instanceof AbstractFireBlock && b.getSquaredDistance(c.at) < c.r * c.r + 9 && c.w.random.nextInt(3) == 0) c.w.removeBlock(b, false);
        }
        if (c.kind == Kind.SNOW && c.age % 4 == 0) {
            BlockPos b = spot(c);
            if (c.w.getFluidState(b).isOf(Fluids.WATER) && c.w.getBlockState(b).isOf(Blocks.WATER) && c.w.isAir(b.up())) {
                c.w.setBlockState(b, Blocks.FROSTED_ICE.getDefaultState());
                c.w.scheduleBlockTick(b, Blocks.FROSTED_ICE, 200 + c.w.random.nextInt(200));
            }
            if (c.w.getBlockState(b).getBlock() instanceof AbstractFireBlock) c.w.removeBlock(b, false);
        }
        if (c.age % 10 == 0) for (LivingEntity e : inside(c)) touch(c, e, wet);
        if (c.kind == Kind.STORM && c.age % 26 == 0) {
            List<LivingEntity> foes = new ArrayList<>(inside(c));
            foes.retainAll(ShadowLogic.enemies(c.by, c.at, c.r + 2));
            Vec3d at = foes.isEmpty() ? Vec3d.ofBottomCenter(spot(c).up()) : foes.get(c.w.random.nextInt(foes.size())).getPos();
            ShadowLogic.fx(c.by, Net.Fx.at(Net.FX_STRIKE, at, HIGH, c.w.random.nextInt(900), 14));
            c.w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, net.minecraft.sound.SoundCategory.WEATHER, 1.1f, 1.1f + 0.3f * c.w.random.nextFloat());
            c.w.playSound(null, at.x, at.y + 6, at.z, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, net.minecraft.sound.SoundCategory.WEATHER, 0.6f, 1.3f);
            for (LivingEntity e : foes) if (e.squaredDistanceTo(at) < 9) {
                Skills.hit(c.by, e, c.hit * (e.squaredDistanceTo(at) < 1.5 ? 1 : 0.55f));
                if (e.isAlive()) Special.stun(c.by, e, 10);
            }
        }
    }

    private static void water(Cloud c, BlockPos b) {
        BlockState s = c.w.getBlockState(b);
        if (s.getBlock() instanceof AbstractFireBlock) c.w.removeBlock(b, false);
        else if (s.getBlock() instanceof CampfireBlock && s.get(CampfireBlock.LIT)) CampfireBlock.extinguish(null, c.w, b, s);
        else if (s.getBlock() instanceof FarmlandBlock) c.w.setBlockState(b, s.with(FarmlandBlock.MOISTURE, 7), Block.NOTIFY_LISTENERS);
        else if (c.age % 3 == 0 && (s.getBlock() instanceof CropBlock || s.getBlock() instanceof SaplingBlock || s.getBlock() instanceof StemBlock) && s.getBlock() instanceof Fertilizable f && c.w.random.nextInt(3) == 0 && f.isFertilizable(c.w, b, s)) {
            f.grow(c.w, c.w.random, b, s); // дощ із кишені поживніший за звичайний
            c.w.spawnParticles(ModParticles.SPARK, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
        }
    }

    private static void touch(Cloud c, LivingEntity e, boolean wet) {
        boolean foe = e instanceof net.minecraft.entity.mob.Monster;
        if (wet) {
            if (e.isOnFire()) e.extinguish();
            if (e.getType() == EntityType.BLAZE || e.getType() == EntityType.ENDERMAN || e.getType() == EntityType.STRIDER || e.getType() == EntityType.MAGMA_CUBE) e.damage(e.getDamageSources().drown(), 3);
        }
        if (c.kind == Kind.SNOW && foe) {
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 2), c.by);
            e.setFrozenTicks(Math.min(e.getMinFreezeDamageTicks() + 60, e.getFrozenTicks() + 40));
            if (c.age % 30 == 0) {
                e.timeUntilRegen = 0;
                e.damage(c.by.getDamageSources().indirectMagic(c.by, c.by), c.hit * 0.22f);
            }
        }
        if (c.kind == Kind.FOG && foe && e instanceof MobEntity m && m.getMaxHealth() < 100) {
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60), c.by);
            if (m.getTarget() != null && m.squaredDistanceTo(m.getTarget()) > 6) m.setTarget(null);
        }
    }

    /** У випущеному тумані гравця не видно здалеку. */
    public static boolean hides(MobEntity m, ServerPlayerEntity p) {
        if (ALL.isEmpty() || m.getMaxHealth() >= 100) return false;
        for (Cloud c : ALL) if (c.kind == Kind.FOG && c.w == p.getWorld() && p.getPos().subtract(c.at).horizontalLengthSquared() < c.r * c.r && m.squaredDistanceTo(p) > 6) return true;
        return false;
    }

    /** Для перевірки. */
    public static int clouds() {
        return ALL.size();
    }
}
