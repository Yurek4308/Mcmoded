package ua.shadowself.smoke;

import net.minecraft.client.option.Perspective;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssBlocks;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Lore;
import ua.shadowself.Memories;
import ua.shadowself.Path;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Recall;

/** П'ять спогадів: кожен починається дотиком до краплі, проходиться до кінця й лишає дар. */
public class Past extends Deep {
    private int struck = -100;
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final String[] NAMES = {"yar", "vilha", "hlod", "tur", "veres"};

    private void enter(int i) {
        step("memory " + NAMES[i] + " near").ticks(50).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            double[] s = AbyssWorks.start(i);
            go(p, s[0] + 6, s[1] + 0.2, s[2], 90, 0);
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> Memories.current(p) == -1).photo();
        step("memory " + NAMES[i] + " begins").ticks(40).server(p -> {
            double[] s = AbyssWorks.start(i);
            go(p, s[0], s[1] + 0.2, s[2], 0, 0);
        }).check(p -> state(p, i)).clientCheck(() -> Recall.current() == i).photo();
    }

    private static boolean state(ServerPlayerEntity p, int i) {
        LOG.info("SMOKE memory: {} at {}, health {}", Memories.state(p), p.getPos(), p.getHealth());
        return Memories.current(p) == i;
    }

    private void won(int i) {
        step("memory " + NAMES[i] + " kept").ticks(270).until(p -> Memories.current(p) == -1).check(p -> {
            LOG.info("SMOKE kept: memories {}, pages {}", Abyss.get(p).memories, Long.toBinaryString(Lore.get(p).open));
            return Abyss.get(p).has(i) && Memories.current(p) == -1;
        }).photo();
    }

    /** Безсмертя без творчого режиму: випробування має бачити звичайного гравця. */
    private void heal(ServerPlayerEntity p) {
        p.setHealth(p.getMaxHealth());
    }

    private void stand(ServerPlayerEntity p, double x, double y, double z) {
        p.teleport(p.getServerWorld(), x, y, z, p.getYaw(), p.getPitch());
    }

    void memories() {
        ready("memories", ShadowWeapon.SWORD, 45, -390.5, 40.5);
        step("down to the memories").ticks(60).server(p -> {
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            Abyss.get(p).memories = 0;
            go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
        }).check(Abyss::within);

        enter(AbyssLand.YAR);
        step("follow the boy").ticks(200).each(p -> {
            heal(p);
            if (p.age % 4 != 0) return;
            double[] q = AbyssWorks.walk(4 + (along = Math.min(150, along + 0.95)));
            stand(p, q[0], q[1] + 0.05, q[2]);
        }, () -> {
        }).check(p -> state(p, AbyssLand.YAR)).photo();
        step("wolves behind").ticks(60).each(this::heal, () -> {
        }).check(p -> {
            var pack = p.getServerWorld().getEntitiesByClass(WolfEntity.class, p.getBoundingBox().expand(60), w -> true);
            LOG.info("SMOKE wolves: {}, variant {}", pack.size(), pack.isEmpty() ? "-" : pack.get(0).getVariant().getIdAsString());
            return !pack.isEmpty() && pack.get(0).getVariant().getIdAsString().equals("shadowself:ink");
        }).photo();
        step("to the yard").ticks(240).server(p -> {
            Memories.trial(p).test("");
            double[] q = AbyssWorks.walk(AbyssWorks.walk() - 24);
            stand(p, q[0], q[1] + 0.05, q[2]);
        }).each(p -> {
            heal(p);
            if (p.age % 30 != 0) return;
            double[] q = AbyssWorks.walk(AbyssWorks.walk() - Math.max(1.5, 24 - 6 * (++paces)));
            stand(p, q[0], q[1] + 0.05, q[2]);
        }, () -> {
        }).until(p -> Abyss.get(p).has(AbyssLand.YAR)).check(p -> state(p, AbyssLand.YAR) && Abyss.get(p).has(AbyssLand.YAR)).photo();
        won(AbyssLand.YAR);

        enter(AbyssLand.VILHA);
        step("an arrow for the bell").ticks(40).server(p -> {
            int[] b = AbyssWorks.bell(0);
            ArrowEntity a = new ArrowEntity(p.getServerWorld(), p, new ItemStack(Items.ARROW), null);
            a.setPosition(b[0] - 7, b[1] + 0.7, b[2] + 0.5);
            a.setVelocity(2, 0.03, 0);
            p.getServerWorld().spawnEntity(a);
        }).check(p -> state(p, AbyssLand.VILHA) && taut(p, 0)).photo();
        for (int i = 0; i < AbyssLand.PADS; i++) {
            int k = i;
            if (i > 0) step("bell " + i).ticks(40).server(p -> Memories.trial(p).test("")).check(p -> taut(p, k));
            step("across " + i).ticks(24).each(this::heal, () -> {
            }).server(p -> {
                AbyssLand.Isle s = AbyssLand.pad(k);
                stand(p, s.x() - 1.2, s.top() + 1.1, s.z() + 0.5);
            }).check(p -> k == AbyssLand.PADS - 1 ? Abyss.get(p).has(AbyssLand.VILHA) : state(p, AbyssLand.VILHA));
        }
        won(AbyssLand.VILHA);
        step("the thread is gone").ticks(5).check(p -> {
            int left = 0;
            for (int i = 0; i < AbyssLand.PADS; i++) for (int[] b : AbyssWorks.thread(i)) if (p.getServerWorld().getBlockState(new BlockPos(b[0], b[1], b[2])).isOf(AbyssBlocks.FILM)) left++;
            LOG.info("SMOKE thread left {}", left);
            return left == 0;
        });

        enter(AbyssLand.HLOD);
        step("bait the hammer").ticks(260).each(p -> {
            heal(p);
            int[] q = AbyssWorks.plate(0);
            if (p.age % 10 == 0 && !cracked(p, 0)) stand(p, q[0] + 0.5, AbyssLand.memory(AbyssLand.HLOD).top() + 1.05, q[1] + 0.5);
        }, () -> {
        }).until(p -> cracked(p, 0)).check(p -> state(p, AbyssLand.HLOD) && cracked(p, 0)).photo();
        for (int i = 1; i < AbyssWorks.PLATES; i++) {
            int k = i;
            step("plate " + i).ticks(12).server(p -> {
                heal(p);
                int[] q = AbyssWorks.plate(k);
                stand(p, q[0] + 0.5, AbyssLand.memory(AbyssLand.HLOD).top() + 1.05, q[1] + 0.5);
                Memories.trial(p).test("");
            }).check(p -> cracked(p, k));
        }
        won(AbyssLand.HLOD);
        step("the floor is whole").ticks(5).check(p -> !cracked(p, 0) && !cracked(p, 3));

        enter(AbyssLand.TUR);
        step("they march on the lamp").ticks(190).each(this::heal, () -> {
        }).check(p -> state(p, AbyssLand.TUR)).photo();
        step("four waves").ticks(1500).each(p -> {
            heal(p);
            if (Memories.trial(p) == null || Math.abs(p.age - struck) < 20) return; // тіки гри й сервера не збігаються, тож рахуємо від минулого разу
            struck = p.age;
            Memories.trial(p).test("");
        }, () -> {
        }).until(p -> Memories.state(p).contains("calm") && !Memories.state(p).contains("calm -1")).check(p -> state(p, AbyssLand.TUR));
        step("say enough").ticks(60).server(p -> {
            int[] l = AbyssWorks.lamp();
            stand(p, l[0] - 1.5, l[1] + 0.1, l[2] - 1);
        }).at(5, () -> mc.player.networkHandler.sendChatMessage("Досить")).until(p -> Abyss.get(p).has(AbyssLand.TUR)).check(p -> Abyss.get(p).has(AbyssLand.TUR)).photo();
        won(AbyssLand.TUR);

        step("veres waits for the lord").ticks(30).server(p -> {
            give(p, Path.LORD, false);
            double[] s = AbyssWorks.start(AbyssLand.VERES);
            go(p, s[0], s[1] + 0.2, s[2], 0, 0);
        }).check(p -> Memories.current(p) == -1);
        step("the lord is counted").ticks(5).server(p -> give(p, Path.LORD, true));
        enter(AbyssLand.VERES);
        for (int i = 0; i < 4; i++) stone(i);
        step("the window lights up").ticks(26).server(p -> {
            Memories.trial(p).test("");
            Memories.trial(p).test("light");
        }).at(20, () -> hold("w")).at(26, this::hold).check(p -> true).photo();
        step("she saw").ticks(20).at(1, this::hold).check(p -> {
            LOG.info("SMOKE seen: {}", Memories.state(p));
            return Memories.state(p).contains("count 1 ");
        });
        for (int i = 1; i < AbyssWorks.STONES; i++) stone(i);
        won(AbyssLand.VERES);
        step("all five gifts").ticks(10).check(p -> {
            LOG.info("SMOKE gifts: memories {}, health {}, speed {}", Abyss.get(p).memories, p.getMaxHealth(), p.getMovementSpeed());
            return Abyss.get(p).memories == 31 && p.getMaxHealth() >= 26;
        });
        leaveAbyss();
    }

    private int paces;
    private double along;

    /** Біжить слідом, дивлячись уперед. */
    private void chase(ServerPlayerEntity p) {
        along += 0.24;
        double[] q = AbyssWorks.walk(4 + along), n = AbyssWorks.walk(11 + along);
        p.teleport(p.getServerWorld(), q[0], q[1] + 0.05, q[2], (float) Math.toDegrees(Math.atan2(q[0] - n[0], n[2] - q[2])), 16);
    }

    private void stone(int i) {
        step("stone " + (i + 1)).ticks(8).server(p -> {
            Memories.trial(p).test("");
            int[] s = AbyssWorks.stone(i);
            stand(p, s[0] + 0.5, AbyssWorks.stoneTop(i) + 1.05, s[1] + 0.5);
        }).check(p -> Memories.state(p).contains("count " + (i + 1) + " ") || Abyss.get(p).has(AbyssLand.VERES));
    }

    private static boolean taut(ServerPlayerEntity p, int i) {
        ServerWorld w = p.getServerWorld();
        int n = 0;
        var line = AbyssWorks.thread(i);
        for (int[] b : line) if (!w.getBlockState(new BlockPos(b[0], b[1], b[2])).getCollisionShape(w, new BlockPos(b[0], b[1], b[2])).isEmpty()) n++;
        LOG.info("SMOKE thread {}: {} of {}", i, n, line.size());
        return n > line.size() * 0.9;
    }

    private static boolean cracked(ServerPlayerEntity p, int i) {
        int[] q = AbyssWorks.plate(i);
        return p.getServerWorld().getBlockState(new BlockPos(q[0], AbyssLand.memory(AbyssLand.HLOD).top(), q[1])).isAir();
    }

    /** Кліпи: погоня, дзвони, молот, лампа, лічилка. */
    void pastFilms() {
        ready("past films", ShadowWeapon.BOW, 45, -390.5, 40.5);
        step("down for the films").ticks(60).server(p -> {
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            give(p, Path.LORD, true);
            go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
        });
        for (int i = 0; i < 5; i++) {
            int k = i;
            String clip = "ab-" + NAMES[i];
            enter(i);
            step("reel " + clip + " waits").ticks(new int[]{170, 20, 40, 150, 20}[i]).each(p -> {
                heal(p);
                if (k == AbyssLand.YAR) chase(p);
            }, () -> {
            }).server(p -> {
                AbyssLand.Isle s = AbyssLand.memory(k);
                if (k == AbyssLand.VILHA) {
                    p.teleport(p.getServerWorld(), s.x() + 14.5, s.top() + 2.1, s.z() + 1.5, -96, 1);
                }
                if (k == AbyssLand.HLOD) p.teleport(p.getServerWorld(), s.x() - 12, s.top() + 1.1, s.z() - 6, -60, 6);
                if (k == AbyssLand.TUR) p.teleport(p.getServerWorld(), s.x() - 5.5, s.top() + 1.1, s.z() + 5, -35, 6);
                if (k == AbyssLand.VERES) {
                    int[] h = AbyssWorks.home();
                    p.teleport(p.getServerWorld(), h[0] + 26, AbyssLand.top(s, h[0] + 26, h[2] + 6) + 1.1, h[2] + 6, 105, -2);
                }
            }).client(() -> {
                view(Perspective.FIRST_PERSON);
                mc.options.hudHidden = k != AbyssLand.VERES && k != AbyssLand.TUR;
            });
            step("reel " + clip + " slow").ticks(3).server(p -> p.getServer().getTickManager().setTickRate(4));
            step("reel " + clip).ticks(80).each(p -> {
                heal(p);
                if (k == AbyssLand.YAR) chase(p);
                if (k == AbyssLand.VILHA && p.age % 20 == 0 && Memories.state(p).contains("span -1")) Memories.trial(p).test("");
                if (k == AbyssLand.VERES && p.age % 40 == 0) Memories.trial(p).test("light");
            }, () -> {
            }).reel(clip, 2);
            step("reel " + clip + " over").ticks(12).server(p -> {
                p.getServer().getTickManager().setTickRate(20);
                go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
            }).client(() -> mc.options.hudHidden = false);
        }
        leaveAbyss();
    }
}
