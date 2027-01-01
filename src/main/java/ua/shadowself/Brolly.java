package ua.shadowself;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Парасоля з ночі. Під нею завжди ніч, і тінь сильна навіть опівдні. А ще з нею планують із гори. */
public final class Brolly {
    public static final Item ITEM = Curios.plain("night_umbrella", new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    /** Звідки злетів і чи був під нею опівдні. */
    private static final Map<UUID, Vec3d> FROM = new HashMap<>();

    private Brolly() {
    }

    /** Річ має зареєструватися, поки світ ще не почався. */
    static void init() {
    }

    static void clear() {
        FROM.clear();
    }

    /** Розкрита, щойно в руці: у будь-якій. Під водою і в калюжі згортається. */
    public static boolean open(PlayerEntity p) {
        return holds(p) && p.isAlive() && !p.isSubmergedInWater() && !p.isFallFlying() && !p.isSleeping() && (Net.flags(p) & (ShadowData.PUDDLE | ShadowData.SPIRIT)) == 0;
    }

    public static boolean holds(PlayerEntity p) {
        return p.getMainHandStack().isOf(ITEM) || p.getOffHandStack().isOf(ITEM);
    }

    /** Чи є над ним парасоля: своя або того, хто зовсім поруч. */
    public static boolean over(ServerPlayerEntity p) {
        if (open(p)) return true;
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o != p && !o.isSpectator() && o.squaredDistanceTo(p) < 1.9 * 1.9 && open(o)) return true;
        return false;
    }

    /** Планує: падає, а парасоля тримає. Однаково для сервера й для екрана. */
    public static boolean glides(PlayerEntity p) {
        return open(p) && !p.isOnGround() && !p.isTouchingWater() && !p.isClimbing() && !p.hasVehicle() && !p.getAbilities().flying && p.getVelocity().y < 0;
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (!holds(p)) {
            if (!FROM.isEmpty()) FROM.remove(p.getUuid());
            return;
        }
        if (!glides(p)) {
            if (p.isOnGround() || p.isTouchingWater()) {
                Vec3d from = FROM.remove(p.getUuid());
                if (from != null && from.y - p.getY() > 6 && from.subtract(p.getPos()).horizontalLength() > 30) Path.done(p, Path.BROLLY_FLY);
            }
            ServerWorld w = p.getServerWorld();
            if (p.age % 20 == 3 && open(p) && w.isDay() && w.isSkyVisible(p.getBlockPos().up())) {
                Path.done(p, Path.BROLLY);
                Lore.open(p, Lore.Page.BROLLY);
                Lore.say(p, Lore.Line.BROLLY);
            }
            return;
        }
        FROM.putIfAbsent(p.getUuid(), p.getPos());
        p.fallDistance = 0;
    }

    /** Порада для підказок: чи це вона. */
    static boolean is(ItemStack s) {
        return s.isOf(ITEM);
    }
}
