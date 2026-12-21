package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.HammockBlock;
import io.github.yurek4308.livingseasons.HammockBlockEntity;
import io.github.yurek4308.livingseasons.HammockShape;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Draws a hammock: cloth that sags between two bars, fringes along its sides, and ropes that meet at each post. */
final class HammockRenderer implements BlockEntityRenderer<HammockBlockEntity> {
	private static final RenderType CLOTH = RenderType.entityCutoutNoCull(LivingSeasons.id("textures/entity/hammock.png"));
	/** Stripes, fringes, ropes and wood, which keep their own colours. */
	private static final RenderType TRIM = RenderType.entityCutoutNoCull(LivingSeasons.id("textures/entity/hammock_trim.png"));
	private static final int WHITE = -1;
	private static final float PICTURE_WIDE = 64.0F;
	private static final float PICTURE_HIGH = 32.0F;
	/** Dots for each block. */
	private static final float DOTS = 16.0F;
	private static final float CLOTH_LONG = 35.0F;
	private static final float CLOTH_WIDE = 13.0F;
	private static final float FRINGE = 14.0F;
	private static final float FRINGE_LONG = 4.0F;
	private static final float ROPE = 19.0F;
	private static final float WOOD = 22.0F;
	private static final float KNOT = 36.0F;
	private static final int PIECES = 12;
	private static final int STRIPS = 4;
	private static final int ROPES = 5;
	private static final float HALF = 0.4F;
	private static final float STRIPES = 0.004F;

	HammockRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public boolean shouldRenderOffScreen(HammockBlockEntity hammock) {
		// It reaches into blocks that may be seen while its own one is not.
		return true;
	}

	@Override
	public void render(HammockBlockEntity hammock, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
		BlockState state = hammock.getBlockState();
		Level level = hammock.getLevel();
		if (level == null || !(state.getBlock() instanceof HammockBlock)) {
			return;
		}
		Direction facing = state.getValue(HammockBlock.FACING);
		int length = HammockBlock.length(state);
		HammockShape shape = new HammockShape(length, hammock.load(partialTick));
		BlockPos first = hammock.getBlockPos();
		float before = depth(level, first.relative(facing.getOpposite()), facing.getOpposite());
		float after = depth(level, first.relative(facing, length), facing);
		poses.pushPose();
		poses.translate(0.5F, 0.0F, 0.5F);
		poses.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
		poses.translate(0.0F, HammockShape.TIED, (length - 1) / 2.0F);
		poses.mulPose(Axis.ZP.rotationDegrees(hammock.angle(partialTick)));
		poses.translate(0.0F, -HammockShape.TIED, 0.0F);
		PoseStack.Pose pose = poses.last();
		float time = level.getGameTime() % 24000L + partialTick;
		cloth(pose, buffers.getBuffer(CLOTH), shape, 0.0F, 0xFF000000 | hammock.color(), light, overlay);
		VertexConsumer trim = buffers.getBuffer(TRIM);
		// The stripes lie on both sides of the cloth, because shader packs may draw the two in any order.
		cloth(pose, trim, shape, STRIPES, WHITE, light, overlay);
		cloth(pose, trim, shape, -STRIPES, WHITE, light, overlay);
		fringes(pose, trim, shape, time, light, overlay);
		for (int end = -1; end <= 1; end += 2) {
			float bar = end * shape.cloth();
			float height = shape.height(bar);
			box(pose, trim, 0.0F, height, bar, HALF + 0.05F, 0.035F, 0.035F, 0.0F, WOOD, 15.0F, light, overlay);
			float tie = end * (length / 2.0F + (end < 0 ? before : after));
			for (int i = 0; i < ROPES; i++) {
				float x = HALF * (2.0F * i / (ROPES - 1) - 1.0F);
				rope(pose, trim, x, height, bar, tie, light, overlay);
			}
			box(pose, trim, 0.0F, HammockShape.TIED, tie - end * 0.04F, 0.075F, 0.085F, 0.06F, KNOT, 0.0F, 4.0F, light, overlay);
		}
		poses.popPose();
	}

	/** How far the rope goes into the block of the post until it meets wood, as with the thin posts of a fence. */
	private static float depth(Level level, BlockPos post, Direction towards) {
		VoxelShape shape = level.getBlockState(post).getShape(level, post);
		if (shape.isEmpty()) {
			return 0.0F;
		}
		Direction.Axis axis = towards.getAxis();
		double depth = towards.getAxisDirection() == Direction.AxisDirection.POSITIVE ? shape.min(axis) : 1.0 - shape.max(axis);
		return (float) Mth.clamp(depth, 0.0, 0.45);
	}

	/** Height of the cloth at a place. Its sides stand up around whoever lies in it. */
	private static float height(HammockShape shape, float across, float along) {
		float edge = across / HALF;
		float inside = 1.0F - Math.abs(along) / shape.cloth();
		return shape.height(along) + edge * edge * (0.04F + 0.15F * shape.load() * Mth.sqrt(Math.max(0.0F, inside)));
	}

	private static void cloth(PoseStack.Pose pose, VertexConsumer buffer, HammockShape shape, float lift, int color, int light, int overlay) {
		float half = shape.cloth();
		for (int i = 0; i < PIECES; i++) {
			float z0 = half * (2.0F * i / PIECES - 1.0F);
			float z1 = half * (2.0F * (i + 1) / PIECES - 1.0F);
			for (int k = 0; k < STRIPS; k++) {
				float x0 = HALF * (2.0F * k / STRIPS - 1.0F);
				float x1 = HALF * (2.0F * (k + 1) / STRIPS - 1.0F);
				clothCorner(pose, buffer, shape, lift, x0, z0, color, light, overlay);
				clothCorner(pose, buffer, shape, lift, x0, z1, color, light, overlay);
				clothCorner(pose, buffer, shape, lift, x1, z1, color, light, overlay);
				clothCorner(pose, buffer, shape, lift, x1, z0, color, light, overlay);
			}
		}
	}

	private static void clothCorner(PoseStack.Pose pose, VertexConsumer buffer, HammockShape shape, float lift, float x, float z, int color, int light, int overlay) {
		float slopeX = (height(shape, x + 0.05F, z) - height(shape, x - 0.05F, z)) / 0.1F;
		float slopeZ = (height(shape, x, z + 0.05F) - height(shape, x, z - 0.05F)) / 0.1F;
		float size = Mth.sqrt(slopeX * slopeX + slopeZ * slopeZ + 1.0F);
		corner(pose, buffer, x, height(shape, x, z) + lift, z, CLOTH_LONG / 2.0F + z * DOTS, (x / HALF + 1.0F) / 2.0F * CLOTH_WIDE, color, light, overlay,
				-slopeX / size, 1.0F / size, -slopeZ / size);
	}

	private static void fringes(PoseStack.Pose pose, VertexConsumer buffer, HammockShape shape, float time, int light, int overlay) {
		float half = shape.cloth();
		for (int side = -1; side <= 1; side += 2) {
			float x = side * HALF;
			for (int i = 0; i < PIECES; i++) {
				float z0 = half * (2.0F * i / PIECES - 1.0F);
				float z1 = half * (2.0F * (i + 1) / PIECES - 1.0F);
				fringe(pose, buffer, shape, x, side, z0, 0.0F, time, light, overlay);
				fringe(pose, buffer, shape, x, side, z0, 1.0F, time, light, overlay);
				fringe(pose, buffer, shape, x, side, z1, 1.0F, time, light, overlay);
				fringe(pose, buffer, shape, x, side, z1, 0.0F, time, light, overlay);
			}
		}
	}

	private static void fringe(PoseStack.Pose pose, VertexConsumer buffer, HammockShape shape, float x, int side, float z, float down, float time, int light, int overlay) {
		float sway = down * (0.03F * side + 0.02F * Mth.sin(time * 0.11F + z * 3.5F));
		corner(pose, buffer, x + sway, height(shape, x, z) - down * FRINGE_LONG / DOTS, z, CLOTH_LONG / 2.0F + z * DOTS, FRINGE + down * FRINGE_LONG, WHITE, light, overlay,
				side * 0.6F, 0.8F, 0.0F);
	}

	/** A thin rope from the bar to the post, made of two crossed bands. */
	private static void rope(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float bar, float tie, int light, int overlay) {
		float wide = 0.02F;
		float dots = (float) Math.sqrt(x * x + (HammockShape.TIED - y) * (HammockShape.TIED - y) + (tie - bar) * (tie - bar)) * DOTS;
		corner(pose, buffer, x - wide, y, bar, 0.0F, ROPE, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, -wide, HammockShape.TIED, tie, dots, ROPE, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, wide, HammockShape.TIED, tie, dots, ROPE + 1.0F, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, x + wide, y, bar, 0.0F, ROPE + 1.0F, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, x, y - wide, bar, 0.0F, ROPE, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, 0.0F, HammockShape.TIED - wide, tie, dots, ROPE, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, 0.0F, HammockShape.TIED + wide, tie, dots, ROPE + 1.0F, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
		corner(pose, buffer, x, y + wide, bar, 0.0F, ROPE + 1.0F, WHITE, light, overlay, 0.0F, 1.0F, 0.0F);
	}

	/** A small box around a middle. All sides show the same part of the picture. */
	private static void box(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float wide, float high, float deep, float u, float v, float dots,
			int light, int overlay) {
		float rows = dots > 4.0F ? 2.0F : 4.0F;
		for (Direction side : Direction.values()) {
			float nx = side.getStepX();
			float ny = side.getStepY();
			float nz = side.getStepZ();
			boolean end = side.getAxis() == Direction.Axis.X;
			for (int i = 0; i < 4; i++) {
				float a = i == 0 || i == 3 ? -1.0F : 1.0F;
				float b = i < 2 ? -1.0F : 1.0F;
				float cx = end ? nx : a;
				float cy = ny != 0.0F ? ny : b;
				float cz = end ? a : ny != 0.0F ? b : nz;
				corner(pose, buffer, x + cx * wide, y + cy * high, z + cz * deep, u + (a + 1.0F) / 2.0F * (end ? rows : dots), v + (b + 1.0F) / 2.0F * rows, WHITE, light,
						overlay, nx, ny, nz);
			}
		}
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int color, int light, int overlay, float nx,
			float ny, float nz) {
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(u / PICTURE_WIDE, v / PICTURE_HIGH).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
	}
}
