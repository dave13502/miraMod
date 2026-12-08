package com.miramod.client;

import com.miramod.MiraMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class MiraClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(MiraMod.MIRA, MiraRenderer::new);
    }
}
