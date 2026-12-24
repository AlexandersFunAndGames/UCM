package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorPackChangedPayload(EditorPacks.Made changed) implements CustomPacketPayload {
	public static final Type<EditorPackChangedPayload> TYPE = new Type<>(Constants.id("editor_pack_changed"));
	public static final StreamCodec<ByteBuf, EditorPackChangedPayload> CODEC = EditorPackMadePayload.MADE.map(EditorPackChangedPayload::new, EditorPackChangedPayload::changed);

	public void handle(IPayloadContext context) {
		EditorClient.changed(changed);
	}

	@Override
	public Type<EditorPackChangedPayload> type() {
		return TYPE;
	}
}
