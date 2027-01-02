package ua.shadowself;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.condition.RandomChanceLootCondition;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.function.SetCountLootFunction;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.loot.provider.number.UniformLootNumberProvider;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public class ShadowSelf implements ModInitializer {
    public static final String ID = "shadowself";
    /** Кольори слів: ванільні рожевий і блакитний надто кричать поруч із тінню. */
    public static final int VIOLET = 0xCFA8FF, TEAL = 0x8FEBD8;

    public static Identifier id(String path) {
        return Identifier.of(ID, path);
    }

    @Override
    public void onInitialize() {
        ShadowData.init();
        Lore.init();
        Saga.init();
        Eclipse.init();
        Curios.init();
        HouseCandle.init();
        HoundBed.init();
        Rules.init();
        Kennel.init();
        Chimes.init();
        Lost.init();
        Carry.init();
        Words.init();
        Odd.init();
        Dreams.init();
        Angling.init();
        Canvas.init();
        Music.init();
        Morph.init();
        Echoes.init();
        Lent.init();
        Gulp.init();
        Orchard.init();
        Sky.init();
        Puppet.init();
        Stars.init();
        NightTrain.init();
        Fright.init();
        UnderBed.init();
        Mastery.init();
        Debt.init();
        Palsy.init();
        HideSeek.init();
        Dread.init();
        Grudge.init();
        Wits.init();
        Feud.init();
        Tracker.init();
        Brood.init();
        Veiled.init();
        Hush.init();
        Rime.init();
        Straw.init();
        Dice.init();
        Reckoner.init();
        Limner.init();
        Nameless.init();
        Stilter.init();
        Diver.init();
        Isle.init();
        Twain.init();
        Smithy.init();
        Squall.init();
        Curator.init();
        Tug.init();
        Rope.init();
        Gloam.init();
        Vane.init();
        Islet.init();
        Balloon.init();
        Uprain.init();
        Whistle.init();
        Lune.init();
        Brolly.init();
        Burden.init();
        Bout.init();
        Siege.init();
        Pals.init();
        Hollow.init();
        Sightless.init();
        Stalker.init();
        FalseLight.init();
        Changeling.init();
        Swarm.init();
        HutSnail.init();
        Gossip.init();
        Stranger.init();
        ChessTable.init();
        Witness.init();
        Visits.init();
        Abyss.init();
        Commune.init();
        Duet.init();
        Impostor.init();
        Nerve.init();
        Beast.init();
        Keeper.init();
        Limbs.init();
        ModSounds.init();
        ModParticles.init();
        ModEffects.init();
        ModBlocks.init();
        ModItems.init();
        ModEntities.init();
        Net.initServer();
        ShadowLogic.init();

        // Есенція і чорна матерія у скринях світу
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            if (!key.getValue().getPath().startsWith("chests/")) return;
            table.pool(LootPool.builder()
                    .rolls(ConstantLootNumberProvider.create(1))
                    .conditionally(RandomChanceLootCondition.builder(0.35f))
                    .with(ItemEntry.builder(ModItems.ESSENCE)
                            .apply(SetCountLootFunction.builder(UniformLootNumberProvider.create(1, 3)))));
            table.pool(LootPool.builder()
                    .rolls(ConstantLootNumberProvider.create(1))
                    .conditionally(RandomChanceLootCondition.builder(0.15f))
                    .with(ItemEntry.builder(ModItems.DARK_MATTER)));
            table.pool(LootPool.builder()
                    .rolls(ConstantLootNumberProvider.create(1))
                    .conditionally(RandomChanceLootCondition.builder(0.12f))
                    .with(ItemEntry.builder(ModItems.PAGE)));
        });

        // /shadow level 50 - для тестів, потрібні права оператора (чити)
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) ->
                dispatcher.register(CommandManager.literal("shadow")
                        .requires(s -> s.hasPermissionLevel(2))
                        .then(CommandManager.literal("shrine").executes(c -> Shrine.build(c.getSource().getPlayerOrThrow()) ? 1 : 0))
                        .then(CommandManager.literal("abyss").executes(c -> Abyss.descend(c.getSource().getPlayerOrThrow()) ? 1 : 0))
                        .then(CommandManager.literal("eclipse").executes(c -> {
                            if (Eclipse.call(c.getSource().getPlayerOrThrow())) return 1;
                            ShadowLogic.say(c.getSource().getPlayerOrThrow(), "eye_wait");
                            return 0;
                        }))
                        .then(CommandManager.literal("fair").executes(c -> Fair.call(c.getSource().getServer()) ? 1 : 0))
                        .then(CommandManager.literal("rift").executes(c -> Rifts.call(c.getSource().getPlayerOrThrow()) ? 1 : 0))
                        .then(CommandManager.literal("level")
                                .then(CommandManager.argument("level", IntegerArgumentType.integer(1, ShadowData.MAX_LEVEL))
                                        .executes(c -> {
                                            ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                                            ShadowData d = ShadowData.get(p);
                                            d.level = IntegerArgumentType.getInteger(c, "level");
                                            d.xp = 0;
                                            d.tamed = d.level > ShadowData.LV_REBEL; // 25 - можна викликати бій
                                            d.energy = d.maxEnergy();
                                            ShadowLogic.say(p, "level_up", d.level);
                                            return 1;
                                        })))));
    }
}
