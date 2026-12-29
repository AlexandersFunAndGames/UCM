package com.alexander.ucm.effect;

import com.alexander.ucm.Constants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// the tag <ns>:material/<name> is the material <ns>:<name>
public final class Materials {
	private static final String FOLDER = "material/";
	// a hit with a weapon of no material, so it isn't taken from the hand of the target
	public static final ResourceLocation NONE = Constants.id("none");

	@Nullable
	public static ResourceLocation of(EntityType<?> type) {
		return first(type.builtInRegistryHolder().tags().map(TagKey::location));
	}

	@Nullable
	public static ResourceLocation of(ItemStack stack) {
		return first(stack.getTags().map(TagKey::location));
	}

	@Nullable
	private static ResourceLocation first(Stream<ResourceLocation> tags) {
		return materials(tags).sorted().findFirst().orElse(null);
	}

	private static Stream<ResourceLocation> materials(Stream<ResourceLocation> tags) {
		return tags.filter(tag -> tag.getPath().startsWith(FOLDER)).map(tag -> tag.withPath(tag.getPath().substring(FOLDER.length())));
	}

	// every material the tags give, what can be hit apart from what hits
	public record Known(Set<ResourceLocation> entities, Set<ResourceLocation> items) {
	}

	public static Known known(Stream<ResourceLocation> entityTags, Stream<ResourceLocation> itemTags) {
		return new Known(materials(entityTags).collect(Collectors.toSet()), materials(itemTags).collect(Collectors.toSet()));
	}

	// only once the tags are bound
	public static Known known(HolderLookup.Provider registries) {
		return known(filled(registries, Registries.ENTITY_TYPE), filled(registries, Registries.ITEM));
	}

	// a tag that was removed stays around empty
	private static <T> Stream<ResourceLocation> filled(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry) {
		return registries.lookupOrThrow(registry).listTags().filter(tag -> tag.size() > 0).map(tag -> tag.key().location());
	}

	private Materials() {
	}
}
