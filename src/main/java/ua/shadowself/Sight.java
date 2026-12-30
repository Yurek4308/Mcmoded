package ua.shadowself;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BellBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Очі тіні: у темряві вона дивиться за тебе. Ввімкнув раз, а далі вони самі розплющуються, щойно стемніє, і мружаться від світла.
 * Тут же й чужі двері: тінь, якою керуєш, тисне важіль чи кнопку з того боку, куди тобі не дістати.
 */
public final class Sight {
    private static final int WANTED = 1 << 28, DARK = 7, BRIGHT = 10;
    /** Скільки тіків світло тримається ясним, а ефект чекає, доки повіки стуляться. */
    private static final Map<UUID, int[]> BLINK = new HashMap<>();

    private Sight() {
    }

    static void clear() {
        BLINK.clear();
    }

    private static boolean wanted(ShadowData d) {
        return (d.awakened & WANTED) != 0 && d.level >= ShadowData.LV_SIGHT;
    }

    static void toggle(ServerPlayerEntity p, ShadowData d) {
        if (d.level < ShadowData.LV_SIGHT) {
            ShadowLogic.say(p, "locked", ShadowData.LV_SIGHT);
            return;
        }
        d.awakened ^= WANTED;
        boolean on = wanted(d);
        ShadowLogic.say(p, on ? "sight_on" : "sight_off");
        ShadowLogic.sound(p, on ? ModSounds.FLOW_IN : ModSounds.FLOW_OUT, 1.5f);
        BLINK.remove(p.getUuid());
        if (!on) return;
        Lore.open(p, Lore.Page.SIGHT);
        Lore.say(p, Lore.Line.SIGHT);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        boolean on = wanted(d) && !d.has(ShadowData.LENT) && !d.has(ShadowData.INSIDE) && !d.has(ShadowData.SPIRIT) && !p.isSleeping(), was = d.has(ShadowData.SEES);
        d.set(ShadowData.SIGHT, on);
        int[] b = BLINK.computeIfAbsent(p.getUuid(), k -> new int[2]);
        boolean opened = was;
        if (!on || d.energy <= 0 && !d.infinite()) opened = false;
        else if (p.age % 4 == 0 || !was) {
            int light = p.getServerWorld().getLightLevel(BlockPos.ofFloored(p.getEyePos()));
            if (!was) opened = light <= DARK;
            else if (light < BRIGHT) b[0] = 0;
            else if ((b[0] += 4) > 24) opened = false; // пробігти повз смолоскип іще не світанок
        }
        if (opened != was) {
            d.set(ShadowData.SEES, opened);
            b[0] = 0;
            b[1] = opened ? 0 : 16;
            if (opened) ShadowLogic.sound(p, ModSounds.WHISPER, 1.7f);
        }
        if (opened) {
            if (p.age % 20 == 0 || !was) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 260, 0, true, false, false));
            if (!d.infinite() && d.level < ShadowData.LV_WARM) d.energy = Math.max(0, d.energy - d.cost(0.035f));
        } else if (b[1] > 0 && --b[1] == 0 && lone(p, d)) p.removeStatusEffect(StatusEffects.NIGHT_VISION);
    }

    /** Чи це зір саме від тіні, а не від зілля, броні чи чужої шкури. */
    private static boolean lone(ServerPlayerEntity p, ShadowData d) {
        StatusEffectInstance e = p.getStatusEffect(StatusEffects.NIGHT_VISION);
        return e != null && e.isAmbient() && !e.shouldShowIcon() && e.getDuration() <= 260 && d.controlled == null && !(d.has(ShadowData.ARMOR) && d.armorTier() >= 4);
    }

    // ---- По той бік дверей ----

    public static boolean pokes(BlockState s) {
        Block b = s.getBlock();
        return b instanceof LeverBlock || b instanceof ButtonBlock || b instanceof BellBlock || b instanceof NoteBlock || b instanceof FenceGateBlock
                || b instanceof DoorBlock k && k.getBlockSetType().canOpenByHand() || b instanceof TrapdoorBlock && s.getBlock() != net.minecraft.block.Blocks.IRON_TRAPDOOR;
    }

    /** Тінь тягнеться до важеля. Стіни її не тримають, а от важіль тримає. Куди дивиться, знає лише вона: тіло гравця тим часом стоїть як стояло. */
    static void poke(ServerPlayerEntity p, ShadowData d) {
        ShadowEntity s = d.controlled;
        if (s == null || s.isRemoved()) return;
        ServerWorld w = p.getServerWorld();
        Vec3d eye = s.getEyePos();
        BlockHitResult hit = w.raycast(new RaycastContext(eye, eye.add(Vec3d.fromPolar(s.getPitch(), s.getYaw()).multiply(4.5)), RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) return;
        BlockPos b = hit.getBlockPos();
        BlockState at = w.getBlockState(b);
        if (!pokes(at)) return;
        if (!w.canPlayerModifyAt(p, b) || UseBlockCallback.EVENT.invoker().interact(p, w, Hand.MAIN_HAND, hit) != ActionResult.PASS) {
            ShadowLogic.say(p, "poke_no");
            return;
        }
        if (!d.spend(3)) {
            ShadowLogic.say(p, "no_energy");
            return;
        }
        at.onUse(w, p, hit);
        s.swingHand(Hand.MAIN_HAND);
        ShadowLogic.sound(s, ModSounds.SPLAT, 1.7f);
        w.spawnParticles(ModParticles.DROP, hit.getPos().x, hit.getPos().y, hit.getPos().z, 6, 0.06, 0.06, 0.06, 0.05);
        Path.done(p, Path.SLIT);
    }
}
