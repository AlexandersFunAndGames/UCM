package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.EditorPacks;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Set;

public record EditorPacksPayload(List<EditorPacks.Pack> packs) implements CustomPacketPayload {
	public static final Type<EditorPacksPayload> TYPE = new Type<>(Constants.id("editor_packs"));
	private static final StreamCodec<ByteBuf, EditorPacks.Pack> PACK = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, EditorPacks.Pack::id,
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_NAME), EditorPacks.Pack::name,
		ByteBufCodecs.stringUtf8(EditorPacks.MAX_DESCRIPTION), EditorPacks.Pack::description,
		ByteBufCodecs.STRING_UTF8, EditorPacks.Pack::namespace,
		ByteBufCodecs.VAR_INT, EditorPacks.Pack::files,
		ByteBufCodecs.VAR_LONG, EditorPacks.Pack::icon,
		EditorPacks.Pack::new);
	public static final StreamCodec<ByteBuf, EditorPacksPayload> CODEC = PACK.apply(ByteBufCodecs.list()).map(EditorPacksPayload::new, EditorPacksPayload::packs);

	private static final Set<String> CHANGES = Set.of("ucm.editor.copied", "ucm.editor.shadowed", "ucm.editor.pack.gone", "ucm.editor.reload_failed");

	static void send(ServerPlayer player, boolean fresh, List<EditorFiles.Result> results) {
		if (results.stream().anyMatch(result -> fresh && result.ok() || CHANGES.contains(result.message()))) send(player);
	}

	static void send(ServerPlayer player) {
		PacketDistributor.sendToPlayer(player, new EditorPacksPayload(EditorFiles.allowed(player) ? EditorPacks.list(player.server) : List.of()));
	}

	public void handle(IPayloadContext context) {
		EditorClient.packs(packs);
	}

	@Override
	public Type<EditorPacksPayload> type() {
		return TYPE;
	}
}
