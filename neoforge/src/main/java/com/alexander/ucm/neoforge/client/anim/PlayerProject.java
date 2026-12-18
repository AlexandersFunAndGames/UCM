package com.alexander.ucm.neoforge.client.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import javax.annotation.Nullable;

import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// blockbench space is bedrock space with x flipped
final class PlayerProject {
	private static final float GRIP_X = 6, GRIP_Y = 12, GRIP_Z = -2;
	private static final List<String> PARTS = List.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg");
	private static final Map<String, String> LAYERS = Map.of("hat", "head", "jacket", "body", "right_sleeve", "right_arm", "left_sleeve", "left_arm",
		"right_pants", "right_leg", "left_pants", "left_leg");

	private final JsonArray elements = new JsonArray();
	private final JsonArray outliner = new JsonArray();
	private final Map<String, JsonObject> groups = new HashMap<>();
	private final float density;

	private PlayerProject(NativeImage skin) {
		density = skin.getWidth() / 64F;
	}

	static JsonObject create(JsonObject geometry, NativeImage skin, ItemStack held, List<ItemStack> items) throws IOException {
		PlayerProject project = new PlayerProject(skin);
		Map<String, JsonObject> bones = new HashMap<>();
		for (JsonElement element : geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
			JsonObject bone = element.getAsJsonObject();
			bones.put(bone.get("name").getAsString(), bone);
		}
		for (String name : PARTS) {
			JsonArray pivot = bones.get(name).getAsJsonArray("pivot");
			JsonObject group = group(name, -pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(), pivot.get(2).getAsFloat(), project.outliner);
			project.groups.put(name, group);
			project.cubes(bones.get(name), group);
		}
		LAYERS.forEach((layer, part) -> project.cubes(bones.get(layer), project.groups.get(part)));
		project.groups.put("right_item", group("right_item", GRIP_X, GRIP_Y, GRIP_Z, project.children("right_arm")));
		project.groups.put("left_item", group("left_item", -GRIP_X, GRIP_Y, GRIP_Z, project.children("left_arm")));
		Map<ItemStack, NativeImage> sprites = new LinkedHashMap<>();
		try {
			int width = skin.getWidth(), height = skin.getHeight();
			for (ItemStack item : items) {
				NativeImage sprite = sprite(item);
				if (sprite == null) continue;
				sprites.put(item, sprite);
				width = Math.max(width, sprite.getWidth());
				height += sprite.getHeight();
			}
			return project.json(skin, held, sprites, width, height);
		} finally {
			sprites.values().forEach(NativeImage::close);
		}
	}

	private JsonObject json(NativeImage skin, ItemStack held, Map<ItemStack, NativeImage> sprites, int width, int height) throws IOException {
		try (NativeImage sheet = new NativeImage(width, height, true)) {
			skin.copyRect(sheet, 0, 0, 0, 0, skin.getWidth(), skin.getHeight(), false, false);
			int v = skin.getHeight();
			for (Map.Entry<ItemStack, NativeImage> entry : sprites.entrySet()) {
				NativeImage sprite = entry.getValue();
				sprite.copyRect(sheet, 0, 0, 0, v, sprite.getWidth(), sprite.getHeight(), false, false);
				item(entry.getKey(), sprite, v, entry.getKey() == held);
				v += sprite.getHeight();
			}
			return json(sheet);
		}
	}

	private void cubes(JsonObject bone, JsonObject group) {
		for (JsonElement element : bone.getAsJsonArray("cubes")) {
			JsonObject cube = element.getAsJsonObject();
			JsonArray origin = cube.getAsJsonArray("origin"), size = cube.getAsJsonArray("size");
			float w = size.get(0).getAsFloat();
			float x = -origin.get(0).getAsFloat() - w, y = origin.get(1).getAsFloat(), z = origin.get(2).getAsFloat();
			JsonObject json = cube(bone.get("name").getAsString(), x, y, z, x + w, y + size.get(1).getAsFloat(), z + size.get(2).getAsFloat(),
				group.getAsJsonArray("children"));
			json.addProperty("box_uv", true);
			json.add("uv_offset", cube.get("uv"));
			json.addProperty("mirror_uv", cube.has("mirror"));
			if (cube.has("inflate")) json.add("inflate", cube.get("inflate"));
		}
	}

	private JsonArray children(String group) {
		return groups.get(group).getAsJsonArray("children");
	}

	private static JsonObject group(String name, float x, float y, float z, JsonArray parent) {
		JsonObject group = new JsonObject();
		group.addProperty("name", name);
		group.addProperty("uuid", UUID.randomUUID().toString());
		group.add("origin", ModelExport.vec(x, y, z));
		group.add("children", new JsonArray());
		parent.add(group);
		return group;
	}

	private JsonObject cube(String name, float x1, float y1, float z1, float x2, float y2, float z2, JsonArray parent) {
		String uuid = UUID.randomUUID().toString();
		JsonObject cube = new JsonObject();
		cube.addProperty("type", "cube");
		cube.addProperty("name", name);
		cube.addProperty("uuid", uuid);
		cube.add("from", ModelExport.vec(x1, y1, z1));
		cube.add("to", ModelExport.vec(x2, y2, z2));
		elements.add(cube);
		parent.add(uuid);
		return cube;
	}

	private void item(ItemStack stack, NativeImage sprite, int v, boolean visible) {
		ItemTransform transform = model(stack).getTransforms().getTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
		Matrix3f hand = new Matrix3f().rotateZ(Mth.PI).rotateX(-Mth.HALF_PI).rotateY(Mth.PI);
		Vector3f pos = hand.transform(new Vector3f(transform.translation).mul(16)).add(GRIP_X, GRIP_Y, GRIP_Z);
		Vector3f rotation = transform.rotation;
		Vector3f turn = hand.rotateXYZ(rotation.x * Mth.DEG_TO_RAD, rotation.y * Mth.DEG_TO_RAD, rotation.z * Mth.DEG_TO_RAD)
			.getEulerAnglesZYX(new Vector3f()).mul(Mth.RAD_TO_DEG);
		JsonObject group = group(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), pos.x, pos.y, pos.z, children("right_item"));
		group.addProperty("visibility", visible);
		group.add("rotation", ModelExport.vec(turn.x, turn.y, turn.z));
		JsonArray cubes = group.getAsJsonArray("children");
		float sx = transform.scale.x * 16 / sprite.getWidth(), sy = transform.scale.y * 16 / sprite.getHeight(), sz = transform.scale.z / 2;
		for (int y = 0; y < sprite.getHeight(); y++) {
			int start = -1;
			for (int x = 0; x <= sprite.getWidth(); x++) {
				boolean solid = x < sprite.getWidth() && FastColor.ABGR32.alpha(sprite.getPixelRGBA(x, y)) > 0;
				if (solid && start < 0) start = x;
				if (solid || start < 0) continue;
				float left = pos.x + (start - sprite.getWidth() / 2F) * sx, top = pos.y + (sprite.getHeight() / 2F - y) * sy;
				JsonObject cube = cube("item", left, top - sy, pos.z - sz, left + (x - start) * sx, top, pos.z + sz, cubes);
				cube.addProperty("visibility", visible);
				cube.addProperty("box_uv", false);
				cube.add("faces", faces(start, x, v + y));
				start = -1;
			}
		}
	}

	private JsonObject faces(int u1, int u2, int v) {
		JsonObject faces = new JsonObject();
		face(faces, "south", u1, u2, v);
		face(faces, "north", u2, u1, v);
		face(faces, "up", u1, u2, v);
		face(faces, "down", u1, u2, v);
		face(faces, "east", u2 - 1, u2, v);
		face(faces, "west", u1, u1 + 1, v);
		return faces;
	}

	private void face(JsonObject faces, String side, int u1, int u2, int v) {
		JsonArray uv = new JsonArray();
		uv.add(u1 / density);
		uv.add(v / density);
		uv.add(u2 / density);
		uv.add((v + 1) / density);
		JsonObject face = new JsonObject();
		face.add("uv", uv);
		face.addProperty("texture", 0);
		faces.add(side, face);
	}

	private static BakedModel model(ItemStack stack) {
		BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
		return model.applyTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, new PoseStack(), false);
	}

	@Nullable
	private static NativeImage sprite(ItemStack stack) {
		if (stack.isEmpty()) return null;
		BakedModel model = model(stack);
		if (model.isGui3d() || model.isCustomRenderer()) return null;
		Map<TextureAtlasSprite, Integer> layers = new LinkedHashMap<>();
		for (BakedQuad quad : model.getQuads(null, null, RandomSource.create())) {
			int tint = -1;
			if (quad.isTinted()) {
				int color = Minecraft.getInstance().getItemColors().getColor(stack, quad.getTintIndex());
				tint = FastColor.ABGR32.fromArgb32(FastColor.ARGB32.opaque(color));
			}
			layers.put(quad.getSprite(), tint);
		}
		if (layers.isEmpty()) return null;
		int width = 0, height = 0;
		for (TextureAtlasSprite layer : layers.keySet()) {
			width = Math.max(width, layer.contents().width());
			height = Math.max(height, layer.contents().height());
		}
		NativeImage image = new NativeImage(width, height, true);
		layers.forEach((layer, tint) -> {
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					SpriteContents contents = layer.contents();
					int color = layer.getPixelRGBA(0, x * contents.width() / image.getWidth(), y * contents.height() / image.getHeight());
					if (FastColor.ABGR32.alpha(color) > 0) image.setPixelRGBA(x, y, FastColor.ARGB32.multiply(color, tint));
				}
			}
		});
		return image;
	}

	private JsonObject json(NativeImage sheet) throws IOException {
		JsonObject meta = new JsonObject();
		meta.addProperty("format_version", "4.10");
		meta.addProperty("model_format", "bedrock");
		meta.addProperty("box_uv", true);
		JsonObject resolution = new JsonObject();
		resolution.addProperty("width", sheet.getWidth() / density);
		resolution.addProperty("height", sheet.getHeight() / density);

		JsonObject texture = new JsonObject();
		texture.addProperty("name", "player.png");
		texture.addProperty("id", "0");
		texture.addProperty("uuid", UUID.randomUUID().toString());
		texture.addProperty("width", sheet.getWidth());
		texture.addProperty("height", sheet.getHeight());
		texture.addProperty("uv_width", sheet.getWidth() / density);
		texture.addProperty("uv_height", sheet.getHeight() / density);
		texture.addProperty("source", "data:image/png;base64," + Base64.getEncoder().encodeToString(sheet.asByteArray()));
		JsonArray textures = new JsonArray();
		textures.add(texture);

		// override makes the game match blockbench, without the vanilla arm swing on top
		JsonObject animation = new JsonObject();
		animation.addProperty("uuid", UUID.randomUUID().toString());
		animation.addProperty("name", "animation.player.attack");
		animation.addProperty("loop", "once");
		animation.addProperty("override", true);
		animation.addProperty("length", 0.6);
		animation.addProperty("snapping", 60);
		JsonArray animations = ProjectAnimations.create(groups);
		animations.add(animation);

		JsonObject json = new JsonObject();
		json.add("meta", meta);
		json.addProperty("name", "player");
		json.addProperty("model_identifier", "player");
		json.add("resolution", resolution);
		json.add("elements", elements);
		json.add("outliner", outliner);
		json.add("textures", textures);
		json.add("animations", animations);
		return json;
	}
}
