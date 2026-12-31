package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

// which folder each pack copies to, kept in the game's config so a world can't bring its own
final class MirrorSettings {
	private static final Codec<Path> PATH = Codec.STRING.comapFlatMap(text -> {
		try {
			return DataResult.success(Path.of(text));
		} catch (InvalidPathException e) {
			return DataResult.error(e::getMessage);
		}
	}, Path::toString);

	record Copy(Path folder, Map<String, String> copied) {
		private static final Codec<Copy> CODEC = RecordCodecBuilder.create(i -> i.group(
			PATH.fieldOf("folder").forGetter(Copy::folder),
			Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("copied").forGetter(Copy::copied)
		).apply(i, Copy::new));
	}

	private record World(String id, Map<String, Copy> packs) {
		private static final Codec<Map<String, World>> CODEC = Codec.unboundedMap(Codec.STRING, RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(World::id),
			Codec.unboundedMap(Codec.STRING, Copy.CODEC).fieldOf("packs").forGetter(World::packs)
		).apply(i, World::new)));
	}

	private final Path file, mark;
	private final String world;

	MirrorSettings(Path file, Path world) {
		this.file = file;
		// another world can end up in the same folder, only this one has the id
		mark = world.resolve("ucm_copy_id");
		this.world = world.toAbsolutePath().normalize().toString();
	}

	@Nullable
	Copy find(String pack) throws IOException, PackJson.Refused {
		World ours = ours(read());
		return ours == null ? null : ours.packs().get(pack);
	}

	// null forgets the pack
	void store(String pack, @Nullable Copy copy) throws IOException, PackJson.Refused {
		Map<String, World> worlds = new TreeMap<>(read());
		World ours = ours(worlds);
		if (ours == null) {
			if (copy == null) return;
			ours = new World(UUID.randomUUID().toString(), Map.of());
			// the old one could be a link
			Files.deleteIfExists(mark);
			Files.writeString(mark, ours.id(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
		}
		Map<String, Copy> packs = new TreeMap<>(ours.packs());
		if (copy == null) packs.remove(pack);
		else packs.put(pack, copy);
		if (packs.isEmpty()) worlds.remove(world);
		else worlds.put(world, new World(ours.id(), packs));
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, EditorFiles.pretty(World.CODEC.encodeStart(JsonOps.INSTANCE, worlds).getOrThrow()) + "\n");
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
	}

	@Nullable
	private World ours(Map<String, World> worlds) throws IOException {
		World saved = worlds.get(world);
		boolean marked = saved != null && Files.isRegularFile(mark, LinkOption.NOFOLLOW_LINKS);
		return marked && Files.readString(mark).equals(saved.id()) ? saved : null;
	}

	private Map<String, World> read() throws IOException, PackJson.Refused {
		if (!Files.exists(file)) return Map.of();
		try {
			return World.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(file))).getOrThrow(JsonParseException::new);
		} catch (JsonParseException e) {
			Path aside = file.resolveSibling(file.getFileName() + ".broken");
			Constants.LOGGER.warn("Couldn't read {}, it goes to {}", file, aside, e);
			Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING);
			throw new PackJson.Refused("ucm.editor.mirror.failed.config");
		}
	}
}
