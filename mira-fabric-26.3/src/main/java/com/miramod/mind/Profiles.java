package com.miramod.mind;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Was Mira über den Spieler gelernt hat. Liegt im Weltordner (miramod_profiles.json). */
public final class Profiles {
    public static class Profile {
        public int deaths, blocksBroken, oresBroken, sleeps, netherVisits, endVisits, hitsOnMira, chatsWithMira;
        public long playTicks;
        public Set<String> biomes = new LinkedHashSet<>();
        public List<String> lastDeaths = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<UUID, Profile> MAP = new HashMap<>();
    private static Path file;

    public static Profile of(UUID id) { return MAP.computeIfAbsent(id, k -> new Profile()); }

    public static void load(MinecraftServer server) {
        MAP.clear();
        file = server.getWorldPath(LevelResource.ROOT).resolve("miramod_profiles.json");
        try {
            if (Files.exists(file)) {
                Type t = new TypeToken<Map<String, Profile>>() {}.getType();
                Map<String, Profile> m = GSON.fromJson(Files.readString(file), t);
                if (m != null) m.forEach((k, v) -> MAP.put(UUID.fromString(k), v));
            }
        } catch (Exception e) {
            System.err.println("[Mira] Profile konnten nicht geladen werden: " + e);
        }
    }

    public static void save() {
        if (file == null) return;
        try {
            Map<String, Profile> out = new HashMap<>();
            MAP.forEach((k, v) -> out.put(k.toString(), v));
            Files.writeString(file, GSON.toJson(out));
        } catch (Exception e) {
            System.err.println("[Mira] Profile konnten nicht gespeichert werden: " + e);
        }
    }

    public static String json(UUID id) { return GSON.toJson(of(id)); }
}
