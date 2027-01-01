package ua.shadowself;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BannerItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Громада: кілька гравців зі спільним Лігвом. Постає лише тоді, коли запрошений сам погодився, і піти з неї можна будь-якої миті.
 * Вогнище посередині острова росте від перемог кожного, а з ним і те, що громада вміє.
 */
public final class Commune {
    /** Скільки тепла треба до кожного покоління. */
    public static final int[] HEAT = {0, 60, 180, 400, 800};
    public static final int MANY = HallLand.SEATS;
    private static final int NEAR = 32, CALL_REST = 20 * 60 * 8;

    public static final class Member {
        private static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
                Uuids.INT_STREAM_CODEC.fieldOf("id").forGetter(m -> m.id),
                Codec.STRING.fieldOf("name").forGetter(m -> m.name),
                Codec.STRING.optionalFieldOf("skin", "").forGetter(m -> m.skin),
                Codec.STRING.optionalFieldOf("sign", "").forGetter(m -> m.sign),
                Codec.INT.optionalFieldOf("gave", 0).forGetter(m -> m.gave),
                Codec.LONG.optionalFieldOf("saved", -1L).forGetter(m -> m.saved)
        ).apply(i, Member::new));

        public final UUID id;
        public String name;
        String skin, sign;
        /** Скільки тепла приніс, і якого дня його востаннє врятували. */
        public int gave;
        long saved;

        Member(UUID id, String name, String skin, String sign, int gave, long saved) {
            this.id = id;
            this.name = name;
            this.skin = skin;
            this.sign = sign;
            this.gave = gave;
            this.saved = saved;
        }

        void look(ServerPlayerEntity p) {
            name = p.getGameProfile().getName();
            for (var q : p.getGameProfile().getProperties().get("textures")) {
                skin = q.value();
                sign = q.signature() == null ? "" : q.signature();
            }
        }

        NbtCompound nbt() {
            NbtCompound n = new NbtCompound();
            n.putUuid("id", id);
            n.putString("name", name);
            n.putString("skin", skin);
            n.putString("sign", sign);
            return n;
        }
    }

    public static final class Group {
        private static final Codec<Group> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("plot").forGetter(g -> g.plot),
                Codec.STRING.optionalFieldOf("name", "").forGetter(g -> g.name),
                Member.CODEC.listOf().fieldOf("members").forGetter(g -> g.members),
                ItemStack.OPTIONAL_CODEC.optionalFieldOf("banner", ItemStack.EMPTY).forGetter(g -> g.banner),
                Codec.INT.optionalFieldOf("heat", 0).forGetter(g -> g.heat),
                Codec.INT.optionalFieldOf("stage", 0).forGetter(g -> g.stage),
                Codec.LONG.optionalFieldOf("fruit", -1L).forGetter(g -> g.fruit),
                Codec.INT.optionalFieldOf("shades", 0).forGetter(g -> g.shades),
                Codec.LONG.optionalFieldOf("duet_day", -1L).forGetter(g -> g.duetDay),
                Codec.INT.optionalFieldOf("duets", 0).forGetter(g -> g.duets)
        ).apply(i, Group::new));

        public final int plot;
        public String name;
        /** Перший - той, хто запалив вогонь. */
        public final List<Member> members = new ArrayList<>();
        public ItemStack banner;
        /** Усе тепло, яке покоління стоїть, коли вогонь востаннє ділився здобиччю, чиї тіні переможено. */
        public int heat, stage;
        long fruit;
        int shades;
        long duetDay;
        int duets;
        // Не зберігається
        Bonfire fire;
        boolean growing;
        long called = -CALL_REST;

        Group(int plot, String name, List<Member> members, ItemStack banner, int heat, int stage, long fruit, int shades, long duetDay, int duets) {
            this.plot = plot;
            this.name = name;
            this.members.addAll(members);
            this.banner = banner;
            this.heat = heat;
            this.stage = stage;
            this.fruit = fruit;
            this.shades = shades;
            this.duetDay = duetDay;
            this.duets = duets;
        }

        public Member member(UUID id) {
            for (Member m : members) if (m.id.equals(id)) return m;
            return null;
        }

        /** Котре покоління вогонь уже заслужив. */
        public int earned() {
            int s = 1;
            for (int i = 1; i < HEAT.length; i++) if (heat >= HEAT[i]) s = i + 1;
            return s;
        }

        /** Покоління й частка до наступного. */
        float warmth() {
            int s = earned();
            return s >= HallLand.STAGES ? s : s + (heat - HEAT[s - 1]) / (float) (HEAT[s] - HEAT[s - 1]);
        }

        Text title() {
            return name.isEmpty() ? Text.translatable("commune.shadowself.of", members.isEmpty() ? "?" : members.get(0).name) : Text.literal(name);
        }
    }

    private static AttachmentType<List<Group>> type;
    private static final Map<UUID, Group> BY = new HashMap<>();
    private static boolean loaded;

    /** Жарина з вогнища: нею кличуть до громади. */
    public static final Item EMBER = Registry.register(Registries.ITEM, ShadowSelf.id("hearth_ember"), new Item(new Item.Settings().maxCount(1).fireproof().rarity(Rarity.UNCOMMON)) {
        @Override
        public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
            if (!(entity instanceof PlayerEntity)) return ActionResult.PASS;
            if (user instanceof ServerPlayerEntity p && entity instanceof ServerPlayerEntity to) invite(p, to);
            return ActionResult.success(user.getWorld().isClient);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            if (user instanceof ServerPlayerEntity p) call(p);
            return TypedActionResult.success(user.getStackInHand(hand), world.isClient);
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, net.minecraft.item.tooltip.TooltipType type) {
            for (int i = 0; i < 2; i++) tooltip.add(Text.translatable("item.shadowself.hearth_ember.tip" + i).withColor(0x9C86C6));
        }
    });

    private Commune() {
    }

    static void init() {
        type = AttachmentRegistry.createPersistent(ShadowSelf.id("communes"), Group.CODEC.listOf());
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((w, killer, killed) -> {
            if (killer instanceof ServerPlayerEntity p && of(p) != null) victory(p, killed);
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !shield(p, source));
        // Чужого острова не перебудовують
        PlayerBlockBreakEvents.BEFORE.register((w, p, pos, state, be) -> !(p instanceof ServerPlayerEntity s) || mine(s, pos));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayerEntity p) || world.getRegistryKey() != Abyss.WORLD || !Lair.zone(hit.getBlockPos().getX(), hit.getBlockPos().getZ())) return ActionResult.PASS;
            if (p.getStackInHand(hand).getItem() instanceof BlockItem && !mine(p, hit.getBlockPos())) return ActionResult.FAIL;
            return hand == Hand.MAIN_HAND && p.getMainHandStack().isEmpty() && sit(p, hit.getBlockPos()) ? ActionResult.SUCCESS : ActionResult.PASS;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(CommandManager.literal("commune")
                .executes(c -> tell(c.getSource().getPlayerOrThrow()) ? 1 : 0)
                .then(CommandManager.literal("yes").executes(c -> Plea.answer(c.getSource().getPlayerOrThrow(), true) ? 1 : 0))
                .then(CommandManager.literal("no").executes(c -> Plea.answer(c.getSource().getPlayerOrThrow(), false) ? 1 : 0))
                .then(CommandManager.literal("call").executes(c -> call(c.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(CommandManager.literal("leave").executes(c -> doubt(c.getSource().getPlayerOrThrow()) ? 1 : 0)
                        .then(CommandManager.literal("yes").executes(c -> leave(c.getSource().getPlayerOrThrow()) ? 1 : 0)))
                .then(CommandManager.literal("name").then(CommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> name(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "name")) ? 1 : 0)))
                .then(CommandManager.literal("expel").then(CommandManager.argument("name", StringArgumentType.greedyString())
                        .suggests((c, b) -> {
                            Group g = c.getSource().getPlayer() == null ? null : of(c.getSource().getPlayer());
                            if (g != null) for (Member m : g.members) if (!m.id.equals(c.getSource().getPlayer().getUuid())) b.suggest(m.name);
                            return b.buildFuture();
                        })
                        .executes(c -> expel(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "name")) ? 1 : 0)))));
    }

    static void clear() {
        BY.clear();
        loaded = false;
    }

    // ---- Хто з ким ----

    private static List<Group> all(MinecraftServer server) {
        ServerWorld w = server.getWorld(Abyss.WORLD);
        if (w == null) return new ArrayList<>();
        List<Group> list = w.getAttached(type);
        if (list == null || !(list instanceof ArrayList)) w.setAttached(type, list = list == null ? new ArrayList<>() : new ArrayList<>(list));
        if (!loaded) {
            loaded = true;
            BY.clear();
            for (Group g : list) for (Member m : g.members) BY.put(m.id, g);
        }
        return list;
    }

    private static void save(MinecraftServer server) {
        ServerWorld w = server.getWorld(Abyss.WORLD);
        if (w != null) w.setAttached(type, all(server));
    }

    public static Group of(ServerPlayerEntity p) {
        if (!loaded) all(p.getServer());
        return BY.get(p.getUuid());
    }

    /** Чий це острів. Поки сервер не прочитав збережене, нічий. */
    static Group at(int plot) {
        for (Group g : BY.values()) if (g.plot == plot) return g;
        return null;
    }

    public static boolean same(ServerPlayerEntity a, ServerPlayerEntity b) {
        Group g = of(a);
        return g != null && g == of(b);
    }

    /** На своєму спільному острові. */
    public static boolean home(ServerPlayerEntity p) {
        Group g = of(p);
        return g != null && p.getWorld().getRegistryKey() == Abyss.WORLD && Lair.zone(p.getX(), p.getZ()) && LairLand.plot(p.getX(), p.getZ()) == g.plot;
    }

    static List<ServerPlayerEntity> online(MinecraftServer server, Group g) {
        List<ServerPlayerEntity> list = new ArrayList<>();
        for (Member m : g.members) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(m.id);
            if (p != null) list.add(p);
        }
        return list;
    }

    /** Хтось зі своїх поруч. */
    static ServerPlayerEntity near(ServerPlayerEntity p, double r) {
        Group g = of(p);
        if (g == null) return null;
        for (ServerPlayerEntity o : online(p.getServer(), g)) if (o != p && o.isAlive() && !o.isSpectator() && o.getWorld() == p.getWorld() && o.squaredDistanceTo(p) < r * r) return o;
        return null;
    }

    private static boolean mine(ServerPlayerEntity p, BlockPos pos) {
        if (p.getWorld().getRegistryKey() != Abyss.WORLD || !Lair.zone(pos.getX(), pos.getZ()) || p.isCreative()) return true;
        int plot = LairLand.plot(pos.getX(), pos.getZ());
        Group g = at(plot);
        if (g != null ? g.member(p.getUuid()) != null : plot < 0 || plot == Abyss.get(p).lair) return true;
        ShadowLogic.say(p, "commune_foreign");
        return false;
    }

    // ---- Що дає вогонь ----

    /** Дужчі спільні удари: від четвертого покоління. */
    static float power(ServerPlayerEntity a, ServerPlayerEntity b) {
        return same(a, b) && of(a).stage >= 4 ? 1.3f : 1;
    }

    static int rest(ServerPlayerEntity a, ServerPlayerEntity b, int usual) {
        return same(a, b) && of(a).stage >= 2 ? usual * 7 / 10 : usual;
    }

    /** Поруч зі своїми сила вертається швидше. */
    static float gift(ServerPlayerEntity p) {
        Group g = of(p);
        return g != null && near(p, 24) != null ? g.stage >= 2 ? 1.25f : 1.12f : 1;
    }

    /** П'яте покоління: раз на день свої поруч не дають упасти. */
    static boolean shield(ServerPlayerEntity p, DamageSource source) {
        Group g = of(p);
        if (g == null || g.stage < 5 || source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        ServerPlayerEntity by = near(p, 24);
        Member m = g.member(p.getUuid());
        long day = Rifts.day(p.getServer().getOverworld());
        if (by == null || m == null || m.saved == day) return false;
        m.saved = day;
        save(p.getServer());
        p.setHealth(p.getMaxHealth() * 0.4f);
        p.extinguish();
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 60, 2, false, false, true));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 1, false, false, true));
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_DOME, p, 2.2f, 1, 40));
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, p.getPos().add(0, 1, 0), 3.4f, 2, 15));
        ShadowLogic.sound(p, SoundEvents.ITEM_TOTEM_USE, 0.6f);
        p.sendMessage(Text.translatable("commune.shadowself.saved", by.getName()).withColor(0xFFD98A), false);
        by.sendMessage(Text.translatable("commune.shadowself.saved_him", p.getName()).withColor(0xFFD98A), false);
        return true;
    }

    // ---- Тепло ----

    /** Перемога: що більший ворог, то довше про неї говорять біля вогню. */
    static void victory(ServerPlayerEntity p, LivingEntity e) {
        int n = e instanceof WitherEntity || e instanceof EnderDragonEntity ? 25 : e instanceof RiftLord ? 40 : e instanceof WardenEntity || e instanceof Sightless ? 20 : e instanceof RebelShadow r && !r.isClone() ? 15
                : e instanceof ElderGuardianEntity ? 12 : e instanceof Avenger || e instanceof Veiled || e instanceof Hush || e instanceof Rime || e instanceof Straw || e instanceof Reckoner || e instanceof Limner || e instanceof Nameless || e instanceof Stilter || e instanceof Diver || e instanceof Brute ? 14 : e instanceof FalseLight || e instanceof Changeling || e instanceof Hollow || e instanceof Tracker ? 6 : e.getMaxHealth() >= 100 && !(e instanceof net.minecraft.entity.passive.PassiveEntity) ? 8 : 0;
        if (n > 0) warm(p, "won", n, e.getType().getName());
    }

    static void warm(ServerPlayerEntity a, ServerPlayerEntity b, String what, int n) {
        Group g = of(a);
        if (g == null || g != of(b)) return;
        long day = Rifts.day(a.getServer().getOverworld());
        if (g.duetDay != day) {
            g.duetDay = day;
            g.duets = 0;
        }
        if (g.duets++ >= 12) return; // удар заради удару вогню не годує
        warm(a, what, n, Text.empty());
    }

    static void warm(ServerPlayerEntity p, String what, int n, Text name) {
        Group g = of(p);
        if (g == null || n <= 0) return;
        boolean both = !what.equals("duet") && near(p, NEAR) != null;
        if (both) n = n * 3 / 2;
        g.heat += n;
        Member m = g.member(p.getUuid());
        m.gave += n;
        Text said = Text.translatable("commune.shadowself.warm." + what, n, p.getName(), name).withColor(0xFFC890);
        for (ServerPlayerEntity o : online(p.getServer(), g)) o.sendMessage(said, true);
        if (g.earned() > g.stage && g.stage > 0) for (ServerPlayerEntity o : online(p.getServer(), g)) if (!home(o)) o.sendMessage(Text.translatable("commune.shadowself.grow_waits").withColor(0xFFD98A), false);
        save(p.getServer());
    }

    // ---- Покликати й погодитись ----

    static void invite(ServerPlayerEntity p, ServerPlayerEntity to) {
        Group g = of(p), his = of(to);
        String no = his != null && his == g ? "already" : his != null ? "taken" : g != null && g.members.size() >= MANY ? "full" : !Plea.free(p, to, Plea.Kind.JOIN) ? "later" : null;
        if (no != null) {
            p.sendMessage(Text.translatable("commune.shadowself.no." + no, to.getName()).withColor(ShadowSelf.VIOLET), true);
            return;
        }
        Text words = g == null ? Text.translatable("commune.shadowself.ask.found", p.getName()) : Text.translatable("commune.shadowself.ask.join", p.getName(), g.title());
        Plea.ask(p, to, Plea.Kind.JOIN, words, 20 * 30, yes -> {
            if (!yes) {
                p.sendMessage(Text.translatable("commune.shadowself.refused", to.getName()).withColor(ShadowSelf.VIOLET), false);
                return;
            }
            join(p, to);
        });
        p.sendMessage(Text.translatable("commune.shadowself.asked", to.getName()).withColor(ShadowSelf.VIOLET), true);
        ShadowLogic.fx(p, new Net.Fx(Net.FX_PULSE, p.getId(), p.getX(), p.getY(), p.getZ(), 0, 0, 20));
    }

    /** Він погодився. Викликається лише звідси - з відповіді «так». */
    private static void join(ServerPlayerEntity p, ServerPlayerEntity to) {
        if (of(to) != null || p.isDisconnected() || to.isDisconnected()) return;
        ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
        if (w == null) return;
        List<Group> list = all(p.getServer());
        Group g = of(p);
        boolean fresh = g == null;
        if (fresh) {
            g = new Group(Lair.next(w), "", List.of(), ItemStack.EMPTY, 0, 0, -1, 0, -1, 0);
            list.add(g);
            add(g, p);
        }
        if (g.members.size() >= MANY) return;
        add(g, to);
        save(p.getServer());
        for (ServerPlayerEntity o : online(p.getServer(), g)) {
            o.sendMessage(Text.translatable(fresh ? "commune.shadowself.founded" : "commune.shadowself.joined", to.getName(), g.title()).withColor(0xFFD98A), false);
            ShadowLogic.sound(o, ModSounds.COMBO, 0.8f);
            Path.done(o, Path.COMMUNE);
            Lore.open(o, Lore.Page.COMMUNE);
        }
        // Дві тіні торкаються одна одної на землі
        ShadowLogic.fx(to, Net.Fx.at(Net.FX_BURST, p.getPos().add(to.getPos()).multiply(0.5).add(0, 0.6, 0), 2.4f, 2, 16));
        for (ServerPlayerEntity o : new ServerPlayerEntity[]{p, to}) ShadowLogic.puddle(o, 1.6f, 30);
    }

    private static void add(Group g, ServerPlayerEntity p) {
        Member m = new Member(p.getUuid(), "", "", "", 0, -1);
        m.look(p);
        g.members.add(m);
        BY.put(p.getUuid(), g);
    }

    private static boolean doubt(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) return none(p);
        p.sendMessage(Text.translatable("commune.shadowself.leave_sure", g.title()).withColor(ShadowSelf.VIOLET).append(" ").append(Plea.button("leave", "/commune leave yes", 0xE8A0A8)), false);
        return true;
    }

    private static boolean none(ServerPlayerEntity p) {
        p.sendMessage(Text.translatable("commune.shadowself.none").withColor(ShadowSelf.VIOLET), false);
        return false;
    }

    public static boolean leave(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) return none(p);
        if (home(p)) Abyss.back(p, new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5), 180);
        out(p.getServer(), g, p.getUuid());
        p.sendMessage(Text.translatable("commune.shadowself.left", g.title()).withColor(ShadowSelf.VIOLET), false);
        for (ServerPlayerEntity o : online(p.getServer(), g)) o.sendMessage(Text.translatable("commune.shadowself.left_us", p.getName()).withColor(ShadowSelf.VIOLET), false);
        return true;
    }

    /** Острів лишається й тоді, коли на ньому один: він може покликати ще когось. Коли пішли всі, громади вже нема. */
    private static void out(MinecraftServer server, Group g, UUID id) {
        g.members.removeIf(m -> m.id.equals(id));
        BY.remove(id);
        if (g.members.isEmpty()) all(server).remove(g);
        save(server);
    }

    public static boolean expel(ServerPlayerEntity p, String name) {
        Group g = of(p);
        if (g == null) return none(p);
        Member m = null;
        for (Member o : g.members) if (o.name.equalsIgnoreCase(name.trim())) m = o;
        if (m == null || m.id.equals(p.getUuid())) return false;
        if (!g.members.get(0).id.equals(p.getUuid())) {
            p.sendMessage(Text.translatable("commune.shadowself.not_first", g.members.get(0).name).withColor(ShadowSelf.VIOLET), false);
            return false;
        }
        ServerPlayerEntity o = p.getServer().getPlayerManager().getPlayer(m.id);
        if (o != null && home(o)) Abyss.back(o, new Vec3d(0.5, AbyssLand.DOCK + 1, 12.5), 180);
        out(p.getServer(), g, m.id);
        if (o != null) o.sendMessage(Text.translatable("commune.shadowself.expelled", g.title()).withColor(ShadowSelf.VIOLET), false);
        for (ServerPlayerEntity q : online(p.getServer(), g)) q.sendMessage(Text.translatable("commune.shadowself.left_us", m.name).withColor(ShadowSelf.VIOLET), false);
        return true;
    }

    public static boolean name(ServerPlayerEntity p, String name) {
        Group g = of(p);
        if (g == null) return none(p);
        name = name.strip();
        if (name.length() > 32) name = name.substring(0, 32);
        if (name.isEmpty()) return false;
        g.name = name;
        save(p.getServer());
        for (ServerPlayerEntity o : online(p.getServer(), g)) o.sendMessage(Text.translatable("commune.shadowself.named", p.getName(), g.title()).withColor(0xFFD98A), false);
        return true;
    }

    /** Поклик: кожному зі своїх - запитання, і лише хто погодився, той приходить. */
    public static boolean call(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) {
            p.sendMessage(Text.translatable("commune.shadowself.ember_how").withColor(ShadowSelf.VIOLET), true);
            return false;
        }
        long now = p.getServer().getTicks();
        String no = g.stage < 3 ? "small" : now - g.called < CALL_REST ? "tired" : p.getWorld().getRegistryKey() == Abyss.WORLD && !home(p) ? "here" : online(p.getServer(), g).size() < 2 ? "alone" : null;
        if (no != null) {
            p.sendMessage(Text.translatable("commune.shadowself.call_no." + no, (CALL_REST - now + g.called) / 1200 + 1).withColor(ShadowSelf.VIOLET), true);
            return false;
        }
        int asked = 0;
        for (ServerPlayerEntity o : online(p.getServer(), g)) {
            if (o == p || !o.isAlive() || o.getWorld() == p.getWorld() && o.squaredDistanceTo(p) < 24 * 24) continue;
            if (Plea.ask(p, o, Plea.Kind.CALL, Text.translatable(home(p) ? "commune.shadowself.ask.fire" : "commune.shadowself.ask.call", p.getName()), 20 * 30, yes -> {
                if (!yes) p.sendMessage(Text.translatable("commune.shadowself.call_refused", o.getName()).withColor(ShadowSelf.VIOLET), false);
                else come(o, p);
            })) asked++;
        }
        if (asked > 0) g.called = now;
        ShadowLogic.sound(p, SoundEvents.BLOCK_BELL_RESONATE, 0.7f);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 9, 2, 22));
        p.sendMessage(Text.translatable("commune.shadowself.called", asked).withColor(ShadowSelf.VIOLET), true);
        return asked > 0;
    }

    /** Тоне у власній тіні й виринає поруч із тим, хто кликав. */
    private static void come(ServerPlayerEntity o, ServerPlayerEntity to) {
        if (home(to)) {
            if (o.getWorld().getRegistryKey() != Abyss.WORLD) Abyss.get(o).back = new Abyss.Well(o.getWorld().getRegistryKey().getValue(), o.getBlockPos(), "");
            enter(o);
            return;
        }
        ShadowLogic.puddle(o, 1.8f, 40);
        ShadowLogic.sound(o, ModSounds.FLOW_IN, 0.7f);
        o.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 26, 5, false, false, false));
        ShadowTasks.run(t -> {
            if (o.isDisconnected() || to.isDisconnected() || !o.isAlive() || !to.isAlive()) return false;
            if (t < 24) return true;
            Vec3d at = to.getPos();
            for (int i = 0; i < 12; i++) {
                double a = Math.toRadians(to.getYaw() + 90 + i * 30);
                Vec3d try1 = to.getPos().add(-Math.sin(a) * 1.8, 0, Math.cos(a) * 1.8);
                if (to.getWorld().isSpaceEmpty(o.getType().getDimensions().getBoxAt(try1)) && !to.getWorld().isSpaceEmpty(o.getType().getDimensions().getBoxAt(try1.add(0, -1, 0)))) {
                    at = try1;
                    break;
                }
            }
            o.stopRiding();
            o.teleport(to.getServerWorld(), at.x, at.y, at.z, to.getYaw(), 0);
            o.fallDistance = 0;
            ShadowLogic.puddle(o, 1.8f, 34);
            ShadowLogic.sound(o, ModSounds.FLOW_OUT, 0.8f);
            return false;
        });
    }

    // ---- Острів ----

    private static Vec3d door(int[] o) {
        return new Vec3d(o[0] + 0.5, HallLand.TOP + 1, o[1] + 8.9);
    }

    public static boolean enter(ServerPlayerEntity p) {
        Group g = of(p);
        ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
        if (g == null || w == null) return false;
        Memories.leave(p);
        int[] o = LairLand.origin(g.plot);
        Abyss.ready(w, BlockPos.ofFloored(door(o)));
        Abyss.dive(p, () -> {
            if (of(p) != g) return; // поки рідина змикалась, пішов із громади
            if (g.stage == 0) {
                for (int[] b : HallLand.grow(1)) Lair.lay(w, o, b);
                g.stage = 1;
                save(p.getServer());
            }
            Vec3d at = door(o);
            if (p.hasVehicle()) p.stopRiding();
            p.teleport(w, at.x, at.y, at.z, 180, -2);
            p.setVelocity(Vec3d.ZERO);
            Abyss.Data a = Abyss.get(p);
            a.safe = at;
            a.safeYaw = 180;
            a.falling = false;
            Abyss.send(p);
            Path.done(p, Path.HALL);
            Lore.say(p, Lore.Line.HALL);
            p.sendMessage(g.title().copy().withColor(0xFFD98A), true);
        });
        return true;
    }

    /** Щотіка для кожного, хто на спільному острові. */
    static void within(ServerPlayerEntity p, ShadowData d, Abyss.Data a) {
        if (p.age % 10 != 0 || !home(p)) return;
        Group g = of(p);
        ServerWorld w = p.getServerWorld();
        int[] o = LairLand.origin(g.plot);
        int shades = g.shades;
        for (int i = 0; i < Lair.SHADES.length; i++) if (Lair.SHADES[i].in(d.path)) shades |= 1 << i;
        if (shades != g.shades) {
            g.shades = shades;
            save(p.getServer());
        }
        g.member(p.getUuid()).look(p);
        if (g.fire == null || g.fire.isRemoved()) {
            g.fire = new Bonfire(ModEntities.BONFIRE, w);
            g.fire.refreshPositionAndAngles(o[0] + 0.5, HallLand.TOP, o[1] + 0.5, 0, 0);
            fire(p.getServer(), g);
            w.spawnEntity(g.fire);
        } else fire(p.getServer(), g);
        if (!g.growing && g.stage < g.earned() && w.getTime() > a.busyUntil + 30) rise(w, g, o);
        long day = Rifts.day(p.getServer().getOverworld());
        if (!g.growing && g.fruit != day && p.isOnGround()) {
            g.fruit = day;
            save(p.getServer());
            share(w, p, g, o);
        }
    }

    private static void fire(MinecraftServer server, Group g) {
        NbtCompound n = new NbtCompound();
        NbtList list = new NbtList();
        for (Member m : g.members) if (server.getPlayerManager().getPlayer(m.id) == null) list.add(m.nbt());
        n.put("away", list);
        n.putString("name", g.name);
        g.fire.tell(g.stage, g.shades, g.warmth(), g.banner, n);
    }

    /** Чиї тіні сидять біля вогню замість них самих: для перевірки. */
    public static int seated(Group g) {
        return g.fire == null ? 0 : g.fire.folk().getList("away", NbtElement.COMPOUND_TYPE).size();
    }

    private static void rise(ServerWorld w, Group g, int[] o) {
        g.growing = true;
        int next = g.stage + 1;
        List<int[]> list = HallLand.grow(next);
        for (ServerPlayerEntity p : online(w.getServer(), g)) p.sendMessage(Text.translatable("commune.shadowself.grows." + next).withColor(0xFFD98A), false);
        w.playSound(null, o[0], HallLand.TOP, o[1], ModSounds.TURTLE, SoundCategory.AMBIENT, 3, 0.6f);
        int[] at = {0};
        int step = Math.max(140, list.size() / 80);
        ShadowTasks.run(t -> {
            if (t < 20) return true;
            for (int i = 0; i < step && at[0] < list.size(); i++) {
                int[] b = list.get(at[0]++);
                Lair.lay(w, o, b);
                if (i % 45 == 0) w.spawnParticles(i % 2 == 0 ? ModParticles.EMBER : ModParticles.RISE, o[0] + b[0] + 0.5, b[1] + 1.2, o[1] + b[2] + 0.5, 2, 0.4, 0.2, 0.4, 0.02);
            }
            if (t % 12 == 0) w.playSound(null, o[0], HallLand.TOP, o[1], SoundEvents.BLOCK_ROOTED_DIRT_PLACE, SoundCategory.BLOCKS, 1.4f, 0.6f);
            if (at[0] < list.size()) return true;
            g.stage = Math.max(g.stage, next);
            g.growing = false;
            save(w.getServer());
            if (next >= HallLand.STAGES) for (ServerPlayerEntity p : online(w.getServer(), g)) Path.done(p, Path.COMMUNE_FULL);
            return false;
        });
    }

    /** Раз на день вогонь ділиться з громадою тим, що в ньому визріло. */
    private static void share(ServerWorld w, ServerPlayerEntity p, Group g, int[] o) {
        List<Item> gifts = new ArrayList<>();
        for (int i = 0; i < 1 + g.stage + g.members.size(); i++) gifts.add(ModItems.ESSENCE);
        for (int i = 0; i < g.stage / 2; i++) gifts.add(ModItems.DARK_MATTER);
        if (g.stage >= 5) gifts.add(ModItems.CORE);
        ShadowLogic.say(p, "commune_fruit");
        ShadowTasks.run(t -> {
            if (t < 50 || t % 6 != 0) return true;
            int i = (t - 50) / 6;
            if (i >= gifts.size()) return false;
            double c = i * 2.4 + 0.7;
            ItemEntity e = new ItemEntity(w, o[0] + 0.5, HallLand.TOP + 2.2, o[1] + 0.5, new ItemStack(gifts.get(i)), Math.cos(c) * 0.21, 0.36, Math.sin(c) * 0.21);
            e.setToDefaultPickupDelay();
            w.spawnEntity(e);
            w.spawnParticles(ModParticles.EMBER, o[0] + 0.5, HallLand.TOP + 2, o[1] + 0.5, 6, 0.2, 0.2, 0.2, 0.04);
            w.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.BLOCKS, 0.5f, 1.2f + i * 0.05f);
            return true;
        });
    }

    /** Торкнувся вогнища: прапором, ім'ям, жариною чи просто рукою. */
    static void touch(ServerPlayerEntity p, ItemStack s) {
        Group g = of(p);
        if (g == null || !home(p)) {
            ShadowLogic.say(p, "commune_foreign");
            return;
        }
        if (s.getItem() instanceof BannerItem) {
            ItemStack old = g.banner;
            g.banner = s.copyWithCount(1);
            s.decrementUnlessCreative(1, p);
            if (!old.isEmpty()) p.getInventory().offerOrDrop(old);
            save(p.getServer());
            fire(p.getServer(), g);
            int[] o = LairLand.origin(g.plot);
            p.getServerWorld().playSound(null, o[0] + HallLand.MAST[0], HallLand.TOP + 6, o[1] + HallLand.MAST[1], SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.BLOCKS, 1.4f, 0.6f);
            for (ServerPlayerEntity q : online(p.getServer(), g)) q.sendMessage(Text.translatable("commune.shadowself.banner", p.getName()).withColor(0xFFD98A), false);
            Path.done(p, Path.BANNER);
            return;
        }
        if (s.isOf(Items.NAME_TAG) && s.contains(net.minecraft.component.DataComponentTypes.CUSTOM_NAME)) {
            if (name(p, s.getName().getString())) s.decrementUnlessCreative(1, p);
            return;
        }
        if (s.isOf(EMBER)) {
            call(p);
            return;
        }
        tell(p);
    }

    /** Усе про громаду рядками в чаті. */
    static boolean tell(ServerPlayerEntity p) {
        Group g = of(p);
        if (g == null) return none(p);
        int s = g.earned();
        p.sendMessage(Text.literal("· ").append(g.title()).append(" ·").withColor(0xFFD98A), false);
        p.sendMessage((s >= HallLand.STAGES ? Text.translatable("commune.shadowself.info.full", g.heat) : Text.translatable("commune.shadowself.info.heat", s, g.heat, HEAT[s])).withColor(0xFFC890), false);
        for (int i = 1; i <= s; i++) p.sendMessage(Text.literal(" • ").append(Text.translatable("commune.shadowself.perk." + i)).withColor(0xCDBBEE), false);
        for (Member m : g.members) {
            boolean here = p.getServer().getPlayerManager().getPlayer(m.id) != null;
            p.sendMessage(Text.translatable("commune.shadowself.info.member", m.name, m.gave).withColor(here ? 0xF0E4FF : 0x8C7CB0), false);
        }
        p.sendMessage(Plea.button("call", "/commune call", 0xFFD98A).append(" ").append(Plea.button("leave", "/commune leave", 0xE8A0A8)), false);
        return true;
    }

    // ---- Лави ----

    /** Сісти на лаву: спільну біля вогню чи в палаті. */
    private static boolean sit(ServerPlayerEntity p, BlockPos pos) {
        if (p.isSneaking() || p.hasVehicle() || at(LairLand.plot(pos.getX(), pos.getZ())) == null) return false;
        var state = p.getWorld().getBlockState(pos);
        if (!(state.getBlock() instanceof net.minecraft.block.SlabBlock) || state.get(net.minecraft.block.SlabBlock.TYPE) != net.minecraft.block.enums.SlabType.BOTTOM || !p.getWorld().getBlockState(pos.up()).isAir()) return false;
        if (p.squaredDistanceTo(Vec3d.ofCenter(pos)) > 9 || !p.getWorld().getEntitiesByClass(Perch.class, new net.minecraft.util.math.Box(pos).expand(0.1), Entity::hasPassengers).isEmpty()) return false;
        Perch s = new Perch(ModEntities.PERCH, p.getWorld());
        s.setPosition(pos.getX() + 0.5, pos.getY() + 0.42, pos.getZ() + 0.5);
        p.getWorld().spawnEntity(s);
        p.startRiding(s, true);
        return true;
    }

    /** Для перевірки: ніби назбирали стільки тепла. */
    public static void heat(ServerPlayerEntity p, int heat) {
        Group g = of(p);
        if (g == null) return;
        g.heat = heat;
        save(p.getServer());
    }
}
