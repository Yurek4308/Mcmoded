package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Лігво: власний острів у Безодні. Росте разом із тінню, на ньому стоять тіні переможених і зброя, а довкола живуть ті, з ким подружився.
 */
public final class Lair {
    /** Чия тінь на якому місці, від сходу до заходу; Перша - посередині. */
    public static final Path[] SHADES = {Path.GUARDIAN, Path.WITHER, Path.REBEL, Path.FIRST, Path.LORD, Path.WARDEN, Path.DRAGON};
    private static AttachmentType<Integer> plots;

    private static final class Home {
        AbyssTurtle turtle;
        List<Entity> folk = new ArrayList<>();
        int friends = -1;
        boolean growing;
    }

    private static final Map<Integer, Home> HOMES = new HashMap<>();

    private Lair() {
    }

    static void init() {
        plots = AttachmentRegistry.createPersistent(ShadowSelf.id("lairs"), Codec.INT);
        // Плінт віддає свою зброю в руки
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand != net.minecraft.util.Hand.MAIN_HAND || world.getRegistryKey() != Abyss.WORLD || !zone(player.getX(), player.getZ())) return ActionResult.PASS;
            int plot = LairLand.plot(hit.getBlockPos().getX(), hit.getBlockPos().getZ());
            if (plot < 0 || Commune.at(plot) != null || hit.getBlockPos().getY() < LairLand.TOP || hit.getBlockPos().getY() > LairLand.TOP + 2) return ActionResult.PASS;
            int[] o = LairLand.origin(plot);
            for (int i = 0; i < LairLand.ARMS; i++) {
                int[] a = LairLand.arm(i);
                if (hit.getBlockPos().getX() != o[0] + a[0] || hit.getBlockPos().getZ() != o[1] + a[1]) continue;
                if (player instanceof ServerPlayerEntity p) ShadowLogic.action(p, Net.WEAPON + i);
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        });
    }

    static void clear() {
        HOMES.clear();
    }

    /** Наступний вільний острів: рахунок один і для власних, і для спільних. */
    static int next(ServerWorld w) {
        int n = w.getAttachedOrElse(plots, 0);
        w.setAttached(plots, n + 1);
        return n;
    }

    public static boolean zone(double x, double z) {
        return x > AbyssLand.FAR && z > -1000;
    }

    /** До якого покоління вже доросло. */
    public static int stage(ShadowData d, Abyss.Data a) {
        return a.bottom > 0 && d.level >= 40 ? 4 : d.level >= 40 ? 3 : d.level >= 30 ? 2 : 1;
    }

    private static Vec3d door(int[] o) {
        return new Vec3d(o[0] + 0.5, LairLand.TOP + 1, o[1] + 8.5);
    }

    // ---- Прийти ----

    public static boolean enter(ServerPlayerEntity p) {
        ServerWorld w = p.getServer().getWorld(Abyss.WORLD);
        if (w == null) return false;
        Abyss.Data a = Abyss.get(p);
        if (a.lair < 0) {
            a.lair = next(w);
        }
        Memories.leave(p);
        int[] o = LairLand.origin(a.lair);
        Abyss.ready(w, BlockPos.ofFloored(door(o)));
        Abyss.dive(p, () -> {
            boolean fresh = a.stage == 0;
            if (fresh) { // перше покоління стоїть уже до приходу, решта виросте на очах
                for (int[] b : LairLand.grow(1)) lay(w, o, b);
                a.stage = 1;
            }
            Vec3d at = door(o);
            if (p.hasVehicle()) p.stopRiding();
            p.teleport(w, at.x, at.y, at.z, 180, -4);
            p.setVelocity(Vec3d.ZERO);
            a.safe = at;
            a.safeYaw = 180;
            a.falling = false;
            Abyss.send(p);
            Path.done(p, Path.LAIR);
            Lore.open(p, Lore.Page.LAIR);
            Lore.say(p, Lore.Line.LAIR);
        });
        return true;
    }

    /** Кладе блок острова, але ніколи не чіпає того, що збудував гравець. */
    static void lay(ServerWorld w, int[] o, int[] b) {
        BlockPos at = new BlockPos(o[0] + b[0], b[1], o[1] + b[2]);
        AbyssMat m = AbyssMat.ALL[b[3]];
        BlockState now = w.getBlockState(at), to = AbyssGenerator.state(m);
        if (now == to) return;
        boolean wild = now.isAir() || now.isOf(Blocks.WATER) || grows(now);
        if (!wild) return;
        if (m == AbyssMat.AIR && now.isAir()) return;
        w.setBlockState(at, m == AbyssMat.WALL ? Block.postProcessState(to, w, at) : to, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }

    /** Те, що виросло саме: трава, земля, крона. Лише воно й поступається місцем. */
    private static boolean grows(BlockState s) {
        return s.isOf(AbyssBlocks.GRASS) || s.isOf(AbyssBlocks.BLOOM) || s.isOf(AbyssBlocks.STRAND) || s.isOf(AbyssBlocks.LAMP) || s.isOf(AbyssBlocks.LEAF_EMBER) || s.isOf(AbyssBlocks.LEAF_PALE) || s.isOf(AbyssBlocks.LEAF)
                || s.isOf(AbyssBlocks.TURF) || s.isOf(AbyssBlocks.SOIL) || s.isOf(AbyssBlocks.STONE) || s.isOf(AbyssBlocks.VEIN) || s.isOf(AbyssBlocks.BRICK);
    }

    // ---- Щотіка ----

    static void tick(ServerPlayerEntity p, ShadowData d, Abyss.Data a) {
        if (!zone(p.getX(), p.getZ()) || p.age % 10 != 0) return;
        ServerWorld w = p.getServerWorld();
        int plot = LairLand.plot(p.getX(), p.getZ());
        if (plot < 0 || plot != a.lair) return; // у гостях
        int[] o = LairLand.origin(plot);
        Home h = HOMES.computeIfAbsent(plot, k -> new Home());
        int shades = 0;
        for (int i = 0; i < SHADES.length; i++) if (SHADES[i].in(d.path)) shades |= 1 << i;
        if (h.turtle == null || h.turtle.isRemoved()) {
            h.turtle = new AbyssTurtle(ModEntities.TURTLE, w);
            h.turtle.refreshPositionAndAngles(o[0] + 0.5, LairLand.TOP - 1.5, o[1] + 0.5, 0, 0);
            h.turtle.tell(a.stage, shades, d.level, d.awakened, a.friends);
            w.spawnEntity(h.turtle);
        } else h.turtle.tell(a.stage, shades, d.level, d.awakened, a.friends);
        h.folk.removeIf(Entity::isRemoved);
        if (h.friends != a.friends || h.folk.isEmpty() && a.friends != 0 && p.age % 200 == 0) {
            h.friends = a.friends;
            h.folk.forEach(Entity::discard);
            h.folk = Fauna.settle(w, p, new Vec3d(o[0] + 0.5, LairLand.TOP + 1, o[1] + 0.5), LairLand.rim(a.stage));
        }
        if (!h.growing && a.stage < stage(d, a) && p.getWorld().getTime() > a.busyUntil + 30) rise(w, p, a, h, o, plot);
        long day = Rifts.day(p.getServer().getOverworld());
        if (!h.growing && a.fruit != day && p.isOnGround()) {
            a.fruit = day;
            harvest(w, p, a, o);
        }
        beside(p, d, o);
    }

    /** Нове покоління виростає просто на очах: від панцира до крони. */
    private static void rise(ServerWorld w, ServerPlayerEntity p, Abyss.Data a, Home h, int[] o, int plot) {
        h.growing = true;
        int next = a.stage + 1;
        List<int[]> list = LairLand.grow(next);
        ShadowLogic.say(p, "lair_grows");
        w.playSound(null, o[0], LairLand.TOP, o[1], ModSounds.TURTLE, SoundCategory.AMBIENT, 3, 0.7f);
        int[] at = {0};
        int step = Math.max(120, list.size() / 70);
        ShadowTasks.run(t -> {
            if (t < 20) return true;
            for (int i = 0; i < step && at[0] < list.size(); i++) {
                int[] b = list.get(at[0]++);
                lay(w, o, b);
                if (i % 40 == 0) w.spawnParticles(ModParticles.RISE, o[0] + b[0] + 0.5, b[1] + 1.2, o[1] + b[2] + 0.5, 2, 0.4, 0.2, 0.4, 0.02);
            }
            if (t % 12 == 0) w.playSound(null, o[0], LairLand.TOP, o[1], SoundEvents.BLOCK_ROOTED_DIRT_PLACE, SoundCategory.BLOCKS, 1.4f, 0.6f);
            if (at[0] < list.size()) return true;
            a.stage = Math.max(a.stage, next);
            h.growing = false;
            h.friends = -1; // громаді стало просторіше
            if (!p.isDisconnected()) Abyss.send(p);
            return false;
        });
    }

    /** Раз на день дерево ронить те, що встигло вродити. */
    private static void harvest(ServerWorld w, ServerPlayerEntity p, Abyss.Data a, int[] o) {
        List<Item> fruit = new ArrayList<>();
        for (int i = 0; i < 1 + a.stage + Integer.bitCount(a.friends) / 2; i++) fruit.add(ModItems.ESSENCE);
        if (a.stage >= 2) fruit.add(ModItems.DARK_MATTER);
        if (a.stage >= 4) fruit.add(ModItems.CORE);
        ShadowLogic.say(p, "lair_fruit");
        ShadowTasks.run(t -> {
            if (t < 40 || t % 9 != 0) return true;
            int i = (t - 40) / 9;
            if (i >= fruit.size()) return false;
            double c = i * 2.4 + 0.7, r = 2.4 + i % 3 * 0.7;
            ItemEntity e = new ItemEntity(w, o[0] + 0.5 + Math.cos(c) * r, LairLand.TOP + 5 + a.stage, o[1] + 0.5 + Math.sin(c) * r, new ItemStack(fruit.get(i)), 0, 0, 0);
            e.setToDefaultPickupDelay();
            w.spawnEntity(e);
            w.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.BLOCKS, 0.8f, 0.8f + i * 0.09f);
            return true;
        });
    }

    /** Підійшов до тіні переможеного: вона каже, хто вона й що лишила. */
    private static void beside(ServerPlayerEntity p, ShadowData d, int[] o) {
        Abyss.Data a = Abyss.get(p);
        int here = -1;
        for (int i = 0; i < SHADES.length; i++) {
            double[] s = LairLand.shade(i);
            if (Math.hypot(p.getX() - o[0] - 0.5 - s[0], p.getZ() - o[1] - 0.5 - s[1]) < 3) here = i;
        }
        if (here == a.beside) return;
        a.beside = here;
        if (here < 0) return;
        String who = SHADES[here].id();
        boolean won = SHADES[here].in(d.path);
        p.sendMessage(Text.translatable("lair.shadowself." + (won ? who : "empty"), Text.translatable("lair.shadowself." + who + ".name")).withColor(won ? 0xE4D6FF : 0x9C86C6), true);
        if (won) p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.WHISPER, SoundCategory.AMBIENT, 0.5f, 0.6f + 0.08f * here);
    }
}
