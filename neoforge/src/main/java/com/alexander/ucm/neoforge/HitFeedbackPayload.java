package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.move.HitFeedback;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record HitFeedbackPayload(int freeze, float shake) implements CustomPacketPayload {
	public static final Type<HitFeedbackPayload> TYPE = new Type<>(Constants.id("hit_feedback"));
	public static final StreamCodec<ByteBuf, HitFeedbackPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, HitFeedbackPayload::freeze,
		ByteBufCodecs.FLOAT, HitFeedbackPayload::shake,
		HitFeedbackPayload::new);

	public void handle(IPayloadContext context) {
		HitFeedback.interrupted(freeze, shake);
	}

	@Override
	public Type<HitFeedbackPayload> type() {
		return TYPE;
	}
}
