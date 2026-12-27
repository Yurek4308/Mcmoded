package ua.shadowself.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.FallenBody;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Тіло, яке тягне тінь: справжній вигляд гравця, лежить головою до того, хто тягне. */
public class BodyRenderer extends EntityRenderer<FallenBody> {
    private static final Map<Integer, Lying> ALL = new HashMap<>();

    /** Лялька з обличчям гравця. */
    private static final class Lying extends OtherClientPlayerEntity {
        Lying(ClientWorld world, GameProfile who, int id) {
            super(world, who);
            setId(-780_000 - id);
            setPose(EntityPose.SLEEPING);
        }

        @Override
        public boolean hasPassengers() {
            return true; // імені над ним немає
        }
    }

    public BodyRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.4f;
    }

    static void clear() {
        ALL.clear();
    }

    @Override
    public void render(FallenBody e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Lying d = ALL.get(e.getId());
        if (d == null || d.getWorld() != e.getWorld()) {
            UUID id = e.owner();
            PlayerListEntry who = id == null || mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(id);
            if (who == null) return;
            ALL.clear();
            ALL.put(e.getId(), d = new Lying((ClientWorld) e.getWorld(), who.getProfile(), e.getId()));
            if (mc.world != null && mc.world.getPlayerByUuid(id) instanceof net.minecraft.client.network.AbstractClientPlayerEntity p) for (net.minecraft.entity.EquipmentSlot s : net.minecraft.entity.EquipmentSlot.values()) d.equipStack(s, p.getEquippedStack(s).copy());
        }
        float face = MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw());
        d.bodyYaw = d.prevBodyYaw = 90 - face;
        d.headYaw = d.prevHeadYaw = d.bodyYaw + 14;
        d.setPitch(8);
        d.prevPitch = 8;
        d.hurtTime = e.hurtTime;
        d.age = e.age;
        float drag = (float) Math.min(1, new Vec3d(e.getX() - e.prevX, 0, e.getZ() - e.prevZ).length() * 6);
        Vec3d back = Vec3d.fromPolar(0, face).multiply(-0.95);
        m.push();
        m.translate(back.x, 0.14 + 0.03 * drag * MathHelper.sin((e.age + delta) * 0.9f), back.z);
        mc.getEntityRenderDispatcher().getRenderer(d).render(d, face, delta, m, buffers, light);
        m.pop();
        super.render(e, yaw, delta, m, buffers, light);
    }

    @Override
    public Identifier getTexture(FallenBody e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }
}
