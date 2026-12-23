package com.iafenvoy.saturn.data.naming;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.iafenvoy.saturn.data.naming.Naming.Name;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record NameTranslations(Map<String, Words> languages) {
    private static final Cache<ResourceManager, NameTranslations> CACHE = CacheBuilder.newBuilder().weakKeys().build();
    private static final String DIRECTORY = "name_lang";
    private static final Words EMPTY = new Words(Map.of(), Map.of(), Map.of());

    public static final NameTranslations EMPTY_VOCABULARY = new NameTranslations(Map.of(LocalizedName.DEFAULT_LANGUAGE, EMPTY));

    public NameTranslations {
        languages = Map.copyOf(languages);
        for (String code : languages.keySet()) LocalizedName.LANGUAGE.parse(JsonOps.INSTANCE, new JsonPrimitive(code)).getOrThrow();
        if (!languages.containsKey(LocalizedName.DEFAULT_LANGUAGE) || languages.size() > LocalizedName.MAX_LANGUAGES)
            throw new IllegalArgumentException("Vocabulary requires en_us and at most " + LocalizedName.MAX_LANGUAGES + " languages");
    }

    public static NameTranslations read(ResourceManager resources) {
        return CACHE.asMap().computeIfAbsent(resources, NameTranslations::load);
    }

    private static NameTranslations load(ResourceManager resources) {
        Map<String, Words> languages = new HashMap<>();
        Map<ResourceLocation, List<Resource>> files = resources.listResourceStacks(DIRECTORY, id -> id.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, List<Resource>> entry : files.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            ResourceLocation id = entry.getKey();
            String path = id.getPath();
            String file = path.substring(path.lastIndexOf('/') + 1);
            String code = file.substring(0, file.length() - ".json".length());
            for (Resource resource : entry.getValue()) {
                try (BufferedReader reader = resource.openAsReader()) {
                    LocalizedName.LANGUAGE.parse(JsonOps.INSTANCE, new JsonPrimitive(code)).getOrThrow();
                    Words words = Words.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
                    languages.merge(code, words, Words::overlay);
                } catch (IOException | RuntimeException e) {
                    throw new IllegalArgumentException("Invalid " + id + " in " + resource.sourcePackId() + ": " + e.getMessage(), e);
                }
            }
        }
        languages.putIfAbsent(LocalizedName.DEFAULT_LANGUAGE, EMPTY);
        return new NameTranslations(Map.copyOf(languages));
    }

    public record Words(Map<ResourceLocation, String> terms, Map<ResourceLocation, NameFormat> formats,
                        Map<ResourceLocation, NameFormat> qualifiedFormats) {
        private static final Codec<String> TERM = Codec.string(1, 64).validate(text -> valid(text)
                ? DataResult.success(text) : DataResult.error(() -> "Invalid term: " + text));
        private static final Codec<Map<ResourceLocation, NameFormat>> FORMATS = Codec.unboundedMap(ResourceLocation.CODEC, NameFormat.CODEC);
        public static final Codec<Words> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(ResourceLocation.CODEC, TERM).optionalFieldOf("terms", Map.of()).forGetter(Words::terms),
                FORMATS.optionalFieldOf("formats", Map.of()).forGetter(Words::formats),
                FORMATS.optionalFieldOf("qualified_formats", Map.of()).forGetter(Words::qualifiedFormats)).apply(i, Words::new));
        public Words {
            terms = Map.copyOf(terms);
            formats = Map.copyOf(formats);
            qualifiedFormats = Map.copyOf(qualifiedFormats);
            terms.forEach((id, text) -> { if (!valid(text)) throw new IllegalArgumentException("Invalid term " + id); });
        }
        private static boolean valid(String text) {
            return !text.isBlank() && text.length() <= 64 && text.equals(text.strip())
                    && text.chars().noneMatch(c -> Character.isISOControl(c) || c == '§' || c == '{' || c == '}');
        }
        private static <T> Map<ResourceLocation, T> merge(Map<ResourceLocation, T> old, Map<ResourceLocation, T> newer) {
            var result = new HashMap<>(old);
            result.putAll(newer);
            return result;
        }
        private Words overlay(Words newer) {
            return new Words(merge(terms, newer.terms), merge(formats, newer.formats), merge(qualifiedFormats, newer.qualifiedFormats));
        }
        private String render(Name name) {
            var normal = formats.getOrDefault(name.template(), name.pattern());
            var qualified = qualifiedFormats.get(name.template());
            boolean custom = !name.qualifier().isEmpty() && qualified != null;
            String text = (custom ? qualified : normal).apply(ref -> {
                if (custom && ref.equals("qualifier")) return name.qualifier();
                ResourceLocation id = name.term(ref);
                String value = terms.get(id);
                return value != null ? value : id.getPath().replace('_', ' ');
            });
            return custom || name.qualifier().isEmpty() ? text : text + " (" + name.qualifier() + ")";
        }
    }

    void validate(CompiledNamePool pool) {
        for (var pattern : pool.patterns()) {
            for (var entry : languages.entrySet()) {
                var words = entry.getValue();
                String path = entry.getKey() + "/" + pattern.id();
                Map<String, String> longest = new HashMap<>();
                boolean complete = true;
                for (String ref : pattern.pattern().bindings()) {
                    if (ref.equals("qualifier")) throw new IllegalArgumentException(path + ": reserved binding qualifier");
                    String max = "";
                    for (var term : pool.terms(NameFormat.slot(ref))) {
                        String text = words.terms.get(term.term());
                        if (text == null) {
                            if (entry.getKey().equals(LocalizedName.DEFAULT_LANGUAGE))
                                throw new IllegalArgumentException(path + ": missing " + ref + "/" + term.term());
                        } else if (text.length() > max.length()) max = text;
                    }
                    if (max.isEmpty()) complete = false;
                    longest.put(ref, max);
                }
                var normal = words.formats.getOrDefault(pattern.id(), pattern.pattern());
                var qualified = words.qualifiedFormats.get(pattern.id());
                if (!Set.copyOf(normal.bindings()).equals(longest.keySet())) throw new IllegalArgumentException(path + ": format bindings mismatch");
                int length = normal.apply(longest::get).length();
                longest.put("qualifier", "9".repeat(32));
                if (qualified != null && !Set.copyOf(qualified.bindings()).equals(longest.keySet()))
                    throw new IllegalArgumentException(path + ": qualified format bindings mismatch");
                if (complete && Math.max(length, qualified == null ? length + 35 : qualified.apply(longest::get).length()) > LocalizedName.MAX_LENGTH)
                    throw new IllegalArgumentException(path + ": rendered text can exceed " + LocalizedName.MAX_LENGTH);
            }
        }
    }
    public LocalizedName render(Name name) {
        Map<String, String> result = new HashMap<>();
        languages.forEach((code, words) -> {
            if (code.equals(LocalizedName.DEFAULT_LANGUAGE) || words.terms.keySet().containsAll(name.terms().values()))
                result.put(code, words.render(name));
        });
        return new LocalizedName(result);
    }
    public String render(Name name, String locale) { return render(name).localized(locale); }
}
