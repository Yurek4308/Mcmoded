package ua.shadowself.client;

import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowSelf;

/** Тінь виглядає як чорний силует гравця. */
public class ShadowEntityRenderer extends BipedEntityRenderer<ShadowEntity, PlayerEntityModel<ShadowEntity>> {
    public static final Identifier SILHOUETTE = ShadowSelf.id("textures/entity/silhouette.png");

    public ShadowEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0);
    }

    @Override
    public Identifier getTexture(ShadowEntity entity) {
        return SILHOUETTE;
    }
}
