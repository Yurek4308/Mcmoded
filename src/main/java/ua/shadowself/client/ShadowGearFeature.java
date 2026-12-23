package ua.shadowself.client;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;

/** Малює на гравцеві броню, крила, тіньові руки й ноги та авто-щит. */
public class ShadowGearFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public static final EntityModelLayer ARMOR = new EntityModelLayer(ShadowSelf.id("shadow_armor"), "main");
    public static final EntityModelLayer LIMBS = new EntityModelLayer(ShadowSelf.id("shadow_limbs"), "main");
    public static final EntityModelLayer GEAR = new EntityModelLayer(ShadowSelf.id("shadow_gear"), "main");

    private static final Identifier[] ARMOR_TEXTURES = {
            ShadowSelf.id("textures/entity/armor_1.png"),
            ShadowSelf.id("textures/entity/armor_2.png"),
            ShadowSelf.id("textures/entity/armor_3.png")};
    private static final Identifier LIMBS_TEXTURE = ShadowSelf.id("textures/entity/limbs.png");
    private static final Identifier GEAR_TEXTURE = ShadowSelf.id("textures/entity/gear.png");

    private final BipedEntityModel<AbstractClientPlayerEntity> armor, limbs;
    private final ModelPart rightWing, leftWing, shield;

    public ShadowGearFeature(PlayerEntityRenderer renderer, EntityRendererFactory.Context ctx) {
        super(renderer);
        armor = new BipedEntityModel<>(ctx.getPart(ARMOR));
        limbs = new BipedEntityModel<>(ctx.getPart(LIMBS));
        ModelPart gear = ctx.getPart(GEAR);
        rightWing = gear.getChild("right_wing");
        leftWing = gear.getChild("left_wing");
        shield = gear.getChild("shield");
    }

    public static TexturedModelData armorModel() {
        return TexturedModelData.of(BipedEntityModel.getModelData(new Dilation(0.7f), 0), 64, 64);
    }

    public static TexturedModelData limbsModel() {
        return TexturedModelData.of(BipedEntityModel.getModelData(new Dilation(0.32f), 0), 64, 64);
    }

    public static TexturedModelData gearModel() {
        ModelData data = new ModelData();
        data.getRoot().addChild("right_wing", ModelPartBuilder.create().uv(0, 0).cuboid(-24, -6, 0, 24, 28, 0), ModelTransform.NONE);
        data.getRoot().addChild("left_wing", ModelPartBuilder.create().uv(0, 0).mirrored().cuboid(0, -6, 0, 24, 28, 0), ModelTransform.NONE);
        data.getRoot().addChild("shield", ModelPartBuilder.create().uv(0, 32).cuboid(-6, -8, -0.5f, 12, 16, 1), ModelTransform.NONE);
        return TexturedModelData.of(data, 64, 64);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
        Net.Sync s = Net.CLIENT.get(player.getId());
        if (s == null || s.flags() == 0 || player.isInvisible()) return;
        int flags = s.flags();
        boolean swim = (flags & ShadowData.SWIM) != 0;

        if ((flags & ShadowData.ARMOR) != 0) {
            biped(armor, ARMOR_TEXTURES[Math.min(2, s.level() / 20)], matrices, buffers, light);
        }
        if (swim) {
            biped(limbs, LIMBS_TEXTURE, matrices, buffers, light);
        } else if ((flags & ShadowData.WINGS) != 0) {
            boolean air = !player.isOnGround();
            float flap = MathHelper.sin(age * (air ? 0.5f : 0.08f)) * (air ? 0.45f : 0.08f);
            float spread = air ? 0.25f : 0.95f;
            matrices.push();
            getContextModel().body.rotate(matrices);
            matrices.translate(0, 0.15f, 0.16f);
            rightWing.yaw = spread + flap;
            leftWing.yaw = -spread - flap;
            var buffer = buffers.getBuffer(RenderLayer.getEntityTranslucent(GEAR_TEXTURE));
            rightWing.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
            leftWing.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
        if ((flags & ShadowData.SHIELD) != 0) {
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(age * 5 % 360));
            matrices.translate(0, 0.5f + MathHelper.sin(age * 0.1f) * 0.08f, -0.95f);
            shield.render(matrices, buffers.getBuffer(RenderLayer.getEntityTranslucent(GEAR_TEXTURE)), light, OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
    }

    private void biped(BipedEntityModel<AbstractClientPlayerEntity> model, Identifier texture,
                       MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        getContextModel().copyBipedStateTo(model);
        model.setVisible(true);
        model.render(matrices, buffers.getBuffer(RenderLayer.getEntityTranslucent(texture)), light, OverlayTexture.DEFAULT_UV);
    }
}
