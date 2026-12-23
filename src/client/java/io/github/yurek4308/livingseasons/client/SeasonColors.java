package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BareBranchesBlock;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.LeafKind;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.Orchard;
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
	/**
	 * How leaves turn: green, yellow-green, gold and then the colour of the tree. Grey leaf textures swallow almost half
	 * of the light, so these are bright. One row for each {@link LeafKind}, without the summer green at the start.
	 */
	private static final int[][] TURNING = {
			{0xCBC348, 0xF4C63E, 0xF4A63C, 0xEA8E38},
			{0xD2CE4C, 0xF6D848, 0xFADC4C, 0xF2CC46},
			{0xD8B448, 0xF29E42, 0xEC6A3E, 0xDE5038},
			{0xC2B24A, 0xE0AC4A, 0xD49044, 0xC27E3E}
	};
	private static final float[] TURNING_AT = {0.0F, 0.2F, 0.5F, 0.78F, 1.0F};
	/** Painted textures are lighter than grey ones and would glow in the same colours. */
	private static final float PAINTED_SHADE = 0.78F;
	private static final int DRY = 0xAE8B60;
	private static final int BARE = 0x7B6448;
	private static final int WHITE = 0xFFFFFF;
	private static final int HOAR = 0xE4F0F6;
	private static final int FRESH = 0x86C24A;
	private static final int BLOSSOM_WHITE = 0xFFF2F4;
	private static final int BLOSSOM_PINK = 0xFFBCD0;

	/** Grass through the year: position, colour, and how strongly it replaces the biome colour. */
	private static final float[] GRASS_YEAR = {0.0F, 0.35F, 1.3F, 1.8F, 2.2F, 2.7F, 3.2F, 4.0F};
	private static final int[] GRASS_COLOR = {0x9A9460, 0x7CC24A, 0x7CC24A, 0xC8B04E, 0xB4AE56, 0xA89C58, 0x9A9460, 0x9A9460};
	private static final float[] GRASS_STRENGTH = {0.8F, 0.15F, 0.0F, 0.75F, 0.6F, 0.75F, 0.8F, 0.8F};

	/** The year as currently drawn. It moves in steps, so that chunks are not redrawn all the time. */
	private static volatile float shownYear = SeasonClock.OFF;
	private static volatile float shownHoar;

	private SeasonColors() {
	}

	static float shownYear() {
		return shownYear;
	}

	static void show(float year) {
		shownYear = year;
	}

	static float shownHoar() {
		return shownHoar;
	}

	static void showHoar(float hoar) {
		shownHoar = hoar;
	}

	static void register() {
		ColorProviderRegistry.BLOCK.register(SeasonColors::grass,
				Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.SUGAR_CANE);
		for (Block leaves : new Block[] {Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.ACACIA_LEAVES, Blocks.VINE}) {
			LeafKind kind = leaves == Blocks.VINE ? LeafKind.ORANGE : LeafKind.of(leaves);
			boolean apples = leaves == Blocks.OAK_LEAVES;
			ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> view == null || pos == null ? FoliageColor.getDefaultColor()
					: blossoming(pos, leaves(pos, BiomeColors.getAverageFoliageColor(view, pos), kind), apples), leaves);
		}
		ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> view == null || pos == null ? FoliageColor.getBirchColor()
				: leaves(pos, FoliageColor.getBirchColor(), LeafKind.YELLOW), Blocks.BIRCH_LEAVES);
		// Needles never turn, but the hoarfrost whitens them too.
		ColorProviderRegistry.BLOCK.register((state, view, pos, tint) -> view == null || pos == null ? FoliageColor.getEvergreenColor()
				: rime(pos, FoliageColor.getEvergreenColor(), 0.7F), Blocks.SPRUCE_LEAVES);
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
		// The calculation expects the tone of a tint, which is brighter than what the eye gets to see.
		int bright = brighten(texture);
		int wanted = leaves(pos, bright, kind, true);
		if (wanted == bright) {
			return WHITE;
		}
		wanted = shade(wanted, PAINTED_SHADE);
		return share(wanted, texture, 16) << 16 | share(wanted, texture, 8) << 8 | share(wanted, texture, 0);
	}

	private static int brighten(int color) {
		return (int) Math.min(255.0F, (color >> 16 & 255) / PAINTED_SHADE) << 16 | (int) Math.min(255.0F, (color >> 8 & 255) / PAINTED_SHADE) << 8
				| (int) Math.min(255.0F, (color & 255) / PAINTED_SHADE);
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
		int grass = mix(biomeColor, color, Mth.lerp(t, GRASS_STRENGTH[i], GRASS_STRENGTH[i + 1]));
		// Hoarfrost lies in hollows and patches first.
		float hoar = shownHoar * Mth.clamp(0.45F + 0.75F * Noise.smooth(pos.getX(), pos.getZ(), 6, 31), 0.0F, 1.0F);
		return hoar > 0.0F ? mix(grass, HOAR, 0.85F * hoar) : grass;
	}

	private static int leaves(BlockPos pos, int summer, LeafKind kind) {
		return leaves(pos, summer, kind, false);
	}

	private static int leaves(BlockPos pos, int summer, LeafKind kind, boolean painted) {
		return rime(pos, turned(pos, summer, kind, painted), 0.6F);
	}

	/** Apple trees blossom in late spring: white and pale pink flowers all over the crown, thickest towards its edge. */
	private static int blossoming(BlockPos pos, int color, boolean apples) {
		if (!apples || shownYear < 0.5F || shownYear > 1.15F || !Orchard.isAppleTree(pos) || !hasSeasons(pos)) {
			return color;
		}
		ClientLevel level = Minecraft.getInstance().level;
		float bloom = level == null ? 0.0F : Orchard.blossom(level.getBiome(pos).value(), shownYear);
		// Most of the crown in flower, pink more often than white, so that it reads as blossom and not as frost.
		float flowers = Mth.clamp((Noise.at(pos.getX(), pos.getY(), pos.getZ()) - 0.12F) * 2.2F, 0.0F, 1.0F);
		return mix(color, Noise.at(pos.getX(), pos.getY() + 7, pos.getZ()) > 0.35F ? BLOSSOM_PINK : BLOSSOM_WHITE, 0.9F * bloom * flowers);
	}

	/** Hoarfrost on a crown: whiter at the top and in patches, never as white as on the grass. */
	private static int rime(BlockPos pos, int color, float most) {
		float hoar = shownHoar;
		if (hoar <= 0.0F || !hasSeasons(pos)) {
			return color;
		}
		float patch = Mth.clamp(0.35F + 0.8F * Noise.smooth(pos.getX() + pos.getY() * 3, pos.getZ(), 5, 33), 0.0F, 1.0F);
		return mix(color, HOAR, most * hoar * patch);
	}

	private static int turned(BlockPos pos, int summer, LeafKind kind, boolean painted) {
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

		return autumn(pos, summer, kind, year, painted);
	}

	/** Autumn rolls down from the mountain tops, tree by tree. Inside one crown the colours flow into each other. */
	private static int autumn(BlockPos pos, int summer, LeafKind kind, float year, boolean painted) {
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		float height = Mth.clamp((y - 64) / 96.0F, 0.0F, 1.0F);
		float tree = Noise.smooth(x, z, 13, 21);
		float begins = 2.0F + 0.3F * (1.0F - height) + 0.18F * tree;
		float turned = (year - begins) / 0.42F + 0.22F * (Noise.cloud(x, y, z, 5) - 0.5F);
		// Not every tree goes all the way. Some stop at gold.
		float end = 0.74F + 0.26F * Noise.smooth(x, z, 15, 22);
		turned = Mth.clamp(turned, 0.0F, 1.0F) * end;
		int[] colors = TURNING[kind.ordinal()];
		int i = 0;
		while (i < TURNING_AT.length - 2 && turned >= TURNING_AT[i + 1]) {
			i++;
		}
		float t = (turned - TURNING_AT[i]) / (TURNING_AT[i + 1] - TURNING_AT[i]);
		// Pink would turn grey on its way to green, so blossoms go straight to gold.
		int first = painted ? mix(summer, colors[1], 0.5F) : colors[0];
		int color = mix(i == 0 ? summer : i == 1 ? first : colors[i - 1], i == 0 ? first : colors[i], Mth.clamp(t, 0.0F, 1.0F));
		color = mix(color, DRY, 0.8F * smooth((year - 2.75F - 0.12F * tree) / 0.2F));
		color = mix(color, BARE, smooth((year - 3.0F) / 0.2F));
		// A breath of light and shade, so that a crown does not look flat.
		float light = turned <= 0.0F ? 1.0F : 0.94F + 0.06F * Noise.cloud(x, y, z, 3);
		return shade(color, light);
	}

	private static int shade(int color, float light) {
		return (int) ((color >> 16 & 255) * light) << 16 | (int) ((color >> 8 & 255) * light) << 8 | (int) ((color & 255) * light);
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
