package com.miramod.mind;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Ruft einen OpenAI-kompatiblen /chat/completions-Endpunkt auf (Groq, OpenAI, Ollama, ...). */
public final class AiClient {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Gson GSON = new Gson();

    public static JsonObject msg(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    /** Läuft asynchron – niemals auf dem Server-Thread warten! */
    public static CompletableFuture<String> chat(JsonArray messages) {
        MiraConfig c = MiraConfig.get();
        String key = c.key();
        if (key.isBlank()) return CompletableFuture.failedFuture(new IllegalStateException("Kein API-Key"));

        JsonObject body = new JsonObject();
        body.addProperty("model", c.model);
        if (c.temperature > 0) body.addProperty("temperature", c.temperature); // 0 = Standard des Anbieters
        JsonObject fmt = new JsonObject();
        fmt.addProperty("type", "json_object");
        body.add("response_format", fmt);
        body.add("messages", messages);

        HttpRequest req = HttpRequest.newBuilder(URI.create(c.baseUrl.replaceAll("/+$", "") + "/chat/completions"))
                .timeout(Duration.ofSeconds(c.timeoutSeconds))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + key)
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)))
                .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            if (r.statusCode() / 100 != 2) throw new RuntimeException("HTTP " + r.statusCode());
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            return o.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString();
        });
    }
}
