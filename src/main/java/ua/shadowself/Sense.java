package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

/**
 * Розсуд: те, що розумна істота бачить довкола. Де сховатися, чи в неї ціляться, чи не впаде вона зараз у лаву,
 * чи не стоїть між нею й здобиччю свій. {@link Wits} відповідає за удари, а це - за все, що поміж ними.
 */
final class Sense {
    private Sense() {
    }

    /** Лава, вогонь, кактус і прірва: стежка обходить їх, скільки може. */
    static void wary(MobEntity m) {
        m.setPathfindingPenalty(PathNodeType.LAVA, -1);
        m.setPathfindingPenalty(PathNodeType.DANGER_FIRE, 14);
        m.setPathfindingPenalty(PathNodeType.DAMAGE_FIRE, -1);
        m.setPathfindingPenalty(PathNodeType.DANGER_OTHER, 10);
        m.setPathfindingPenalty(PathNodeType.DAMAGE_OTHER, -1);
        m.setPathfindingPenalty(PathNodeType.POWDER_SNOW, -1);
        m.setPathfindingPenalty(PathNodeType.WATER, 6);
    }

    /** Чи можна сюди ступити з розгону: є на що стати й це не лава. */
    static boolean safe(World w, Vec3d at) {
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (int i = 0; i < 5; i++) {
            b.set(MathHelper.floor(at.x), MathHelper.floor(at.y + 0.4) - i, MathHelper.floor(at.z));
            BlockState s = w.getBlockState(b);
            if (s.getFluidState().isIn(FluidTags.LAVA) || s.isIn(net.minecraft.registry.tag.BlockTags.FIRE)) return false;
            if (!s.getCollisionShape(w, b).isEmpty()) return true;
            if (s.getFluidState().isIn(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** Ривок у цей бік не скине в прірву й не заведе в лаву. */
    static boolean safe(LivingEntity e, Vec3d way, double far) {
        for (double d = 1; d <= far; d += 1) if (!safe(e.getWorld(), e.getPos().add(way.x * d, 0, way.z * d))) return false;
        return true;
    }

    /** Той цілиться саме в нього. */
    static boolean aimed(LivingEntity e, LivingEntity t) {
        ItemStack held = t.getMainHandStack();
        boolean ready = t.isUsingItem() && (t.getActiveItem().getItem() instanceof RangedWeaponItem || t.getActiveItem().getItem() instanceof TridentItem || t.getActiveItem().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.BOW)
                || held.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(held);
        if (!ready) return false;
        Vec3d to = e.getPos().add(0, e.getHeight() * 0.6, 0).subtract(t.getEyePos());
        return to.lengthSquared() > 1 && to.normalize().dotProduct(t.getRotationVec(1)) > 0.965;
    }

    static boolean sees(World w, Vec3d eye, Vec3d at, LivingEntity by) {
        return w.raycast(new RaycastContext(eye, at, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, by)).getType() == HitResult.Type.MISS;
    }

    /** Найближче місце, де цей його не бачить; null - голе поле. */
    static Vec3d cover(MobEntity e, LivingEntity from, double least, double most) {
        ServerWorld w = (ServerWorld) e.getWorld();
        Vec3d eye = from.getEyePos(), best = null;
        double near = 1e9;
        double turn = e.getRandom().nextDouble() * MathHelper.TAU;
        for (int i = 0; i < 18; i++) {
            double a = turn + i * MathHelper.TAU / 18, r = least + (most - least) * ((i * 0.618) % 1);
            Vec3d at = Skills.ground(w, e.getPos().add(Math.cos(a) * r, 1.2, Math.sin(a) * r));
            if (Math.abs(at.y - e.getY()) > 3 || at.squaredDistanceTo(from.getPos()) < 25 || !safe(w, at)) continue;
            if (sees(w, eye, at.add(0, e.getHeight() * 0.85, 0), from) || !w.isSpaceEmpty(e, e.getDimensions(e.getPose()).getBoxAt(at.add(0, 0.05, 0)).contract(0.02))) continue;
            double d = at.squaredDistanceTo(e.getPos()) - 0.3 * at.squaredDistanceTo(from.getPos());
            if (d >= near) continue;
            Path p = e.getNavigation().findPathTo(at.x, at.y, at.z, 1);
            if (p == null || !p.reachesTarget()) continue;
            near = d;
            best = at;
        }
        return best;
    }

    /** На лінії пострілу стоїть свій. */
    static boolean blocked(LivingEntity e, LivingEntity t, Class<? extends LivingEntity> kin) {
        Vec3d a = e.getEyePos(), way = t.getEyePos().subtract(a);
        double far = way.length();
        if (far < 1) return false;
        way = way.normalize();
        for (LivingEntity o : e.getWorld().getEntitiesByClass(kin, e.getBoundingBox().stretch(way.multiply(far)).expand(1), o -> o != e && o.isAlive())) {
            Vec3d to = o.getPos().add(0, o.getHeight() * 0.6, 0).subtract(a);
            double along = to.dotProduct(way);
            if (along > 0.8 && along < far - 1 && to.subtract(way.multiply(along)).length() < 0.75) return true;
        }
        return false;
    }

    /** Місце між тим, кого бережуть, і тим, хто б'є. */
    static Vec3d screen(LivingEntity friend, LivingEntity foe, double before) {
        Vec3d in = foe.getPos().subtract(friend.getPos()).multiply(1, 0, 1);
        return friend.getPos().add(in.lengthSquared() < 0.1 ? Vec3d.ZERO : in.normalize().multiply(Math.min(before, in.length() * 0.6)));
    }

    /** Обрати з переліку те, що в цьому бою вже спрацьовувало. */
    static <T> T taste(Wits.Mind mind, List<T> can, Random r) {
        float all = 0;
        for (T t : can) all += mind.taste(t);
        float at = r.nextFloat() * all;
        for (T t : can) if ((at -= mind.taste(t)) <= 0) return t;
        return can.get(can.size() - 1);
    }
}
