package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.script.compile.LoadError;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorFailurePayload(LoadError failure) implements CustomPacketPayload {
	public static final Type<EditorFailurePayload> TYPE = new Type<>(Constants.id("editor_failure"));
	public static final StreamCodec<ByteBuf, EditorFailurePayload> CODEC =
		EditorSourcePayload.ERROR.map(EditorFailurePayload::new, EditorFailurePayload::failure);

	public void handle(IPayloadContext context) {
		if (EditorClient.listener != null) EditorClient.listener.failed(failure);
	}

	@Override
	public Type<EditorFailurePayload> type() {
		return TYPE;
	}
}
