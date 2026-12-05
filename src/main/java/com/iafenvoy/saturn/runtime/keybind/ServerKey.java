package com.iafenvoy.saturn.runtime.keybind;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

public record ServerKey(ResourceLocation key) {
    public static final StreamCodec<ByteBuf, ServerKey> STREAM_CODEC = ResourceLocation.STREAM_CODEC.map(ServerKey::new, ServerKey::key);
}
