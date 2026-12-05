package com.iafenvoy.saturn.runtime.keybind;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public record ServerKey(Identifier key) {
    public static final StreamCodec<ByteBuf, ServerKey> STREAM_CODEC = Identifier.STREAM_CODEC.map(ServerKey::new, ServerKey::key);
}
