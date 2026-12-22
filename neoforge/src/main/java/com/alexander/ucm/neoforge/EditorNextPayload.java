package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.editor.PackTransfer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// asks for the piece at from. sending all at once would delay keepalives until the player is kicked
public record EditorNextPayload(int from) implements CustomPacketPayload {
	public static final Type<EditorNextPayload> TYPE = new Type<>(Constants.id("editor_next"));
	public static final StreamCodec<ByteBuf, EditorNextPayload> CODEC = ByteBufCodecs.VAR_INT.map(EditorNextPayload::new, EditorNextPayload::from);

	public void handle(IPayloadContext context) {
		if (context.flow().isClientbound()) PackTransfer.next(from);
		else EditorExportPayload.next((ServerPlayer) context.player(), from);
	}

	@Override
	public Type<EditorNextPayload> type() {
		return TYPE;
	}
}
