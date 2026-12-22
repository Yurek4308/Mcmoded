package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A thermos keeps tea hot all day. Hot tea in a bottle goes cold in the frost after a while; poured into a thermos, it stays hot.
 * Two bottles fill it, and it gives four hot sips.
 */
public final class ThermosItem extends Item {
	public static final int MOST = 4;
	private static final int PER_BOTTLE = 2;
	public static final DataComponentType<Integer> HOT_SIPS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("hot_sips"),
			DataComponentType.<Integer>builder().persistent(Codec.intRange(0, MOST)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
	public static final DataComponentType<String> TEA = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("thermos_tea"),
			DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build());

	ThermosItem(Properties properties) {
		super(properties);
	}

	public static int sips(ItemStack thermos) {
		return thermos.getOrDefault(HOT_SIPS, 0);
	}

	private static Item tea(ItemStack thermos) {
		String id = thermos.get(TEA);
		return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
	}

	/** Hot tea in the other hand is poured in; otherwise one drinks. */
	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack thermos = player.getItemInHand(hand);
		ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		if (TeaItem.isHot(other) && sips(thermos) <= MOST - PER_BOTTLE && (sips(thermos) == 0 || tea(thermos) == other.getItem())) {
			if (!level.isClientSide) {
				thermos.set(TEA, BuiltInRegistries.ITEM.getKey(other.getItem()).toString());
				thermos.set(HOT_SIPS, sips(thermos) + PER_BOTTLE);
				if (!player.hasInfiniteMaterials()) {
					other.shrink(1);
					player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
				}
				level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 0.9F);
			}
			return InteractionResultHolder.sidedSuccess(thermos, level.isClientSide);
		}
		if (sips(thermos) == 0) {
			return InteractionResultHolder.pass(thermos);
		}
		player.startUsingItem(hand);
		return InteractionResultHolder.consume(thermos);
	}

	@Override
	public ItemStack finishUsingItem(ItemStack thermos, Level level, LivingEntity drinker) {
		if (drinker instanceof ServerPlayer player) {
			int lasts = tea(thermos) instanceof TeaItem tea ? tea.lasts() : 4 * 1200;
			player.addEffect(new MobEffectInstance(SeasonItems.WARMED, lasts));
			player.removeEffect(SeasonItems.REFRESHED);
			Body.warm(player, 0.35F);
			SeasonTriggers.happened(player, "thermos");
			if (!player.hasInfiniteMaterials()) {
				thermos.set(HOT_SIPS, sips(thermos) - 1);
			}
			level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.6F, 1.1F);
		}
		return thermos;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity drinker) {
		return 32;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.DRINK;
	}

	@Override
	public boolean isBarVisible(ItemStack thermos) {
		return sips(thermos) > 0;
	}

	@Override
	public int getBarWidth(ItemStack thermos) {
		return Math.round(13.0F * sips(thermos) / MOST);
	}

	@Override
	public int getBarColor(ItemStack thermos) {
		return 0xE8913A;
	}

	@Override
	public void appendHoverText(ItemStack thermos, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		if (sips(thermos) > 0) {
			lines.add(Component.translatable("livingseasons.thermos.sips", Component.translatable(tea(thermos).getDescriptionId()), sips(thermos), MOST)
					.withStyle(ChatFormatting.GOLD));
		} else {
			lines.add(Component.translatable("livingseasons.thermos.empty").withStyle(ChatFormatting.GRAY));
		}
		lines.add(Component.translatable("livingseasons.thermos.fill").withStyle(ChatFormatting.GRAY));
	}
}
