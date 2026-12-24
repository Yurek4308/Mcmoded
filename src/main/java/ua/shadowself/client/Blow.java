package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.EntityHitResult;
import ua.shadowself.Agile;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.mixin.client.MinecraftClientInvoker;

/**
 * Удар зброєю тіні. Клік лише починає замах, а влучання йде на сервер тоді, коли лезо справді торкається ворога:
 * тож і шкода, і почервоніння, і мітка, і відсічена рука з'являються разом із лезом, а не до нього.
 */
public final class Blow {
    private static Entity target;
    private static int due, since, wish;
    private static boolean flying, falls;
    private static ShadowWeapon with;

    private Blow() {
    }

    static void clear() {
        target = null;
        flying = false;
        wish = 0;
    }

    /** Чи б'є гравець зброєю тіні; лук замахом не б'є. */
    public static boolean wields(ClientPlayerEntity p) {
        return p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon != ShadowWeapon.BOW;
    }

    /** Попередній удар ще летить або рука не відпочила. Клік не губиться: удар піде, щойно зможе. */
    public static boolean refuses(ClientPlayerEntity p) {
        if (!busy(p)) return false;
        wish = 8;
        return true;
    }

    private static boolean busy(ClientPlayerEntity p) {
        if (flying || ShadowPose.cutting(p.getId())) return true;
        // Замах можна починати раніше, ніж рука відпочине: до влучання вона саме встигне
        float rest = (1 - p.getAttackCooldownProgress(0)) * p.getAttackCooldownProgressPerTick();
        return p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && rest > w.weapon.contact() + 0.5f;
    }

    /** У кого цілився гравець, коли клікнув. */
    public static void aim(Entity e) {
        target = e;
    }

    /** Почався власний замах. */
    static void begin(ClientPlayerEntity p, Moves act, float start) {
        if (act.contact <= 0 || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem w)) return;
        flying = true;
        falls = act.name().startsWith("FALL_");
        since = (int) start;
        due = (int) (start + act.contact);
        with = w.weapon;
    }

    static void tick(MinecraftClient mc, int clock) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null) return;
        if (flying) {
            boolean same = p.isAlive() && !p.isSpectator() && p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon == with;
            if (!same || clock - since > 120 || falls && (p.isTouchingWater() || p.isClimbing())) {
                flying = false;
                target = null;
            } else if (falls ? p.isOnGround() && clock - since > 1 : clock >= due) land(mc, p);
        } else if (target != null) { // замаху не вийшло, але клік був: б'ємо як звичайно
            hit(mc, p);
            target = null;
        }
        if (wish > 0 && --wish >= 0 && wields(p) && !busy(p) && mc.currentScreen == null) {
            wish = 0;
            ((MinecraftClientInvoker) mc).shadowself$attack();
        }
    }

    private static void land(MinecraftClient mc, ClientPlayerEntity p) {
        flying = false;
        hit(mc, p);
        target = null;
        Movement.send(Agile.CONTACT); // після прямого влучання сервер ранить решту, кого дістало лезо
    }

    private static void hit(MinecraftClient mc, ClientPlayerEntity p) {
        // Ціль могла відскочити: тоді б'ємо того, хто опинився під лезом
        if (!near(p, target)) target = mc.crosshairTarget instanceof EntityHitResult h && near(p, h.getEntity()) ? h.getEntity() : null;
        if (target != null) mc.interactionManager.attackEntity(p, target);
    }

    private static boolean near(ClientPlayerEntity p, Entity e) {
        double reach = p.getEntityInteractionRange() + 0.7;
        return e != null && e.isAlive() && !e.isRemoved() && e.getBoundingBox().squaredMagnitude(p.getEyePos()) < reach * reach;
    }
}
