package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.Locale;

/** When and where fireflies come out: on warm, still and dry summer evenings. */
public final class Fireflies {
	/** Shortly after sunset. */
	private static final int DUSK = 12700;
	private static final int DAWN = 22600;

	private Fireflies() {
	}

	/** How many are in the air now, 0 to 1. The first half of the night is the best. */
	public static float abundance(Level level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning() || SeasonClock.weather().wet || level.isRaining()) {
			return 0.0F;
		}
		float year = SeasonClock.year();
		int time = (int) (level.getDayTime() % 24000L);
		if (year < 1.0F || year > 2.15F || time < DUSK || time > DAWN) {
			return 0.0F;
		}
		Holder<Biome> biome = level.getBiome(pos);
		if (biome.value().getBaseTemperature() > 1.0F || Climate.outdoorTemperature(level, pos) < 9.0F) {
			return 0.0F;
		}
		float evening = Mth.clamp((time - DUSK) / 900.0F, 0.0F, 1.0F) * Mth.clamp((DAWN - time) / 5000.0F, 0.15F, 1.0F);
		float season = Mth.clamp((year - 1.0F) / 0.2F, 0.0F, 1.0F) * Mth.clamp((2.15F - year) / 0.25F, 0.0F, 1.0F);
		return evening * season * Mth.clamp(1.3F - 2.0F * SeasonClock.windStrength(), 0.0F, 1.0F);
	}

	static void catchOne(ServerPlayer player, Firefly kind) {
		ItemStack bottle = player.getMainHandItem();
		if (!bottle.is(Items.GLASS_BOTTLE) || player.isSpectator() || abundance(player.level(), player.blockPosition()) <= 0.0F) {
			return;
		}
		bottle.consume(1, player);
		player.getInventory().placeItemBackInInventory(new ItemStack(SeasonBlocks.FIREFLY_JARS.get(kind.glow.ordinal())));
		player.swing(InteractionHand.MAIN_HAND, true);
		SeasonTriggers.happened(player, "caught_" + kind.name().toLowerCase(Locale.ROOT));
		player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.7F, 1.6F);
	}
}
