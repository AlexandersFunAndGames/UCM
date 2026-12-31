package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;

public record EditorOpenPayload(List<EditorFiles.File> files) implements CustomPacketPayload {
	public static final Type<EditorOpenPayload> TYPE = new Type<>(Constants.id("editor_open"));
	// composite stops at seven, so returns goes around it
	private static final StreamCodec<ByteBuf, EditorFiles.File> LISTED = NeoForgeStreamCodecs.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorFiles.File::id,
		ByteBufCodecs.STRING_UTF8, EditorFiles.File::pack,
		ByteBufCodecs.BOOL, EditorFiles.File::editable,
		ByteBufCodecs.VAR_INT, EditorFiles.File::errors,
		ByteBufCodecs.VAR_LONG, EditorFiles.File::changed,
		ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8), EditorFiles.File::params,
		ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_LONG), EditorFiles.File::packs,
		EditorFiles.File::new);
	public static final StreamCodec<ByteBuf, EditorFiles.File> FILE = StreamCodec.composite(
		LISTED, Function.identity(),
		ByteBufCodecs.STRING_UTF8, EditorFiles.File::returns,
		EditorFiles.File::returning);
	public static final StreamCodec<ByteBuf, EditorOpenPayload> CODEC = FILE.apply(ByteBufCodecs.list()).map(EditorOpenPayload::new, EditorOpenPayload::files);

	public void handle(IPayloadContext context) {
		EditorClient.open(files);
	}

	@Override
	public Type<EditorOpenPayload> type() {
		return TYPE;
	}
}
