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

public record EditorSectionPayload(String id, String json, String refused, List<LoadError> errors) implements CustomPacketPayload {
	public static final Type<EditorSectionPayload> TYPE = new Type<>(Constants.id("editor_section"));
	public static final StreamCodec<ByteBuf, EditorSectionPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorSectionPayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorSectionPayload::json,
		ByteBufCodecs.STRING_UTF8, EditorSectionPayload::refused,
		EditorSourcePayload.ERROR.apply(ByteBufCodecs.list()), EditorSectionPayload::errors,
		EditorSectionPayload::new);

	public void handle(IPayloadContext context) {
		if (EditorClient.listener != null) EditorClient.listener.section(this);
	}

	@Override
	public Type<EditorSectionPayload> type() {
		return TYPE;
	}
}
