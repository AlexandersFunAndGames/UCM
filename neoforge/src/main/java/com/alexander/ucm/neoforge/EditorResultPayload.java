package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorResultPayload(EditorFiles.Result result) implements CustomPacketPayload {
	public static final Type<EditorResultPayload> TYPE = new Type<>(Constants.id("editor_result"));
	public static final StreamCodec<ByteBuf, EditorResultPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorFiles.Result::id,
		ByteBufCodecs.BOOL, EditorFiles.Result::ok,
		ByteBufCodecs.STRING_UTF8, EditorFiles.Result::message,
		EditorSourcePayload.ERROR.apply(ByteBufCodecs.list()), EditorFiles.Result::errors,
		EditorOpenPayload.FILE.apply(ByteBufCodecs.list()), EditorFiles.Result::files,
		EditorFiles.Result::new).map(EditorResultPayload::new, EditorResultPayload::result);

	public void handle(IPayloadContext context) {
		EditorClient.result(result);
	}

	@Override
	public Type<EditorResultPayload> type() {
		return TYPE;
	}
}
