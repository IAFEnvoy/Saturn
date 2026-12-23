package com.iafenvoy.saturn.data.naming;

import com.google.gson.JsonParser;
import com.iafenvoy.saturn.data.naming.NamePool.*;
import com.iafenvoy.saturn.data.naming.Naming.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import com.iafenvoy.saturn.registry.SaturnResourceKeys;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

public final class NamingVerification {
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("example", path); }
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    private static <T> void round(Codec<T> codec, T value) {
        check(codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow()).getOrThrow().equals(value), "codec " + value);
    }
    private static <T> void wire(StreamCodec<ByteBuf, T> codec, T value) {
        var buf = Unpooled.buffer();
        try {
            codec.encode(buf, value);
            check(codec.decode(buf).equals(value) && !buf.isReadable(), "wire " + value);
        } finally { buf.release(); }
    }
    private static NamePool parse(String json) { return NamePool.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(); }
    private static NameTranslations.Words words(String first, String second, String format) {
        return new NameTranslations.Words(Map.of(id("a"), first, id("b"), second, id("c"), "C"),
                Map.of(id("era"), new NameFormat(format)), Map.of());
    }
    private static long run(CompiledNamePool pool, Naming naming, int count, CollisionPolicy policy) {
        var allocator = naming.allocator(policy);
        long sum = 0;
        for (int i = 0; i < count; i++) {
            Name name = policy == CollisionPolicy.NONE ? pool.draw(i) : allocator.allocate(pool, i);
            sum = 31 * sum + naming.render(name).hashCode();
        }
        return sum;
    }
    private static PackResources pack(String path, String terms) throws Exception {
        var root = Path.of(path);
        var file = root.resolve("data/example/name_lang/en_us.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"terms\":" + terms + "}");
        // PathPackResources' directory walk requires the FML launcher. Supply just the fixture file.
        return new PathPackResources(new PackLocationInfo(path, Component.literal(path), PackSource.DEFAULT, Optional.empty()), root) {
            @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput out) {
                if (namespace.equals("example") && prefix.equals("name_lang"))
                    out.accept(id("name_lang/en_us.json"), () -> Files.newInputStream(file));
            }
        };
    }
    private static void reload(NamePool raw, NamePool contribution) throws Exception {
        var registry = new MappedRegistry<>(SaturnResourceKeys.NAME_POOL, Lifecycle.stable());
        var first = ResourceKey.create(SaturnResourceKeys.NAME_POOL, id("base"));
        var base = registry.register(first, raw, RegistrationInfo.BUILT_IN);
        var more = registry.register(ResourceKey.create(SaturnResourceKeys.NAME_POOL, id("more")), contribution, RegistrationInfo.BUILT_IN);
        var tag = TagKey.create(SaturnResourceKeys.NAME_POOL, id("all"));
        registry.bindTags(Map.of(tag, List.of(more, base)));
        registry.freeze();
        check(NamePool.from(base).equals(NamePool.from(registry, first)), "holder/key");
        String terms = "{\"example:a\":\"A\",\"example:b\":\"B\",\"example:c\":\"C\"}";
        NamingSnapshot old;
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack("base", terms)))) {
            old = NamingSnapshot.capture(registry, resources, List.of(id("base")), List.of(id("all")));
        }
        check(old.pool(id("all")).terms("x").size() == 2, "registry tag");
        Name name = old.pool(id("base")).draw(7);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(pack("base", terms), pack("overlay", "{\"example:a\":\"D\"}")))) {
            var current = NamingSnapshot.capture(registry, resources, List.of(id("base")), List.of());
            check(current.naming().render(name).localized("en_us").equals("DB"), "pack priority");
        }
        check(old.naming().render(name).localized("en_us").equals("AB"), "old snapshot after reload");
    }
    public static void main(String[] args) throws Exception {
        var en = words("A", "B", "{y} {x}");
        var zh = words("甲", "乙", "{x}{y}");
        var single = new NameTranslations(Map.of("en_us", en));
        var translations = new NameTranslations(Map.of("en_us", en, "zh_cn", zh));
        var naming = new Naming(translations);
        var raw = parse("""
                {"slots":{"x":["example:a"],"y":[{"term":"example:b","weight":3}]},
                 "patterns":[{"id":"example:era","pattern":"{x}{y}"}]}
                """);
        var pool = raw.compile(id("era"), translations).getOrThrow();
        Name base = pool.draw(77);
        var rendered = naming.render(base);
        check(base.equals(pool.draw(77)) && rendered.localized("zh_cn").equals("甲乙") && rendered.localized("en_us").equals("B A"), "era");
        round(NamePool.CODEC, raw);
        round(Name.CODEC, base.qualify("3"));
        wire(Name.STREAM_CODEC, base.qualify("3"));
        round(LocalizedName.CODEC, rendered);
        wire(LocalizedName.STREAM_CODEC, rendered);
        var mutable = new HashMap<>(raw.slots());
        var contribution = parse("""
                {"slots":{"x":["example:c"],"z":["example:b"]}}
                """);
        reload(raw, contribution);
        var entries = new LinkedHashMap<ResourceLocation, NamePool>();
        entries.put(id("base"), raw);
        entries.put(id("more"), contribution);
        var merged = NamePool.mergeSorted(entries);
        check(merged.equals(NamePool.mergeSorted(entries.reversed())) && merged.slots().get("x").size() == 2, "tag order");
        var templates = List.of(new Template(id("three"), new NameFormat("{x}{y}{z}"), 1),
                new Template(id("four"), new NameFormat("{x#2}{x}{y}{z}"), 3));
        var multi = new NamePool(merged.slots(), templates).compile(id("multi"), translations).getOrThrow();
        var reverse = new TreeMap<String,List<Term>>(Comparator.reverseOrder());
        reverse.putAll(merged.slots());
        var other = new NamePool(reverse, templates).compile(id("reverse"), translations).getOrThrow();
        reverse.clear();
        int modified = 0, different = 0;
        for (int i = 0; i < 10000; i++) {
            var name = multi.draw(i);
            check(name.equals(other.draw(i)), "map order");
            if (name.terms().size() == 4) {
                modified++;
                if (!name.term("x#2").equals(name.term("x"))) different++;
            }
        }
        check(modified > 7200 && modified < 7800 && different > 3000, "weighted templates / independent slots");
        var repeated = new NamePool(mutable, List.of(new Template(id("twice"), new NameFormat("{x}-{x}!"), 1)));
        mutable.clear();
        check(naming.render(repeated.compile(id("twice"), translations).getOrThrow().draw(4)).localized("en_us").equals("A-A!"), "reuse");
        check(contribution.compile(id("incomplete")).error().isPresent(), "contribution not drawable");
        check(new NamePool(Map.of(), templates).compile(id("missing")).error().isPresent(), "missing slot");
        check(new NamePool(Map.of("x", List.of()), templates).compile(id("empty")).error().isPresent(), "empty slot");
        check(NameFormat.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("\"{x\"")).error().isPresent(), "braces");
        check(Term.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"term\":\"example:a\",\"weight\":0}")).error().isPresent(), "weight");
        check(new NamePool(raw.slots(), List.of(new Template(id("long"), new NameFormat("1".repeat(150)), 1))).compile(id("long"), translations).error().isPresent(), "length");
        var same = base.with("x", id("c"));
        var collision = new Naming(new NameTranslations(Map.of("en_us", en, "zh_cn", words("Ｃ", "乙", "{x}{y}"))));
        var local = collision.allocator(CollisionPolicy.LOCALIZED);
        local.reserve(base);
        local.reserve(base);
        check(local.occupied(same) && !local.release(same) && local.release(base) && local.occupied(same), "normalized conflict / ownership");
        check(local.release(base) && !local.occupied(same), "release");
        var terms = naming.allocator(CollisionPolicy.TERMS);
        var mono = new Naming(single).allocator(CollisionPolicy.TERMS);
        for (int i = 0; i < 200; i++) check(terms.allocate(multi, i).equals(mono.allocate(multi, i)), "language independent");
        var ids = List.of(3, 2, 1);
        var batch = naming.allocator(CollisionPolicy.TERMS).assign(pool, Integer::longValue, ids);
        check(batch.equals(naming.allocator(CollisionPolicy.TERMS).assign(pool, Integer::longValue, ids.reversed())), "batch order");
        var restored = naming.allocator(CollisionPolicy.TERMS);
        batch.values().forEach(restored::reserve);
        check(restored.allocate(pool, 4).qualifier().equals("4"), "restore");
        restored.release(batch.get(2));
        check(restored.allocate(pool, 5).equals(batch.get(2)), "reuse hole");
        for (var exhaustion : ExhaustionPolicy.values()) {
            var a = new NameAllocator(translations, CollisionPolicy.TERMS, exhaustion, 0);
            a.reserve(base);
            try {
                var result = a.allocate(pool, 1);
                check(exhaustion != ExhaustionPolicy.FAIL && result.equals(base) == (exhaustion == ExhaustionPolicy.ALLOW_DUPLICATE), "fallback");
            } catch (IllegalStateException e) { check(exhaustion == ExhaustionPolicy.FAIL, "unexpected fail"); }
        }
        var none = naming.allocator(CollisionPolicy.NONE);
        check(none.allocate(pool, 1).equals(none.allocate(pool, 2)) && !none.occupied(base), "none");
        var cache = new HashMap<>(Map.of(id("era"), pool));
        var snapshot = new NamingSnapshot(cache, translations);
        cache.clear();
        var replacement = new NamingSnapshot(cache, single);
        check(replacement.pools().isEmpty() && snapshot.naming().render(snapshot.pool(id("era")).draw(77)).equals(rendered), "snapshot isolation");
        System.out.println("Naming checks passed; modified=" + modified + ", independent=" + different);
        run(multi, naming, 10000, CollisionPolicy.TERMS);
        for (int count : new int[]{1000, 10000, 100000}) {
            for (var policy : CollisionPolicy.values()) {
                long start = System.nanoTime();
                long sum = run(policy == CollisionPolicy.NONE ? multi : pool, naming, count, policy);
                System.out.printf(Locale.ROOT, "%d %s %.2f ms checksum=%d%n", count, policy, (System.nanoTime()-start)/1e6, sum);
            }
        }
        long expected = run(multi, naming, 25000, CollisionPolicy.TERMS);
        long start = System.nanoTime();
        try (var threads = Executors.newFixedThreadPool(4)) {
            var jobs = IntStream.range(0, 4).mapToObj(ignored -> threads.submit(() -> run(multi, naming, 25000, CollisionPolicy.TERMS))).toList();
            for (var job : jobs) check(job.get() == expected, "parallel");
        }
        System.out.printf(Locale.ROOT, "4 x 25000 %.2f ms checksum=%d%n", (System.nanoTime()-start)/1e6, expected);
    }
}
