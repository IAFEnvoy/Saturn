package com.iafenvoy.saturn.data.milestone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable state suitable for an attachment, an item component, or a host-owned save. */
public record MilestoneProgress(Map<Identifier, Entry> entries) {
    public static final MilestoneProgress EMPTY = new MilestoneProgress(Map.of());
    public static final MapCodec<MilestoneProgress> CODEC = Codec.unboundedMap(Identifier.CODEC, Entry.CODEC)
            .optionalFieldOf("entries", Map.of()).xmap(MilestoneProgress::new, MilestoneProgress::entries);

    public MilestoneProgress {
        entries = Map.copyOf(entries);
    }

    public Entry get(Identifier id) {
        return this.entries.getOrDefault(id, Entry.EMPTY);
    }

    public MilestoneProgress with(Identifier id, Entry entry) {
        Map<Identifier, Entry> next = new LinkedHashMap<>(this.entries);
        next.put(id, entry);
        return new MilestoneProgress(next);
    }

    public record Entry(int count, boolean completed) {
        private static final Entry EMPTY = new Entry(0, false);
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("count").forGetter(Entry::count),
                Codec.BOOL.fieldOf("completed").forGetter(Entry::completed)
        ).apply(i, Entry::new));
    }
}
