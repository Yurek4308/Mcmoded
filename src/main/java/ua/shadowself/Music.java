package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.JukeboxBlockEntity;
import net.minecraft.block.jukebox.JukeboxSong;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.JukeboxPlayableComponent;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Танці під платівку. Сервер знає, який програвач грає поруч і відколи, а сам танець живе на екрані: тінь виходить із-під ніг
 * і танцює в такт, зграя й гонча підхоплюють. Гравець може пристати: хто танцює, до того сили вертаються швидше.
 */
public final class Music {
    public static final double HEARS = 15;

    private static final class Tune {
        BlockPos at;
        String id = "";
        int told, danced, paid, jig;
        Vec3d stands = Vec3d.ZERO;
    }

    private static final Map<UUID, Tune> NEAR = new HashMap<>();
    /** Під які платівки вже танцювали. */
    private static AttachmentType<List<String>> songs;
    /** Які рухи танцював на замовлення, по біту на кожен. */
    private static AttachmentType<Long> moves;
    /** Скільки рухів знає тінь і скільки тіків триває один. */
    public static final int MOVES = 36, JIG = 130;

    private Music() {
    }

    static void init() {
        moves = AttachmentRegistry.create(ShadowSelf.id("moves"), b -> b.persistent(Codec.LONG).copyOnDeath());
        songs = AttachmentRegistry.create(ShadowSelf.id("songs"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
    }

    static void clear() {
        NEAR.clear();
    }

    /** Чи чує гравець музику просто зараз. */
    public static boolean hears(ServerPlayerEntity p) {
        Tune t = NEAR.get(p.getUuid());
        return t != null && !t.id.isEmpty();
    }

    public static List<String> known(ServerPlayerEntity p) {
        return p.getAttachedOrElse(songs, List.of());
    }

    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(songs);
    }

    /** У музиці сили вертаються швидше, а в танці й поготів. */
    static float lift(ServerPlayerEntity p, ShadowData d) {
        return !hears(p) ? 1 : d.has(ShadowData.DANCE) ? 4 : 1.6f;
    }

    private static JukeboxBlockEntity find(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        JukeboxBlockEntity best = null;
        double far = HEARS * HEARS;
        int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (!w.isChunkLoaded(cx + x, cz + z)) continue;
            WorldChunk c = w.getChunk(cx + x, cz + z);
            for (BlockEntity e : c.getBlockEntities().values()) {
                if (!(e instanceof JukeboxBlockEntity j) || !j.getManager().isPlaying()) continue;
                double d = p.squaredDistanceTo(Vec3d.ofCenter(e.getPos()));
                if (d < far) {
                    far = d;
                    best = j;
                }
            }
        }
        return best;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Tune t = NEAR.computeIfAbsent(p.getUuid(), k -> new Tune());
        if (p.age % 10 == 0) {
            JukeboxBlockEntity j = find(p);
            JukeboxPlayableComponent disc = j == null ? null : j.getStack().get(DataComponentTypes.JUKEBOX_PLAYABLE);
            JukeboxSong song = disc == null ? null : j.getManager().getSong();
            if (song == null) {
                if (!t.id.isEmpty()) {
                    t.id = "";
                    ServerPlayNetworking.send(p, new Net.Song(BlockPos.ORIGIN, "", ShadowSelf.id("none"), 0));
                }
            } else {
                String id = disc.song().key().getValue().toString();
                boolean fresh = !id.equals(t.id) || !j.getPos().equals(t.at);
                if (fresh) t.danced = t.paid = 0;
                if (fresh || p.age - t.told > 200) {
                    t.told = p.age;
                    t.id = id;
                    t.at = j.getPos();
                    ServerPlayNetworking.send(p, new Net.Song(t.at, id, song.soundEvent().value().getId(), (int) j.getManager().getTicksSinceSongStarted()));
                    if (fresh) Lore.say(p, Lore.Line.SONG);
                }
            }
        }
        if (t.jig > 0) t.jig--;
        if (!d.has(ShadowData.DANCE)) return;
        if (t.id.isEmpty() && t.jig <= 0 || !p.isAlive() || p.getPos().subtract(t.stands).horizontalLengthSquared() > 0.12 || !p.isOnGround() || p.hasVehicle() || p.hurtTime > 0 || p.handSwinging) {
            d.set(ShadowData.DANCE, false);
            return;
        }
        if (t.id.isEmpty()) return; // без музики танцюють просто так
        t.danced++;
        if (t.danced % 100 == 0 && t.paid < 45) {
            t.paid += 3;
            ShadowLogic.addXp(p, d, 2 + d.level / 8);
        }
        if (t.danced == 160) {
            Path.done(p, Path.DANCE);
            Lore.open(p, Lore.Page.DANCE);
            Lore.say(p, Lore.Line.TOGETHER);
            if (!known(p).contains(t.id)) {
                List<String> all = new ArrayList<>(known(p));
                all.add(t.id);
                p.setAttached(songs, List.copyOf(all));
                ShadowLogic.task(p, "song", 0.05f);
                if (all.size() >= 10) Path.done(p, Path.ALL_SONGS);
                if (all.size() == 5 || all.size() == 10) p.getInventory().offerOrDrop(new net.minecraft.item.ItemStack(ModItems.CORE));
            }
        }
    }

    /** Присів двічі в такт: пристає до танцю. */
    static void join(ServerPlayerEntity p, ShadowData d) {
        Tune t = NEAR.get(p.getUuid());
        if (t == null || t.id.isEmpty() || p.hasVehicle() || !p.isOnGround() || d.has(ShadowData.MEDITATE) || d.has(ShadowData.PUDDLE)) return;
        t.stands = p.getPos();
        d.set(ShadowData.DANCE, true);
    }

    /** Саме цей рух: і вдома під платівку, і посеред поля без жодної. */
    public static boolean jig(ServerPlayerEntity p, ShadowData d, int move) {
        if (move < 0 || move >= MOVES || p.hasVehicle() || !p.isOnGround() || d.has(ShadowData.PUDDLE | ShadowData.FORM | ShadowData.MORPH)) return false;
        Tune t = NEAR.computeIfAbsent(p.getUuid(), k -> new Tune());
        d.set(ShadowData.MEDITATE, false);
        t.stands = p.getPos();
        t.jig = JIG;
        d.set(ShadowData.DANCE, true);
        Net.Jig m = new Net.Jig(p.getId(), move, JIG);
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
        long all = p.getAttachedOrElse(moves, 0L) | 1L << move;
        p.setAttached(moves, all);
        if (Long.bitCount(all) >= 5) Path.done(p, Path.MEME);
        return true;
    }

    /** Ще раз попав у такт, уже танцюючи. */
    static void rhythm(ServerPlayerEntity p, ShadowData d) {
        Tune t = NEAR.get(p.getUuid());
        if (t == null || !d.has(ShadowData.DANCE)) return;
        d.energy = Math.min(d.maxEnergy(), d.energy + d.maxEnergy() * 0.02f);
        p.getServerWorld().spawnParticles(ParticleTypes.NOTE, p.getX(), p.getY() + 2.2, p.getZ(), 0, p.getRandom().nextFloat(), 0, 0, 1);
    }
}
