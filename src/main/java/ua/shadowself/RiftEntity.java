package ua.shadowself;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Розлом тіні: рвана рана в повітрі, з якої хвилями виходять чужі тіні.
 * Чекає, поки господар підійде; переможені хвилі закривають його й лишають ядра.
 */
public class RiftEntity extends Entity {
    private static final TrackedData<Integer> WAVE = DataTracker.registerData(RiftEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> CLOSING = DataTracker.registerData(RiftEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Глибокий розлом: темніший, довший, із серцем усередині. */
    private static final TrackedData<Boolean> DEEP = DataTracker.registerData(RiftEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    public static final int CLOSE = 34;

    private final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.shadowself.rift"), BossBar.Color.GREEN, BossBar.Style.PROGRESS);
    private final List<RiftShade> shades = new ArrayList<>();
    private final List<RiftShade.Kind> coming = new ArrayList<>();
    private UUID owner;
    private int level = 1, waves = 2, pause, far, next;
    private boolean called;
    private float total = 1;
    /** На клієнті - скільки триває закриття й мить останньої хвилі. */
    public int closing, pulse = 100;
    private int seenWave;

    public RiftEntity(EntityType<? extends RiftEntity> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    public static RiftEntity tear(ServerPlayerEntity p, ShadowData d, Vec3d at, boolean called) {
        ServerWorld w = p.getServerWorld();
        RiftEntity r = new RiftEntity(ModEntities.RIFT, w);
        r.owner = p.getUuid();
        r.level = d.level;
        r.waves = d.level < 15 ? 2 : d.level < 32 ? 3 : 4;
        if (d.level >= ShadowData.LV_DEEP) {
            r.dataTracker.set(DEEP, true);
            r.waves = 5;
            r.bar.setColor(BossBar.Color.BLUE);
        }
        r.called = called;
        Vec3d face = p.getPos().subtract(at);
        r.refreshPositionAndAngles(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-face.x, face.z)), 0);
        w.spawnEntity(r);
        r.tell(p, 0);
        return r;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(WAVE, 0);
        b.add(CLOSING, false);
        b.add(DEEP, false);
    }

    public int wave() {
        return dataTracker.get(WAVE);
    }

    public boolean isDeep() {
        return dataTracker.get(DEEP);
    }

    public boolean isClosing() {
        return dataTracker.get(CLOSING);
    }

    private void tell(ServerPlayerEntity p, int wave) {
        ServerPlayNetworking.send(p, new Net.Rift(getBlockPos(), wave));
    }

    private ServerPlayerEntity master() {
        return getServer() == null || owner == null ? null : getServer().getPlayerManager().getPlayer(owner);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            if (isClosing()) closing++;
            pulse++;
            if (seenWave != wave()) {
                seenWave = wave();
                pulse = 0;
            }
            if (age % 3 == 0) getWorld().addParticle(ModParticles.WISP, getX() + (random.nextDouble() - 0.5) * 1.6, getY() + random.nextDouble() * 3, getZ() + (random.nextDouble() - 0.5) * 1.6, 0, 0.03, 0);
            return;
        }
        if (isClosing()) {
            if (++closing > CLOSE) discard();
            return;
        }
        ServerPlayerEntity p = master();
        if (p == null || p.getWorld() != getWorld()) {
            vanish();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        ShadowData d = ShadowData.get(p);
        if (w.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) { // на мирній тіні зникають самі, це не перемога
            lose(p, d, "rift_lost");
            return;
        }
        double away = p.squaredDistanceTo(this);
        if (age % 70 == 0) w.playSound(null, getX(), getY() + 1.5, getZ(), ModSounds.RIFT, net.minecraft.sound.SoundCategory.HOSTILE, 0.5f, 1.2f);
        if (wave() == 0) { // чекає
            if (away > 120 * 120) vanish();
            else if (!called && !Rifts.night(w)) lose(p, d, "rift_dawn");
            else if (age > 30 && away < 15 * 15 && p.isAlive() && !p.isSpectator()) {
                d.riftDay = Rifts.day(w);
                advance(p);
            }
            return;
        }
        // Хто впав або втік, той втратив цей розлом
        far = !p.isAlive() || away > 56 * 56 ? far + 1 : 0;
        if (far > (p.isAlive() ? 200 : 20)) {
            lose(p, d, "rift_lost");
            return;
        }
        if (!coming.isEmpty() && --next <= 0) {
            next = 9;
            RiftShade.Kind who = coming.remove(0);
            shades.add(RiftShade.step(this, w, who, level));
            Lore.meet(p, who);
        }
        shades.removeIf(Entity::isRemoved);
        float left = 0;
        for (RiftShade s : shades) if (s.isAlive()) left += s.getHealth();
        for (RiftShade.Kind k : coming) left += k.health(level);
        bar.setPercent(Math.max(0, Math.min(1, left / total)));
        if (!coming.isEmpty() || left > 0) return;
        if (pause == 0 && wave() < waves) ShadowLogic.say(p, "rift_wave_done");
        if (++pause < 50) return;
        pause = 0;
        if (wave() >= waves) win(p, d, w);
        else advance(p);
    }

    /** Наступна хвиля. */
    private void advance(ServerPlayerEntity p) {
        int n = wave() + 1;
        dataTracker.set(WAVE, n);
        boolean last = n >= waves;
        int count = Math.min(9, 2 + n + level / 11) - (last ? 1 : 0), brutes = n >= 2 ? 1 + level / 26 : level >= 24 ? 1 : 0, archers = level >= 8 || n >= 2 ? 1 + level / 22 : 0;
        for (int i = 0; i < count; i++) coming.add(i < archers ? RiftShade.Kind.ARCHER : i < archers + brutes ? RiftShade.Kind.BRUTE : RiftShade.Kind.STALKER);
        java.util.Collections.reverse(coming); // першими вибігають швидкі
        if (last || isDeep() && n == waves - 1) coming.add(RiftShade.Kind.GUARDIAN);
        if (last && isDeep()) coming.add(RiftShade.Kind.GUARDIAN);
        total = 0.01f;
        for (RiftShade.Kind k : coming) total += k.health(level);
        next = 12;
        bar.setName(Text.translatable("entity.shadowself.rift_wave", n, waves));
        bar.setPercent(1);
        bar.addPlayer(p);
        tell(p, n);
        p.sendMessage(Text.translatable(last ? "msg.shadowself.rift_last" : "msg.shadowself.rift_wave", n, waves).withColor(ShadowSelf.TEAL), true);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos(), 7, 2, 18));
        getWorld().playSound(null, getX(), getY() + 1.5, getZ(), ModSounds.RIFT, net.minecraft.sound.SoundCategory.HOSTILE, 1.2f, last ? 0.6f : 0.95f);
    }

    private void win(ServerPlayerEntity p, ShadowData d, ServerWorld w) {
        d.rifts++;
        int cores = level < 15 ? 1 : level < 32 ? 2 : 3;
        drop(w, ModItems.CORE, cores);
        if (isDeep()) {
            drop(w, ModItems.HEART, 1);
            Path.done(p, Path.HEART);
        }
        drop(w, ModItems.ESSENCE, 2 + waves);
        if (random.nextFloat() < 0.35f) drop(w, ModItems.DARK_MATTER, 1);
        if (random.nextFloat() < 0.5f) drop(w, ModItems.PAGE, 1);
        d.energy = d.maxEnergy();
        ShadowLogic.addXp(p, d, 40 + level * 4);
        Commune.warm(p, "rift", 8, Text.empty());
        p.sendMessage(Text.translatable("msg.shadowself.rift_won", cores).withColor(ShadowSelf.TEAL), false);
        ShadowLogic.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_BURST, getPos().add(0, 1.4, 0), 6, 2, 16));
        close(p, d);
    }

    private void drop(ServerWorld w, Item item, int count) {
        for (int i = 0; i < count; i++) {
            net.minecraft.entity.ItemEntity e = new net.minecraft.entity.ItemEntity(w, getX(), getY() + 1.4, getZ(), new ItemStack(item), (random.nextDouble() - 0.5) * 0.35, 0.3, (random.nextDouble() - 0.5) * 0.35);
            e.setToDefaultPickupDelay();
            w.spawnEntity(e);
        }
    }

    private void lose(ServerPlayerEntity p, ShadowData d, String why) {
        d.riftDay = Rifts.day((ServerWorld) getWorld());
        p.sendMessage(Text.translatable("msg.shadowself." + why).formatted(Formatting.GRAY), false);
        close(p, d);
    }

    private void close(ServerPlayerEntity p, ShadowData d) {
        for (RiftShade s : shades) s.vanish();
        shades.clear();
        coming.clear();
        bar.clearPlayers();
        dataTracker.set(CLOSING, true);
        d.rift = null;
        tell(p, -1);
        ShadowLogic.sound(this, ModSounds.FLOW_OUT, 0.5f);
    }

    /** Зникнути одразу: гравець вийшов або вже в іншому світі. */
    public void vanish() {
        for (RiftShade s : shades) s.discard();
        shades.clear();
        bar.clearPlayers();
        ServerPlayerEntity p = master();
        if (p != null) {
            ShadowData d = ShadowData.get(p);
            if (d.rift == this) d.rift = null;
            if (!p.isDisconnected()) tell(p, -1);
        }
        discard();
    }

    /** Відійшов, помер або телепортувався далеко: смужка не має залипати на екрані. */
    @Override
    public void onStoppedTrackingBy(net.minecraft.server.network.ServerPlayerEntity p) {
        super.onStoppedTrackingBy(p);
        bar.removePlayer(p);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.clearPlayers();
        if (!getWorld().isClient) for (RiftShade s : shades) if (!s.isRemoved()) s.discard();
    }

    @Override
    public boolean damage(net.minecraft.entity.damage.DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
