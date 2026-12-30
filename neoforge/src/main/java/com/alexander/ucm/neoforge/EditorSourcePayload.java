package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.script.compile.LoadError;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorSourcePayload(EditorFiles.Source source) implements CustomPacketPayload {
	public static final Type<EditorSourcePayload> TYPE = new Type<>(Constants.id("editor_source"));
	public static final StreamCodec<ByteBuf, LoadError> ERROR = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, LoadError::file,
		ByteBufCodecs.STRING_UTF8, LoadError::path,
		ByteBufCodecs.STRING_UTF8, LoadError::message,
		LoadError::new);
	public static final StreamCodec<ByteBuf, EditorSourcePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorFiles.Source::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorFiles.Source::json,
		ByteBufCodecs.BOOL, EditorFiles.Source::editable,
		ERROR.apply(ByteBufCodecs.list()), EditorFiles.Source::errors,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorFiles.Source::others,
		ERROR.apply(ByteBufCodecs.list()), EditorFiles.Source::failures,
		EditorFiles.Source::new).map(EditorSourcePayload::new, EditorSourcePayload::source);

	public void handle(IPayloadContext context) {
		EditorClient.source(source);
	}

	@Override
	public Type<EditorSourcePayload> type() {
		return TYPE;
	}
}
