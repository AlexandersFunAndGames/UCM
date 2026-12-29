package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.ClientEffects;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

public record EffectFilesPayload(Map<ResourceLocation, String> files) implements CustomPacketPayload {
	public static final Type<EffectFilesPayload> TYPE = new Type<>(Constants.id("effect_files"));
	public static final StreamCodec<ByteBuf, EffectFilesPayload> CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, String, Map<ResourceLocation, String>>map(
		HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.stringUtf8(1 << 22)).map(EffectFilesPayload::new, EffectFilesPayload::files);

	public void handle(IPayloadContext context) {
		ClientEffects.load(files);
	}

	@Override
	public Type<EffectFilesPayload> type() {
		return TYPE;
	}
}
