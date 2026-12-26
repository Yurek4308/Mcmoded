package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Agile;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

/** Рух власного гравця: перекат, ривок, підкат, повзання, біг стіною й стрибок від неї, а ще положення тіла в мить удару. */
public final class Movement {
    private static final int ROLL = 11, DASH = 6, SLIDE = 20;

    static KeyBinding key;
    /** Скільки тіків ще триває кожен рух і куди він іде. */
    private static int roll, dash, slide, cool, used, wallLeft, wallJumps, airborne, sinceGround, sinceRoll = 100, sinceDash = 100, sinceSlide = 100, tumble, hang, plunge;
    private static int wall;
    private static Vec3d way = Vec3d.ZERO;
    private static float slideSpeed;
    private static boolean jumpWas, sneakWas, lying;
    private static final int[] taps = new int[4];
    private static final boolean[] held = new boolean[4];
    private static int clock, crouched = -100;
    /** Поштовх швидкості: поле зору ледь ширшає. */
    private static float rush, lastRush;

    private Movement() {
    }

    static void clear() {
        roll = dash = slide = cool = used = wallLeft = wallJumps = airborne = tumble = hang = plunge = wall = 0;
        sinceRoll = sinceDash = sinceSlide = 100;
        rush = lastRush = 0;
        lying = false;
    }

    private static boolean fit(ClientPlayerEntity p) {
        return p.isAlive() && !p.isSpectator() && !p.hasVehicle() && !p.isSleeping() && !p.isFallFlying() && !p.getAbilities().flying && !ShadowSelfClient.controlling()
                && (Net.flags(p) & (ShadowData.PUDDLE | ShadowData.MEDITATE)) == 0;
    }

    /** Щотіку, до того як гравець рушить. */
    static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        clock++;
        lastRush = rush;
        rush = Math.max(0, rush * 0.8f - 0.01f);
        if (cool > 0) cool--;
        sinceRoll++;
        sinceDash++;
        sinceSlide++;
        int flags = Net.flags(p);
        lying = (flags & ShadowData.PRONE) != 0;
        boolean ground = p.isOnGround(), jump = mc.options.jumpKey.isPressed() && mc.currentScreen == null, sneak = mc.options.sneakKey.isPressed() && mc.currentScreen == null, fit = fit(p), carried = Agile.carried(p, flags) && !(p.getMainHandStack().getItem() instanceof net.minecraft.item.BlockItem); // будівничому ривки над прірвою ні до чого
        if (ground) {
            if (airborne > 0 && tumble > 0 && fit) start(p, ahead(p), 0);
            airborne = used = wallJumps = plunge = hang = 0;
            sinceGround = 0;
        } else {
            airborne++;
            sinceGround++;
        }
        if (tumble > 0) tumble--;
        boolean pressed = false;
        while (key.wasPressed()) pressed = true;
        int tap = tapped(mc);
        if (!carried || sneak) tap = -1;
        if (!fit) {
            stop(p);
            jumpWas = jump;
            sneakWas = sneak;
            return;
        }
        if (pressed && ground && lying) kip(p);
        else if (pressed && ground && sneak && slide == 0 && roll == 0) {
            send(Agile.LIE);
            cool = 8;
        } else if (pressed || tap >= 0) dodge(p, tap);
        if (sneak && !sneakWas) { // двічі присісти зі зброєю в руці - лягти
            if (clock - crouched <= 7 && ground && !lying && cool == 0 && slide == 0 && roll == 0 && speed(p) < 0.12 && (flags & ShadowData.FORM) == 0 && p.getMainHandStack().getItem() instanceof ShadowWeaponItem) {
                send(Agile.LIE);
                cool = 8;
            }
            crouched = clock;
        }

        // Підкат: присісти на бігу
        if (sneak && !sneakWas && ground && slide == 0 && roll == 0 && carried && p.isSprinting() && speed(p) > 0.16) {
            way = heading(p);
            slide = SLIDE;
            slideSpeed = (float) Math.max(0.62, speed(p) * 2.3);
            rush = 0.6f;
            send(Agile.SLIDE);
            ShadowPose.play(p.getId(), Moves.SLIDE);
        }
        if (lying && jump && !jumpWas) kip(p);
        else if (jump && !jumpWas && !ground && airborne > 3 && carried && (flags & (ShadowData.WINGS | ShadowData.FORM)) == 0 && wallJumps < 4) wallJump(p);
        wallRun(mc, p, carried && (flags & ShadowData.FORM) == 0);
        jumpWas = jump;
        sneakWas = sneak;
    }

    /** Подвійний дотик до A, S чи D: {0 назад, 1 ліворуч, 2 праворуч} або -1. Уперед двічі - це ванільний біг. */
    private static int tapped(MinecraftClient mc) {
        KeyBinding[] keys = {null, mc.options.backKey, mc.options.leftKey, mc.options.rightKey};
        int found = -1;
        for (int i = 1; i < 4; i++) {
            boolean down = keys[i].isPressed() && mc.currentScreen == null;
            if (down && !held[i]) {
                if (clock - taps[i] <= 6) {
                    found = i;
                    taps[i] = -100;
                } else taps[i] = clock;
            }
            held[i] = down;
        }
        return found;
    }

    private static double speed(ClientPlayerEntity p) {
        double x = p.getX() - p.prevX, z = p.getZ() - p.prevZ;
        return Math.sqrt(x * x + z * z);
    }

    private static Vec3d ahead(ClientPlayerEntity p) {
        return turned(p, 0);
    }

    private static Vec3d turned(ClientPlayerEntity p, float by) {
        float a = (p.getYaw() + by) * MathHelper.RADIANS_PER_DEGREE;
        return new Vec3d(-MathHelper.sin(a), 0, MathHelper.cos(a));
    }

    private static Vec3d heading(ClientPlayerEntity p) {
        Vec3d v = new Vec3d(p.getX() - p.prevX, 0, p.getZ() - p.prevZ);
        return v.lengthSquared() < 0.002 ? ahead(p) : v.normalize();
    }

    /** Перекат на землі, ривок у повітрі, а перед самою землею - перекат, що гасить падіння. */
    private static void dodge(ClientPlayerEntity p, int tap) {
        if (cool > 0 || roll > 0 || dash > 0 || p.isTouchingWater() || p.isClimbing()) return;
        float f = tap == 1 ? -1 : tap >= 2 ? 0 : p.input.pressingForward == p.input.pressingBack ? 0 : p.input.pressingForward ? 1 : -1;
        float s = tap == 1 ? 0 : tap == 2 ? 1 : tap == 3 ? -1 : p.input.pressingLeft == p.input.pressingRight ? 0 : p.input.pressingLeft ? 1 : -1;
        if (f == 0 && s == 0) f = 1;
        Vec3d to = ahead(p).multiply(f).add(turned(p, -90).multiply(s)).normalize();
        int side = Math.abs(s) > Math.abs(f) || f == 0 ? s > 0 ? 2 : 3 : f < 0 ? 1 : 0;
        if (p.isOnGround() || sinceGround <= 2 && p.getVelocity().y <= 0.05) {
            start(p, to, side);
            return;
        }
        if (p.fallDistance > 3 && !p.getWorld().isSpaceEmpty(p, p.getBoundingBox().stretch(0, -3.2, 0))) { // земля зовсім близько
            tumble = 14;
            cool = 6;
            send(Agile.TUMBLE);
            return;
        }
        if (used >= Agile.dashes(level(p))) return;
        used++;
        way = to;
        dash = DASH;
        plunge = hang = 0;
        cool = 7;
        rush = 1;
        send(Agile.DASH + side);
        ShadowPose.play(p.getId(), new Moves[]{Moves.DASH, Moves.DASH_BACK, Moves.DASH_LEFT, Moves.DASH_RIGHT}[side]);
        ShadowFx.kick(side == 2 ? -2 : side == 3 ? 2 : 0, side < 2 ? 1 : 0);
    }

    private static int level(ClientPlayerEntity p) {
        Net.Sync s = Net.CLIENT.get(p.getId());
        return s == null ? 1 : s.level();
    }

    private static void start(ClientPlayerEntity p, Vec3d to, int side) {
        tumble = 0;
        slide = 0;
        way = to;
        roll = ROLL;
        cool = 13;
        rush = 0.5f;
        send(Agile.ROLL + side);
        ShadowPose.play(p.getId(), new Moves[]{Moves.ROLL_FORWARD, Moves.ROLL_BACK, Moves.ROLL_LEFT, Moves.ROLL_RIGHT}[side]);
        ShadowCamera.roll(side, ROLL);
    }

    private static void kip(ClientPlayerEntity p) {
        if (!p.getWorld().isSpaceEmpty(p, new Box(p.getX() - 0.3, p.getY() + 0.01, p.getZ() - 0.3, p.getX() + 0.3, p.getY() + 1.75, p.getZ() + 0.3))) return;
        send(Agile.KIP);
        cool = 8;
        p.addVelocity(0, 0.3, 0);
        ShadowPose.play(p.getId(), Moves.KIP);
    }

    /** Де поруч стіна: зсув до неї або null. */
    private static Vec3d wallAt(ClientPlayerEntity p, Vec3d dir, double far) {
        return p.getWorld().isSpaceEmpty(p, p.getBoundingBox().contract(0.02, 0.3, 0.02).offset(dir.multiply(far))) ? null : dir;
    }

    private static void wallJump(ClientPlayerEntity p) {
        Vec3d best = null;
        for (int i = 0; i < 4 && best == null; i++) best = wallAt(p, turned(p, new int[]{0, 90, -90, 180}[i]), 0.42);
        if (best == null) return;
        Vec3d look = ahead(p), out = best.multiply(-0.4).add(look.multiply(look.dotProduct(best) > 0.5 ? -0.05 : 0.24));
        p.setVelocity(out.x, 0.54, out.z);
        p.fallDistance = 0;
        wallJumps++;
        endWall();
        used = 0;
        dash = plunge = hang = 0;
        rush = 0.4f;
        send(Agile.WALL_JUMP);
        ShadowPose.play(p.getId(), Moves.WALL_JUMP);
    }

    private static void endWall() {
        if (wall != 0) send(Agile.WALL_END);
        wall = 0;
        wallLeft = 30; // до наступного приземлення тією ж стіною вже не побіжиш довго
    }

    /** Біг стіною: поки тримають "уперед", тіло майже не падає. */
    private static void wallRun(MinecraftClient mc, ClientPlayerEntity p, boolean able) {
        if (p.isOnGround()) {
            if (wall != 0) send(Agile.WALL_END);
            wall = wallLeft = 0;
            return;
        }
        boolean go = able && mc.options.forwardKey.isPressed() && !mc.options.sneakKey.isPressed() && dash == 0 && plunge == 0 && airborne > 2 && !p.isTouchingWater();
        int side = 0;
        if (go && wallLeft < 26 && (wall != 0 || p.isSprinting() && speed(p) > 0.17)) side = wallAt(p, turned(p, -90), 0.3) != null ? -1 : wallAt(p, turned(p, 90), 0.3) != null ? 1 : 0;
        if (side != 0 && wallAt(p, ahead(p), 0.35) != null) side = 0; // попереду глухий кут
        if (side != 0 && wall == 0 && !p.getWorld().isSpaceEmpty(p, p.getBoundingBox().offset(0, 0.8, 0))) side = 0; // у низькому тунелі стіною не побіжиш
        if (side == 0) {
            if (wall != 0) endWall();
            return;
        }
        if (wall != side) {
            wall = side;
            send(side < 0 ? Agile.WALL_LEFT : Agile.WALL_RIGHT);
        }
        wallLeft++;
        Vec3d along = ahead(p).multiply(0.36), press = turned(p, side * 90).multiply(0.03);
        double up = wallLeft < 7 ? Math.max(p.getVelocity().y, 0.09) : 0.07 - 0.008 * (wallLeft - 7);
        p.setVelocity(along.x + press.x, up, along.z + press.z);
        p.fallDistance = 0;
        rush = Math.max(rush, 0.35f);
    }

    /** Після клавіш і перед самим рухом: перекат, ривок і підкат самі ведуть тіло. */
    public static void steer(ClientPlayerEntity p) {
        if (hang > 0) { // мить у повітрі перед ударом униз
            hang--;
            p.setVelocity(p.getVelocity().x * 0.5, 0.06, p.getVelocity().z * 0.5);
            if (hang == 0) {
                Vec3d l = ahead(p).multiply(0.3);
                p.setVelocity(l.x, -1.5, l.z);
                plunge = 60;
            }
        } else if (plunge > 0) {
            plunge--;
            if (!p.isOnGround()) p.setVelocity(p.getVelocity().x, Math.min(p.getVelocity().y, -1.45), p.getVelocity().z);
        }
        double speed;
        if (roll > 0) {
            roll--;
            speed = 0.18 + 0.29 * Math.sin((ROLL - roll) / (double) ROLL * 2.6);
            if (roll == 0) sinceRoll = 0;
        } else if (dash > 0) {
            dash--;
            speed = 0.5 + 0.13 * dash;
            if (dash == 0) sinceDash = 0;
        } else if (slide > 0) {
            slide--;
            slideSpeed *= 0.945f;
            speed = slideSpeed;
            boolean leap = p.input.jumping && p.isOnGround() && slide < SLIDE - 3;
            if (leap || slide == 0 || slide < SLIDE - 5 && !MinecraftClient.getInstance().options.sneakKey.isPressed() || p.horizontalCollision || slideSpeed < 0.17f || airborne > 5) {
                slide = 0;
                sinceSlide = 0;
                send(Agile.STAND);
                if (leap) { // довгий стрибок із підкату
                    p.setVelocity(way.x * 0.72, 0.5, way.z * 0.72);
                    p.input.jumping = false;
                    rush = 0.8f;
                    return;
                }
            }
        } else return;
        p.input.movementForward = p.input.movementSideways = 0;
        if (roll > 3) p.input.jumping = false;
        if (p.horizontalCollision && roll > 0 && roll < ROLL - 3) speed *= 0.4;
        double y = dash > 0 ? 0.015 : p.getVelocity().y;
        p.setVelocity(way.x * speed, y, way.z * speed);
        if (dash > 0) p.fallDistance = 0;
    }

    private static void stop(ClientPlayerEntity p) {
        if (slide > 0) send(Agile.STAND);
        if (wall != 0) send(Agile.WALL_END);
        if (lying && !p.isAlive()) send(Agile.STAND);
        roll = dash = slide = wall = hang = plunge = 0;
    }

    // ---- Удари ----

    /** Положення тіла в мить удару: від нього залежить, яким буде удар. */
    public static int from(ClientPlayerEntity p) {
        if (!(p.getMainHandStack().getItem() instanceof ShadowWeaponItem w) || w.weapon == ShadowWeapon.BOW || !fit(p) || p.isUsingItem() || p.isTouchingWater() || p.isClimbing()) return Agile.NONE;
        if (slide > 0 || sinceSlide < 3) return Agile.FROM_SLIDE;
        if (roll > 0 && roll < 6 || sinceRoll < 7) return Agile.FROM_ROLL;
        if (dash > 0 || sinceDash < 6 && !p.isOnGround()) return Agile.FROM_DASH;
        if (lying) return Agile.PRONE;
        if (roll > 0) return Agile.NONE;
        if (!p.isOnGround() && airborne > 1) return p.getVelocity().y > -0.02 && plunge == 0 ? Agile.JUMP : Agile.FALL;
        if (p.isSneaking()) return Agile.CROUCH;
        // Випад із розбігу відкриває бій, а далі на бігу йде звичайна серія: ноги біжать, б'є корпус
        return p.isSprinting() && speed(p) > 0.2 && ShadowPose.rested(p.getId()) ? Agile.RUN : Agile.NONE;
    }

    /** Ліва кнопка: показує удар одразу й підштовхує тіло за ним. true - це удар із руху. */
    public static void attack(ClientPlayerEntity p) {
        int from = from(p);
        if (from == Agile.NONE || !ShadowPose.strike(p, from)) return;
        send(Net.STRIKE - Net.MOVE + from);
        Vec3d v = p.getVelocity(), l = ahead(p);
        switch (from) {
            case Agile.JUMP -> p.setVelocity(v.x, Math.max(v.y, 0.1) + 0.08, v.z);
            case Agile.FALL -> {
                if (plunge == 0 && hang == 0 && v.y < -0.5) hang = 4; // у звичайному стрибку зависати ніколи
            }
            case Agile.RUN -> {
                p.setVelocity(l.x * 0.72, v.y, l.z * 0.72);
                rush = 0.7f;
            }
            case Agile.FROM_ROLL -> p.setVelocity(l.x * 0.35, v.y, l.z * 0.35);
            default -> {
            }
        }
    }

    static void send(int what) {
        ShadowSelfClient.send(Net.MOVE + what);
    }

    /** Наскільки ширшає поле зору. */
    public static float fov(float tickDelta) {
        return 1 + 0.13f * MathHelper.lerp(tickDelta, lastRush, rush) * MinecraftClient.getInstance().options.getFovEffectScale().getValue().floatValue();
    }

    /** Плавний нахил камери, коли біжиш стіною чи їдеш у підкаті. */
    static float tilt() {
        return wall * -11 + (slide > 0 ? 5 : 0);
    }

    static boolean airborne() {
        return airborne > 0;
    }
}
