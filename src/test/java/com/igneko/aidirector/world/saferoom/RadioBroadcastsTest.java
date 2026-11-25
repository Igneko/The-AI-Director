package com.igneko.aidirector.world.saferoom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RadioBroadcastsTest {

    @Test
    void everyBroadcastPlaysOnceBeforeAnyRepeats() {
        Random rng = new Random(7);
        Set<String> played = new HashSet<>();
        String last = null;
        for (int i = 0; i < RadioBroadcasts.CLIPS.size(); i++) {
            String clip = RadioBroadcasts.pick(RadioBroadcasts.CLIPS, played, last, rng::nextInt);
            assertTrue(played.add(clip), "repetida antes de agotar la lista: " + clip);
            last = clip;
        }
        assertEquals(Set.copyOf(RadioBroadcasts.CLIPS), played);
    }

    @Test
    void newCycleNeverRepeatsTheLastBroadcast() {
        Set<String> all = Set.copyOf(RadioBroadcasts.CLIPS);
        for (int seed = 0; seed < 200; seed++) {
            Random rng = new Random(seed);
            String next = RadioBroadcasts.pick(RadioBroadcasts.CLIPS, all, "es_delta", rng::nextInt);
            assertNotEquals("es_delta", next);
        }
    }

    @Test
    void everyClipHasAudioSoundEventAndSubtitles() throws Exception {
        JsonObject sounds = json("/assets/aidirector/sounds.json");
        JsonObject cues = json("/assets/aidirector/radio/broadcasts.json");
        for (String clip : RadioBroadcasts.CLIPS) {
            assertTrue(sounds.has("radio.broadcast." + clip), "falta el evento de sonido de " + clip);
            assertNotNull(getClass().getResource("/assets/aidirector/sounds/radio/" + clip + ".ogg"), "falta el audio de " + clip);
            assertTrue(cues.has(clip), "faltan los subtítulos de " + clip);
            JsonObject c = cues.getAsJsonObject(clip);
            assertFalse(c.get("label").getAsString().isBlank());
            float duration = c.get("duration").getAsFloat();
            float prevEnd = 0;
            JsonArray list = c.getAsJsonArray("cues");
            assertFalse(list.isEmpty(), clip);
            for (JsonElement e : list) {
                JsonArray cue = e.getAsJsonArray();
                float start = cue.get(0).getAsFloat(), end = cue.get(1).getAsFloat();
                assertTrue(start >= prevEnd - 0.001f && end > start && end <= duration + 0.01f, clip + " tiempos " + cue);
                assertFalse(cue.get(2).getAsString().isBlank());
                prevEnd = end;
            }
        }
        for (String key : List.of("radio.squelch_in")) assertTrue(sounds.has(key));
    }

    private JsonObject json(String path) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
