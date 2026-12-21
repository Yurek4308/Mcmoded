package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Drawings of snow and mud on walls and floors, and wiped places on windows. Rain washes them off, snow melts in the
 * warmth, and mud dries and crumbles away.
 */
public final class Paintings extends SavedData {
	private static final Factory<Paintings> FACTORY = new Factory<>(Paintings::new, Paintings::load, null);
	private static final int MOST = 6000;
	private static final double ARM = 6.5;
	private static final double SEEN = 64.0;
	private static final double FORGOTTEN = 96.0;
	/** Each drawing feels the weather about this often. */
	private static final int WEATHER_INTERVAL = 40;
	private static final int DRYING_TICKS = 2400;
	private static final int SPOTS_PER_BALL = 260;

	public static final float BRUSH = 1.5F;
	public static final float HAND = 4.2F;

	private final Map<Canvas.Key, Canvas> canvases = new LinkedHashMap<>();
	private final Map<Canvas.Key, Long> wetSince = new HashMap<>();
	private final Set<Canvas.Key> changed = new LinkedHashSet<>();
	private final ArrayDeque<Canvas.Key> round = new ArrayDeque<>();
	private final Map<UUID, Set<Canvas.Key>> shown = new HashMap<>();
	private final Map<UUID, Integer> paintUsed = new HashMap<>();

	public static Paintings get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID + "_paintings");
	}

	private static Paintings load(CompoundTag tag, HolderLookup.Provider registries) {
		Paintings paintings = new Paintings();
		for (Tag entry : tag.getList("Canvases", Tag.TAG_COMPOUND)) {
			CompoundTag saved = (CompoundTag) entry;
			Canvas canvas = Canvas.unpack(saved.getByteArray("Spots"), saved.getBoolean("Dry"));
			if (!canvas.isEmpty()) {
				paintings.canvases.put(new Canvas.Key(BlockPos.of(saved.getLong("Pos")), Direction.from3DDataValue(saved.getByte("Face")),
						saved.getByte("Depth")), canvas);
			}
		}
		return paintings;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		canvases.forEach((key, canvas) -> {
			CompoundTag saved = new CompoundTag();
			saved.putLong("Pos", key.pos().asLong());
			saved.putByte("Face", (byte) key.face().get3DDataValue());
			saved.putByte("Depth", (byte) key.depth());
			saved.putBoolean("Dry", canvas.isDry());
			saved.putByteArray("Spots", canvas.pack());
			list.add(saved);
		});
		tag.put("Canvases", list);
		return tag;
	}

	/** What a player draws with: snow, mud, or the bare hand for wiping. Null for anything else. */
	public static Byte toolOf(ItemStack stack) {
		return stack.isEmpty() ? (Byte) Canvas.CLEAN : stack.is(Items.SNOWBALL) ? (Byte) Canvas.SNOW
				: stack.is(SeasonItems.MUD_BALL) ? (Byte) Canvas.MUD : null;
	}

	/** Balls are thrown by default and only draw while sneaking. A bare hand just wipes. */
	public static boolean isDrawing(Player player) {
		Byte tool = toolOf(player.getMainHandItem());
		return tool != null && !player.isSpectator() && player.mayBuild() && SeasonConfig.get().drawing
				&& (tool == Canvas.CLEAN ? !player.isSecondaryUseActive() : player.isSecondaryUseActive());
	}

	/** The sides that a hand at this place wipes. On a window that is the outer side too, as if one reached around. */
	public static Set<Canvas.Key> wipedBy(Level level, Canvas.Key touched) {
		Set<Canvas.Key> sides = new LinkedHashSet<>();
		sides.add(touched);
		BlockState state = level.getBlockState(touched.pos());
		if (Windows.isWindow(state)) {
			for (Windows.Pane pane : Windows.panes(level, touched.pos(), state)) {
				if (pane.face().getAxis() == touched.face().getAxis()) {
					sides.add(new Canvas.Key(touched.pos(), pane.face(), Math.round(pane.depth() * Canvas.SIZE)));
				}
			}
		}
		return sides;
	}

	static void receive(ServerPlayer player, StrokePayload stroke) {
		ServerLevel level = player.serverLevel();
		BlockPos pos = stroke.key().pos();
		Byte tool = toolOf(player.getMainHandItem());
		if (!isDrawing(player) || tool == null || !level.isLoaded(pos) || !level.mayInteract(player, pos)
				|| player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > ARM * ARM || !holds(level, stroke.key())) {
			return;
		}
		int changed = get(level).draw(level, stroke, tool);
		if (changed > 0 && tool != Canvas.CLEAN) {
			SeasonTriggers.happened(player, tool == Canvas.MUD ? "drew_with_mud" : "drew_with_snow");
		}
		if (tool != Canvas.CLEAN && changed > 0 && !player.getAbilities().instabuild) {
			Paintings paintings = get(level);
			int used = paintings.paintUsed.merge(player.getUUID(), changed, Integer::sum);
			if (used >= SPOTS_PER_BALL) {
				paintings.paintUsed.put(player.getUUID(), used - SPOTS_PER_BALL);
				player.getMainHandItem().shrink(1);
			}
		}
		if (changed > 0 && player.tickCount % 5 == 0) {
			level.playSound(player, pos, tool == Canvas.CLEAN ? SeasonSounds.WIPE : tool == Canvas.SNOW ? SeasonSounds.STEP_SNOW_SOFT
					: SeasonSounds.STEP_MUD_SOFT, SoundSource.PLAYERS, 0.5F, 0.9F + level.getRandom().nextFloat() * 0.3F);
		}
	}

	/** @return how many spots changed */
	public int draw(ServerLevel level, StrokePayload stroke, byte tool) {
		int changes = 0;
		boolean window = Windows.isWindow(level.getBlockState(stroke.key().pos()));
		for (Canvas.Key key : tool == Canvas.CLEAN ? wipedBy(level, stroke.key()) : Set.of(stroke.key())) {
			Canvas canvas = canvases.get(key);
			byte spot = tool;
			if (tool == Canvas.CLEAN) {
				spot = window && Windows.hasCoating(level, key.pos(), key.face()) ? Canvas.CLEAN : Canvas.NONE;
			}
			if (canvas == null) {
				if (spot == Canvas.NONE || canvases.size() >= MOST) {
					continue;
				}
				canvas = new Canvas();
				canvases.put(key, canvas);
			}
			int spots = canvas.stroke(stroke.u0(), stroke.v0(), stroke.u1(), stroke.v1(), tool == Canvas.CLEAN ? HAND : BRUSH, spot);
			if (spots > 0) {
				touched(level, key, canvas, spot);
			}
			changes += spots;
		}
		return changes;
	}

	private void touched(ServerLevel level, Canvas.Key key, Canvas canvas, byte spot) {
		if (spot == Canvas.MUD) {
			canvas.setDry(false);
			wetSince.put(key, level.getGameTime());
		}
		changed.add(key);
		setDirty();
	}

	/** A ball has burst against a block. */
	public static void splat(ServerLevel level, BlockHitResult hit, byte spot) {
		Canvas.Key key = Canvas.Key.at(hit.getBlockPos(), hit.getDirection(), hit.getLocation());
		if (!SeasonConfig.get().drawing || !holds(level, key)) {
			return;
		}
		Paintings paintings = get(level);
		Canvas canvas = paintings.canvases.get(key);
		if (canvas == null) {
			if (paintings.canvases.size() >= MOST) {
				return;
			}
			canvas = new Canvas();
			paintings.canvases.put(key, canvas);
		}
		Vec3 inside = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getBlockPos()));
		canvas.splat(Canvas.across(key.face(), inside), Canvas.down(key.face(), inside), 3.0F, spot, level.getRandom());
		paintings.touched(level, key, canvas, spot);
	}

	/** For tests. */
	public Canvas canvas(Canvas.Key key) {
		return canvases.get(key);
	}

	/** Whether the block still has a side there. */
	static boolean holds(Level level, Canvas.Key key) {
		BlockState state = level.getBlockState(key.pos());
		if (state.isAir() || !state.getFluidState().isEmpty() || Snow.isSnow(state) || state.is(SeasonBlocks.LEAF_PILE)
				|| state.is(SeasonBlocks.MUD_PUDDLE)) {
			return false;
		}
		Direction.Axis axis = key.face().getAxis();
		boolean positive = key.face().getAxisDirection() == Direction.AxisDirection.POSITIVE;
		for (AABB box : state.getShape(level, key.pos()).toAabbs()) {
			if (Math.abs((positive ? box.max(axis) : box.min(axis)) * Canvas.SIZE - key.depth()) < 0.6) {
				return true;
			}
		}
		return false;
	}

	/** Lets the weather work on the drawings. Called every tick. */
	public void tick(ServerLevel level) {
		if (canvases.isEmpty() && changed.isEmpty()) {
			return;
		}
		if (round.isEmpty()) {
			round.addAll(canvases.keySet());
		}
		for (int i = Math.max(1, canvases.size() / WEATHER_INTERVAL); i > 0 && !round.isEmpty(); i--) {
			Canvas.Key key = round.poll();
			Canvas canvas = canvases.get(key);
			if (canvas != null && level.isLoaded(key.pos())) {
				if (!holds(level, key)) {
					remove(key);
				} else if (weather(level, key, canvas)) {
					changed.add(key);
					setDirty();
				}
				if (canvas.isEmpty()) {
					remove(key);
				}
			}
		}
		if (level.getGameTime() % 4L == 0L) {
			show(level);
		}
	}

	private void remove(Canvas.Key key) {
		canvases.remove(key);
		wetSince.remove(key);
		changed.add(key);
		setDirty();
	}

	/** Rain, warmth and time work on a drawing. */
	private boolean weather(ServerLevel level, Canvas.Key key, Canvas canvas) {
		RandomSource random = level.getRandom();
		BlockPos front = key.pos().relative(key.face());
		Biome biome = level.getBiome(front).value();
		boolean rain = level.isRaining() && Windows.isExposed(level, key.pos(), key.face())
				&& biome.getPrecipitationAt(front) == Biome.Precipitation.RAIN;
		boolean frosty = Climate.temperature(level, front) <= 0.0F;
		float melting = frosty ? 0.0F : Climate.warmth(level, front) >= Climate.MELTING ? 0.35F : 0.10F;
		float dulling = rain ? 0.12F : Windows.frost(level, key.pos()) > 0.1F ? 0.012F : SeasonClock.grime() > 0.05F ? 0.0015F : 0.02F;
		boolean any = false;
		boolean upright = key.face().getAxis() != Direction.Axis.Y;
		for (int v = Canvas.SIZE - 1; v >= 0; v--) {
			for (int u = 0; u < Canvas.SIZE; u++) {
				byte spot = canvas.at(u, v);
				if (spot == Canvas.NONE) {
					continue;
				}
				if (spot == Canvas.CLEAN) {
					any |= random.nextFloat() < dulling && canvas.set(u, v, Canvas.NONE);
					continue;
				}
				float loss = spot == Canvas.SNOW ? Math.max(melting, rain ? 0.3F : 0.0F) : rain ? 0.2F : canvas.isDry() ? 0.00004F : 0.0F;
				if (random.nextFloat() < loss) {
					// On a wall it runs down before it is gone.
					if (upright && v + 1 < Canvas.SIZE && canvas.at(u, v + 1) == Canvas.NONE && random.nextInt(3) == 0) {
						canvas.set(u, v + 1, spot);
					}
					any |= canvas.set(u, v, Canvas.NONE);
				}
			}
		}
		Long since = wetSince.get(key);
		if (rain && canvas.isDry()) {
			canvas.setDry(false);
			wetSince.put(key, level.getGameTime());
			any = true;
		} else if (!canvas.isDry() && (since == null || level.getGameTime() - since > DRYING_TICKS)) {
			canvas.setDry(true);
			any = true;
		}
		return any;
	}

	/** Keeps everybody nearby up to date. */
	private void show(ServerLevel level) {
		shown.keySet().removeIf(id -> level.getPlayerByUUID(id) == null);
		boolean look = level.getGameTime() % 20L == 0L;
		for (ServerPlayer player : level.players()) {
			if (!ServerPlayNetworking.canSend(player, CanvasPayload.TYPE)) {
				continue;
			}
			Set<Canvas.Key> seen = shown.computeIfAbsent(player.getUUID(), id -> new HashSet<>());
			for (Canvas.Key key : changed) {
				Canvas canvas = canvases.get(key);
				if (canvas == null) {
					if (seen.remove(key)) {
						ServerPlayNetworking.send(player, new CanvasPayload(key, false, new byte[0]));
					}
				} else if (seen.contains(key)) {
					send(player, key, canvas);
				}
			}
			if (look) {
				for (Iterator<Canvas.Key> i = seen.iterator(); i.hasNext();) {
					if (player.distanceToSqr(Vec3.atCenterOf(i.next().pos())) > FORGOTTEN * FORGOTTEN) {
						i.remove();
					}
				}
			}
			if (look || !changed.isEmpty()) {
				for (Map.Entry<Canvas.Key, Canvas> entry : canvases.entrySet()) {
					if (!seen.contains(entry.getKey()) && player.distanceToSqr(Vec3.atCenterOf(entry.getKey().pos())) < SEEN * SEEN) {
						seen.add(entry.getKey());
						send(player, entry.getKey(), entry.getValue());
					}
				}
			}
		}
		changed.clear();
	}

	private static void send(ServerPlayer player, Canvas.Key key, Canvas canvas) {
		ServerPlayNetworking.send(player, new CanvasPayload(key, canvas.isDry(), canvas.pack()));
	}

	/** Somebody who joins again has forgotten everything. */
	static void forget(ServerPlayer player) {
		for (ServerLevel level : player.server.getAllLevels()) {
			get(level).shown.remove(player.getUUID());
		}
	}
}
