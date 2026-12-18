package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.PlayerMoves;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record MoveHitPayload(int sequence, int phase, List<Integer> targets) implements CustomPacketPayload {
	public static final Type<MoveHitPayload> TYPE = new Type<>(Constants.id("move_hit"));
	public static final StreamCodec<ByteBuf, MoveHitPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MoveHitPayload::sequence,
		ByteBufCodecs.VAR_INT, MoveHitPayload::phase,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(Hits.MAX_TARGETS)), MoveHitPayload::targets,
		MoveHitPayload::new);

	public void handle(IPayloadContext context) {
		PlayerMoves.hit(context.player(), sequence, phase, targets);
	}

	@Override
	public Type<MoveHitPayload> type() {
		return TYPE;
	}
}
