package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animations;
import com.alexander.ucm.anim.Easing;
import com.google.common.base.CaseFormat;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

final class ProjectAnimations {
	private static final int[] SNAPPING = {60, 40, 100, 200, 500};

	static JsonArray create(Map<String, JsonObject> groups) {
		JsonArray animations = new JsonArray();
		Set<ResourceLocation> ids = new HashSet<>();
		new TreeMap<>(ClientAnimations.files()).forEach((file, json) -> {
			if (!(json instanceof JsonObject root) || !(root.get("animations") instanceof JsonObject list)) return;
			String path = path(file);
			for (Map.Entry<String, JsonElement> entry : list.entrySet()) {
				Animation animation = parse(file, entry);
				if (animation == null || !ids.add(animation.id())) continue;
				if (animation.bones().isEmpty() || !groups.keySet().containsAll(animation.bones().keySet())) continue;
				JsonObject project = animation(entry.getKey(), animation, entry.getValue().getAsJsonObject().getAsJsonObject("bones"), groups);
				if (path != null) project.addProperty("path", path);
				animations.add(project);
			}
		});
		return animations;
	}

	@Nullable
	private static Animation parse(ResourceLocation file, Map.Entry<String, JsonElement> entry) {
		JsonObject list = new JsonObject();
		list.add(entry.getKey(), entry.getValue());
		JsonObject root = new JsonObject();
		root.add("animations", list);
		return Animations.load(Map.of(file, root), new ArrayList<>()).values().stream().findFirst().orElse(null);
	}

	private static JsonObject animation(String name, Animation animation, JsonObject bones, Map<String, JsonObject> groups) {
		JsonObject animators = new JsonObject();
		for (Map.Entry<String, JsonElement> bone : bones.entrySet()) {
			JsonArray keyframes = new JsonArray();
			for (String channel : new String[] {"rotation", "position", "scale"}) {
				JsonElement keys = bone.getValue().getAsJsonObject().get(channel);
				if (keys != null) keyframes(keyframes, channel, keys);
			}
			JsonObject animator = new JsonObject();
			animator.addProperty("name", bone.getKey());
			animator.addProperty("type", "bone");
			animator.add("keyframes", keyframes);
			animators.add(groups.get(bone.getKey()).get("uuid").getAsString(), animator);
		}
		JsonObject project = new JsonObject();
		project.addProperty("uuid", UUID.randomUUID().toString());
		project.addProperty("name", name);
		project.addProperty("loop", switch (animation.loop()) {
			case ONCE -> "once";
			case LOOP -> "loop";
			case HOLD -> "hold";
		});
		project.addProperty("override", animation.override());
		project.addProperty("length", animation.length());
		project.addProperty("snapping", snapping(animators));
		project.add("animators", animators);
		return project;
	}

	private static void keyframes(JsonArray keyframes, String channel, JsonElement json) {
		if (!(json instanceof JsonObject keys) || keys.has("vector")) {
			JsonElement value = json instanceof JsonObject key ? key.get("vector") : json;
			keyframes.add(keyframe(channel, 0, value, value));
			return;
		}
		Map<Float, JsonElement> sorted = new TreeMap<>();
		keys.entrySet().forEach(key -> sorted.put(Float.parseFloat(key.getKey()), key.getValue()));
		JsonElement held = null;
		for (Map.Entry<Float, JsonElement> entry : sorted.entrySet()) {
			JsonElement before = entry.getValue(), after = before;
			JsonObject key = before instanceof JsonObject object ? object : new JsonObject();
			if (key.has("vector")) {
				before = after = key.get("vector");
			} else if (!key.isEmpty()) {
				before = key.has("pre") ? key.get("pre") : key.get("post");
				after = key.has("post") ? key.get("post") : before;
			}
			JsonObject keyframe = keyframe(channel, entry.getKey(), held == null ? before : held, after);
			String mode = key.has("lerp_mode") ? key.get("lerp_mode").getAsString() : "linear";
			held = mode.equals("step") ? after : null;
			if (mode.equals("catmullrom")) keyframe.addProperty("interpolation", mode);
			if (key.has("easing")) easing(keyframe, Easing.byName(key.get("easing").getAsString()), key.get("easingArgs"));
			keyframes.add(keyframe);
		}
	}

	private static void easing(JsonObject keyframe, Easing easing, @Nullable JsonElement args) {
		if (easing == Easing.CATMULLROM) {
			keyframe.addProperty("interpolation", "catmullrom");
		} else if (easing != Easing.LINEAR) {
			keyframe.addProperty("easing", CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.LOWER_CAMEL, easing.name()));
			if (args != null) keyframe.add("easingArgs", args);
		}
	}

	private static JsonObject keyframe(String channel, float time, JsonElement before, JsonElement after) {
		JsonArray points = new JsonArray();
		points.add(point(before));
		if (!after.equals(before)) points.add(point(after));
		JsonObject keyframe = new JsonObject();
		keyframe.addProperty("channel", channel);
		keyframe.addProperty("uuid", UUID.randomUUID().toString());
		keyframe.addProperty("time", time);
		keyframe.addProperty("interpolation", "linear");
		keyframe.add("data_points", points);
		return keyframe;
	}

	private static JsonObject point(JsonElement json) {
		JsonElement value = json instanceof JsonObject object ? object.get("vector") : json;
		JsonObject point = new JsonObject();
		String[] axes = {"x", "y", "z"};
		for (int i = 0; i < 3; i++) point.add(axes[i], value instanceof JsonArray vector ? vector.get(i) : value);
		return point;
	}

	private static int snapping(JsonObject animators) {
		for (int snapping : SNAPPING) {
			if (fits(animators, snapping)) return snapping;
		}
		return SNAPPING[SNAPPING.length - 1];
	}

	private static boolean fits(JsonObject animators, int snapping) {
		for (Map.Entry<String, JsonElement> animator : animators.entrySet()) {
			for (JsonElement keyframe : animator.getValue().getAsJsonObject().getAsJsonArray("keyframes")) {
				float step = keyframe.getAsJsonObject().get("time").getAsFloat() * snapping;
				if (Math.abs(step - Math.round(step)) > 0.01F) return false;
			}
		}
		return true;
	}

	@Nullable
	private static String path(ResourceLocation file) {
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) return null;
		String data = "ucm/" + file.getPath() + ".json";
		String pack = server.getResourceManager().getResource(file.withPath(data)).map(resource -> resource.sourcePackId()).orElse("");
		if (!pack.startsWith("file/")) return null;
		Path path = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(pack.substring("file/".length())).resolve("data").resolve(file.getNamespace()).resolve(data);
		return Files.isRegularFile(path) ? path.toAbsolutePath().normalize().toString() : null;
	}

	private ProjectAnimations() {
	}
}
