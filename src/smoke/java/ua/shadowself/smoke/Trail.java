package ua.shadowself.smoke;

import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.RiftEntity;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.client.Guide;
import ua.shadowself.client.ShadowScreen;

/** Шлях тіні з підказками та живі калюжі. */
public class Trail extends Foes {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");
    private static final double SPOT = -260.5;

    private static void forget(ServerPlayerEntity p) {
        for (Path s : Path.values()) {
            AdvancementEntry e = s.entry(p);
            if (e != null) p.getAdvancementTracker().revokeCriterion(e, "done");
        }
        ShadowData d = data(p);
        d.level = 1;
        d.xp = d.rifts = d.combos = d.awakened = 0;
        d.tamed = false;
        d.charges = 0;
        d.absorbed = "";
        d.path = 0;
        Path.join(p, d);
    }

    void trail() {
        ready("trail", ShadowWeapon.DAGGER, 1, SPOT, 0.5);
        step("every step exists").check(p -> {
            for (Path s : Path.values()) if (s.entry(p) == null) {
                LOG.warn("SMOKE no advancement for {}", s);
                return false;
            }
            return true;
        }).clientCheck(() -> {
            for (Path s : Path.values()) if (!I18n.hasTranslation("path.shadowself." + s.id()) || !I18n.hasTranslation("path.shadowself." + s.id() + ".tip")) return false;
            return true;
        });
        step("a veteran's hint").ticks(130).server(p -> {
            forget(p);
            data(p).level = 50;
            Path.join(p, data(p));
            for (Path s : Path.values()) if (s != Path.ECLIPSE && s != Path.CANDLE && s != Path.FAIR && s != Path.CURIOS) p.getAdvancementTracker().grantCriterion(s.entry(p), "done");
        }).clientCheck(() -> {
            LOG.info("SMOKE veteran hint {}", Guide.current());
            return Guide.current() == Path.CANDLE; // сонце не чорне й день не сьомий: лишається те, що можна зробити зараз
        });
        step("a new shadow").ticks(40).server(p -> {
            act(p, Net.WEAPON_LAST);
            forget(p);
        }).client(() -> view(Perspective.FIRST_PERSON)).check(p -> {
            LOG.info("SMOKE new path {}", Long.toBinaryString(Path.read(p)));
            return Path.read(p) == 1;
        }).clientCheck(() -> {
            LOG.info("SMOKE hint {}, shown {}", Guide.current(), Guide.shown());
            return Guide.current() == Path.SCOUT && Guide.shown();
        }).photo();
        step("first scout").ticks(60).client(() -> press(GLFW.GLFW_KEY_Z)).check(p -> Path.SCOUT.in(Path.read(p)) && data(p).xp > 0).clientCheck(() -> Guide.isDone(Path.SCOUT) && Guide.current() == Path.FIND).photo();
        step("weapon and special").ticks(30).server(p -> {
            data(p).energy = 100;
            act(p, Net.WEAPON + ShadowWeapon.DAGGER.ordinal());
        }).client(() -> mc.player.setPitch(40)).at(12, () -> hold("u")).at(14, this::hold).at(20, () -> press(GLFW.GLFW_KEY_LEFT_ALT))
                .check(p -> {
                    LOG.info("SMOKE path {}", Long.toBinaryString(Path.read(p)));
                    return Path.WEAPON.in(Path.read(p)) && Path.SPECIAL.in(Path.read(p)) && Path.MOVE.in(Path.read(p));
                });
        step("roll is over").ticks(20);
        step("sit for a while").ticks(20).server(p -> {
            p.setInvulnerable(true); // спрага сусіднього мода не має зганяти з місця
            act(p, Net.MEDITATE);
        }).check(p -> {
            p.setInvulnerable(false);
            return Path.MEDITATE.in(Path.read(p));
        });
        step("the path in the menu").ticks(20).client(() -> {
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_7, 0, 0);
        }).clientCheck(() -> mc.currentScreen instanceof ShadowScreen).photo();
        step("hints off").ticks(4).client(() -> Guide.click(mc.textRenderer, mc.currentScreen.width / 2.0, mc.currentScreen.height - 44, mc.currentScreen.width, mc.currentScreen.height)).clientCheck(() -> !Guide.shown());
        step("hints on").ticks(4).client(() -> Guide.click(mc.textRenderer, mc.currentScreen.width / 2.0, mc.currentScreen.height - 44, mc.currentScreen.width, mc.currentScreen.height)).clientCheck(Guide::shown);
        step("a veteran comes back").ticks(20).client(() -> mc.setScreen(null)).server(p -> {
            forget(p);
            for (Path s : Path.values()) if (s.entry(p) != null) p.getAdvancementTracker().revokeCriterion(s.entry(p), "done");
            data(p).path = 0;
            data(p).level = 22;
            data(p).rifts = 2;
            Path.join(p, data(p));
        }).check(p -> {
            long done = Path.read(p);
            LOG.info("SMOKE veteran path {}", Long.toBinaryString(done));
            return Path.FORM.in(done) && Path.STEED.in(done) && Path.RIFT.in(done) && Path.PREDATOR.in(done) && !Path.REBEL.in(done) && !Path.AWAKEN.in(done) && !Path.SHIELD.in(done);
        });
        step("the path halfway").ticks(20).client(() -> {
            mc.setScreen(new ShadowScreen());
            mc.currentScreen.keyPressed(GLFW.GLFW_KEY_7, 0, 0);
        }).photo();
        step("achievements").ticks(20).client(() -> {
            var handler = mc.player.networkHandler.getAdvancementHandler();
            mc.setScreen(new AdvancementsScreen(handler) {
                @Override
                public boolean shouldPause() { // на паузі сервер стоїть, а перевірка чекає на нього
                    return false;
                }
            });
            handler.selectTab(handler.get(ua.shadowself.ShadowSelf.id("path/awake")), true);
        }).photo();
        step("trail ends").ticks(5).client(() -> mc.setScreen(null)).server(p -> {
            data(p).level = 24;
            data(p).tamed = true;
        });
    }

    /** Живі калюжі: під формою тіні, в медитації, у калюжі, що повзе, і під розломом. */
    void poolFilms() {
        String clip = "pl-form";
        scene(clip, ShadowWeapon.SWORD, 24, SPOT, 0.5, 0, 40, 26, 4.2f, 0.4f);
        step("reel " + clip).ticks(60).reel(clip, 2).server(p -> act(p, Net.FORM)).at(24, () -> hold("w")).at(40, () -> hold("d")).at(52, this::hold);
        cut(clip);
        clip = "pl-calm";
        scene(clip, ShadowWeapon.SWORD, 24, SPOT, 0.5, 0, 30, 24, 4, 0.4f);
        step("reel " + clip).ticks(70).reel(clip, 2).server(p -> act(p, Net.MEDITATE));
        cut(clip);
        clip = "pl-crawl";
        scene(clip, ShadowWeapon.SWORD, 24, SPOT, 0.5, 0, 45, 24, 3.6f, 0.2f);
        step("reel " + clip).ticks(66).reel(clip, 2).server(p -> act(p, Net.FORM)).at(12, () -> hold("c")).at(24, () -> hold("cw")).at(46, () -> hold("cd")).at(56, () -> hold("c")).at(62, this::hold);
        cut(clip);
        clip = "pl-rift";
        scene(clip, ShadowWeapon.SWORD, 24, SPOT, 0.5, 0, 24, 18, 7.5f, 0.8f);
        step("reel " + clip).ticks(110).reel(clip, 2).server(p -> {
            p.getServerWorld().setTimeOfDay(15000);
            RiftEntity.tear(p, data(p), new Vec3d(SPOT, GROUND, 6.5), true);
        });
        cut(clip);
        step("rift gone").ticks(5).server(p -> {
            p.getServerWorld().getEntitiesByClass(Entity.class, p.getBoundingBox().expand(60), e -> e instanceof RiftEntity || e instanceof ua.shadowself.RiftShade).forEach(Entity::discard);
            data(p).rift = null;
            p.getServerWorld().setTimeOfDay(5000);
        });
    }
}
