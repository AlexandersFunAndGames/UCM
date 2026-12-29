package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.attack.PlayerAttacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.Util;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AttackHoldPayload(boolean down) implements CustomPacketPayload {
	public static final Type<AttackHoldPayload> TYPE = new Type<>(Constants.id("attack_hold"));
	public static final StreamCodec<ByteBuf, AttackHoldPayload> CODEC = ByteBufCodecs.BOOL.map(AttackHoldPayload::new, AttackHoldPayload::down);

	// on the network thread, a server hitch would make the hold look shorter
	public void handle(IPayloadContext context) {
		long at = Util.getMillis();
		context.enqueueWork(() -> PlayerAttacks.hold(context.player(), down, at));
	}

	@Override
	public Type<AttackHoldPayload> type() {
		return TYPE;
	}
}
