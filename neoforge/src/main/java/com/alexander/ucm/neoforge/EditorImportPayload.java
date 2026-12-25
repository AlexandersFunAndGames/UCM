package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record EditorImportPayload(String file, EditorPacks.Choice choice) implements CustomPacketPayload {
	public static final Type<EditorImportPayload> TYPE = new Type<>(Constants.id("editor_import"));
	public static final StreamCodec<FriendlyByteBuf, EditorImportPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_NAME), EditorImportPayload::file,
		NeoForgeStreamCodecs.enumCodec(EditorPacks.Choice.class), EditorImportPayload::choice,
		EditorImportPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorPacks.importZip(player, file, EditorPiecePayload.take(player), choice, imported -> {
			if (!imported.id().isEmpty()) {
				EditorPacksPayload.send(player);
				PacketDistributor.sendToPlayer(player, new EditorResultPayload(0,
					new EditorFiles.Result(imported.id(), true, "", List.of(), EditorFiles.list(player.server), List.of())));
			}
			PacketDistributor.sendToPlayer(player, new EditorImportedPayload(imported));
		});
	}

	@Override
	public Type<EditorImportPayload> type() {
		return TYPE;
	}
}
