package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.move.LockOn;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record LockOnPayload(int target) implements CustomPacketPayload {
	public static final Type<LockOnPayload> TYPE = new Type<>(Constants.id("lock_on"));
	public static final StreamCodec<ByteBuf, LockOnPayload> CODEC = ByteBufCodecs.VAR_INT.map(LockOnPayload::new, LockOnPayload::target);

	public void handle(IPayloadContext context) {
		if (target == LockOn.NOBODY || UCMConfig.LOCK_ON.get()) LockOn.request((ServerPlayer) context.player(), target);
	}

	@Override
	public Type<LockOnPayload> type() {
		return TYPE;
	}
}
