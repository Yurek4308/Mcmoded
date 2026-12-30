package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Сни. Ліг спати - і сниться те, що було вдень: кого найбільше бив, той завбільшки з дім; руда, яку копав, тікає на ніжках;
 * хто падав чи літав, падає вгору; хто торгував, шукає, котрий із селян несправжній; а хто ледь не загинув, від того щось біжить.
 * Сон минає за хвилину, присісти надовго - прокинутися. Ніч після нього минає, як після звичайного.
 */
public final class Dreams {
    public enum Dream {
        GIANT(Net.Quest.GIANT, 80), ORES(Net.Quest.ORES, 70), RINGS(Net.Quest.RINGS, 50), CROWD(Net.Quest.CROWD, 75), CHASE(Net.Quest.CHASE, 60),
        /** Чужий сон: сюди заходять крізь подушку селянина. */
        NIGHTMARE(Net.Quest.NIGHTMARE, 80);

        final int quest, lasts;

        Dream(int quest, int seconds) {
            this.quest = quest;
            lasts = seconds * 20;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Що сталося від минулого сну. */
    public static final class Day {
        private static final Codec<Day> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("what", Map.of()).forGetter(d -> d.what),
                Codec.INT.optionalFieldOf("last", -1).forGetter(d -> d.last), Codec.LONG.optionalFieldOf("night", -1L).forGetter(d -> d.night)).apply(i, Day::new));
        /** «bit:minecraft:creeper», «ore:minecraft:coal_ore», «mined», «fell», «far», «talk», «near». */
        public final Map<String, Integer> what;
        int last;
        long night;

        Day() {
            this(Map.of(), -1, -1);
        }

        private Day(Map<String, Integer> what, int last, long night) {
            this.what = new HashMap<>(what);
            this.last = last;
            this.night = night;
        }

        void add(String k, int n) {
            what.merge(k, n, Integer::sum);
        }

        int got(String k) {
            return what.getOrDefault(k, 0);
        }

        /** Найчастіше серед ключів із цим початком. */
        String most(String prefix) {
            String best = null;
            for (Map.Entry<String, Integer> e : what.entrySet()) if (e.getKey().startsWith(prefix) && (best == null || e.getValue() > what.get(best))) best = e.getKey();
            return best == null ? null : best.substring(prefix.length());
        }
    }

    /** Звідки ліг спати й чим був: щоб і після перезапуску прокинутись у власному ліжку. */
    record Bed(String world, BlockPos pos, double x, double y, double z, float yaw, int mode) {
        private static final Codec<Bed> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("world").forGetter(Bed::world), BlockPos.CODEC.fieldOf("pos").forGetter(Bed::pos),
                Codec.DOUBLE.fieldOf("x").forGetter(Bed::x), Codec.DOUBLE.fieldOf("y").forGetter(Bed::y), Codec.DOUBLE.fieldOf("z").forGetter(Bed::z), Codec.FLOAT.fieldOf("yaw").forGetter(Bed::yaw),
                Codec.INT.fieldOf("mode").forGetter(Bed::mode)).apply(i, Bed::new));
    }

    /** Де все це: далеко за Лігвами, по смузі на кожен сон. */
    private static final int FAR_Z = -24000, STRIP = 1200, GAP = 400, FLOOR = 100;
    public static boolean off;

    private static AttachmentType<Day> day;
    private static AttachmentType<Bed> bed;
    private static final Map<UUID, Run> ON = new HashMap<>();
    /** Хто щойно прокинувся зі сну: для ночі він однаково що спить. */
    private static final Map<UUID, Integer> DOZING = new HashMap<>();

    private Dreams() {
    }

    static void init() {
        day = AttachmentRegistry.create(ShadowSelf.id("day"), b -> b.persistent(Day.CODEC).initializer(Day::new).copyOnDeath());
        bed = AttachmentRegistry.create(ShadowSelf.id("dreamer"), b -> b.persistent(Bed.CODEC).copyOnDeath());
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, killer, killed) -> {
            if (killer instanceof ServerPlayerEntity p && killed instanceof MobEntity m && fits(m.getType())) get(p).add("bit:" + Registries.ENTITY_TYPE.getId(killed.getType()), 1);
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
            if (!(player instanceof ServerPlayerEntity p) || player.isCreative()) return;
            boolean ore = state.isIn(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.ORES);
            if (ore) get(p).add("ore:" + Registries.BLOCK.getId(state.getBlock()), 1);
            if (ore || state.isIn(BlockTags.BASE_STONE_OVERWORLD) || state.isIn(BlockTags.BASE_STONE_NETHER)) get(p).add("mined", ore ? 6 : 1);
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!(e instanceof ServerPlayerEntity p) || inside(p.getX(), p.getZ())) return;
            if (source.isOf(DamageTypes.FALL)) get(p).add("fell", 4 + (int) taken);
            if (p.getHealth() < p.getMaxHealth() * 0.25f) get(p).add("near", 1);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            if (e instanceof ServerPlayerEntity p) get(p).add("near", 4);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            if (!inside(e.getX(), e.getZ()) || !Abyss.within(e) || source.isOf(DamageTypes.GENERIC_KILL)) return true;
            if (e instanceof ServerPlayerEntity) return false; // уві сні не болить
            if (e instanceof DreamOre) return true;
            if (source.getAttacker() instanceof ServerPlayerEntity p && ON.get(p.getUuid()) instanceof Giant g && g.he == e) g.hit(source.getPosition());
            return false;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity p && entity instanceof VillagerEntity) {
                if (ON.get(p.getUuid()) instanceof Crowd c) {
                    if (hand == net.minecraft.util.Hand.MAIN_HAND) c.point(entity);
                    return ActionResult.SUCCESS;
                }
                get(p).add("talk", 2);
            }
            return ActionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> inside(player.getX(), player.getZ()) && world.getRegistryKey() == Abyss.WORLD ? ActionResult.FAIL : ActionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity p && ON.get(p.getUuid()) instanceof Crowd c) c.point(entity);
            return ActionResult.PASS;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Run r = ON.remove(handler.player.getUuid());
            if (r != null) r.wipe();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            if (handler.player.hasAttached(bed) && !ON.containsKey(handler.player.getUuid())) home(handler.player);
        }));
    }

    static void clear() {
        ON.clear();
        DOZING.clear();
    }

    public static Day get(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(day);
    }

    public static boolean inside(double x, double z) {
        return x > AbyssLand.FAR && z < FAR_Z + 600;
    }

    /** Котрий це сон за місцем: клієнт бере звідси барву неба. */
    public static Dream at(double x, double z) {
        return !inside(x, z) ? null : Dream.values()[MathHelper.clamp((int) Math.round((FAR_Z - z) / STRIP), 0, Dream.values().length - 1)];
    }

    static boolean dozing(ServerPlayerEntity p) {
        return DOZING.containsKey(p.getUuid());
    }

    /** Падати вгору: тяжіння уві сні навиворіт. */
    static double lift(ServerPlayerEntity p) {
        return ON.get(p.getUuid()) instanceof Rings r && r.time > 30 && r.ends < 0 ? -0.0945 : 0;
    }

    /** Хто годиться у велетні: живий, ходить по землі й не бос. */
    private static boolean fits(EntityType<?> t) {
        String n = Registries.ENTITY_TYPE.getId(t).toString();
        return n.startsWith("minecraft:") && t.getHeight() < 3 && t.getWidth() < 2 && t != EntityType.SHULKER && t != EntityType.VEX && t != EntityType.PHANTOM && t != EntityType.BAT && t != EntityType.SLIME && t != EntityType.MAGMA_CUBE
                && t != EntityType.SQUID && t != EntityType.GLOW_SQUID && t != EntityType.COD && t != EntityType.SALMON && t != EntityType.TROPICAL_FISH && t != EntityType.PUFFERFISH && t != EntityType.TADPOLE && t != EntityType.GUARDIAN;
    }

    // ---- Щотіка ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Integer doze = DOZING.get(p.getUuid());
        if (doze != null) {
            if (doze == 1) night(p);
            if (doze <= -4) DOZING.remove(p.getUuid());
            else DOZING.put(p.getUuid(), doze - 1);
        }
        Run r = ON.get(p.getUuid());
        if (r != null) {
            r.run();
            return;
        }
        if (Abyss.within(p) && inside(p.getX(), p.getZ())) {
            home(p);
            return;
        }
        Day a = get(p);
        if (p.age % 20 == 0) {
            if (d.has(ShadowData.WINGS) && !p.isOnGround() || p.isFallFlying()) a.add("far", 2);
            else if (d.drift.horizontalLength() > 0.2) a.add("far", 1);
        }
        if (p.isSleeping() && p.getSleepTimer() == 62 && sleepy(p, a)) begin(p, choose(p, a));
    }

    private static boolean sleepy(ServerPlayerEntity p, Day a) {
        int often = Rules.get(p.getServer(), Rules.Rule.DREAMS);
        long night = (p.getServer().getOverworld().getTimeOfDay() + 2000) / 24000;
        if (off || often == 0 || a.night == night || p.getSleepingPosition().isEmpty() || Carry.of(p) != null || p.getServer().getWorld(Abyss.WORLD) == null) return false;
        return often >= 100 || night % 2 == 0;
    }

    /** Найгучніше за день; той самий сон двічі поспіль - лише коли іншого нема. */
    static Dream choose(ServerPlayerEntity p, Day a) {
        int[] loud = new int[Dream.values().length];
        String foe = a.most("bit:");
        loud[Dream.GIANT.ordinal()] = foe == null ? 0 : 8 + 3 * a.got("bit:" + foe);
        loud[Dream.ORES.ordinal()] = a.got("mined") / 3;
        loud[Dream.RINGS.ordinal()] = 6 + a.got("fell") * 2 + a.got("far") / 14;
        loud[Dream.CROWD.ordinal()] = a.got("talk") * 5;
        loud[Dream.CHASE.ordinal()] = a.got("near") * 9;
        int best = Dream.RINGS.ordinal();
        for (int i = 0; i < loud.length; i++) {
            if (i == a.last) loud[i] /= 4;
            if (loud[i] > loud[best]) best = i;
        }
        return Dream.values()[best];
    }

    /** Цієї ночі сну вже не буде. */
    static void skip(ServerPlayerEntity p) {
        get(p).night = (p.getServer().getOverworld().getTimeOfDay() + 2000) / 24000;
    }

    /** Для перевірки й для «ще раз»: заснути просто зараз. */
    public static void begin(ServerPlayerEntity p, Dream k) {
        ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
        if (w == null || ON.containsKey(p.getUuid())) return;
        Day a = get(p);
        BlockPos at = p.getSleepingPosition().orElse(p.getBlockPos());
        p.setAttached(bed, new Bed(p.getWorld().getRegistryKey().getValue().toString(), at, p.getX(), p.getY(), p.getZ(), p.getYaw(), p.interactionManager.getGameMode().getId()));
        if (p.isSleeping()) p.wakeUp(true, true);
        int slot = 0;
        for (boolean free = false; !free; ) {
            free = true;
            for (Run r : ON.values()) if (r.kind == k && r.slot == slot) {
                free = false;
                slot++;
                break;
            }
        }
        Run r = switch (k) {
            case GIANT -> new Giant(p, w, slot, a);
            case ORES -> new Ores(p, w, slot, a);
            case RINGS -> new Rings(p, w, slot);
            case CROWD -> new Crowd(p, w, slot);
            case CHASE -> new Chase(p, w, slot);
            case NIGHTMARE -> new Nightmare(p, w, slot, SLEEPER);
        };
        ON.put(p.getUuid(), r);
        if (k == Dream.NIGHTMARE) { // сон не свій: власна ніч ще попереду
            r.enter();
            return;
        }
        a.last = k.ordinal();
        a.night = (p.getServer().getOverworld().getTimeOfDay() + 2000) / 24000;
        r.enter();
        a.what.clear();
    }

    private static VillagerEntity SLEEPER;

    /** Зайти в чужий сон. */
    public static void visit(ServerPlayerEntity p, VillagerEntity v) {
        if (p.getServer().getWorld(Abyss.WORLD) == null || ON.containsKey(p.getUuid()) || Abyss.within(p)) return;
        SLEEPER = v;
        try {
            begin(p, Dream.NIGHTMARE);
        } finally {
            SLEEPER = null;
        }
    }

    /** Страхи, що зараз лізуть до ліжка: для перевірки. */
    public static List<Wonder> fears(ServerPlayerEntity p) {
        return ON.get(p.getUuid()) instanceof Nightmare n ? List.copyOf(n.fears) : List.of();
    }

    static boolean caught(ServerPlayerEntity p, DreamOre o) {
        return ON.get(p.getUuid()) instanceof Ores r && r.take(o);
    }

    /** Для перевірки. */
    public static String state(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? "awake" : r.kind + " t" + r.time + " got " + r.got + "/" + r.need + (r.ends >= 0 ? " ends " + r.won : "");
    }

    public static int got(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? -1 : r.got;
    }

    /** Те, до чого зараз треба: велетень, руда, кільце, несправжній селянин. */
    public static Vec3d next(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        return r == null ? null : r.goal();
    }

    public static void point(ServerPlayerEntity p, Entity e) {
        if (ON.get(p.getUuid()) instanceof Crowd c) c.point(e);
    }

    public static Entity wrong(ServerPlayerEntity p) {
        return ON.get(p.getUuid()) instanceof Crowd c ? c.odd : null;
    }

    public static MobEntity giant(ServerPlayerEntity p) {
        return ON.get(p.getUuid()) instanceof Giant g ? g.he : null;
    }

    // ---- Пробудження ----

    private static void home(ServerPlayerEntity p) {
        Bed b = p.getAttached(bed);
        p.removeAttached(bed);
        ServerWorld w = b == null ? null : p.getServer().getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(b.world)));
        if (w == null) {
            w = p.getServer().getOverworld();
            BlockPos s = w.getSpawnPos();
            p.teleport(w, s.getX() + 0.5, s.getY() + 0.5, s.getZ() + 0.5, 0, 0);
        } else {
            Vec3d at = w.getBlockState(b.pos).getBlock() instanceof net.minecraft.block.BedBlock
                    ? net.minecraft.block.BedBlock.findWakeUpPosition(EntityType.PLAYER, w, b.pos, w.getBlockState(b.pos).get(net.minecraft.block.BedBlock.FACING), b.yaw).orElse(new Vec3d(b.x, b.y + 0.2, b.z)) : new Vec3d(b.x, b.y + 0.2, b.z);
            p.teleport(w, at.x, at.y, at.z, b.yaw, 0);
            p.changeGameMode(GameMode.byId(b.mode));
        }
        p.fallDistance = 0;
        p.setVelocity(Vec3d.ZERO);
        p.velocityModified = true;
    }

    /** Ніч минає, якщо виспалася потрібна частка гравців: ті, хто спить, і ті, хто вже бачив сон. */
    private static void night(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        if (!w.getDimension().natural() || w.isDay() && !w.isThundering()) return;
        int all = 0, asleep = 0;
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (o.isSpectator()) continue;
            all++;
            if (o.isSleeping() || dozing(o)) asleep++;
        }
        for (Run r : ON.values()) { // кому ще сниться, той теж спить
            all++;
            asleep++;
        }
        if (asleep < Math.max(1, MathHelper.ceil(all * w.getGameRules().getInt(GameRules.PLAYERS_SLEEPING_PERCENTAGE) / 100f))) return;
        if (w.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)) {
            long t = w.getTimeOfDay() + 24000;
            w.setTimeOfDay(t - t % 24000);
        }
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (dozing(o)) o.resetStat(net.minecraft.stat.Stats.CUSTOM.getOrCreateStat(net.minecraft.stat.Stats.TIME_SINCE_REST)); // виспався: фантомам нема чого прилітати
            if (o.isSleeping()) o.wakeUp(false, true);
        }
        if (w.getGameRules().getBoolean(GameRules.DO_WEATHER_CYCLE) && w.isRaining()) w.setWeather(0, 0, false, false);
    }

    // ---- Один сон ----

    private abstract static class Run {
        final ServerPlayerEntity p;
        final ServerWorld w;
        final Dream kind;
        final int slot;
        final BlockPos o;
        final Random random;
        final List<Entity> mine = new ArrayList<>();
        private final List<BlockPos> built = new ArrayList<>();
        int time, got, need = 1, lost;
        /** Скільки тіків триває прощання; -1 - ще сниться. */
        int ends = -1;
        boolean won;
        private int ducked;
        Vec3d start;

        Run(ServerPlayerEntity p, ServerWorld w, Dream kind, int slot) {
            this.p = p;
            this.w = w;
            this.kind = kind;
            this.slot = slot;
            random = w.random;
            o = new BlockPos(AbyssLand.FAR + 400 + GAP * slot, FLOOR, FAR_Z - STRIP * kind.ordinal());
        }

        final void enter() {
            ShadowData d = ShadowData.get(p);
            for (int f : new int[]{ShadowData.FORM, ShadowData.WINGS, ShadowData.MEDITATE}) d.set(f, false);
            if (d.steed != null) d.steed.melt();
            if (p.hasVehicle()) p.stopRiding();
            start = Vec3d.ofBottomCenter(o.up());
            build();
            ServerPlayNetworking.send(p, new Net.Dive(10));
            p.teleport(w, start.x, start.y + 0.1, start.z, 0, 0);
            p.changeGameMode(GameMode.ADVENTURE);
            p.setVelocity(Vec3d.ZERO);
            p.velocityModified = true;
            p.fallDistance = 0;
            ready();
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(14, 52, 18));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.translatable("dream.shadowself." + kind.id() + ".goal").withColor(0xE8D9F6)));
            p.networkHandler.sendPacket(new TitleS2CPacket(name().withColor(0xFFE3F2)));
            send();
        }

        final net.minecraft.text.MutableText name() {
            return Text.translatable("dream.shadowself." + kind.id());
        }

        /** Для літопису: про що був сон. */
        net.minecraft.text.MutableText tale() {
            return Text.translatable("dream.shadowself." + kind.id() + ".tale");
        }

        abstract void build();

        void ready() {
        }

        /** Уже вдома. */
        void after(boolean won) {
        }

        abstract void play();

        abstract Vec3d goal();

        abstract Object[] gift();

        final void run() {
            if (p.getWorld() != w || !p.isAlive()) {
                ON.remove(p.getUuid());
                wipe();
                return;
            }
            time++;
            p.fallDistance = 0;
            p.setFireTicks(0);
            if (time == 96) Lore.say(p, Lore.Line.DREAM); // коли назва сну вже зійшла
            ShadowData d = ShadowData.get(p);
            for (int f : new int[]{ShadowData.FORM, ShadowData.WINGS}) d.set(f, false);
            Abyss.Data a = Abyss.get(p);
            a.safe = start;
            a.sunk = 0;
            if (ends >= 0) {
                if (ends++ == 34) leave();
                return;
            }
            ducked = p.isSneaking() ? ducked + 1 : 0;
            if (ducked == 12) p.sendMessage(Text.translatable("msg.shadowself.dream_out").withColor(0xCDBBE8), true);
            if (ducked > 40) {
                end(false);
                return;
            }
            if (p.getY() < o.getY() - 9 && kind != Dream.RINGS) fell();
            play();
            if (ends < 0 && time - lost >= kind.lasts) end(got >= need);
            if (time % 10 == 0) send();
        }

        /** Зірвався з ковдри: ліжко ловить. */
        void fell() {
            p.teleport(w, start.x, start.y + 3, start.z, p.getYaw(), p.getPitch());
            p.setVelocity(Vec3d.ZERO);
            p.velocityModified = true;
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 1.1f);
        }

        final void send() {
            Vec3d g = goal();
            ServerPlayNetworking.send(p, new Net.Quest(ends >= 0 ? 0 : kind.quest, Math.max(0, kind.lasts - time + lost), kind.lasts, got, need, 0, g == null ? 0 : g.x, g == null ? 0 : g.y, g == null ? 0 : g.z));
        }

        final void end(boolean good) {
            if (ends >= 0) return;
            ends = 0;
            won = good;
            send();
            ServerPlayNetworking.send(p, new Net.Dive(30));
            w.playSound(null, p.getX(), p.getY(), p.getZ(), good ? ModSounds.COMBO : ModSounds.FLOW_IN, SoundCategory.PLAYERS, 0.9f, good ? 1 : 0.6f);
        }

        /** Очі розплющено. */
        private void leave() {
            ON.remove(p.getUuid());
            home(p);
            wipe();
            if (kind != Dream.NIGHTMARE) DOZING.put(p.getUuid(), 6);
            ServerPlayNetworking.send(p, Net.Quest.NONE);
            Lore.open(p, kind == Dream.NIGHTMARE ? Lore.Page.NIGHTMARE : Lore.Page.DREAM);
            if (kind != Dream.NIGHTMARE) Saga.write(p, Saga.Deed.DREAM, tale(), null);
            if (won) {
                Object[] g = gift();
                for (int i = 0; i < g.length; i += 2) {
                    ItemStack s = new ItemStack((Item) g[i], (int) g[i + 1]);
                    if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
                }
                ShadowLogic.task(p, kind == Dream.NIGHTMARE ? "nightmare" : "dream", 0.12f);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 200, 0));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.LUCK, 20 * 300, 0));
                Path.done(p, kind == Dream.NIGHTMARE ? Path.NIGHTMARE : Path.DREAM);
            }
            after(won);
            Lore.say(p, kind == Dream.NIGHTMARE ? won ? Lore.Line.SOOTHED : Lore.Line.NIGHTMARE : won ? Lore.Line.DREAMT : Lore.Line.NIGHTMARE);
        }

        final void wipe() {
            for (Entity e : mine) if (!e.isRemoved()) e.discard();
            for (BlockPos b : built) if (!w.getBlockState(b).isAir()) w.setBlockState(b, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            built.clear();
        }

        final void set(BlockPos at, BlockState s) {
            w.setBlockState(at, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            built.add(at.toImmutable());
        }

        final void set(int x, int y, int z, Block b) {
            set(o.add(x, y, z), b.getDefaultState());
        }

        private static final Block[] WOOL = {Blocks.PINK_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.WHITE_WOOL, Blocks.YELLOW_WOOL, Blocks.ORANGE_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.PINK_WOOL};

        /** Клаптикова ковдра: латки по пʼять, білий шов між ними. */
        final Block quilt(int x, int z) {
            int a = Math.floorDiv(x + 2, 5), b = Math.floorDiv(z + 2, 5);
            if (Math.floorMod(x + 2, 5) == 0 && Math.floorMod(z, 2) == 0 || Math.floorMod(z + 2, 5) == 0 && Math.floorMod(x, 2) == 0) return Blocks.WHITE_WOOL;
            return WOOL[(int) (AbyssLand.rnd(a, 900 + kind.ordinal(), b) * WOOL.length) % WOOL.length];
        }

        /** Кругла ковдра з бортиком із подушок. */
        final void blanket(int r) {
            for (int x = -r - 1; x <= r + 1; x++) for (int z = -r - 1; z <= r + 1; z++) {
                double d = Math.hypot(x, z);
                if (d > r + 0.6) continue;
                set(x, 0, z, quilt(x, z));
                if (d > r - 1.4) {
                    int high = 2 + (int) (1.4 + 1.4 * Math.sin(Math.atan2(z, x) * 9));
                    for (int y = 1; y <= high; y++) set(x, y, z, Blocks.WHITE_WOOL);
                }
            }
        }

        final <T extends Entity> T spawn(T e) {
            w.spawnEntity(e);
            mine.add(e);
            return e;
        }
    }

    /** Кого бив найбільше, той і наснився завбільшки з дім. Кожен удар по пʼятах, і він меншає, аж доки не поміститься в долоню. */
    private static final class Giant extends Run {
        private static final float[] STAGES = {1, 0.68f, 0.44f, 0.27f, 0.12f};
        private final EntityType<?> who;
        MobEntity he;
        private float scale, wants;
        private int stage, hits, rest = 60, stomp = -1, safe;
        private Vec3d mark, at;
        private float yaw;

        Giant(ServerPlayerEntity p, ServerWorld w, int slot, Day a) {
            super(p, w, Dream.GIANT, slot);
            String id = a.most("bit:");
            EntityType<?> t = id == null ? EntityType.CHICKEN : Registries.ENTITY_TYPE.get(Identifier.of(id));
            who = w.getDifficulty() == Difficulty.PEACEFUL && !t.getSpawnGroup().isPeaceful() || !fits(t) ? EntityType.CHICKEN : t;
            need = STAGES.length;
        }

        @Override
        net.minecraft.text.MutableText tale() {
            return Text.translatable("dream.shadowself.giant.tale", who.getName());
        }

        @Override
        void build() {
            blanket(26);
            for (int i = 0; i < 6; i++) { // іграшкові хатки
                int x = (int) Math.round(Math.cos(i * Math.PI / 3) * 15), z = (int) Math.round(Math.sin(i * Math.PI / 3) * 15);
                Block wall = new Block[]{Blocks.WHITE_TERRACOTTA, Blocks.BIRCH_PLANKS, Blocks.PINK_TERRACOTTA}[i % 3], roof = new Block[]{Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.GREEN_WOOL}[i % 3];
                for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                    for (int y = 1; y <= 2; y++) if (a != 0 || b != 0) set(x + a, y, z + b, y == 2 && a == 0 ? Blocks.GLOWSTONE : wall);
                    set(x + a, 3, z + b, roof);
                }
                set(x, 4, z, roof);
            }
        }

        @Override
        void ready() {
            he = (MobEntity) who.create(w);
            if (he == null) he = EntityType.CHICKEN.create(w);
            wants = scale = MathHelper.clamp(9.5f / who.getHeight(), 3, 16);
            at = Vec3d.ofBottomCenter(o.add(0, 1, 17));
            yaw = 180;
            he.setAiDisabled(true);
            he.setPersistent();
            he.setNoGravity(true);
            he.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 20 * 200, 0, false, false));
            size();
            he.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
            he.setCustomName(null);
            spawn(he);
            p.teleport(w, o.getX() + 0.5, o.getY() + 1, o.getZ() - 16.5, 0, -14);
            start = p.getPos();
        }

        private void size() {
            EntityAttributeInstance s = he.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
            if (s != null) s.setBaseValue(scale);
            he.calculateDimensions();
        }

        private boolean boom() {
            return who == EntityType.CREEPER;
        }

        private double reach() {
            return he.getWidth() / 2 + 2.2 + scale * 0.25;
        }

        @Override
        void play() {
            if (he.isRemoved()) {
                end(true);
                return;
            }
            he.extinguish();
            if (Math.abs(scale - wants) > 0.01f) {
                scale = MathHelper.lerp(0.18f, scale, wants);
                size();
            }
            if (safe > 0) safe--;
            Vec3d to = p.getPos().subtract(at).multiply(1, 0, 1);
            double far = to.length();
            boolean tiny = stage == STAGES.length - 1;
            if (tiny) { // тепер тікає він
                if (far < 1.2 + he.getWidth()) {
                    got = need;
                    w.spawnParticles(ModParticles.SPARK, he.getX(), he.getY() + 0.3, he.getZ(), 40, 0.4, 0.3, 0.4, 0.1);
                    w.playSound(null, he.getBlockPos(), ModSounds.POP, SoundCategory.NEUTRAL, 1.4f, 1.4f);
                    he.playAmbientSound();
                    he.discard();
                    end(true);
                    return;
                }
                Vec3d run = to.multiply(-1 / Math.max(0.1, far)).rotateY(MathHelper.sin(time * 0.11f) * 1.1f), next = at.add(run.multiply(far < 7 ? 0.245 : 0.06));
                Vec3d mid = Vec3d.ofBottomCenter(o.up());
                if (next.subtract(mid).multiply(1, 0, 1).length() > 21) next = at.add(mid.subtract(at).multiply(1, 0, 1).normalize().rotateY(0.9f).multiply(0.26));
                step(next);
                return;
            }
            if (stomp >= 0) {
                stomp++;
                int wait = boom() ? 30 : 17;
                if (stomp == wait) land();
                if (stomp > wait + 12) stomp = -1;
                return;
            }
            if (rest > 0) rest--;
            if (far > reach() * 0.75) step(at.add(to.normalize().multiply(0.075 + 0.045 * stage)));
            if (rest == 0 && far < reach() + 1.5) {
                stomp = 0;
                rest = 46 - stage * 5;
                mark = at.add(to.normalize().multiply(Math.min(far, reach() * 0.7)));
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, mark, (float) (boom() ? 5.5 : 2.4 + scale * 0.22), 1, boom() ? 30 : 17));
                w.playSound(null, BlockPos.ofFloored(at), boom() ? SoundEvents.ENTITY_CREEPER_PRIMED : SoundEvents.ENTITY_RAVAGER_STEP, SoundCategory.HOSTILE, 2, 0.5f);
                if (!boom()) he.playAmbientSound();
            }
        }

        private void step(Vec3d next) {
            Vec3d way = next.subtract(at);
            at = next;
            yaw += MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - yaw) * 0.12f;
            he.setPosition(at.x, at.y, at.z);
            he.setYaw(yaw);
            he.bodyYaw = he.headYaw = yaw;
            he.setHeadYaw(yaw);
            int beat = stage > 2 ? 0 : 16 - stage * 3;
            if (beat > 0 && time % beat == 0) w.playSound(null, BlockPos.ofFloored(at), SoundEvents.ENTITY_IRON_GOLEM_STEP, SoundCategory.HOSTILE, 1.6f, 0.5f + 0.12f * stage);
        }

        private void land() {
            double wide = boom() ? 5.5 : 2.4 + scale * 0.22;
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, mark.add(0, 0.1, 0), (float) wide + 1.5f, 1, 12));
            w.playSound(null, BlockPos.ofFloored(mark), boom() ? SoundEvents.ENTITY_GENERIC_EXPLODE.value() : ModSounds.SLAM, SoundCategory.HOSTILE, 2, boom() ? 0.8f : 0.9f + 0.12f * stage);
            w.spawnParticles(net.minecraft.particle.ParticleTypes.CLOUD, mark.x, mark.y + 0.3, mark.z, 40, wide * 0.4, 0.2, wide * 0.4, 0.08);
            for (BlockPos b : BlockPos.iterate(BlockPos.ofFloored(mark).add(-6, 0, -6), BlockPos.ofFloored(mark).add(6, 4, 6))) // іграшкові хатки розсипаються
                if (b.getY() > o.getY() && b.getSquaredDistance(mark) < wide * wide && !w.getBlockState(b).isAir() && Math.hypot(b.getX() - o.getX(), b.getZ() - o.getZ()) < 23) {
                    w.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, w.getBlockState(b)), b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.1);
                    w.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
                }
            Vec3d off = p.getPos().subtract(mark).multiply(1, 0, 1);
            if (off.length() > wide || p.getY() > mark.y + 3 || !p.isOnGround() && p.getY() > mark.y + 0.9) return;
            Vec3d kick = (off.length() < 0.1 ? Vec3d.fromPolar(0, yaw) : off.normalize()).multiply(1.15);
            p.setVelocity(kick.x, 0.75, kick.z);
            p.velocityModified = true;
            lost -= 80; // чотири секунди сну
            p.sendMessage(Text.translatable("msg.shadowself.dream_hit").withColor(0xFF9FB8), true);
        }

        void hit(Vec3d from) {
            if (safe > 0 || stage >= STAGES.length - 1) return;
            safe = 7;
            he.hurtTime = he.maxHurtTime = 10;
            w.sendEntityStatus(he, net.minecraft.entity.EntityStatuses.ADD_VILLAGER_HAPPY_PARTICLES);
            w.playSound(null, he.getBlockPos(), SoundEvents.BLOCK_WOOL_HIT, SoundCategory.HOSTILE, 1.4f, 0.6f + stage * 0.2f);
            w.spawnParticles(net.minecraft.particle.ParticleTypes.CLOUD, (p.getX() + at.x) / 2, p.getY() + 1.2, (p.getZ() + at.z) / 2, 10, 0.3, 0.3, 0.3, 0.05);
            if (++hits < 3) return;
            hits = 0;
            stage++;
            got = stage;
            stomp = -1;
            rest = 40;
            wants = MathHelper.clamp(9.5f / who.getHeight(), 3, 16) * STAGES[stage];
            w.playSound(null, he.getBlockPos(), SoundEvents.ENTITY_PUFFER_FISH_BLOW_OUT, SoundCategory.HOSTILE, 2, 0.6f + 0.2f * stage);
            he.playAmbientSound();
            send();
        }

        @Override
        Vec3d goal() {
            return at;
        }

        @Override
        Object[] gift() {
            Map<EntityType<?>, Item> loot = Map.of(EntityType.CREEPER, Items.GUNPOWDER, EntityType.SKELETON, Items.BONE, EntityType.SPIDER, Items.STRING, EntityType.ZOMBIE, Items.IRON_INGOT, EntityType.ENDERMAN, Items.ENDER_PEARL, EntityType.CHICKEN, Items.FEATHER, EntityType.COW, Items.LEATHER, EntityType.SHEEP, Items.WHITE_WOOL, EntityType.PIG, Items.COOKED_PORKCHOP);
            return new Object[]{loot.getOrDefault(who, ModItems.ESSENCE), 6, ModItems.ESSENCE, 3};
        }
    }

    /** Руда на ніжках. */
    private static final class Ores extends Run {
        private final List<Block> kinds = new ArrayList<>();
        private Block last = Blocks.IRON_ORE;

        Ores(ServerPlayerEntity p, ServerWorld w, int slot, Day a) {
            super(p, w, Dream.ORES, slot);
            for (String k : a.what.keySet()) if (k.startsWith("ore:")) kinds.add(Registries.BLOCK.get(Identifier.of(k.substring(4))));
            if (kinds.isEmpty()) kinds.addAll(List.of(Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.DIAMOND_ORE));
            need = 8;
        }

        @Override
        void build() {
            blanket(20);
            for (int i = 0; i < 16; i++) { // подушки-валуни
                double a = random.nextFloat() * Math.PI * 2, r = 6 + random.nextFloat() * 11;
                int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r), big = random.nextInt(2);
                Block b = random.nextBoolean() ? Blocks.GRAY_WOOL : Blocks.LIGHT_GRAY_WOOL;
                for (int dx = 0; dx <= 1 + big; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = 1; y <= 1 + big; y++) if (y == 1 || dx < 2) set(x + dx, y, z + dz, b);
            }
        }

        @Override
        void ready() {
            for (int i = 0; i < need + 3; i++) hatch(i);
        }

        private void hatch(int i) {
            DreamOre e = new DreamOre(ModEntities.ORE, w);
            e.block(kinds.get(i % kinds.size()));
            for (int k = 0; k < 20; k++) {
                double a = random.nextFloat() * Math.PI * 2, r = 7 + random.nextFloat() * 9;
                e.refreshPositionAndAngles(o.getX() + 0.5 + Math.cos(a) * r, o.getY() + 1.05, o.getZ() + 0.5 + Math.sin(a) * r, random.nextFloat() * 360, 0);
                if (w.isSpaceEmpty(e)) break;
            }
            spawn(e);
        }

        boolean take(DreamOre e) {
            if (e.isRemoved() || ends >= 0) return false;
            last = e.block().getBlock();
            got++;
            w.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, e.block()), e.getX(), e.getY() + 0.4, e.getZ(), 24, 0.3, 0.3, 0.3, 0.1);
            w.playSound(null, e.getBlockPos(), ModSounds.POP, SoundCategory.NEUTRAL, 1.2f, 0.8f + 0.09f * got);
            w.playSound(null, e.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.NEUTRAL, 1.2f, 0.7f + 0.1f * got);
            e.discard();
            send();
            if (got >= need) end(true);
            return true;
        }

        @Override
        void play() {
            for (Entity e : List.copyOf(mine)) if (e instanceof DreamOre d && !d.isRemoved()) {
                if (d.squaredDistanceTo(p) < 1.25 * 1.25) take(d);
                else if (d.getY() < o.getY() - 3) d.refreshPositionAndAngles(start.x + 6, start.y, start.z, 0, 0);
                else if (time % 23 == d.getId() % 23 && d.squaredDistanceTo(p) < 36) w.playSound(null, d.getBlockPos(), SoundEvents.BLOCK_STONE_HIT, SoundCategory.NEUTRAL, 0.7f, 1.7f);
            }
        }

        @Override
        Vec3d goal() {
            Entity best = null;
            for (Entity e : mine) if (e instanceof DreamOre && !e.isRemoved() && (best == null || e.squaredDistanceTo(p) < best.squaredDistanceTo(p))) best = e;
            return best == null ? null : best.getPos();
        }

        @Override
        Object[] gift() {
            List<ItemStack> all = Block.getDroppedStacks(last.getDefaultState(), w, o, null, p, new ItemStack(Items.NETHERITE_PICKAXE));
            return new Object[]{all.isEmpty() ? Items.COAL : all.get(0).getItem(), 2, ModItems.ESSENCE, 3}; // одна таки лишилася в руці
        }
    }

    /** Падаєш угору крізь кільця з ковдри. */
    private static final class Rings extends Run {
        private static final int COUNT = 14, STEP = 11;
        private final Vec3d[] at = new Vec3d[COUNT];
        private int next;
        private double was;

        Rings(ServerPlayerEntity p, ServerWorld w, int slot) {
            super(p, w, Dream.RINGS, slot);
            need = 9;
        }

        @Override
        void build() {
            BlockPos low = o.down(40);
            start = Vec3d.ofBottomCenter(low.up());
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.hypot(x, z) < 4.6) set(low.add(x, 0, z), quilt(x, z).getDefaultState());
            double x = 0, z = 0;
            for (int i = 0; i < COUNT; i++) {
                double a = random.nextFloat() * Math.PI * 2, r = i == 0 ? 1 : 3 + random.nextFloat() * 1.6;
                x = MathHelper.clamp(x + Math.cos(a) * r, -9, 9);
                z = MathHelper.clamp(z + Math.sin(a) * r, -9, 9);
                BlockPos c = low.add((int) Math.round(x), 14 + i * STEP, (int) Math.round(z));
                at[i] = Vec3d.ofCenter(c);
                Block b = new Block[]{Blocks.PINK_WOOL, Blocks.YELLOW_WOOL, Blocks.LIGHT_BLUE_WOOL}[i % 3];
                for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > 3.4 && d < 4.4) set(c.add(dx, 0, dz), ((dx + dz) % 4 == 0 ? Blocks.SEA_LANTERN : b).getDefaultState());
                }
            }
        }

        @Override
        void ready() {
            p.teleport(w, start.x, start.y, start.z, 0, -70);
            was = p.getY();
        }

        @Override
        void play() {
            if (time == 31) {
                p.setVelocity(0, 0.35, 0);
                p.velocityModified = true;
                ShadowLogic.sound(p, ModSounds.WHOOSH, 0.7f);
            }
            double y = p.getY() + 0.9;
            while (next < COUNT && y >= at[next].y) {
                double off = p.getPos().subtract(at[next]).horizontalLength();
                if (off < 3.9) {
                    got++;
                    w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.CHIME, SoundCategory.PLAYERS, 0.9f, (float) Math.pow(2, new int[]{0, 2, 4, 7, 9}[(got - 1) % 5] / 12.0 + (got - 1) / 5));
                    w.spawnParticles(ModParticles.PETAL, at[next].x, at[next].y, at[next].z, 30, 1.6, 0.2, 1.6, 0.1);
                } else ShadowLogic.sound(p, ModSounds.WHOOSH, 0.8f);
                next++;
                send();
            }
            if (time > 80 && time % 10 == 0 && p.isOnGround() || p.getY() < start.y - 6) { // вдарився й повис - підкинути ще
                p.setVelocity(0, 0.4, 0);
                p.velocityModified = true;
            }
            was = p.getY();
            if (next >= COUNT) end(got >= need);
        }

        @Override
        Vec3d goal() {
            return next < COUNT ? at[next] : null;
        }

        @Override
        Object[] gift() {
            return new Object[]{Items.FEATHER, 4, Items.PHANTOM_MEMBRANE, 2, ModItems.ESSENCE, 3};
        }
    }

    /** Девʼять однакових селян, за кожним ліхтар, тож тіні лягають до середини. І в одного вона не та. */
    private static final class Crowd extends Run {
        private static final int FOLK = 9;
        private static final OddShadow.Kind[] WRONG = {OddShadow.Kind.HORNED, OddShadow.Kind.BIRD, OddShadow.Kind.CAT};
        private final List<OddShadow> casts = new ArrayList<>();
        Entity odd;
        private int wait;

        Crowd(ServerPlayerEntity p, ServerWorld w, int slot) {
            super(p, w, Dream.CROWD, slot);
            need = 3;
        }

        @Override
        void build() {
            for (int x = -15; x <= 15; x++) for (int z = -15; z <= 15; z++) if (Math.hypot(x, z) < 15.4) set(x, 0, z, Math.hypot(x, z) > 14 ? Blocks.WHITE_WOOL : (x + z) % 2 == 0 ? Blocks.LIGHT_GRAY_WOOL : Blocks.WHITE_WOOL);
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20;
                set((int) Math.round(Math.cos(a) * 14.6), 1, (int) Math.round(Math.sin(a) * 14.6), Blocks.WHITE_WOOL);
            }
            for (int i = 0; i < FOLK; i++) {
                double a = i * Math.PI * 2 / FOLK;
                int x = (int) Math.round(Math.cos(a) * 11.4), z = (int) Math.round(Math.sin(a) * 11.4);
                set(x, 1, z, Blocks.DARK_OAK_FENCE);
                set(x, 2, z, Blocks.DARK_OAK_FENCE);
                set(x, 3, z, Blocks.SHROOMLIGHT);
            }
        }

        @Override
        void ready() {
            p.teleport(w, start.x, start.y, start.z, 0, 16);
            start = p.getPos();
            deal();
        }

        private void deal() {
            for (Entity e : mine) e.discard();
            mine.clear();
            casts.clear();
            int bad = random.nextInt(FOLK);
            for (int i = 0; i < FOLK; i++) {
                double a = i * Math.PI * 2 / FOLK;
                VillagerEntity v = EntityType.VILLAGER.create(w);
                if (v == null) continue;
                float yaw = (float) Math.toDegrees(Math.atan2(-Math.cos(a), Math.sin(a)));
                v.refreshPositionAndAngles(start0().x + Math.cos(a) * 7.2, start0().y, start0().z + Math.sin(a) * 7.2, yaw + 180, 0);
                v.bodyYaw = v.headYaw = yaw + 180;
                v.setAiDisabled(true);
                v.setPersistent();
                v.setInvulnerable(true);
                spawn(v);
                OddShadow s = OddShadow.cast(w, i == bad ? WRONG[Math.min(got, WRONG.length - 1)] : OddShadow.Kind.VILLAGER, null, v.getPos(), OddShadow.LAMP);
                s.setYaw(yaw + 180); // до середини
                mine.add(s);
                casts.add(s);
                if (i == bad) odd = v;
            }
            w.playSound(null, o, ModSounds.WHISPER, SoundCategory.NEUTRAL, 1.4f, 0.8f);
        }

        private Vec3d start0() {
            return Vec3d.ofBottomCenter(o.up());
        }

        void point(Entity e) {
            if (wait > 0 || ends >= 0 || !(e instanceof VillagerEntity v)) return;
            wait = 24;
            if (e != odd) {
                lost -= 120;
                v.setHeadRollingTimeLeft(40);
                w.playSound(null, v.getBlockPos(), SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 1.2f, 1);
                p.sendMessage(Text.translatable("msg.shadowself.dream_wrong").withColor(0xFF9FB8), true);
                return;
            }
            got++;
            send();
            w.spawnParticles(ModParticles.WISP, v.getX(), v.getY() + 1, v.getZ(), 40, 0.4, 0.8, 0.4, 0.04);
            w.playSound(null, v.getBlockPos(), got == 3 ? ModSounds.MEOW : got == 2 ? ModSounds.CRANE : ModSounds.DEER, SoundCategory.NEUTRAL, 1.4f, 1);
            w.playSound(null, v.getBlockPos(), ModSounds.POP, SoundCategory.NEUTRAL, 1.4f, 1);
            v.discard();
            if (got >= need) end(true);
        }

        @Override
        void play() {
            if (wait > 0 && --wait == 0 && odd != null && odd.isRemoved()) deal();
            for (Entity e : mine) if (e instanceof VillagerEntity v && !v.isRemoved()) { // усі стежать очима
                Vec3d to = p.getEyePos().subtract(v.getEyePos());
                v.setHeadYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            }
            if (time % 110 == 50 && !mine.isEmpty()) w.playSound(null, mine.get(random.nextInt(mine.size())).getBlockPos(), SoundEvents.ENTITY_VILLAGER_AMBIENT, SoundCategory.NEUTRAL, 1, 0.8f);
        }

        @Override
        Vec3d goal() {
            return null; // підказки тут не буде
        }

        @Override
        Object[] gift() {
            return new Object[]{Items.EMERALD, 4, ModItems.ESSENCE, 3};
        }
    }

    /** Темрява позаду зʼїдає ковдру, а ліжко попереду. */
    private static final class Chase extends Run {
        private static final int LONG = 96;
        private double dark = -14;
        private int eaten = -9;
        private Vec3d safe;
        private final int[] shift = new int[LONG + 8];
        private final boolean[] hole = new boolean[LONG + 8];

        Chase(ServerPlayerEntity p, ServerWorld w, int slot) {
            super(p, w, Dream.CHASE, slot);
        }

        @Override
        void build() {
            int side = 0;
            for (int z = -8; z < LONG + 6; z++) {
                int i = Math.max(0, z);
                boolean plain = z < 5 || z >= LONG - 3;
                if (!plain && z % 9 == 0) side = MathHelper.clamp(side + random.nextInt(5) - 2, -6, 6);
                shift[Math.min(shift.length - 1, i)] = side;
                boolean gap = !plain && (z % 13 == 6 || z % 13 == 7 || z > 45 && z % 17 == 11);
                if (z >= 0 && z < hole.length) hole[z] = gap;
                if (gap) continue;
                int wide = plain ? 3 : 2;
                for (int x = -wide; x <= wide; x++) {
                    set(side + x, 0, z, quilt(side + x, z));
                    if (!plain && z % 11 == 3 && x == (z / 11 % 2 == 0 ? -1 : 1)) for (int y = 1; y <= 2; y++) set(side + x, y, z, Blocks.PURPLE_WOOL); // подушка на дорозі
                }
            }
            for (int x = -1; x <= 1; x++) set(side + x, 1, LONG + 4, Blocks.WHITE_WOOL);
            BlockState foot = Blocks.WHITE_BED.getDefaultState().with(net.minecraft.block.BedBlock.FACING, net.minecraft.util.math.Direction.SOUTH);
            set(o.add(side, 1, LONG + 1), foot);
            set(o.add(side, 1, LONG + 2), foot.with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD));
            set(side + 1, 1, LONG + 2, Blocks.SEA_LANTERN);
            safe = start;
        }

        @Override
        void ready() {
            safe = start;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 70, 0, false, false, false));
            w.playSound(null, p.getX(), p.getY(), p.getZ() - 12, ModSounds.HOWL, SoundCategory.HOSTILE, 1.6f, 0.6f);
        }

        @Override
        void fell() {
            p.teleport(w, safe.x, safe.y + 0.4, safe.z, 0, 0);
            p.setVelocity(Vec3d.ZERO);
            p.velocityModified = true;
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 1.1f);
        }

        @Override
        void play() {
            double z = p.getZ() - o.getZ();
            if (time > 50) dark += Math.min(0.235, 0.13 + time * 0.00012) + (z - dark > 24 ? 0.14 : 0); // далеко не відстане
            got = 0;
            if (p.isOnGround() && z > dark + 5) safe = Vec3d.ofBottomCenter(p.getBlockPos());
            else if (safe.z - o.getZ() < dark + 4) { // запасне місце теж тане: пересунути вперед
                int to = MathHelper.clamp((int) dark + 6, 0, LONG);
                while (to < LONG && hole[to]) to++;
                safe = Vec3d.ofBottomCenter(o.add(shift[to], 1, to));
            }
            while (eaten < dark) {
                eaten++;
                if (eaten > LONG + 5) break;
                int side = shift[MathHelper.clamp(eaten, 0, shift.length - 1)];
                for (int x = -4; x <= 4; x++) for (int y = 0; y <= 2; y++) {
                    BlockPos b = o.add(side + x, y, eaten);
                    if (!w.getBlockState(b).isAir()) w.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
                }
            }
            if (time % 2 == 0) {
                double mid = o.getX() + 0.5 + shift[MathHelper.clamp((int) dark, 0, shift.length - 1)], at = o.getZ() + dark;
                w.spawnParticles(p, ModParticles.WISP, true, mid, o.getY() + 2.5, at, 26, 3.4, 2.4, 0.5, 0.02);
                w.spawnParticles(p, net.minecraft.particle.ParticleTypes.LARGE_SMOKE, true, mid, o.getY() + 2, at - 1, 14, 3.4, 2.4, 0.6, 0.01);
            }
            if (time % Math.max(9, (int) (z - dark) * 2) == 0) ShadowLogic.sound(p, ModSounds.HEARTBEAT, 1.1f);
            if (time % 90 == 60) w.playSound(null, p.getX(), p.getY(), o.getZ() + dark, ModSounds.HOUND, SoundCategory.HOSTILE, 1.4f, 0.6f);
            if (z > LONG - 0.5) {
                got = 1;
                end(true);
            } else if (z < dark + 0.6 && time > 60) end(false);
        }

        @Override
        Vec3d goal() {
            return Vec3d.ofBottomCenter(o.add(shift[LONG], 1, LONG + 1));
        }

        @Override
        Object[] gift() {
            return new Object[]{Items.GOLDEN_APPLE, 1, ModItems.ESSENCE, 3};
        }
    }

    /**
     * Чужий страх. Посеред темряви стоїть ліжко, у ньому спить селянин, а з усіх боків до нього повзуть його страхи.
     * Під поглядом страх завмирає й тане, тож треба встигати дивитися на всіх.
     */
    private static final class Nightmare extends Run {
        private static final int WIDE = 15;
        private final VillagerEntity whose;
        private final List<Wonder> fears = new ArrayList<>();
        private VillagerEntity he;
        private int next = 50, came, touched;

        Nightmare(ServerPlayerEntity p, ServerWorld w, int slot, VillagerEntity whose) {
            super(p, w, Dream.NIGHTMARE, slot);
            this.whose = whose;
            need = 14;
        }

        @Override
        net.minecraft.text.MutableText tale() {
            return Text.translatable("dream.shadowself.nightmare.tale");
        }

        @Override
        void build() {
            Block[] cloth = {Blocks.BLACK_WOOL, Blocks.PURPLE_WOOL, Blocks.BLACK_WOOL, Blocks.GRAY_WOOL, Blocks.BLUE_WOOL};
            for (int x = -WIDE - 1; x <= WIDE + 1; x++) for (int z = -WIDE - 1; z <= WIDE + 1; z++) {
                double d = Math.hypot(x, z), torn = WIDE + 0.5 - 2.2 * AbyssLand.rnd(x, 77, z);
                if (d > torn) continue;
                int a = Math.floorDiv(x + 2, 5), b = Math.floorDiv(z + 2, 5);
                boolean stitch = Math.floorMod(x + 2, 5) == 0 && Math.floorMod(z, 2) == 0 || Math.floorMod(z + 2, 5) == 0 && Math.floorMod(x, 2) == 0;
                set(x, 0, z, stitch ? Blocks.GRAY_WOOL : cloth[(int) (AbyssLand.rnd(a, 40, b) * cloth.length) % cloth.length]);
            }
            for (int i = 0; i < 7; i++) { // криві шафи й двері, що нікуди не ведуть
                double t = i * Math.PI * 2 / 7 + 0.3;
                int x = (int) Math.round(Math.cos(t) * 11.5), z = (int) Math.round(Math.sin(t) * 11.5), high = 2 + i % 3;
                for (int y = 1; y <= high; y++) set(x, y, z, i % 2 == 0 ? Blocks.DARK_OAK_PLANKS : Blocks.BLACK_CONCRETE);
                if (i % 2 == 0) set(x, high + 1, z, Blocks.DARK_OAK_SLAB);
            }
            BlockState foot = Blocks.RED_BED.getDefaultState().with(net.minecraft.block.BedBlock.FACING, net.minecraft.util.math.Direction.SOUTH);
            set(o.add(0, 1, 0), foot);
            set(o.add(0, 1, 1), foot.with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD));
            set(1, 1, 1, Blocks.SOUL_LANTERN);
        }

        @Override
        void ready() {
            he = EntityType.VILLAGER.create(w);
            if (he != null) {
                if (whose != null) he.setVillagerData(whose.getVillagerData());
                he.setAiDisabled(true);
                he.setSilent(true);
                he.setInvulnerable(true);
                he.refreshPositionAndAngles(o.getX() + 0.5, o.getY() + 1.7, o.getZ() + 1.5, 0, 0);
                spawn(he);
                he.sleep(o.add(0, 1, 1));
            }
            p.teleport(w, o.getX() + 0.5, o.getY() + 1, o.getZ() - 2.5, 180, 4);
            start = p.getPos();
            w.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.HUM, SoundCategory.HOSTILE, 1.2f, 0.5f);
        }

        @Override
        void play() {
            Vec3d bed = Vec3d.ofBottomCenter(o.up()).add(0, 0, 0.5);
            if (time % 140 == 1 && whose != null && whose.getWorld() instanceof ServerWorld home) // поки сниться, сам селянин нікуди не дінеться
                home.getChunkManager().addTicket(net.minecraft.server.world.ChunkTicketType.PORTAL, whose.getChunkPos(), 3, whose.getBlockPos());
            if (--next <= 0 && came < need + 2 && fears.size() < 5) {
                double a = random.nextDouble() * Math.PI * 2;
                Wonder f = spawn(Wonder.make(w, Wonder.Kind.FEAR, new Vec3d(o.getX() + 0.5 + Math.cos(a) * 14, o.getY() + 1, o.getZ() + 0.5 + Math.sin(a) * 14), 0, random.nextInt(1000), p));
                f.part(1);
                f.mind = e -> {
                };
                f.struck = q -> f.part(f.part() - 0.12f); // кулаком теж трохи лякається
                fears.add(f);
                came++;
                next = Math.max(20, 62 - came * 3);
                w.playSound(null, f.getX(), f.getY(), f.getZ(), ModSounds.WHISPER, SoundCategory.HOSTILE, 1.6f, 0.5f + random.nextFloat() * 0.2f);
            }
            Vec3d eye = p.getEyePos(), look = p.getRotationVector();
            fears.removeIf(f -> {
                if (f.isRemoved()) return true;
                if (f.stage() == 3) return f.since > 24 && dismiss(f);
                Vec3d at = f.getPos(), to = bed.subtract(at).multiply(1, 0, 1);
                Vec3d seen = f.getPos().add(0, 1.3, 0).subtract(eye);
                boolean stare = seen.normalize().dotProduct(look) > 0.955 && f.age > 8; // since тут не годиться: він щоразу починається знову, коли страх міняє стан
                f.stage(stare ? 1 : 0);
                if (stare) f.part(f.part() - 1 / 21f);
                if (f.part() <= 0) {
                    f.stage(3);
                    got = Math.min(need, got + 1);
                    w.playSound(null, at.x, at.y, at.z, ModSounds.SPLAT, SoundCategory.HOSTILE, 1.3f, 0.7f + 0.03f * got);
                    w.spawnParticles(ModParticles.DROP, at.x, at.y + 1, at.z, 26, 0.3, 0.7, 0.3, 0.12);
                    return false;
                }
                if (to.length() < 1.5) { // дістався подушки
                    touched++;
                    f.stage(3);
                    if (he != null) he.setSilent(false);
                    w.playSound(null, bed.x, bed.y, bed.z, SoundEvents.ENTITY_VILLAGER_HURT, SoundCategory.NEUTRAL, 1.3f, 0.7f);
                    ShadowLogic.say(p, "fear_touch", 3 - touched);
                    ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.8f);
                    return false;
                }
                if (!stare) {
                    double fast = 0.055 + 0.0032 * came;
                    Vec3d way = to.normalize().rotateY(0.5f * MathHelper.sin(time * 0.07f + f.what()));
                    f.refreshPositionAndAngles(at.x + way.x * fast, at.y, at.z + way.z * fast, (float) Math.toDegrees(MathHelper.atan2(-to.x, to.z)), 0);
                }
                return false;
            });
            if (time % 44 == 0) ShadowLogic.sound(p, ModSounds.HEARTBEAT, 0.7f + 0.1f * touched);
            if (touched >= 3) end(false);
            else if (got >= need) end(true);
        }

        private boolean dismiss(Wonder f) {
            f.discard();
            return true;
        }

        @Override
        Vec3d goal() {
            Wonder best = null;
            for (Wonder f : fears) if (f.stage() != 3 && (best == null || f.squaredDistanceTo(Vec3d.ofBottomCenter(o)) < best.squaredDistanceTo(Vec3d.ofBottomCenter(o)))) best = f;
            return best == null ? Vec3d.ofBottomCenter(o.up()) : best.getPos();
        }

        @Override
        void after(boolean won) {
            if (whose == null || !whose.isAlive()) return;
            if (!won) {
                whose.wakeUp();
                whose.playSound(SoundEvents.ENTITY_VILLAGER_HURT, 1, 0.9f);
                return;
            }
            Fright.heal(whose);
            whose.getGossip().startGossip(p.getUuid(), net.minecraft.village.VillageGossipType.MAJOR_POSITIVE, 20);
            whose.getWorld().sendEntityStatus(whose, (byte) 14);
        }

        @Override
        Object[] gift() {
            ItemStack own = whose == null ? new ItemStack(Items.EMERALD) : Fright.trifle(whose);
            return new Object[]{Items.EMERALD, 5 + random.nextInt(4), own.getItem(), 1, ModItems.ESSENCE, 2};
        }
    }
}
