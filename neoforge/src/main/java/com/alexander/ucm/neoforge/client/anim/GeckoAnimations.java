package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.GeckoJson;
import com.alexander.ucm.mixin.geckolib.AnimationControllerAccessor;
import com.alexander.ucm.mixin.geckolib.EntityRenderDispatcherAccessor;
import com.alexander.ucm.mixin.geckolib.SingletonAnimatableInstanceCacheAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.state.States;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationProcessor.QueuedAnimation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// only load this class when geckolib is installed
public final class GeckoAnimations {
	private record Replacement(JsonObject json, Animation animation) {
	}

	// per original, by state
	private static Map<Original, Map<ResourceLocation, Replacement>> replacements = Map.of();

	private record Animated(GeoModel<GeoAnimatable> model, GeoAnimatable animatable, Map<ResourceLocation, States.On> states) {
		private List<ResourceLocation> files() {
			return Stream.concat(Stream.of(model.getAnimationResource(animatable)), Stream.of(model.getAnimationResourceFallbacks(animatable)))
				.filter(Objects::nonNull)
				.toList();
		}

		@Nullable
		private Original original(String name) {
			return files().stream().map(file -> new Original(file, name)).filter(original -> playing(original, states) != null).findFirst().orElse(null);
		}
	}

	static void replace(Map<com.alexander.ucm.anim.Animation, JsonObject> copies) {
		Map<Original, Map<ResourceLocation, Replacement>> before = replacements, next = new HashMap<>();
		copies.forEach((copy, json) -> {
			Original original = copy.copyOf();
			Replacement old = before.getOrDefault(original, Collections.emptyMap()).get(copy.state());
			if (old != null && old.json.equals(json)) {
				next.computeIfAbsent(original, o -> new HashMap<>()).put(copy.state(), old);
				return;
			}
			JsonObject list = new JsonObject();
			list.add(original.animation(), GeckoJson.toGecko(json));
			// geckolib throws on molang it can't read, don't crash the payload handler
			try {
				Animation baked = KeyFramesAdapter.GEO_GSON.fromJson(list, BakedAnimations.class).getAnimation(original.animation());
				if (baked != null) next.computeIfAbsent(original, o -> new HashMap<>()).put(copy.state(), new Replacement(json, baked));
			} catch (RuntimeException e) {
				Constants.LOGGER.warn("GeckoLib couldn't read the copy of {} in {}, using the mod's original", original.animation(), original.file(), e);
			}
		});
		replacements = next;
		Set<Original> changed = Stream.concat(before.keySet().stream(), next.keySet().stream())
			.filter(original -> !Objects.equals(before.get(original), next.get(original)))
			.collect(Collectors.toSet());
		if (changed.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			for (Entity entity : mc.level.entitiesForRendering()) swap(entity, PlatformHelper.getInstance().states(entity).on(), changed);
		}
		// replaced renderers keep managers by entity id, even after the entity or world is gone
		for (EntityRenderer<?> renderer : ((EntityRenderDispatcherAccessor) mc.getEntityRenderDispatcher()).ucm$getRenderers().values()) {
			if (!(renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced)) continue;
			if (!(replaced.getAnimatable().getAnimatableInstanceCache() instanceof SingletonAnimatableInstanceCache cache)) continue;
			((SingletonAnimatableInstanceCacheAccessor) cache).ucm$getManagers().long2ObjectEntrySet().forEach(entry -> {
				// the live ones were swapped above, with their states
				if (mc.level == null || mc.level.getEntity((int) entry.getLongKey()) == null)
					changeOver(animated(replaced, Map.of()), entry.getValue(), changed);
			});
		}
	}

	static void statesChanged(Entity entity, Map<ResourceLocation, States.On> on) {
		Set<Original> stated = replacements.entrySet().stream()
			.filter(entry -> entry.getValue().keySet().stream().anyMatch(Objects::nonNull))
			.map(Map.Entry::getKey)
			.collect(Collectors.toSet());
		if (!stated.isEmpty()) swap(entity, on, stated);
	}

	private static void swap(Entity entity, Map<ResourceLocation, States.On> on, Set<Original> changed) {
		Animated animated = animated(entity, on);
		if (animated != null) changeOver(animated, animated.animatable.getAnimatableInstanceCache().getManagerForId(entity.getId()), changed);
	}

	// swap in place, a reset would restart finished controllers and miss paused ones
	private static void changeOver(Animated animated, AnimatableManager<?> manager, Set<Original> changed) {
		for (AnimationController<?> controller : manager.getAnimationControllers().values()) {
			AnimationControllerAccessor accessor = (AnimationControllerAccessor) controller;
			QueuedAnimation current = controller.getCurrentAnimation();
			if (current != null) accessor.ucm$setCurrentAnimation(changeOver(animated, current, changed));
			accessor.ucm$setAnimationQueue(accessor.ucm$getAnimationQueue().stream()
				.map(next -> changeOver(animated, next, changed))
				.collect(Collectors.toCollection(LinkedList::new)));
		}
	}

	private static QueuedAnimation changeOver(Animated animated, QueuedAnimation playing, Set<Original> changed) {
		Original original = animated.original(playing.animation().name());
		return original != null && changed.contains(original) ? new QueuedAnimation(playing(original, animated.states), playing.loopType()) : playing;
	}

	public static Animation playing(GeoModel<GeoAnimatable> model, GeoAnimatable animatable, String name, Animation found) {
		if (replacements.isEmpty()) return found;
		Animated animated = new Animated(model, animatable, states(animatable));
		Original original = animated.original(name);
		return original == null ? found : playing(original, animated.states);
	}

	// a replaced renderer's animatable isn't the entity
	private static Map<ResourceLocation, States.On> states(GeoAnimatable animatable) {
		Entity entity = animatable instanceof Entity self ? self : null;
		if (entity == null) {
			for (EntityRenderer<?> renderer : ((EntityRenderDispatcherAccessor) Minecraft.getInstance().getEntityRenderDispatcher()).ucm$getRenderers().values()) {
				if (renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced && replaced.getAnimatable() == animatable) entity = replaced.getCurrentEntity();
			}
		}
		return entity == null ? Map.of() : PlatformHelper.getInstance().states(entity).on();
	}

	@Nullable
	private static Animation playing(Original original, Map<ResourceLocation, States.On> on) {
		Replacement copy = com.alexander.ucm.anim.Animation.pick(replacements.getOrDefault(original, Collections.emptyMap()), on);
		return copy == null ? baked(original) : copy.animation;
	}

	@Nullable
	private static Animation baked(Original original) {
		BakedAnimations file = GeckoLibCache.getBakedAnimations().get(original.file());
		return file == null ? null : file.getAnimation(original.animation());
	}

	public static float length(Original original) {
		Animation baked = baked(original);
		if (baked == null) return Float.NaN;
		// geckolib uses MAX_VALUE for a single pose without a length
		return baked.length() == Double.MAX_VALUE ? 0 : (float) (baked.length() / 20);
	}

	public static Map<Original, JsonObject> originals(Entity entity) {
		Animated animated = animated(entity, Map.of());
		if (animated == null) return Map.of();
		Map<Original, JsonObject> originals = new LinkedHashMap<>();
		Set<String> names = new HashSet<>();
		for (ResourceLocation file : animated.files()) {
			for (Map.Entry<String, JsonElement> entry : read(file).entrySet()) {
				if (entry.getValue() instanceof JsonObject json && names.add(entry.getKey())) originals.put(new Original(file, entry.getKey()), json);
			}
		}
		return originals;
	}

	private static JsonObject read(ResourceLocation file) {
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
		if (resource.isEmpty()) return new JsonObject();
		try (Reader reader = resource.get().openAsReader()) {
			return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Nullable
	@SuppressWarnings("unchecked")
	private static Animated animated(Entity entity, Map<ResourceLocation, States.On> on) {
		EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		if (renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced) return animated(replaced, on);
		if (!(renderer instanceof GeoRenderer<?> geo) || !(entity instanceof GeoAnimatable animatable)) return null;
		return new Animated((GeoModel<GeoAnimatable>) geo.getGeoModel(), animatable, on);
	}

	@SuppressWarnings("unchecked")
	private static Animated animated(GeoReplacedEntityRenderer<?, ?> replaced, Map<ResourceLocation, States.On> on) {
		return new Animated((GeoModel<GeoAnimatable>) replaced.getGeoModel(), replaced.getAnimatable(), on);
	}

	private GeckoAnimations() {
	}
}
