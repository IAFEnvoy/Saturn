package com.iafenvoy.saturn.util;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.SetMultimap;
import com.iafenvoy.saturn.util.codec.CollectionCodecs;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.Map.Entry;

/**
 * Who keeps a key alive: a key exists while at least one source holds it, and one source's whole contribution can
 * be reconciled against what that source wants now. Shared by ability grants and curse instances so that rule
 * means the same thing in both. Iteration order is first-held order, which keeps snapshots stable.
 */
public final class SourceLedger<K> {
    private final SetMultimap<K, ResourceLocation> sources = LinkedHashMultimap.create();

    public SourceLedger() {
    }

    public SourceLedger(Map<K, List<ResourceLocation>> snapshot) {
        snapshot.forEach(this.sources::putAll);
    }

    public static <K> Codec<SourceLedger<K>> codec(Codec<K> keyCodec) {
        return CollectionCodecs.map(keyCodec, ResourceLocation.CODEC.listOf()).xmap(SourceLedger::new, SourceLedger::snapshot);
    }

    public Set<K> keys() {
        return Set.copyOf(this.sources.keySet());
    }

    public Set<ResourceLocation> of(K key) {
        return Set.copyOf(this.sources.get(key));
    }

    public boolean holds(K key) {
        return this.sources.containsKey(key);
    }

    public boolean holds(K key, ResourceLocation source) {
        return this.sources.containsEntry(key, source);
    }

    public boolean heldBy(ResourceLocation source) {
        return this.sources.containsValue(source);
    }

    public Set<K> keysHeldBy(ResourceLocation source) {
        Set<K> keys = new LinkedHashSet<>();
        this.sources.asMap().forEach((key, values) -> {
            if (values.contains(source)) keys.add(key);
        });
        return keys;
    }

    public Set<ResourceLocation> allSources() {
        return new LinkedHashSet<>(this.sources.values());
    }

    public Set<Entry<K, ResourceLocation>> entries() {
        return new LinkedHashSet<>(this.sources.entries());
    }

    public int size() {
        return this.sources.keySet().size();
    }

    // Returns whether the source was added, i.e. it was not already holding that key.
    public boolean grant(K key, ResourceLocation source) {
        return this.sources.put(key, source);
    }

    // Returns whether it was holding the key; the caller asks {@link #holds} whether that was the last source.
    public boolean revoke(K key, ResourceLocation source) {
        return this.sources.remove(key, source);
    }

    public boolean drop(K key) {
        return !this.sources.removeAll(key).isEmpty();
    }

    // Replaces one source's whole contribution: release what it no longer wants, grant what it wants and lacks.
    public boolean reconcile(ResourceLocation source, Collection<K> desired) {
        return this.reconcile(source, desired, new ArrayList<>());
    }

    // The same, reporting the keys this source released into {@code released}: a caller holding state per key has
    // to know which ones lost a source, since only it can tell whether that was the last one.
    public boolean reconcile(ResourceLocation source, Collection<K> desired, Collection<K> released) {
        Set<K> wanted = new LinkedHashSet<>(desired);
        List<K> previous = new ArrayList<>();
        this.sources.asMap().forEach((key, values) -> {
            if (values.contains(source)) previous.add(key);
        });
        boolean changed = false;
        for (K key : previous)
            if (!wanted.contains(key)) {
                changed |= this.revoke(key, source);
                released.add(key);
            }
        for (K key : wanted) if (!previous.contains(key)) changed |= this.grant(key, source);
        return changed;
    }

    // For detached drafts that must not touch the real ledger.
    public SourceLedger<K> copy() {
        return new SourceLedger<>(this.snapshot());
    }

    public Map<K, List<ResourceLocation>> snapshot() {
        Map<K, List<ResourceLocation>> snapshot = new LinkedHashMap<>();
        this.sources.asMap().forEach((key, values) -> snapshot.put(key, List.copyOf(values)));
        return snapshot;
    }
}
