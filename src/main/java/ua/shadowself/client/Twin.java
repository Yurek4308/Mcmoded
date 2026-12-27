package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ua.shadowself.AbyssWhale;
import ua.shadowself.ModParticles;
import ua.shadowself.ModSounds;

/**
 * Обмін місцями: у Безодні гравець стає чорним силуетом, а поруч ходить тінь із його обличчям.
 * Вона йде боком, у спокої обходить і дивиться в очі, а рухи повторює із запізненням. Живе лише на екрані свого гравця.
 */
public final class Twin extends OtherClientPlayerEntity {
    private static Twin she;
    /** Поки йде випробування чи бій, вона не плутається під ногами. */
    static boolean busy;

    private Vec3d speed = Vec3d.ZERO;
    private float grown, lastGrown;
    private int stuck, idle, mood, gone;
    private boolean rides, leaving;
    /** Що робив гравець останні тіки: присідав, махав, стрибав. */
    private final int[] past = new int[7];
    private int clock;

    private Twin(ClientWorld world, ClientPlayerEntity p) {
        super(world, p.getGameProfile());
        setId(-770_077);
        dataTracker.set(PLAYER_MODEL_PARTS, p.getDataTracker().get(PLAYER_MODEL_PARTS));
    }

    static void clear() {
        she = null;
        busy = false;
    }

    /** Чи видно її зараз: для перевірки в грі. */
    public static float shown() {
        return she == null ? 0 : she.grown;
    }

    public static Vec3d where() {
        return she == null ? Vec3d.ZERO : she.getPos();
    }

    static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (!AbyssSea.here(client.world) || p == null || !Options.twin()) {
            she = null;
            return;
        }
        if (she == null || she.getWorld() != client.world) {
            she = new Twin(client.world, p);
            she.gone = 50;
        }
        she.step(p);
    }

    private void step(ClientPlayerEntity p) {
        resetPosition();
        prevBodyYaw = bodyYaw;
        prevHeadYaw = headYaw;
        lastGrown = grown;
        age++;
        clock++;
        past[clock % past.length] = (p.isSneaking() ? 1 : 0) | (p.handSwinging && p.handSwingTicks <= 1 ? 2 : 0) | (!p.isOnGround() && p.getVelocity().y > 0.25 ? 4 : 0);
        int echo = past[(clock + 1) % past.length];
        Entity seat = p.getVehicle();
        boolean hide = busy || ua.shadowself.Dreams.inside(p.getX(), p.getZ()) || Wild.danger || p.getY() < ua.shadowself.AbyssLand.DOME_TOP || p.isSpectator() || p.getAbilities().flying || p.isInvisible() || ShadowSelfClient.controlling() || seat != null && !(seat instanceof AbyssWhale) || (ua.shadowself.Net.flags(p) & ua.shadowself.ShadowData.PUDDLE) != 0;
        if (gone > 0) {
            gone--;
            if (gone == 0 && (hide || !arrive(p))) gone = 20;
            return;
        }
        leaving |= hide || squaredDistanceTo(p) > 20 * 20 || stuck > 50 || rides != (seat != null);
        grown = MathHelper.clamp(grown + (leaving ? -0.09f : 0.055f), 0, 1);
        if (grown > 0 && grown < 1) for (int i = 0; i < 2; i++) getWorld().addParticle(ModParticles.RISE, getX() + (random.nextFloat() - 0.5) * 0.7, getY() + random.nextFloat() * 1.8 * grown, getZ() + (random.nextFloat() - 0.5) * 0.7, 0, 0.03, 0);
        if (leaving && grown == 0) {
            leaving = false;
            gone = 24;
            return;
        }
        if (rides) {
            if (seat instanceof AbyssWhale w) sit(w, p); // господар зіскочив раніше: вона просто тане там, де сиділа
        } else walk(p, (echo & 4) != 0);
        setSneaking((echo & 1) != 0);
        setPose((echo & 1) != 0 && !rides ? net.minecraft.entity.EntityPose.CROUCHING : net.minecraft.entity.EntityPose.STANDING);
        if ((echo & 2) != 0) swingHand(Hand.MAIN_HAND);
        tickHandSwing();
        // Дивиться в очі, але голова не крутиться далі за плечі
        Vec3d eye = p.getEyePos().subtract(getEyePos());
        float want = (float) Math.toDegrees(Math.atan2(-eye.x, eye.z)), off = MathHelper.wrapDegrees(want - bodyYaw);
        boolean faces = idle > 30 || Math.abs(off) < 75;
        headYaw += MathHelper.wrapDegrees((faces ? bodyYaw + MathHelper.clamp(off, -70, 70) : bodyYaw) - headYaw) * 0.22f;
        setYaw(headYaw);
        setPitch(MathHelper.lerp(0.2f, getPitch(), faces ? (float) -Math.toDegrees(Math.atan2(eye.y, eye.horizontalLength())) : 0));
    }

    /** Виростає з землі неподалік. */
    private boolean arrive(ClientPlayerEntity p) {
        rides = p.getVehicle() instanceof AbyssWhale;
        stuck = idle = 0;
        speed = Vec3d.ZERO;
        if (rides) {
            sit((AbyssWhale) p.getVehicle(), p);
            resetPosition();
            return true;
        }
        if (!p.isOnGround()) return false;
        for (float side : new float[]{70, -70, 120, -120, 180}) {
            Vec3d at = floor(p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + side).multiply(2)), p.getY());
            if (at == null) continue;
            setPosition(at);
            bodyYaw = headYaw = p.getYaw();
            resetPosition();
            prevBodyYaw = prevHeadYaw = bodyYaw;
            getWorld().playSoundFromEntity(p, this, ModSounds.FLOW_OUT, net.minecraft.sound.SoundCategory.PLAYERS, 0.35f, 0.8f);
            return true;
        }
        return false;
    }

    private void sit(AbyssWhale w, ClientPlayerEntity p) {
        Vec3d at = w.back(0.9);
        setPosition(at.x, at.y - 0.55, at.z);
        speed = Vec3d.ZERO;
        bodyYaw += MathHelper.wrapDegrees(w.getYaw() - bodyYaw) * 0.3f;
        limbAnimator.updateLimbs(0, 0.4f);
    }

    private void walk(ClientPlayerEntity p, boolean jump) {
        Vec3d go = new Vec3d(p.getX() - p.prevX, 0, p.getZ() - p.prevZ);
        idle = go.length() < 0.03 ? idle + 1 : 0;
        // У дорозі йде поруч, у спокої виходить наперед і стає лицем до лиця
        float turn = idle > 70 ? 32 : 78;
        double far = idle > 70 ? 2.7 : 1.9;
        Vec3d to = floor(p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + turn).multiply(far)).add(go.multiply(4)), p.getY());
        if (to == null) to = floor(p.getPos().add(Vec3d.fromPolar(0, p.getYaw() - turn).multiply(far)), p.getY());
        if (idle > 70 && idle % 20 != 0 && mood > 0) to = getPos(); // стала й стоїть: не переступає за кожним порухом голови
        if (to == null) to = p.getPos();
        double close = Math.hypot(getX() - p.getX(), getZ() - p.getZ());
        if (close < 1.25) { // не лізе в обличчя: відступає туди, де стоїть
            Vec3d off = getPos().subtract(p.getPos()).multiply(1, 0, 1), out = close < 0.05 ? Vec3d.fromPolar(0, p.getYaw() + 90) : off.normalize();
            to = getPos().add(out.multiply(1.6));
        }
        Vec3d way = to.subtract(getPos()).multiply(1, 0, 1);
        double left = way.length();
        if (idle > 70 && left < 0.5) mood = 1;
        else if (idle <= 70) mood = 0;
        double pace = Math.min(left * 0.35, left > 5 ? 0.42 : left > 2.4 ? 0.3 : 0.2);
        Vec3d want = left < 0.18 ? Vec3d.ZERO : way.normalize().multiply(pace);
        speed = new Vec3d(MathHelper.lerp(0.35, speed.x, want.x), speed.y, MathHelper.lerp(0.35, speed.z, want.z));
        double x = getX() + speed.x, z = getZ() + speed.z, y = getY();
        Vec3d next = floor(new Vec3d(x, y, z), y);
        if (next == null || next.y - y > 1.3 || !getWorld().isSpaceEmpty(this, getDimensions(net.minecraft.entity.EntityPose.STANDING).getBoxAt(x, next.y + 0.02, z).contract(0.05))) {
            stuck++;
            x = getX();
            z = getZ();
            next = floor(getPos(), y);
            speed = new Vec3d(0, speed.y, 0);
        } else stuck = Math.max(0, stuck - 1);
        double ground = next == null ? y - 4 : next.y, vy = speed.y;
        boolean stands = y <= ground + 0.02;
        if (stands) {
            vy = jump ? 0.36 : 0;
            y = ground > y ? Math.min(ground, y + 0.32) : ground;
        } else vy -= 0.045;
        y = Math.max(y + vy, Math.min(ground, y + 0.32));
        speed = new Vec3d(speed.x, vy, speed.z);
        setPosition(x, y, z);
        double run = Math.hypot(getX() - prevX, getZ() - prevZ);
        limbAnimator.updateLimbs((float) Math.min(run * 4, 1), 0.4f);
        float face = run > 0.04 ? (float) Math.toDegrees(Math.atan2(-(getX() - prevX), getZ() - prevZ)) : idle > 30 ? (float) Math.toDegrees(Math.atan2(-(p.getX() - getX()), p.getZ() - getZ())) : bodyYaw;
        bodyYaw += MathHelper.wrapDegrees(face - bodyYaw) * 0.25f;
    }

    /** Земля під цією точкою, або null, якщо там прірва чи стіна. */
    private Vec3d floor(Vec3d at, double y) {
        BlockHitResult hit = getWorld().raycast(new RaycastContext(new Vec3d(at.x, y + 1.4, at.z), new Vec3d(at.x, y - 3.5, at.z), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        if (hit.getType() == HitResult.Type.MISS || hit.isInsideBlock()) return null;
        return hit.getPos();
    }

    @Override
    public boolean hasVehicle() {
        return rides || super.hasVehicle();
    }

    /** Імені над нею немає: воно ж твоє. */
    @Override
    public boolean hasPassengers() {
        return true;
    }

    static void render(WorldRenderContext ctx) {
        Twin t = she;
        if (t == null || t.gone > 0 || ctx.matrixStack() == null || ctx.consumers() == null || !AbyssSea.here(ctx.world())) return;
        float delta = ctx.tickCounter().getTickDelta(false), k = MathHelper.lerp(delta, t.lastGrown, t.grown);
        if (k <= 0.01f) return;
        k = k * k * (3 - 2 * k);
        Vec3d at = t.getLerpedPos(delta), cam = ctx.camera().getPos();
        if (at.squaredDistanceTo(cam) < 0.8) return;
        MatrixStack m = ctx.matrixStack();
        m.push();
        m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        m.scale(1 + 0.5f * (1 - k), k, 1 + 0.5f * (1 - k));
        int light = WorldRenderer.getLightmapCoordinates(ctx.world(), BlockPos.ofFloored(at.add(0, 1.2, 0)));
        MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(t).render(t, MathHelper.lerpAngleDegrees(delta, t.prevYaw, t.getYaw()), delta, m, ctx.consumers(), light);
        m.pop();
    }
}
