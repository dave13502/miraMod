package com.miramod.client;

import com.miramod.MiraEntity;
import com.miramod.MiraMod;
import com.miramod.mind.MiraConfig;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

/** Normales Spieler-Aussehen: einfach eine 64x64-Skin-PNG austauschen. */
public class MiraRenderer extends HumanoidMobRenderer<MiraEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(MiraMod.MOD_ID, "textures/entity/mira.png");

    public MiraRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(MiraConfig.get().slimArms ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) { return TEXTURE; }
}
