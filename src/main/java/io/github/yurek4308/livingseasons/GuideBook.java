package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

/**
 * The Book of Seasons, which explains the whole mod. Everybody gets one the first time they come into a world with the
 * mod, and never again, not even after dying. Another one is made from a book and a few leaves. The client opens it.
 */
public final class GuideBook {
	public static final Item GUIDE = Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id("guide"),
			new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
	/** Whether this player has had the book from the mod. Kept through death and the end portal. */
	@SuppressWarnings("deprecation")
	private static final AttachmentType<Boolean> GIVEN = AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).copyOnDeath()
			.buildAndRegister(LivingSeasons.id("guide_given"));

	private GuideBook() {
	}

	static void init() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> welcome(handler.player));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> entries.addAfter(Items.WRITABLE_BOOK, GUIDE));
	}

	/**
	 * Gives the book to somebody who has never had it from the mod, unless the world does not want that.
	 *
	 * @return whether the book was given
	 */
	public static boolean welcome(ServerPlayer player) {
		AttachmentTarget target = (AttachmentTarget) player;
		if (!SeasonConfig.get().giveGuide || Boolean.TRUE.equals(target.getAttached(GIVEN))) {
			return false;
		}
		target.setAttached(GIVEN, true);
		player.getInventory().placeItemBackInInventory(new ItemStack(GUIDE));
		return true;
	}
}
