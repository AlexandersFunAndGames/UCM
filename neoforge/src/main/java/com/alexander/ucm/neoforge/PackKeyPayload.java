package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.input.HeldKeys;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PackKeyPayload(ResourceLocation key, boolean down) implements CustomPacketPayload {
	public static final Type<PackKeyPayload> TYPE = new Type<>(Constants.id("pack_key"));
	public static final StreamCodec<ByteBuf, PackKeyPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, PackKeyPayload::key,
		ByteBufCodecs.BOOL, PackKeyPayload::down,
		PackKeyPayload::new);

	public void handle(IPayloadContext context) {
		HeldKeys.set(context.player(), key, down);
	}

	@Override
	public Type<PackKeyPayload> type() {
		return TYPE;
	}
}
