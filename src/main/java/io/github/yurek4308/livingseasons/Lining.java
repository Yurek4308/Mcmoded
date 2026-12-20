package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * What has been sewn into a piece of armour: wool or fur against the frost, ice against the heat.
 *
 * @param material the item it was made of, by name, so that armour survives when its mod is gone
 */
public record Lining(Kind kind, ResourceLocation material) {
	public enum Kind implements StringRepresentable {
		WOOL("wool", 1.0F, -1.0F),
		FUR("fur", 1.5F, -1.5F),
		ICE("ice", -0.5F, 4.0F);

		private static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		public final String id;
		/** Like {@link ClothesItem#warmth}. */
		public final float warmth;
		/** Like {@link ClothesItem#airy}. */
		public final float airy;

		Kind(String id, float warmth, float airy) {
			this.id = id;
			this.warmth = warmth;
			this.airy = airy;
		}

		/** What kind of lining can be made of this item, or null. */
		@Nullable
		static Kind of(ItemStack stack) {
			return stack.is(ItemTags.WOOL) ? WOOL : stack.is(SeasonTags.FUR) ? FUR : stack.is(SeasonTags.COLD_LINING) ? ICE : null;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}

	private static final Codec<Lining> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Kind.CODEC.fieldOf("kind").forGetter(Lining::kind),
			ResourceLocation.CODEC.fieldOf("material").forGetter(Lining::material)).apply(instance, Lining::new));
	private static final StreamCodec<RegistryFriendlyByteBuf, Lining> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT.map(number -> Kind.values()[Math.floorMod(number, Kind.values().length)], Kind::ordinal), Lining::kind,
			ResourceLocation.STREAM_CODEC, Lining::material, Lining::new);
	public static final DataComponentType<Lining> TYPE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("lining"),
			DataComponentType.<Lining>builder().persistent(CODEC).networkSynchronized(STREAM_CODEC).build());

	static void init() {
		LiningRecipe.init();
	}

	@Nullable
	public static Lining in(ItemStack armor) {
		return armor.get(TYPE);
	}

	/** How many pieces of wool, fur or ice this armour takes, or 0 for anything that cannot be lined. */
	public static int needed(ItemStack armor) {
		EquipmentSlot slot = armor.getItem() instanceof ArmorItem item ? item.getEquipmentSlot()
				: armor.is(ItemTags.HEAD_ARMOR) ? EquipmentSlot.HEAD : armor.is(ItemTags.CHEST_ARMOR) ? EquipmentSlot.CHEST
				: armor.is(ItemTags.LEG_ARMOR) ? EquipmentSlot.LEGS : armor.is(ItemTags.FOOT_ARMOR) ? EquipmentSlot.FEET : EquipmentSlot.MAINHAND;
		return switch (slot) {
			case HEAD, FEET -> 2;
			case LEGS -> 3;
			case CHEST -> 4;
			default -> 0;
		};
	}

	/** The same armour with this inside. Its colour, enchantments and wear stay. */
	static ItemStack sew(ItemStack armor, ItemStack material) {
		Kind kind = Kind.of(material);
		ItemStack lined = armor.copyWithCount(1);
		if (kind != null) {
			lined.set(TYPE, new Lining(kind, BuiltInRegistries.ITEM.getKey(material.getItem())));
		}
		return lined;
	}

	public Item item() {
		return BuiltInRegistries.ITEM.get(material);
	}

	/** The colour of what looks out at the collar. */
	public int color() {
		return switch (kind) {
			case WOOL -> item() instanceof BlockItem wool ? wool.getBlock().defaultMapColor().col : 0xFFFFFF;
			case FUR -> item() == Items.RABBIT_HIDE ? 0xD9B68A : 0xB89068;
			case ICE -> 0xA9D4F8;
		};
	}
}
