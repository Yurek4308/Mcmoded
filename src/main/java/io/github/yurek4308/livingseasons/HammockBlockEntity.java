package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** The colour of a hammock, and on the side of the player also how it swings. */
public final class HammockBlockEntity extends BlockEntity {
	/** The colour until somebody dyes it. */
	public static final int TERRACOTTA = 0xD0603A;
	private static final int UNDYED = -1;
	private static final float PULL = 0.012F;
	private static final float REST = 0.965F;
	/** Degrees per tick that somebody who climbs in or out gives it. */
	private static final float NUDGE = 1.1F;

	private int color = UNDYED;
	private float angle;
	private float previousAngle;
	private float speed;
	private float load;
	private float previousLoad;
	private boolean taken;
	private boolean windy;

	public HammockBlockEntity(BlockPos pos, BlockState state) {
		super(Leisure.HAMMOCK_ENTITY, pos, state);
	}

	public int color() {
		return color == UNDYED ? TERRACOTTA : color;
	}

	/** Degrees to the side. */
	public float angle(float partialTick) {
		return Mth.lerp(partialTick, previousAngle, angle);
	}

	/** 0 for an empty one, 1 while somebody lies in it. */
	public float load(float partialTick) {
		return Mth.lerp(partialTick, previousLoad, load);
	}

	static void swing(Level level, BlockPos pos, BlockState state, HammockBlockEntity hammock) {
		hammock.previousAngle = hammock.angle;
		hammock.previousLoad = hammock.load;
		boolean taken = Naps.isTaken(level, pos);
		if (taken != hammock.taken) {
			hammock.taken = taken;
			hammock.speed += level.getRandom().nextBoolean() ? NUDGE : -NUDGE;
		}
		hammock.load += ((taken ? 1.0F : 0.0F) - hammock.load) * 0.18F;
		long time = level.getGameTime() + pos.getX() * 31L + pos.getZ() * 17L;
		if (time % 40L == 0L) {
			hammock.windy = level.canSeeSky(pos.above());
		}
		float push = 0.0F;
		if (hammock.windy && SeasonClock.isRunning()) {
			// The wind comes in gusts, and one along the ropes hardly moves it.
			Direction wind = SeasonClock.wind();
			float across = wind.getAxis() == state.getValue(HammockBlock.FACING).getAxis() ? 0.25F : 1.0F;
			float gust = 0.55F + 0.45F * Mth.sin(time * 0.041F) * Mth.sin(time * 0.0173F);
			push = (0.004F + 0.11F * SeasonClock.windStrength()) * gust * across * (hammock.taken ? 0.6F : 1.0F);
		}
		hammock.speed = (hammock.speed + push - PULL * hammock.angle) * REST;
		hammock.angle = Mth.clamp(hammock.angle + hammock.speed, -32.0F, 32.0F);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (color != UNDYED) {
			tag.putInt("Color", color);
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		color = tag.contains("Color", Tag.TAG_INT) ? tag.getInt("Color") & 0xFFFFFF : UNDYED;
	}

	@Override
	protected void applyImplicitComponents(DataComponentInput input) {
		super.applyImplicitComponents(input);
		DyedItemColor dyed = input.get(DataComponents.DYED_COLOR);
		color = dyed == null ? UNDYED : dyed.rgb() & 0xFFFFFF;
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		if (color != UNDYED) {
			components.set(DataComponents.DYED_COLOR, new DyedItemColor(color, true));
		}
	}

	@Override
	public void removeComponentsFromTag(CompoundTag tag) {
		tag.remove("Color");
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Nullable
	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
