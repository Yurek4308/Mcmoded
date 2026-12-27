package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.DyeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShearsItem;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Псарня: усе, що гравець і його гонча знають одне про одного. Живе разом із гравцем, а не зі світом, тож загубити її не можна:
 * тіло в неї з тіні, і де б воно не розтеклося, за мить виринає поруч.
 */
public final class Kennel {
    /** Ходить поруч; сидить і чекає; стереже місце. */
    public enum Mode {WITH, SIT, GUARD}

    /** Скільки турботи треба, щоб стати підлітком, дорослою й старшою. */
    public static final int YOUNG = 24, GROWN = 80, OLD = 200;
    /** Раз на день лік турботи починається знову: погладити, нагодувати, палиця, бій, нюх. */
    static final int PET = 0, FEED = 1, FETCH = 2, FIGHT = 3, NOSE = 4;
    private static final int[] CARE = {1, 4, 1, 1, 2}, LIMIT = {3, 3, 4, 6, 3};

    public static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("have", false).forGetter(d -> d.have),
                Codec.STRING.optionalFieldOf("name", "").forGetter(d -> d.name),
                Codec.INT.optionalFieldOf("care", 0).forGetter(d -> d.care),
                Codec.INT.optionalFieldOf("mode", 0).forGetter(d -> d.mode.ordinal()),
                Codec.INT.optionalFieldOf("scarf", -1).forGetter(d -> d.scarf),
                Codec.LONG.optionalFieldOf("day", -1L).forGetter(d -> d.day),
                Codec.INT.optionalFieldOf("today", 0).forGetter(d -> d.today),
                Codec.INT.optionalFieldOf("rest", 0).forGetter(d -> d.rest),
                GlobalPos.CODEC.optionalFieldOf("home").forGetter(d -> Optional.ofNullable(d.home)),
                BlockPos.CODEC.optionalFieldOf("wait").forGetter(d -> Optional.ofNullable(d.wait)),
                Codec.INT.optionalFieldOf("trust", 0).forGetter(d -> d.trust),
                Codec.LONG.optionalFieldOf("gift", -9L).forGetter(d -> d.gift),
                Codec.LONG.optionalFieldOf("raid", -1L).forGetter(d -> d.raid)
        ).apply(i, Data::new));

        public boolean have;
        public String name = "";
        public int care;
        public Mode mode = Mode.WITH;
        /** Барва шарфа або -1. */
        public int scarf = -1;
        long day = -1;
        int today;
        /** Скільки тіків іще відлежуватиметься в тіні. */
        public int rest;
        public GlobalPos home;
        /** Де чекає сироту, яку ще не приручено. */
        public BlockPos wait;
        public int trust;
        long gift = -9, raid = -1;
        // Не зберігається
        public ShadeHound body;
        /** Скільки господаря не було поруч із тим, що вона стереже. */
        int away = 20 * 120, inside;
        Raid now;

        Data() {
        }

        private Data(boolean have, String name, int care, int mode, int scarf, long day, int today, int rest, Optional<GlobalPos> home, Optional<BlockPos> wait, int trust, long gift, long raid) {
            this.have = have;
            this.name = name;
            this.care = care;
            this.mode = Mode.values()[Math.floorMod(mode, 3)];
            this.scarf = scarf;
            this.day = day;
            this.today = today;
            this.rest = rest;
            this.home = home.orElse(null);
            this.wait = wait.orElse(null);
            this.trust = trust;
            this.gift = gift;
            this.raid = raid;
        }

        public int stage() {
            return Kennel.stage(care);
        }

        int done(int what) {
            return today >> what * 4 & 15;
        }

        public MutableText title() {
            return name.isBlank() ? Text.translatable("pup.shadowself.nameless") : Text.literal(name);
        }
    }

    private static AttachmentType<Data> type;

    private Kennel() {
    }

    public static int stage(int care) {
        return care < YOUNG ? 0 : care < GROWN ? 1 : care < OLD ? 2 : 3;
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("kennel"), b -> b.initializer(Data::new).persistent(Data.CODEC).copyOnDeath());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) tick(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Data d = get(handler.player);
            if (d.body != null) d.body.discard();
            d.body = null;
            d.now = null;
        });
        // Палиця: у повітря, поки гонча поруч, - значить, їй
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack s = player.getStackInHand(hand);
            if (!s.isOf(Items.STICK) || hand != Hand.MAIN_HAND || player.isSpectator()) return TypedActionResult.pass(s);
            if (world.isClient) return TypedActionResult.pass(s);
            return player instanceof ServerPlayerEntity p && toss(p, s) ? TypedActionResult.success(s, true) : TypedActionResult.pass(s);
        });
    }

    public static Data get(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(type);
    }

    // ---- Щотіка ----

    private static void tick(ServerPlayerEntity p) {
        Data d = get(p);
        ServerWorld w = p.getServerWorld();
        if (d.body != null && (d.body.isRemoved() || d.body.getWorld() != w)) {
            if (!d.body.isRemoved()) d.body.discard();
            d.body = null;
        }
        if (!d.have) {
            if (d.wait != null && p.age % 20 == 0) orphan(p, d, w);
            return;
        }
        if (d.rest > 0 && --d.rest == 0) ShadowLogic.say(p, "pup_back", d.title());
        if (!p.isAlive() || p.isSpectator()) return;
        boolean here = d.mode != Mode.GUARD || d.home != null && d.home.dimension() == w.getRegistryKey() && d.home.pos().isWithinDistance(p.getPos(), 52);
        if (d.mode == Mode.GUARD) d.away = here ? d.away : Math.min(d.away + 1, 20 * 600);
        if (d.body == null && d.rest == 0 && here && p.age % 10 == 0 && welcome(p)) {
            if (d.mode == Mode.GUARD) {
                Vec3d at = Vec3d.ofBottomCenter(d.home.pos());
                if (w.shouldTickEntity(d.home.pos())) d.body = ShadeHound.come(w, p, at);
            } else if (p.isOnGround() && !p.hasVehicle()) {
                d.mode = Mode.WITH;
                d.body = ShadeHound.come(w, p, beside(w, p));
            }
        }
        raid(p, d, w);
    }

    /** Чи їй тут місце: у спогад і на дно з собою не беруть нікого. */
    private static boolean welcome(ServerPlayerEntity p) {
        return !Dreams.inside(p.getX(), p.getZ()) && Memories.of(p) == null && !Depths.inside(p) && ShadowSteed.under(p) == null;
    }

    /** Місце на землі біля гравця, де вона не застрягне. */
    static Vec3d beside(ServerWorld w, ServerPlayerEntity p) {
        for (int i = 0; i < 12; i++) {
            Vec3d at = Skills.ground(w, p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180 + (i % 2 == 0 ? i : -i) * 15).multiply(1.7)));
            if (Math.abs(at.y - p.getY()) < 2.2 && w.isSpaceEmpty(ModEntities.PAL.getDimensions().getBoxAt(at)) && w.getFluidState(BlockPos.ofFloored(at)).isEmpty()) return at;
        }
        return p.getPos();
    }

    // ---- Сирота ----

    /** Зграї більше немає, а за каменем хтось скавчить. */
    public static void orphan(ServerPlayerEntity p, Vec3d at) {
        Data d = get(p);
        if (d.have || d.wait != null) return;
        d.wait = BlockPos.ofFloored(at.add(0, 0.2, 0));
        d.trust = 0;
        ShadowTasks.run(t -> {
            if (t < 60) return true;
            if (!p.isDisconnected()) Lore.say(p, Lore.Line.PUP_HEARD);
            return false;
        });
    }

    private static void orphan(ServerPlayerEntity p, Data d, ServerWorld w) {
        if (w.getRegistryKey() != Abyss.WORLD || !d.wait.isWithinDistance(p.getPos(), 44) || !w.shouldTickEntity(d.wait) || d.body != null && !d.body.isRemoved()) return;
        double y = Fauna.floor(w, d.wait.getX() + 0.5, d.wait.getY(), d.wait.getZ() + 0.5, 6);
        d.body = ShadeHound.lost(w, p, new Vec3d(d.wait.getX() + 0.5, Double.isNaN(y) ? d.wait.getY() : y, d.wait.getZ() + 0.5));
    }

    /** Повірила. */
    static void adopt(ServerPlayerEntity p, ShadeHound h) {
        Data d = get(p);
        d.have = true;
        d.wait = null;
        d.care = 0;
        d.mode = Mode.WITH;
        d.scarf = -1;
        d.rest = 0;
        d.name = "";
        d.body = h;
        ShadowLogic.sound(p, ModSounds.AWAKEN, 1.6f);
        ShadowLogic.fx(h, Net.Fx.at(Net.FX_RING, h.getPos(), 2.6f, 1, 18));
        Lore.open(p, Lore.Page.PUP);
        Path.done(p, Path.PUP);
        ShadowLogic.addXp(p, ShadowData.get(p), 80);
        ServerPlayNetworking.send(p, new Net.Naming(""));
    }

    /** Гравець придумав імʼя. */
    static void call(ServerPlayerEntity p, String name) {
        Data d = get(p);
        if (!d.have) return;
        String n = name.replaceAll("[\\p{Cntrl}§]", "").trim();
        if (n.length() > 20) n = n.substring(0, 20);
        boolean first = d.name.isEmpty();
        if (n.isEmpty()) {
            if (!first) return;
            n = Text.translatable("pup.shadowself.nameless").getString();
        }
        d.name = n;
        if (d.body != null) {
            d.body.setCustomName(Text.literal(n));
            d.body.glad(26);
        }
        ShadowLogic.say(p, "pup_named", n);
        if (first) Saga.write(p, Saga.Deed.PUP, Text.literal(n), d.body);
    }

    // ---- Турбота ----

    /** Турбота, що справді рахується: кожної на день потроху. */
    static boolean earn(ServerPlayerEntity p, int what) {
        Data d = get(p);
        long day = Rifts.day(p.getServer().getOverworld());
        if (d.day != day) {
            d.day = day;
            d.today = 0;
        }
        if (d.done(what) >= LIMIT[what]) return false;
        d.today += 1 << what * 4;
        grow(p, CARE[what]);
        return true;
    }

    public static void grow(ServerPlayerEntity p, int care) {
        Data d = get(p);
        int was = d.stage();
        d.care = Math.min(d.care + care, 999);
        if (d.stage() == was) return;
        ShadowLogic.say(p, "pup_stage." + d.stage(), d.title());
        ShadowLogic.sound(p, ModSounds.HOWL, d.stage() == 1 ? 1.7f : 1.25f);
        if (d.body != null) {
            Fauna.glad(d.body);
            ShadowLogic.puddle(d.body, 1.6f, 40);
            d.body.act(ShadeHound.HOWL);
        }
        if (d.stage() >= 2) {
            Path.done(p, Path.GROWN);
            Lore.say(p, Lore.Line.GROWN);
        }
    }

    /** Чим її пригостити. */
    static boolean food(ItemStack s) {
        return s.isIn(ItemTags.WOLF_FOOD) || s.isOf(Items.BONE) || s.isOf(ModItems.ESSENCE);
    }

    static ActionResult touch(ServerPlayerEntity p, ShadeHound h, ItemStack s) {
        Data d = get(p);
        if (d.body != h) { // чужа: можна лише погладити
            if (s.isEmpty()) h.stroke(p);
            return ActionResult.CONSUME;
        }
        if (s.getItem() instanceof DyeItem dye) {
            d.scarf = dye.getColor().getEntityColor() & 0xFFFFFF;
            s.decrementUnlessCreative(1, p);
            ShadowLogic.sound(h, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), 1.3f);
            h.glad(24);
        } else if (s.getItem() instanceof ShearsItem && d.scarf >= 0) {
            d.scarf = -1;
            ShadowLogic.sound(h, SoundEvents.ENTITY_SHEEP_SHEAR, 1.2f);
        } else if (food(s)) {
            if (h.busy()) return ActionResult.CONSUME;
            h.eat(p, s.copyWithCount(1));
            s.decrementUnlessCreative(1, p);
            if (!earn(p, FEED)) ShadowLogic.say(p, "pup_full", d.title());
        } else if (s.isOf(Items.STICK)) {
            h.act(ShadeHound.BOW);
        } else if (s.isEmpty()) {
            if (p.isSneaking()) order(p, d, h);
            else {
                h.stroke(p);
                earn(p, PET);
            }
        } else h.smell(p, s);
        return ActionResult.CONSUME;
    }

    /** Почула слово: сісти, де стоїть, або бігти до господаря. */
    static boolean whistle(ServerPlayerEntity p, boolean stay) {
        Data d = get(p);
        if (!d.have || d.body == null || d.body.isRemoved() || d.body.squaredDistanceTo(p) > 48 * 48) return false;
        if (stay == (d.mode == Mode.WITH)) order(p, d, d.body);
        else d.body.act(stay ? ShadeHound.SIT : ShadeHound.GREET);
        return true;
    }

    /** Почула «фас»: цуценя ще замале, решта біжить. */
    static boolean sic(ServerPlayerEntity p, net.minecraft.entity.LivingEntity t) {
        Data d = get(p);
        return t != null && d.have && d.body != null && !d.body.isRemoved() && d.stage() > 0 && d.body.sic(t);
    }

    /** Присів і торкнувся: у Лігві - стерегти, деінде - сидіти. */
    private static void order(ServerPlayerEntity p, Data d, ShadeHound h) {
        if (d.mode == Mode.WITH) {
            if (mine(p)) guard(p, d, h, h.getBlockPos());
            else {
                d.mode = Mode.SIT;
                h.act(ShadeHound.STAND);
                ShadowLogic.say(p, "pup_sit", d.title());
            }
        } else {
            d.mode = Mode.WITH;
            d.home = null;
            h.act(ShadeHound.GREET);
            ShadowLogic.say(p, "pup_with", d.title());
        }
        h.bark(1);
    }

    private static void guard(ServerPlayerEntity p, Data d, ShadeHound h, BlockPos at) {
        d.mode = Mode.GUARD;
        d.home = GlobalPos.create(p.getServerWorld().getRegistryKey(), at.toImmutable());
        d.away = 0;
        if (d.gift < -1) d.gift = Rifts.day(p.getServer().getOverworld());
        h.act(ShadeHound.SPEAK);
        ShadowLogic.say(p, "pup_guard", d.title());
    }

    /** Торкнувся лежанки: гонча стереже тут. */
    static boolean bed(ServerPlayerEntity p, BlockPos at) {
        Data d = get(p);
        if (!d.have || d.body == null || d.body.isRemoved() || d.body.squaredDistanceTo(p) > 24 * 24) {
            ShadowLogic.say(p, d.have ? "pup_far" : "pup_none");
            return false;
        }
        if (d.mode == Mode.GUARD && d.home != null && d.home.pos().equals(at)) order(p, d, d.body);
        else guard(p, d, d.body, at);
        return true;
    }

    /** Чи стоїть гравець у власному Лігві. */
    static boolean mine(ServerPlayerEntity p) {
        return p.getWorld().getRegistryKey() == Abyss.WORLD && Lair.zone(p.getX(), p.getZ()) && LairLand.plot(p.getX(), p.getZ()) == Abyss.get(p).lair && Abyss.get(p).lair >= 0;
    }

    /** Кинути палицю. */
    private static boolean toss(ServerPlayerEntity p, ItemStack s) {
        Data d = get(p);
        ShadeHound h = d.body;
        if (h == null || h.isRemoved() || !h.tame() || d.mode == Mode.SIT || h.distanceTo(p) > 14 || !h.playful() || p.raycast(4.5, 1, false).getType() != HitResult.Type.MISS) return false;
        ItemEntity e = new ItemEntity(p.getServerWorld(), p.getX(), p.getEyeY() - 0.25, p.getZ(), s.copyWithCount(1));
        e.setVelocity(p.getRotationVector().multiply(0.62).add(0, 0.2, 0));
        e.setPickupDelay(60);
        p.getServerWorld().spawnEntity(e);
        s.decrementUnlessCreative(1, p);
        p.swingHand(Hand.MAIN_HAND, true);
        ShadowLogic.sound(p, ModSounds.WHOOSH, 1.5f);
        h.fetch(e);
        return true;
    }

    /** Не вмирає: стікає у твою тінь і відлежується. */
    static void fell(ServerPlayerEntity p, ShadeHound h) {
        Data d = get(p);
        d.rest = 20 * (mine(p) ? 40 : 90);
        d.body = null;
        ShadowLogic.say(p, "pup_fell", d.title(), d.rest / 20);
        h.slip();
    }

    // ---- Що знайшла, поки стерегла ----

    /** Раз на день щось викопує й приносить у зубах. */
    static ItemStack found(ServerPlayerEntity p) {
        Data d = get(p);
        long day = Rifts.day(p.getServer().getOverworld());
        if (d.gift >= day || d.gift < -1) return ItemStack.EMPTY;
        d.gift = day;
        var r = p.getRandom();
        int luck = r.nextInt(100) + d.stage() * 8;
        Item i = luck > 108 ? ModItems.CORE : luck > 92 ? Curios.TOKEN : luck > 76 ? Curios.SCRAP : luck > 60 ? Items.AMETHYST_SHARD : luck > 24 ? ModItems.ESSENCE : Items.BONE;
        return new ItemStack(i, i == ModItems.ESSENCE ? 1 + d.stage() : i == Curios.TOKEN || i == Curios.SCRAP ? 1 + r.nextInt(2) : 1);
    }

    // ---- Набіг на Лігво ----

    /** Чужі лізуть із моря: гонча чує їх першою. */
    static final class Raid {
        final List<Entity> all = new ArrayList<>();
        double from;
        int time, many;
    }

    private static void raid(ServerPlayerEntity p, Data d, ServerWorld w) {
        if (d.now == null) {
            d.inside = mine(p) ? d.inside + 1 : 0;
            if (d.inside < 20 * 40 || p.age % 100 != 0 || d.body == null || d.stage() < 1 || w.getDifficulty() == Difficulty.PEACEFUL || p.isCreative() || !Rules.on(w, Rules.Rule.RAIDS)) return;
            long day = Rifts.day(p.getServer().getOverworld());
            if (day < d.raid || p.getRandom().nextInt(5) != 0) return;
            startRaid(p);
            return;
        }
        Raid r = d.now;
        r.time++;
        if (!mine(p) || r.time > 20 * 120) {
            r.all.forEach(Entity::discard);
            d.now = null;
            return;
        }
        int[] o = LairLand.origin(Abyss.get(p).lair);
        if (r.time < 70) {
            if (d.body != null) d.body.alarm(new Vec3d(o[0] + Math.cos(r.from) * 40, LairLand.TOP + 1, o[1] + Math.sin(r.from) * 40));
            return;
        }
        if (r.time == 70) {
            int level = ShadowData.get(p).level;
            float rim = LairLand.rim(Abyss.get(p).stage);
            for (int i = 0; i < r.many; i++) {
                double a = r.from + (i - (r.many - 1) / 2.0) * 0.22, far = rim - 2.5, x = o[0] + 0.5 + Math.cos(a) * far, z = o[1] + 0.5 + Math.sin(a) * far, y = Fauna.floor(w, x, LairLand.TOP + 1, z, 7);
                for (int k = 0; k < 8 && Double.isNaN(y); k++) {
                    far -= 1;
                    x = o[0] + 0.5 + Math.cos(a) * far;
                    z = o[1] + 0.5 + Math.sin(a) * far;
                    y = Fauna.floor(w, x, LairLand.TOP + 1, z, 7);
                }
                if (Double.isNaN(y)) continue;
                RiftShade s = RiftShade.create(w, i == 2 ? RiftShade.Kind.BRUTE : i == 3 ? RiftShade.Kind.ARCHER : RiftShade.Kind.STALKER, Math.max(6, level * 3 / 4), new Vec3d(x, y, z));
                w.spawnEntity(s);
                ShadowLogic.puddle(s, 1.6f, 40);
                w.playSound(null, x, y, z, ModSounds.SPLAT, SoundCategory.HOSTILE, 1.4f, 0.6f);
                r.all.add(s);
            }
            return;
        }
        r.all.removeIf(Entity::isRemoved);
        if (!r.all.isEmpty()) return;
        d.now = null;
        for (int i = 0; i < 5; i++) earn(p, FIGHT);
        grow(p, 4);
        ShadowLogic.say(p, "raid_won", d.title());
        ShadowLogic.sound(p, ModSounds.AWAKEN, 1.2f);
        if (d.body != null) {
            d.body.dropStack(new ItemStack(ModItems.ESSENCE, 3 + p.getRandom().nextInt(3)));
            if (p.getRandom().nextInt(3) == 0) d.body.dropStack(new ItemStack(ModItems.CORE));
            d.body.act(ShadeHound.HOWL);
        }
    }

    /** Почати набіг: також для перевірки. */
    public static void startRaid(ServerPlayerEntity p) {
        Data d = get(p);
        d.raid = Rifts.day(p.getServer().getOverworld()) + 2;
        d.now = new Raid();
        d.now.from = p.getRandom().nextDouble() * Math.PI * 2;
        d.now.many = MathHelper.clamp(2 + (ShadowData.get(p).level - 20) / 12, 2, 4);
        Lore.say(p, Lore.Line.RAID);
        ShadowLogic.say(p, "raid", d.title());
    }

    /** Для перевірки: забути гончу зовсім; для плівок: одразу мати готову. */
    public static void test(ServerPlayerEntity p, boolean have, int care, String name) {
        Data d = get(p);
        if (d.body != null) d.body.discard();
        d.body = null;
        d.have = have;
        d.care = care;
        d.name = name;
        d.wait = null;
        d.home = null;
        d.mode = Mode.WITH;
        d.scarf = -1;
        d.trust = d.rest = d.today = 0;
        d.now = null;
    }

    /** Для перевірки: ніби гравця давно не було. */
    public static void absent(ServerPlayerEntity p) {
        Data d = get(p);
        d.away = 20 * 300;
        d.gift = Rifts.day(p.getServer().getOverworld()) - 1;
    }

    /** Для перевірки: чи триває набіг і скільки їх. */
    public static int raiders(ServerPlayerEntity p) {
        return get(p).now == null ? -1 : get(p).now.all.size();
    }
}
