# Mira – Fabric 26.3 (Etappe 2)

Neu: Beobachter, Spielerprofil, KI-Chat und Zeichen im Spiel.

## KI einrichten
1. Starte das Spiel einmal – es legt `config/miramod.json` an.
2. API-Key bei Groq (oder einem anderen OpenAI-kompatiblen Anbieter) holen.
3. Key als Umgebungsvariable `MIRA_API_KEY` setzen (empfohlen) ODER in `apiKey` eintragen.
   Anderer Anbieter: `baseUrl` und `model` anpassen (z. B. Ollama: http://localhost:11434/v1).
4. Im Spiel: `/mira spawn`, dann einfach in den Chat schreiben. `/mira status` zeigt, ob alles passt.

## Was sie tut
- Chat: jede Chatnachricht geht an Mira (solange sie in deiner Welt ist).
- Von selbst: bei auffälligen Ereignissen (Tod, Dimension, seltene Erze, Schlag auf sie) und alle paar Minuten.
- Im Spiel (alle abschaltbar in der Config): Geräusche, ein Schild in deiner Nähe,
  Item-Rahmen drehen oder Tür öffnen/schließen. Ältere Schilder werden wieder entfernt (maxSigns).
- Fakten: Die KI bekommt Zustand, Profil und Ereignisse als JSON und soll nur daraus zitieren.
- `/mira profile` zeigt, was gespeichert ist (Datei: `miramod_profiles.json` im Weltordner).

## Hinweis Datenschutz
Mit einer Online-API gehen Inventar, Koordinaten und Ereignisse deiner Welt an den Anbieter.
Mit einem lokalen Modell bleibt alles auf deinem PC.

## OpenAI statt Groq
In `config/miramod.json`:
  "baseUrl": "https://api.openai.com/v1", "model": "gpt-5.4-mini", "temperature": 0
Key als Umgebungsvariable MIRA_API_KEY. (Modellnamen ändern sich – im OpenAI-Dashboard nachsehen.)

## Skin
- Eigene Skin-Datei (64x64 PNG) ersetzt `assets/miramod/textures/entity/mira.png`.
  Ohne Neubau geht es auch per Resource Pack mit dem gleichen Pfad.
- Alex-Form: in der Config `"slimArms": true` setzen und neu starten (Skin muss ein Alex-Skin sein).
