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
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// the tag <ns>:material/<name> is the material <ns>:<name>, untagged blocks go by their sound
public final class Materials {
	private static final String FOLDER = "material/";
	// a hit with a weapon of no material, so it isn't taken from the hand of the target
	public static final ResourceLocation NONE = Constants.id("none");
	private static final Map<SoundType, ResourceLocation> SOUNDS = new HashMap<>();

	static {
		sounds("stone", SoundType.STONE, SoundType.NYLIUM, SoundType.BASALT, SoundType.NETHERRACK, SoundType.NETHER_BRICKS, SoundType.NETHER_ORE,
			SoundType.NETHER_GOLD_ORE, SoundType.GILDED_BLACKSTONE, SoundType.LODESTONE, SoundType.ANCIENT_DEBRIS, SoundType.CORAL_BLOCK, SoundType.TUFF,
			SoundType.TUFF_BRICKS, SoundType.POLISHED_TUFF, SoundType.CALCITE, SoundType.DRIPSTONE_BLOCK, SoundType.POINTED_DRIPSTONE, SoundType.DEEPSLATE,
			SoundType.DEEPSLATE_BRICKS, SoundType.DEEPSLATE_TILES, SoundType.POLISHED_DEEPSLATE, SoundType.MUD_BRICKS, SoundType.PACKED_MUD,
			SoundType.DECORATED_POT, SoundType.DECORATED_POT_CRACKED);
		sounds("wood", SoundType.WOOD, SoundType.LADDER, SoundType.SCAFFOLDING, SoundType.BAMBOO, SoundType.BAMBOO_WOOD, SoundType.NETHER_WOOD,
			SoundType.CHERRY_WOOD, SoundType.STEM, SoundType.MANGROVE_ROOTS, SoundType.CHISELED_BOOKSHELF, SoundType.HANGING_SIGN,
			SoundType.NETHER_WOOD_HANGING_SIGN, SoundType.BAMBOO_WOOD_HANGING_SIGN, SoundType.CHERRY_WOOD_HANGING_SIGN);
		sounds("metal", SoundType.METAL, SoundType.ANVIL, SoundType.CHAIN, SoundType.LANTERN, SoundType.NETHERITE_BLOCK, SoundType.COPPER,
			SoundType.COPPER_BULB, SoundType.COPPER_GRATE, SoundType.TRIAL_SPAWNER, SoundType.VAULT, SoundType.HEAVY_CORE);
		sounds("sand", SoundType.SAND, SoundType.SUSPICIOUS_SAND, SoundType.SOUL_SAND);
		sounds("gravel", SoundType.GRAVEL, SoundType.SUSPICIOUS_GRAVEL, SoundType.ROOTED_DIRT, SoundType.SOUL_SOIL, SoundType.MUD,
			SoundType.MUDDY_MANGROVE_ROOTS);
		sounds("glass", SoundType.GLASS, SoundType.AMETHYST, SoundType.AMETHYST_CLUSTER, SoundType.SMALL_AMETHYST_BUD, SoundType.MEDIUM_AMETHYST_BUD,
			SoundType.LARGE_AMETHYST_BUD);
		sounds("plant", SoundType.GRASS, SoundType.WET_GRASS, SoundType.LILY_PAD, SoundType.CROP, SoundType.HARD_CROP, SoundType.SWEET_BERRY_BUSH,
			SoundType.VINE, SoundType.CAVE_VINES, SoundType.WEEPING_VINES, SoundType.TWISTING_VINES, SoundType.GLOW_LICHEN, SoundType.NETHER_WART,
			SoundType.WART_BLOCK, SoundType.FUNGUS, SoundType.ROOTS, SoundType.HANGING_ROOTS, SoundType.NETHER_SPROUTS, SoundType.SHROOMLIGHT,
			SoundType.SPORE_BLOSSOM, SoundType.AZALEA, SoundType.FLOWERING_AZALEA, SoundType.AZALEA_LEAVES, SoundType.CHERRY_LEAVES,
			SoundType.CHERRY_SAPLING, SoundType.BAMBOO_SAPLING, SoundType.PINK_PETALS, SoundType.MOSS, SoundType.MOSS_CARPET, SoundType.BIG_DRIPLEAF,
			SoundType.SMALL_DRIPLEAF, SoundType.SCULK, SoundType.SCULK_VEIN, SoundType.SCULK_SENSOR, SoundType.SCULK_CATALYST, SoundType.SCULK_SHRIEKER);
		sounds("cloth", SoundType.WOOL, SoundType.COBWEB, SoundType.CANDLE, SoundType.SPONGE, SoundType.WET_SPONGE);
		sounds("snow", SoundType.SNOW, SoundType.POWDER_SNOW);
		sounds("slime", SoundType.SLIME_BLOCK, SoundType.HONEY_BLOCK, SoundType.FROGSPAWN, SoundType.FROGLIGHT);
		sounds("bone", SoundType.BONE_BLOCK);
	}

	private static void sounds(String name, SoundType... types) {
		ResourceLocation material = Constants.id(name);
		for (SoundType type : types) SOUNDS.put(type, material);
	}

	@Nullable
	public static ResourceLocation of(EntityType<?> type) {
		return first(type.builtInRegistryHolder().tags().map(TagKey::location));
	}

	@Nullable
	public static ResourceLocation of(ItemStack stack) {
		return first(stack.getTags().map(TagKey::location));
	}

	@Nullable
	public static ResourceLocation of(BlockState state) {
		ResourceLocation tagged = first(state.getTags().map(TagKey::location));
		// air would sound like stone
		if (tagged != null || state.isAir()) return tagged;
		return SOUNDS.get(state.getSoundType());
	}

	@Nullable
	private static ResourceLocation first(Stream<ResourceLocation> tags) {
		return materials(tags).sorted().findFirst().orElse(null);
	}

	private static Stream<ResourceLocation> materials(Stream<ResourceLocation> tags) {
		return tags.filter(tag -> tag.getPath().startsWith(FOLDER)).map(tag -> tag.withPath(tag.getPath().substring(FOLDER.length())));
	}

	// every material the tags give, what can be hit apart from what hits
	public record Known(Set<ResourceLocation> entities, Set<ResourceLocation> items, Set<ResourceLocation> blocks) {
	}

	public static Known known(Stream<ResourceLocation> entityTags, Stream<ResourceLocation> itemTags, Stream<ResourceLocation> blockTags) {
		return new Known(materials(entityTags).collect(Collectors.toSet()), materials(itemTags).collect(Collectors.toSet()),
			Stream.concat(materials(blockTags), SOUNDS.values().stream()).collect(Collectors.toSet()));
	}

	// only once the tags are bound
	public static Known known(HolderLookup.Provider registries) {
		return known(filled(registries, Registries.ENTITY_TYPE), filled(registries, Registries.ITEM), filled(registries, Registries.BLOCK));
	}

	// a tag that was removed stays around empty
	private static <T> Stream<ResourceLocation> filled(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry) {
		return registries.lookupOrThrow(registry).listTags().filter(tag -> tag.size() > 0).map(tag -> tag.key().location());
	}

	private Materials() {
	}
}
