package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.Uuids;

import java.util.UUID;

/** Компас на кривдника. Показує на того, хто вдарив тебе останнім, хоч би куди він утік, і не забуває, поки не поквитаєтесь. */
public final class Vane {
    private record Foe(UUID who, String name, String world, double x, double y, double z) {
        static final Codec<Foe> CODEC = RecordCodecBuilder.create(i -> i.group(Uuids.CODEC.fieldOf("who").forGetter(Foe::who), Codec.STRING.fieldOf("name").forGetter(Foe::name), Codec.STRING.fieldOf("world").forGetter(Foe::world),
                Codec.DOUBLE.fieldOf("x").forGetter(Foe::x), Codec.DOUBLE.fieldOf("y").forGetter(Foe::y), Codec.DOUBLE.fieldOf("z").forGetter(Foe::z)).apply(i, Foe::new));
    }

    private static AttachmentType<Foe> foe;

    public static final Item ITEM = Curios.item("grudge_compass", new Item.Settings().maxCount(1).rarity(Rarity.RARE), 20, (p, s) -> {
        Foe f = p.getAttached(foe);
        if (f == null) {
            ShadowLogic.say(p, "vane_none");
            return true;
        }
        LivingEntity e = alive(p, f);
        boolean here = f.world.equals(world(p));
        if (!here) ShadowLogic.say(p, "vane_world", f.name);
        else ShadowLogic.say(p, e == null ? "vane_last" : "vane_far", f.name, Math.round(Math.sqrt(p.squaredDistanceTo(f.x, f.y, f.z))));
        if (e != null && p.squaredDistanceTo(e) < 64 * 64) { // здригнеться, і його видно крізь стіни
            e.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.GLOWING, 60, 0, false, false), p);
            p.playSoundToPlayer(SoundEvents.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 0.5f, 1.6f);
        }
        return true;
    });

    private Vane() {
    }

    static void init() {
        foe = AttachmentRegistry.create(ShadowSelf.id("grudge"), a -> a.persistent(Foe.CODEC).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (e instanceof ServerPlayerEntity p && taken > 0 && source.getAttacker() instanceof LivingEntity by && by != p && !(by instanceof ShadowEntity)) mark(p, by);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            for (ServerPlayerEntity p : e.getServer() == null ? java.util.List.<ServerPlayerEntity>of() : e.getServer().getPlayerManager().getPlayerList()) {
                Foe f = p.getAttached(foe);
                if (f == null || !f.who.equals(e.getUuid())) continue;
                p.removeAttached(foe);
                if (!carries(p)) continue;
                boolean own = source.getAttacker() == p || source.getAttacker() instanceof ShadowEntity s && p.getUuid().equals(s.ownerId());
                ShadowLogic.say(p, own ? "vane_paid" : "vane_gone", f.name);
                if (own) {
                    Path.done(p, Path.VANE_PAID);
                    p.playSoundToPlayer(SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 0.6f, 0.6f);
                }
                send(p, null, false);
            }
        });
    }

    private static String world(Entity e) {
        return e.getWorld().getRegistryKey().getValue().toString();
    }

    private static void mark(ServerPlayerEntity p, LivingEntity by) {
        p.setAttached(foe, new Foe(by.getUuid(), by.getName().getString(), world(by), by.getX(), by.getY(), by.getZ()));
        if (!carries(p)) return;
        Path.done(p, Path.VANE);
        Lore.open(p, Lore.Page.VANE);
        Lore.say(p, Lore.Line.VANE);
    }

    private static boolean carries(ServerPlayerEntity p) {
        return p.getInventory().containsAny(java.util.Set.of(ITEM));
    }

    private static LivingEntity alive(ServerPlayerEntity p, Foe f) {
        ServerWorld w = p.getServer().getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(f.world)));
        return w != null && w.getEntity(f.who) instanceof LivingEntity e && e.isAlive() ? e : null;
    }

    /** Кого він зараз шукає: для перевірки. */
    public static String after(ServerPlayerEntity p) {
        Foe f = p.getAttached(foe);
        return f == null ? "" : f.name;
    }

    static void tick(ServerPlayerEntity p) {
        if (p.age % 10 != 7) return;
        Foe f = p.getAttached(foe);
        boolean has = carries(p);
        if (f == null || !has) {
            if (has && p.age % 40 == 7) send(p, null, false);
            return;
        }
        Entity e = alive(p, f);
        if (e != null && e.squaredDistanceTo(f.x, f.y, f.z) > 1) {
            f = new Foe(f.who, f.name, world(e), e.getX(), e.getY(), e.getZ());
            p.setAttached(foe, f);
        }
        send(p, f, e != null);
    }

    private static void send(ServerPlayerEntity p, Foe f, boolean near) {
        if (!ServerPlayNetworking.canSend(p, Net.Grudge.ID)) return;
        ServerPlayNetworking.send(p, f == null ? new Net.Grudge("", 0, 0, 0, false) : new Net.Grudge(f.name, f.x, f.y, f.z, f.world.equals(world(p))));
    }
}
