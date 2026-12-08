package com.miramod.mind;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Liest den Spielzustand (nur lesend!) und führt ein kurzes Ereignisprotokoll. */
public final class Observer {
    private static final Map<UUID, Deque<String>> EVENTS = new ConcurrentHashMap<>();
    private static final Set<UUID> NOTABLE = ConcurrentHashMap.newKeySet();

    public static void event(UUID id, String text, boolean notable) {
        Deque<String> q = EVENTS.computeIfAbsent(id, k -> new ArrayDeque<>());
        synchronized (q) {
            q.addLast(text);
            while (q.size() > 20) q.removeFirst();
        }
        if (notable) NOTABLE.add(id);
    }

    public static boolean consumeNotable(UUID id) { return NOTABLE.remove(id); }

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer sp)) return;
            Profiles.Profile pr = Profiles.of(sp.getUUID());
            pr.blocksBroken++;
            String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if (name.endsWith("_ore") || name.equals("ancient_debris")) {
                pr.oresBroken++;
                event(sp.getUUID(), "baute " + name + " ab", name.contains("diamond") || name.contains("debris"));
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer sp) {
                Profiles.Profile pr = Profiles.of(sp.getUUID());
                pr.deaths++;
                pr.lastDeaths.add(source.getMsgId());
                while (pr.lastDeaths.size() > 5) pr.lastDeaths.remove(0);
                event(sp.getUUID(), "starb (" + source.getMsgId() + ")", true);
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            Profiles.Profile pr = Profiles.of(player.getUUID());
            if (destination.dimension() == Level.NETHER) { pr.netherVisits++; event(player.getUUID(), "betrat den Nether", true); }
            else if (destination.dimension() == Level.END) { pr.endVisits++; event(player.getUUID(), "betrat das Ende", true); }
            else event(player.getUUID(), "kehrte in die Oberwelt zurück", false);
        });
        EntitySleepEvents.START_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer sp) {
                Profiles.of(sp.getUUID()).sleeps++;
                event(sp.getUUID(), "legte sich schlafen", false);
            }
        });
    }

    public static String biome(ServerPlayer p) {
        return ((ServerLevel) p.level()).getBiome(p.blockPosition()).getRegisteredName();
    }

    public static String dimension(ServerPlayer p) {
        Level l = p.level();
        if (l.dimension() == Level.NETHER) return "nether";
        if (l.dimension() == Level.END) return "end";
        if (l.dimension() == Level.OVERWORLD) return "overworld";
        return "other";
    }

    /** Aktueller Zustand als kompaktes JSON für die KI. */
    public static JsonObject snapshot(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        JsonObject o = new JsonObject();
        o.addProperty("x", p.getBlockX());
        o.addProperty("y", p.getBlockY());
        o.addProperty("z", p.getBlockZ());
        o.addProperty("dimension", dimension(p));
        o.addProperty("biome", biome(p));
        o.addProperty("night", level.isDarkOutside());
        o.addProperty("light_level", level.getMaxLocalRawBrightness(p.blockPosition()));
        o.addProperty("health", Math.round(p.getHealth()));
        o.addProperty("food", p.getFoodData().getFoodLevel());
        o.addProperty("armor", p.getArmorValue());
        ItemStack hand = p.getMainHandItem();
        o.addProperty("main_hand", hand.isEmpty() ? "nichts" : BuiltInRegistries.ITEM.getKey(hand.getItem()).getPath());

        Map<String, Integer> inv = new HashMap<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty()) inv.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), s.getCount(), Integer::sum);
        }
        JsonObject invJson = new JsonObject();
        inv.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(25)
                .forEach(e -> invJson.addProperty(e.getKey(), e.getValue()));
        o.add("inventory", invJson);

        Map<String, Integer> mobs = new HashMap<>();
        for (Monster m : level.getEntitiesOfClass(Monster.class, p.getBoundingBox().inflate(16), e -> true)) {
            mobs.merge(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath(), 1, Integer::sum);
        }
        JsonObject mobJson = new JsonObject();
        mobs.forEach(mobJson::addProperty);
        o.add("hostile_mobs_nearby", mobJson);
        return o;
    }

    public static JsonArray recentEvents(UUID id) {
        JsonArray a = new JsonArray();
        Deque<String> q = EVENTS.get(id);
        if (q != null) synchronized (q) { q.forEach(a::add); }
        return a;
    }
}
