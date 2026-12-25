package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.store.Table;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

final class ClientIds {
	private static final Map<IdKind, Collection<String>> CACHE = new EnumMap<>(IdKind.class);

	static Collection<String> ids(IdKind kind) {
		return CACHE.computeIfAbsent(kind, ClientIds::load);
	}

	static void clear() {
		CACHE.clear();
	}

	private static Collection<String> load(IdKind kind) {
		return switch (kind) {
			case ACTIVITY -> names(BuiltInRegistries.ACTIVITY);
			case ANIMATION -> scripted(ClientAnimations.ids());
			case ATTACK -> scripted(ClientAttacks.attacks().attacks().keySet());
			case ATTRIBUTE -> names(BuiltInRegistries.ATTRIBUTE);
			case BLOCK -> tagged(BuiltInRegistries.BLOCK);
			case DAMAGE_TYPE -> names(Minecraft.getInstance().getConnection().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE));
			case DATA_KEY -> files("data/");
			case EFFECT -> names(BuiltInRegistries.MOB_EFFECT);
			case ENTITY -> names(BuiltInRegistries.ENTITY_TYPE);
			case ENTITIES -> tagged(BuiltInRegistries.ENTITY_TYPE);
			case FUNCTION -> files("functions/");
			case ITEM -> tagged(BuiltInRegistries.ITEM);
			case KEY -> files(PackKey.KEYS);
			case MEMORY -> names(BuiltInRegistries.MEMORY_MODULE_TYPE);
			case PARTICLE -> names(BuiltInRegistries.PARTICLE_TYPE);
			case PARTICLE_SPRITE -> sorted(((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getTextures().keySet().stream()
				.filter(id -> !id.equals(MissingTextureAtlasSprite.getLocation())));
			case SOUND -> names(BuiltInRegistries.SOUND_EVENT);
			case TABLE -> files(Table.TABLES);
			case COMBINE, ENTITY_KINDS, OPERATION, PROPERTY, SOUND_SOURCE -> IdSource.COMMON.ids(kind);
		};
	}

	private static List<String> scripted(Collection<ResourceLocation> ids) {
		return ids.stream().map(id -> id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString()).sorted().toList();
	}

	private static List<String> names(Registry<?> registry) {
		return sorted(registry.keySet().stream());
	}

	private static List<String> tagged(Registry<?> registry) {
		return Stream.concat(names(registry).stream(), registry.getTagNames().map(tag -> "#" + tag.location()).sorted()).toList();
	}

	private static List<String> sorted(Stream<ResourceLocation> ids) {
		return ids.map(ResourceLocation::toString).sorted().toList();
	}

	private static List<String> files(String folder) {
		return sorted(EditorClient.files.stream()
			.map(file -> ResourceLocation.parse(file.id()))
			.filter(id -> id.getPath().startsWith(folder))
			.map(id -> id.withPath(id.getPath().substring(folder.length()))));
	}

	private ClientIds() {
	}
}
