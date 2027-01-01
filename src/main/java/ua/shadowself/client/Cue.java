package ua.shadowself.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.village.VillagerProfession;
import ua.shadowself.Brew;
import ua.shadowself.Canvas;
import ua.shadowself.Morph;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Skill;

import java.util.HashMap;
import java.util.Map;

/**
 * Підказка під прицілом: що можна зробити саме з тим, на що дивишся. Кожна живе, доки гравець цього не спробує бодай раз,
 * показується кілька секунд і потім довго мовчить, тож не набридає.
 */
public final class Cue {
    private static final int SHOWN = 110, REST = 20 * 100;

    private record Said(Path step, String text, String... keys) {
    }

    private static final Map<Path, Integer> QUIET = new HashMap<>();
    private static Said now;
    private static int since, clock;
    private static float shown, last;
    private static boolean leaves;

    private Cue() {
    }

    static void clear() {
        QUIET.clear();
        now = null;
        shown = last = 0;
    }

    /** Що зараз під прицілом: для перевірки. */
    public static String text() {
        return now == null || shown < 0.3f ? "" : now.text;
    }

    static void tick(MinecraftClient mc) {
        clock++;
        last = shown;
        Net.Sync s = Net.CLIENT.get(mc.player.getId());
        boolean may = s != null && Rise.left() <= 0 && Guide.shown() && mc.currentScreen == null && !ShadowSelfClient.controlling() && (s.flags() & (ShadowData.LENT | ShadowData.INSIDE | ShadowData.SPIRIT)) == 0;
        if (clock % 4 == 0 || !may) {
            Said want = may ? find(mc, mc.player, s) : null;
            if (want != null && (Guide.isDone(want.step) || QUIET.getOrDefault(want.step, 0) > clock)) want = null;
            if (now == null && want != null) {
                now = want;
                since = clock;
                leaves = false;
            } else if (now != null && !leaves && (want == null || !want.text.equals(now.text) || clock - since > SHOWN)) {
                leaves = true;
                boolean turned = want != null && want.step == now.step && !want.text.equals(now.text); // про того самого, але вже інша порада
                if (clock - since > 30 && !turned) QUIET.put(now.step, clock + REST);
            }
        }
        shown = MathHelper.clamp(shown + (now == null || leaves ? -0.14f : 0.12f), 0, 1);
        if (leaves && shown <= 0) now = null;
        QUIET.values().removeIf(t -> t <= clock);
    }

    private static boolean can(Path step, int level) {
        return level >= step.level && !Guide.isDone(step);
    }

    private static Said find(MinecraftClient mc, ClientPlayerEntity p, Net.Sync s) {
        boolean bare = p.getMainHandStack().isEmpty();
        int level = s.level();
        long hour = Math.floorMod(p.getWorld().getTimeOfDay(), 24000L);
        Entity e = mc.crosshairTarget instanceof EntityHitResult h ? h.getEntity() : null;
        if (e instanceof PaintingEntity && bare && level >= Canvas.LEVEL && can(Path.CANVAS, level)) return new Said(Path.CANVAS, "canvas", "key.use");
        if (e instanceof VillagerEntity v) {
            if (v.isBaby() && bare && hour < 11800 && can(Path.HIDE, level)) return new Said(Path.HIDE, "hide", "key.use");
            VillagerProfession job = v.getVillagerData().getProfession();
            if (!v.isBaby() && hour > 12000 && hour < 22000 && job != VillagerProfession.NONE && job != VillagerProfession.NITWIT && can(Path.LENT, level)) return new Said(Path.LENT, "lend", "key.sneak", "key.shadowself.skill5");
        }
        if (can(Path.HOLLOW, level)) for (ua.shadowself.Hollow h : p.getWorld().getEntitiesByClass(ua.shadowself.Hollow.class, p.getBoundingBox().expand(11), h -> h.isAlive() && !h.isAiDisabled() && h.stage() == ua.shadowself.Hollow.FIGHTS)) return h.lit() ? new Said(Path.HOLLOW, "hollow", "key.attack") : new Said(Path.HOLLOW, "hollow_dark");
        for (LivingEntity o : p.getWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(18, 9, 18), o -> o.isAlive() && !(o instanceof MobEntity x && x.isAiDisabled()) && (o instanceof ua.shadowself.Sightless || o instanceof ua.shadowself.FalseLight || o instanceof ua.shadowself.Stalker || o instanceof ua.shadowself.Swarm || o instanceof ua.shadowself.HutSnail || Moods.mood(o.getId()) == 3))) {
            if (Moods.mood(o.getId()) == 3 && can(Path.MERCY, level) && o.squaredDistanceTo(p) < 25) return new Said(Path.MERCY, "kneels", "key.use");
            if (o instanceof ua.shadowself.Sightless g && g.stage() != ua.shadowself.Sightless.SITS && g.stage() != ua.shadowself.Sightless.HOLDS && can(Path.BLIND, level)) return new Said(Path.BLIND, "blind", "key.sneak");
            if (o instanceof ua.shadowself.FalseLight f && f.stage() == ua.shadowself.FalseLight.LURES && f.squaredDistanceTo(p) < 11 * 11 && can(Path.LURE, level) && p.canSee(f)) return new Said(Path.LURE, "lure", "key.attack");
            if (o instanceof ua.shadowself.Stalker f && f.rages() && can(Path.STALKER_DEAD, level)) return new Said(Path.STALKER_DEAD, "stalker_rage", "key.attack");
            if (o instanceof ua.shadowself.Stalker f && f.state() == ua.shadowself.Stalker.WATCHES && !f.hides() && can(Path.STALKER_DEAD, level) && Guide.isDone(Path.STALKER)) return new Said(Path.STALKER_DEAD, "stalker");
            if (o instanceof ua.shadowself.Swarm f && f.form() == ua.shadowself.Swarm.CLOUD && f.age > 200 && can(Path.SWARM, level)) return new Said(Path.SWARM, "swarm");
            if (o instanceof ua.shadowself.HutSnail && e == o && can(Path.SNAIL, level)) return new Said(Path.SNAIL, "snail", "key.use");
        }
        if ((s.flags() & ShadowData.SIGHT) == 0 && can(Path.SIGHT, level) && p.getWorld().getLightLevel(BlockPos.ofFloored(p.getEyePos())) < 4 && !p.isSleeping() && !p.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION)) return new Said(Path.SIGHT, "sight", "key.sneak", "key.shadowself.voice");
        if ((s.flags() & (ShadowData.FORM | ShadowData.PUDDLE)) == ShadowData.FORM && can(Path.SLIT, level) && mc.crosshairTarget instanceof BlockHitResult b && b.getType() != net.minecraft.util.hit.HitResult.Type.MISS && ua.shadowself.Seep.kind(p.getWorld().getBlockState(b.getBlockPos())) > 0) return new Said(Path.SLIT, "slit", "key.sneak");
        EntityType<?> shape = Morph.of(p);
        if (shape != null && Brew.ready(p) && can(Path.BREW, level) && shape == EntityType.WITCH) return new Said(Path.BREW, "brew", "key.attack");
        if (Disco.plays() && can(Path.DANCE, level)) return new Said(Path.DANCE, "dance", "key.sneak");
        if (Disco.plays() && (s.flags() & ShadowData.DANCE) != 0 && can(Path.MEME, level)) return new Said(Path.MEME, "meme", "key.hotbar.1", "key.hotbar.9");
        if (p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && w.weapon == ShadowWeapon.DAGGER && can(Path.NAIL, level) && Guide.isDone(Path.SPECIAL)
                && !p.getWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(9, 4, 9), m -> m.isAlive()).isEmpty()) return new Said(Path.NAIL, "nail", "key.use");
        if (p.getMainHandStack().isOf(Items.FISHING_ROD) && p.getPitch() > 55 && can(Path.ANGLE, level)) return new Said(Path.ANGLE, "angle", "key.use");
        if (bare && hour < 12000 && can(Path.FRUIT, level) && Guide.isDone(Path.SCOUT) && mc.crosshairTarget instanceof BlockHitResult b && log(p, b)) return new Said(Path.FRUIT, "fruit", "key.sneak");
        if ((p.getWorld().isRaining() || p.getWorld().isThundering()) && p.getWorld().isSkyVisible(p.getBlockPos().up()) && level >= Skill.WEATHER.level && can(Path.SKY, level)) return new Said(Path.SKY, "sky", "key.shadowself.next_set", "key.shadowself.skill2");
        if (level < ShadowData.MAX_LEVEL && s.energy() < ShadowData.maxEnergy(level) * 0.1f && can(Path.MEDITATE, level)) return new Said(Path.MEDITATE, "tired", "key.shadowself.meditate");
        return null;
    }

    private static boolean log(ClientPlayerEntity p, BlockHitResult b) {
        BlockState at = p.getWorld().getBlockState(b.getBlockPos());
        return at.isIn(BlockTags.LOGS) && b.getPos().squaredDistanceTo(p.getEyePos()) < 25;
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, last, shown);
        if (now == null || a < 0.04f || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        int veil = MathHelper.clamp((int) (235 * a), 5, 255) << 24;
        String line = I18n.translate("cue.shadowself." + now.text);
        String[] keys = new String[now.keys.length];
        float w = Type.BODY.width(line, 10) + 6;
        for (int i = 0; i < keys.length; i++) {
            keys[i] = Text.keybind(now.keys[i]).getString();
            w += Type.HEAD.width(keys[i], 9) + 11;
        }
        float x = ctx.getScaledWindowWidth() / 2f - w / 2, y = ctx.getScaledWindowHeight() / 2f - 22 - 5 * (1 - a); // нижче прицілу говорить тінь
        ctx.fill((int) x - 6, (int) y - 11, (int) (x + w) + 4, (int) y + 6, (int) (130 * a) << 24 | 0x0B0614);
        for (String k : keys) {
            float kw = Type.HEAD.width(k, 9) + 7;
            ctx.fill((int) x, (int) y - 8, (int) (x + kw), (int) y + 3, (int) (220 * a) << 24 | 0x4A2F78);
            ctx.fill((int) x, (int) y + 2, (int) (x + kw), (int) y + 3, veil | 0xFFD98A);
            Type.HEAD.draw(ctx, k, x + 3.5f, y, 9, veil | 0xFFFFFF);
            x += kw + 4;
        }
        Type.BODY.draw(ctx, line, x + 2, y, 10, veil | 0xE8DCFA);
        ctx.draw();
    }
}
