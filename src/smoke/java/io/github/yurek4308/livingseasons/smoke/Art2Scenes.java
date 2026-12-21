package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.AshBlock;
import io.github.yurek4308.livingseasons.BerryBushBlock;
import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.HotMeteoriteBlock;
import io.github.yurek4308.livingseasons.Leisure;
import io.github.yurek4308.livingseasons.RingDesign;
import io.github.yurek4308.livingseasons.SapTapBlock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.SwimRingEntity;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.Wild;
import io.github.yurek4308.livingseasons.WildMushroomBlock;
import io.github.yurek4308.livingseasons.WonderBlocks;
import io.github.yurek4308.livingseasons.client.TextureDetail;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The textures of 1.8 close up, with the finest pictures switched on: mushrooms, berries, the sap tap, meteorites, star lanterns, hammocks and swim rings. */
final class Art2Scenes {
	/** The pack has to load before the picture is taken. */
	private static final int TICKS = 140;

	private Art2Scenes() {
	}

	static List<Extra> all() {
		return List.of(
				fine("58-mushrooms").at(32, 1, 24, 0.0F, 48.0F).start(Art2Scenes::mushrooms),
				fine("58-berries").at(32, 1, 24, -8.0F, 34.0F).start(Art2Scenes::berries),
				fine("58-sap-tap").at(31, 1, -2, 20.0F, 14.0F).start(Art2Scenes::sapTap),
				fine("58-meteorite").at(32, 2, 24, 0.0F, 38.0F).withShaders().start(Art2Scenes::meteorite),
				fine("58-star-lantern").at(32, 1, 24, 0.0F, 16.0F).withShaders().start(Art2Scenes::starLanterns),
				fine("58-hammocks").at(-8, 2, -9, 0.0F, 22.0F).withShaders().start(Art2Scenes::hammocks),
				fine("58-swim-rings").at(0, 2, -10, 180.0F, 44.0F).withShaders().start(Art2Scenes::rings),
				fine("58-swimsuit").at(0, 1, -8, 160.0F, 8.0F).posing().start(Art2Scenes::swimsuit));
	}

	/** A scene with the 64x pictures, which switches back to the normal ones afterwards. */
	private static Extra fine(String name) {
		return new Extra(name, TICKS).everyTick((client, step) -> {
			if (step == 1) {
				use(client, 64);
			}
		}).check(client -> use(client, 0));
	}

	private static void use(Minecraft client, int detail) {
		SeasonConfig.get().textureDetail = detail;
		TextureDetail.apply(client);
	}

	private static void calm(Stage stage, float year, int time) {
		stage.year(year);
		stage.command("season weather clear");
		stage.command("season wind east 0");
		stage.command("time set " + time);
	}

	private static void set(Stage stage, int x, int y, int z, BlockState state) {
		stage.level().setBlock(stage.at(x, y, z), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	/** A flat lawn east of the house, as NatureScenes uses it. */
	private static void lawn(Stage stage) {
		for (int x = 24; x <= 40; x++) {
			for (int z = 20; z <= 32; z++) {
				set(stage, x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = 1; y <= 4; y++) {
					set(stage, x, y, z, Blocks.AIR.defaultBlockState());
				}
			}
		}
	}

	private static void mushrooms(Stage stage) {
		calm(stage, 2.0F, 5000);
		lawn(stage);
		Wild[] kinds = {Wild.PORCINI, Wild.CHANTERELLE, Wild.BIRCH_BOLETE, Wild.RUSSULA, Wild.DEATH_CAP};
		for (int i = 0; i < kinds.length; i++) {
			set(stage, 31 + i % 3, 1, 26 + i / 3, Forage.plant(kinds[i]).defaultBlockState().setValue(WildMushroomBlock.AGE, 2));
		}
		set(stage, 33, 1, 27, Forage.plant(Wild.PORCINI).defaultBlockState().setValue(WildMushroomBlock.AGE, 0));
	}

	private static void berries(Stage stage) {
		calm(stage, 1.5F, 5000);
		lawn(stage);
		Wild[] kinds = {Wild.WILD_STRAWBERRY, Wild.BLUEBERRY, Wild.RASPBERRY, Wild.BLACKBERRY};
		for (int i = 0; i < kinds.length; i++) {
			set(stage, 30 + i, 1, 26, Forage.plant(kinds[i]).defaultBlockState().setValue(BerryBushBlock.AGE, BerryBushBlock.RIPE));
			set(stage, 30 + i, 1, 27, Forage.plant(kinds[i]).defaultBlockState().setValue(BerryBushBlock.AGE, 1));
		}
	}

	private static void sapTap(Stage stage) {
		calm(stage, 0.5F, 4000);
		for (int y = 1; y <= 5; y++) {
			set(stage, 30, y, 0, Blocks.BIRCH_LOG.defaultBlockState());
		}
		set(stage, 30, 2, -1, BirchSap.SAP_TAP.defaultBlockState().setValue(SapTapBlock.LEVEL, 3).setValue(SapTapBlock.DRIPPING, true));
		set(stage, 31, 2, 0, BirchSap.SAP_TAP.defaultBlockState().setValue(SapTapBlock.FACING, Direction.EAST));
	}

	/** What a meteorite leaves: rocks still glowing in all three heats, cold ones with iron in them, and ash. */
	private static void meteorite(Stage stage) {
		calm(stage, 2.0F, 6000);
		lawn(stage);
		BlockState hot = WonderBlocks.HOT_METEORITE.defaultBlockState();
		int[][] heats = {{31, 27, 3}, {32, 27, 2}, {33, 27, 1}, {32, 28, 3}};
		for (int[] rock : heats) {
			set(stage, rock[0], 1, rock[1], hot.setValue(HotMeteoriteBlock.HEAT, rock[2]));
		}
		set(stage, 31, 1, 28, WonderBlocks.METEORITE.defaultBlockState());
		set(stage, 33, 1, 28, WonderBlocks.METEORIC_ORE.defaultBlockState());
		set(stage, 32, 2, 28, WonderBlocks.METEORIC_ORE.defaultBlockState());
		for (int x = 30; x <= 34; x++) {
			set(stage, x, 1, 26, WonderBlocks.ASH.defaultBlockState().setValue(AshBlock.LAYERS, 1 + Math.abs(x - 32)));
		}
	}

	private static void starLanterns(Stage stage) {
		calm(stage, 2.0F, 13200);
		lawn(stage);
		set(stage, 31, 1, 27, WonderBlocks.STAR_LANTERN.defaultBlockState());
		set(stage, 33, 4, 27, Blocks.OAK_PLANKS.defaultBlockState());
		set(stage, 33, 3, 27, Blocks.CHAIN.defaultBlockState());
		set(stage, 33, 2, 27, WonderBlocks.STAR_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		for (int x : new int[] {32, 34}) {
			set(stage, x, 0, 27, Blocks.END_STONE.defaultBlockState());
			set(stage, x, 1, 27, WonderBlocks.STAR_SHARD_BLOCK.defaultBlockState());
		}
	}

	/** Two hammocks between bare posts, one as it comes and one dyed. */
	private static void hammocks(Stage stage) {
		calm(stage, 2.0F, 5000);
		stage.player().setGameMode(GameType.SURVIVAL);
		for (BlockPos pos : BlockPos.betweenClosed(stage.at(-17, 1, -12), stage.at(0, 2, -1))) {
			if (stage.level().getBlockState(pos).getBlock() instanceof BushBlock) {
				stage.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
		}
		for (int i = 0; i < 3; i++) {
			for (int y = 1; y <= 4; y++) {
				stage.level().setBlockAndUpdate(stage.at(-12 + i * 4, y, -5), Blocks.OAK_LOG.defaultBlockState());
			}
		}
		hang(stage, stage.at(-12, 1, -5), -1);
		hang(stage, stage.at(-8, 1, -5), 0x3C6FC4);
		stage.player().setGameMode(GameType.SPECTATOR);
	}

	private static void hang(Stage stage, BlockPos post, int color) {
		ItemStack hammock = new ItemStack(Leisure.HAMMOCK_ITEM);
		if (color >= 0) {
			hammock.set(DataComponents.DYED_COLOR, new DyedItemColor(color, true));
		}
		hammock.useOn(new UseOnContext(stage.level(), stage.player(), InteractionHand.MAIN_HAND, hammock,
				new BlockHitResult(Vec3.atCenterOf(post).add(0.5, 0.0, 0.0), Direction.EAST, post, false)));
	}

	/** All five rings side by side on the river. */
	private static void rings(Stage stage) {
		calm(stage, 2.0F, 5000);
		BlockPos river = stage.at(0, 0, 0);
		stage.level().getEntitiesOfClass(SwimRingEntity.class, new AABB(stage.at(0, 0, -14)).inflate(20.0)).forEach(Entity::discard);
		for (int i = 0; i < RingDesign.values().length; i++) {
			SwimRingEntity ring = new SwimRingEntity(Leisure.SWIM_RING, stage.level());
			ring.setDesign(RingDesign.values()[i]);
			ring.setPos(river.getX() + 0.5 + (i - 2) * 1.45, river.getY() + 0.8, river.getZ() + 0.5 - (i % 2 == 0 ? 12.4 : 13.6));
			ring.setYRot(190.0F + i * 30.0F);
			stage.level().addFreshEntity(ring);
		}
	}

	private static void swimsuit(Stage stage) {
		calm(stage, 2.0F, 5000);
		stage.player().setGameMode(GameType.SURVIVAL);
		Wardrobe.wear(stage.player(), Clothes.UNDER, new ItemStack(SeasonItems.SWIMSUIT));
	}
}
