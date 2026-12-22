package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.neoforge.client.editor.PackTransfer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorExportedPayload(String folder, String message, int size, int from, byte[] bytes) implements CustomPacketPayload {
	public static final Type<EditorExportedPayload> TYPE = new Type<>(Constants.id("editor_exported"));
	public static final StreamCodec<ByteBuf, EditorExportedPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorExportedPayload::folder,
		ByteBufCodecs.STRING_UTF8, EditorExportedPayload::message,
		ByteBufCodecs.VAR_INT, EditorExportedPayload::size,
		ByteBufCodecs.VAR_INT, EditorExportedPayload::from,
		ByteBufCodecs.byteArray(EditorImportPayload.PIECE), EditorExportedPayload::bytes,
		EditorExportedPayload::new);

	public void handle(IPayloadContext context) {
		PackTransfer.receive(this);
	}

	@Override
	public Type<EditorExportedPayload> type() {
		return TYPE;
	}
}
