package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.mixin.CubeDefinitionAccessor;
import com.alexander.ucm.mixin.CubeDeformationAccessor;
import com.alexander.ucm.mixin.EntityModelSetAccessor;
import com.alexander.ucm.mixin.LayerDefinitionAccessor;
import com.alexander.ucm.mixin.MaterialDefinitionAccessor;
import com.alexander.ucm.mixin.PartDefinitionAccessor;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

public final class ModelExport {
	private static final ResourceLocation WIDE_SKIN = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
	private static final ResourceLocation PLUGIN = Constants.id("blockbench/ucm_first_person.js");

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
		dispatcher.register(Commands.literal("ucm_export")
			.then(Commands.argument("entity", ResourceArgument.resource(context, Registries.ENTITY_TYPE))
				.executes(c -> export(c.getSource(), ResourceArgument.getEntityType(c, "entity").value()))));
	}

	private static int export(CommandSourceStack source, EntityType<?> type) {
		Minecraft mc = Minecraft.getInstance();
		ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
		if (type == EntityType.PLAYER) return exportPlayer(source, id);
		Entity entity = type.create(mc.level);
		if (entity == null) {
			source.sendFailure(Component.translatable("commands.ucm.export.no_entity", id.toString()));
			return 0;
		}
		EntityRenderer<? super Entity> renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
		ModelLayerLocation layer = renderer instanceof LivingEntityRenderer<?, ?> living ? ModelPartBones.layer(living.getModel()) : null;
		LayerDefinition definition = layer == null ? null : ((EntityModelSetAccessor) mc.getEntityModels()).ucm$getRoots().get(layer);
		if (definition == null) {
			source.sendFailure(Component.translatable("commands.ucm.export.no_layer", id.toString()));
			return 0;
		}
		return write(source, id, id.getPath(), definition, renderer.getTextureLocation(entity));
	}

	private static int exportPlayer(CommandSourceStack source, ResourceLocation id) {
		Minecraft mc = Minecraft.getInstance();
		Map<ModelLayerLocation, LayerDefinition> roots = ((EntityModelSetAccessor) mc.getEntityModels()).ucm$getRoots();
		int wide = write(source, id, id.getPath(), roots.get(ModelLayers.PLAYER), WIDE_SKIN);
		int slim = write(source, id, id.getPath() + "_slim", roots.get(ModelLayers.PLAYER_SLIM), DefaultPlayerSkin.getDefaultTexture());
		if (wide == 0 || slim == 0) return 0;
		Path dir = mc.gameDirectory.toPath().resolve("ucm/exports").resolve(id.getNamespace());
		Path project = dir.resolve("player.bbmodel"), geckolib = dir.resolve("player_geckolib.bbmodel"), plugin = dir.resolve("ucm_first_person.js");
		try (InputStream in = mc.getResourceManager().open(WIDE_SKIN); NativeImage skin = NativeImage.read(in);
			 InputStream js = mc.getResourceManager().open(PLUGIN)) {
			ItemStack held = mc.player.getMainHandItem();
			List<ItemStack> items = new ArrayList<>(List.of(held));
			for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
				ItemStack stack = mc.player.getInventory().getItem(slot);
				if (items.stream().noneMatch(item -> ItemStack.isSameItemSameComponents(item, stack))) items.add(stack);
			}
			JsonObject json = PlayerProject.create(geometry("player", roots.get(ModelLayers.PLAYER)), skin, held, items);
			json.getAsJsonObject("meta").addProperty("model_format", "geckolib_model");
			for (Path old : List.of(geckolib, project)) {
				Path kept = backUp(old);
				if (kept == null) continue;
				source.sendSuccess(() -> Component.translatable("commands.ucm.export.kept", old.getFileName().toString(), link(kept)), false);
			}
			Files.writeString(geckolib, json.toString());
			// bedrock format drops easings, drop the path so it never saves over the datapack
			json.getAsJsonObject("meta").addProperty("model_format", "bedrock");
			json.getAsJsonArray("animations").forEach(animation -> animation.getAsJsonObject().remove("path"));
			Files.writeString(project, json.toString());
			Files.copy(js, plugin, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			source.sendFailure(Component.translatable("commands.ucm.export.failed", "player.bbmodel", e.getMessage()));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.ucm.export.project", link(project)), false);
		source.sendSuccess(() -> Component.translatable("commands.ucm.export.geckolib", link(geckolib)), false);
		source.sendSuccess(() -> Component.translatable("commands.ucm.export.plugin", link(plugin)), false);
		return 1;
	}

	// null when there was no project yet
	@Nullable
	public static Path backUp(Path project) throws IOException {
		if (!Files.exists(project)) return null;
		String name = project.getFileName().toString().replace(".bbmodel", "");
		int number = 1;
		Path backup;
		do backup = project.resolveSibling(name + "_backup_" + number++ + ".bbmodel");
		while (Files.exists(backup));
		return Files.move(project, backup);
	}

	private static Component link(Path file) {
		String path = file.toAbsolutePath().normalize().toString();
		return Component.literal(path).withStyle(style -> style.withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, path)));
	}

	private static int write(CommandSourceStack source, ResourceLocation id, String name, LayerDefinition definition, ResourceLocation texture) {
		Minecraft mc = Minecraft.getInstance();
		JsonObject geometry = geometry(name, definition);
		Path dir = mc.gameDirectory.toPath().resolve("ucm/exports").resolve(id.getNamespace());
		Path file = dir.resolve(name + ".geo.json");
		Optional<Resource> png = mc.getResourceManager().getResource(texture);
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(geometry));
			if (png.isPresent()) {
				try (InputStream in = png.get().open()) {
					Files.copy(in, dir.resolve(name + ".png"), StandardCopyOption.REPLACE_EXISTING);
				}
			}
		} catch (IOException e) {
			source.sendFailure(Component.translatable("commands.ucm.export.failed", name, e.getMessage()));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("commands.ucm.export", id.getNamespace() + ":" + name, link(file)), false);
		if (png.isEmpty()) source.sendFailure(Component.translatable("commands.ucm.export.no_texture", texture.toString()));
		Set<String> names = new HashSet<>();
		Set<String> duplicates = new TreeSet<>();
		for (JsonElement bone : geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
			String boneName = bone.getAsJsonObject().get("name").getAsString();
			if (!names.add(boneName)) duplicates.add(boneName);
		}
		if (!duplicates.isEmpty()) source.sendFailure(Component.translatable("commands.ucm.export.duplicate_bones", String.join(", ", duplicates)));
		return 1;
	}

	public static JsonObject geometry(String name, LayerDefinition definition) {
		LayerDefinitionAccessor layer = (LayerDefinitionAccessor) definition;
		MaterialDefinitionAccessor material = (MaterialDefinitionAccessor) layer.ucm$getMaterial();
		JsonObject description = new JsonObject();
		description.addProperty("identifier", "geometry." + name);
		description.addProperty("texture_width", material.ucm$getWidth());
		description.addProperty("texture_height", material.ucm$getHeight());
		JsonArray bones = new JsonArray();
		((PartDefinitionAccessor) layer.ucm$getMesh().getRoot()).ucm$getChildren().forEach((child, part) -> bone(child, null, part, 0, 0, 0, bones));
		JsonObject geometry = new JsonObject();
		geometry.add("description", description);
		geometry.add("bones", bones);
		JsonArray geometries = new JsonArray();
		geometries.add(geometry);
		JsonObject json = new JsonObject();
		json.addProperty("format_version", "1.12.0");
		json.add("minecraft:geometry", geometries);
		return json;
	}

	// java parts are y down with the feet at y 24, bedrock is y up from the feet, x and z match
	private static void bone(String name, String parent, PartDefinition part, float parentX, float parentY, float parentZ, JsonArray bones) {
		PartPose pose = ((PartDefinitionAccessor) part).ucm$getPose();
		float x = parentX + pose.x;
		float y = parentY + pose.y;
		float z = parentZ + pose.z;
		JsonObject bone = new JsonObject();
		bone.addProperty("name", name);
		if (parent != null) bone.addProperty("parent", parent);
		bone.add("pivot", vec(x, 24 - y, z));
		if (pose.xRot != 0 || pose.yRot != 0 || pose.zRot != 0) {
			bone.add("rotation", vec(pose.xRot * Mth.RAD_TO_DEG, pose.yRot * Mth.RAD_TO_DEG, pose.zRot * Mth.RAD_TO_DEG));
		}
		JsonArray cubes = new JsonArray();
		for (CubeDefinition definition : ((PartDefinitionAccessor) part).ucm$getCubes()) {
			CubeDefinitionAccessor cube = (CubeDefinitionAccessor) (Object) definition;
			Vector3f from = cube.ucm$getOrigin();
			Vector3f size = cube.ucm$getSize();
			JsonObject json = new JsonObject();
			json.add("origin", vec(x + from.x, 24 - y - from.y - size.y, z + from.z));
			json.add("size", vec(size.x, size.y, size.z));
			JsonArray uv = new JsonArray();
			uv.add(cube.ucm$getUv().u());
			uv.add(cube.ucm$getUv().v());
			json.add("uv", uv);
			float inflate = ((CubeDeformationAccessor) cube.ucm$getGrow()).ucm$getGrowX();
			if (inflate != 0) json.addProperty("inflate", round(inflate));
			if (cube.ucm$isMirror()) json.addProperty("mirror", true);
			cubes.add(json);
		}
		if (!cubes.isEmpty()) bone.add("cubes", cubes);
		bones.add(bone);
		((PartDefinitionAccessor) part).ucm$getChildren().forEach((child, childPart) -> bone(child, name, childPart, x, y, z, bones));
	}

	static JsonArray vec(float x, float y, float z) {
		JsonArray array = new JsonArray();
		array.add(round(x));
		array.add(round(y));
		array.add(round(z));
		return array;
	}

	private static double round(float value) {
		return Math.round(value * 10000.0) / 10000.0;
	}
}
