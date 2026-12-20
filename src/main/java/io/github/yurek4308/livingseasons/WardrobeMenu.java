package io.github.yurek4308.livingseasons;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The places for clothes, next to the inventory. */
public final class WardrobeMenu extends AbstractContainerMenu {
	public static final MenuType<WardrobeMenu> TYPE = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("wardrobe"),
			new MenuType<>(WardrobeMenu::new, FeatureFlags.VANILLA_SET));
	public static final int SLOT_X = 80;
	public static final int SLOT_Y = 18;
	public static final int SLOT_STEP = 18;
	private static final int KINDS = Clothes.values().length;

	private final Container clothes;

	public WardrobeMenu(int id, Inventory inventory) {
		this(id, inventory, new SimpleContainer(KINDS));
	}

	private WardrobeMenu(int id, Inventory inventory, Container clothes) {
		super(TYPE, id);
		this.clothes = clothes;
		for (Clothes kind : Clothes.FROM_HEAD_TO_FOOT) {
			addSlot(new Slot(clothes, kind.ordinal(), SLOT_X, SLOT_Y + Clothes.FROM_HEAD_TO_FOOT.indexOf(kind) * SLOT_STEP) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return Clothes.of(stack) == kind;
				}

				@Override
				public int getMaxStackSize() {
					return 1;
				}
			});
		}
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 120 + row * 18));
			}
		}
		for (int column = 0; column < 9; column++) {
			addSlot(new Slot(inventory, column, 8 + column * 18, 178));
		}
	}

	static void init() {
		// Loading the class registers the menu.
	}

	public static void open(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive()) {
			return;
		}
		// Gives back what is on the cursor and in the crafting grid of the inventory.
		player.doCloseContainer();
		player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> {
			SimpleContainer clothes = new SimpleContainer(KINDS);
			for (Clothes kind : Clothes.values()) {
				clothes.setItem(kind.ordinal(), Wardrobe.worn(owner, kind).copy());
			}
			clothes.addListener(changed -> {
				for (Clothes kind : Clothes.values()) {
					if (!ItemStack.matches(changed.getItem(kind.ordinal()), Wardrobe.worn(owner, kind))) {
						Wardrobe.wear(owner, kind, changed.getItem(kind.ordinal()).copy());
					}
				}
			});
			return new WardrobeMenu(id, inventory, clothes);
		}, Component.translatable("livingseasons.wardrobe")));
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();
		int hotbar = KINDS + 27;
		int end = KINDS + 36;
		boolean moved;
		if (index < KINDS) {
			moved = moveItemStackTo(stack, KINDS, end, false);
		} else {
			moved = moveItemStackTo(stack, 0, KINDS, false)
					|| (index < hotbar ? moveItemStackTo(stack, hotbar, end, false) : moveItemStackTo(stack, KINDS, hotbar, false));
		}
		if (!moved) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return before;
	}

	@Override
	public boolean stillValid(Player player) {
		return player.isAlive();
	}
}
