package ua.shadowself;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Безіменний. Ходить у ніч, коли зникли всі підписи, і питає, як тебе звати. Скажеш у чаті правду, і далі під твоїм ім'ям ходитиме він.
 * Збрешеш - стане тим, ким назвеш. Промовчиш - спитає ще двічі й піде.
 */
public class Nameless extends HostileEntity {
    /** Іде до тебе; питає й чекає; став тобою; стоїть вдоволений і йде геть. */
    public static final int COMES = 0, ASKS = 1, YOU = 2, GLAD = 3;
    /** Випад; дзиґа; б'є там, де ти щойно був; зашморг - ті самі числа, що й у client/Blank. */
    public static final int LUNGE = 0, SPIN = 1, ECHO = 2, CALL = 3;
    private static final int[] WARN = {17, 20, 18, 22};
    private static final int WAIT = 20 * 17;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(Nameless.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Nameless.class, TrackedDataHandlerRegistry.INTEGER), TRICK = DataTracker.registerData(Nameless.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Optional<UUID>> WHO = DataTracker.registerData(Nameless.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<String> NAME = DataTracker.registerData(Nameless.class, TrackedDataHandlerRegistry.STRING);

    /** Ім'я на нитці: пов'яжи на моба, і він до світанку твій. */
    public static final Item THREAD = Registry.register(Registries.ITEM, ShadowSelf.id("name_thread"), new Thread(new Item.Settings().maxDamage(3).rarity(Rarity.EPIC)));
    /** Кого назвали ниткою: чий він і доки. */
    private static final Map<UUID, Tied> TIED = new HashMap<>();

    private record Tied(UUID owner, int until) {
    }

    private static boolean told;
    private static int next;

    private final Wits.Mind mind = new Wits.Mind(this);
    private final Deque<Vec3d> trail = new ArrayDeque<>();
    private int inState, asked, rest = 30, chain, idle, lines;
    private boolean winded;
    private UUID to;
    private ServerPlayerEntity prey;
    private Vec3d mark = Vec3d.ZERO;

    public Nameless(EntityType<? extends Nameless> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 30;
        if (!world.isClient) Sense.wary(this);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 80).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.3).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            hears(sender, message.getSignedContent());
            return true;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            if (TIED.isEmpty() || !(source.getAttacker() instanceof MobEntity by)) return true;
            Tied t = TIED.get(by.getUuid());
            return t == null || !e.getUuid().equals(t.owner) && !(e instanceof ShadowEntity);
        });
    }

    static void clear() {
        TIED.clear();
        told = false;
        next = 0;
    }

    public static Nameless create(ServerWorld w, Vec3d at, ServerPlayerEntity to) {
        Nameless n = new Nameless(ModEntities.NAMELESS, w);
        n.to = to.getUuid();
        n.refreshPositionAndAngles(at.x, at.y, at.z, Fauna.bearing(to.getX() - at.x, to.getZ() - at.z), 0);
        n.bodyYaw = n.headYaw = n.getYaw();
        w.spawnEntity(n);
        return n;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STATE, 0);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(WHO, Optional.empty());
        b.add(NAME, "");
    }

    @Override
    protected void initGoals() {
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    private void state(int s) {
        inState = 0;
        dataTracker.set(STATE, s);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public int trick() {
        return dataTracker.get(TRICK);
    }

    /** Чиє на ньому обличчя; null - нічиє. */
    public UUID who() {
        return dataTracker.get(WHO).orElse(null);
    }

    public String name() {
        return dataTracker.get(NAME);
    }

    public String plot() {
        return "state " + state() + " t" + inState + " asked " + asked + " name \"" + name() + "\" trick " + trick() + " warn " + windup() + " rest " + rest + " hp " + Math.round(getHealth());
    }

    // ---- Ніч ----

    static void tick(MinecraftServer server) {
        ServerWorld w = server.getOverworld();
        long tod = w.getTimeOfDay() % 24000;
        ties(server);
        if (!Omen.NAMES.on(w) || tod < 13000 || tod > 23400) {
            if (told) ends(w);
            Omen.NAMES.stop(server);
            if (server.getTicks() % 100 == 67 && !Wonder.off && w.getTimeOfDay() / 24000 >= 6 && Omen.NAMES.since(server) >= 13 && tod > 13600 && tod < 15800 && !Omen.MOON.on(w) && w.getDifficulty() != Difficulty.PEACEFUL && !w.getPlayers().isEmpty() && Wonder.may(w.getPlayers().get(0)) && w.random.nextInt(90) == 0) Omen.NAMES.begin(server);
            return;
        }
        if (!told) {
            told = true;
            next = server.getTicks() + 260;
            for (ServerPlayerEntity p : w.getPlayers()) {
                ShadowLogic.say(p, "names");
                p.playSoundToPlayer(SoundEvents.AMBIENT_CAVE.value(), SoundCategory.AMBIENT, 1, 0.6f);
                if (!p.isSpectator()) {
                    Lore.open(p, Lore.Page.NAMELESS);
                    Lore.say(p, Lore.Line.NAMELESS);
                }
            }
        }
        if (server.getTicks() < next) return;
        next = server.getTicks() + 200;
        for (ServerPlayerEntity p : w.getPlayers()) { // до кожного свій, але не більше одного
            ShadowData d = ShadowData.get(p);
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || d.level < 6 || d.fighting() || d.dueling() || d.has(ShadowData.SPIRIT | ShadowData.INSIDE) || p.getCommandTags().contains("shadowself_asked")) continue;
            if (!w.getEntitiesByClass(Nameless.class, p.getBoundingBox().expand(64), e -> p.getUuid().equals(e.to)).isEmpty()) continue;
            Vec3d at = place(w, p);
            if (at == null) continue;
            p.addCommandTag("shadowself_asked");
            create(w, at, p);
        }
    }

    private static Vec3d place(ServerWorld w, ServerPlayerEntity p) {
        for (int i = 0; i < 16; i++) {
            double a = Math.toRadians(p.getYaw() + 120 + p.getRandom().nextInt(120)), r = 15 + p.getRandom().nextInt(7);
            Vec3d at = Skills.ground(w, p.getPos().add(-Math.sin(a) * r, 5, Math.cos(a) * r));
            if (Math.abs(at.y - p.getY()) < 8 && Sense.safe(w, at) && w.isSpaceEmpty(ModEntities.NAMELESS.getDimensions().getBoxAt(at))) return at;
        }
        return null;
    }

    private static void ends(ServerWorld w) {
        told = false;
        for (ServerPlayerEntity p : w.getServer().getPlayerManager().getPlayerList()) {
            boolean met = p.removeCommandTag("shadowself_asked");
            ShadowLogic.say(p, "names_over");
            if (met) ShadowLogic.task(p, "names", 0.1f);
        }
    }

    /** Названі ниткою: б'ють того, хто проти тебе, і не чіпають тебе. */
    private static void ties(MinecraftServer server) {
        if (TIED.isEmpty() || server.getTicks() % 10 != 0) return;
        for (Map.Entry<UUID, Tied> t : new ArrayList<>(TIED.entrySet())) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(t.getValue().owner);
            MobEntity m = p != null && p.getServerWorld().getEntity(t.getKey()) instanceof MobEntity e && e.isAlive() ? e : null;
            if (m == null || server.getTicks() > t.getValue().until) {
                TIED.remove(t.getKey());
                if (m != null) {
                    m.setCustomName(null);
                    m.setTarget(null);
                    ShadowLogic.say(p, "thread_end");
                }
                continue;
            }
            LivingEntity foe = null;
            for (LivingEntity e : ShadowLogic.enemies(p, m.getPos(), 14)) if (e != m && !TIED.containsKey(e.getUuid()) && (foe == null || e.squaredDistanceTo(m) < foe.squaredDistanceTo(m))) foe = e;
            if (m.getTarget() == null || m.getTarget() == p || !m.getTarget().isAlive() || TIED.containsKey(m.getTarget().getUuid())) m.setTarget(foe);
            if (foe == null && m.squaredDistanceTo(p) > 30) m.getNavigation().startMovingTo(p, 1.15);
        }
    }

    public static boolean tied(Entity e) {
        return TIED.containsKey(e.getUuid());
    }

    // ---- Розмова ----

    private static void hears(ServerPlayerEntity p, String said) {
        for (Nameless n : p.getServerWorld().getEntitiesByClass(Nameless.class, p.getBoundingBox().expand(24), e -> e.isAlive() && e.state() == ASKS)) if (p.getUuid().equals(n.to)) {
            ShadowTasks.run(t -> {
                if (t < 14) return true;
                if (n.isAlive() && n.state() == ASKS && !p.isRemoved()) n.answer(p, said);
                return false;
            });
            return;
        }
    }

    private static String plain(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_ ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Що сказали: правду, чуже ім'я, ім'я звіра чи просто щось. */
    void answer(ServerPlayerEntity p, String said) {
        String s = plain(said), own = plain(p.getGameProfile().getName());
        if (s.isEmpty()) return;
        if ((" " + s + " ").contains(" " + own + " ") || s.contains(own) && own.length() > 3) {
            takes(p);
            return;
        }
        ServerPlayerEntity other = null;
        for (ServerPlayerEntity q : p.getServer().getPlayerManager().getPlayerList()) if (q != p && s.contains(plain(q.getGameProfile().getName()))) other = q;
        if (other != null && other.getWorld() == getWorld()) { // назвав друга: до нього й піде
            tells(p, "nameless_friend", other.getGameProfile().getName());
            Path.done(p, Path.NAMES_LIE);
            Vec3d at = place((ServerWorld) getWorld(), other);
            if (at != null) {
                ShadowLogic.puff(this, 14);
                refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
                to = other.getUuid();
                takes(other);
                return;
            }
        }
        for (String w : s.split(" ")) {
            EntityType<?> t = beast(w);
            if (t == null) continue;
            Entity e = t.create(getWorld());
            if (!(e instanceof MobEntity m)) continue;
            m.refreshPositionAndAngles(getX(), getY(), getZ(), getYaw(), 0);
            m.setCustomName(Text.literal(w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1)));
            m.setPersistent();
            getWorld().spawnEntity(m);
            ShadowLogic.puff(this, 24);
            tells(p, "nameless_beast", m.getCustomName());
            gift(p);
            Path.done(p, Path.NAMES_LIE);
            discard();
            return;
        }
        String name = said.trim();
        if (name.length() > 24) name = name.substring(0, 24);
        dataTracker.set(NAME, name);
        state(GLAD);
        tells(p, "nameless_glad", name, name);
        gift(p);
        Path.done(p, Path.NAMES_LIE);
        playSound(SoundEvents.ENTITY_VILLAGER_YES, 1, 0.5f);
    }

    /** Звірі, яких можна назвати хоч українською, хоч англійською. */
    private static EntityType<?> beast(String w) {
        EntityType<?> t = switch (w) {
            case "свиня", "паця", "порося" -> EntityType.PIG;
            case "корова", "теля" -> EntityType.COW;
            case "вівця", "баран", "ягня" -> EntityType.SHEEP;
            case "курка", "курча", "півень" -> EntityType.CHICKEN;
            case "кінь", "коник", "лошак" -> EntityType.HORSE;
            case "вовк", "собака", "пес", "песик" -> EntityType.WOLF;
            case "кіт", "кішка", "котик" -> EntityType.CAT;
            case "лис", "лисиця" -> EntityType.FOX;
            case "жаба" -> EntityType.FROG;
            case "заєць", "кролик", "зайчик" -> EntityType.RABBIT;
            case "коза", "цап" -> EntityType.GOAT;
            case "осел", "віслюк" -> EntityType.DONKEY;
            case "бджола" -> EntityType.BEE;
            case "черепаха" -> EntityType.TURTLE;
            case "папуга" -> EntityType.PARROT;
            case "ведмідь" -> EntityType.POLAR_BEAR;
            case "панда" -> EntityType.PANDA;
            case "лама" -> EntityType.LLAMA;
            case "верблюд" -> EntityType.CAMEL;
            default -> null;
        };
        if (t != null) return t;
        if (!w.matches("[a-z_]{3,20}")) return null;
        t = Registries.ENTITY_TYPE.getOrEmpty(net.minecraft.util.Identifier.ofVanilla(w)).orElse(null);
        return t != null && (t.getSpawnGroup() == net.minecraft.entity.SpawnGroup.CREATURE || t == EntityType.CAT) ? t : null;
    }

    private void tells(ServerPlayerEntity p, String key, Object... args) {
        p.sendMessage(Text.translatable("msg.shadowself." + key, args).withColor(0xC9C2D8), false);
    }

    private void gift(ServerPlayerEntity p) {
        ItemStack[] all = {new ItemStack(Items.NAME_TAG), new ItemStack(Items.EMERALD, 3 + random.nextInt(4)), new ItemStack(ModItems.ESSENCE, 3)};
        for (ItemStack s : all) dropStack(s);
    }

    /** Сказав правду. Тепер ти - це він. */
    public void takes(ServerPlayerEntity p) {
        prey = p;
        dataTracker.set(WHO, Optional.of(p.getUuid()));
        dataTracker.set(NAME, p.getGameProfile().getName());
        ShadowData d = ShadowData.get(p);
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(60 + d.level * 2.6);
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(5.2 + d.level * 0.13);
        setHealth(getMaxHealth());
        Rules.harden(this, (ServerWorld) getWorld());
        ItemStack hand = p.getMainHandStack().copy();
        if (hand.isEmpty()) hand = new ItemStack(Items.IRON_SWORD);
        equipStack(EquipmentSlot.MAINHAND, hand);
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) equipStack(s, p.getEquippedStack(s).copy());
        for (EquipmentSlot s : EquipmentSlot.values()) setEquipmentDropChance(s, 0);
        state(YOU);
        rest = 46;
        lines = 0;
        ShadowLogic.say(p, "nameless_took");
        playSound(SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.2f, 0.6f);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1, 0), 1.8f, 0, 16));
        speaks(0);
    }

    /** Пише в чат від твого імені. */
    private void speaks(int line) {
        Text t = Text.translatable("chat.type.text", name(), Text.translatable("nameless.shadowself." + line));
        for (ServerPlayerEntity q : ((ServerWorld) getWorld()).getServer().getPlayerManager().getPlayerList()) q.sendMessage(t, false);
    }

    /** Чиє ім'я зараз украдено. */
    public static boolean robbed(ServerPlayerEntity p) {
        return !p.getServerWorld().getEntitiesByClass(Nameless.class, p.getBoundingBox().expand(120), e -> e.isAlive() && e.state() == YOU && p.getUuid().equals(e.who())).isEmpty();
    }

    // ---- Думки ----

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        inState++;
        ServerPlayerEntity p = to == null ? null : w.getServer().getPlayerManager().getPlayer(to);
        boolean gone = p == null || p.getWorld() != w || p.isSpectator() || p.squaredDistanceTo(this) > 70 * 70;
        idle = gone ? idle + 1 : 0;
        if (idle > 200 || w.isDay() && state() != YOU && age > 200) {
            ShadowLogic.puff(this, 16);
            discard();
            return;
        }
        if (gone) return;
        switch (state()) {
            case COMES -> {
                getLookControl().lookAt(p, 30, 30);
                double far = distanceTo(p);
                if (far > 3.4) {
                    if (age % 8 == 0) getNavigation().startMovingTo(p, far > 9 ? 1.05 : 0.62);
                    if (inState % 120 == 119 && far > 6) { // застряг: вигулькне ближче
                        Vec3d at = Skills.ground(w, p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180).multiply(5)).add(0, 1.5, 0));
                        if (Math.abs(at.y - p.getY()) < 3 && Sense.safe(w, at)) refreshPositionAndAngles(at.x, at.y, at.z, getYaw(), 0);
                    }
                    return;
                }
                getNavigation().stop();
                state(ASKS);
                asked = 1;
                ask(p);
            }
            case ASKS -> {
                getNavigation().stop();
                getLookControl().lookAt(p, 40, 40);
                face(p.getPos(), 20);
                if (distanceTo(p) > 11) { // відійшов: піде слідом і спитає ще раз
                    asked--;
                    state(COMES);
                    return;
                }
                if (inState < WAIT) return;
                if (asked >= 3) {
                    tells(p, "nameless_silent");
                    ShadowLogic.say(p, "nameless_leave");
                    Path.done(p, Path.NAMES);
                    gift(p);
                    ShadowLogic.puff(this, 20);
                    discard();
                    return;
                }
                asked++;
                inState = 0;
                ask(p);
            }
            case GLAD -> {
                getLookControl().lookAt(p, 40, 40);
                if (inState > 110 && age % 10 == 0) getNavigation().startMovingTo(getX() + (getX() - p.getX()) * 3, getY(), getZ() + (getZ() - p.getZ()) * 3, 0.8);
                if (inState > 300) {
                    ShadowLogic.puff(this, 14);
                    discard();
                }
            }
            default -> fights(w, p);
        }
    }

    private void ask(ServerPlayerEntity p) {
        tells(p, "nameless_ask" + Math.max(1, asked));
        if (asked == 1) ShadowLogic.say(p, "nameless_hint");
        playSound(SoundEvents.ENTITY_ENDERMAN_AMBIENT, 0.7f, 0.5f);
        playSound(ModSounds.CHARGE, 0.4f, 0.5f);
    }

    private void face(Vec3d at, float most) {
        float yaw = MathHelper.stepUnwrappedAngleTowards(bodyYaw, Fauna.bearing(at.x - getX(), at.z - getZ()), most);
        setYaw(yaw);
        bodyYaw = headYaw = yaw;
    }

    private void fights(ServerWorld w, ServerPlayerEntity p) {
        mind.tick();
        prey = p;
        if (!p.isAlive() || p.isCreative()) return;
        if (age % 6 == 0) {
            trail.addLast(Skills.ground(w, p.getPos().add(0, 0.4, 0)));
            if (trail.size() > 9) trail.removeFirst();
        }
        if (inState % 260 == 200) speaks(1 + lines++ % 6);
        double far = p.getPos().subtract(getPos()).horizontalLength();
        getLookControl().lookAt(p, 50, 50);
        if (windup() > 0) {
            getNavigation().stop();
            int n = windup() - 1;
            dataTracker.set(WINDUP, n);
            if (n > 5) {
                face(p.getPos(), 24);
                mark = mind.aim(p, 6);
            }
            if (n > 0) return;
            strike(w);
            mind.learns();
            mind.next();
            if (chain > 0) chain--;
            return;
        }
        if (rest > 0) rest--;
        if (chain == 0 && winded) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = Math.max(rest, 44);
        }
        if (rest <= 0 && far < 13 && Math.abs(p.getY() - getY()) < 3.5) {
            List<Integer> can = new ArrayList<>();
            if (far < 8) can.add(LUNGE);
            if (far < 4.4) can.add(SPIN);
            if (trail.size() > 5) can.add(ECHO);
            if (Wits.level(this) > 0) can.add(CALL);
            if (!can.isEmpty()) {
                int t = Sense.taste(mind, can, random);
                if (chain == 0 && random.nextFloat() < Wits.eager(this, 0.1f)) {
                    chain = 2 + random.nextInt(2);
                    winded = true;
                    mind.opens(chain);
                }
                start(t);
                return;
            }
        }
        if (age % 6 != 0) return;
        Vec3d out = getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize().rotateY((age / 60) % 2 == 0 ? 0.6f : -0.6f);
        Vec3d at = p.getPos().add(out.multiply(rest > 18 ? 4.6 : 2.2));
        getNavigation().startMovingTo(at.x, p.getY(), at.z, rest > 18 ? 1.05 : 1.35);
    }

    public void wish(int t) {
        chain = 0;
        winded = false;
        rest = 0;
        if (prey == null && to != null) prey = (ServerPlayerEntity) getWorld().getPlayerByUuid(to);
        start(t);
    }

    /** Для перевірки: уже дочекався. */
    public void hurry() {
        inState += WAIT;
    }

    public void still(int ticks) {
        rest = ticks;
        chain = 0;
    }

    private void start(int t) {
        if (prey == null) return;
        mind.eyes(prey);
        mind.tries(t);
        face(prey.getPos(), 360);
        mark = prey.getPos();
        dataTracker.set(TRICK, t);
        dataTracker.set(WINDUP, Math.max(11, Math.round(WARN[t] * (chain > 0 && winded ? 0.82f : 1))));
        playSound(SoundEvents.ENTITY_PLAYER_BREATH, 1, 0.7f);
    }

    private void strike(ServerWorld w) {
        rest = Wits.rest(this, chain > 0 ? 7 : 36);
        switch (trick()) {
            case LUNGE -> { // крізь тебе, а не до тебе
                Vec3d from = getPos(), dir = mark.subtract(from).multiply(1, 0, 1).normalize();
                double go = Math.min(8, mark.subtract(from).horizontalLength() + 2.6);
                Vec3d end = from;
                for (double s = 0.5; s <= go; s += 0.5) {
                    Vec3d at = Skills.ground(w, from.add(dir.multiply(s)).add(0, 1.2, 0));
                    if (Math.abs(at.y - end.y) > 1.3 || !w.isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at))) break;
                    end = at;
                }
                ShadowLogic.sound(this, ModSounds.SWING, 1.4f);
                ShadowLogic.fx(this, Net.Fx.on(Net.FX_TRAIL, this, 1.4f, 0, 14));
                double len = end.subtract(from).horizontalLength();
                for (ServerPlayerEntity p : Blows.prey(w, from, 12)) {
                    Vec3d t = p.getPos().subtract(from).multiply(1, 0, 1);
                    double along = t.dotProduct(dir);
                    if (along > -0.4 && along < len + 0.9 && t.subtract(dir.multiply(along)).length() < 1.05 && Math.abs(p.getY() - getY()) < 2) hurts(p, 1.1f, 0.3);
                }
                refreshPositionAndAngles(end.x, end.y, end.z, getYaw(), 0);
                swingHand(Hand.MAIN_HAND);
            }
            case SPIN -> {
                swingHand(Hand.MAIN_HAND);
                ShadowLogic.sound(this, ModSounds.WHOOSH, 1);
                Blows.quake(this, getPos(), 5.2f, 13, 0, e -> hurts((ServerPlayerEntity) e, 0.9f, 0.8));
            }
            case ECHO -> { // удари там, де ти щойно стояв, один по одному
                List<Vec3d> all = new ArrayList<>(trail);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive()) return false;
                    if (t % 3 != 0) return true;
                    int i = t / 3;
                    if (i >= all.size()) return false;
                    Blows.burst(this, all.get(i), 1.05f, 12, 0, e -> hurts((ServerPlayerEntity) e, 0.8f, 0.2));
                    return true;
                });
            }
            default -> Blows.noose(this, mark, 6.4f, Fauna.bearing(mark.x - getX(), mark.z - getZ()) + (random.nextBoolean() ? 90 : -90), 150, 16, 20, 0xE8E0F4, e -> hurts((ServerPlayerEntity) e, 1, 0));
        }
    }

    private void hurts(ServerPlayerEntity p, float part, double knock) {
        if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * part) && knock > 0) p.takeKnockback(knock, getX() - p.getX(), getZ() - p.getZ());
    }

    /** Безіменного не вдариш: нема кого. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (state() == YOU) return super.damage(source, mind.hurts(amount));
        if (source.getAttacker() instanceof ServerPlayerEntity p) {
            ShadowLogic.puff(this, 4);
            playSound(SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE, 1, 0.5f);
            if (age % 20 < 10) ShadowLogic.say(p, "nameless_nobody");
        }
        return false;
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (state() == ASKS && player instanceof ServerPlayerEntity p && hand == Hand.MAIN_HAND) ShadowLogic.say(p, "nameless_hint");
        return ActionResult.PASS;
    }

    // ---- Дрібниці ----

    @Override
    protected void dropLoot(DamageSource source, boolean byPlayer) {
        super.dropLoot(source, byPlayer);
        if (state() != YOU) return;
        ServerPlayerEntity p = who() == null ? null : getServer().getPlayerManager().getPlayer(who());
        if (p != null) {
            ShadowLogic.say(p, "nameless_dead");
            Path.done(p, Path.NAMES_BACK);
            ShadowLogic.task(p, "nameless", 0.25f);
        }
        dropStack(new ItemStack(THREAD));
        dropStack(new ItemStack(ModItems.ESSENCE, 4 + random.nextInt(3)));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_PLAYER_DEATH;
    }

    @Override
    public boolean canImmediatelyDespawn(double far) {
        return false;
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return target instanceof PlayerEntity && super.canTarget(target);
    }

    // ---- Вигляд ----

    /** Замах, удар, наскільки вже став тобою, нахил голови, коли питає. */
    private final float[] mood = new float[4], lastMood = new float[4];
    private int was, blow = 99;

    public float mood(int i, float delta) {
        return MathHelper.lerp(delta, lastMood[i], mood[i]);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        System.arraycopy(mood, 0, lastMood, 0, mood.length);
        int n = windup();
        if (was > 0 && n == 0) blow = 0;
        else if (blow < 99) blow++;
        was = n;
        mood[0] += ((n > 0 ? 1 : 0) - mood[0]) * (n > 0 ? 0.24f : 0.7f);
        mood[1] += ((blow < 7 ? 1 : 0) - mood[1]) * (blow < 7 ? 0.7f : 0.25f);
        mood[2] += ((state() == YOU ? 1 : 0) - mood[2]) * 0.09f;
        mood[3] += ((state() == ASKS ? 1 : 0) - mood[3]) * 0.1f;
    }

    // ---- Нитка ----

    private static final class Thread extends Item {
        Thread(Settings s) {
            super(s);
        }

        @Override
        public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity e, Hand hand) {
            if (!(e instanceof MobEntity m) || m instanceof ShadowEntity || m instanceof Nameless || m.getMaxHealth() > 120) return ActionResult.PASS;
            if (!(user instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
            TIED.put(m.getUuid(), new Tied(p.getUuid(), p.getServer().getTicks() + 20 * 180));
            m.setCustomName(p.getDisplayName().copy());
            m.setTarget(null);
            m.setPersistent();
            ShadowLogic.say(p, "thread_tied");
            ShadowLogic.fx(m, Net.Fx.at(Net.FX_RING, m.getPos(), 2, 0, 14));
            m.playSound(SoundEvents.ENTITY_LEASH_KNOT_PLACE, 1, 0.8f);
            p.getStackInHand(hand).damage(1, p, LivingEntity.getSlotForHand(hand));
            return ActionResult.SUCCESS;
        }

        @Override
        public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tooltip, TooltipType type) {
            Curios.words(tooltip, "name_thread");
        }
    }
}
