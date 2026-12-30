package ua.shadowself.mixin;

import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerEntity.class)
public interface PlayerSleepAccessor {
    @Accessor("sleepTimer")
    void shadowself$sleepTimer(int ticks);
}
