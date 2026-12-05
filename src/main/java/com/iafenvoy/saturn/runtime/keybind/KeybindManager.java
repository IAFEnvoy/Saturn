package com.iafenvoy.saturn.runtime.keybind;

import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.ApiStatus;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

public final class KeybindManager {
    private static final Map<ServerKey, BiConsumer<Player, Boolean>> CALLBACKS = new LinkedHashMap<>();

    public static void register(ServerKey key, BiConsumer<Player, Boolean> callback) {
        CALLBACKS.put(key, callback);
    }

    @ApiStatus.Internal
    public static void onReceiveKey(ServerKey key, Player player, boolean pressed) {
        CALLBACKS.getOrDefault(key, (first, second) -> {
        }).accept(player, pressed);
    }
}
