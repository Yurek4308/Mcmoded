package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.brain.Activity;
import net.minecraft.entity.ai.brain.Brain;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.Schedule;
import net.minecraft.entity.ai.brain.ScheduleBuilder;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillageGossipType;
import net.minecraft.village.VillagerProfession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Позичена тінь: селянин бере твою тінь до світанку, нічого не боїться й працює всю ніч. Ти в цей час просто людина: ні навичок, ні зброї, ні тіні під ногами.
 * Уранці вона вертається з платнею, з новим ремеслом і з тим, що бачила.
 */
public final class Lent {
    /** Кому, як звати, ремесло, його майстерність, до якого часу доби від початку світу, скількох відігнано й чи проспав господар ніч. */
    record Loan(UUID who, String name, String craft, int skill, long until, int kills, boolean slept) {
        static final Codec<Loan> CODEC = RecordCodecBuilder.create(i -> i.group(
                Uuids.CODEC.fieldOf("who").forGetter(Loan::who), Codec.STRING.fieldOf("name").forGetter(Loan::name), Codec.STRING.fieldOf("craft").forGetter(Loan::craft),
                Codec.INT.fieldOf("skill").forGetter(Loan::skill), Codec.LONG.fieldOf("until").forGetter(Loan::until), Codec.INT.optionalFieldOf("kills", 0).forGetter(Loan::kills),
                Codec.BOOL.optionalFieldOf("slept", false).forGetter(Loan::slept)).apply(i, Loan::new));

        Loan with(int kills, boolean slept) {
            return new Loan(who, name, craft, skill, until, kills, slept);
        }
    }

    /** Ремесла за ліком: біт кожного - чи тінь його вже знає. */
    public static final List<String> CRAFTS = List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith");
    private static final int DUSK = 12000, LAST = 22000, DAWN = 23900;

    private static AttachmentType<Loan> loan;
    private static AttachmentType<Integer> crafts;
    private static Schedule tireless;
    private static final Map<UUID, ShadowEntity> SHADES = new HashMap<>();

    private Lent() {
    }

    static void init() {
        loan = AttachmentRegistry.create(ShadowSelf.id("loan"), b -> b.persistent(Loan.CODEC).copyOnDeath());
        crafts = AttachmentRegistry.create(ShadowSelf.id("crafts"), b -> b.persistent(Codec.INT).copyOnDeath());
        tireless = new ScheduleBuilder(new Schedule()).withActivity(10, Activity.WORK).build();
        // Половину ударів по господареві ночі тінь бере на себе
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            if (!(e instanceof VillagerEntity v) || SHADES.isEmpty() || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            ShadowEntity s = SHADES.get(v.getUuid());
            if (s == null || s.isRemoved() || s.squaredDistanceTo(v) > 100 || v.getRandom().nextInt(4) == 0) return true;
            Vec3d from = source.getPosition() != null ? source.getPosition() : v.getPos();
            ShadowLogic.fx(v, Net.Fx.at(Net.FX_BURST, v.getPos().add(0, 1.1, 0).add(from.subtract(v.getPos()).normalize().multiply(0.5)), 1.1f, 0, 8));
            ShadowLogic.sound(v, ModSounds.SHIELD, 1.2f);
            return false;
        });
    }

    static void clear() {
        SHADES.clear();
    }

    /** Чи тінь зараз не з гравцем. */
    public static boolean away(ServerPlayerEntity p) {
        return p.getAttached(loan) != null || Debt.pays(p) || HideSeek.hides(p);
    }

    public static int crafts(ServerPlayerEntity p) {
        return p.getAttachedOrElse(crafts, 0);
    }

    private static long clock(ServerPlayerEntity p) {
        return p.getServer().getOverworld().getTimeOfDay();
    }

    // ---- Віддати ----

    static boolean lend(ServerPlayerEntity p, ShadowData d) {
        VillagerEntity v = null;
        for (VillagerEntity e : p.getServerWorld().getEntitiesByClass(VillagerEntity.class, p.getBoundingBox().expand(7), e -> e.isAlive() && p.canSee(e)))
            if (looks(p, e) && (v == null || e.squaredDistanceTo(p) < v.squaredDistanceTo(p))) v = e;
        if (v == null) {
            ShadowLogic.say(p, "lend_who");
            return false;
        }
        long now = clock(p), tod = Math.floorMod(now, 24000L);
        VillagerProfession job = v.getVillagerData().getProfession();
        String craft = Registries.VILLAGER_PROFESSION.getId(job).getPath();
        String no = tod < DUSK || tod > LAST ? "lend_day" : v.isBaby() ? "lend_baby" : job == VillagerProfession.NONE || job == VillagerProfession.NITWIT ? "lend_idle"
                : d.fighting() || d.dueling() || d.rift != null || p.hurtTime > 0 ? "lend_fight" : SHADES.containsKey(v.getUuid()) ? "lend_taken" : Debt.owes(p) ? "debt_owed" : null;
        if (no != null) {
            ShadowLogic.say(p, no);
            return false;
        }
        if (d.has(ShadowData.PUDDLE)) return false;
        give(p, d, v, craft, now - tod + DAWN);
        return true;
    }

    private static boolean looks(ServerPlayerEntity p, LivingEntity e) {
        Vec3d to = e.getPos().add(0, e.getHeight() * 0.6, 0).subtract(p.getEyePos());
        return to.lengthSquared() < 1 || to.normalize().dotProduct(p.getRotationVector()) > 0.9;
    }

    private static void give(ServerPlayerEntity p, ShadowData d, VillagerEntity v, String craft, long until) {
        if (Debt.owes(p) || HideSeek.hides(p)) return;
        ShadowLogic.dissolve(p, d);
        d.steed = null;
        for (ShadowEntity s : d.shadows) s.vanish();
        d.shadows.clear();
        p.setAttached(loan, new Loan(v.getUuid(), v.getDisplayName().getString(), craft, v.getVillagerData().getLevel(), until, 0, false));
        if (v.isSleeping()) v.wakeUp();
        flow(p, p.getPos(), v);
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.8f);
        ShadowLogic.sound(v, net.minecraft.sound.SoundEvents.ENTITY_VILLAGER_YES, 0.9f);
        d.set(ShadowData.LENT, true);
        Words.say(p, Text.translatable("lend.shadowself.go." + p.getRandom().nextInt(3)));
        p.sendMessage(Text.translatable("msg.shadowself.lend_go", v.getDisplayName()).withColor(ShadowSelf.VIOLET), false);
        Lore.open(p, Lore.Page.LENT);
    }

    /** Темний струмок землею від одного до другого. */
    private static void flow(ServerPlayerEntity p, Vec3d from, LivingEntity to) {
        ServerWorld w = p.getServerWorld();
        ShadowTasks.run(t -> {
            if (to.isRemoved() || t > 12) return false;
            Vec3d at = from.lerp(to.getPos(), t / 12.0);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, new Vec3d(at.x, Skills.ground(w, at.add(0, 1, 0)).y, at.z), 0.75f, 0, 20));
            return true;
        });
    }

    // ---- Ніч ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Loan l = p.getAttached(loan);
        boolean gone = l != null || Debt.pays(p) || HideSeek.hides(p);
        d.set(ShadowData.LENT, gone);
        if (gone && (d.active() || d.weapon >= 0)) {
            ShadowLogic.dissolve(p, d);
            d.set(ShadowData.LENT, true);
        }
        if (l == null) return;
        long now = clock(p);
        if (p.isSleeping() && p.getSleepTimer() > 60 && !l.slept) p.setAttached(loan, l = l.with(l.kills, true));
        if (now >= l.until || now < l.until - 30000) {
            home(p, d, l, true);
            return;
        }
        VillagerEntity v = p.getServerWorld().getEntity(l.who) instanceof VillagerEntity e ? e : null;
        if (p.age % 20 == 0) {
            Net.Loan m = new Net.Loan(p.getId(), v == null ? 0 : v.getId(), (int) (l.until - now), l.name);
            ServerPlayNetworking.send(p, m);
            for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
        }
        if (v == null) return; // далеко чи не завантажений: робота йде й без глядачів
        if (!v.isAlive()) {
            home(p, d, l, false);
            return;
        }
        brave(v);
        work(p, d, l, v);
    }

    /** Не спить, не боїться і не тікає. */
    private static void brave(VillagerEntity v) {
        Brain<VillagerEntity> b = v.getBrain();
        if (b.getSchedule() != tireless) b.setSchedule(tireless);
        if (v.isSleeping()) v.wakeUp();
        for (MemoryModuleType<?> m : List.of(MemoryModuleType.NEAREST_HOSTILE, MemoryModuleType.HURT_BY, MemoryModuleType.HURT_BY_ENTITY)) b.forget(m);
        if (b.hasActivity(Activity.PANIC) || b.hasActivity(Activity.REST) || b.hasActivity(Activity.HIDE)) b.doExclusively(Activity.WORK);
        if (v.age % 40 == 0) b.refreshActivities(v.getWorld().getTimeOfDay(), v.getWorld().getTime());
    }

    private static void work(ServerPlayerEntity p, ShadowData d, Loan l, VillagerEntity v) {
        ServerWorld w = p.getServerWorld();
        ShadowEntity s = SHADES.get(l.who);
        if (s == null || s.isRemoved()) {
            s = ShadowEntity.release(p, d, ShadowEntity.Mode.LENT, v.getPos());
            d.shadows.remove(s); // вона більше не твоя: до зграї не рахується
            s.refreshPositionAndAngles(v.getX(), v.getY(), v.getZ(), v.getYaw(), 0);
            s.setCustomName(Text.translatable("lend.shadowself.name", v.getDisplayName()));
            SHADES.put(l.who, s);
        }
        MobEntity foe = null;
        for (MobEntity m : w.getEntitiesByClass(MobEntity.class, v.getBoundingBox().expand(10, 5, 10), m -> m instanceof Monster && m.isAlive() && !(m instanceof Calm) && !(m instanceof RebelShadow)))
            if (foe == null || m.squaredDistanceTo(v) < foe.squaredDistanceTo(v)) foe = m;
        if (foe != null && foe.squaredDistanceTo(v) < 81) {
            Vec3d side = s.getPos().subtract(foe.getPos()).multiply(1, 0, 1);
            Vec3d at = foe.getPos().add((side.lengthSquared() < 0.05 ? new Vec3d(1, 0, 0) : side.normalize()).multiply(1.1 + foe.getWidth() * 0.5));
            s.march(at, s.getYaw(), 0.75);
            s.gaze(foe);
            if (s.rested() && s.squaredDistanceTo(foe) < 7 + foe.getWidth()) {
                s.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                s.rest(16);
                foe.damage(w.getDamageSources().mobAttack(s), 6 + d.level * 0.35f);
                foe.takeKnockback(0.7, s.getX() - foe.getX(), s.getZ() - foe.getZ());
                ShadowLogic.fx(foe, Net.Fx.at(Net.FX_CLAWS, foe.getPos().add(0, foe.getHeight() * 0.55, 0), s.getYaw(), 0, 9));
                ShadowLogic.sound(foe, ModSounds.SPLAT, 1.1f);
                if (!foe.isAlive()) p.setAttached(loan, l.with(l.kills + 1, l.slept));
            }
        } else { // стоїть за плечем, наче й справді його власна
            float yaw = v.bodyYaw;
            Vec3d at = v.getPos().add(Vec3d.fromPolar(0, yaw + 180).multiply(0.95)).add(Vec3d.fromPolar(0, yaw + 90).multiply(0.4));
            if (s.squaredDistanceTo(v) > 24 * 24) s.leap(at, yaw);
            else s.march(at, yaw, 0.6);
        }
        if (w.getTime() % 400 == 0 && v.getVillagerData().getLevel() > 0) v.playWorkSound();
        if (v.age % 60 == 0) w.spawnParticles(ModParticles.SPARK, v.getX(), v.getY() + 1.2, v.getZ(), 3, 0.3, 0.4, 0.3, 0.01);
    }

    // ---- Світанок ----

    private static void home(ServerPlayerEntity p, ShadowData d, Loan l, boolean whole) {
        p.removeAttached(loan);
        d.set(ShadowData.LENT, false);
        d.energy = d.maxEnergy() * (whole ? 1 : 0.4f);
        VillagerEntity v = p.getServerWorld().getEntity(l.who) instanceof VillagerEntity e ? e : null;
        ShadowEntity s = SHADES.remove(l.who);
        Vec3d from = s != null && !s.isRemoved() ? s.getPos() : v != null ? v.getPos() : null;
        if (s != null) s.vanish();
        if (v != null && v.isAlive()) {
            v.getBrain().setSchedule(Schedule.VILLAGER_DEFAULT);
            v.getBrain().refreshActivities(v.getWorld().getTimeOfDay(), v.getWorld().getTime());
        }
        if (from != null && from.squaredDistanceTo(p.getPos()) < 40 * 40) {
            Vec3d at = from;
            ServerWorld w = p.getServerWorld();
            ShadowTasks.run(t -> {
                if (p.isRemoved() || p.getWorld() != w || t > 14) return false;
                Vec3d q = at.lerp(p.getPos(), t / 14.0);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, new Vec3d(q.x, Skills.ground(w, q.add(0, 1, 0)).y, q.z), 0.8f, 0, 18));
                return true;
            });
        }
        Skills.after(p, 14, () -> {
            ShadowLogic.puddle(p, 1.3f, 30);
            ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.9f);
        });
        Net.Loan m = new Net.Loan(p.getId(), 0, 0, l.name);
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
        if (!whole) {
            Words.say(p, Text.translatable("lend.shadowself.dead"));
            p.sendMessage(Text.translatable("msg.shadowself.lend_dead", l.name).withColor(ShadowSelf.VIOLET), false);
            return;
        }
        List<ItemStack> pay = wage(l, p.getRandom());
        boolean near = v != null && v.squaredDistanceTo(p) < 14 * 14;
        for (ItemStack i : pay) {
            if (near) net.minecraft.entity.ai.brain.task.LookTargetUtil.give(v, i, p.getPos().add(0, 0.4, 0));
            else p.getInventory().offerOrDrop(i);
        }
        if (v != null) {
            v.restock();
            v.getGossip().startGossip(p.getUuid(), VillageGossipType.MINOR_POSITIVE, 25);
            v.getGossip().startGossip(p.getUuid(), VillageGossipType.TRADING, 10);
            v.getWorld().sendEntityStatus(v, (byte) 14);
        }
        int craft = CRAFTS.indexOf(l.craft), mask = crafts(p);
        boolean fresh = craft >= 0 && (mask >> craft & 1) == 0;
        if (fresh) p.setAttached(crafts, mask |= 1 << craft);
        ShadowLogic.task(p, "lent", (l.slept ? 0.05f : 0.09f) + Math.min(0.08f, l.kills * 0.01f) + (fresh ? 0.06f : 0));
        p.sendMessage(Text.translatable(l.slept ? "msg.shadowself.lend_slept" : "msg.shadowself.lend_back", l.name, pay.get(0).getCount(), l.kills).withColor(ShadowSelf.VIOLET), false);
        Words.say(p, craft < 0 ? Text.translatable("lend.shadowself.back") : Text.translatable("lend.shadowself.craft." + l.craft));
        Path.done(p, Path.LENT);
        if (Integer.bitCount(mask) >= 6) Path.done(p, Path.ALL_CRAFTS);
    }

    private static ItemStack of(Item i, int n) {
        return new ItemStack(i, MathHelper.clamp(n, 1, i.getMaxCount()));
    }

    /** Скільки й чим платять: смарагди всім, а решта - зі своєї майстерні. Проспав ніч - половина. */
    static List<ItemStack> wage(Loan l, net.minecraft.util.math.random.Random r) {
        int n = Math.max(1, l.skill), half = l.slept ? 2 : 1;
        List<ItemStack> all = new ArrayList<>();
        all.add(of(Items.EMERALD, (4 + 2 * n + Math.min(8, l.kills)) / half));
        switch (l.craft) {
            case "armorer" -> all.add(n >= 4 ? of(Items.DIAMOND, 2) : of(Items.IRON_INGOT, 5 + 2 * n));
            case "butcher" -> all.add(of(r.nextBoolean() ? Items.COOKED_BEEF : Items.COOKED_PORKCHOP, 8 + 3 * n));
            case "cartographer" -> all.add(n >= 3 ? of(Items.COMPASS, 1) : of(Items.PAPER, 12 + 4 * n));
            case "cleric" -> all.add(n >= 3 ? of(Items.ENDER_PEARL, n - 1) : of(Items.LAPIS_LAZULI, 6 + 3 * n));
            case "farmer" -> all.add(n >= 3 ? of(Items.GOLDEN_CARROT, 4 + 2 * n) : of(Items.BREAD, 10 + 4 * n));
            case "fisherman" -> all.add(of(r.nextBoolean() ? Items.COOKED_COD : Items.COOKED_SALMON, 8 + 3 * n));
            case "fletcher" -> all.add(n >= 4 ? of(Items.SPECTRAL_ARROW, 24) : of(Items.ARROW, 20 + 8 * n));
            case "leatherworker" -> all.add(n >= 4 ? of(Items.SADDLE, 1) : of(Items.LEATHER, 6 + 2 * n));
            case "librarian" -> all.add(n >= 3 ? of(Items.EXPERIENCE_BOTTLE, 3 + 2 * n) : of(Items.BOOK, 2 + n));
            case "mason" -> all.add(n >= 3 ? of(Items.QUARTZ_BLOCK, 8 + 4 * n) : of(Items.BRICKS, 16 + 8 * n));
            case "shepherd" -> all.add(of(r.nextBoolean() ? Items.WHITE_WOOL : Items.PURPLE_WOOL, 10 + 5 * n));
            case "toolsmith" -> all.add(n >= 4 ? of(Items.DIAMOND_PICKAXE, 1) : of(Items.IRON_PICKAXE, 1));
            case "weaponsmith" -> all.add(n >= 4 ? of(Items.DIAMOND_AXE, 1) : of(Items.IRON_INGOT, 4 + 2 * n));
            default -> {
            }
        }
        if (half == 2 && all.size() > 1 && all.get(1).getCount() > 1) all.get(1).setCount((all.get(1).getCount() + 1) / 2);
        return all;
    }

    /** Для перевірки: ніби вже світає. */
    public static void dawn(ServerPlayerEntity p) {
        Loan l = p.getAttached(loan);
        if (l != null) home(p, ShadowData.get(p), l, true);
    }

    public static ShadowEntity shade(UUID villager) {
        return SHADES.get(villager);
    }

    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(loan);
        p.removeAttached(crafts);
    }
}
