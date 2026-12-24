package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.anim.MobAttack;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record AnimationEditorPayload(List<MobAttack> attacks, List<EditorFiles.File> files) implements CustomPacketPayload {
	public static final Type<AnimationEditorPayload> TYPE = new Type<>(Constants.id("animation_editor"));
	private static final StreamCodec<RegistryFriendlyByteBuf, MobAttack.Phase> PHASE = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(MobAttack.MAX_NAME), MobAttack.Phase::name,
		ByteBufCodecs.FLOAT, MobAttack.Phase::seconds,
		ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(MobAttack.MAX_ANIMATIONS)), MobAttack.Phase::animations,
		MobAttack.Phase::new);
	private static final StreamCodec<RegistryFriendlyByteBuf, MobAttack> ATTACK = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, MobAttack::goal,
		ByteBufCodecs.registry(Registries.ENTITY_TYPE).apply(ByteBufCodecs.list(MobAttack.MAX_TYPES)), MobAttack::types,
		PHASE.apply(ByteBufCodecs.list(MobAttack.MAX_PHASES)), MobAttack::phases,
		MobAttack::new);
	public static final StreamCodec<RegistryFriendlyByteBuf, AnimationEditorPayload> CODEC = StreamCodec.composite(
		ATTACK.apply(ByteBufCodecs.list(MobAttack.MAX)), AnimationEditorPayload::attacks,
		EditorOpenPayload.FILE.apply(ByteBufCodecs.list()), AnimationEditorPayload::files,
		AnimationEditorPayload::new);

	public void handle(IPayloadContext context) {
		EditorClient.mobAttacks = attacks;
		EditorClient.files = files;
		EditorClient.openAnimations();
	}

	@Override
	public Type<AnimationEditorPayload> type() {
		return TYPE;
	}
}
