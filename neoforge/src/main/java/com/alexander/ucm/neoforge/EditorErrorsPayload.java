package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.script.compile.LoadError;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorErrorsPayload(int edit, String id, List<LoadError> errors) implements CustomPacketPayload {
	public static final Type<EditorErrorsPayload> TYPE = new Type<>(Constants.id("editor_errors"));
	public static final StreamCodec<ByteBuf, EditorErrorsPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, EditorErrorsPayload::edit,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorErrorsPayload::id,
		EditorSourcePayload.ERROR.apply(ByteBufCodecs.list()), EditorErrorsPayload::errors,
		EditorErrorsPayload::new);

	public void handle(IPayloadContext context) {
		if (EditorClient.listener != null) EditorClient.listener.checked(edit, id, errors);
	}

	@Override
	public Type<EditorErrorsPayload> type() {
		return TYPE;
	}
}
