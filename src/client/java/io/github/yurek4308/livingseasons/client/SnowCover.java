package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SnowBrushing;
import io.github.yurek4308.livingseasons.SnowPayload;
import io.github.yurek4308.livingseasons.SnowSeenPayload;
import io.github.yurek4308.livingseasons.Weather;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Snow settles on heads, shoulders and backs of everybody who is out in it, in boats and minecarts and on what lies on
 * the ground: first as powder, then as a thin crust, then with clumps on it. It falls off while running, can be
 * brushed or shaken off in patches, and melts and drips near a fire or in a warm room. What melted leaves the coat wet
 * and darker until it dries, with steam rising from it by a fire, and in a hard frost wet fur turns to rime.
 */
public final class SnowCover {
	private static final double REACH = 64.0;
	private static final double ITEM_REACH = 24.0;
	static final int UNHURT = OverlayTexture.NO_OVERLAY;
	/** Narrower things, such as legs, carry no heaps, in dots. */
	private static final float BROAD = 4.7F;
	/** Broader than anything, so that nothing carries a heap. */
	private static final float NO_HEAPS = 1000.0F;
	/** Farther away only the powder is drawn, which costs almost nothing; in the light mode nearer. */
	private static final double HEAPS_REACH = 28.0;
	private static final double HEAPS_REACH_LIGHT = 14.0;
	private static final SnowHeap HEAP = new SnowHeap();
	private static final Icicles ICICLES = new Icicles();

	/** At most this many bare places on one coat. */
	static final int SPOTS = 8;
	/** How fast snow falls back into a bare place in a snowfall, each tick. */
	private static final float REFILL = 0.0025F;
	/** Wet fur is this much darker at most. */
	private static final float WET_SHADE = 0.45F;
	private static final int WET_TINT = 0x2A2420;
	private static final int FROST_TINT = 0xDCEEFF;
	/** Below this wet fur freezes to rime, above it rime thaws. */
	private static final float FREEZING = -8.0F;
	/** Things that are not alive hold a little snow too, but get no powder of their own, so it starts as crust there. */
	private static final float THINGS_START = 0.4F;

	private static final class Coat {
		float amount;
		/** Change per tick, worked out twice a second. */
		float change;
		boolean melting;
		long seen;
		/** How warm it is around it, as last worked out. */
		float temperature = 10.0F;
		/** From melted snow or rain, 0 to 1; it dries slowly. */
		float wet;
		/** Wet fur frozen in a hard frost, 0 to 1. */
		float frost;
		/** Places brushed or shaken bare, four numbers each: across a face and along it from 0 to 1, how wide, and how bare. */
		final float[] bare = new float[SPOTS * 4];
		int spots;

		/** A new bare place, or the faintest old one made anew. */
		void clear(float u, float v, float wide) {
			int at = spots;
			if (spots == SPOTS) {
				at = 0;
				for (int i = 1; i < SPOTS; i++) {
					if (bare[i * 4 + 3] < bare[at * 4 + 3]) {
						at = i;
					}
				}
			} else {
				spots++;
			}
			bare[at * 4] = u;
			bare[at * 4 + 1] = v;
			bare[at * 4 + 2] = wide;
			bare[at * 4 + 3] = 1.0F;
		}

		void refill(float by) {
			for (int i = spots - 1; i >= 0; i--) {
				bare[i * 4 + 3] -= by;
				if (bare[i * 4 + 3] <= 0.0F) {
					System.arraycopy(bare, (spots - 1) * 4, bare, i * 4, 4);
					spots--;
				}
			}
		}

		boolean isGone() {
			return amount <= 0.0F && change <= 0.0F && wet <= 0.0F && frost <= 0.0F;
		}
	}

	private static final Map<Integer, Coat> COATS = new HashMap<>();
	private static final Map<RenderType, Boolean> GLINTS = new IdentityHashMap<>();
	/** Takes what is drawn into it and draws nothing. */
	private static final VertexConsumer NOWHERE = new Nowhere();
	@Nullable
	private static ItemEntity drawnItem;
	/** Two crouches at most this many ticks apart shake the snow off. */
	private static final long CROUCH_TICKS = 8L;
	private static boolean crouched;
	private static long lastCrouch = Long.MIN_VALUE / 2;

	private SnowCover() {
	}

	static void reset() {
		COATS.clear();
	}

	/**
	 * A brush sweeps snow off whoever it is used on, one patch at a time. A bare hand does too, while crouching, so that
	 * it does not get in the way of trading or riding, but it gets a little cold doing it. What others do the server
	 * passes on, so that everybody sees the same patches come bare.
	 */
	static void init() {
		UseEntityCallback.EVENT.register(SnowCover::brush);
		ClientPlayNetworking.registerGlobalReceiver(SnowSeenPayload.TYPE, (payload, context) -> context.client().execute(() -> seen(context.client(), payload)));
	}

	private static InteractionResult brush(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		if (!level.isClientSide()) {
			return InteractionResult.PASS;
		}
		// A server that knows of brushing keeps the rest of the game out of the click; without one it has to stop here.
		boolean server = ClientPlayNetworking.canSend(SnowPayload.TYPE);
		if (player.getItemInHand(hand).is(Items.BRUSH)) {
			long seed = level.getRandom().nextLong();
			if (!shake(entity, 1, 0.34F, seed, true)) {
				return InteractionResult.PASS;
			}
			tell(entity, SnowBrushing.BRUSH, seed);
			return InteractionResult.SUCCESS;
		}
		ItemStack held = player.getMainHandItem();
		if (hand != InteractionHand.MAIN_HAND || !(held.isEmpty() || held.is(Items.SNOWBALL)) || !player.isShiftKeyDown() || on(entity) < 0.08F) {
			return InteractionResult.PASS;
		}
		// The game asks twice, with the spot that was hit and without it: brush once.
		if (hit != null) {
			long seed = level.getRandom().nextLong();
			if (shake(entity, 1, 0.28F, seed, true)) {
				tell(entity, SnowBrushing.HAND, seed);
				if (!server) {
					player.swing(hand);
				}
			}
		}
		return server ? InteractionResult.SUCCESS : InteractionResult.FAIL;
	}

	private static void tell(Entity entity, byte how, long seed) {
		if (ClientPlayNetworking.canSend(SnowPayload.TYPE)) {
			ClientPlayNetworking.send(new SnowPayload(entity.getId(), how, seed));
		}
	}

	/** Somebody else brushed or shook snow off. */
	private static void seen(Minecraft client, SnowSeenPayload payload) {
		Entity entity = client.level == null ? null : client.level.getEntity(payload.entity());
		if (entity == null) {
			return;
		}
		switch (payload.how()) {
			case SnowBrushing.BRUSH -> shake(entity, 1, 0.34F, payload.seed(), true);
			case SnowBrushing.HAND -> shake(entity, 1, 0.28F, payload.seed(), true);
			default -> shake(entity, 4, 0.36F, payload.seed(), false);
		}
	}

	/** Crouching twice quickly shakes the snow off oneself. */
	private static void shakeOff(long now) {
		Player player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		boolean down = player.isShiftKeyDown();
		if (down && !crouched) {
			if (now - lastCrouch < CROUCH_TICKS) {
				long seed = player.getRandom().nextLong();
				if (shake(player, 4, 0.36F, seed, false)) {
					tell(player, SnowBrushing.SELF, seed);
				}
				lastCrouch = Long.MIN_VALUE / 2;
			} else {
				lastCrouch = now;
			}
		}
		crouched = down;
	}

	/**
	 * Draws something in snow: thin where it only faces the sky a little, and as a heap where it is flat.
	 *
	 * @param sides how much of it also sticks to upright sides, 0 to 1
	 * @param grow how far heaps reach over the edges, in dots. What is worn over the body has to fit below.
	 * @param smallest the narrowest face that carries a heap, in dots
	 */
	static void cover(PoseStack poses, MultiBufferSource buffers, int light, float amount, float sides, float grow, float lift, float smallest, int seed,
			Consumer<VertexConsumer> drawing) {
		// In the inventory everything is drawn as in a mirror, and upside down.
		float upwards = poses.last().pose().determinant3x3() < 0.0F ? -1.0F : 1.0F;
		HEAP.clear();
		drawing.accept(new Settling(buffers.getBuffer(Layer.SNOW), amount, sides, upwards, smallest < NO_HEAPS, seed, false));
		if (!HEAP.isEmpty()) {
			HEAP.build(buffers.getBuffer(Layer.HEAPS), light, amount, grow, lift, smallest, upwards, seed);
		}
	}

	/** Rime on every side of something, and on wool icicles below it. */
	private static void rime(PoseStack poses, MultiBufferSource buffers, int light, float frost, boolean woolly, int seed, Consumer<VertexConsumer> drawing) {
		float upwards = poses.last().pose().determinant3x3() < 0.0F ? -1.0F : 1.0F;
		if (woolly) {
			ICICLES.clear(upwards);
			drawing.accept(ICICLES);
			ICICLES.build(buffers.getBuffer(Layer.HEAPS), light, frost, 1.9F, seed);
		} else {
			drawing.accept(new Settling(buffers.getBuffer(Layer.SNOW), frost, 1.0F, upwards, false, seed + 3, true));
		}
	}

	/** Covers somebody at once, to take pictures. */
	public static void bury(Entity entity, float amount) {
		Coat coat = COATS.computeIfAbsent(entity.getId(), id -> new Coat());
		coat.amount = amount;
		coat.seen = entity.level().getGameTime();
	}

	/** Makes somebody wet or frosted at once, to take pictures. */
	public static void soak(Entity entity, float wet, float frost) {
		Coat coat = COATS.computeIfAbsent(entity.getId(), id -> new Coat());
		coat.wet = wet;
		coat.frost = frost;
		coat.seen = entity.level().getGameTime();
	}

	/** Brushes a few patches off at once, always the same ones, to take pictures. */
	public static void brushForPictures(Entity entity, int patches) {
		for (int i = 0; i < patches; i++) {
			shake(entity, 1, 0.34F, entity.getId() * 131L + i, true);
		}
	}

	static float on(Entity entity) {
		Coat coat = COATS.get(entity.getId());
		return coat == null ? 0.0F : coat.amount;
	}

	/**
	 * Knocks snow off in patches: with a brush, by a blow, or when somebody shakes it off. Lumps of it fall down.
	 *
	 * @param patches how many places come bare
	 * @param wide how large each is, from 0 to 1 of a back
	 * @param seed where they lie, so that everybody who sees it sees the same
	 * @param pleased whether an animal enjoys it, as when it is brushed
	 */
	static boolean shake(Entity entity, int patches, float wide, long seed, boolean pleased) {
		Coat coat = COATS.get(entity.getId());
		if (coat == null || coat.amount < 0.08F) {
			return false;
		}
		RandomSource places = RandomSource.create(seed);
		for (int i = 0; i < patches; i++) {
			coat.clear(places.nextFloat(), places.nextFloat(), wide * (0.75F + 0.5F * places.nextFloat()));
		}
		// What is knocked off is gone; the rest stays where it is.
		coat.amount = Math.max(0.0F, coat.amount - 0.012F * patches * wide / 0.3F);
		Level level = entity.level();
		RandomSource random = level.getRandom();
		BlockParticleOption lumps = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState());
		int count = Math.round((4 + 6 * patches) * Math.min(1.0F, coat.amount * 1.5F + 0.3F));
		for (int i = 0; i < count; i++) {
			level.addParticle(lumps, entity.getRandomX(0.6), entity.getY() + entity.getBbHeight() * (0.75 + 0.3 * random.nextDouble()), entity.getRandomZ(0.6),
					random.nextGaussian() * 0.05, 0.05, random.nextGaussian() * 0.05);
		}
		if (pleased && entity instanceof Animal && random.nextInt(3) == 0) {
			Vec3 head = entity.getEyePosition();
			level.addParticle(ParticleTypes.HEART, head.x + random.nextGaussian() * 0.2, head.y + 0.45, head.z + random.nextGaussian() * 0.2, 0.0, 0.05, 0.0);
		}
		if (SeasonConfig.get().weatherSounds) {
			level.playLocalSound(entity.getX(), entity.getY() + entity.getBbHeight(), entity.getZ(), SoundEvents.SNOW_BREAK, SoundSource.NEUTRAL, 0.35F + 0.1F * patches,
					1.2F + random.nextFloat() * 0.3F, false);
		}
		return true;
	}

	/** Whether snow gathers on something: everybody alive, boats, minecarts, and what lies on the ground. */
	private static boolean holdsSnow(Entity entity) {
		return entity instanceof LivingEntity || entity instanceof Boat || entity instanceof AbstractMinecart || entity instanceof ItemEntity;
	}

	static void tick(ClientLevel level, Vec3 camera) {
		if (!SeasonConfig.get().snowOnBodies) {
			COATS.clear();
			return;
		}
		long now = level.getGameTime();
		shakeOff(now);
		boolean falling = level.isRaining();
		RandomSource random = level.getRandom();
		for (Entity entity : level.entitiesForRendering()) {
			// Things on the ground are many, so only those near by.
			if (!holdsSnow(entity) || entity.distanceToSqr(camera) > (entity instanceof ItemEntity ? ITEM_REACH * ITEM_REACH : REACH * REACH)) {
				continue;
			}
			Coat coat = COATS.get(entity.getId());
			if (coat == null) {
				if (!falling) {
					continue;
				}
				coat = new Coat();
				COATS.put(entity.getId(), coat);
			}
			coat.seen = now;
			if ((now + entity.getId()) % 10L == 0L) {
				feel(level, entity, coat);
			}
			float before = coat.amount;
			coat.amount = Mth.clamp(coat.amount + coat.change, 0.0F, 1.0F);
			if (coat.spots > 0) {
				// Bare places fill up again in a snowfall, and are gone once the snow is.
				coat.refill(coat.amount <= 0.0F ? 1.0F : coat.change > 0.0F ? REFILL : 0.0F);
			}
			if (!(entity instanceof LivingEntity living)) {
				continue;
			}
			wetness(coat, before - coat.amount);
			if (living.hurtTime == living.hurtDuration - 1) {
				// A blow knocks some of it off.
				shake(living, 2, 0.32F, now * 17L + living.getId(), false);
			}
			// Now and then an animal shakes itself, at the same moment for everybody who sees it. A wolf shakes off nearly all of it.
			if (!(living instanceof Player) && coat.amount > 0.55F && (now + living.getId() * 7919L) % 900L == 0L) {
				shake(living, living instanceof Wolf ? 7 : 2, living instanceof Wolf ? 0.42F : 0.3F, now * 31L + living.getId(), false);
				if (living instanceof Wolf wolf) {
					// The way it shakes off water.
					wolf.handleEntityEvent((byte) 8);
				}
			}
			if (coat.melting && coat.amount > 0.05F && random.nextInt(9) == 0) {
				level.addParticle(ParticleTypes.FALLING_WATER, entity.getRandomX(0.5), entity.getRandomY(), entity.getRandomZ(0.5), 0.0, 0.0, 0.0);
			}
			if (coat.wet > 0.15F && coat.temperature > 12.0F && random.nextInt(6) == 0) {
				// Steam from a wet coat by the fire.
				level.addParticle(SeasonBlocks.BREATH_PARTICLE, entity.getRandomX(0.45), entity.getY() + entity.getBbHeight() * (0.8 + 0.2 * random.nextDouble()),
						entity.getRandomZ(0.45), random.nextGaussian() * 0.004, 0.018 + 0.01 * random.nextDouble(), random.nextGaussian() * 0.004);
			}
		}
		if (now % 100L == 0L) {
			COATS.values().removeIf(coat -> now - coat.seen > 200L || coat.isGone());
		}
	}

	/** Melted snow wets the coat, which dries slowly, faster by a fire; in a hard frost the wet freezes to rime, and rime thaws. */
	private static void wetness(Coat coat, float melted) {
		if (coat.melting && melted > 0.0F) {
			coat.wet = Math.min(1.0F, coat.wet + melted * 1.6F);
		} else if (coat.amount <= 0.0F || !coat.melting) {
			float drying = coat.temperature > 12.0F ? 1.0F / 500.0F : coat.temperature > 1.5F ? 1.0F / 2400.0F : 1.0F / 9000.0F;
			coat.wet = Math.max(0.0F, coat.wet - drying);
		}
		if (coat.temperature < FREEZING && coat.wet > 0.02F) {
			float freezing = Math.min(coat.wet, 0.004F);
			coat.wet -= freezing;
			coat.frost = Math.min(1.0F, coat.frost + freezing * 1.2F);
		} else if (coat.temperature > 0.5F && coat.frost > 0.0F) {
			float thawing = Math.min(coat.frost, 0.002F);
			coat.frost -= thawing;
			coat.wet = Math.min(1.0F, coat.wet + thawing * 0.8F);
		}
	}

	private static void feel(ClientLevel level, Entity entity, Coat coat) {
		BlockPos head = BlockPos.containing(entity.getX(), entity.getEyeY() + 0.2, entity.getZ());
		coat.melting = false;
		coat.temperature = Climate.temperature(level, head);
		if (entity.isInWater() || entity.isOnFire()) {
			coat.change = -0.1F;
			coat.wet = entity.isInWater() ? 1.0F : coat.wet;
			return;
		}
		Biome.Precipitation falling = level.getBiome(head).value().getPrecipitationAt(head);
		boolean open = level.canSeeSky(head);
		if (level.isRaining() && open && falling == Biome.Precipitation.RAIN) {
			// Rain washes snow off and soaks the coat.
			coat.wet = Math.min(1.0F, coat.wet + 0.04F);
			coat.change = coat.amount > 0.0F ? -0.02F : 0.0F;
			return;
		}
		if (level.isRaining() && open && falling == Biome.Precipitation.SNOW) {
			float strength = SeasonClock.weather() == Weather.BLIZZARD ? 1.0F : 0.25F + 0.4F * SeasonClock.severity();
			// Whoever runs shakes most of it off.
			float shaken = entity.isSprinting() ? 0.0012F : 0.0F;
			coat.change = strength / 700.0F - shaken;
			return;
		}
		if (coat.amount <= 0.0F) {
			coat.change = 0.0F;
			return;
		}
		coat.melting = coat.temperature > 1.5F;
		// About ten seconds by the stove, a good while in a cool hall.
		coat.change = coat.melting ? -Mth.clamp(coat.temperature / 2600.0F, 0.0015F, 0.012F) : -0.0002F - (entity.isSprinting() ? 0.001F : 0.0F);
	}

	/** Whether heaps are worth drawing on something this far away. */
	private static boolean near(Entity entity) {
		double reach = LightMode.step() == LightMode.LIGHT ? HEAPS_REACH_LIGHT : HEAPS_REACH;
		return entity.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < reach * reach;
	}

	/** Snow in a boat or a minecart, drawn on the boat or the cart itself, and on what it carries. */
	public static void vehicle(Entity entity, PoseStack poses, MultiBufferSource buffers, int light, Consumer<VertexConsumer> drawing) {
		Coat coat = COATS.get(entity.getId());
		if (coat == null || coat.amount <= 0.005F || entity.isInvisible()) {
			return;
		}
		thing(coat, entity, 0.15F, 1.0F, poses, buffers, light, drawing);
	}

	/**
	 * Snow on something that lies on the ground, while the game draws it.
	 *
	 * @param size how much smaller than a block the game draws it there, so that the snow on it is measured in its own dots
	 */
	public static void item(PoseStack poses, MultiBufferSource buffers, int light, float size, Consumer<VertexConsumer> drawing) {
		ItemEntity item = drawnItem;
		if (item == null) {
			return;
		}
		Coat coat = COATS.get(item.getId());
		if (coat == null || coat.amount <= 0.005F || item.isInvisible()) {
			return;
		}
		// Nothing on the sides: a flat thing is drawn as a picture with clear places around it, where no snow can stick.
		thing(coat, item, 0.0F, size, poses, buffers, light, drawing);
	}

	/** Which thing on the ground is being drawn now, so that the snow on it can be drawn too. */
	public static void itemStarts(ItemEntity item) {
		drawnItem = item;
	}

	public static void itemEnds() {
		drawnItem = null;
	}

	/**
	 * Something that is not alive: a powder at first, then a crust, with ridges of snow along all its edges and rims that face up,
	 * the way snow follows the outline of what it falls on. Upright sides catch a little near their upper edges.
	 */
	private static void thing(Coat coat, Entity entity, float sides, float size, PoseStack poses, MultiBufferSource buffers, int light,
			Consumer<VertexConsumer> drawing) {
		HEAP.bare(coat.bare, coat.spots);
		HEAP.ridges(true);
		// What a cart carries is drawn smaller than a block, and so is everything on the ground.
		float drawn = (float) Math.cbrt(Math.abs(poses.last().pose().determinant3x3()));
		HEAP.unit(Mth.clamp(drawn * size, 0.1F, 2.0F));
		float amount = THINGS_START + coat.amount * (1.0F - THINGS_START);
		cover(poses, buffers, light, amount, sides, 0.0F, 0.0F, near(entity) ? 3.0F : NO_HEAPS, entity.getId(), drawing);
		HEAP.unit(1.0F);
		HEAP.ridges(false);
		HEAP.bare(null, 0);
	}

	/**
	 * Buffers that all lead to the snow, for drawing something once more in it, without its shine: that is drawn a second time on top of it
	 * and would make the snow twice as thick.
	 */
	public static MultiBufferSource only(VertexConsumer snow) {
		return type -> GLINTS.computeIfAbsent(type, kind -> kind.toString().contains("glint")) ? NOWHERE : snow;
	}

	/**
	 * How far something lying on the ground has sunk into the snow, in blocks, so that a snowfall slowly buries it.
	 * Only where it lies in snow; on bare ground it stays where it is.
	 */
	public static float buried(ItemEntity item) {
		Coat coat = COATS.get(item.getId());
		if (coat == null || coat.amount <= 0.0F || !item.onGround()) {
			return 0.0F;
		}
		BlockState under = item.level().getBlockState(item.blockPosition());
		BlockState below = item.level().getBlockState(item.blockPosition().below());
		boolean inSnow = under.getBlock() instanceof SnowLayerBlock || below.is(Blocks.SNOW_BLOCK) || below.is(Blocks.POWDER_SNOW);
		return inSnow ? 0.26F * coat.amount : 0.0F;
	}

	/** Draws the body once more: darker where it is wet, with rime in a hard frost, and in snow wherever it faces the sky. */
	static final class Layer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
		private static final RenderType SNOW = Overlays.type(LivingSeasons.id("textures/entity/snow_cover.png"));
		private static final RenderType HEAPS = RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/block/snow.png"));

		Layer(RenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poses, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
				float partialTick, float age, float headYaw, float headPitch) {
			Coat coat = COATS.get(entity.getId());
			if (coat == null || entity.isInvisible() || entity instanceof ArmorStand stand && stand.isMarker()) {
				return;
			}
			M model = getParentModel();
			boolean woolly = entity instanceof Sheep sheep && !sheep.isSheared();
			if (coat.wet > 0.02F) {
				// The coat itself once more, dark and half seen through: wet fur.
				int shade = Math.round(Mth.clamp(coat.wet, 0.0F, 1.0F) * WET_SHADE * 255.0F);
				model.renderToBuffer(poses, buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(entity))), light, UNHURT, shade << 24 | WET_TINT);
			}
			if (coat.frost > 0.02F) {
				rime(poses, buffers, light, coat.frost, woolly, entity.getId(), out -> model.renderToBuffer(poses, out, light, UNHURT, -1));
			}
			float amount = coat.amount;
			if (amount <= 0.005F) {
				return;
			}
			HEAP.bare(coat.bare, coat.spots);
			boolean close = near(entity);
			if (model instanceof HumanoidModel<?> body) {
				person(poses, buffers, light, entity, body, amount, close);
			} else {
				// The fleece is drawn on its own, a good bit above the skin.
				boolean bare = entity instanceof Slime || ClothesLayer.wearsWinterHat(entity);
				List<ModelPart> see = model instanceof VillagerModel<?> villager ? brims(villager.root()) : List.of();
				see.forEach(part -> part.visible = false);
				cover(poses, buffers, light, amount, 0.9F, woolly ? 1.9F : 0.3F, woolly ? 1.75F : 0.0F, bare || !close ? NO_HEAPS : BROAD, entity.getId(),
						out -> model.renderToBuffer(poses, out, light, UNHURT, -1));
				see.forEach(part -> part.visible = true);
			}
			HEAP.bare(null, 0);
		}

		/** The hat of a villager and its wide brim are there even when nobody can see them. */
		private static List<ModelPart> brims(ModelPart root) {
			ModelPart head = root.hasChild("head") ? root.getChild("head") : root;
			return head.hasChild("hat") && head.getChild("hat").visible ? List.of(head.getChild("hat")) : List.of();
		}

		/** The upper layer of a skin is mostly air, so snow lies on the body and is thick enough to bury that layer. */
		private void person(PoseStack poses, MultiBufferSource buffers, int light, T entity, HumanoidModel<?> body, float amount, boolean close) {
			List<ModelPart> outer = body instanceof PlayerModel<?> player
					? List.of(body.hat, player.jacket, player.leftSleeve, player.rightSleeve, player.leftPants, player.rightPants) : List.of(body.hat);
			boolean[] shown = new boolean[outer.size()];
			for (int i = 0; i < shown.length; i++) {
				shown[i] = outer.get(i).visible;
				outer.get(i).visible = false;
			}
			int seed = entity.getId();
			if (entity.isBaby()) {
				cover(poses, buffers, light, amount, 0.5F, 0.6F, 0.0F, close ? BROAD : NO_HEAPS, seed, out -> body.renderToBuffer(poses, out, light, UNHURT, -1));
			} else {
				boolean hat = ClothesLayer.wearsHat(entity);
				cover(poses, buffers, light, amount, 0.3F, entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 0.6F : 1.2F, 0.0F, hat || !close ? NO_HEAPS : BROAD,
						seed, out -> body.head.render(poses, out, light, UNHURT));
				cover(poses, buffers, light, amount, 0.7F, entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 0.45F : 1.2F, 0.0F, close ? 1.5F : NO_HEAPS, seed + 5,
						out -> {
							body.rightArm.render(poses, out, light, UNHURT);
							body.leftArm.render(poses, out, light, UNHURT);
						});
				cover(poses, buffers, light, amount, 0.55F, 0.0F, 0.0F, NO_HEAPS, seed, out -> {
					body.body.render(poses, out, light, UNHURT);
					body.rightLeg.render(poses, out, light, UNHURT);
					body.leftLeg.render(poses, out, light, UNHURT);
				});
			}
			for (int i = 0; i < shown.length; i++) {
				outer.get(i).visible = shown[i];
			}
		}
	}

	private static final class Settling implements VertexConsumer {
		private static final float DOTS = 16.0F;
		/** The picture is this wide and four times as high: three sprinklings of powder, and the flakes for upright sides. */
		private static final float WIDE = 64.0F;
		private static final float HIGH = WIDE * 4.0F;
		private static final int SPRINKLINGS = 3;
		private static final int FLAKES = 3;
		/** Flat things are white all over at this much snow; after it, heaps grow on them. */
		private static final float POWDERED = 0.42F;
		/** On anything steeper snow only sticks in clumps. */
		private static final float STEEP = 0.72F;

		private final VertexConsumer target;
		private final float amount;
		private final float sides;
		private final float upwards;
		private final boolean heaps;
		/** Each coat lies in its own pattern, and some catch the powder a little sooner than others. */
		private final int seed;
		private final float pace;
		/** Rime instead of snow: pale blue flakes on every side, as much as there is. */
		private final boolean rime;
		private final float[] quad = new float[12];
		private int corner;
		private int face;

		Settling(VertexConsumer target, float amount, float sides, float upwards, boolean heaps, int seed, boolean rime) {
			this.target = target;
			this.amount = amount;
			this.sides = sides;
			this.upwards = upwards;
			this.heaps = heaps;
			this.seed = seed;
			this.rime = rime;
			pace = 0.8F + 0.4F * ((seed * 2654435761L >>> 8 & 255) / 255.0F);
		}

		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			if (heaps && ny * upwards > 0.78F) {
				HEAP.corner(corner, x, y, z, nx, ny, nz);
			}
			quad[corner * 3] = x;
			quad[corner * 3 + 1] = y;
			quad[corner * 3 + 2] = z;
			corner = corner + 1 & 3;
			if (corner == 0) {
				side(overlay, light, nx, ny, nz);
				face++;
			}
		}

		private void side(int overlay, int light, float nx, float ny, float nz) {
			if (rime) {
				layer(FLAKES, Math.min(1.0F, amount) * 0.85F, 0.6F, overlay, light, nx, ny, nz);
				return;
			}
			float slope = ny * upwards;
			if (slope < STEEP) {
				// What leans back a little catches more than what is upright.
				float sticking = slope > -0.5F ? Mth.clamp((amount - 0.12F) * 1.3F, 0.0F, 1.0F) * Mth.lerp(Mth.clamp(slope * 2.0F, 0.0F, 1.0F), sides, 1.0F) : 0.0F;
				if (sticking > 0.0F) {
					layer(FLAKES, sticking, Mth.clamp(slope, 0.1F, 0.7F), overlay, light, nx, ny, nz);
				}
				return;
			}
			float powder = Mth.clamp(amount * pace / POWDERED, 0.0F, 1.0F) * SPRINKLINGS;
			int laid = Math.min((int) powder, SPRINKLINGS);
			if (laid > 0) {
				layer(laid - 1, 1.0F, 1.0F, overlay, light, nx, ny, nz);
			}
			if (laid < SPRINKLINGS && powder > laid) {
				layer(laid, powder - laid, 1.0F, overlay, light, nx, ny, nz);
			}
		}

		/** One part of the picture laid on the face, a dot of snow as large as a dot of the skin. */
		private void layer(int part, float strength, float lowest, int overlay, int light, float nx, float ny, float nz) {
			float wide = distance(0, 1) * DOTS;
			float high = Math.min(distance(1, 2) * DOTS, WIDE);
			float fromU = (face * 23 + seed * 13 & 63) / WIDE;
			float fromV = (part * WIDE + Math.floorMod(face * 37 + seed * 29, 64) / WIDE * (WIDE - high)) / HIGH;
			float top = -Float.MAX_VALUE;
			float bottom = Float.MAX_VALUE;
			for (int i = 0; i < 4; i++) {
				top = Math.max(top, quad[i * 3 + 1] * upwards);
				bottom = Math.min(bottom, quad[i * 3 + 1] * upwards);
			}
			for (int i = 0; i < 4; i++) {
				// More of it sticks near the upper edge.
				float height = top - bottom < 0.01F ? 1.0F : (quad[i * 3 + 1] * upwards - bottom) / (top - bottom);
				float alpha = strength * Mth.lerp(height, lowest, 1.0F);
				float u = fromU + (i == 1 || i == 2 ? wide / WIDE : 0.0F);
				float v = fromV + (i >= 2 ? high / HIGH : 0.0F);
				target.addVertex(quad[i * 3], quad[i * 3 + 1], quad[i * 3 + 2], Math.round(alpha * 255.0F) << 24 | (rime ? FROST_TINT : 0xFFFFFF), u, v, overlay, light, nx, ny,
						nz);
			}
		}

		private float distance(int from, int to) {
			float dx = quad[from * 3] - quad[to * 3];
			float dy = quad[from * 3 + 1] - quad[to * 3 + 1];
			float dz = quad[from * 3 + 2] - quad[to * 3 + 2];
			return Mth.sqrt(dx * dx + dy * dy + dz * dz);
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			target.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			target.setColor(red, green, blue, 0);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			target.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			target.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			target.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			target.setNormal(x, y, z);
			return this;
		}
	}

	private static final class Nowhere implements VertexConsumer {
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			return this;
		}
	}
}
