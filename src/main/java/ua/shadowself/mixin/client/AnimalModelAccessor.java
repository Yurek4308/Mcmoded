package ua.shadowself.mixin.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.AnimalModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Де в моделі голова: щоб очі тіні світилися саме там. */
@Mixin(AnimalModel.class)
public interface AnimalModelAccessor {
    @Invoker("getHeadParts")
    Iterable<ModelPart> shadowself$head();

    @Accessor("headScaled")
    boolean shadowself$scaled();

    @Accessor("invertedChildHeadScale")
    float shadowself$small();

    @Accessor("childHeadYOffset")
    float shadowself$up();

    @Accessor("childHeadZOffset")
    float shadowself$ahead();
}
