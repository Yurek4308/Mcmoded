package ua.shadowself.client;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;
import ua.shadowself.Morph;
import ua.shadowself.Net;
import ua.shadowself.Witness;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Німий свідок на екрані: світ темнішає, і з землі встають силуети тих, хто тут був. Рухаються швидше, ніж насправді, і мовчать. */
public final class Vision {
    /** Пів секунди памʼяті минає за стільки тіків. */
    private static final int STEP = 6, IN = 9, OUT = 9;

    private static final class Ghost {
        final Net.Ghost g;
        final LivingEntity body, prey;
        boolean done;
        Vec3d at, was;
        float yaw, lastYaw;

        Ghost(Net.Ghost g, ClientWorld w) {
            this.g = g;
            body = make(w, g.type(), g.name(), g.id(), g.baby());
            prey = g.whom().isEmpty() ? null : make(w, g.whom(), g.victim(), null, false);
            float[] s = g.path().get(0);
            at = was = new Vec3d(s[0], s[1], s[2]);
            yaw = lastYaw = s[3];
        }

        int ends() {
            return g.start() + g.path().size() * STEP + OUT;
        }
    }

    private static final List<Ghost> ALL = new ArrayList<>();
    private static int clock, id = -900_000;
    private static float dark, lastDark;

    private Vision() {
    }

    static void clear() {
        ALL.clear();
        dark = lastDark = 0;
    }

    /** Скільки силуетів зараз показує: для перевірки. */
    public static int shown() {
        return ALL.size();
    }

    private static LivingEntity make(ClientWorld w, String type, String name, UUID who, boolean baby) {
        LivingEntity e;
        if (type.equals("minecraft:player")) e = new OtherClientPlayerEntity(w, new GameProfile(who == null ? new UUID(0, name.hashCode()) : who, name.isEmpty() ? "shadow" : name)) {
            @Override
            public boolean hasPassengers() { // без імені над головою: свідок німий
                return true;
            }
        };
        else e = Mask.make(Morph.type(type));
        if (e == null) return null;
        e.setId(id--);
        if (e instanceof MobEntity m) m.setBaby(baby);
        return e;
    }

    static void receive(Net.Vision m) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        ALL.clear();
        clock = 0;
        for (Net.Ghost g : m.all()) if (!g.path().isEmpty()) ALL.add(new Ghost(g, w));
    }

    static void tick(MinecraftClient mc) {
        lastDark = dark;
        dark = MathHelper.clamp(dark + (ALL.isEmpty() ? -0.05f : 0.06f), 0, 1);
        if (ALL.isEmpty() || mc.world == null || mc.isPaused()) return;
        clock++;
        ALL.removeIf(g -> clock > g.ends() + 4);
        for (Ghost g : ALL) step(g, mc.world);
    }

    private static void step(Ghost g, ClientWorld w) {
        float t = (clock - g.g.start()) / (float) STEP;
        List<float[]> p = g.g.path();
        int i = MathHelper.clamp((int) Math.floor(t), 0, p.size() - 1), j = Math.min(p.size() - 1, i + 1);
        float f = MathHelper.clamp(t - i, 0, 1);
        float[] a = p.get(i), b = p.get(j);
        g.was = g.at;
        g.lastYaw = g.yaw;
        Vec3d to = new Vec3d(MathHelper.lerp(f, a[0], b[0]), MathHelper.lerp(f, a[1], b[1]), MathHelper.lerp(f, a[2], b[2]));
        g.at = to.distanceTo(g.at) > 4 ? to : g.at.lerp(to, 0.6);
        double dx = g.at.x - g.was.x, dz = g.at.z - g.was.z;
        float want = dx * dx + dz * dz > 0.0016 ? (float) Math.toDegrees(Math.atan2(-dx, dz)) : a[3];
        g.yaw += MathHelper.wrapDegrees(want - g.yaw) * 0.3f;
        boolean swings = Math.abs(t - g.g.beat()) < 0.8f && deed(g) != Witness.Deed.WALK && deed(g) != Witness.Deed.BLAST;
        if (g.body != null) pose(g.body, g.at, g.was, g.yaw, g.lastYaw, swings ? MathHelper.clamp((t - g.g.beat() + 0.8f) / 1.6f, 0, 1) : 0);
        if (g.prey != null) {
            Vec3d at = Vec3d.ofBottomCenter(g.g.place());
            float face = (float) Math.toDegrees(Math.atan2(-(g.at.x - at.x), g.at.z - at.z));
            pose(g.prey, at, at, face, face, 0);
        }
        if (t < 0 || t > p.size()) return;
        if (clock % 5 == 0) w.addParticle(ModParticles.WISP, g.at.x, g.at.y + 0.1, g.at.z, 0, 0.01, 0);
        if (g.done || t < g.g.beat()) return;
        g.done = true;
        Vec3d at = Vec3d.ofCenter(g.g.place());
        switch (deed(g)) {
            case BLAST -> {
                for (int k = 0; k < 60; k++) w.addParticle(k % 3 == 0 ? ModParticles.WISP : ModParticles.DROP, g.at.x, g.at.y + 0.8, g.at.z, w.random.nextGaussian() * 0.28, Math.abs(w.random.nextGaussian()) * 0.3, w.random.nextGaussian() * 0.28);
                w.playSound(g.at.x, g.at.y, g.at.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.AMBIENT, 0.35f, 0.5f, false);
            }
            case KILL -> {
                for (int k = 0; k < 18; k++) w.addParticle(ModParticles.DROP, at.x, at.y + 0.3, at.z, w.random.nextGaussian() * 0.08, 0.12, w.random.nextGaussian() * 0.08);
                w.playSound(at.x, at.y, at.z, ModSounds.SPLAT, SoundCategory.AMBIENT, 0.6f, 0.7f, false);
            }
            case CHEST -> {
                for (int k = 0; k < 16; k++) w.addParticle(ModParticles.RISE, at.x + (w.random.nextFloat() - 0.5) * 0.8, at.y + 0.4, at.z + (w.random.nextFloat() - 0.5) * 0.8, 0, 0.06, 0);
                w.playSound(at.x, at.y, at.z, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.AMBIENT, 0.35f, 0.6f, false);
            }
            case BREAK, TAKE -> {
                for (int k = 0; k < 14; k++) w.addParticle(k % 2 == 0 ? ModParticles.DROP : ParticleTypes.SMOKE, at.x + (w.random.nextFloat() - 0.5) * 0.8, at.y, at.z + (w.random.nextFloat() - 0.5) * 0.8, 0, 0.04, 0);
                w.playSound(at.x, at.y, at.z, ModSounds.SPLAT, SoundCategory.AMBIENT, 0.5f, 1, false);
            }
            default -> {
            }
        }
    }

    private static Witness.Deed deed(Ghost g) {
        return Witness.Deed.values()[MathHelper.clamp(g.g.deed(), 0, Witness.Deed.values().length - 1)];
    }

    private static void pose(LivingEntity e, Vec3d at, Vec3d was, float yaw, float lastYaw, float swing) {
        e.age++;
        e.setPos(at.x, at.y, at.z);
        e.prevX = e.lastRenderX = was.x;
        e.prevY = e.lastRenderY = was.y;
        e.prevZ = e.lastRenderZ = was.z;
        e.setYaw(yaw);
        e.prevYaw = e.prevBodyYaw = e.prevHeadYaw = lastYaw;
        e.bodyYaw = e.headYaw = yaw;
        e.lastHandSwingProgress = e.handSwingProgress;
        e.handSwingProgress = swing;
        e.setOnGround(true);
        double dx = at.x - was.x, dz = at.z - was.z;
        e.limbAnimator.updateLimbs(Math.min(1, (float) Math.sqrt(dx * dx + dz * dz) * 4), 0.4f);
        if (e instanceof MobEntity m) m.setAttacking(swing > 0);
    }

    static void render(WorldRenderContext ctx) {
        if (ALL.isEmpty() || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        for (Ghost g : ALL) {
            float t = clock + delta - g.g.start(), long_ = g.g.path().size() * STEP, beat = g.g.beat() * STEP;
            if (t < -IN) continue;
            float rise = MathHelper.clamp((t + IN) / IN, 0, 1) * MathHelper.clamp((long_ + OUT - t) / OUT, 0, 1), glow = 0.55f;
            boolean blast = deed(g) == Witness.Deed.BLAST;
            if (blast) { // набрякає, як справжній, і лускає
                float swell = MathHelper.clamp(1 - (beat - t) / 22, 0, 1);
                if (g.body != null) Mask.scale(g.body, 1 + 0.32f * swell * swell);
                glow += 1.6f * swell * (0.5f + 0.5f * MathHelper.sin(t * 1.4f));
                if (t > beat) rise *= MathHelper.clamp(1 - (t - beat) / 3, 0, 1);
            }
            int light = Math.max(WorldRenderer.getLightmapCoordinates(ctx.world(), BlockPos.ofFloored(g.at.add(0, 1, 0))), 0x600060);
            if (g.body != null && rise > 0.02f) Guise.pour(g.body, g.was.lerp(g.at, delta), delta, ctx.matrixStack(), ctx.consumers(), cam, light, g.body.age + delta, rise, glow, 0x7A68A8, 0xF2E8FF);
            if (g.prey != null) {
                float left = MathHelper.clamp((t + IN) / IN, 0, 1) * MathHelper.clamp(1 - (t - beat) / 12, 0, 1);
                if (left > 0.02f) Guise.pour(g.prey, Vec3d.ofBottomCenter(g.g.place()), delta, ctx.matrixStack(), ctx.consumers(), cam, light, g.prey.age + delta, left, t > beat ? 1.6f : 0.4f, 0xA898C8, 0xFFE2B0);
            }
        }
    }

    /** Поки тінь показує, по краях екрана густішає ніч, а внизу - хто це й коли. */
    static void overlay(DrawContext ctx, float delta) {
        float d = MathHelper.lerp(delta, lastDark, dark);
        if (d < 0.01f) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight(), a = (int) (190 * d) << 24 | 0x0E0720, band = h / 3;
        ctx.fillGradient(0, 0, w, band, a, 0x0E0720);
        ctx.fillGradient(0, h - band, w, h, 0x0E0720, a);
        ctx.fill(0, 0, w, h, (int) (54 * d) << 24 | 0x2A1650);
        Ghost now = null;
        for (Ghost g : ALL) if (clock >= g.g.start() - IN && (now == null || g.g.start() >= now.g.start())) now = g;
        if (now == null) return;
        String s = now.g.words().getString();
        float seen = MathHelper.clamp(Math.min((clock + delta - now.g.start() + IN) / 8, (now.ends() - clock - delta) / 8), 0, 1) * d;
        if (seen < 0.05f) return;
        float size = Type.SLANT.fit(s, 13, w * 0.86f);
        ctx.draw();
        Type.SLANT.shaded(ctx, s, w / 2f - Type.SLANT.width(s, size) / 2, h * 0.76f, size, (int) (255 * seen) << 24 | 0xEBDDFF);
        ctx.draw();
    }
}
