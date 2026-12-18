package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.neoforge.client.move.LocalMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record StunPayload(int ticks) implements CustomPacketPayload {
	public static final Type<StunPayload> TYPE = new Type<>(Constants.id("stun"));
	public static final StreamCodec<ByteBuf, StunPayload> CODEC = ByteBufCodecs.VAR_INT.map(StunPayload::new, StunPayload::ticks);

	public void handle(IPayloadContext context) {
		Hits.stun(context.player(), ticks);
		LocalMoves.stunned();
	}

	@Override
	public Type<StunPayload> type() {
		return TYPE;
	}
}
