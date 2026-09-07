package com.newhaven.core.quests;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The server-first ledger: quest code-string → its first completion, at most one per quest. Pure
 * (no Minecraft, no FTB) so the atomic-claim rule, migration, and the JSON that backs both persistence
 * (a single string in SavedData) and the client sync payload all unit-test without a live server.
 *
 * <p><b>First writer wins.</b> {@link #claim} and {@link #markPreRecords} only record when the quest is
 * not already present, and return whether they changed anything. Because the server thread delivers
 * completion events one at a time, the first event to reach {@code claim} is the true first; every later
 * completion of the same quest is a no-op. This is also what preserves records across an ordinary FTB
 * reset: the ledger is New Haven's own store, so a reset that clears FTB team progress leaves it intact,
 * and a re-completion afterwards finds the quest already claimed.
 */
public final class QuestFirstsLedger {

    /** Bumped only if the on-disk/wire shape changes incompatibly. */
    static final int FORMAT_VERSION = 1;

    // Insertion order kept so the serialized form is stable (deterministic bytes for a given history).
    private final Map<String, QuestFirst> firsts = new LinkedHashMap<>();

    public QuestFirstsLedger() {}

    /** Record a witnessed first, unless this quest already has one. Returns true if newly recorded. */
    public boolean claim(QuestFirst first) {
        return firsts.putIfAbsent(first.questId(), first) == null;
    }

    /** Mark a quest as completed before tracking began, unless already recorded. Returns true if added. */
    public boolean markPreRecords(String questId) {
        return firsts.putIfAbsent(questId, QuestFirst.preRecords(questId)) == null;
    }

    public boolean contains(String questId) {
        return firsts.containsKey(questId);
    }

    public Optional<QuestFirst> get(String questId) {
        return Optional.ofNullable(firsts.get(questId));
    }

    public Collection<QuestFirst> all() {
        return Collections.unmodifiableCollection(firsts.values());
    }

    public int size() {
        return firsts.size();
    }

    /** Fold another ledger's records in under first-writer-wins (used for client incremental sync). */
    public void mergeFrom(QuestFirstsLedger other) {
        for (QuestFirst f : other.firsts.values()) {
            firsts.putIfAbsent(f.questId(), f);
        }
    }

    /** A single-record ledger — the payload body for one incremental first. */
    public static QuestFirstsLedger of(QuestFirst first) {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        ledger.claim(first);
        return ledger;
    }

    // --- JSON: the shared persistence + wire format --------------------------------------------

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("v", FORMAT_VERSION);
        JsonArray arr = new JsonArray();
        for (QuestFirst f : firsts.values()) {
            arr.add(toJson(f));
        }
        root.add("firsts", arr);
        return root;
    }

    public String toJsonString() {
        return toJson().toString();
    }

    public static QuestFirstsLedger fromJson(String json) {
        QuestFirstsLedger ledger = new QuestFirstsLedger();
        if (json == null || json.isBlank()) {
            return ledger;
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("firsts")) {
            return ledger;
        }
        for (var element : root.getAsJsonArray("firsts")) {
            QuestFirst f = fromJson(element.getAsJsonObject());
            if (f != null) {
                ledger.firsts.putIfAbsent(f.questId(), f);
            }
        }
        return ledger;
    }

    private static JsonObject toJson(QuestFirst f) {
        JsonObject o = new JsonObject();
        o.addProperty("quest", f.questId());
        o.addProperty("actor", f.actor().name());
        f.playerId().ifPresent(id -> o.addProperty("player_id", id.toString()));
        f.playerName().ifPresent(name -> o.addProperty("player_name", name));
        f.teamId().ifPresent(id -> o.addProperty("team_id", id.toString()));
        f.teamName().ifPresent(name -> o.addProperty("team_name", name));
        f.stamp().ifPresent(s -> {
            o.addProperty("season", s.subSeasonKey());
            o.addProperty("year", s.year());
            o.addProperty("day", s.day());
        });
        return o;
    }

    private static QuestFirst fromJson(JsonObject o) {
        if (!o.has("quest")) {
            return null;
        }
        String questId = o.get("quest").getAsString();
        QuestFirst.Actor actor = parseActor(o);
        Optional<UUID> teamId = uuid(o, "team_id");
        Optional<String> teamName = string(o, "team_name");
        Optional<QuestFirst.Stamp> stamp = stamp(o);
        return switch (actor) {
            case PRE_RECORDS -> QuestFirst.preRecords(questId);
            case UNKNOWN -> QuestFirst.unknown(questId, teamId, teamName, stamp.orElse(null));
            case PLAYER -> new QuestFirst(questId, QuestFirst.Actor.PLAYER,
                    uuid(o, "player_id"), string(o, "player_name"), teamId, teamName, stamp);
        };
    }

    private static QuestFirst.Actor parseActor(JsonObject o) {
        if (o.has("actor")) {
            try {
                return QuestFirst.Actor.valueOf(o.get("actor").getAsString());
            } catch (IllegalArgumentException ignored) {
                // fall through to inference below
            }
        }
        // Legacy/forgiving inference: an entry with no stamp is a pre-records marker.
        return o.has("season") ? QuestFirst.Actor.PLAYER : QuestFirst.Actor.PRE_RECORDS;
    }

    private static Optional<QuestFirst.Stamp> stamp(JsonObject o) {
        if (!o.has("season") || !o.has("year") || !o.has("day")) {
            return Optional.empty();
        }
        return Optional.of(new QuestFirst.Stamp(
                o.get("season").getAsString(), o.get("year").getAsInt(), o.get("day").getAsInt()));
    }

    private static Optional<UUID> uuid(JsonObject o, String key) {
        if (!o.has(key)) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(o.get(key).getAsString()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static Optional<String> string(JsonObject o, String key) {
        return o.has(key) ? Optional.of(o.get(key).getAsString()) : Optional.empty();
    }
}
