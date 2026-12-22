package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorSavePayload(String pack, String id, String json, String base) implements CustomPacketPayload {
	public static final Type<EditorSavePayload> TYPE = new Type<>(Constants.id("editor_save"));
	public static final StreamCodec<ByteBuf, EditorSavePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorSavePayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorSavePayload::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorSavePayload::json,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorSavePayload::base,
		EditorSavePayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.save(player, pack, id, json, base, result -> {
			EditorPacksPayload.send(player, base.equals("null"), List.of(result));
			PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result));
		});
	}

	@Override
	public Type<EditorSavePayload> type() {
		return TYPE;
	}
}
