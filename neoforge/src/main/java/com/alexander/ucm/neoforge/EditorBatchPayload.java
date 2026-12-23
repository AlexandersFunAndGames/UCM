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

public record EditorBatchPayload(int batch, String pack, List<EditorFiles.Edit> edits) implements CustomPacketPayload {
	public static final Type<EditorBatchPayload> TYPE = new Type<>(Constants.id("editor_batch"));
	public static final int MAX_EDITS = 64;
	private static final StreamCodec<ByteBuf, EditorFiles.Edit> EDIT = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorFiles.Edit::id,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_ID), EditorFiles.Edit::name,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorFiles.Edit::json,
		ByteBufCodecs.stringUtf8(EditorFiles.MAX_JSON), EditorFiles.Edit::base,
		ByteBufCodecs.BOOL, EditorFiles.Edit::rows,
		EditorFiles.Edit::new);
	public static final StreamCodec<ByteBuf, EditorBatchPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, EditorBatchPayload::batch,
		ByteBufCodecs.STRING_UTF8, EditorBatchPayload::pack,
		EDIT.apply(ByteBufCodecs.list(MAX_EDITS)), EditorBatchPayload::edits,
		EditorBatchPayload::new);

	public void handle(IPayloadContext context) {
		ServerPlayer player = (ServerPlayer) context.player();
		EditorFiles.save(player, pack, edits, results -> {
			EditorPacksPayload.send(player, edits.stream().anyMatch(edit -> edit.base().equals("null")), results);
			results.forEach(result -> PacketDistributor.sendToPlayer(player, new EditorResultPayload(batch, result)));
		});
	}

	@Override
	public Type<EditorBatchPayload> type() {
		return TYPE;
	}
}
