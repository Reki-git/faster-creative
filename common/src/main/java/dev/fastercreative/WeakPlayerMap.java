package dev.fastercreative;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** Player equality uses entity IDs, which role replacement deliberately reuses. Track the actual object instead. */
final class WeakPlayerMap<V> {
    private static final class Key extends WeakReference<ServerPlayer> {
        private final int hash;
        Key(ServerPlayer player, ReferenceQueue<ServerPlayer> queue) { super(player, queue); hash = System.identityHashCode(player); }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object value) {
            if (value == this) return true;
            return value instanceof Key other && get() != null && get() == other.get();
        }
    }
    private final ReferenceQueue<ServerPlayer> queue = new ReferenceQueue<>();
    private final HashMap<Key, V> entries = new HashMap<>();
    private void clean() { java.lang.ref.Reference<? extends ServerPlayer> key; while ((key = queue.poll()) != null) entries.remove(key); }
    V get(ServerPlayer player) { clean(); return entries.get(new Key(player, null)); }
    void put(ServerPlayer player, V value) { clean(); entries.put(new Key(player, queue), value); }
    boolean containsKey(ServerPlayer player) { clean(); return entries.containsKey(new Key(player, null)); }
    void remove(ServerPlayer player) { clean(); entries.remove(new Key(player, null)); }
    List<ServerPlayer> keys() {
        clean(); var players = new ArrayList<ServerPlayer>();
        for (var key : entries.keySet()) { var player = key.get(); if (player != null) players.add(player); }
        return players;
    }
}
