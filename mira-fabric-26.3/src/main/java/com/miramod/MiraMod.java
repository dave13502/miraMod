package com.miramod;

import com.miramod.mind.MiraBrain;
import com.miramod.mind.MiraConfig;
import com.miramod.mind.Observer;
import com.miramod.mind.Profiles;
import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public class MiraMod implements ModInitializer {
    public static final String MOD_ID = "miramod";

    public static final ResourceKey<EntityType<?>> MIRA_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "mira"));

    public static final EntityType<MiraEntity> MIRA = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, MIRA_KEY,
            EntityType.Builder.of(MiraEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .build(MIRA_KEY));

    @Override
    public void onInitialize() {
        MiraConfig.load();
        FabricDefaultAttributeRegistry.register(MIRA, MiraEntity.createAttributes());
        Observer.register();

        // Profile laden/speichern
        ServerLifecycleEvents.SERVER_STARTED.register(Profiles::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> Profiles.save());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            MiraBrain.tick(server);
            if (server.getTickCount() % (20 * 300) == 0) Profiles.save(); // alle 5 Minuten
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                Observer.event(handler.getPlayer().getUUID(), "betrat die Welt", false));

        // Normale Chatnachrichten gehen an Mira (solange sie in deiner Welt existiert)
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
                MiraBrain.onChat(sender, message.signedContent()));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("mira")
                .then(Commands.literal("spawn").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    ServerLevel level = ctx.getSource().getLevel();
                    MiraEntity mira = MIRA.create(level, EntitySpawnReason.COMMAND);
                    if (mira == null) return 0;
                    mira.setPos(player.getX() + 1.5, player.getY(), player.getZ());
                    mira.setOwner(player.getUUID());
                    level.addFreshEntity(mira);
                    ctx.getSource().sendSuccess(() -> Component.literal("Mira ist da."), false);
                    return Command.SINGLE_SUCCESS;
                }))
                // Transparenz: zeigt, was Mira über dich gespeichert hat
                .then(Commands.literal("profile").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    String json = Profiles.json(player.getUUID());
                    ctx.getSource().sendSuccess(() -> Component.literal(json), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("status").executes(ctx -> {
                    MiraConfig c = MiraConfig.get();
                    String msg = "Modell: " + c.model + " | URL: " + c.baseUrl + " | API-Key: " + (c.key().isBlank() ? "FEHLT" : "gesetzt");
                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return Command.SINGLE_SUCCESS;
                }))));
    }
}
