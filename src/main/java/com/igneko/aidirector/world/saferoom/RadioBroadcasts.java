package com.igneko.aidirector.world.saferoom;

import com.igneko.aidirector.network.ModNetwork;
import com.igneko.aidirector.network.RadioBroadcastPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/**
 * Transmisiones de radio de campo: la primera vez que alguien pasa junto a la radio de un refugio,
 * emite UNA transmisión al azar (en ruso, inglés, alemán o español) que oyen fuerte todos los que están dentro,
 * con subtítulos en el idioma del audio.
 *
 * <p>Cada refugio suena una sola vez (se guarda en su radio). El mundo recuerda qué transmisiones
 * han sonado ya para que el siguiente refugio ponga otra distinta; cuando se agotan, vuelve a
 * empezar sin repetir la última.
 *
 * <p>Audio: {@code assets/aidirector/sounds/radio/<id>.ogg} (evento {@code radio.broadcast.<id>});
 * subtítulos: {@code assets/aidirector/radio/broadcasts.json}. Ambos se pueden cambiar con un
 * resource pack.
 */
public final class RadioBroadcasts {

    /** Identificadores {@code <idioma>_<indicativo>}. */
    public static final List<String> CLIPS = List.of(
            "ru_alpha", "ru_beta", "ru_charlie", "ru_delta",
            "en_alpha", "en_beta", "en_charlie", "en_delta",
            "de_alpha", "de_beta", "de_charlie", "de_delta",
            "es_alpha", "es_beta", "es_charlie", "es_delta");

    private RadioBroadcasts() {}

    /**
     * Elige una transmisión que aún no haya sonado. Si ya sonaron todas, el ciclo empieza de nuevo
     * evitando repetir {@code last}.
     *
     * @param nextInt devuelve un entero en [0, bound)
     */
    public static String pick(List<String> clips, Collection<String> played, @Nullable String last, IntUnaryOperator nextInt) {
        List<String> fresh = new ArrayList<>(clips.size());
        for (String c : clips) if (!played.contains(c)) fresh.add(c);
        if (fresh.isEmpty()) {
            for (String c : clips) if (!c.equals(last) || clips.size() == 1) fresh.add(c);
        }
        return fresh.get(nextInt.applyAsInt(fresh.size()));
    }

    /**
     * Emite la transmisión del refugio si aún no lo ha hecho.
     *
     * @return el clip emitido, o {@code null} si este refugio ya había sonado
     */
    @Nullable
    public static String broadcast(ServerLevel level, SafeRoomRadioBlockEntity radio, Collection<ServerPlayer> team) {
        if (radio.broadcast() != null) return null;
        Log log = Log.get(level);
        String clip = pick(CLIPS, log.played, log.last, level.random::nextInt);
        log.record(clip, CLIPS);
        radio.markBroadcast(clip);

        Set<ServerPlayer> listeners = new LinkedHashSet<>(team);
        for (ServerPlayer p : level.players()) {
            if (radio.contains(p.blockPosition())) listeners.add(p);
        }
        RadioBroadcastPacket packet = new RadioBroadcastPacket(clip);
        for (ServerPlayer p : listeners) {
            if (ModNetwork.reachable(p)) ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet);
            com.igneko.aidirector.core.achievement.Achievements.onBroadcastHeard(p, clip);
        }
        return clip;
    }

    /** Registro por mundo (en el Overworld) de las transmisiones que ya han sonado. */
    static final class Log extends SavedData {
        private static final String NAME = "aidirector_radio_broadcasts";

        final Set<String> played = new LinkedHashSet<>();
        @Nullable String last;

        static Log get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(Log::load, Log::new, NAME);
        }

        void record(String clip, List<String> all) {
            if (played.containsAll(all)) played.clear(); // ciclo completo: empieza otro
            played.add(clip);
            last = clip;
            setDirty();
        }

        static Log load(CompoundTag tag) {
            Log log = new Log();
            for (Tag t : tag.getList("Played", Tag.TAG_STRING)) log.played.add(t.getAsString());
            log.last = tag.contains("Last") ? tag.getString("Last") : null;
            return log;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag list = new ListTag();
            for (String s : played) list.add(StringTag.valueOf(s));
            tag.put("Played", list);
            if (last != null) tag.putString("Last", last);
            return tag;
        }
    }
}
