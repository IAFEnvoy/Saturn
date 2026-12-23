package com.iafenvoy.saturn.data.naming;

import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** Build at the resource boundary; publish as a unit after reload. */
public record NamingSnapshot(Map<ResourceLocation, CompiledNamePool> pools, NameTranslations translations) {
    public NamingSnapshot { pools = Map.copyOf(pools); }
    public static NamingSnapshot capture(Registry<NamePool> registry, ResourceManager resources,
                                         Collection<ResourceLocation> entries, Collection<ResourceLocation> tags) {
        var translations = NameTranslations.read(resources);
        Map<ResourceLocation, CompiledNamePool> pools = new TreeMap<>();
        for (var id : entries) pools.put(id, registry.getHolder(net.minecraft.resources.ResourceKey.create(SaturnResourceKeys.NAME_POOL, id)).orElseThrow(() -> new IllegalArgumentException("Missing pool " + id))
                .value().compile(id, translations).getOrThrow());
        for (var id : tags) {
            if (pools.containsKey(id)) throw new IllegalArgumentException("Ambiguous entry/tag " + id);
            pools.put(id, NamePool.from(registry, TagKey.create(SaturnResourceKeys.NAME_POOL, id)).compile(id, translations).getOrThrow());
        }
        return new NamingSnapshot(pools, translations);
    }
    public CompiledNamePool pool(ResourceLocation id) {
        var pool = pools.get(id);
        if (pool == null) throw new IllegalArgumentException("Not captured: " + id);
        return pool;
    }
    public Naming naming() { return new Naming(translations); }
}
