package com.miramod.mind;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** config/miramod.json – wird beim ersten Start mit Standardwerten angelegt. */
public final class MiraConfig {
    public String baseUrl = "https://api.groq.com/openai/v1";
    public String model = "openai/gpt-oss-120b";
    /** Besser leer lassen und die Umgebungsvariable MIRA_API_KEY setzen. */
    public String apiKey = "";
    /** 0 = Standardwert des Anbieters (nötig bei manchen OpenAI-Modellen). */
    public double temperature = 0.9;
    /** true = schlanke Arme (Alex-Modell), false = breite Arme (Steve). Änderung braucht Neustart. */
    public boolean slimArms = false;
    public int timeoutSeconds = 20;
    public int minSecondsBetweenCalls = 8;
    public int unpromptedMinutes = 6;
    public int manifestCooldownSeconds = 60;
    public boolean allowSounds = true;
    public boolean allowSigns = true;
    public boolean allowTamper = true;
    public int maxSigns = 6;
    public String language = "Deutsch";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static MiraConfig instance;

    public static MiraConfig get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("miramod.json");
        try {
            if (Files.exists(p)) {
                instance = GSON.fromJson(Files.readString(p), MiraConfig.class);
            }
            if (instance == null) {
                instance = new MiraConfig();
                Files.writeString(p, GSON.toJson(instance));
            }
        } catch (Exception e) {
            System.err.println("[Mira] Config konnte nicht gelesen werden: " + e);
            instance = new MiraConfig();
        }
    }

    public String key() {
        if (apiKey != null && !apiKey.isBlank()) return apiKey.trim();
        String env = System.getenv("MIRA_API_KEY");
        return env == null ? "" : env.trim();
    }
}
