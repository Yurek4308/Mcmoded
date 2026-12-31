package ua.shadowself.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Подоба гравця з рідкої тіні: сам він може бути поруч, далеко чи й зовсім не в грі. У світі не стоїть, лише позує. */
final class Likeness extends OtherClientPlayerEntity {
    private static final Map<String, Likeness> ALL = new HashMap<>();

    /** Наскільки: сидить; махає; насторожився; занесені й опущені кулаки, правий і лівий (-1 - угорі, 1 - унизу). */
    /** Сидить просто на землі: коліна вгору. */
    boolean ground;
    float sit, wave, alert, right, left, breath = 1;
    private int used;

    private Likeness(ClientWorld w, GameProfile p) {
        super(w, p);
        dataTracker.set(PLAYER_MODEL_PARTS, (byte) 126);
    }

    static void clear() {
        ALL.clear();
    }

    static void tick(int clock) {
        if (clock % 100 == 0) ALL.values().removeIf(l -> l.age - l.used > 200);
    }

    /** Своя подоба на кожне місце, де її показують. */
    static Likeness of(String where, ClientWorld w, GameProfile p) {
        Likeness l = ALL.get(where);
        if (l == null || l.getWorld() != w || !l.getGameProfile().getId().equals(p.getId())) {
            l = new Likeness(w, p);
            l.setId(-100000 - Math.abs(where.hashCode() % 100000));
            ALL.put(where, l);
        }
        l.age = (int) (w.getTime() % 100000);
        l.used = l.age;
        return l;
    }

    static GameProfile profile(PlayerEntity p) {
        return p.getGameProfile();
    }

    /** Ім'я, номер і шкура, як їх переслав сервер: той, кого показуємо, може бути не в грі. */
    static GameProfile profile(NbtCompound n) {
        UUID id = n.containsUuid("id") ? n.getUuid("id") : new UUID(0, 0);
        GameProfile p = new GameProfile(id, n.getString("name"));
        if (!n.getString("skin").isEmpty()) p.getProperties().put("textures", n.getString("sign").isEmpty() ? new Property("textures", n.getString("skin")) : new Property("textures", n.getString("skin"), n.getString("sign")));
        return p;
    }

    @Override
    public SkinTextures getSkinTextures() {
        if (getPlayerListEntry() != null) return super.getSkinTextures();
        return MinecraftClient.getInstance().getSkinProvider().getSkinTextures(getGameProfile());
    }

    @Override
    public boolean hasPassengers() { // імені над собою не має
        return true;
    }

    /** Де стоїть і куди дивиться: yaw тіла, head і pitch голови. */
    Likeness stand(Vec3d at, float yaw, float head, float pitch) {
        setPos(at.x, at.y, at.z);
        prevX = lastRenderX = at.x;
        prevY = lastRenderY = at.y;
        prevZ = lastRenderZ = at.z;
        bodyYaw = prevBodyYaw = yaw;
        headYaw = prevHeadYaw = head;
        setYaw(head);
        prevYaw = head;
        setPitch(pitch);
        prevPitch = pitch;
        return this;
    }

    /** Малює рідкою: rise 0..1 - наскільки виросла з калюжі, glow - ясність жил, tint - відтінок. Матриця - ноги. */
    void draw(MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light, float time, float delta, float rise, float glow, int tint, int iris) {
        if (rise <= 0.02f) return;
        Vector3f at = new Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new Vector3f());
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        var r = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(this);
        Drench.pour(this, buffers, new Vec3d(at.x, at.y, at.z), cam, light, time, rise, glow, tint, iris, out -> r.render(this, bodyYaw, delta, own, out, light));
    }

    static void pose(Likeness s, float[] p, float delta) {
        float t = s.age + delta, sit = Moves.ease(s.sit);
        if (sit > 0.01f) { // сидить на лаві: коліна зігнуті, лікті на них
            Moves.torso(p, p.clone(), sit, 0.2f + 0.02f * MathHelper.sin(t * 0.06f), 0, 0);
            for (int i = 0; i < 2; i++) {
                int leg = i == 0 ? Moves.RIGHT_LEG : Moves.LEFT_LEG, knee = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
                Moves.angle(p, leg, sit, s.ground ? -2.05f : -1.5f, 0.16f * (i == 0 ? 1 : -1), 0.08f * (i == 0 ? 1 : -1));
                p[knee] += ((s.ground ? 1.95f : 1.35f) - p[knee]) * sit;
                Moves.arm(p, i == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM, sit, -0.72f, i == 0 ? -0.18f : 0.18f, 0, 0.75f);
            }
            for (int i = Moves.HEAD; i <= Moves.LEFT_LEG; i += 6) p[i + 1] += 9.8f * sit;
        }
        if (s.alert > 0.01f) { // напоготові: пригнулась, руки-пазурі розведені
            float a = Moves.ease(s.alert);
            Moves.torso(p, p.clone(), a, 0.42f, 0.06f * MathHelper.sin(t * 0.3f), 0);
            Moves.arm(p, Moves.RIGHT_ARM, a, -0.7f, 0.3f, 0.35f, 0.7f);
            Moves.arm(p, Moves.LEFT_ARM, a, -0.7f, -0.3f, -0.35f, 0.7f);
        }
        if (s.wave > 0.01f) Moves.arm(p, Moves.LEFT_ARM, s.wave, -2.75f, 0, -0.3f + 0.35f * MathHelper.sin(t * 0.55f), 0.35f);
        float hr = s.right, hl = s.left;
        if (Math.abs(hr) + Math.abs(hl) > 0.01f) { // кулаки велетня: угору за голову, а тоді вниз перед собою
            float down = Math.max(0, Math.max(hr, hl)), up = Math.max(0, -Math.min(hr, hl));
            Moves.torso(p, p.clone(), 1, 0.55f * down - 0.28f * up, 0.4f * (Math.max(0, hr) - Math.max(0, hl)) - 0.25f * (Math.max(0, -hr) - Math.max(0, -hl)), 0);
            for (int i = 0; i < 2; i++) {
                float h = i == 0 ? hr : hl;
                Moves.arm(p, i == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM, Math.min(1, Math.abs(h) * 1.6f), h < 0 ? -2.9f : -2.9f + 2.15f * h, (i == 0 ? -0.12f : 0.12f), (i == 0 ? 0.12f : -0.12f), h < 0 ? 0.55f : 0.12f);
            }
        }
    }
}
