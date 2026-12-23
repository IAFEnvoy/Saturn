package com.iafenvoy.saturn.data.naming;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.*;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;

public record Naming(NameTranslations translations) {
    public static final int ALGORITHM_VERSION = 1;
    public static final long RETRY_SALT = 0x9e3779b97f4a7c15L;
    public enum CollisionPolicy { NONE, TERMS, LOCALIZED }
    public enum ExhaustionPolicy { QUALIFY, ALLOW_DUPLICATE, FAIL }

    /** Carries the default pattern too, so a removed pool is not needed for rendering. */
    public record Name(ResourceLocation template, NameFormat pattern, Map<String, ResourceLocation> terms, String qualifier) {
        private static final Pattern NUMBER = Pattern.compile("[0-9,-]{0,32}");
        private record Fields(ResourceLocation template, NameFormat pattern, Map<String, ResourceLocation> terms, String qualifier) {}
        private static final Codec<Fields> FIELDS = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(Fields::template),
                NameFormat.CODEC.fieldOf("pattern").forGetter(Fields::pattern),
                Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).fieldOf("terms").forGetter(Fields::terms),
                Codec.string(0, 32).optionalFieldOf("qualifier", "").forGetter(Fields::qualifier)).apply(i, Fields::new));
        public static final Codec<Name> CODEC = FIELDS.comapFlatMap(f -> {
            try { return DataResult.success(new Name(f.template, f.pattern, f.terms, f.qualifier)); }
            catch (IllegalArgumentException e) { return DataResult.error(e::getMessage); }
        }, n -> new Fields(n.template, n.pattern, n.terms, n.qualifier));
        public static final StreamCodec<ByteBuf, Name> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);
        public Name {
            Objects.requireNonNull(template);
            terms = Map.copyOf(terms);
            if (terms.size() != pattern.bindings().size() || !terms.keySet().containsAll(pattern.bindings()) || !NUMBER.matcher(qualifier).matches())
                throw new IllegalArgumentException(template + ": inconsistent terms or qualifier");
        }
        public Name qualify(String number) { return new Name(template, pattern, terms, number); }
        public ResourceLocation term(String binding) { return Objects.requireNonNull(terms.get(binding), binding); }
        public Name with(String binding, ResourceLocation term) {
            var updated = new HashMap<>(terms);
            updated.put(binding, term);
            return new Name(template, pattern, updated, qualifier);
        }
    }
    public static long key(long seed, long number) { return HashCommon.murmurHash3(seed ^ HashCommon.murmurHash3(number + RETRY_SALT)); }
    public static long key(long seed, String text) { return key(seed, hash(text)); }
    public static long key(long seed, ResourceLocation id) { return key(seed, id.toString()); }
    public static long key(long seed, ResourceLocation id, long number) { return key(key(seed, id), number); }

    public static long positionKey(long seed, ResourceLocation dimension, ResourceLocation structure, int chunkX, int chunkZ) {
        long key = worldKey(seed, dimension, 0x8d58ac26afe12e47L);
        key = HashCommon.murmurHash3(key ^ ChunkPos.asLong(chunkX, chunkZ));
        return HashCommon.murmurHash3(key ^ textKey(structure));
    }

    public static long worldKey(long seed, ResourceLocation dimension, long salt) {
        // Keep the existing draw sequence when migrating the built-in pools to term IDs.
        return HashCommon.murmurHash3(seed ^ salt ^ 1L) ^ textKey(dimension);
    }

    private static long textKey(ResourceLocation id) {
        return hash(id.toString());
    }

    private static long hash(String text) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); i++) hash = (hash ^ text.charAt(i)) * 0x100000001b3L;
        return hash;
    }

    public LocalizedName render(Name name) { return translations.render(name); }
    public NameAllocator allocator(CollisionPolicy policy) { return new NameAllocator(translations, policy, ExhaustionPolicy.QUALIFY, 8); }

    public List<LocalizedName> sequence(long seed, List<CompiledNamePool> pools) {
        var allocator = allocator(CollisionPolicy.LOCALIZED);
        List<LocalizedName> result = new ArrayList<>();
        for (int i = 0; i < pools.size(); i++) result.add(render(allocator.allocate(pools.get(i), HashCommon.murmurHash3(seed ^ i))));
        return List.copyOf(result);
    }
    public <K extends Comparable<? super K>> Map<K, Name> assign(CompiledNamePool pool, ToLongFunction<K> keys, Map<K, Name> reserved, Collection<K> sites) {
        var allocator = allocator(CollisionPolicy.LOCALIZED);
        reserved.values().forEach(allocator::reserve);
        return allocator.assign(pool, keys, sites.stream().filter(k -> !reserved.containsKey(k)).toList());
    }
}
