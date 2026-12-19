package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Canvas;
import io.github.yurek4308.livingseasons.Paintings;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.StrokePayload;
import io.github.yurek4308.livingseasons.Windows;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Follows the crosshair while the use key is held, and turns the way it goes into lines of snow, mud or clean glass. */
final class Painter {
	/** A jump longer than this is a new line. */
	private static final double LONGEST_LINE = 1.5;

	private static Vec3 last;
	private static Canvas.Key lastKey;
	private static int strokes;

	private Painter() {
	}

	static void tick(Minecraft client, ClientLevel level, LocalPlayer player) {
		if (!client.options.keyUse.isDown() || client.screen != null || !Paintings.isDrawing(player)
				|| !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != BlockHitResult.Type.BLOCK
				|| !ClientPlayNetworking.canSend(StrokePayload.TYPE)) {
			last = null;
			lastKey = null;
			return;
		}
		byte tool = Paintings.toolOf(player.getMainHandItem());
		Canvas.Key key = Canvas.Key.at(hit.getBlockPos(), hit.getDirection(), hit.getLocation());
		if (tool == Canvas.CLEAN && !canWipe(level, key)) {
			last = null;
			lastKey = null;
			return;
		}
		Vec3 here = hit.getLocation();
		boolean goesOn = last != null && lastKey.face() == key.face() && last.distanceTo(here) < LONGEST_LINE
				&& Math.abs(last.get(key.face().getAxis()) - here.get(key.face().getAxis())) < 0.02;
		int changed = line(level, player, key, goesOn ? last : here, here, tool);
		last = here;
		lastKey = key;
		if (changed > 0) {
			feedback(level, player, hit, tool);
		}
	}

	/** Whether a bare hand has anything to wipe here. */
	private static boolean canWipe(ClientLevel level, Canvas.Key key) {
		BlockState state = level.getBlockState(key.pos());
		boolean window = Windows.isWindow(state);
		for (Canvas.Key side : Paintings.wipedBy(level, key)) {
			if (CanvasView.get(side) != null || window && Windows.hasCoating(level, side.pos(), side.face())) {
				return true;
			}
		}
		return false;
	}

	/** Splits a line where it crosses from one block to the next. */
	private static int line(ClientLevel level, LocalPlayer player, Canvas.Key key, Vec3 from, Vec3 to, byte tool) {
		int steps = Math.max(1, Mth.ceil(from.distanceTo(to) * 64.0));
		Direction face = key.face();
		Vec3 inwards = Vec3.atLowerCornerOf(face.getNormal()).scale(-0.01);
		int changed = 0;
		BlockPos block = null;
		Vec3 start = from;
		Vec3 before = from;
		for (int i = 0; i <= steps; i++) {
			Vec3 point = from.lerp(to, i / (double) steps);
			BlockPos at = BlockPos.containing(point.add(inwards));
			if (block != null && !at.equals(block)) {
				changed += send(level, player, block, face, start, before, tool);
				start = point;
			}
			block = at;
			before = point;
		}
		return changed + send(level, player, block, face, start, before, tool);
	}

	private static int send(ClientLevel level, LocalPlayer player, BlockPos pos, Direction face, Vec3 from, Vec3 to, byte tool) {
		if (level.getBlockState(pos).isAir()) {
			return 0;
		}
		Canvas.Key key = Canvas.Key.at(pos, face, to);
		Vec3 corner = Vec3.atLowerCornerOf(pos);
		Vec3 a = from.subtract(corner);
		Vec3 b = to.subtract(corner);
		StrokePayload stroke = new StrokePayload(key, part(Canvas.across(face, a)), part(Canvas.down(face, a)), part(Canvas.across(face, b)),
				part(Canvas.down(face, b)));
		ClientPlayNetworking.send(stroke);
		// Draw it here at once. The server sends its own version a moment later.
		int changed = 0;
		boolean window = Windows.isWindow(level.getBlockState(pos));
		for (Canvas.Key side : tool == Canvas.CLEAN ? Paintings.wipedBy(level, key) : java.util.Set.of(key)) {
			byte spot = tool == Canvas.CLEAN && !(window && Windows.hasCoating(level, pos, side.face())) ? Canvas.NONE : tool;
			Canvas canvas = CanvasView.get(side);
			if (canvas == null) {
				if (spot == Canvas.NONE) {
					continue;
				}
				canvas = new Canvas();
			}
			int spots = canvas.stroke(stroke.u0(), stroke.v0(), stroke.u1(), stroke.v1(), tool == Canvas.CLEAN ? Paintings.HAND : Paintings.BRUSH, spot);
			if (spots > 0) {
				CanvasView.changed(side, canvas);
				changed += spots;
			}
		}
		return changed;
	}

	private static float part(float value) {
		return Mth.clamp(value, 0.0F, 1.0F);
	}

	private static void feedback(ClientLevel level, LocalPlayer player, BlockHitResult hit, byte tool) {
		strokes++;
		if (strokes % 5 == 1) {
			player.swing(InteractionHand.MAIN_HAND);
		}
		if (strokes % 6 == 1) {
			level.playLocalSound(hit.getBlockPos(), tool == Canvas.CLEAN ? SeasonSounds.WIPE : tool == Canvas.SNOW ? SeasonSounds.STEP_SNOW_SOFT
					: SeasonSounds.STEP_MUD_SOFT, SoundSource.PLAYERS, 0.5F, 0.9F + level.getRandom().nextFloat() * 0.3F, false);
		}
		if (tool != Canvas.CLEAN && strokes % 3 == 0) {
			Vec3 at = hit.getLocation();
			Direction out = hit.getDirection();
			level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, (tool == Canvas.SNOW ? Blocks.SNOW_BLOCK : Blocks.MUD).defaultBlockState()),
					at.x + out.getStepX() * 0.05, at.y + out.getStepY() * 0.05, at.z + out.getStepZ() * 0.05, 0.0, 0.0, 0.0);
		}
	}
}
