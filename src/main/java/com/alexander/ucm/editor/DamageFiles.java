package com.alexander.ucm.editor;

import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.damagesource.DamageType;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class DamageFiles {
	private static final String FOLDER = Registries.elementsDirPath(Registries.DAMAGE_TYPE);
	public static final String TYPES = FOLDER + "/";
	private static final FileToIdConverter FILES = FileToIdConverter.json(FOLDER);

	public static boolean isDamageType(String path) {
		return path.startsWith(TYPES);
	}

	// the world doesn't open with a file the codec refuses
	static List<LoadError> check(ResourceLocation file, JsonElement json) {
		List<LoadError> errors = new ArrayList<>();
		PlatformHelper.getInstance().decodeData(DamageType.DIRECT_CODEC, json)
			.ifSuccess(type -> {
				if (type.isPresent() && !Float.isFinite(type.get().exhaustion())) errors.add(new LoadError(file, "exhaustion", "expected a number"));
			})
			// the codec repeats the whole input, too long for a packet
			.ifError(e -> errors.add(new LoadError(file, "", "the game can't read this damage type: " + StringUtils.abbreviate(e.message(), 300))));
		return errors;
	}

	// reads the pack folders, the resource manager only knows the namespaces from its last reload
	public static Set<ResourceLocation> saved(ResourceManager resources) {
		Set<ResourceLocation> types = new HashSet<>();
		resources.listPacks().filter(pack -> pack.packId().startsWith(EditorFiles.FOLDER_PACK)).forEach(pack -> {
			for (String namespace : pack.getNamespaces(PackType.SERVER_DATA)) {
				pack.listResources(PackType.SERVER_DATA, namespace, FOLDER, (location, stream) -> {
					if (location.getPath().endsWith(".json")) types.add(FILES.fileToId(location));
				});
			}
		});
		return types;
	}

	private DamageFiles() {
	}
}
