package ua.shadowself.smoke;

import net.minecraft.block.Blocks;
import net.minecraft.block.LadderBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Net;
import ua.shadowself.Pack;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Moves;
import ua.shadowself.client.ShadowPose;

/** Живе тіло: стоїть, іде, лізе, пливе, їсть, медитує, махає крилами; жести навичок і хода тіней. */
public class Alive extends Herd {
    private static final double SPOT = -160.5;
    private static final int LAKE = 6, WEST = -170;

    private void ground() {
        step("life yard").ticks(50).server(p -> {
            ServerWorld w = p.getServerWorld();
            p.teleport(w, SPOT, GROUND, 0.5, 0, 0);
            for (int x = WEST; x <= WEST + 8; x++) for (int z = LAKE; z < LAKE + 34; z++) for (int y = 1; y <= 3; y++) w.setBlockState(new BlockPos(x, GROUND - y, z), Blocks.WATER.getDefaultState(), 2);
            for (int y = 0; y < 9; y++) for (int x = 0; x < 3; x++) {
                w.setBlockState(new BlockPos(-152 + x, GROUND + y, 4), Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
                if (x == 1) w.setBlockState(new BlockPos(-152 + x, GROUND + y, 3), Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.NORTH), 2);
            }
        });
    }

    private void look(float yaw, float pitch) {
        mc.player.setYaw(yaw);
        mc.player.setPitch(pitch);
    }

    /** Перевірка: драбина, вода, лотос, їжа, крила; усі дуги й пружини рахуються без збоїв. */
    void alive() {
        ground();
        ready("climbs", null, 24, -150.5, 2.5);
        step("climbs a ladder").ticks(50).client(() -> {
            look(0, -20);
            hold("w");
        }).check(p -> p.getY() > GROUND + 3).photo();
        ready("swims", null, 24, WEST + 4.5, LAKE + 1.5);
        step("swims like a dolphin").ticks(50).client(() -> {
            look(0, 12);
            hold("wr");
        }).check(p -> p.getZ() > LAKE + 8 && data(p).has(ShadowData.SWIM)).photo();
        step("floats").ticks(24).client(() -> hold("j")).photo();
        ready("eats", null, 24, SPOT, 0.5);
        step("eats").ticks(20).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD));
            p.getHungerManager().setFoodLevel(8);
        }).at(3, () -> hold("u")).at(14, () -> check = mc.player.isUsingItem()).at(18, this::hold).clientCheck(() -> check).photo();
        step("sits in a lotus").ticks(40).server(p -> p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY)).at(2, () -> press(GLFW.GLFW_KEY_M)).check(p -> data(p).has(ShadowData.MEDITATE)).photo();
        step("stands up").ticks(10).at(1, () -> press(GLFW.GLFW_KEY_M)).check(p -> !data(p).has(ShadowData.MEDITATE));
    }

    private boolean check;

    void lifeFilms() {
        ground();
        for (int i = 0; i < 4; i++) {
            int n = i;
            String clip = "lv-idle-" + i;
            scene(clip, null, 24, SPOT, 0.5, 0, 160, 8, 3.6f, 0.9f);
            step("reel " + clip).ticks(66).reel(clip, 1).at(1, () -> mc.player.age = (int) (460 * (4 + n + (n == 0 ? 4 : 0)) - mc.player.getId() % 61 * 1.7f * 97 % 460 + 460));
            cut(clip);
        }
        scene("lv-walk", null, 24, SPOT, 0.5, 0, 75, 8, 4.2f, 0.9f);
        step("reel lv-walk").ticks(84).reel("lv-walk", 2).at(2, () -> hold("w")).at(24, this::hold).at(36, () -> hold("wr")).at(50, () -> look(60, 0)).at(58, this::hold).at(68, () -> hold("s"));
        cut("lv-walk");
        scene("lv-turn", ShadowWeapon.SWORD, 24, SPOT, 0.5, 0, 165, 14, 4.6f, 0.9f);
        step("reel lv-turn").ticks(50).reel("lv-turn", 2).each(p -> {
        }, () -> mc.player.setYaw(mc.player.getYaw() + (mc.player.isSprinting() ? 9 : 0))).at(2, () -> hold("wr")).at(44, this::hold);
        cut("lv-turn");
        scene("lv-climb", null, 24, -150.5, 2.5, 0, 125, 8, 3.8f, 0.9f);
        step("reel lv-climb").ticks(70).reel("lv-climb", 2).at(1, () -> {
            look(0, -20);
            hold("w");
        }).at(36, () -> hold("c")).at(44, this::hold).at(58, () -> hold("w"));
        cut("lv-climb");
        for (boolean fast : new boolean[]{false, true}) {
            String clip = fast ? "lv-dolphin" : "lv-crawl";
            scene(clip, null, fast ? 45 : 24, WEST + 4.5, LAKE + 1.5, 0, 80, 24, 4.6f, 0.4f);
            step("reel " + clip).ticks(56).reel(clip, 2).server(p -> {
                if (!fast) p.getAttributeInstance(EntityAttributes.GENERIC_WATER_MOVEMENT_EFFICIENCY).setBaseValue(0);
            }).at(1, () -> {
                look(0, 6);
                hold("wr");
            }).at(44, () -> hold("j"));
            cut(clip);
        }
        scene("lv-tread", null, 24, WEST + 4.5, LAKE + 10.5, 0, 120, 6, 3.8f, 0.6f);
        step("reel lv-tread").ticks(50).reel("lv-tread", 2).at(1, () -> hold("j")).at(20, this::hold).at(26, () -> hold("j")).at(40, this::hold);
        cut("lv-tread");
        scene("lv-work", null, 24, SPOT, 0.5, 0, 140, 8, 3.6f, 0.9f);
        step("reel lv-work").ticks(66).reel("lv-work", 2).server(p -> {
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            p.getHungerManager().setFoodLevel(8);
        }).each(p -> {
        }, () -> {
            if (lastTick - startTick < 28 && !mc.player.handSwinging) mc.player.swingHand(Hand.MAIN_HAND);
        }).at(30, () -> remote(p -> p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD)))).at(34, () -> hold("u")).at(58, this::hold);
        cut("lv-work");
        scene("lv-lotus", null, 24, SPOT, 0.5, 0, 165, 14, 3.6f, 0.7f);
        step("reel lv-lotus").ticks(64).reel("lv-lotus", 2).at(2, () -> press(GLFW.GLFW_KEY_M)).at(52, () -> press(GLFW.GLFW_KEY_M));
        cut("lv-lotus");
        // Плащ і крила
        scene("lv-cloak", null, 45, SPOT, 0.5, 0, 25, 10, 4.4f, 0.9f);
        step("reel lv-cloak").ticks(80).reel("lv-cloak", 2).server(p -> act(p, Net.ARMOR)).at(16, () -> hold("wr")).at(34, () -> look(70, 0)).at(44, () -> hold("wrj")).at(47, () -> hold("wr")).at(62, this::hold);
        cut("lv-cloak");
        scene("lv-wings", null, 45, SPOT, -20.5, 0, 25, 6, 6.4f, 1.1f);
        step("reel lv-wings").ticks(110).reel("lv-wings", 2).server(p -> act(p, Net.WINGS)).at(18, () -> hold("wj")).at(21, () -> hold("w")).at(28, () -> hold("wj")).at(48, () -> hold("w")).each(p -> {
        }, () -> {
            int t = lastTick - startTick;
            if (t > 56 && t < 74) mc.player.setYaw(mc.player.getYaw() + 5);
        });
        cut("lv-wings");
        step("wings away").ticks(30).server(p -> {
            if (data(p).has(ShadowData.WINGS)) act(p, Net.WINGS);
            if (data(p).has(ShadowData.ARMOR)) act(p, Net.ARMOR);
        });
        // Тіні: з'являються, пливуть, повертають
        scene("lv-shadows", ShadowWeapon.SWORD, 30, SPOT, 0.5, 0, 150, 12, 5.6f, 0.8f);
        step("reel lv-shadows").ticks(90).reel("lv-shadows", 2).server(p -> {
            for (int i = 0; i < 3; i++) act(p, Net.GUARD);
        }).at(34, () -> hold("wr")).at(52, () -> look(80, 0)).at(70, this::hold);
        cut("lv-shadows");
        step("shadows away").ticks(10).server(p -> data(p).shadows.forEach(Entity::discard));
        scene("lv-form", null, 45, SPOT, 0.5, 0, 75, 8, 4.6f, 0.9f);
        step("reel lv-form").ticks(60).reel("lv-form", 2).at(2, () -> press(GLFW.GLFW_KEY_N)).at(16, () -> hold("wr")).at(40, this::hold).at(48, () -> press(GLFW.GLFW_KEY_N));
        cut("lv-form");
        // Жести навичок один за одним
        String[] gestures = {"KNEEL", "PUSH", "RAISE", "PULL", "ROAR", "CROSS", "GRASP", "POINT", "COMMAND", "HALT"};
        for (int part = 0; part < 2; part++) {
            String clip = "lv-gestures-" + part;
            scene(clip, null, 24, SPOT, 0.5, 0, 150, 8, 3.8f, 0.9f);
            Step s = step("reel " + clip).ticks(98).reel(clip, 2);
            for (int i = 0; i < 5; i++) {
                String g = gestures[part * 5 + i];
                s.at(1 + i * 19, () -> ShadowPose.play(mc.player.getId(), Moves.valueOf(g)));
            }
            cut(clip);
        }
        step("life films over").ticks(10).server(p -> p.getAttributeInstance(EntityAttributes.GENERIC_WATER_MOVEMENT_EFFICIENCY).setBaseValue(0));
    }
}
