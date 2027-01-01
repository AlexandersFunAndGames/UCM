package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.DamageFiles;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.TagFiles;
import com.alexander.ucm.editor.model.IdSource;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.client.PackKeys;
import com.alexander.ucm.neoforge.client.ClientEffects;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.move.ClientAttacks;
import com.alexander.ucm.neoforge.compat.spells.Spells;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.store.DataTypes;
import com.alexander.ucm.store.Table;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ClientIds {
	private static final Map<IdKind, Collection<String>> CACHE = new EnumMap<>(IdKind.class);
	@Nullable
	private static Map<ResourceLocation, ValueType> types;

	static final IdSource SOURCE = new IdSource() {
		@Override
		public Collection<String> ids(IdKind kind) {
			return ClientIds.ids(kind);
		}

		@Override
		public Map<ResourceLocation, ValueType> types() {
			return ClientIds.types();
		}

		@Override
		public Collection<String> animationValues(ResourceLocation animation) {
			return ClientAnimations.values(animation).keySet();
		}

		@Override
		public ValueType keyType(ResourceLocation key) {
			return params("data/").filter(file -> file.id().equals(key.withPrefix("data/").toString())).findFirst()
				.map(file -> ValueType.parse(file.params().get("type"), key.getNamespace(), types())).orElse(null);
		}

		@Override
		public ValueType returns(ResourceLocation function) {
			return listed(Scripts.FUNCTIONS).filter(file -> file.id().equals(function.withPrefix(Scripts.FUNCTIONS).toString())).findFirst()
				.map(file -> ValueType.parse(file.returns(), function.getNamespace(), types())).orElse(null);
		}

		@Override
		public Component label(IdKind kind, String id) {
			if ((kind == IdKind.VALUE_TYPE || kind == IdKind.DATA_TYPE) && id.indexOf(':') >= 0) return typeName(id);
			return kind == IdKind.KEY ? Component.literal(PackKeys.name(id)) : IdSource.super.label(kind, id);
		}
	};

	public static Collection<String> ids(IdKind kind) {
		// not cached, a server reload can change the pack keys
		return kind == IdKind.KEY ? load(kind) : CACHE.computeIfAbsent(kind, ClientIds::load);
	}

	static void clear() {
		CACHE.clear();
		types = null;
	}

	// without the namespace when no other type shares the name
	static Component typeName(String id) {
		ResourceLocation type = ResourceLocation.parse(id);
		boolean shared = types().keySet().stream().filter(other -> other.getPath().equals(type.getPath())).count() > 1;
		return Component.literal(shared ? id : type.getPath());
	}

	static Map<ResourceLocation, ValueType> types() {
		if (types != null) return types;
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		// a type without fields has no params either, errors tell a broken one apart
		EditorClient.files.stream().filter(file -> file.errors() == 0 && ResourceLocation.parse(file.id()).getPath().startsWith(DataTypes.TYPES)).forEach(file -> {
			JsonObject fields = new JsonObject(), json = new JsonObject();
			file.params().forEach((name, type) -> {
				JsonObject field = new JsonObject();
				field.addProperty("type", type);
				fields.add(name, field);
			});
			json.add("fields", fields);
			files.put(ResourceLocation.parse(file.id()), json);
		});
		types = DataTypes.load(files, new ArrayList<>());
		return types;
	}

	// files that didn't load have none
	private static Stream<EditorFiles.File> params(String folder) {
		return listed(folder).filter(file -> !file.params().isEmpty());
	}

	private static Stream<EditorFiles.File> listed(String folder) {
		return EditorClient.files.stream().filter(file -> ResourceLocation.parse(file.id()).getPath().startsWith(folder));
	}

	private static Collection<String> load(IdKind kind) {
		return switch (kind) {
			case ACTIVITY -> names(BuiltInRegistries.ACTIVITY);
			case ANIMATION -> scripted(ClientAnimations.ids());
			case ANIMATION_VALUE -> ClientAnimations.ids().stream().flatMap(id -> ClientAnimations.values(id).keySet().stream()).distinct().sorted().toList();
			case ATTACK -> scripted(ClientAttacks.attacks().attacks().keySet());
			case ATTRIBUTE -> names(BuiltInRegistries.ATTRIBUTE);
			case BLOCK -> names(BuiltInRegistries.BLOCK);
			case BLOCKS -> tagged(BuiltInRegistries.BLOCK);
			case CUSTOM_EFFECT -> files(EffectFile.EFFECTS);
			case CUSTOM_PARTICLE -> files(ParticleFile.PARTICLES);
			// saved ones load the next time the world opens
			case DAMAGE_TYPE -> Stream.concat(names(damageTypes()).stream(), files(DamageFiles.TYPES).stream()).distinct().sorted().toList();
			case DATA_KEY -> files("data/");
			case DATA_TYPE -> sorted(types().keySet().stream());
			case EFFECT -> names(BuiltInRegistries.MOB_EFFECT);
			case ENTITY -> names(BuiltInRegistries.ENTITY_TYPE);
			case ENTITIES -> tagged(BuiltInRegistries.ENTITY_TYPE);
			case FIELD -> types().values().stream().flatMap(type -> type.fields().keySet().stream()).distinct().sorted().toList();
			case FUNCTION -> files("functions/");
			case ITEM -> tagged(BuiltInRegistries.ITEM);
			case ITEM_ID -> names(BuiltInRegistries.ITEM);
			case KEY -> PackKeys.ids();
			case LEVEL -> sorted(Minecraft.getInstance().getConnection().levels().stream().map(ResourceKey::location));
			// blade touches go by the block's material, in the same filter
			case ENTITY_MATERIAL -> {
				Materials.Known known = Materials.known(Minecraft.getInstance().getConnection().registryAccess());
				yield sorted(Stream.concat(known.entities().stream(), known.blocks().stream()).distinct());
			}
			case ITEM_MATERIAL -> sorted(Materials.known(Minecraft.getInstance().getConnection().registryAccess()).items().stream());
			case MEMORY -> names(BuiltInRegistries.MEMORY_MODULE_TYPE);
			case PARTICLE -> names(BuiltInRegistries.PARTICLE_TYPE);
			case PARTICLE_SPRITE -> {
				var atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
				yield sorted(atlas.getTextures().keySet().stream().filter(id -> !id.equals(MissingTextureAtlasSprite.getLocation())));
			}
			case SOUND -> sorted(Stream.concat(BuiltInRegistries.SOUND_EVENT.keySet().stream(),
				Minecraft.getInstance().getSoundManager().getAvailableSounds().stream()).distinct());
			case SPELL -> Spells.ids().stream().map(ResourceLocation::toString).toList();
			case STATE -> sorted(ClientEffects.states().stream());
			case TABLE -> files(Table.TABLES);
			case BODY_SIDE, COMBINE, ENTITY_KINDS, HAND, HITBOX_SHAPE, HOLDING_HAND, OPERATION, PROPERTY, SLOT, SLOT_GROUP, SOUND_SOURCE, SPOT_DIRECTION,
				MOLANG_ANGLE, MOLANG_BLEND, MOLANG_DICE, MOLANG_NUMBER, MOLANG_PAIR, MOLANG_QUERY, MOLANG_RANDOM -> IdSource.COMMON.ids(kind);
			case FIRST_PERSON -> Stream.concat(IdSource.COMMON.ids(kind).stream(), ids(IdKind.ANIMATION).stream()).toList();
			case VALUE_TYPE -> Stream.concat(IdSource.COMMON.ids(kind).stream(), ids(IdKind.DATA_TYPE).stream()).toList();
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
