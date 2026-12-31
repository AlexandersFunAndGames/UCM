package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.PackMirrors;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EditorMirrorStatePayload(PackMirrors.State state) implements CustomPacketPayload {
	public static final Type<EditorMirrorStatePayload> TYPE = new Type<>(Constants.id("editor_mirror_state"));
	static final StreamCodec<ByteBuf, PackMirrors.State> STATE = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, PackMirrors.State::pack,
		ByteBufCodecs.BOOL, PackMirrors.State::ok,
		ByteBufCodecs.STRING_UTF8, PackMirrors.State::folder,
		ByteBufCodecs.STRING_UTF8, PackMirrors.State::message,
		ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), PackMirrors.State::files,
		PackMirrors.State::new);
	public static final StreamCodec<ByteBuf, EditorMirrorStatePayload> CODEC = STATE.map(EditorMirrorStatePayload::new, EditorMirrorStatePayload::state);

	public void handle(IPayloadContext context) {
		EditorClient.mirror(state);
	}

	@Override
	public Type<EditorMirrorStatePayload> type() {
		return TYPE;
	}
}
