package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation.Original;
import com.alexander.ucm.anim.GeckoJson;
import com.alexander.ucm.mixin.geckolib.AnimationControllerAccessor;
import com.alexander.ucm.mixin.geckolib.EntityRenderDispatcherAccessor;
import com.alexander.ucm.mixin.geckolib.SingletonAnimatableInstanceCacheAccessor;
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

public final class GeckoAnimations {
	private record Replacement(JsonObject json, Animation animation) {
	}

	private record Animated(GeoModel<GeoAnimatable> model, GeoAnimatable animatable) {
		private List<ResourceLocation> files() {
			return Stream.concat(Stream.of(model.getAnimationResource(animatable)), Stream.of(model.getAnimationResourceFallbacks(animatable))).filter(Objects::nonNull).toList();
		}

		@Nullable
		private Original original(String name) {
			return files().stream().map(file -> new Original(file, name)).filter(original -> playing(original) != null).findFirst().orElse(null);
		}
	}

	private static Map<Original, Replacement> replacements = Map.of();

	static void replace(Map<Original, JsonObject> copies) {
		Map<Original, Replacement> before = replacements, now = new HashMap<>();
		copies.forEach((original, json) -> {
			Replacement old = before.get(original);
			if (old != null && old.json.equals(json)) {
				now.put(original, old);
				return;
			}
			JsonObject list = new JsonObject();
			list.add(original.animation(), GeckoJson.toGecko(json));
			Animation baked = KeyFramesAdapter.GEO_GSON.fromJson(list, BakedAnimations.class).getAnimation(original.animation());
			if (baked != null) now.put(original, new Replacement(json, baked));
		});
		replacements = now;
		Set<Original> changed = Stream.concat(before.keySet().stream(), now.keySet().stream()).filter(original -> before.get(original) != now.get(original)).collect(Collectors.toSet());
		if (changed.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			for (Entity entity : mc.level.entitiesForRendering()) {
				Animated animated = animated(entity);
				if (animated != null) changeOver(animated, animated.animatable.getAnimatableInstanceCache().getManagerForId(entity.getId()), changed);
			}
		}
		for (EntityRenderer<?> renderer : ((EntityRenderDispatcherAccessor) mc.getEntityRenderDispatcher()).ucm$getRenderers().values()) {
			if (!(renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced) || !(replaced.getAnimatable().getAnimatableInstanceCache() instanceof SingletonAnimatableInstanceCache cache)) continue;
			((SingletonAnimatableInstanceCacheAccessor) cache).ucm$getManagers().values().forEach(manager -> changeOver(animated(replaced), manager, changed));
		}
	}

	private static void changeOver(Animated animated, AnimatableManager<?> manager, Set<Original> changed) {
		for (AnimationController<?> controller : manager.getAnimationControllers().values()) {
			AnimationControllerAccessor playing = (AnimationControllerAccessor) controller;
			if (controller.getCurrentAnimation() != null) playing.ucm$setCurrentAnimation(changeOver(animated, controller.getCurrentAnimation(), changed));
			playing.ucm$setAnimationQueue(playing.ucm$getAnimationQueue().stream().map(next -> changeOver(animated, next, changed)).collect(Collectors.toCollection(LinkedList::new)));
		}
	}

	private static QueuedAnimation changeOver(Animated animated, QueuedAnimation playing, Set<Original> changed) {
		Original original = animated.original(playing.animation().name());
		return original != null && changed.contains(original) ? new QueuedAnimation(playing(original), playing.loopType()) : playing;
	}

	public static Animation playing(GeoModel<GeoAnimatable> model, GeoAnimatable animatable, String name, Animation found) {
		if (replacements.isEmpty()) return found;
		Original original = new Animated(model, animatable).original(name);
		return original == null ? found : playing(original);
	}

	@Nullable
	private static Animation playing(Original original) {
		Replacement copy = replacements.get(original);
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
		return baked.length() == Double.MAX_VALUE ? 0 : (float) (baked.length() / 20);
	}

	public static Map<Original, JsonObject> originals(Entity entity) {
		Animated animated = animated(entity);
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
	private static Animated animated(Entity entity) {
		EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		if (renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced) return animated(replaced);
		return renderer instanceof GeoRenderer<?> geo && entity instanceof GeoAnimatable animatable ? new Animated((GeoModel<GeoAnimatable>) geo.getGeoModel(), animatable) : null;
	}

	@SuppressWarnings("unchecked")
	private static Animated animated(GeoReplacedEntityRenderer<?, ?> replaced) {
		return new Animated((GeoModel<GeoAnimatable>) replaced.getGeoModel(), replaced.getAnimatable());
	}

	private GeckoAnimations() {
	}
}
