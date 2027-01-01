package ua.shadowself;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public class ModEntities {
    public static final EntityType<ShadowEntity> SHADOW = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("shadow"),
            EntityType.Builder.<ShadowEntity>create(ShadowEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(12).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("shadow"));

    public static final EntityType<ShadowBolt> BOLT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("bolt"),
            EntityType.Builder.<ShadowBolt>create(ShadowBolt::new, SpawnGroup.MISC)
                    .dimensions(0.35f, 0.35f).maxTrackingRange(6).trackingTickInterval(10)
                    .disableSaving().build("bolt"));

    public static final EntityType<RebelShadow> REBEL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rebel"),
            EntityType.Builder.<RebelShadow>create(RebelShadow::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(8).makeFireImmune().disableSaving().build("rebel"));

    public static final EntityType<RiftShade> SHADE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rift_shade"),
            EntityType.Builder.<RiftShade>create(RiftShade::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(8).makeFireImmune().disableSaving().build("rift_shade"));

    public static final EntityType<RiftLord> LORD = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rift_lord"),
            EntityType.Builder.<RiftLord>create(RiftLord::new, SpawnGroup.MONSTER)
                    .dimensions(0.7f, 1.95f).maxTrackingRange(10).makeFireImmune().disableSaving().build("rift_lord"));

    public static final EntityType<RiftEntity> RIFT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rift"),
            EntityType.Builder.<RiftEntity>create(RiftEntity::new, SpawnGroup.MISC)
                    .dimensions(1.6f, 3.4f).maxTrackingRange(10).makeFireImmune().disableSaving().build("rift"));

    public static final EntityType<ShadowSteed> STEED = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("steed"),
            EntityType.Builder.<ShadowSteed>create(ShadowSteed::new, SpawnGroup.MISC)
                    .dimensions(0.95f, 1.6f).maxTrackingRange(10).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("steed"));

    public static final EntityType<AbyssWhale> WHALE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("whale"),
            EntityType.Builder.<AbyssWhale>create(AbyssWhale::new, SpawnGroup.MISC)
                    .dimensions(4.2f, 3.2f).maxTrackingRange(14).trackingTickInterval(20)
                    .makeFireImmune().disableSaving().build("whale"));

    public static final EntityType<AbyssEcho> ECHO = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("echo"),
            EntityType.Builder.<AbyssEcho>create(AbyssEcho::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(10).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("echo"));

    public static final EntityType<FirstLight> FIRST = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("first"),
            EntityType.Builder.<FirstLight>create(FirstLight::new, SpawnGroup.MONSTER)
                    .dimensions(0.7f, 1.95f).maxTrackingRange(10).trackingTickInterval(1)
                    .makeFireImmune().disableSaving().build("first"));

    public static final EntityType<AbyssDeer> DEER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("ink_deer"),
            EntityType.Builder.<AbyssDeer>create(AbyssDeer::new, SpawnGroup.MISC)
                    .dimensions(0.8f, 1.5f).maxTrackingRange(8).makeFireImmune().disableSaving().build("ink_deer"));

    public static final EntityType<AbyssFox> FOX = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("dusk_fox"),
            EntityType.Builder.<AbyssFox>create(AbyssFox::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.7f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("dusk_fox"));

    public static final EntityType<AbyssCrane> CRANE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rhyme_crane"),
            EntityType.Builder.<AbyssCrane>create(AbyssCrane::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.6f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("rhyme_crane"));

    public static final EntityType<AbyssJelly> JELLY = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("sky_jelly"),
            EntityType.Builder.<AbyssJelly>create(AbyssJelly::new, SpawnGroup.MISC)
                    .dimensions(1.1f, 1.7f).maxTrackingRange(8).trackingTickInterval(20).makeFireImmune().disableSaving().build("sky_jelly"));

    public static final EntityType<AbyssTurtle> TURTLE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("old_turtle"),
            EntityType.Builder.<AbyssTurtle>create(AbyssTurtle::new, SpawnGroup.MISC)
                    .dimensions(1, 1).maxTrackingRange(14).trackingTickInterval(20).makeFireImmune().disableSaving().build("old_turtle"));

    public static final EntityType<PitGift> GIFT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("pit_gift"),
            EntityType.Builder.<PitGift>create(PitGift::new, SpawnGroup.MISC)
                    .dimensions(0.8f, 0.8f).maxTrackingRange(5).trackingTickInterval(20).makeFireImmune().disableSaving().build("pit_gift"));

    public static final EntityType<LooseShade> LOOSE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("loose_shade"),
            EntityType.Builder.<LooseShade>create(LooseShade::new, SpawnGroup.MISC)
                    .dimensions(0.9f, 1.4f).maxTrackingRange(8).trackingTickInterval(2).makeFireImmune().disableSaving().build("loose_shade"));

    public static final EntityType<ShadeCat> SHADE_CAT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("shade_cat"),
            EntityType.Builder.<ShadeCat>create(ShadeCat::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.7f).eyeHeight(0.35f).maxTrackingRange(8).makeFireImmune().build("shade_cat"));

    public static final EntityType<FairStall> STALL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fair_stall"),
            EntityType.Builder.<FairStall>create(FairStall::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f).maxTrackingRange(6).trackingTickInterval(20).makeFireImmune().disableSaving().build("fair_stall"));

    public static final EntityType<FairGood> GOOD = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fair_good"),
            EntityType.Builder.<FairGood>create(FairGood::new, SpawnGroup.MISC)
                    .dimensions(0.7f, 0.8f).maxTrackingRange(5).trackingTickInterval(20).makeFireImmune().disableSaving().build("fair_good"));

    public static final EntityType<AbyssHound> HOUND = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("abyss_hound"),
            EntityType.Builder.<AbyssHound>create(AbyssHound::new, SpawnGroup.MONSTER)
                    .dimensions(0.75f, 0.9f).eyeHeight(0.75f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("abyss_hound"));

    public static final EntityType<AbyssEel> EEL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("abyss_eel"),
            EntityType.Builder.<AbyssEel>create(AbyssEel::new, SpawnGroup.MONSTER)
                    .dimensions(1.1f, 0.9f).eyeHeight(0.4f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("abyss_eel"));

    public static final EntityType<EelLink> EEL_LINK = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("eel_link"),
            EntityType.Builder.<EelLink>create(EelLink::new, SpawnGroup.MISC)
                    .dimensions(1.1f, 0.95f).maxTrackingRange(5).trackingTickInterval(1).makeFireImmune().disableSaving().build("eel_link"));

    public static final EntityType<FairPiece> PIECE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fair_piece"),
            EntityType.Builder.<FairPiece>create(FairPiece::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f).maxTrackingRange(12).trackingTickInterval(20).makeFireImmune().disableSaving().build("fair_piece"));

    public static final EntityType<FairSeat> SEAT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fair_seat"),
            EntityType.Builder.<FairSeat>create(FairSeat::new, SpawnGroup.MISC)
                    .dimensions(1.1f, 1.5f).maxTrackingRange(8).trackingTickInterval(20).makeFireImmune().disableSaving().build("fair_seat"));

    public static final EntityType<HomeShade> HOME_SHADE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("home_shade"),
            EntityType.Builder.<HomeShade>create(HomeShade::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(8).makeFireImmune().disableSaving().build("home_shade"));

    public static final EntityType<Swing> SWING = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("swing"),
            EntityType.Builder.<Swing>create(Swing::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.6f).maxTrackingRange(8).trackingTickInterval(4).makeFireImmune().disableSaving().build("swing"));

    public static final EntityType<Perch> PERCH = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("perch"),
            EntityType.Builder.<Perch>create(Perch::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.1f).maxTrackingRange(6).trackingTickInterval(20).makeFireImmune().disableSaving().build("perch"));

    public static final EntityType<Bonfire> BONFIRE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("bonfire"),
            EntityType.Builder.<Bonfire>create(Bonfire::new, SpawnGroup.MISC)
                    .dimensions(3.2f, 2.6f).maxTrackingRange(12).trackingTickInterval(10).makeFireImmune().disableSaving().build("bonfire"));

    public static final EntityType<FairSpot> SPOT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fair_spot"),
            EntityType.Builder.<FairSpot>create(FairSpot::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.6f).maxTrackingRange(5).trackingTickInterval(20).makeFireImmune().disableSaving().build("fair_spot"));

    public static final EntityType<ShadeHound> PAL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("shade_hound"),
            EntityType.Builder.<ShadeHound>create(ShadeHound::new, SpawnGroup.MISC)
                    .dimensions(0.75f, 0.9f).eyeHeight(0.75f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("shade_hound"));

    public static final EntityType<FallenBody> BODY = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fallen_body"),
            EntityType.Builder.<FallenBody>create(FallenBody::new, SpawnGroup.MISC)
                    .dimensions(0.8f, 0.5f).eyeHeight(0.3f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("fallen_body"));

    public static final EntityType<OddShadow> ODD = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("odd_shadow"),
            EntityType.Builder.<OddShadow>create(OddShadow::new, SpawnGroup.MISC)
                    .dimensions(1.2f, 0.4f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("odd_shadow"));
    public static final EntityType<Guest> GUEST = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("guest"),
            EntityType.Builder.create((EntityType.EntityFactory<Guest>) Guest::new, SpawnGroup.MISC).dimensions(0.6f, 1.8f).eyeHeight(1.62f).maxTrackingRange(8).disableSaving().build("guest"));

    public static final EntityType<DreamOre> ORE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("dream_ore"),
            EntityType.Builder.<DreamOre>create(DreamOre::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.75f).eyeHeight(0.5f).maxTrackingRange(6).makeFireImmune().disableSaving().build("dream_ore"));

    public static final EntityType<InkBobber> BOBBER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("ink_bobber"),
            EntityType.Builder.<InkBobber>create(InkBobber::new, SpawnGroup.MISC)
                    .dimensions(0.4f, 0.2f).maxTrackingRange(4).trackingTickInterval(5).makeFireImmune().disableSaving().build("ink_bobber"));

    public static final EntityType<ChessTable> CHESS = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("shadow_chess"),
            EntityType.Builder.<ChessTable>create(ChessTable::new, SpawnGroup.MISC)
                    .dimensions(1.9f, 0.9f).maxTrackingRange(5).trackingTickInterval(20).makeFireImmune().build("shadow_chess"));

    public static final EntityType<Hollow> HOLLOW = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("hollow"),
            EntityType.Builder.<Hollow>create(Hollow::new, SpawnGroup.MONSTER)
                    .dimensions(0.65f, 1.9f).maxTrackingRange(8).makeFireImmune().disableSaving().build("hollow"));

    public static final EntityType<ShadowNail> NAIL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("shadow_nail"),
            EntityType.Builder.<ShadowNail>create(ShadowNail::new, SpawnGroup.MISC)
                    .dimensions(0.3f, 0.3f).maxTrackingRange(6).trackingTickInterval(1).makeFireImmune().disableSaving().build("shadow_nail"));

    public static final EntityType<Wonder> WONDER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("wonder"),
            EntityType.Builder.<Wonder>create(Wonder::new, SpawnGroup.MISC)
                    .dimensions(0.9f, 0.9f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune().disableSaving().build("wonder"));

    public static final EntityType<Sightless> SIGHTLESS = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("sightless"),
            EntityType.Builder.<Sightless>create(Sightless::new, SpawnGroup.MONSTER)
                    .dimensions(1.45f, 2.9f).eyeHeight(2.1f).maxTrackingRange(8).trackingTickInterval(2).makeFireImmune().disableSaving().build("sightless"));

    public static final EntityType<Boulder> BOULDER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("boulder"),
            EntityType.Builder.<Boulder>create(Boulder::new, SpawnGroup.MISC)
                    .dimensions(0.9f, 0.9f).maxTrackingRange(6).trackingTickInterval(2).makeFireImmune().disableSaving().build("boulder"));

    public static final EntityType<Stalker> STALKER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("stalker"),
            EntityType.Builder.<Stalker>create(Stalker::new, SpawnGroup.MONSTER)
                    .dimensions(0.8f, 1).eyeHeight(0.6f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune().disableSaving().build("stalker"));

    public static final EntityType<FalseLight> FALSE_LIGHT = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("false_light"),
            EntityType.Builder.<FalseLight>create(FalseLight::new, SpawnGroup.MONSTER)
                    .dimensions(1.5f, 1.05f).maxTrackingRange(8).trackingTickInterval(2).makeFireImmune().disableSaving().build("false_light"));

    public static final EntityType<Changeling> CHANGELING = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("changeling"),
            EntityType.Builder.<Changeling>create(Changeling::new, SpawnGroup.MONSTER)
                    .dimensions(0.95f, 1.35f).maxTrackingRange(8).disableSaving().build("changeling"));

    public static final EntityType<Swarm> SWARM = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("swarm"),
            EntityType.Builder.<Swarm>create(Swarm::new, SpawnGroup.MONSTER)
                    .dimensions(1.5f, 1.6f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("swarm"));

    public static final EntityType<HutSnail> SNAIL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("hut_snail"),
            EntityType.Builder.<HutSnail>create(HutSnail::new, SpawnGroup.CREATURE)
                    .dimensions(0.95f, 1.3f).maxTrackingRange(8).disableSaving().build("hut_snail"));

    public static final EntityType<Avenger> AVENGER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("avenger"),
            EntityType.Builder.<Avenger>create(Avenger::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.85f).maxTrackingRange(8).makeFireImmune().disableSaving().build("avenger"));

    public static final EntityType<Tracker> TRACKER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("tracker"),
            EntityType.Builder.<Tracker>create(Tracker::new, SpawnGroup.MONSTER)
                    .dimensions(1.05f, 1.15f).eyeHeight(0.8f).maxTrackingRange(8).trackingTickInterval(1).disableSaving().build("tracker"));

    public static final EntityType<Brood> BROOD = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("brood"),
            EntityType.Builder.<Brood>create(Brood::new, SpawnGroup.CREATURE)
                    .dimensions(1, 2.1f).eyeHeight(1.9f).maxTrackingRange(8).trackingTickInterval(1).disableSaving().build("brood"));

    public static final EntityType<Chick> CHICK = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("chick"),
            EntityType.Builder.<Chick>create(Chick::new, SpawnGroup.CREATURE)
                    .dimensions(0.4f, 0.55f).maxTrackingRange(8).trackingTickInterval(2).disableSaving().build("chick"));

    public static final EntityType<Veiled> VEILED = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("veiled"),
            EntityType.Builder.<Veiled>create(Veiled::new, SpawnGroup.MONSTER)
                    .dimensions(0.8f, 2.7f).eyeHeight(2.4f).maxTrackingRange(8).trackingTickInterval(1).makeFireImmune().disableSaving().build("veiled"));

    public static final EntityType<Hush> HUSH = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("hush"),
            EntityType.Builder.<Hush>create(Hush::new, SpawnGroup.MONSTER)
                    .dimensions(0.85f, 2.3f).eyeHeight(1.9f).maxTrackingRange(8).trackingTickInterval(1).disableSaving().build("hush"));

    public static final EntityType<Rime> RIME = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rime"),
            EntityType.Builder.<Rime>create(Rime::new, SpawnGroup.MONSTER)
                    .dimensions(1.5f, 1.2f).eyeHeight(0.7f).maxTrackingRange(8).trackingTickInterval(1).disableSaving().build("rime"));

    /** Єдиний, хто лишається у світі між заходами: він іде до хати днями. */
    public static final EntityType<Straw> STRAW = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("straw"),
            EntityType.Builder.<Straw>create(Straw::new, SpawnGroup.MONSTER)
                    .dimensions(0.75f, 2.15f).eyeHeight(1.75f).maxTrackingRange(8).trackingTickInterval(1).build("straw"));

    public static final EntityType<Reckoner> RECKONER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("reckoner"),
            EntityType.Builder.<Reckoner>create(Reckoner::new, SpawnGroup.MONSTER)
                    .dimensions(0.75f, 2.35f).eyeHeight(2.05f).maxTrackingRange(8).trackingTickInterval(2).disableSaving().build("reckoner"));
    public static final EntityType<Limner> LIMNER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("limner"),
            EntityType.Builder.<Limner>create(Limner::new, SpawnGroup.MONSTER)
                    .dimensions(0.65f, 2).eyeHeight(1.75f).maxTrackingRange(8).trackingTickInterval(2).disableSaving().build("limner"));
    /** Намальовані двері лишаються у світі, поки їх не змиють. */
    public static final EntityType<PaintedDoor> PAINTED_DOOR = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("painted_door"),
            EntityType.Builder.<PaintedDoor>create(PaintedDoor::new, SpawnGroup.MISC)
                    .dimensions(0.95f, 2).maxTrackingRange(8).trackingTickInterval(10).makeFireImmune().build("painted_door"));

    public static final EntityType<Nameless> NAMELESS = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("nameless"),
            EntityType.Builder.<Nameless>create(Nameless::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.8f).eyeHeight(1.62f).maxTrackingRange(8).trackingTickInterval(2).disableSaving().build("nameless"));
    public static final EntityType<Stilter> STILTER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("stilter"),
            EntityType.Builder.<Stilter>create(Stilter::new, SpawnGroup.MONSTER)
                    .dimensions(0.9f, 2.1f).eyeHeight(1.75f).maxTrackingRange(10).trackingTickInterval(1).disableSaving().build("stilter"));
    public static final EntityType<StiltLeg> STILT_LEG = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("stilt_leg"),
            EntityType.Builder.<StiltLeg>create(StiltLeg::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 2.6f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune().disableSaving().build("stilt_leg"));
    public static final EntityType<StiltRide> STILT_RIDE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("stilt_ride"),
            EntityType.Builder.<StiltRide>create(StiltRide::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 2.6f).maxTrackingRange(10).trackingTickInterval(1).disableSaving().build("stilt_ride"));
    public static final EntityType<Balloon> BALLOON = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("sky_balloon"),
            EntityType.Builder.<Balloon>create(Balloon::new, SpawnGroup.MISC)
                    .dimensions(1.7f, 1.3f).maxTrackingRange(14).trackingTickInterval(1).makeFireImmune().disableSaving().build("sky_balloon"));

    public static final EntityType<Diver> DIVER = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("diver"),
            EntityType.Builder.<Diver>create(Diver::new, SpawnGroup.MONSTER)
                    .dimensions(1.05f, 2.5f).eyeHeight(2.1f).maxTrackingRange(10).trackingTickInterval(2).disableSaving().build("diver"));
    public static final EntityType<HoseLink> HOSE_LINK = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("hose_link"),
            EntityType.Builder.<HoseLink>create(HoseLink::new, SpawnGroup.MISC)
                    .dimensions(0.9f, 0.6f).maxTrackingRange(10).trackingTickInterval(2).makeFireImmune().disableSaving().build("hose_link"));
    public static final EntityType<IsleFish> ISLE_FISH = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("isle_fish"),
            EntityType.Builder.<IsleFish>create(IsleFish::new, SpawnGroup.MISC)
                    .dimensions(4.6f, 3.4f).maxTrackingRange(12).trackingTickInterval(10).makeFireImmune().disableSaving().build("isle_fish"));
    public static final EntityType<Twain> TWAIN = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("twain"),
            EntityType.Builder.<Twain>create(Twain::new, SpawnGroup.MONSTER)
                    .dimensions(1.9f, 3.9f).eyeHeight(3.4f).maxTrackingRange(10).trackingTickInterval(2).disableSaving().build("twain"));
    public static final EntityType<Smithy> SMITHY = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("smithy"),
            EntityType.Builder.<Smithy>create(Smithy::new, SpawnGroup.MONSTER)
                    .dimensions(1.8f, 2.5f).eyeHeight(1.9f).maxTrackingRange(10).trackingTickInterval(2).makeFireImmune().disableSaving().build("smithy"));

    public static final EntityType<Squall> SQUALL = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("squall"),
            EntityType.Builder.<Squall>create(Squall::new, SpawnGroup.MONSTER)
                    .dimensions(5.4f, 3.4f).eyeHeight(0.8f).maxTrackingRange(12).trackingTickInterval(1).makeFireImmune().disableSaving().build("squall"));
    public static final EntityType<Curator> CURATOR = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("curator"),
            EntityType.Builder.<Curator>create(Curator::new, SpawnGroup.MONSTER)
                    .dimensions(1.1f, 3.1f).eyeHeight(2.7f).maxTrackingRange(10).trackingTickInterval(2).disableSaving().build("curator"));
    public static final EntityType<Tug> TUG = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("tug"),
            EntityType.Builder.<Tug>create(Tug::new, SpawnGroup.MISC)
                    .dimensions(1.5f, 1.3f).maxTrackingRange(10).trackingTickInterval(10).makeFireImmune().disableSaving().build("tug"));
    public static final EntityType<Rope> ROPE = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("rope"),
            EntityType.Builder.<Rope>create(Rope::new, SpawnGroup.MISC)
                    .dimensions(0.7f, 0.7f).maxTrackingRange(12).trackingTickInterval(40).makeFireImmune().build("rope"));
    public static final EntityType<Rope.Sling> SLING = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("sling"),
            EntityType.Builder.<Rope.Sling>create(Rope.Sling::new, SpawnGroup.MISC)
                    .dimensions(0.4f, 0.4f).maxTrackingRange(12).trackingTickInterval(1).makeFireImmune().disableSaving().build("sling"));

    public static final EntityType<FallenHeart> FALLEN_HEART = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("fallen_heart"),
            EntityType.Builder.<FallenHeart>create(FallenHeart::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 0.6f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune().disableSaving().build("fallen_heart"));

    public static final EntityType<Standard> STANDARD = Registry.register(Registries.ENTITY_TYPE, ShadowSelf.id("standard"),
            EntityType.Builder.<Standard>create(Standard::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 3.6f).maxTrackingRange(12).trackingTickInterval(20).makeFireImmune().disableSaving().build("standard"));

    public static void init() {
        FabricDefaultAttributeRegistry.register(AVENGER, Avenger.createAttributes());
        FabricDefaultAttributeRegistry.register(TRACKER, Tracker.createAttributes());
        FabricDefaultAttributeRegistry.register(BROOD, Brood.createAttributes());
        FabricDefaultAttributeRegistry.register(CHICK, Chick.createAttributes());
        FabricDefaultAttributeRegistry.register(VEILED, Veiled.createAttributes());
        FabricDefaultAttributeRegistry.register(HUSH, Hush.createAttributes());
        FabricDefaultAttributeRegistry.register(RIME, Rime.createAttributes());
        FabricDefaultAttributeRegistry.register(STRAW, Straw.createAttributes());
        FabricDefaultAttributeRegistry.register(RECKONER, Reckoner.createAttributes());
        FabricDefaultAttributeRegistry.register(LIMNER, Limner.createAttributes());
        FabricDefaultAttributeRegistry.register(NAMELESS, Nameless.createAttributes());
        FabricDefaultAttributeRegistry.register(STILTER, Stilter.createAttributes());
        FabricDefaultAttributeRegistry.register(DIVER, Diver.createAttributes());
        FabricDefaultAttributeRegistry.register(TWAIN, Twain.createAttributes());
        FabricDefaultAttributeRegistry.register(SMITHY, Smithy.createAttributes());
        FabricDefaultAttributeRegistry.register(SQUALL, Squall.createAttributes());
        FabricDefaultAttributeRegistry.register(CURATOR, Curator.createAttributes());
        FabricDefaultAttributeRegistry.register(STILT_RIDE, StiltRide.createAttributes());
        FabricDefaultAttributeRegistry.register(FALSE_LIGHT, FalseLight.createAttributes());
        FabricDefaultAttributeRegistry.register(HOME_SHADE, HomeShade.createAttributes());
        FabricDefaultAttributeRegistry.register(CHANGELING, Changeling.createAttributes());
        FabricDefaultAttributeRegistry.register(SWARM, Swarm.createAttributes());
        FabricDefaultAttributeRegistry.register(SNAIL, HutSnail.createAttributes());
        FabricDefaultAttributeRegistry.register(STALKER, Stalker.createAttributes());
        FabricDefaultAttributeRegistry.register(SIGHTLESS, Sightless.createAttributes());
        FabricDefaultAttributeRegistry.register(BODY, FallenBody.createAttributes());
        FabricDefaultAttributeRegistry.register(GUEST, Guest.createAttributes());
        FabricDefaultAttributeRegistry.register(ORE, DreamOre.createAttributes());
        FabricDefaultAttributeRegistry.register(PAL, ShadeHound.createAttributes());
        FabricDefaultAttributeRegistry.register(HOUND, AbyssHound.createAttributes());
        FabricDefaultAttributeRegistry.register(EEL, AbyssEel.createAttributes());
        FabricDefaultAttributeRegistry.register(SHADE_CAT, net.minecraft.entity.passive.CatEntity.createCatAttributes());
        FabricDefaultAttributeRegistry.register(LOOSE, LooseShade.createAttributes());
        FabricDefaultAttributeRegistry.register(DEER, AbyssBeast.createAttributes());
        FabricDefaultAttributeRegistry.register(FOX, AbyssBeast.createAttributes());
        FabricDefaultAttributeRegistry.register(CRANE, AbyssBeast.createAttributes());
        FabricDefaultAttributeRegistry.register(FIRST, FirstLight.createAttributes());
        FabricDefaultAttributeRegistry.register(ECHO, AbyssEcho.createAttributes());
        FabricDefaultAttributeRegistry.register(STEED, ShadowSteed.createAttributes());
        FabricDefaultAttributeRegistry.register(LORD, RiftLord.createAttributes());
        FabricDefaultAttributeRegistry.register(SHADE, RiftShade.createAttributes());
        FabricDefaultAttributeRegistry.register(HOLLOW, Hollow.createAttributes());
        FabricDefaultAttributeRegistry.register(REBEL, RebelShadow.createAttributes());
        FabricDefaultAttributeRegistry.register(SHADOW, ShadowEntity.createAttributes());
    }
}
