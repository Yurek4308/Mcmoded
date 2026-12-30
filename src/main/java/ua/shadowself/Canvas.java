package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.decoration.painting.PaintingVariant;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Зайди в картину. Тінь пласка, тож може пройти в полотно на стіні: порожньою рукою по картині, і ти вже маленький силует на ній.
 * Сам рівень живе на екрані гравця, а сервер береже тіло, що лишилося біля стіни, і памʼятає, яким картинам повернуто барви.
 */
public final class Canvas {
    public static final int LEVEL = 4;
    private static final int LONGEST = 20 * 60 * 6;

    private static final class Run {
        final PaintingEntity art;
        final String id;
        final int size;
        final Vec3d from;
        int age;

        Run(PaintingEntity art, String id, int size, Vec3d from) {
            this.art = art;
            this.id = id;
            this.size = size;
            this.from = from;
        }
    }

    private static final Map<UUID, Run> ON = new HashMap<>();
    /** Які картини вже з барвами і скільки разів там падав найкращого разу. */
    private static AttachmentType<Map<String, Integer>> done;

    private Canvas() {
    }

    static void init() {
        done = AttachmentRegistry.create(ShadowSelf.id("gallery"), b -> b.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath());
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(entity instanceof PaintingEntity a) || hand != Hand.MAIN_HAND || !player.getMainHandStack().isEmpty() || player.isSpectator()) return ActionResult.PASS;
            if (player instanceof ServerPlayerEntity p) enter(p, a);
            return ActionResult.SUCCESS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !inside(p) || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> show(handler.player)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> leave(handler.player));
    }

    static void clear() {
        ON.clear();
    }

    public static boolean inside(ServerPlayerEntity p) {
        return ON.containsKey(p.getUuid());
    }

    public static Map<String, Integer> gallery(ServerPlayerEntity p) {
        return p.getAttachedOrElse(done, Map.of());
    }

    /** Гравець має знати, в яких картинах уже живе його слід. */
    private static void show(ServerPlayerEntity p) {
        ServerPlayNetworking.send(p, new Net.Gallery(new ArrayList<>(gallery(p).keySet())));
    }

    public static boolean enter(ServerPlayerEntity p, PaintingEntity a) {
        ShadowData d = ShadowData.get(p);
        if (inside(p) || !p.isAlive() || a.isRemoved() || p.hasVehicle() || d.has(ShadowData.SPIRIT) || d.has(ShadowData.PUDDLE) || Dreams.inside(p.getX(), p.getZ()) && p.getWorld().getRegistryKey() == Abyss.WORLD) return false;
        if (d.level < LEVEL) {
            p.sendMessage(Text.translatable("msg.shadowself.canvas_early", LEVEL), true);
            return false;
        }
        PaintingVariant v = a.getVariant().value();
        String id = a.getVariant().getKey().map(k -> k.getValue().toString()).orElse(v.assetId().toString());
        ON.put(p.getUuid(), new Run(a, id, v.width() * v.height(), p.getPos()));
        d.set(ShadowData.INSIDE, true);
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 1.1f);
        ShadowLogic.puddle(p, 1, 20);
        ServerPlayNetworking.send(p, new Net.Easel(id, v.assetId(), v.width(), v.height(), gallery(p).getOrDefault(id, -1), gallery(p).size()));
        return true;
    }

    static void tick(ServerPlayerEntity p) {
        Run r = ON.get(p.getUuid());
        if (r == null) {
            ShadowData d = ShadowData.get(p);
            if (d.has(ShadowData.INSIDE)) d.set(ShadowData.INSIDE, false);
            return;
        }
        if (!p.isAlive() || r.art.isRemoved() || p.getWorld() != r.art.getWorld() || ++r.age > LONGEST) {
            leave(p);
            ServerPlayNetworking.send(p, new Net.Easel("", ShadowSelf.id("none"), 0, 0, -1, 0));
            return;
        }
        if (p.getPos().squaredDistanceTo(r.from) > 0.3) p.requestTeleport(r.from.x, r.from.y, r.from.z);
        p.setVelocity(Vec3d.ZERO);
        p.fallDistance = 0;
    }

    private static void leave(ServerPlayerEntity p) {
        if (ON.remove(p.getUuid()) == null) return;
        ShadowData.get(p).set(ShadowData.INSIDE, false);
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 1.1f);
        ShadowLogic.puddle(p, 1, 20);
    }

    /** Вийшов із картини: сам або через двері, зібравши всі барви. */
    static void finish(ServerPlayerEntity p, boolean won, int falls) {
        Run r = ON.get(p.getUuid());
        if (r == null) return;
        leave(p);
        if (!won || r.age < 40) return; // за дві секунди цього не пройти
        ShadowData d = ShadowData.get(p);
        Map<String, Integer> all = new HashMap<>(gallery(p));
        Integer was = all.get(r.id);
        falls = Math.max(0, Math.min(999, falls));
        if (was == null || falls < was) all.put(r.id, falls);
        p.setAttached(done, Map.copyOf(all));
        int xp = was == null ? 24 + 9 * r.size : 5 + r.size;
        ShadowLogic.addXp(p, d, falls == 0 ? xp * 3 / 2 : xp);
        if (was == null) {
            give(p, new ItemStack(ModItems.ESSENCE, 1 + r.size / 6));
            if (falls == 0 && r.size >= 4) give(p, new ItemStack(ModItems.DARK_MATTER));
            int n = all.size();
            if (n == 5 || n == 15 || n == 30) give(p, new ItemStack(ModItems.CORE, n == 5 ? 1 : n == 15 ? 2 : 3));
            Path.done(p, Path.CANVAS);
            if (n >= 10) Path.done(p, Path.GALLERY);
            Lore.open(p, Lore.Page.CANVAS);
            Lore.say(p, n == 1 ? Lore.Line.CANVAS : Lore.Line.COLORS);
            int of = p.getWorld().getRegistryManager().get(RegistryKeys.PAINTING_VARIANT).size();
            p.sendMessage(Text.translatable("msg.shadowself.canvas_done", Text.translatable("painting." + r.id.replace(':', '.') + ".title"), n, Math.max(n, of)).withColor(0xFFE9B0), true);
            show(p);
        }
        p.getWorld().playSound(null, r.art.getBlockPos(), ModSounds.CHIME, SoundCategory.PLAYERS, 0.9f, 1.2f);
    }

    private static void give(ServerPlayerEntity p, ItemStack s) {
        p.getInventory().offerOrDrop(s);
    }

    /** Для перевірки: наче цю картину вже пройдено. */
    public static void mark(ServerPlayerEntity p, String id) {
        Map<String, Integer> all = new HashMap<>(gallery(p));
        all.put(id, 0);
        p.setAttached(done, Map.copyOf(all));
        show(p);
    }

    /** Для перевірки: наче нічого ще не пройдено. */
    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(done);
        show(p);
    }
}
