package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.WeatherVaneBlock;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The arrow of a weather vane. It swings round to face the wind, overshoots a little, settles, and trembles when the wind is strong. */
final class WeatherVaneRenderer implements BlockEntityRenderer<WeatherVaneBlock.Vane> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("weather_vane"), "main");
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/weather_vane.png");

	private final ModelPart arrow;

	WeatherVaneRenderer(BlockEntityRendererProvider.Context context) {
		arrow = context.bakeLayer(LAYER).getChild("arrow");
	}

	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild("arrow", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-7.0F, -0.5F, -0.5F, 14.0F, 1.0F, 1.0F)
				.texOffs(0, 4).addBox(-9.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F)
				.texOffs(0, 8).addBox(-10.0F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F)
				.texOffs(0, 12).addBox(5.0F, -2.5F, -0.5F, 3.0F, 5.0F, 1.0F)
				.texOffs(10, 4).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
		return LayerDefinition.create(mesh, 32, 32);
	}

	@Override
	public void render(WeatherVaneBlock.Vane vane, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		long now = vane.getLevel() == null ? 0L : vane.getLevel().getGameTime();
		Direction from = SeasonClock.wind().getOpposite();
		// The head of the arrow points where the wind comes from.
		float wanted = (float) Mth.atan2(from.getStepZ(), -from.getStepX());
		float strength = SeasonClock.windStrength();
		if (Float.isNaN(vane.angle)) {
			vane.angle = wanted;
		}
		if (now != vane.stepped) {
			vane.stepped = now;
			vane.turning = (vane.turning + Mth.wrapDegrees((wanted - vane.angle) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * 0.02F * (0.3F + strength)) * 0.9F;
			vane.angle += vane.turning;
		}
		float tremble = strength * strength * 0.12F * Mth.sin((now + partialTick) * 1.7F + vane.getBlockPos().hashCode());
		poses.pushPose();
		poses.translate(0.5F, 14.5F / 16.0F, 0.5F);
		poses.mulPose(Axis.YP.rotation(vane.angle + tremble));
		arrow.render(poses, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, overlay);
		poses.popPose();
	}
}
