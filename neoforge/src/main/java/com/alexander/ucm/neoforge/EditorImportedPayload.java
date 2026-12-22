package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.neoforge.client.editor.PackTransfer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorImportedPayload(EditorPacks.Imported imported) implements CustomPacketPayload {
	public static final Type<EditorImportedPayload> TYPE = new Type<>(Constants.id("editor_imported"));
	public static final StreamCodec<ByteBuf, EditorImportedPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorPacks.Imported::id,
		ByteBufCodecs.BOOL, EditorPacks.Imported::ok,
		ByteBufCodecs.STRING_UTF8, EditorPacks.Imported::message,
		ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), EditorPacks.Imported::shared,
		ByteBufCodecs.VAR_INT, EditorPacks.Imported::count,
		EditorPacks.Imported::new).map(EditorImportedPayload::new, EditorImportedPayload::imported);

	public void handle(IPayloadContext context) {
		PackTransfer.imported(imported);
	}

	@Override
	public Type<EditorImportedPayload> type() {
		return TYPE;
	}
}
