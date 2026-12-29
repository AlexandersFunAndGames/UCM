package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.SoundEvents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorUploadPayload(String pack, String id, String subtitle, String event) implements CustomPacketPayload {
	public static final Type<EditorUploadPayload> TYPE = new Type<>(Constants.id("editor_upload"));
	public static final StreamCodec<ByteBuf, EditorUploadPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorUploadPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorUploadPayload::id,
		ByteBufCodecs.stringUtf8(SoundEvents.MAX_SUBTITLE), EditorUploadPayload::subtitle,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorUploadPayload::event,
		EditorUploadPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.upload(player, pack, id, EditorPiecePayload.take(player), subtitle, event, result -> {
			EditorPacksPayload.send(player, true, List.of(result));
			PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result));
		});
	}

	@Override
	public Type<EditorUploadPayload> type() {
		return TYPE;
	}
}
