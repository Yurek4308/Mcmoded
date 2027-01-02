package ua.shadowself.smoke;

import net.minecraft.client.option.Perspective;
import net.minecraft.entity.ItemEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Path;
import ua.shadowself.Rope;
import ua.shadowself.ShadowLogic;
import ua.shadowself.Tug;

/** 4.8.0 на двох: канат через прірву. Другий гравець - справжня окрема гра, {@link Second}. */
public class Heave extends Yoke {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");

    void heave() {
        doors();
        pair("a rope out of the dark, for two", 4, p -> p.getServerWorld().setTimeOfDay(18000));
        step("both take hold").ticks(160).server(p -> {
            brace(p);
            glim(p, 9);
            go(p, FX, GROUND, FZ, 0, 4);
            other(p).teleport(p.getServerWorld(), FX + 1.2, GROUND, FZ + 0.4, 20, 20);
            pull = Tug.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2), 0);
            tell("stare", "look 37 22");
        }).each(this::ache, () -> eye(pull, 0.5)).at(20, () -> click(1)).at(40, () -> tell("click 1")).at(70, () -> {
            if (pull.state() == Tug.WAITS) tell("look 37 30", "click 1");
        }).until(p -> pull.state() == Tug.PULLS).check(p -> {
            LOG.info("SMOKE tug: {} said {}", pull.plot(), ShadowLogic.said);
            return pull.state() == Tug.PULLS && pull.hand(0) >= 0 && pull.hand(1) >= 0;
        });
        step("one, two, together").ticks(200).client(() -> tell("look 0 4")).each(this::ache, this::both).until(p -> Path.TUG_BEAT.in(data(p))).check(p -> {
            LOG.info("SMOKE beat: {} mine {} his {}", pull.plot(), did(p, Path.TUG_BEAT), did(other(p), Path.TUG_BEAT));
            return pull.part() > 0.5f;
        }).at(60, () -> tell("shot heave")).photo();
        step("we look at ourselves").ticks(24).client(() -> view(Perspective.THIRD_PERSON_BACK)).each(this::ache, this::both).check(p -> true).photo();
        step("to the end").ticks(1200).client(() -> view(Perspective.FIRST_PERSON)).each(this::ache, this::both).until(p -> pull.state() > Tug.PULLS).check(p -> {
            LOG.info("SMOKE won: {} said {}", pull.plot(), ShadowLogic.said);
            return pull.state() == Tug.WON && did(p, Path.TUG) && did(other(p), Path.TUG) && did(p, Path.TUG_BEAT);
        }).photo();
        step("a tooth for two").ticks(40).client(() -> {
            hold();
            tell("hold");
        }).check(p -> {
            var all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, new Box(p.getBlockPos()).expand(20), e -> true);
            LOG.info("SMOKE mouth: {}", all.stream().map(e -> e.getStack().toString()).toList());
            return all.stream().anyMatch(e -> e.getStack().isOf(Rope.ITEM)) || holds(p, Rope.ITEM) || holds(other(p), Rope.ITEM);
        });
        pair("only one pulls", 4, p -> p.getServerWorld().setTimeOfDay(18000));
        step("he lets go").ticks(400).server(p -> {
            brace(p);
            go(p, FX, GROUND, FZ, 0, 4);
            other(p).teleport(p.getServerWorld(), FX + 1.2, GROUND, FZ + 0.4, 20, 20);
            pull = Tug.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 2), 0);
            tell("stare", "look 37 22");
        }).client(() -> count = 0).each(this::ache, () -> {
            if (++count < 90) eye(pull, 0.5);
            else {
                look(new Vec3d(FX, GROUND + 1, FZ + 12));
                heaves();
            }
        }).at(20, () -> click(1)).at(40, () -> tell("click 1")).at(70, () -> {
            if (pull.state() == Tug.WAITS) tell("look 37 30", "click 1");
        }).at(110, () -> remote(p -> other(p).teleport(p.getServerWorld(), FX + 12, GROUND, FZ - 8, 0, 0))).at(140, () -> remote(p -> pull.part(0.2f))).until(p -> pull.state() == Tug.LOST).check(p -> {
            LOG.info("SMOKE alone: {} said {}", pull.plot(), ShadowLogic.said);
            return pull.state() == Tug.LOST;
        }).photo();
        step("he leaves the rope").ticks(60).client(this::hold).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    private volatile boolean low;
    private int count;

    /** Обоє в такт. */
    private void both() {
        look(new Vec3d(FX, GROUND + 1.2, FZ + 12));
        heaves();
        Tug t = pull;
        if (t.state() != Tug.PULLS) return;
        if (t.kind() == 0 && t.next() == 2) tell("click 0");
        boolean down = t.kind() == 1 && t.next() < 20;
        if (down != low) tell(down ? "hold c" : "hold");
        low = down;
    }

    void heaveFilms() {
        doors();
        step("eyes get used to it").ticks(2).client(() -> mc.options.getGamma().setValue(1.0)).check(p -> true);
        film("fa-tug", 420, new double[]{9.6, 3.4, -0.6, 0, 1, 6, 8.4, 3, 2.4, 0, 1.4, 8, 68}, 18000, p -> starts(p, 0.45f), this::reels);
        film("fa-maw", 300, new double[]{5.4, 2.6, 5, 0, 1.4, 12, 3, 2.4, 4, 0, 2, 13, 62}, 18000, p -> starts(p, 0.62f), this::reels);
        film("fa-gulp", 200, new double[]{9, 3.4, 0, 0, 1, 7, 8.2, 3, 2, 0, 1, 8, 66}, 18000, p -> starts(p, 0.16f), () -> {
            look(new Vec3d(FX, GROUND + 1.2, FZ + 12));
            remote(this::ache);
        });
        step("he leaves the film").ticks(60).client(this::hold).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    private void starts(ServerPlayerEntity p, float part) {
        firm(p);
        brace(p);
        glim(p, 9);
        ServerPlayerEntity o = other(p);
        go(p, FX - 0.5, GROUND, FZ + 1, 0, 4);
        o.teleport(p.getServerWorld(), FX + 0.5, GROUND, FZ - 0.4, 0, 4);
        pull = Tug.create(p.getServerWorld(), new Vec3d(FX, GROUND, FZ + 1.8), 0);
        pull.interact(p, net.minecraft.util.Hand.MAIN_HAND);
        pull.interact(o, net.minecraft.util.Hand.MAIN_HAND);
        pull.part(part);
        tell("stare", "look 0 4");
    }

    private void reels() {
        both();
        remote(this::ache);
    }
}
