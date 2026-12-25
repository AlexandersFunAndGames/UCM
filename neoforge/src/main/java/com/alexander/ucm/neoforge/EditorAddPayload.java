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

public record EditorAddPayload(String pack, String id) implements CustomPacketPayload {
	public static final Type<EditorAddPayload> TYPE = new Type<>(Constants.id("editor_add"));
	public static final StreamCodec<ByteBuf, EditorAddPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAddPayload::pack,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorAddPayload::id,
		EditorAddPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.add(player, pack, id, result -> {
			EditorPacksPayload.send(player, true, List.of(result));
			PacketDistributor.sendToPlayer(player, new EditorResultPayload(0, result));
		});
	}

	@Override
	public Type<EditorAddPayload> type() {
		return TYPE;
	}
}
