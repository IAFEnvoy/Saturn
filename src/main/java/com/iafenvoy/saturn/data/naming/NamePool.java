package com.iafenvoy.saturn.data.naming;

import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import net.minecraft.resources.RegistryFixedCodec;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.*;
import java.util.function.Function;

/** A datapack contribution. Compile after merging, not before. */
public record NamePool(Map<String, List<Term>> slots, List<Template> patterns) {
    private static final Codec<Integer> WEIGHT = Codec.intRange(1, 1_000_000);
    public record Term(ResourceLocation term, int weight) {
        public Term { Objects.requireNonNull(term); }
        private static final MapCodec<Term> OBJECT = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("term").forGetter(Term::term),
                WEIGHT.optionalFieldOf("weight", 1).forGetter(Term::weight)).apply(i, Term::new));
        public static final Codec<Term> CODEC = Codec.either(ResourceLocation.CODEC, OBJECT.codec()).xmap(
                e -> e.map(id -> new Term(id, 1), Function.identity()), t -> t.weight == 1 ? Either.left(t.term) : Either.right(t));
    }
    public record Template(ResourceLocation id, NameFormat pattern, int weight) {
        public Template { Objects.requireNonNull(id); Objects.requireNonNull(pattern); }
        public static final Codec<Template> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(Template::id),
                NameFormat.CODEC.fieldOf("pattern").forGetter(Template::pattern),
                WEIGHT.optionalFieldOf("weight", 1).forGetter(Template::weight)).apply(i, Template::new));
    }
    public static final Codec<Holder<NamePool>> HOLDER_CODEC = RegistryFixedCodec.create(SaturnResourceKeys.NAME_POOL);
    public static final Codec<NamePool> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Term.CODEC.listOf(1, 65536)).optionalFieldOf("slots", Map.of()).forGetter(NamePool::slots),
            Template.CODEC.listOf(0, 256).optionalFieldOf("patterns", List.of()).forGetter(NamePool::patterns)).apply(i, NamePool::new));

    public NamePool {
        var copy = new TreeMap<String, List<Term>>();
        slots.forEach((k, v) -> copy.put(k, List.copyOf(v)));
        slots = Collections.unmodifiableMap(copy);
        patterns = List.copyOf(patterns);
    }
    public NamePool merge(NamePool other) {
        var merged = new TreeMap<>(slots);
        other.slots.forEach((k,v) -> merged.merge(k, v, NamePool::concat));
        return new NamePool(merged, concat(patterns, other.patterns));
    }
    private static <T> List<T> concat(List<T> left, List<T> right) {
        var list = new ArrayList<>(left);
        list.addAll(right);
        return list;
    }
    public static NamePool from(Holder<NamePool> holder) { return holder.value(); }
    public static NamePool from(Registry<NamePool> registry, ResourceKey<NamePool> key) { return registry.getHolderOrThrow(key).value(); }
    public static NamePool from(Registry<NamePool> registry, TagKey<NamePool> tag) {
        Map<ResourceLocation, NamePool> entries = new TreeMap<>();
        for (Holder<NamePool> h : registry.getTagOrEmpty(tag)) entries.put(h.unwrapKey().orElseThrow().location(), h.value());
        return mergeSorted(entries);
    }
    public static NamePool mergeSorted(Map<ResourceLocation, NamePool> entries) {
        Map<String, List<Term>> slots = new TreeMap<>();
        List<Template> patterns = new ArrayList<>();
        for (NamePool pool : new TreeMap<>(entries).values()) {
            pool.slots.forEach((k,v) -> slots.computeIfAbsent(k, ignored -> new ArrayList<>()).addAll(v));
            patterns.addAll(pool.patterns);
        }
        return new NamePool(slots, patterns);
    }
    public DataResult<CompiledNamePool> compile(ResourceLocation id) {
        try { return DataResult.success(new CompiledNamePool(this)); }
        catch (IllegalArgumentException e) { return DataResult.error(() -> id + ": " + e.getMessage()); }
    }
    public DataResult<CompiledNamePool> compile(ResourceLocation id, NameTranslations translations) {
        return compile(id).flatMap(pool -> {
            try { translations.validate(pool); return DataResult.success(pool); }
            catch (IllegalArgumentException e) { return DataResult.error(() -> id + ": " + e.getMessage()); }
        });
    }
}
