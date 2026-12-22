package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Hoarfrost on fences, gates, walls and railings on a frosty morning. The grass and the leaves get it through their colour;
 * these have none, so a thin white crust is drawn over the parts of them that stand under the open sky.
 */
final class Frosting {
	private static final RenderType FROST = RenderType.entityTranslucent(LivingSeasons.id("textures/misc/hoarfrost.png"));
	private static final int REACH = 12;
	private static final int REACH_UP = 6;
	private static final int MOST = 600;
	private static final int LOOK_AGAIN = 20;
	private static final float OUT = 0.004F;

	private record Frosted(BlockPos pos, List<AABB> boxes, int light) {
	}

	private static final List<Frosted> FROSTED = new ArrayList<>();
	private static int countdown;

	private Frosting() {
	}

	static void reset() {
		FROSTED.clear();
		countdown = 0;
	}

	/** Looks once a second for what the frost can lie on. */
	static void tick(ClientLevel level, BlockPos eye) {
		if (PhaseDetails.hoarNow() <= 0.0F) {
			FROSTED.clear();
			return;
		}
		if (countdown-- > 0) {
			return;
		}
		countdown = LOOK_AGAIN;
		FROSTED.clear();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -REACH; x <= REACH && FROSTED.size() < MOST; x++) {
			for (int z = -REACH; z <= REACH && FROSTED.size() < MOST; z++) {
				for (int y = -REACH_UP; y <= REACH_UP; y++) {
					pos.set(eye.getX() + x, eye.getY() + y, eye.getZ() + z);
					BlockState state = level.getBlockState(pos);
					if (frosts(state.getBlock()) && level.canSeeSky(pos.above())) {
						List<AABB> boxes = state.getShape(level, pos).toAabbs();
						if (!boxes.isEmpty()) {
							BlockPos at = pos.immutable();
							FROSTED.add(new Frosted(at, boxes, LevelRenderer.getLightColor(level, at)));
						}
					}
				}
			}
		}
	}

	private static boolean frosts(Block block) {
		return block instanceof FenceBlock || block instanceof FenceGateBlock || block instanceof WallBlock || block instanceof IronBarsBlock;
	}

	static void render(Vec3 camera, MultiBufferSource buffers) {
		float hoar = PhaseDetails.hoarNow();
		if (hoar <= 0.02F || FROSTED.isEmpty()) {
			return;
		}
		VertexConsumer out = buffers.getBuffer(FROST);
		for (Frosted frosted : FROSTED) {
			// Thicker on some posts than on others, as frost always is.
			float here = hoar * (0.65F + 0.35F * ((frosted.pos.hashCode() * 0x9E3779B9 >>> 24) / 255.0F));
			int color = Math.round(Math.min(1.0F, here) * 230.0F) << 24 | 0xFFFFFF;
			for (AABB box : frosted.boxes) {
				draw(out, box.move(frosted.pos).inflate(OUT).move(-camera.x, -camera.y, -camera.z), box.move(frosted.pos), color, frosted.light);
			}
		}
	}

	/** Every side but the bottom one. The picture is laid on by where each side is in the world, so that it runs on from one post to the next. */
	private static void draw(VertexConsumer out, AABB at, AABB world, int color, int light) {
		float x0 = (float) at.minX;
		float y0 = (float) at.minY;
		float z0 = (float) at.minZ;
		float x1 = (float) at.maxX;
		float y1 = (float) at.maxY;
		float z1 = (float) at.maxZ;
		float u0 = (float) world.minX;
		float u1 = (float) world.maxX;
		float v0 = (float) world.minZ;
		float v1 = (float) world.maxZ;
		float h0 = (float) -world.maxY;
		float h1 = (float) -world.minY;
		// Frost lies thickest on top.
		int side = (Math.round((color >>> 24) * 0.7F) << 24) | 0xFFFFFF;
		corner(out, x0, y1, z0, u0, v0, color, light, 0, 1, 0);
		corner(out, x0, y1, z1, u0, v1, color, light, 0, 1, 0);
		corner(out, x1, y1, z1, u1, v1, color, light, 0, 1, 0);
		corner(out, x1, y1, z0, u1, v0, color, light, 0, 1, 0);

		corner(out, x0, y0, z0, u0, h1, side, light, 0, 0, -1);
		corner(out, x0, y1, z0, u0, h0, side, light, 0, 0, -1);
		corner(out, x1, y1, z0, u1, h0, side, light, 0, 0, -1);
		corner(out, x1, y0, z0, u1, h1, side, light, 0, 0, -1);

		corner(out, x1, y0, z1, u1, h1, side, light, 0, 0, 1);
		corner(out, x1, y1, z1, u1, h0, side, light, 0, 0, 1);
		corner(out, x0, y1, z1, u0, h0, side, light, 0, 0, 1);
		corner(out, x0, y0, z1, u0, h1, side, light, 0, 0, 1);

		corner(out, x0, y0, z1, v1, h1, side, light, -1, 0, 0);
		corner(out, x0, y1, z1, v1, h0, side, light, -1, 0, 0);
		corner(out, x0, y1, z0, v0, h0, side, light, -1, 0, 0);
		corner(out, x0, y0, z0, v0, h1, side, light, -1, 0, 0);

		corner(out, x1, y0, z0, v0, h1, side, light, 1, 0, 0);
		corner(out, x1, y1, z0, v0, h0, side, light, 1, 0, 0);
		corner(out, x1, y1, z1, v1, h0, side, light, 1, 0, 0);
		corner(out, x1, y0, z1, v1, h1, side, light, 1, 0, 0);
	}

	private static void corner(VertexConsumer out, float x, float y, float z, float u, float v, int color, int light, float nx, float ny, float nz) {
		out.addVertex(x, y, z, color, u, v, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
	}
}
