package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BareBranchesBlock;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.LeafKind;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.Map;

/** Recolours grass and leaves through the year. */
final class SeasonColors {
	private static final int YELLOW = 0xD0A62B;
	private static final int ORANGE = 0xCF6E1E;
	private static final int RED = 0xB2361C;
	private static final int BROWN = 0x8A5526;
	private static final int BARE = 0x7B6448;
	private static final int WHITE = 0xFFFFFF;
	private static final int FRESH = 0x86C24A;

	/** Grass through the year: position, colour, and how strongly it replaces the biome colour. */
	private static final float[] GRASS_YEAR = {0.0F, 0.35F, 1.3F, 1.8F, 2.2F, 2.7F, 3.2F, 4.0F};
	private static final int[] GRASS_COLOR = {0x8F8A55, 0x7CC24A, 0x7CC24A, 0xC2A845, 0xA9A04A, 0x99904A, 0x8F8A55, 0x8F8A55};
	private static final float[] GRASS_STRENGTH = {0.8F, 0.15F, 0.0F, 0.75F, 0.6F, 0.75F, 0.8F, 0.8F};

	/** The year as currently drawn. It moves in steps, so that chunks are not redrawn all the time. */
	private static volatile float shownYear = SeasonClock.OFF;

	private SeasonColors() {
	}

	static float shownYear() {
		return shownYear;
	}

	static void show(float year) {
		shownYear = year;
	}

	static void register() {
		ColorProviderRegistry.BLOCK.register(SeasonColors::grass,
				Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.SUGAR_CANE);
		for (Block leaves : new Block[] {Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.ACACIA_LEAVES, Blocks.VINE}) {
			LeafKind kind = leaves == Blocks.VINE ? LeafKind.ORANGE : LeafKind.of(leaves);
			ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> view == null || pos == null ? FoliageColor.getDefaultColor()
					: leaves(pos, BiomeColors.getAverageFoliageColor(view, pos), kind), leaves);
		}
		ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> view == null || pos == null ? FoliageColor.getBirchColor()
				: leaves(pos, FoliageColor.getBirchColor(), LeafKind.YELLOW), Blocks.BIRCH_LEAVES);
		// A plant in snow keeps the colour it has without snow.
		ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> Minecraft.getInstance().getBlockColors()
				.getColor(((SnowyPlantBlock) state.getBlock()).plantIn(state), view, pos, tint),
				SeasonModels.snowyBlocks().toArray(new Block[0]));
		for (Map.Entry<Block, BareBranchesBlock> tree : BareTrees.all().entrySet()) {
			int bark = BareTrees.barkColor(tree.getKey());
			ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> bark, tree.getValue());
		}
	}

	/** Once every mod has set up its colours, lets the leaves of other mods turn in autumn too. */
	static void adoptOtherMods() {
		for (Block leaves : BareTrees.all().keySet()) {
			BlockColor original = ColorProviderRegistry.BLOCK.get(leaves);
			boolean vanilla = BuiltInRegistries.BLOCK.getKey(leaves).getNamespace().equals("minecraft");
			LeafKind kind = LeafKind.of(leaves);
			ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> {
				// Cherry blossom and the like get their colour from the texture alone.
				if (original == null || PaintedLeavesModel.isUntinted(leaves)) {
					return view == null || pos == null || !BareTrees.sheds(leaves) ? WHITE : paint(pos, PaintedLeavesModel.colorOf(leaves), kind);
				}
				int summer = original.getColor(state, view, pos, tint);
				return vanilla || view == null || pos == null || !BareTrees.sheds(leaves) ? summer
						: leaves(pos, summer, kind);
			}, leaves);
		}
	}

	/** The colour that turns a texture of this mean colour into leaves of the present season. */
	private static int paint(BlockPos pos, int texture, LeafKind kind) {
		int wanted = leaves(pos, texture, kind);
		return wanted == texture ? WHITE : share(wanted, texture, 16) << 16 | share(wanted, texture, 8) << 8 | share(wanted, texture, 0);
	}

	private static int share(int wanted, int texture, int shift) {
		return Math.min(255, 255 * (wanted >> shift & 255) / Math.max(1, texture >> shift & 255));
	}

	private static int grass(BlockState state, BlockAndTintGetter view, BlockPos pos, int tint) {
		if (view == null || pos == null) {
			return GrassColor.getDefaultColor();
		}
		// Both halves of a tall plant share the colour of the lower one.
		boolean upper = state.hasProperty(DoublePlantBlock.HALF)
				&& state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
		int biomeColor = BiomeColors.getAverageGrassColor(view, upper ? pos.below() : pos);
		float year = shownYear;
		if (year < 0.0F || !hasSeasons(pos)) {
			return biomeColor;
		}
		int i = 0;
		while (i < GRASS_YEAR.length - 2 && year >= GRASS_YEAR[i + 1]) {
			i++;
		}
		float t = Mth.clamp((year - GRASS_YEAR[i]) / (GRASS_YEAR[i + 1] - GRASS_YEAR[i]), 0.0F, 1.0F);
		int color = mix(GRASS_COLOR[i], GRASS_COLOR[i + 1], t);
		return mix(biomeColor, color, Mth.lerp(t, GRASS_STRENGTH[i], GRASS_STRENGTH[i + 1]));
	}

	private static int leaves(BlockPos pos, int summer, LeafKind kind) {
		float year = shownYear;
		if (year < 0.0F || !hasSeasons(pos)) {
			return summer;
		}
		if (year < 1.0F) {
			// New leaves: from bare winter tones through fresh green to the summer colour.
			float noise = Noise.at(pos.getX(), pos.getY(), pos.getZ()) * 0.1F;
			float green = smooth((year - 0.1F - noise) / 0.25F);
			return mix(mix(BARE, FRESH, green), summer, smooth((year - 0.5F) / 0.4F));
		}
		if (year < 2.0F) {
			return summer;
		}

		// Autumn rolls down from the mountain tops, block by block.
		float height = Mth.clamp((pos.getY() - 64) / 96.0F, 0.0F, 1.0F);
		float block = Noise.at(pos.getX(), pos.getY(), pos.getZ());
		float turns = 2.05F + 0.35F * (1.0F - height) + 0.2F * block;
		// Neighbouring blocks lean towards the same shade, so each tree gets its own look.
		float shade = 0.65F * Noise.at(pos.getX() >> 3, 0, pos.getZ() >> 3) + 0.35F * block;
		shade = switch (kind) {
			case YELLOW -> shade * 0.45F;
			case RED -> 0.5F + 0.5F * shade;
			default -> shade;
		};
		int autumn = shade < 0.5F ? mix(YELLOW, ORANGE, shade * 2.0F) : mix(ORANGE, RED, shade * 2.0F - 1.0F);
		if (kind == LeafKind.BROWN) {
			autumn = mix(autumn, BROWN, 0.55F);
		}
		int color = mix(summer, autumn, smooth((year - turns) / 0.08F));
		return mix(color, BARE, smooth((year - 2.95F - 0.2F * block) / 0.25F));
	}

	private static boolean hasSeasons(BlockPos pos) {
		ClientLevel level = Minecraft.getInstance().level;
		return level != null && level.dimension() == Level.OVERWORLD
				&& SeasonClock.hasSeasons(level.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).value());
	}

	private static float smooth(float t) {
		float c = Mth.clamp(t, 0.0F, 1.0F);
		return c * c * (3.0F - 2.0F * c);
	}

	private static int mix(int from, int to, float t) {
		int r = (int) Mth.lerp(t, from >> 16 & 255, to >> 16 & 255);
		int g = (int) Mth.lerp(t, from >> 8 & 255, to >> 8 & 255);
		int b = (int) Mth.lerp(t, from & 255, to & 255);
		return r << 16 | g << 8 | b;
	}
}
