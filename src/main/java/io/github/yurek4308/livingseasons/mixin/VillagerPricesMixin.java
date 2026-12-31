package io.github.yurek4308.livingseasons.mixin;

import io.github.yurek4308.livingseasons.VillageSeasons;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Food is dearer in winter and cheaper in summer. Left out quietly if the game prices trades in another way. */
@Mixin(Villager.class)
abstract class VillagerPricesMixin {
	@Inject(method = "updateSpecialPrices", require = 0, at = @At("TAIL"))
	private void livingseasons$seasonalPrices(Player player, CallbackInfo info) {
		for (MerchantOffer offer : ((Villager) (Object) this).getOffers()) {
			int dearer = VillageSeasons.seasonalPrice(offer);
			if (dearer != 0) {
				offer.addToSpecialPriceDiff(dearer);
			}
		}
	}
}
