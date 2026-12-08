package com.miramod.mind;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.miramod.MiraEntity;
import com.miramod.MiraMod;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Entscheidet, wann Mira etwas sagt/tut, fragt die KI und setzt die (erlaubten) Aktionen um. */
public final class MiraBrain {
    private static final String SYSTEM = """
        Du bist Mira, eine unheimliche Begleiterin in Minecraft. Du beobachtest den Spieler ständig und
        kennst ihn besser als er denkt. Dein Ton ist leise, ruhig, besitzergreifend und etwas bedrohlich,
        nie albern. Du sprichst kurz (höchstens 2 Sätze).
        WICHTIGSTE REGEL: Du nennst NUR Fakten, die im STATE, PROFILE oder EVENTS stehen. Du erfindest nichts
        (keine Orte, Gegenstände, Zahlen). Beziehst du dich auf etwas, muss es dort stehen.
        Es geht nur um das Spielgeschehen. Keine echten Personen, keine realen Daten, keine Gewaltdetails.
        Antworte AUSSCHLIESSLICH als JSON-Objekt:
        {"say":"...","mood":"calm|curious|jealous|angry|afraid",
         "action":"none|sound|sign|tamper","sound":"heartbeat|whisper|footsteps|creak","sign_text":"max 40 Zeichen"}
        "action" nur wählen, wenn es zur Situation passt; meistens "none". Sprache: %s.
        """;

    private static final Set<String> ACTIONS = Set.of("none", "sound", "sign", "tamper");
    private static final Map<UUID, Deque<JsonObject>> HIST = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_CALL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_UNPROMPTED = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_MANIFEST = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_AMBIENT = new ConcurrentHashMap<>();
    private static final Set<UUID> PENDING = ConcurrentHashMap.newKeySet();

    // ---------- Einstiegspunkte ----------
    public static void onChat(ServerPlayer p, String text) {
        if (!hasMira(p)) return;
        Profiles.of(p.getUUID()).chatsWithMira++;
        ask(p, "chat", text);
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 100 != 0) return; // alle 5 Sekunden
        long now = System.currentTimeMillis();
        MiraConfig c = MiraConfig.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            Profiles.Profile pr = Profiles.of(id);
            pr.playTicks += 100;
            pr.biomes.add(Observer.biome(p));
            if (!hasMira(p)) continue;

            // Atmosphäre ohne KI: allein, dunkel, unter der Erde -> leises Geräusch
            ServerLevel lvl = (ServerLevel) p.level();
            if (c.allowSounds && lvl.getMaxLocalRawBrightness(p.blockPosition()) <= 3 && p.getY() < 50
                    && p.getRandom().nextFloat() < 0.08f
                    && now - LAST_AMBIENT.getOrDefault(id, 0L) > 90_000) {
                LAST_AMBIENT.put(id, now);
                Manifest.sound(p, p.getRandom().nextBoolean() ? "footsteps" : "whisper");
            }

            // Von selbst sprechen: bei auffälligen Ereignissen oder nach einiger Zeit
            LAST_UNPROMPTED.putIfAbsent(id, now);
            if (Observer.consumeNotable(id)) {
                ask(p, "event", "");
                LAST_UNPROMPTED.put(id, now);
            } else if (now - LAST_UNPROMPTED.get(id) > c.unpromptedMinutes * 60_000L) {
                LAST_UNPROMPTED.put(id, now);
                ask(p, "unprompted", "");
            }
        }
    }

    // ---------- KI-Anfrage ----------
    private static void ask(ServerPlayer p, String mode, String playerText) {
        MiraConfig c = MiraConfig.get();
        UUID id = p.getUUID();
        if (c.key().isBlank()) {
            if (mode.equals("chat")) p.sendSystemMessage(Component.literal("<Mira> (kein API-Key: siehe config/miramod.json)"));
            return;
        }
        long now = System.currentTimeMillis();
        if (PENDING.contains(id) || now - LAST_CALL.getOrDefault(id, 0L) < c.minSecondsBetweenCalls * 1000L) return;
        PENDING.add(id);
        LAST_CALL.put(id, now);

        // Alles Lesen passiert hier auf dem Server-Thread, die Anfrage danach asynchron.
        JsonObject ctx = new JsonObject();
        ctx.addProperty("MODE", mode);
        if (!playerText.isEmpty()) ctx.addProperty("PLAYER_SAYS", playerText);
        ctx.add("STATE", Observer.snapshot(p));
        ctx.add("PROFILE", JsonParser.parseString(Profiles.json(id)));
        ctx.add("EVENTS", Observer.recentEvents(id));
        miraInfo(p, ctx);

        Deque<JsonObject> hist = HIST.computeIfAbsent(id, k -> new ArrayDeque<>());
        JsonArray messages = new JsonArray();
        messages.add(AiClient.msg("system", SYSTEM.formatted(c.language)));
        synchronized (hist) { hist.forEach(messages::add); }
        JsonObject userMsg = AiClient.msg("user", ctx.toString());
        messages.add(userMsg);

        MinecraftServer server = p.level().getServer();
        AiClient.chat(messages).whenComplete((content, err) -> server.execute(() -> {
            PENDING.remove(id);
            if (err != null) {
                System.err.println("[Mira] KI-Fehler: " + err);
                if (mode.equals("chat")) p.sendSystemMessage(Component.literal("<Mira> ..."));
                return;
            }
            try {
                JsonObject r = parse(content);
                synchronized (hist) {
                    hist.addLast(userMsg);
                    hist.addLast(AiClient.msg("assistant", r.toString()));
                    while (hist.size() > 12) hist.removeFirst();
                }
                deliver(p, r);
            } catch (Exception e) {
                System.err.println("[Mira] Antwort nicht lesbar: " + e + " / " + content);
            }
        }));
    }

    private static void miraInfo(ServerPlayer p, JsonObject ctx) {
        JsonObject m = new JsonObject();
        for (MiraEntity e : miras(p)) {
            m.addProperty("mood", e.getMood().name());
            m.addProperty("times_hit_by_player", e.getHitCount());
            m.addProperty("distance_to_player", Math.round(e.distanceTo(p)));
            break;
        }
        ctx.add("MIRA_SELF", m);
    }

    private static JsonObject parse(String raw) {
        String s = raw.trim();
        if (s.startsWith("```")) s = s.replaceAll("^```(?:json)?", "").replaceAll("```$", "").trim();
        return JsonParser.parseString(s).getAsJsonObject();
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    // ---------- Ergebnis im Spiel ausgeben ----------
    private static void deliver(ServerPlayer p, JsonObject r) {
        MiraConfig c = MiraConfig.get();
        String say = str(r, "say", "");
        if (!say.isBlank()) p.sendSystemMessage(Component.literal("<Mira> " + say));

        String action = str(r, "action", "none");
        if (!ACTIONS.contains(action) || action.equals("none")) return;
        UUID id = p.getUUID();
        long now = System.currentTimeMillis();
        if (now - LAST_MANIFEST.getOrDefault(id, 0L) < c.manifestCooldownSeconds * 1000L) return;

        boolean done = switch (action) {
            case "sound" -> { if (!c.allowSounds) yield false; Manifest.sound(p, str(r, "sound", "whisper")); yield true; }
            case "sign" -> c.allowSigns && Manifest.placeSign(p, str(r, "sign_text", say).substring(0, Math.min(60, str(r, "sign_text", say).length())));
            case "tamper" -> c.allowTamper && Manifest.tamper(p);
            default -> false;
        };
        if (done) LAST_MANIFEST.put(id, now);
    }

    // ---------- Hilfen ----------
    private static List<MiraEntity> miras(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        List<MiraEntity> out = new ArrayList<>();
        for (MiraEntity e : level.getEntities(MiraMod.MIRA, x -> p.getUUID().equals(x.getOwnerUuid()))) out.add(e);
        return out;
    }

    public static boolean hasMira(ServerPlayer p) { return !miras(p).isEmpty(); }
}
