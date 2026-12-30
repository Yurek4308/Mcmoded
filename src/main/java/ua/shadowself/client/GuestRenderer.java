package ua.shadowself.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Guest;

import java.util.HashMap;
import java.util.Map;

/** Гість: постать самого гравця, вицвіла до тіні, а броня на ній та, що була там, і її добре видно. */
final class GuestRenderer extends EntityRenderer<Guest> {
    /** Тіло-подоба: у світі не стоїть, лише позує. */
    static final class Self extends OtherClientPlayerEntity {
        int posed = -1, waved = -1, waveAt = -100;
        float sits, lastSits;

        Self(ClientWorld w, GameProfile p) {
            super(w, p);
        }

        @Override
        public boolean hasPassengers() { // імені над собою не має
            return true;
        }

        /** 0..1: чи махає рукою просто зараз; сидіння - теж плавно. */
        float wave(float delta) {
            float t = age - waveAt + delta;
            return t < 0 || t > 34 ? 0 : MathHelper.sin(t / 34 * MathHelper.PI);
        }
    }

    private static final Map<Integer, Self> ALL = new HashMap<>();

    GuestRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    static void clear() {
        ALL.clear();
    }

    @Override
    public Identifier getTexture(Guest e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(Guest e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        Self s = ALL.computeIfAbsent(e.getId(), k -> {
            PlayerEntity p = e.ownerId() == null ? null : e.getWorld().getPlayerByUuid(e.ownerId());
            return p == null ? null : new Self((ClientWorld) e.getWorld(), p.getGameProfile());
        });
        if (s == null) return;
        if (ALL.size() > 6) ALL.keySet().removeIf(k -> k != e.getId());
        if (s.posed != e.age) {
            s.posed = e.age;
            s.setId(e.getId());
            Mask.follow(s, e);
            for (EquipmentSlot q : EquipmentSlot.values()) if (s.getEquippedStack(q) != e.getEquippedStack(q)) s.equipStack(q, e.getEquippedStack(q));
            s.setPose(e.isSneaking() ? net.minecraft.entity.EntityPose.CROUCHING : net.minecraft.entity.EntityPose.STANDING);
            if (e.waved() != s.waved) {
                if (s.waved >= 0 || e.waved() > 0) s.waveAt = e.age;
                s.waved = e.waved();
            }
            s.lastSits = s.sits;
            s.sits = MathHelper.clamp(s.sits + (e.sits() ? 0.1f : -0.1f), 0, 1);
        }
        float rise = MathHelper.lerp(delta, e.lastShown, e.shown), sits = MathHelper.lerp(delta, s.lastSits, s.sits);
        if (rise <= 0.02f) return;
        Vector3f at = new Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new Vector3f());
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        var r = dispatcher.getRenderer(s);
        Drench.pour(s, buffers, new Vec3d(at.x, at.y, at.z), dispatcher.camera.getPos(), light, e.age + delta, rise, 0.45f, 0x5A4A84, 0xBFE4FF, out -> r.render(s, yaw, delta, own, out, light));
    }

    /** Сидить, обхопивши коліна; махає піднятою рукою. */
    static void pose(Self s, float[] p, float delta) {
        float w = s.wave(delta), sit = Moves.ease(MathHelper.lerp(delta, s.lastSits, s.sits)), t = s.age + delta;
        if (sit > 0.01f) {
            Moves.torso(p, p.clone(), sit, 0.16f + 0.02f * MathHelper.sin(t * 0.07f), 0, 0);
            for (int i = 0; i < 2; i++) {
                int leg = i == 0 ? Moves.RIGHT_LEG : Moves.LEFT_LEG;
                Moves.angle(p, leg, sit, -1.95f, 0.12f * (i == 0 ? 1 : -1), 0.1f * (i == 0 ? 1 : -1));
                p[i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT] += (1.9f - p[i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT]) * sit;
                Moves.arm(p, i == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM, sit, -0.95f, i == 0 ? -0.35f : 0.35f, 0, 0.7f);
            }
            for (int i = Moves.HEAD; i <= Moves.LEFT_LEG; i += 6) p[i + 1] += 9.6f * sit;
        }
        if (w > 0.01f) Moves.arm(p, Moves.LEFT_ARM, w, -2.75f, 0, -0.3f + 0.35f * MathHelper.sin(t * 0.55f), 0.35f);
    }
}
