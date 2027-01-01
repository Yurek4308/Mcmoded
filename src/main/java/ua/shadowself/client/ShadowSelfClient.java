package ua.shadowself.client;

import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.util.ActionResult;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.DimensionRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import ua.shadowself.ShadowSelf;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.Abyss;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.block.Block;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.WolfEntityRenderer;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Combo;
import ua.shadowself.ModEntities;
import ua.shadowself.ModParticles;
import ua.shadowself.Act;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.Skill;

import java.util.LinkedHashMap;
import java.util.Map;

public class ShadowSelfClient implements ClientModInitializer {
    private static final Map<KeyBinding, Integer> ACTIONS = new LinkedHashMap<>();
    private static KeyBinding menuKey, controlKey, momentKey;

    /** Тінь, очима якої зараз дивиться гравець. */
    private static ShadowEntity controlled;
    private static int waitForShadow;
    private static boolean jumpWasDown;
    private static int flapCooldown;
    private static ClientPlayerEntity body;

    @Override
    public void onInitializeClient() {
        SkillBar.init();
        menuKey = key("menu", GLFW.GLFW_KEY_Y);
        controlKey = key("control", GLFW.GLFW_KEY_U);
        Movement.key = key("dodge", GLFW.GLFW_KEY_LEFT_ALT);
        ACTIONS.put(key("weapon", GLFW.GLFW_KEY_GRAVE_ACCENT), Net.WEAPON_LAST);
        ACTIONS.put(key("form", GLFW.GLFW_KEY_N), Net.FORM);
        ACTIONS.put(key("armor", GLFW.GLFW_KEY_J), Net.ARMOR);
        ACTIONS.put(key("wings", GLFW.GLFW_KEY_O), Net.WINGS);
        ACTIONS.put(key("shield", GLFW.GLFW_KEY_COMMA), Net.SHIELD);
        ACTIONS.put(key("meditate", GLFW.GLFW_KEY_M), Net.MEDITATE);
        ACTIONS.put(key("pocket", GLFW.GLFW_KEY_I), Net.POCKET);
        ACTIONS.put(key("recall_all", GLFW.GLFW_KEY_PERIOD), Net.RECALL);
        ACTIONS.put(key("bigger", GLFW.GLFW_KEY_RIGHT_BRACKET), Net.BIGGER);
        ACTIONS.put(key("smaller", GLFW.GLFW_KEY_LEFT_BRACKET), Net.SMALLER);
        ACTIONS.put(key("steed", GLFW.GLFW_KEY_SEMICOLON), Net.STEED);
        momentKey = key("moment", GLFW.GLFW_KEY_K);
        Pleas.init();
        Ripples.init();
        Bearer.init();
        Masks.bind();
        Choir.bind();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(Apart::settle);

        WeaponRenderer.init();
        EntityRendererRegistry.register(ModEntities.SHADOW, ShadowEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.REBEL, RebelRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOLT, BoltRenderer::new);
        EntityRendererRegistry.register(ModEntities.SHADE, ShadeRenderer::new);
        EntityRendererRegistry.register(ModEntities.HOLLOW, HollowRenderer::new);
        EntityRendererRegistry.register(ModEntities.SIGHTLESS, GiantRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOULDER, GiantRenderer.OfRock::new);
        EntityRendererRegistry.register(ModEntities.STALKER, FollowerRenderer::new);
        EntityRendererRegistry.register(ModEntities.FALSE_LIGHT, GloomRenderer.OfLight::new);
        EntityRendererRegistry.register(ModEntities.CHANGELING, GloomRenderer.OfChangeling::new);
        EntityRendererRegistry.register(ModEntities.SWARM, GloomRenderer.OfSwarm::new);
        EntityRendererRegistry.register(ModEntities.SNAIL, GloomRenderer.OfSnail::new);
        EntityRendererRegistry.register(ModEntities.AVENGER, AvengerRenderer::new);
        EntityRendererRegistry.register(ModEntities.TRACKER, Kindred.OfTracker::new);
        EntityRendererRegistry.register(ModEntities.BROOD, Kindred.OfBrood::new);
        EntityRendererRegistry.register(ModEntities.CHICK, Kindred.OfChick::new);
        EntityRendererRegistry.register(ModEntities.VEILED, Kindred.OfVeiled::new);
        EntityRendererRegistry.register(ModEntities.HUSH, Kindred.OfHush::new);
        EntityRendererRegistry.register(ModEntities.RIME, RimeRenderer::new);
        EntityRendererRegistry.register(ModEntities.STRAW, Kindred.OfStraw::new);
        EntityRendererRegistry.register(ModEntities.RECKONER, Scribes.OfReckoner::new);
        EntityRendererRegistry.register(ModEntities.LIMNER, Scribes.OfLimner::new);
        EntityRendererRegistry.register(ModEntities.PAINTED_DOOR, Scribes.OfDoor::new);
        EntityRendererRegistry.register(ModEntities.NAMELESS, Travelers.OfNameless::new);
        EntityRendererRegistry.register(ModEntities.STILTER, Travelers.OfStilter::new);
        EntityRendererRegistry.register(ModEntities.DIVER, Seafolk.OfDiver::new);
        EntityRendererRegistry.register(ModEntities.HOSE_LINK, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.ISLE_FISH, Seafolk.OfIsle::new);
        EntityRendererRegistry.register(ModEntities.TWAIN, Giants.OfTwain::new);
        EntityRendererRegistry.register(ModEntities.SMITHY, Giants.OfSmithy::new);
        EntityRendererRegistry.register(ModEntities.SQUALL, Skyfolk.OfSquall::new);
        EntityRendererRegistry.register(ModEntities.CURATOR, Skyfolk.OfCurator::new);
        EntityRendererRegistry.register(ModEntities.TUG, Skyfolk.OfTug::new);
        EntityRendererRegistry.register(ModEntities.ROPE, Skyfolk.OfRope::new);
        EntityRendererRegistry.register(ModEntities.SLING, Skyfolk.OfSling::new);
        net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer.register((m, buffers, stack, e, slot, light, body) -> Seafolk.worn(m, buffers, e, light, body), ua.shadowself.Diver.HELMET);
        EntityRendererRegistry.register(ModEntities.STILT_LEG, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.STILT_RIDE, Travelers.OfRide::new);
        EntityRendererRegistry.register(ModEntities.BALLOON, Travelers.OfBalloon::new);
        Erase.init();
        Needle.init();
        Murk.init();
        Parasol.register();
        net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer.register((m, buffers, stack, e, slot, light, body) -> Kindred.OfStraw.worn(m, buffers, e, light, body), ua.shadowself.Straw.BRIM);
        EntityRendererRegistry.register(ModEntities.FALLEN_HEART, Bearer.OfHeart::new);
        EntityRendererRegistry.register(ModEntities.STANDARD, Kindred.OfStandard::new);
        EntityRendererRegistry.register(ModEntities.LORD, LordRenderer::new);
        EntityRendererRegistry.register(ModEntities.RIFT, RiftRenderer::new);
        EntityRendererRegistry.register(ModEntities.STEED, SteedRenderer::new);
        EntityRendererRegistry.register(ModEntities.WHALE, WhaleRenderer::new);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof WolfEntityRenderer r) helper.register(new WolfEyes(r));
        });
        EntityRendererRegistry.register(ModEntities.ECHO, EchoRenderer::new);
        EntityRendererRegistry.register(ModEntities.FIRST, FirstRenderer::new);
        EntityRendererRegistry.register(ModEntities.DEER, BeastRenderer.OfDeer::new);
        EntityRendererRegistry.register(ModEntities.FOX, BeastRenderer.OfFox::new);
        EntityRendererRegistry.register(ModEntities.CRANE, BeastRenderer.OfCrane::new);
        EntityRendererRegistry.register(ModEntities.JELLY, BeastRenderer.OfJelly::new);
        EntityRendererRegistry.register(ModEntities.TURTLE, TurtleRenderer::new);
        EntityRendererRegistry.register(ModEntities.GIFT, GiftRenderer::new);
        EntityRendererRegistry.register(ModEntities.LOOSE, LooseRenderer::new);
        EntityRendererRegistry.register(ModEntities.SHADE_CAT, ShadeCatRenderer::new);
        EntityRendererRegistry.register(ModEntities.PIECE, PieceRenderer::new);
        EntityRendererRegistry.register(ModEntities.SEAT, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.SWING, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.PERCH, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.BONFIRE, BonfireRenderer::new);
        EntityRendererRegistry.register(ModEntities.HOME_SHADE, HomeShadeRenderer::new);
        EntityRendererRegistry.register(ModEntities.SPOT, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(ua.shadowself.Toy.ENTITY, ToyRenderer::new);
        ToyRenderer.register();
        EntityRendererRegistry.register(ModEntities.HOUND, PreyRenderer.OfHound::new);
        EntityRendererRegistry.register(ModEntities.PAL, PalRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(ua.shadowself.HoundBed.BLOCK, RenderLayer.getCutout());
        EntityRendererRegistry.register(ModEntities.EEL, PreyRenderer.OfEel::new);
        EntityRendererRegistry.register(ModEntities.EEL_LINK, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.STALL, StallRenderer::new);
        EntityRendererRegistry.register(ModEntities.BODY, BodyRenderer::new);
        EntityRendererRegistry.register(ModEntities.ODD, OddRenderer::new);
        EntityRendererRegistry.register(ModEntities.NAIL, NailRenderer::new);
        EntityRendererRegistry.register(ModEntities.CHESS, ChessRenderer::new);
        EntityRendererRegistry.register(ModEntities.WONDER, WonderRenderer::new);
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(ua.shadowself.StarJar.ENTITY, StarJarRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(ua.shadowself.StarJar.BLOCK, RenderLayer.getTranslucent());
        EntityRendererRegistry.register(ModEntities.GUEST, GuestRenderer::new);
        EntityRendererRegistry.register(ModEntities.ORE, OreRenderer::new);
        EntityRendererRegistry.register(ModEntities.BOBBER, BobberRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(AbyssBlocks.STEP, RenderLayer.getTranslucent());
        Under.listen();
        EntityRendererRegistry.register(ModEntities.GOOD, GoodRenderer::new);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            helper.register(new Drench.Sight<>(renderer));
            helper.register(new Moods.Scars<>(renderer));
        });
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(ua.shadowself.MothJar.ENTITY, MothJarRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(ua.shadowself.Curios.JAR, RenderLayer.getTranslucent());
        BlockRenderLayerMap.INSTANCE.putBlock(ua.shadowself.HouseCandle.BLOCK, RenderLayer.getCutout());
        net.minecraft.client.render.block.entity.BlockEntityRendererFactories.register(ua.shadowself.ModBlocks.WELL_ENTITY, WellRenderer::new);
        ua.shadowself.ShadowWell.SPLASH = WellRenderer::splash;
        EntityModelLayerRegistry.registerModelLayer(ShadowGearFeature.ARMOR, ShadowGearFeature::armorModel);
        ParticleFactoryRegistry particles = ParticleFactoryRegistry.getInstance();
        particles.register(ModParticles.WISP, sprites -> factory(sprites, ShadowParticle.Kind.WISP));
        particles.register(ModParticles.SPARK, sprites -> factory(sprites, ShadowParticle.Kind.SPARK));
        particles.register(ModParticles.EMBER, sprites -> factory(sprites, ShadowParticle.Kind.EMBER));
        particles.register(ModParticles.STEAM, sprites -> factory(sprites, ShadowParticle.Kind.STEAM));
        particles.register(ModParticles.BLAZE, sprites -> factory(sprites, ShadowParticle.Kind.BLAZE));
        particles.register(ModParticles.SPRAY, sprites -> factory(sprites, ShadowParticle.Kind.SPRAY));
        particles.register(ModParticles.BUBBLE, sprites -> factory(sprites, ShadowParticle.Kind.BUBBLE));
        particles.register(ModParticles.RISE, sprites -> factory(sprites, ShadowParticle.Kind.RISE));
        particles.register(ModParticles.DROP, sprites -> factory(sprites, ShadowParticle.Kind.DROP));
        particles.register(ModParticles.FLAKE, sprites -> factory(sprites, ShadowParticle.Kind.FLAKE));
        particles.register(ModParticles.PETAL, sprites -> factory(sprites, ShadowParticle.Kind.PETAL));
        particles.register(ModParticles.CINDER, sprites -> factory(sprites, ShadowParticle.Kind.CINDER));
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer player) helper.register(new ShadowGearFeature(player, ctx));
        });

        AbyssSea.init();
        Realms.init();
        DimensionRenderingRegistry.registerDimensionEffects(ShadowSelf.id("abyss"), new AbyssSky());
        DimensionRenderingRegistry.registerSkyRenderer(Abyss.WORLD, AbyssSky::render);
        WorldRenderEvents.AFTER_ENTITIES.register(AbyssSea::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Shore::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Drift::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Wild::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Depth::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Recall::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Twin::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Disco::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Vision::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Umbra::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Terrain::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Canopy::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Maw::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Cords::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Beads::render);
        WorldRenderEvents.START.register(c -> Kindred.veiled = Kindred.flags = Kindred.mute = Bearer.drawn = Parasol.drawn = Scribes.doors = Figures.drawn = Travelers.copies = Travelers.balloons = 0);
        WorldRenderEvents.AFTER_ENTITIES.register(Treads::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Ripples::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(Frost::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Roll::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Heavens::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Parasol::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Figures::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Erase::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(Heavens::rain);
        WorldRenderEvents.AFTER_ENTITIES.register(Ring::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Together::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Halt::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Beam::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Gaze::render);
        HudRenderCallback.EVENT.register((ctx, counter) -> Gaze.overlay(ctx, counter.getTickDelta(false)));
        for (Block b : new Block[]{AbyssBlocks.LEAF, AbyssBlocks.LEAF_PALE, AbyssBlocks.LEAF_EMBER, AbyssBlocks.GRASS, AbyssBlocks.TURF, AbyssBlocks.SHARD, AbyssBlocks.VEIL, AbyssBlocks.BUD, AbyssBlocks.BLOOM, AbyssBlocks.STRAND}) BlockRenderLayerMap.INSTANCE.putBlock(b, RenderLayer.getCutoutMipped());
        HudRenderCallback.EVENT.register((ctx, counter) -> NightEyes.overlay(ctx, counter.getTickDelta(false)));
        HudRenderCallback.EVENT.register((ctx, counter) -> ShadowHud.render(ctx, controlled != null, counter.getTickDelta(false)));
        HudRenderCallback.EVENT.register((ctx, counter) -> {
            Market.render(ctx, counter.getTickDelta(false));
            Booth.render(ctx, counter.getTickDelta(false));
            Paw.render(ctx, counter.getTickDelta(false));
            Vision.overlay(ctx, counter.getTickDelta(false));
            Beam.hud(ctx, counter.getTickDelta(false));
            Bearer.hud(ctx, counter.getTickDelta(false));
            Roll.hud(ctx, counter.getTickDelta(false));
            Heavens.hud(ctx, counter.getTickDelta(false));
            Murk.hud(ctx, counter.getTickDelta(false));
            Needle.hud(ctx, counter.getTickDelta(false));
            Ring.hud(ctx, counter.getTickDelta(false));
            Together.hud(ctx, counter.getTickDelta(false));
            Pleas.hud(ctx, counter.getTickDelta(false));
            Tells.hud(ctx, counter.getTickDelta(false));
            Terrain.hud(ctx, counter.getTickDelta(false));
            Maw.overlay(ctx, counter.getTickDelta(false));
            Halt.overlay(ctx, counter.getTickDelta(false));
            Rise.render(ctx, counter.getTickDelta(false));
            Knack.render(ctx, counter.getTickDelta(false));
            Gains.render(ctx, counter.getTickDelta(false));
            Disco.hud(ctx, counter.getTickDelta(false));
            Cue.render(ctx, counter.getTickDelta(false));
            Blind.render(ctx, counter.getTickDelta(false));
            ChessHand.hud(ctx, counter.getTickDelta(false));
            if (!MinecraftClient.getInstance().options.hudHidden) Tally.render(ctx, counter.getTickDelta(false));
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(Whip::begin);
        WorldRenderEvents.AFTER_ENTITIES.register(Whip::render);
        WorldRenderEvents.AFTER_ENTITIES.register(ShadowFx::render);
        WorldRenderEvents.LAST.register(Skies::render); // після ванільних хмар, інакше вони просвічують крізь нашу
        WorldRenderEvents.LAST.register(AbyssSea::shine);
        WorldRenderEvents.LAST.register(MarkRenderer::render);
        WorldRenderEvents.LAST.register(NightEyes::render);
        ClientTickEvents.END_CLIENT_TICK.register(ShadowSelfClient::tick);
        // Зброя з тіні в другій руці ні до чого, тож клавіша обміну рук перетікає в іншу форму. Перехопити треба до самої гри
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (client.player == null || client.currentScreen != null) return;
            boolean sets = controlled == null && SkillBar.holding(client);
            SetWheel.before(client, sets);
            if (!sets) Disco.digits(client);
            // Поки дивишся на шахівницю чи живу мапу, права кнопка належить їм
            if (Bearer.carrying()) while (client.options.useKey.wasPressed()) send(Net.BURDEN_THROW);
            else if (controlled != null) while (client.options.useKey.wasPressed()) send(Net.POKE); // руками тіні
            else if (ChessHand.busy()) while (client.options.useKey.wasPressed()) ChessHand.click(client);
            else if (Terrain.aims()) while (client.options.useKey.wasPressed()) send(Net.PING);
            // Середня кнопка командує зграєю, якщо не цілиться в блок із чимось іншим у руці
            Net.Sync mine = Net.CLIENT.get(client.player.getId());
            boolean armed = client.player.getMainHandStack().getItem() instanceof ShadowWeaponItem, block = client.crosshairTarget != null && client.crosshairTarget.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK;
            if (mine != null && mine.guards() > 0 && controlled == null && (armed || !block)) {
                while (client.options.pickItemKey.wasPressed()) send(client.options.sneakKey.isPressed() ? Net.PACK_FORM : Net.PACK);
            }
            if (!(client.player.getMainHandStack().getItem() instanceof ShadowWeaponItem)) return;
            while (client.options.swapHandsKey.wasPressed()) send(client.options.sneakKey.isPressed() ? Net.WEAPON_NEXT : Net.WEAPON_OTHER);
        });

        // Очима тіні ліва кнопка - це її пазурі. Без цього гра била б власне тіло, а за таке сервер викидає зі світу
        ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
            if (Bearer.carrying()) { // руки зайняті серцем: можна хіба відштовхнути
                if (clicks > 0) send(Net.BURDEN_PUSH);
                return true;
            }
            if (Booth.shooting()) { // у тирі ліва кнопка кидає краплю
                if (clicks > 0) {
                    send(Net.FAIR_SHOT);
                    player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                }
                return true;
            }
            if (controlled == null) return sling(client, player, clicks);
            if (clicks > 0) send(Net.SKILL + Skill.CLAW.ordinal());
            return true;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> world.isClient && controlled != null ? ActionResult.FAIL : ActionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> world.isClient && controlled != null ? net.minecraft.util.TypedActionResult.fail(player.getStackInHand(hand)) : net.minecraft.util.TypedActionResult.pass(player.getStackInHand(hand)));
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> entity == player ? ActionResult.FAIL : ActionResult.PASS);

        ClientPlayNetworking.registerGlobalReceiver(Net.Sync.ID, (m, ctx) -> {
            Net.Sync old = Net.CLIENT.put(m.entity(), m);
            // Калюжа й чужа шкура змінюють розмір тіла: перерахувати одразу
            boolean changed = (((old == null ? 0 : old.flags()) ^ m.flags()) & (ShadowData.PUDDLE | ShadowData.LOW | ShadowData.PRONE | ShadowData.MORPH)) != 0;
            Entity e = ctx.client().world == null ? null : ctx.client().world.getEntityById(m.entity());
            if (changed && e != null) e.calculateDimensions();
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.Cast.ID, (m, ctx) -> {
            if (m.skill() >= Net.ACT && m.skill() < Net.ACT + Act.values().length) {
                Act a = Act.values()[m.skill() - Net.ACT];
                ShadowPose.act(m.entity(), a);
                if (a == Act.THROW) WeaponRenderer.regrow(m.entity()); // кинуте копйо рука вирощує заново
                return;
            }
            if (m.skill() < 0 || m.skill() >= Skill.values().length) return;
            ShadowPose.skill(m.entity(), Skill.values()[m.skill()]);
            if (ctx.player() != null && m.entity() == ctx.player().getId()) SkillBar.used(Skill.values()[m.skill()]);
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.ComboDone.ID, (m, ctx) -> ShadowHud.combo(Combo.values()[m.combo() % Combo.values().length], m.fresh()));
        ClientPlayNetworking.registerGlobalReceiver(Net.Cooldown.ID, (m, ctx) -> SkillBar.cooldown(m.skill(), m.ticks()));
        ClientPlayNetworking.registerGlobalReceiver(Net.Marks.ID, (m, ctx) -> MarkRenderer.add(m.list()));
        ClientPlayNetworking.registerGlobalReceiver(Net.Temper.ID, (m, ctx) -> Moods.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Steps.ID, (m, ctx) -> Guide.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Skillful.ID, (m, ctx) -> Knack.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Gain.ID, (m, ctx) -> Gains.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Jig.ID, (m, ctx) -> Disco.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Debt.ID, (m, ctx) -> Tomorrow.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Palsy.ID, (m, ctx) -> PalsyScreen.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Seek.ID, (m, ctx) -> Blind.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Song.ID, (m, ctx) -> Disco.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Shape.ID, (m, ctx) -> Mask.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Shapes.ID, (m, ctx) -> Masks.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Vision.ID, (m, ctx) -> Vision.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Thread.ID, (m, ctx) -> Umbra.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Loan.ID, (m, ctx) -> Umbra.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Chart.ID, (m, ctx) -> Terrain.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Choir.ID, (m, ctx) -> Choir.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Belly.ID, (m, ctx) -> Maw.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Strings.ID, (m, ctx) -> Cords.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Pocketed.ID, (m, ctx) -> Skies.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Cloud.ID, (m, ctx) -> Skies.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Whispers.ID, (m, ctx) -> Umbra.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Stop.ID, (m, ctx) -> Halt.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Easel.ID, (m, ctx) -> Easel.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Gallery.ID, (m, ctx) -> Easel.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Duo.ID, (m, ctx) -> Together.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Circle.ID, (m, ctx) -> Tells.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Tell.ID, (m, ctx) -> Tells.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Links.ID, (m, ctx) -> Beads.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Bond.ID, (m, ctx) -> Beads.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Tread.ID, (m, ctx) -> Treads.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Way.ID, (m, ctx) -> Treads.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Ripple.ID, (m, ctx) -> Ripples.add(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Crack.ID, (m, ctx) -> Frost.add(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Roll.ID, (m, ctx) -> Roll.add(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Rule.ID, (m, ctx) -> Roll.set(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Omened.ID, (m, ctx) -> Heavens.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Grudge.ID, (m, ctx) -> Needle.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Cargo.ID, (m, ctx) -> Seafolk.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Moonbeam.ID, (m, ctx) -> Heavens.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Legs.ID, (m, ctx) -> Heavens.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Bout.ID, (m, ctx) -> Ring.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Beasts.ID, (m, ctx) -> Bestiary.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Ask.ID, (m, ctx) -> Pleas.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Quest.ID, (m, ctx) -> Beam.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Reply.ID, (m, ctx) -> Voice.reply(m.words().getString(), m.hue()));
        ClientPlayNetworking.registerGlobalReceiver(Net.Chronicle.ID, (m, ctx) -> Chronicle.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Saga.ID, (m, ctx) -> Album.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Sun.ID, (m, ctx) -> ua.shadowself.Eclipse.see(m.start()));
        ClientPlayNetworking.registerGlobalReceiver(Net.Cram.ID, (m, ctx) -> Market.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Tally.ID, (m, ctx) -> Tally.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Shore.ID, (m, ctx) -> Shore.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Trial.ID, (m, ctx) -> Recall.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Dive.ID, (m, ctx) -> Shore.dive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Depth.ID, (m, ctx) -> Depth.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Voice.ID, (m, ctx) -> Voice.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Laws.ID, (m, ctx) -> Options.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Naming.ID, (m, ctx) -> ctx.client().setScreen(new NameScreen(m.name())));
        ClientPlayNetworking.registerGlobalReceiver(Net.Rift.ID, (m, ctx) -> ShadowHud.rift(m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Limb.ID, (m, ctx) -> Stumps.receive(ctx.client(), m));
        ClientPlayNetworking.registerGlobalReceiver(Net.Fx.ID, (m, ctx) -> ShadowFx.add(m));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> Options.tell());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            Net.CLIENT.clear();
            MarkRenderer.clear();
            ShadowFx.clear();
            ShadowPose.clear();
            Drape.clear();
            Shroud.clear();
            WeaponRenderer.clear();
            ShadowHud.rift(null);
            ShadowAnim.clear();
            SkillBar.clear();
            PuddleCrawl.reset();
            ShadowPuddle.clear();
            ShadowCamera.clear();
            ShadowFeel.clear();
            Movement.clear();
            Ghosts.clear();
            SteedLife.clear();
            Vitals.clear();
            Pools.clear();
            Guide.clear();
            Chronicle.clear();
            Album.clear();
            Market.clear();
            Booth.clear();
            Paw.clear();
            Tally.clear();
            ua.shadowself.Eclipse.see(-1);
            Snap.clear();
            Voice.clear();
            Shore.clear();
            AbyssSea.clear();
            Realms.clear();
            Drift.clear();
            Wild.clear();
            Depth.clear();
            Beam.clear();
            BodyRenderer.clear();
            BobberRenderer.clear();
            Recall.clear();
            Twin.clear();
            WellRenderer.clear();
            Whip.clear();
            Apparition.clear();
            Drake.clear();
            Easel.clear();
            Disco.clear();
            Vision.clear();
            Umbra.clear();
            Terrain.clear();
            Canopy.clear();
            Maw.clear();
            Cords.clear();
            Together.clear();
            Likeness.clear();
            Pleas.clear();
            Tells.clear();
            Beads.clear();
            Treads.clear();
            Bearer.clear();
            Ring.clear();
            Ripples.clear();
            Frost.clear();
            Roll.clear();
            Heavens.clear();
            Erase.clear();
            Needle.clear();
            Murk.clear();
            Parasol.clear();
            Muffle.clear();
            Near.clear();
            Bestiary.clear();
            Skies.clear();
            Halt.clear();
            Rise.clear();
            Knack.clear();
            Gains.clear();
            Tomorrow.clear();
            PalsyScreen.clear();
            Blind.clear();
            Moods.clear();
            Gaze.clear();
            FollowerRenderer.clear();
            GloomRenderer.clear();
            NightEyes.clear();
            Cue.clear();
            WonderRenderer.clear();
            Choir.clear();
            ChessHand.clear();
            ChessRenderer.clear();
            GuestRenderer.clear();
            Mask.clear();
            Masks.clear();
            SteedRide.clear();
            controlled = null;
            waitForShadow = 0;
        }));
    }

    /** У шкурі відьми чи стрільця порожня рука б'є так, як б'є сам моб. Поруч із блоком усе ж копає, а впритул стрілець б'є кулаком. */
    private static boolean sling(MinecraftClient client, ClientPlayerEntity p, int clicks) {
        if (!ua.shadowself.Brew.ready(p) || client.crosshairTarget == null) return false;
        var kind = client.crosshairTarget.getType();
        if (kind == net.minecraft.util.hit.HitResult.Type.BLOCK || kind == net.minecraft.util.hit.HitResult.Type.ENTITY && ua.shadowself.Morph.of(p) != net.minecraft.entity.EntityType.WITCH) return false;
        if (clicks > 0 || p.age % 5 == 0) send(Net.VIAL);
        return true;
    }

    /** Гравець зараз дивиться очима тіні. */
    public static boolean controlling() {
        return controlled != null;
    }

    static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.shadowself." + name, InputUtil.Type.KEYSYM, code, "key.categories.shadowself"));
    }

    private static ParticleFactory<SimpleParticleType> factory(SpriteProvider sprites, ShadowParticle.Kind kind) {
        return (type, world, x, y, z, vx, vy, vz) -> Quality.k < 1 && world.random.nextFloat() > Quality.k ? null : new ShadowParticle(world, x, y, z, vx, vy, vz, sprites, kind);
    }

    public static boolean isMenuKey(int key, int scan) {
        return menuKey.matchesKey(key, scan);
    }

    public static void send(int action) {
        if (ClientPlayNetworking.canSend(Net.Action.ID)) ClientPlayNetworking.send(new Net.Action(action));
    }

    private static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null || client.world == null) return;
        if (client.isPaused()) return;
        Near.tick(client.world);
        Snap.tick(client);
        if (p != body) { // відродження чи інший вимір: старі перезарядки вже не діють
            if (body != null) SkillBar.clear();
            body = p;
        }
        MarkRenderer.tick(client.world);
        Ghosts.tick();
        SteedLife.tick(client.world);
        Vitals.tick(client.world);
        Pools.tick(client.world);
        SteedRide.tick(client);
        Drape.tick(client.world);
        Shroud.tick(client.world);
        ShadowPose.tick(client.world);
        Whip.tick(client.world);
        ShadowFx.tick(client.world);
        Blow.tick(client, ShadowPose.clock());
        ShadowAnim.tick();
        ShadowPuddle.tick(client.world);
        ShadowCamera.tick(client);
        ShadowFeel.tick(client);
        WeaponRenderer.tick(client.world);
        ShadowHud.tick(client);
        Guide.tick(client);
        Voice.tick(client);
        Market.tick(client);
        Booth.tick(client);
        Paw.tick(client);
        Tally.tick(client);
        Shore.tick(client);
        AbyssSea.tick(client);
        Realms.tick(client);
        Drift.tick(client);
        Wild.tick(client);
        Depth.tick(client);
        Beam.tick(client);
        Recall.tick(client);
        Twin.tick(client);
        Disco.tick(client);
        Vision.tick(client);
        Mask.tick(client);
        Masks.tick(client);
        Choir.tick(client);
        Umbra.tick(client);
        Terrain.tick(client);
        Canopy.tick(client);
        Maw.tick(client);
        Cords.tick(client);
        Quality.tick();
        Together.tick(client);
        Pleas.tick(client);
        Tells.tick(client);
        Beads.tick(client);
        Treads.tick(client);
        Bearer.tick(client);
        Ring.tick(client);
        Ripples.tick(client);
        Frost.tick(client);
        Roll.tick(client);
        Heavens.tick(client);
        Erase.tick(client);
        Needle.tick(client);
        Murk.tick(client);
        Parasol.tick(client);
        Muffle.tick(client);
        Skies.tick(client);
        Halt.tick(client);
        Rise.tick(client);
        Knack.tick(client);
        Gains.tick();
        Tomorrow.tick(client);
        PalsyScreen.tick(client);
        Blind.tick();
        Moods.tick(client);
        Gaze.tick(client);
        Chronicle.tick(client);
        NightEyes.tick(client);
        Cue.tick(client);
        Apart.tick(client);
        ChessHand.tick(client);
        WellRenderer.tick(client.world);

        while (menuKey.wasPressed()) client.setScreen(new ShadowScreen());
        ACTIONS.forEach((key, action) -> {
            while (key.wasPressed()) send(action);
        });
        while (controlKey.wasPressed()) toggleControl(client, p);
        while (momentKey.wasPressed()) Album.send(0, 2);

        control(client, p);
        SkillBar.tick(client, controlled != null);
        if (controlled == null) wings(client, p);
        Movement.tick(client);
        jumpWasDown = client.options.jumpKey.isPressed();
    }

    // ---- Керування тінню напряму ----

    public static void toggleControl(MinecraftClient client, ClientPlayerEntity p) {
        if (controlled != null) {
            release(client, p);
            return;
        }
        ShadowEntity mine = nearestShadow(client, p);
        if (mine == null) {
            send(Net.SCOUT); // тіні ще немає: випустити й одразу вселитися
            waitForShadow = 30;
        } else {
            possess(client, mine);
        }
    }

    private static ShadowEntity nearestShadow(MinecraftClient client, ClientPlayerEntity p) {
        ShadowEntity best = null;
        for (Entity e : client.world.getEntities()) {
            if (e instanceof ShadowEntity s && p.getUuid().equals(s.ownerId())
                    && (best == null || s.squaredDistanceTo(p) < best.squaredDistanceTo(p))) best = s;
        }
        return best;
    }

    private static void possess(MinecraftClient client, ShadowEntity s) {
        controlled = s;
        waitForShadow = 0;
        client.setCameraEntity(s);
        client.player.sendMessage(Text.translatable("msg.shadowself.control"), true);
    }

    private static void release(MinecraftClient client, ClientPlayerEntity p) {
        controlled = null;
        client.setCameraEntity(p);
        send(Net.STOP_CONTROL);
    }

    private static void control(MinecraftClient client, ClientPlayerEntity p) {
        if (controlled == null) {
            if (waitForShadow > 0) {
                waitForShadow--;
                ShadowEntity s = nearestShadow(client, p);
                if (s != null) possess(client, s);
            }
            return;
        }
        // Тіло поранили або тінь зникла - одразу назад
        if (controlled.isRemoved() || !p.isAlive() || p.hurtTime > 0 || client.getCameraEntity() != controlled) {
            release(client, p);
            return;
        }
        GameOptions o = client.options;
        int keys = 0;
        if (client.currentScreen == null) {
            if (o.forwardKey.isPressed()) keys |= 1;
            if (o.backKey.isPressed()) keys |= 2;
            if (o.leftKey.isPressed()) keys |= 4;
            if (o.rightKey.isPressed()) keys |= 8;
            if (o.jumpKey.isPressed()) keys |= 16;
            if (o.sneakKey.isPressed()) keys |= 32;
        }
        ClientPlayNetworking.send(new Net.Steer(controlled.getId(), p.getYaw(), p.getPitch(), keys));
        // Камера бере кут голови тіні, тож крутимо її мишкою гравця
        controlled.prevHeadYaw = controlled.headYaw;
        controlled.headYaw = p.getYaw();
        controlled.prevPitch = controlled.getPitch();
        controlled.setPitch(p.getPitch());
    }

    // ---- Крила: пробіл у повітрі - помах, утримання - планерування ----

    private static void wings(MinecraftClient client, ClientPlayerEntity p) {
        if (flapCooldown > 0) flapCooldown--;
        Net.Sync s = Net.CLIENT.get(p.getId());
        if (s == null || (s.flags() & ShadowData.WINGS) == 0) return;
        // Крила вершника несуть і скакуна
        Entity body = p.getVehicle() instanceof ua.shadowself.ShadowSteed steed ? steed : p;
        if (p.hasVehicle() && (body == p || ((ua.shadowself.ShadowSteed) body).footed())) return;
        if (body.isOnGround() || body.isTouchingWater() || p.getAbilities().flying || p.isFallFlying() || client.currentScreen != null) return;

        boolean jump = client.options.jumpKey.isPressed();
        Vec3d v = body.getVelocity();
        boolean enough = s.level() >= ShadowData.MAX_LEVEL || s.energy() >= 8;
        if (jump && !jumpWasDown && flapCooldown == 0 && enough) {
            flapCooldown = 6;
            double power = 0.6 + s.level() * 0.014;
            Vec3d look = p.getRotationVector();
            Vec3d up = new Vec3d(v.x * 0.5 + look.x * power, 0.45 + power * 0.4, v.z * 0.5 + look.z * power);
            if (body instanceof ua.shadowself.ShadowSteed steed) steed.flap(up);
            else p.setVelocity(up);
            send(Net.FLAP);
        } else if (jump && v.y < -0.12) {
            Vec3d look = p.getRotationVector();
            Vec3d glide = new Vec3d(v.x + look.x * 0.03, -0.12, v.z + look.z * 0.03);
            if (body instanceof ua.shadowself.ShadowSteed steed) steed.flap(glide);
            else p.setVelocity(glide);
        }
    }
}
