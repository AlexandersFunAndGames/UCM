package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

public record AnimationFilesPayload(Map<ResourceLocation, String> files) implements CustomPacketPayload {
	public static final Type<AnimationFilesPayload> TYPE = new Type<>(Constants.id("animation_files"));
	public static final StreamCodec<ByteBuf, AnimationFilesPayload> CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, String, Map<ResourceLocation, String>>map(
		HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.stringUtf8(1 << 22)).map(AnimationFilesPayload::new, AnimationFilesPayload::files);

	public void handle(IPayloadContext context) {
		ClientAnimations.load(files);
	}

	@Override
	public Type<AnimationFilesPayload> type() {
		return TYPE;
	}
}
