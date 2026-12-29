package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.DamageFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.PackKeys;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ClientIds {
	private static final Map<IdKind, Collection<String>> CACHE = new EnumMap<>(IdKind.class);

	static final IdSource SOURCE = new IdSource() {
		@Override
		public Collection<String> ids(IdKind kind) {
			return ClientIds.ids(kind);
		}

		@Override
		public Component label(IdKind kind, String id) {
			return kind == IdKind.KEY ? Component.literal(PackKeys.name(id)) : IdSource.super.label(kind, id);
		}
	};

	public static Collection<String> ids(IdKind kind) {
		// not cached, a server reload can change the pack keys
		return kind == IdKind.KEY ? load(kind) : CACHE.computeIfAbsent(kind, ClientIds::load);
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
			case BLOCK -> names(BuiltInRegistries.BLOCK);
			case BLOCKS -> tagged(BuiltInRegistries.BLOCK);
			// saved ones load the next time the world opens
			case DAMAGE_TYPE -> Stream.concat(names(damageTypes()).stream(), files(DamageFiles.TYPES).stream()).distinct().sorted().toList();
			case DATA_KEY -> files("data/");
			case EFFECT -> names(BuiltInRegistries.MOB_EFFECT);
			case ENTITY -> names(BuiltInRegistries.ENTITY_TYPE);
			case ENTITIES -> tagged(BuiltInRegistries.ENTITY_TYPE);
			case FUNCTION -> files("functions/");
			case ITEM -> tagged(BuiltInRegistries.ITEM);
			case ITEM_ID -> names(BuiltInRegistries.ITEM);
			case KEY -> PackKeys.ids();
			case LEVEL -> sorted(Minecraft.getInstance().getConnection().levels().stream().map(ResourceKey::location));
			case MEMORY -> names(BuiltInRegistries.MEMORY_MODULE_TYPE);
			case PARTICLE -> names(BuiltInRegistries.PARTICLE_TYPE);
			case PARTICLE_SPRITE -> {
				var atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
				yield sorted(atlas.getTextures().keySet().stream().filter(id -> !id.equals(MissingTextureAtlasSprite.getLocation())));
			}
			case SOUND -> sorted(Stream.concat(BuiltInRegistries.SOUND_EVENT.keySet().stream(),
				Minecraft.getInstance().getSoundManager().getAvailableSounds().stream()).distinct());
			case TABLE -> files(Table.TABLES);
			case COMBINE, ENTITY_KINDS, HAND, OPERATION, PROPERTY, SLOT, SOUND_SOURCE, VALUE_TYPE -> IdSource.COMMON.ids(kind);
		};
	}

	private static Registry<DamageType> damageTypes() {
		return Minecraft.getInstance().getConnection().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
	}

	static boolean loadedDamageType(String id) {
		return damageTypes().containsKey(ResourceLocation.parse(id));
	}

	static List<String> damageTags() {
		return tagged(damageTypes()).stream().filter(id -> id.startsWith("#")).toList();
	}

	private static List<String> scripted(Collection<ResourceLocation> ids) {
		return ids.stream()
			.map(id -> id.getNamespace().equals(Constants.MOD_ID) ? id.getPath() : id.toString())
			.sorted().toList();
	}

	private static List<String> names(Registry<?> registry) {
		return sorted(registry.keySet().stream());
	}

	private static <T> List<String> tagged(Registry<T> registry) {
		String folder = Registries.tagsDirPath(registry.key()) + "/";
		Set<String> saved = EditorClient.files.stream().map(EditorFiles.File::id).collect(Collectors.toSet());
		return Stream.concat(names(registry).stream(), registry.getTags()
			.filter(tag -> TagFiles.isLive(tag.getFirst(), tag.getSecond()) || saved.contains(tag.getFirst().location().withPrefix(folder).toString()))
			.map(tag -> "#" + tag.getFirst().location()).sorted()).toList();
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
