package com.iafenvoy.saturn.runtime.keybind;

import com.iafenvoy.saturn.network.payload.KeybindChangeC2SPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

@EventBusSubscriber(Dist.CLIENT)
public final class KeyMappingHolder {
    private static final List<KeyMappingHolder> HOLDERS = new LinkedList<>();
    private final KeyMapping keyBinding;
    private final List<Consumer<Boolean>> callbacks = new ArrayList<>();
    private @Nullable ServerKey serverKey;
    private boolean pressed;

    public KeyMappingHolder(String name, InputConstants.Type type, int value, KeyMapping.Category category) {
        this(new KeyMapping(name, type, value, category));
    }

    // The order is what a category sorts by: without it KeyMapping#compareTo uses the translated name, which
    // puts "Slot 10" before "Slot 2".
    public KeyMappingHolder(String name, InputConstants.Type type, int value, KeyMapping.Category category, int order) {
        this(new KeyMapping(name, type, value, category, order));
    }

    public KeyMappingHolder(KeyMapping keyBinding) {
        this(keyBinding, true);
    }

    private KeyMappingHolder(KeyMapping keyBinding, boolean register) {
        this.keyBinding = keyBinding;
        if (register) HOLDERS.add(this);
    }

    public static KeyMappingHolder standalone(KeyMapping keyBinding) {
        return new KeyMappingHolder(keyBinding, false);
    }

    public KeyMapping get() {
        return this.keyBinding;
    }

    public boolean isDown() {
        return this.keyBinding.isDown();
    }

    // Straight from the input device: setScreen releases every mapping, and grabMouse's setAll() then
    // re-presses the ones still held, so the mapping's own state lies while a screen is up.
    public boolean isPhysicallyDown() {
        InputConstants.Key bound = this.keyBinding.getKey();
        int value = bound.getValue();
        if (value == InputConstants.UNKNOWN.getValue()) return false;
        Minecraft minecraft = Minecraft.getInstance();
        if (bound.getType() == InputConstants.Type.MOUSE)
            return GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), value) == GLFW.GLFW_PRESS;
        return InputConstants.isKeyDown(minecraft.getWindow(), value);
    }

    public boolean consumeClick() {
        return this.keyBinding.consumeClick();
    }

    public void onStateChange(Consumer<Boolean> callback) {
        this.callbacks.add(callback);
    }

    /**
     * Sends this mapping's press and release transitions to the connected server. Configure on the client
     * during setup and register the same key on the server with {@link KeybindManager#register}.
     */
    public KeyMappingHolder withServerKey(ServerKey key) {
        this.serverKey = Objects.requireNonNull(key);
        return this;
    }

    public void tick() {
        boolean current = this.keyBinding.isDown();
        if (current != this.pressed) {
            this.callbacks.forEach(callback -> callback.accept(current));
            this.pressed = current;
            if (this.serverKey != null && Minecraft.getInstance().getConnection() != null)
                ClientPacketDistributor.sendToServer(new KeybindChangeC2SPayload(this.serverKey, current));
        }
    }

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        HOLDERS.stream().map(KeyMappingHolder::get).forEach(event::register);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        HOLDERS.forEach(KeyMappingHolder::tick);
    }
}
