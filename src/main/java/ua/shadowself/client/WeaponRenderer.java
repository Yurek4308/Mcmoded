package ua.shadowself.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.ModItems;
import ua.shadowself.ModParticles;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

/**
 * Зброя в руці: форму кує Forge, а тут відомо, хто її тримає. Щойно взята, вона витікає з руків'я до вістря,
 * а стара форма в цей час тане. Око хижака стежить за найближчим ворогом.
 */
public class WeaponRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    /** Форма зброї в чиїйсь руці й те, у що вона щойно перетворилась. */
    private static class Form {
        ShadowWeapon now, old;
        int stage, oldStage;
        float grown = 1, last = 1;
        LivingEntity prey;
    }

    private static final Map<Integer, Form> FORMS = new HashMap<>();
    /** Кого малюють цієї миті: гра передає сюди лише сам предмет. */
    private static LivingEntity holder;
    private final ShadowWeapon weapon;

    private WeaponRenderer(ShadowWeapon weapon) {
        this.weapon = weapon;
    }

    static void init() {
        for (ShadowWeapon w : ShadowWeapon.values()) BuiltinItemRendererRegistry.INSTANCE.register(ModItems.WEAPONS[w.ordinal()], new WeaponRenderer(w));
    }

    static void clear() {
        FORMS.clear();
        holder = null;
    }

    public static Identifier icon(ShadowWeapon w, int stage) {
        return ShadowSelf.id("textures/item/weapon/" + w.id + "_" + stage % 3 + ".png");
    }

    public static void hold(LivingEntity e) {
        holder = e;
    }

    static void tick(ClientWorld world) {
        Metal.tick();
        FORMS.keySet().removeIf(id -> world.getEntityById(id) == null);
        for (Entity e : world.getEntities()) {
            if (!(e instanceof LivingEntity l)) continue;
            ItemStack stack = l.getMainHandStack();
            ShadowWeapon now = stack.getItem() instanceof ShadowWeaponItem i ? i.weapon : null;
            Form f = FORMS.get(e.getId());
            if (f == null) {
                if (now == null) continue;
                FORMS.put(e.getId(), f = new Form());
                // Чужу зброю, яку щойно побачили, не вирощуємо: вона вже була в руці
                if (e.age > 5 && e != MinecraftClient.getInstance().player) {
                    f.now = now;
                    f.stage = ShadowWeaponItem.stage(stack);
                }
            }
            f.last = f.grown;
            f.grown = Math.min(1, f.grown + 0.1f);
            int stage = ShadowWeaponItem.stage(stack);
            if (now != f.now || now != null && stage != f.stage) {
                f.old = f.now;
                f.oldStage = f.stage;
                f.now = now;
                f.stage = stage;
                f.grown = f.last = 0;
                if (now != null && e instanceof PlayerEntity p && !p.isInvisible() && !p.isSpectator()) flourish(p, now);
            }
            if (now != null && (world.getTime() + e.getId()) % 5 == 0) f.prey = prey(world, l);
        }
    }

    /** Нову зброю тіло витягує з калюжі власної тіні. */
    private static void flourish(PlayerEntity p, ShadowWeapon w) {
        ShadowPose.draw(p, w);
        ShadowFx.puddle(p.getPos(), 1.15f, 20);
        ClientWorld world = (ClientWorld) p.getWorld();
        for (int i = 0; i < 16; i++) {
            float a = i * 0.3927f + world.random.nextFloat() * 0.3f, k = 0.1f + 0.08f * world.random.nextFloat();
            world.addParticle(ModParticles.DROP, p.getX() + MathHelper.cos(a) * 0.45, p.getY() + 0.1, p.getZ() + MathHelper.sin(a) * 0.45, MathHelper.cos(a) * k, 0.18 + 0.14 * world.random.nextFloat(), MathHelper.sin(a) * k);
        }
        if (p == MinecraftClient.getInstance().player) ShadowFx.kick(w.ordinal() % 2 == 0 ? 1.4f : -1.4f, -0.8f);
    }

    /** Де клапоть i у мить t: зривається з леза, облітає руку й сідає на нову форму. */
    private static float[] wisp(int i, float t, float wild) {
        t = MathHelper.clamp(t, 0, 1);
        float s = i / 21f, fly = MathHelper.sin(Math.min(1, t * 1.05f) * MathHelper.PI), late = MathHelper.clamp((t - 0.35f) / 0.65f, 0, 1), spin = i * 2.4f + t * (8 + 2.5f * wild), far = (0.045f + (0.3f + 0.15f * wild) * fly) * (1 - 0.6f * late * late);
        return new float[]{MathHelper.lerp(s, -0.4f, 0.82f) + 0.14f * wild * fly, MathHelper.cos(spin) * far, MathHelper.sin(spin) * far};
    }

    /**
     * Перетікання: стара форма вибухає клаптями туші й іскрами, вони обвивають руку вихором, а тоді злітаються в нову.
     * Осі - кузні, t - від 0 до 1.
     */
    private static void shed(Forge.Out o, float t, float time, Forge.Skin was, Forge.Skin now) {
        float late = MathHelper.clamp((t - 0.35f) / 0.65f, 0, 1), front = MathHelper.lerp(ease(late), -0.25f, 0.88f);
        for (int i = 0; i < 22; i++) {
            float wild = MathHelper.sin(i * 12.9f), left = Math.min(1, (1 - t) * 3) * Math.min(1, t * 8), wide = 0.09f + 0.045f * wild;
            int glow = Forge.blend(was.edge(), now.edge(), late);
            // Кожен клапоть - вигнута стрічка: голова летить, хвіст повторює її шлях
            float[] last = null;
            for (int j = 0; j <= 9; j++) {
                float[] p = wisp(i, t - 0.028f * (9 - j), wild);
                if (last != null) {
                    float a = (j - 1) / 9f, b = j / 9f;
                    o.smoke(last, p, wide * MathHelper.sin(a * 2.6f), wide * MathHelper.sin(b * 2.6f), Forge.BLACK, 0.95f * left * a, 0.95f * left * b);
                    if (j > 6) o.beam(last, p, 0.014f, glow, 0.7f * left * (j - 6) / 3);
                }
                last = p;
            }
            if (i % 4 == 0) o.spot(last, 0.07f, glow, left);
        }
        // Вістря, що росте: розжарена межа між порожнечею й новою зброєю
        if (late > 0 && late < 1) {
            o.spot(new float[]{front, 0, 0}, 0.42f * MathHelper.sin(late * MathHelper.PI) + 0.08f, now.glow(), 1);
            o.spot(new float[]{front, 0, 0}, 0.13f, now.core(), 1);
            o.beam(new float[]{-0.3f, 0, 0}, new float[]{front, 0, 0}, 0.09f * (1 - late), now.edge(), 1 - late);
        }
        // Удар кільцем у мить, коли стара форма зникає
        float ring = (t - 0.3f) / 0.4f;
        if (ring > 0 && ring < 1) {
            float[] last = null;
            for (int i = 0; i <= 24; i++) {
                float w = i * MathHelper.TAU / 24, r = 0.12f + 0.62f * (1 - (1 - ring) * (1 - ring));
                float[] p = {0.1f, MathHelper.cos(w) * r, MathHelper.sin(w) * r};
                if (last != null) {
                    o.smoke(last, p, 0.13f * (1 - ring), 0.13f * (1 - ring), Forge.BLACK, 0.9f * (1 - ring), 0.9f * (1 - ring));
                    o.beam(last, p, 0.035f * (1 - ring), now.edge(), 1 - ring);
                }
                last = p;
            }
        }
    }

    private static LivingEntity prey(ClientWorld world, LivingEntity e) {
        boolean hunter = e instanceof PlayerEntity;
        List<LivingEntity> near = world.getEntitiesByClass(LivingEntity.class, e.getBoundingBox().expand(14), t -> t != e && t.isAlive() && (hunter ? t instanceof Monster && !(t instanceof ShadowEntity) : t instanceof PlayerEntity));
        LivingEntity best = null;
        for (LivingEntity t : near) if (best == null || t.squaredDistanceTo(e) < best.squaredDistanceTo(e)) best = t;
        return best;
    }

    /** Кинуту зброю рука вирощує заново. */
    static void regrow(int entity) {
        Form f = FORMS.get(entity);
        if (f == null) return;
        f.old = null;
        f.grown = f.last = -0.6f;
    }

    private static float raw(int entity, float tickDelta) {
        Form f = FORMS.get(entity);
        return f == null ? 1 : MathHelper.lerp(tickDelta, f.last, f.grown);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Наскільки зброя вже витекла в руку. */
    static float formed(int entity, float tickDelta) {
        return ease(raw(entity, tickDelta));
    }

    /**
     * Наскільки зброя зараз опущена від першого лиця: спершу донизу йде стара форма (плюс), а тоді з іншого боку
     * виринає нова (мінус), трохи перелітає своє місце й стає на нього.
     */
    static float away(int entity, float tickDelta) {
        Form f = FORMS.get(entity);
        float t = MathHelper.clamp(raw(entity, tickDelta), 0, 1);
        if (f == null || t >= 1) return 0;
        boolean had = f.old != null;
        if (had && t < 0.4f) return 0.75f * ease(t / 0.4f);
        float k = had ? (t - 0.4f) / 0.6f : t, u = 1 - k;
        return (had ? 0.75f : 1) * (u * u * u - 0.55f * u * u * k * 1.5f);
    }

    /** Стара форма вже зникла, і тепер виринає нова. */
    static boolean rises(int entity, float tickDelta) {
        Form f = FORMS.get(entity);
        return f == null || f.old == null || raw(entity, tickDelta) >= 0.4f;
    }

    /** Стан зброї в руці e. Матриця - осі кузні: з них видно, куди повернути око. */
    static Forge.State state(LivingEntity e, ItemStack stack, ShadowWeapon w, float tickDelta, float grow, MatrixStack matrices) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float time = mc.world == null ? 0 : mc.world.getTime() % 100000 + tickDelta;
        int rank = ShadowWeaponItem.rank(stack);
        float wink = time % 97, lids = wink < 6 ? 1 - Math.abs(wink - 3) / 3 : 0, a = 0.7f * MathHelper.sin(time * 0.031f), b = 0.9f * MathHelper.sin(time * 0.019f + 1);
        boolean mine = e == mc.player && mc.options.getPerspective().isFirstPerson(), rich = mine || Metal.far(matrices) < Metal.RICH;
        if (e == null) return new Forge.State(time, grow, 0, 0, 0, a, b, lids, rank, rich, null);
        float pull = 0, charge = 0, spread = ShadowPose.spread(e.getId(), tickDelta);
        if (e.isUsingItem() && e.getActiveItem() == stack) {
            float used = e.getItemUseTime() + tickDelta;
            if (w == ShadowWeapon.BOW) {
                pull = Math.min(1, used / 13);
                charge = MathHelper.clamp((used - 18) / 22, 0, 1);
            } else if (w == ShadowWeapon.GAUNTLETS || w == ShadowWeapon.CHAIN) charge = Math.min(1, used / ShadowWeaponItem.CHARGE);
        }
        Form f = FORMS.get(e.getId());
        if (f != null && f.prey != null && f.prey.isAlive() && ShadowWeaponItem.stage(stack) == 1) {
            Matrix4f m = matrices.peek().getPositionMatrix();
            Vec3d cam = mc.gameRenderer.getCamera().getPos(), at = f.prey.getLerpedPos(tickDelta).add(0, f.prey.getHeight() * 0.7, 0).subtract(cam);
            Vector3f to = new Vector3f((float) at.x - m.m30(), (float) at.y - m.m31(), (float) at.z - m.m32()).normalize();
            a = Math.max(-1, Math.min(1, 1.6f * to.dot(new Vector3f(m.m00(), m.m01(), m.m02()).normalize())));
            b = Math.max(-1, Math.min(1, 1.6f * to.dot(new Vector3f(m.m10(), m.m11(), m.m12()).normalize())));
            lids = Math.max(lids, 0.22f); // здобич поруч: око примружене
        }
        return new Forge.State(time, grow, spread, pull, charge, a, b, lids, rank, rich, rich && ShadowWeaponItem.stage(stack) == 2 ? drift(e, w, tickDelta, mine, matrices) : null);
    }

    /** Вогонь і зграя не прибиті до руки: у замаху летять слідом, на бігу й за поглядом відстають. */
    private static Forge.Drift drift(LivingEntity e, ShadowWeapon w, float tickDelta, boolean mine, MatrixStack matrices) {
        Forge.Drift swing = ShadowPose.drift(e, w, tickDelta, mine);
        Matrix4f at = new Matrix4f(matrices.peek().getPositionMatrix()), back = new Matrix4f(at).invert();
        if (!back.isFinite()) return swing;
        double vx = e.getX() - e.prevX, vy = e.getY() - e.prevY, vz = e.getZ() - e.prevZ;
        if (!mine && swing == null && vx * vx + vy * vy + vz * vz < 1e-5) return null;
        float[][] world = new float[9][];
        return lag -> {
            float f = MathHelper.clamp(lag * 2, 0, world.length - 1.001f);
            int i = (int) f;
            for (int j = i; j <= i + 1; j++) if (world[j] == null) {
                float t = j * 0.5f, k = 0.5f * t;
                Matrix4f m = mine ? ShadowFeel.behind((ClientPlayerEntity) e, t, tickDelta)
                        : new Matrix4f().translation((float) MathHelper.clamp(-vx * k, -0.5, 0.5), (float) MathHelper.clamp(-vy * k, -0.5, 0.5), (float) MathHelper.clamp(-vz * k, -0.5, 0.5));
                m = new Matrix4f(back).mul(m).mul(at);
                world[j] = new float[]{m.m00(), m.m10(), m.m20(), m.m30(), m.m01(), m.m11(), m.m21(), m.m31(), m.m02(), m.m12(), m.m22(), m.m32(), 0, 0, 0, 1};
            }
            float[] r = new float[16];
            for (int k = 0; k < 16; k++) r[k] = world[i][k] + (world[i + 1][k] - world[i][k]) * (f - i);
            return swing == null ? r : Rig.mul(r, swing.back(lag));
        };
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices, VertexConsumerProvider buffers, int light, int overlay) {
        LivingEntity e = holder;
        holder = null;
        if (mode == ModelTransformationMode.GUI || mode == ModelTransformationMode.FIXED) {
            VertexConsumer out = buffers.getBuffer(RenderLayer.getEntityTranslucent(icon(weapon, ShadowWeaponItem.stage(stack))));
            MatrixStack.Entry at = matrices.peek();
            float[][] q = {{0, 0, 0, 1}, {1, 0, 1, 1}, {1, 1, 1, 0}, {0, 1, 0, 0}};
            for (float[] v : q) out.vertex(at.getPositionMatrix(), v[0], v[1], 0.5f).color(255, 255, 255, 255).texture(v[2], v[3]).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(at, 0, 0, 1);
            return;
        }
        // На руках рукавиці малює сам скелет, обидві одразу
        if (weapon == ShadowWeapon.GAUNTLETS && mode != ModelTransformationMode.GROUND) return;
        matrices.push();
        ShadowPose.multiply(matrices, Steel.ITEM);
        if (weapon == ShadowWeapon.CHAIN && e != null && mode != ModelTransformationMode.GROUND) Whip.grip(e, matrices, mode.isFirstPerson());
        draw(e, stack, weapon, matrices, buffers, light);
        matrices.pop();
    }

    /** Зброя цілком, разом із формою, що саме тане. Матриця - осі кузні. */
    private static void draw(LivingEntity e, ItemStack stack, ShadowWeapon w, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = mc.getRenderTickCounter().getTickDelta(false), t = e == null ? 1 : raw(e.getId(), delta), grow = ease(t);
        boolean shared = e != mc.player && Metal.distant(matrices);
        Form f = e == null ? null : FORMS.get(e.getId());
        if (f != null && f.old != null && t < 0.5f && f.old != ShadowWeapon.GAUNTLETS) {
            boolean first = e == mc.player && mc.options.getPerspective().isFirstPerson() && mc.currentScreen == null, other = (f.old == ShadowWeapon.BOW) != (w == ShadowWeapon.BOW);
            // Лук тримають зовсім інакше, тож стара форма тане там, де її тримали, а не там, де з'явиться нова
            boolean place = first && e.getMainArm() == Arm.RIGHT && (other || ShadowPose.current(e.getId()) == null);
            if (place || !first || !other) {
                matrices.push();
                if (place) ShadowPose.multiply(matrices, Rig.mul(Rig.invert(ready(w)), ready(f.old)));
                Metal.weapon(f.old, f.oldStage, state(e, stack, f.old, delta, 1 - ease(t * 2), matrices), false, matrices, buffers, light);
                matrices.pop();
            }
        }
        if (t < 1 && t > -0.3f) {
            float time = delta + (mc.world == null ? 0 : mc.world.getTime() % 1000), k = Math.max(0, t);
            Forge.Skin now = Forge.skin(ShadowWeaponItem.stage(stack)), was = f == null || f.old == null ? now : Forge.skin(f.oldStage);
            Metal.draw(matrices, buffers, light, 1, o -> shed(o, k, time, was, now));
        }
        if (grow > 0.01f) Metal.weapon(w, ShadowWeaponItem.stage(stack), state(e, stack, w, delta, grow, matrices), shared, matrices, buffers, light);
        float burns = e == null || grow < 0.5f ? 0 : Together.burning(e.getId(), delta);
        if (burns > 0.02f) { // спільний удар: чорний вогонь іде по лезу
            Rig.Gear g = Rig.gear(w);
            float from = w == ShadowWeapon.BOW ? -0.5f : w == ShadowWeapon.SCYTHE ? 0.35f : g.hook() ? 0 : g.from(), to = w == ShadowWeapon.BOW ? 0.5f : g.hook() ? 0.75f : g.to();
            Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> Forge.torch(o, state(e, stack, w, delta, burns, matrices), from, to, w == ShadowWeapon.BOW || w == ShadowWeapon.SCYTHE));
        }
    }

    /** Від осей кузні до осей камери, коли зброю просто тримають перед собою. */
    private static float[] ready(ShadowWeapon w) {
        Rig.Gear g = Rig.gear(w);
        return w == ShadowWeapon.BOW ? Rig.bow(0, 0, false) : Rig.mul(Rig.view(null, 0, null, 0, g, 0), Rig.display(g), Steel.ITEM);
    }

    /** Колір сліду й бризок відповідає поколінню зброї. */
    static int color(ItemStack stack) {
        return stack.getItem() instanceof ShadowWeaponItem ? COLORS[ShadowWeaponItem.stage(stack)] : Liquid.VIOLET;
    }

    static final int[] COLORS = {Liquid.VIOLET, 0xFF4058, 0xFF9430, ShadeRenderer.TEAL, 0x5FB4FF};

    /** Лук від першого лиця: гра тримає його боком, а тут він піднімається до ока. */
    public static void bow(LivingEntity e, ItemStack stack, Arm arm, MatrixStack matrices, VertexConsumerProvider buffers, int light, float tickDelta) {
        float pull = e.isUsingItem() && e.getActiveItem() == stack ? Math.min(1, (e.getItemUseTime() + tickDelta) / 13) : 0, breath = MathHelper.sin((e.age + tickDelta) * 0.08f) * 0.008f;
        matrices.push();
        if (e instanceof ClientPlayerEntity p) ShadowPose.multiply(matrices, ShadowFeel.matrix(p, arm == Arm.LEFT ? -1 : 1, tickDelta));
        float away = away(e.getId(), tickDelta) * (pull > 0 ? 0 : 1);
        if (Math.abs(away) > 0.001f) ShadowPose.multiply(matrices, Rig.mul(Rig.move(0, -0.5f * Math.abs(away), 0), Rig.rotX(-60 * away)));
        Moves act = ShadowPose.current(e.getId());
        if (act != null) {
            float k = act.weight(ShadowPose.time(e.getId(), tickDelta)), side = arm == Arm.LEFT ? -1 : 1;
            ShadowPose.multiply(matrices, Rig.mul(Rig.move(-0.3f * k * side, 0.08f * k, -0.1f * k), Rig.rotY(38 * k * side), Rig.rotX(-12 * k)));
        }
        Forge.Skin skin = Forge.skin(ShadowWeaponItem.stage(stack));
        float time = e.age + tickDelta, tug = e.getOffHandStack().isEmpty() ? pull : 0;
        matrices.push();
        if (arm == Arm.LEFT) ShadowPose.multiply(matrices, new float[]{-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1});
        Metal.draw(matrices, buffers, light, 1, skin.glow(), time, o -> Grip.bow(o, ShadowWeaponItem.stage(stack), new Forge.State(time, 1, 0, 0, 0, 0, 0, 0, 0), Rig.bow(pull, breath, false), tug, 1));
        matrices.pop();
        ShadowPose.multiply(matrices, Rig.bow(pull, breath, arm == Arm.LEFT));
        draw(e, stack, ShadowWeapon.BOW, matrices, buffers, light);
        matrices.pop();
        ShadowPose.views++;
    }
}
