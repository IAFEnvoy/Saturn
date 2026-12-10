package com.iafenvoy.saturn.api.wheel;

import com.iafenvoy.saturn.runtime.keybind.KeyMappingHolder;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Client-side settings for a wheel. The source IDs are read in order. Register the sources themselves on both sides.
 */
public final class WheelDefinition {
    private final ResourceLocation id;
    private final List<ResourceLocation> sources;
    private final WheelMode mode;
    private final boolean showHud;
    private final KeyMappingHolder openKey;
    private final @Nullable KeyMappingHolder useKey;

    public WheelDefinition(ResourceLocation id, List<ResourceLocation> sources, WheelMode mode, boolean showHud,
                           KeyMappingHolder openKey, @Nullable KeyMappingHolder useKey) {
        this.id = Objects.requireNonNull(id);
        this.sources = List.copyOf(sources);
        this.mode = Objects.requireNonNull(mode);
        this.showHud = showHud;
        this.openKey = Objects.requireNonNull(openKey);
        if (mode == WheelMode.SELECTION && useKey == null)
            throw new IllegalArgumentException("A selection wheel requires a use key: " + id);
        this.useKey = useKey;
    }

    public ResourceLocation id() {
        return this.id;
    }

    public List<ResourceLocation> sources() {
        return this.sources;
    }

    public WheelMode mode() {
        return this.mode;
    }

    public boolean showHud() {
        return this.showHud;
    }

    public KeyMappingHolder openKey() {
        return this.openKey;
    }

    public @Nullable KeyMappingHolder useKey() {
        return this.useKey;
    }

}
