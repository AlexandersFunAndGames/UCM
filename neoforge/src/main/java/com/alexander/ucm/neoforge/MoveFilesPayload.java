package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.ClientMoves;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

public record MoveFilesPayload(Map<ResourceLocation, String> files) implements CustomPacketPayload {
	public static final Type<MoveFilesPayload> TYPE = new Type<>(Constants.id("move_files"));
	public static final StreamCodec<ByteBuf, MoveFilesPayload> CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, String, Map<ResourceLocation, String>>map(
		HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.stringUtf8(1 << 22)).map(MoveFilesPayload::new, MoveFilesPayload::files);

	public void handle(IPayloadContext context) {
		ClientMoves.load(files, context.player().registryAccess().createSerializationContext(JsonOps.INSTANCE));
	}

	@Override
	public Type<MoveFilesPayload> type() {
		return TYPE;
	}
}
