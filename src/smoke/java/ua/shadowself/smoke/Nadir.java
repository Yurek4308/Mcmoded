package ua.shadowself.smoke;

import net.minecraft.client.option.Perspective;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssLand;
import ua.shadowself.Depths;
import ua.shadowself.FirstLight;
import ua.shadowself.Lore;
import ua.shadowself.Path;
import ua.shadowself.ShadowWeapon;

/** Дно: велике озеро, бій із Першою, сховок від спалаху, тиша після нього й дар. */
public class Nadir extends Past {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private float before, low = 99;
    private volatile boolean gasped;

    private static FirstLight she() {
        return Depths.she();
    }

    private void put(ServerPlayerEntity p, double x, double z) {
        p.teleport(p.getServerWorld(), x, AbyssLand.FLOOR + 0.05, z, p.getYaw(), p.getPitch());
        p.setVelocity(Vec3d.ZERO);
    }

    /** Гравець за стовпом номер i, якщо дивитися зсередини купола. */
    private void hide(ServerPlayerEntity p, int i) {
        Vec3d c = Depths.pillar(i), away = c.subtract(she().getX(), 0, she().getZ()).multiply(1, 0, 1).normalize();
        put(p, c.x + away.x * 3, c.z + away.z * 3);
    }

    private void down() {
        ready("bottom", ShadowWeapon.SWORD, 50, -390.5, 70.5);
        step("down to the great pool").ticks(60).server(p -> {
            Lore.get(p).said = -1;
            Lore.get(p).more = -1;
            Abyss.get(p).memories = 31;
            Abyss.get(p).bottom = 0;
            give(p, Path.LORD, true);
            go(p, 0.5, AbyssLand.DOCK + 1, 12.5, 180, 0);
        }).check(Abyss::within);
        step("it lets us in").ticks(260).server(p -> go(p, 0.5, AbyssLand.DOCK + 1, 2.5, 180, 0)).client(() -> view(Perspective.FIRST_PERSON)).until(p -> Depths.inside(p) && p.isOnGround() && p.getY() < AbyssLand.FLOOR + 1).check(p -> {
            LOG.info("SMOKE bottom: at {}, she {}", p.getPos(), she());
            return Depths.inside(p) && she() != null && p.getHealth() > 18;
        }).photo();
    }

    void nadir() {
        down();
        step("she wakes").ticks(90).server(p -> put(p, 0.5, 11.5)).check(p -> she().phase() == 1).photo();
        step("a blow too strong").ticks(5).server(p -> {
            she().wound(0.68f);
            for (int i = 0; i < 3; i++) she().damage(p.getDamageSources().playerAttack(p), 9999);
        }).check(p -> {
            LOG.info("SMOKE strong blow: {} of {}, phase {}", she().getHealth(), she().getMaxHealth(), she().phase());
            return she().phase() == 1 && she().getHealth() > she().getMaxHealth() * 0.66f;
        });
        for (FirstLight.Trick t : new FirstLight.Trick[]{FirstLight.Trick.RAIN, FirstLight.Trick.FAN, FirstLight.Trick.LANCE, FirstLight.Trick.NOVA, FirstLight.Trick.HALO}) {
            step("trick " + t).ticks(75).server(p -> {
                she().wound(0.9f);
                she().wish(t.name());
                p.setHealth(p.getMaxHealth());
                if (t == FirstLight.Trick.NOVA) put(p, she().getX() + 2, she().getZ());
            }).each(p -> {
                low = Math.min(low, p.getHealth());
                if (p.getHealth() < 24) p.setHealth(p.getMaxHealth());
            }, () -> {
            }).check(p -> {
                LOG.info("SMOKE {}: lowest {} of {}", t, low, p.getMaxHealth());
                low = 99;
                p.setHealth(p.getMaxHealth());
                return p.isAlive() && she() != null;
            }).photo();
        }
        for (int i = 0; i < 6; i++) {
            int at = i;
            step("she strikes in a row " + i).ticks(340).server(p -> {
                she().wound(0.9f);
                p.setHealth(p.getMaxHealth());
                put(p, she().getX() + 6, she().getZ());
                gasped = false;
                she().combo(at);
            }).each(p -> {
                low = Math.min(low, p.getHealth());
                gasped |= she() != null && she().gasps();
                if (p.getHealth() < 24) p.setHealth(p.getMaxHealth());
            }, () -> {
            }).until(p -> gasped).check(p -> {
                LOG.info("SMOKE she in a row {}: gasped {}, lowest {}", at, gasped, low);
                low = 99;
                p.setHealth(p.getMaxHealth());
                return gasped;
            }).photo();
        }
        step("a verdict").ticks(236).server(p -> {
            she().wound(0.9f);
            p.setHealth(p.getMaxHealth());
            she().wish("VERDICT");
        }).each(p -> {
            low = Math.min(low, p.getHealth());
            if (p.getHealth() < 24) p.setHealth(p.getMaxHealth());
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE verdict: lowest {} of {}", low, p.getMaxHealth());
            boolean burned = low < p.getMaxHealth();
            low = 99;
            p.setHealth(p.getMaxHealth());
            return burned && p.isAlive();
        }).photo();
        step("the flash in the open").ticks(190).server(p -> {
            p.setHealth(p.getMaxHealth());
            put(p, 0.5, 14.5);
            she().wish("FLASH");
        }).until(p -> p.getHealth() < p.getMaxHealth() * 0.75f).check(p -> {
            LOG.info("SMOKE open flash: hearts {} of {}", p.getHealth(), p.getMaxHealth());
            return p.getHealth() < p.getMaxHealth() * 0.75f;
        }).photo();
        step("breathe").ticks(30).server(p -> {
            p.extinguish();
            p.setHealth(p.getMaxHealth());
        });
        step("the flash behind a pillar").ticks(108).server(p -> {
            p.setHealth(p.getMaxHealth());
            before = p.getMaxHealth();
            she().wish("FLASH");
        }).each(p -> {
            if (p.age % 6 == 0) hide(p, 1);
            p.extinguish();
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE hidden flash: hearts {} of {}, she {}", p.getHealth(), before, she().doing());
            return p.getHealth() >= before - 1;
        }).photo();
        step("second phase").ticks(80).server(p -> {
            p.setHealth(p.getMaxHealth());
            she().wound(0.6f);
        }).each(p -> {
            if (p.getHealth() < 24) p.setHealth(p.getMaxHealth());
        }, () -> {
        }).check(p -> she().phase() == 2);
        step("beams").ticks(120).server(p -> {
            put(p, 0.5, 13.5);
            she().wish("BEAMS");
        }).each(p -> {
            if (p.getHealth() < 24) p.setHealth(p.getMaxHealth());
        }, () -> {
        }).check(p -> {
            LOG.info("SMOKE beams: rays {}, hearts {}", she().rays(), p.getHealth());
            return true;
        }).photo();
        step("a pillar melts").ticks(130).server(p -> she().wish("FLASH")).each(p -> {
            if (p.age % 6 == 0 && she().windup() > 0) hide(p, 2);
            p.setHealth(p.getMaxHealth());
        }, () -> {
        }).check(p -> {
            int left = 0;
            for (int i = 0; i < Depths.PILLARS; i++) if (Depths.stands(i)) left++;
            BlockPos at = BlockPos.ofFloored(Depths.pillar(2)).up(2);
            LOG.info("SMOKE pillars left {}, the second is {}", left, p.getServerWorld().getBlockState(at));
            return left < Depths.PILLARS;
        });
        step("third phase").ticks(90).server(p -> {
            p.setHealth(p.getMaxHealth());
            she().wound(0.3f);
        }).each(p -> {
            if (p.getHealth() < 24) p.setHealth(p.getMaxHealth());
        }, () -> {
        }).check(p -> she().phase() == 3 && !Depths.stands(0) && !Depths.stands(5));
        step("behind her own shadow").ticks(190).server(p -> {
            put(p, 6, 10);
            she().wish("FLASH");
        }).each(p -> {
            if (she().windup() > 0 && she().windup() < 40 && she().refuge() != null && p.age % 5 == 0) put(p, she().refuge().x, she().refuge().z);
            if (she().windup() > 5) p.setHealth(p.getMaxHealth());
            p.extinguish();
        }, () -> {
        }).until(p -> she().windup() > 0 && she().windup() <= 4 && she().doing() == FirstLight.Trick.FLASH).check(p -> {
            LOG.info("SMOKE refuge {}, me {}", she().refuge(), p.getPos());
            return she().windup() > 0 && she().windup() <= 4;
        }).photo();
        step("the shade held").ticks(12).check(p -> {
            LOG.info("SMOKE held: hearts {} of {}", p.getHealth(), p.getMaxHealth());
            return p.getHealth() > p.getMaxHealth() - 2;
        });
        step("the light runs low").ticks(20).server(p -> {
            she().wound(0.01f);
            she().damage(p.getDamageSources().playerAttack(p), 40);
        }).check(p -> she().phase() == 4 && she().calm() >= 0 && she().getHealth() == 1);
        step("they talk").ticks(300).server(p -> {
            p.setHealth(p.getMaxHealth());
            put(p, 0.5, 7.5);
        }).check(p -> she() != null).photo();
        step("the gift").ticks(160).until(p -> Abyss.get(p).bottom == 1).check(p -> {
            LOG.info("SMOKE bottom done: {}, pages {}, path {}", Abyss.get(p).bottom, Lore.Page.FIRST.in(Lore.get(p).open), Path.FIRST.in(Path.read(p)));
            return Abyss.get(p).bottom == 1 && Lore.Page.FIRST.in(Lore.get(p).open) && Path.FIRST.in(Path.read(p));
        }).photo();
        step("up through the little pool").ticks(80).server(p -> put(p, 0.5, 32.5)).until(p -> p.getY() > AbyssLand.DOCK && p.age % 20 == 0).check(p -> p.getY() > AbyssLand.DOCK);
        leaveAbyss();
        step("down from anywhere").ticks(400).server(p -> {
            act(p, ua.shadowself.Net.FORM);
            p.changeGameMode(GameMode.SURVIVAL);
        }).at(8, () -> hold("c")).at(20, () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new ua.shadowself.Net.Action(ua.shadowself.Net.MEDITATE))).at(26, this::hold).until(p -> Abyss.within(p) && p.isOnGround() && p.getY() < AbyssLand.DOCK + 3).check(p -> {
            LOG.info("SMOKE anywhere: {} at {}", p.getWorld().getRegistryKey().getValue(), p.getPos());
            return Abyss.within(p);
        });
        leaveAbyss();
    }

    private void clip(String name, String trick, float part, int waits, double x, double z, float yaw, float pitch, Runnable during) {
        step("reel " + name + " waits").ticks(waits).server(p -> {
            p.changeGameMode(GameMode.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            if (part > 0) she().wound(part);
            p.teleport(p.getServerWorld(), x, AbyssLand.FLOOR + 0.05, z, yaw, pitch);
        }).each(p -> {
            p.setHealth(p.getMaxHealth());
            p.extinguish();
        }, () -> {
        }).client(() -> {
            view(Perspective.FIRST_PERSON);
            mc.options.hudHidden = false;
        });
        step("reel " + name + " slow").ticks(3).server(p -> {
            if (trick != null) she().wish(trick);
            p.teleport(p.getServerWorld(), x, AbyssLand.FLOOR + 0.05, z, yaw, pitch);
            p.getServer().getTickManager().setTickRate(4);
        });
        step("reel " + name).ticks(110).each(p -> {
            p.setHealth(p.getMaxHealth());
            p.extinguish();
        }, () -> {
        }).at(1, during).reel(name, 1);
        step("reel " + name + " over").ticks(5).server(p -> p.getServer().getTickManager().setTickRate(20)).client(this::hold);
    }

    void nadirFilms() {
        down();
        clip("ab-first-wake", null, 0, 5, 0.5, 11, 180, -2, () -> {
        });
        clip("ab-first-flash", "FLASH", 0.95f, 60, 20, 24, 140, -4, () -> {
        });
        clip("ab-first-beams", "BEAMS", 0.6f, 80, 0.5, 17.5, 180, 2, () -> {
        });
        clip("ab-first-rain", "RAIN", 0.6f, 60, 0.5, 15.5, 180, -4, () -> {
        });
        clip("ab-first-her", "FLASH", 0.3f, 90, 0.5, 19, 180, 0, () -> {
        });
        step("films calm").ticks(270).server(p -> {
            she().wound(0.01f);
            she().damage(p.getDamageSources().playerAttack(p), 40);
            p.teleport(p.getServerWorld(), 0.5, AbyssLand.FLOOR + 0.05, 6.5, 180, 2);
        });
        clip("ab-first-calm", null, 0, 2, 4.5, 5, 140, 4, () -> {
        });
        leaveAbyss();
    }
}
