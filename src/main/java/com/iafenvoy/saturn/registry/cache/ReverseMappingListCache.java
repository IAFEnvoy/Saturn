package com.iafenvoy.saturn.registry.cache;

import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.LinkedListMultimap;
import com.google.common.collect.ListMultimap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

public class ReverseMappingListCache<K, T> extends RegistryCache<ListMultimap<K, Holder<T>>> {
    private final ResourceKey<Registry<T>> registry;
    private final Function<Holder<T>, List<K>> keyMapper;
    private volatile ListMultimap<K, Holder<T>> data = ImmutableListMultimap.of();

    public ReverseMappingListCache(ResourceKey<Registry<T>> registry, Function<Holder<T>, List<K>> keyMapper) {
        this.registry = registry;
        this.keyMapper = keyMapper;
    }

    @Override
    protected boolean replacesSnapshot() {
        return true;
    }

    @Override
    protected void build(RegistryAccess access) {
        ListMultimap<K, Holder<T>> next = LinkedListMultimap.create();
        access.lookupOrThrow(this.registry).listElements().forEach(holder -> this.keyMapper.apply(holder).forEach(key -> next.put(key, holder)));
        this.data = ImmutableListMultimap.copyOf(next);
    }

    @Override
    protected void clear() {
        this.data = ImmutableListMultimap.of();
    }

    @Override
    public ListMultimap<K, Holder<T>> get() {
        return this.data;
    }

    @NotNull
    public List<Holder<T>> get(K key) {
        return this.data.get(key);
    }

    public boolean containsKey(K key) {
        return this.data.containsKey(key);
    }

    public Stream<String> suggestions() {
        return this.data.keySet().stream().map(Object::toString).sorted();
    }
}
