package com.iafenvoy.saturn.runtime.wheel;

import com.iafenvoy.saturn.Saturn;
import com.iafenvoy.saturn.api.wheel.WheelDefinition;
import com.iafenvoy.saturn.api.wheel.WheelMode;
import com.iafenvoy.saturn.registry.SaturnKeyMappings;
import com.iafenvoy.saturn.screen.wheel.WheelSelectionEntry;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Client-side registry for separately opened wheel definitions. */
public final class WheelDefinitions {
    public static final Identifier DEFAULT_ID = Identifier.fromNamespaceAndPath(Saturn.MOD_ID, "default");
    public static final WheelDefinition DEFAULT = new WheelDefinition(DEFAULT_ID, List.of(), WheelMode.TRIGGER, true,
            SaturnKeyMappings.WHEEL, SaturnKeyMappings.WHEEL_USE);
    private static final Map<Identifier, WheelDefinition> DEFINITIONS = new LinkedHashMap<>();

    static {
        DEFINITIONS.put(DEFAULT.id(), DEFAULT);
    }

    private WheelDefinitions() {
    }

    /** Register on the client mod event bus before entering a world. Register the key mappings normally. */
    public static synchronized void register(WheelDefinition definition) {
        if (definition.sources().isEmpty()) throw new IllegalArgumentException("Wheel has no sources: " + definition.id());
        if (DEFINITIONS.putIfAbsent(definition.id(), definition) != null)
            throw new IllegalArgumentException("Duplicate wheel definition: " + definition.id());
        if (definition.showHud()) WheelSelectionEntry.register(definition);
    }

    public static synchronized List<WheelDefinition> all() {
        return List.copyOf(DEFINITIONS.values());
    }

    public static synchronized @Nullable WheelDefinition byId(Identifier id) {
        return DEFINITIONS.get(id);
    }

}
