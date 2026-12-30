package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Зупинена мить. П'ять секунд стоїть усе довкола: стріли, краплі, моби. Рухаєтеся лише ти й твоя тінь, а сила виходить до дна.
 * Усе, що ти кинув, завмирає за крок від цілі й летить далі, коли мить рушить.
 */
public final class Still {
    public static final int LASTS = 100;
    public static final double FAR = 44;

    public record Moment(World w, Vec3d at, int owner, long until) {
        boolean covers(Entity e) {
            return e.getWorld() == w && e.squaredDistanceTo(at) < FAR * FAR;
        }
    }

    private static final List<Moment> SERVER = new ArrayList<>();
    /** На екрані гравця мить одна: його власна чи та, у яку він потрапив. */
    public static Moment seen;

    private Still() {
    }

    static void clear() {
        SERVER.clear();
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        if (!d.infinite() && d.energy < d.maxEnergy() * 0.8f) {
            ShadowLogic.say(p, "still_weak");
            return false;
        }
        ServerWorld w = p.getServerWorld();
        Moment m = new Moment(w, p.getPos(), p.getId(), w.getTime() + Mastery.lasts(LASTS));
        SERVER.add(m);
        for (ServerPlayerEntity o : w.getPlayers()) if (m.covers(o)) ServerPlayNetworking.send(o, new Net.Stop(p.getId(), p.getPos(), Mastery.lasts(LASTS)));
        d.energy = 0;
        ShadowLogic.sound(p, ModSounds.BURST, 0.4f);
        Path.done(p, Path.STILL);
        Lore.open(p, Lore.Page.STILL);
        Lore.say(p, Lore.Line.STILL);
        return true;
    }

    static void tick() {
        if (SERVER.isEmpty()) return;
        for (Moment m : SERVER) {
            ServerWorld w = (ServerWorld) m.w;
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, net.minecraft.util.math.Box.of(m.at, FAR * 2, FAR * 2, FAR * 2), e -> holds(e))) e.timeUntilRegen = 0; // удари не чекають, доки мить рушить
        }
        SERVER.removeIf(m -> m.w.getTime() >= m.until || !(m.w.getEntityById(m.owner) instanceof PlayerEntity p) || !p.isAlive());
    }

    /** Чи стоїть він зараз. Працює на обох сторонах. */
    public static boolean holds(Entity e) {
        World w = e.getWorld();
        if (w == null) return false;
        if (w.isClient) return seen != null && seen.w == w && w.getTime() < seen.until && still(seen, e);
        for (int i = 0; i < SERVER.size(); i++) if (still(SERVER.get(i), e)) return true;
        return false;
    }

    private static boolean still(Moment m, Entity e) {
        if (e instanceof PlayerEntity || e.hasPassenger(PlayerEntity.class::isInstance) || !m.covers(e)) return false;
        if (e instanceof ShadowEntity || e instanceof ShadowSteed || e instanceof ShadeHound) return false;
        return !(e instanceof ProjectileEntity) || e.age > 5;
    }

    public static boolean active() {
        return !SERVER.isEmpty();
    }
}
