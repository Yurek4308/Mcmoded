package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.FireplaceBlock;
import io.github.yurek4308.livingseasons.SeasonClock;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;

/**
 * The smoke of burning fireplaces, which rises from the roof above them, or from the top of the chimney built over them. The
 * fireplaces nearby are looked for every few seconds; most parts of the world hold none, which is found out at once.
 */
public final class Hearths {
	/** How long a fireplace is believed to burn after it was last seen to. */
	private static final long BELIEVED = 400L;
	private static final int HIGHEST = 24;
	/** Chunks around and sections above and below the eye looked into for fireplaces. */
	private static final int CHUNKS = 4;
	private static final int SECTIONS = 3;
	private static final int LOOK_EVERY = 60;
	private static int smoking;

	private Hearths() {
	}

	static void reset() {
		FireplaceBlock.SEEN.clear();
		smoking = 0;
	}

	/** How many fireplaces smoke now, for the photographs to tell. */
	public static int smoking() {
		return smoking;
	}

	static void tick(ClientLevel level, BlockPos eye, RandomSource random) {
		smoking = 0;
		long now = level.getGameTime();
		if (now % LOOK_EVERY == 0L) {
			search(level, eye, now);
		}
		if (FireplaceBlock.SEEN.isEmpty()) {
			return;
		}
		Direction wind = SeasonClock.wind();
		float blow = SeasonClock.windStrength();
		Iterator<Map.Entry<BlockPos, Long>> seen = FireplaceBlock.SEEN.entrySet().iterator();
		while (seen.hasNext()) {
			Map.Entry<BlockPos, Long> entry = seen.next();
			BlockPos pos = entry.getKey();
			BlockState state = level.getBlockState(pos);
			if (now - entry.getValue() > BELIEVED || now < entry.getValue() || !(state.getBlock() instanceof FireplaceBlock)
					|| !state.getValue(FireplaceBlock.LIT) || pos.distManhattan(eye) > 160) {
				seen.remove();
				continue;
			}
			smoking++;
			if (random.nextInt(3) != 0) {
				continue;
			}
			BlockPos top = outlet(level, pos);
			if (top != null) {
				level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, top.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.3, top.getY() + 0.1,
						top.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.3, wind.getStepX() * 0.02 * blow, 0.06, wind.getStepZ() * 0.02 * blow);
			}
		}
	}

	private static void search(ClientLevel level, BlockPos eye, long now) {
		int eyeX = SectionPos.blockToSectionCoord(eye.getX());
		int eyeY = SectionPos.blockToSectionCoord(eye.getY());
		int eyeZ = SectionPos.blockToSectionCoord(eye.getZ());
		for (int cx = eyeX - CHUNKS; cx <= eyeX + CHUNKS; cx++) {
			for (int cz = eyeZ - CHUNKS; cz <= eyeZ + CHUNKS; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
				if (chunk == null) {
					continue;
				}
				for (int cy = eyeY - SECTIONS; cy <= eyeY + SECTIONS; cy++) {
					int index = level.getSectionIndexFromSectionY(cy);
					if (index < 0 || index >= chunk.getSections().length) {
						continue;
					}
					LevelChunkSection section = chunk.getSection(index);
					if (section.hasOnlyAir() || !section.maybeHas(Hearths::burns)) {
						continue;
					}
					for (int y = 0; y < 16; y++) {
						for (int z = 0; z < 16; z++) {
							for (int x = 0; x < 16; x++) {
								if (burns(section.getBlockState(x, y, z))) {
									FireplaceBlock.SEEN.put(new BlockPos(SectionPos.sectionToBlockCoord(cx) + x, SectionPos.sectionToBlockCoord(cy) + y,
											SectionPos.sectionToBlockCoord(cz) + z), now);
								}
							}
						}
					}
				}
			}
		}
	}

	private static boolean burns(BlockState state) {
		return state.getBlock() instanceof FireplaceBlock && state.getValue(FireplaceBlock.LIT);
	}

	/** The first open place under the sky straight above the fire: the top of its chimney, or of the roof over it. */
	@Nullable
	static BlockPos outlet(ClientLevel level, BlockPos fire) {
		BlockPos.MutableBlockPos pos = fire.mutable();
		for (int up = 1; up <= HIGHEST; up++) {
			pos.move(Direction.UP);
			BlockState state = level.getBlockState(pos);
			if ((state.isAir() || state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()) && level.canSeeSky(pos)) {
				return pos.immutable();
			}
		}
		return null;
	}
}
