package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Honey;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Shows every kind of honey with a picture of its own. It sits on top of whatever model the game, a resource pack or
 * another mod has for honey bottles, so plain honey looks the way they want it.
 */
final class HoneyModel extends WrappedModel {
	private static final ResourceLocation BOTTLE = ResourceLocation.withDefaultNamespace("honey_bottle");

	private final ItemOverrides kinds;

	private HoneyModel(BakedModel plain) {
		super(plain);
		kinds = new ItemOverrides(null, null, List.of()) {
			@Nullable
			@Override
			public BakedModel resolve(BakedModel model, ItemStack bottle, @Nullable ClientLevel level, @Nullable LivingEntity holder, int seed) {
				Honey kind = Honey.in(bottle);
				BakedModel own = kind == null ? null : Minecraft.getInstance().getModelManager().getModel(picture(kind));
				return own != null ? own : plain.getOverrides().resolve(plain, bottle, level, holder, seed);
			}
		};
	}

	private static ResourceLocation picture(Honey kind) {
		return LivingSeasons.id("item/" + kind.id + "_honey");
	}

	static void load(ModelLoadingPlugin.Context context) {
		for (Honey kind : Honey.values()) {
			context.addModels(picture(kind));
		}
		context.modifyModelAfterBake().register((model, bake) -> {
			ModelResourceLocation id = bake.topLevelId();
			return model != null && id != null && id.id().equals(BOTTLE) && id.getVariant().equals(ModelResourceLocation.INVENTORY_VARIANT)
					? new HoneyModel(model) : model;
		});
	}

	@Override
	public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
		return inner.getQuads(state, side, random);
	}

	@Override
	public boolean isCustomRenderer() {
		return inner.isCustomRenderer();
	}

	@Override
	public ItemOverrides getOverrides() {
		return kinds;
	}
}
