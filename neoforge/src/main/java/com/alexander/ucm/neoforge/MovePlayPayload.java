package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MovePlayPayload(ResourceLocation move, int played) implements CustomPacketPayload {
	public static final Type<MovePlayPayload> TYPE = new Type<>(Constants.id("move_play"));
	public static final StreamCodec<ByteBuf, MovePlayPayload> CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, MovePlayPayload::move,
		ByteBufCodecs.VAR_INT, MovePlayPayload::played,
		MovePlayPayload::new);

	public void handle(IPayloadContext context) {
		LocalMoves.play(move, played);
	}

	@Override
	public Type<MovePlayPayload> type() {
		return TYPE;
	}
}
