package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.util.GsonHelper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class PackZip {
	public static final int MAX_ZIP = 8 * 1024 * 1024;
	private static final int MAX_FILES = 4096, MAX_SIZE = 64 * 1024 * 1024;
	private static final String META = "pack.mcmeta";
	private static final String MARK = "ucm pack ";
	private static final Pattern UNSAFE = Pattern.compile("[\\\\:\\x00]|(^|/)\\.{0,2}(/|$)");

	static class Refused extends Exception {
		Refused(String message) {
			super(message);
		}
	}

	record Content(String folder, Map<String, byte[]> files) {
	}

	static byte[] zip(Path folder) throws IOException, Refused {
		Set<String> overlays = overlays(Files.readAllBytes(folder.resolve(META)));
		Map<String, Path> files = new TreeMap<>();
		try (Stream<Path> all = Files.find(folder, Integer.MAX_VALUE, (path, attributes) -> attributes.isRegularFile())) {
			for (Path file : all.toList()) {
				String name = folder.relativize(file).toString().replace(folder.getFileSystem().getSeparator(), "/");
				if (isPart(name, overlays)) files.put(name, file);
			}
		}
		if (files.size() > MAX_FILES) throw new Refused("ucm.editor.zip.too_much");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Set<String> names = new HashSet<>();
		long size = 0;
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.setComment(MARK + folder.getFileName());
			for (Map.Entry<String, Path> entry : files.entrySet()) {
				check(entry.getKey(), names);
				size += Files.size(entry.getValue());
				if (size > MAX_SIZE) throw new Refused("ucm.editor.zip.too_much");
				zip.putNextEntry(new ZipEntry(entry.getKey()));
				Files.copy(entry.getValue(), zip);
				if (out.size() > MAX_ZIP) throw new Refused("ucm.editor.zip.too_big");
			}
		}
		if (out.size() > MAX_ZIP) throw new Refused("ucm.editor.zip.too_big");
		return out.toByteArray();
	}

	static Content read(byte[] zip) throws IOException, Refused {
		if (zip.length > MAX_ZIP) throw new Refused("ucm.editor.zip.too_big");
		Path file = Files.createTempFile("ucm", ".zip");
		try {
			Files.write(file, zip);
			return read(file);
		} finally {
			Files.delete(file);
		}
	}

	// needs a real file, ZipInputStream doesn't notice a truncated end
	private static Content read(Path file) throws Refused {
		// ISO_8859_1 never fails to decode, names with the utf-8 flag still read as utf-8
		try (ZipFile zip = new ZipFile(file.toFile(), StandardCharsets.ISO_8859_1)) {
			Set<String> names = new HashSet<>();
			List<ZipEntry> entries = new ArrayList<>();
			for (ZipEntry entry : Collections.list(zip.entries())) {
				check(entry.getName().replaceFirst("/$", ""), names);
				if (!entry.isDirectory()) entries.add(entry);
			}
			String root = root(entries);
			ZipEntry meta = entries.stream().filter(entry -> entry.getName().equals(root + META)).findFirst().get();
			Set<String> overlays = overlays(read(zip, meta, MAX_SIZE));
			entries.removeIf(entry -> !entry.getName().startsWith(root) || !isPart(entry.getName().substring(root.length()), overlays));
			if (entries.size() > MAX_FILES) throw new Refused("ucm.editor.zip.too_much");
			Map<String, byte[]> files = new HashMap<>();
			int left = MAX_SIZE;
			for (ZipEntry entry : entries) {
				byte[] content = read(zip, entry, left);
				left -= content.length;
				files.put(entry.getName().substring(root.length()), content);
			}
			String comment = zip.getComment();
			return new Content(comment != null && comment.startsWith(MARK) ? comment.substring(MARK.length()) : "", files);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't read an imported zip: {}", e.toString());
			throw new Refused("ucm.editor.zip.broken");
		}
	}

	// the size in the zip can be a lie
	private static byte[] read(ZipFile zip, ZipEntry entry, int left) throws IOException, Refused {
		byte[] content;
		try (InputStream in = zip.getInputStream(entry)) {
			content = in.readNBytes(left + 1);
		}
		if (content.length > left) throw new Refused("ucm.editor.zip.too_much");
		CRC32 crc = new CRC32();
		crc.update(content);
		if (crc.getValue() != entry.getCrc()) throw new IOException("Wrong checksum for " + entry.getName());
		return content;
	}

	private static void check(String name, Set<String> names) throws Refused {
		if (!UNSAFE.matcher(name).find() && names.add(name.toLowerCase(Locale.ROOT))) return;
		// gson quoting keeps line breaks and nulls out of the log
		Constants.LOGGER.warn("Can't have a file named {} in a pack zip, or there are two of it", new JsonPrimitive(name));
		throw new Refused("ucm.editor.zip.bad_file");
	}

	// mac zips have an extra folder next to the real one, find the one with pack.mcmeta
	private static String root(List<ZipEntry> entries) throws Refused {
		List<String> found = entries.stream().map(ZipEntry::getName).filter(name -> name.matches("([^/]+/)?pack\\.mcmeta")).toList();
		if (found.contains(META)) return "";
		if (found.size() != 1) throw new Refused("ucm.editor.zip.no_meta");
		return found.getFirst().substring(0, found.getFirst().length() - META.length());
	}

	private static boolean isPart(String name, Set<String> overlays) {
		if (name.startsWith(".") || name.contains("/.")) return false;
		return name.equals(META) || name.equals("pack.png") || name.matches("(data|assets)/.+") || overlays.contains(name.replaceFirst("/(data|assets)/.*", ""));
	}

	// the game only logs a bad overlays section, refuse it here instead
	private static Set<String> overlays(byte[] meta) throws Refused {
		Set<String> folders = new HashSet<>();
		try {
			JsonObject root = GsonHelper.parse(new String(meta, StandardCharsets.UTF_8));
			for (String section : List.of("overlays", "neoforge:overlays")) {
				if (!root.has(section)) continue;
				OverlayMetadataSection.TYPE.fromJson(GsonHelper.getAsJsonObject(root, section)).overlays().forEach(entry -> folders.add(entry.overlay()));
			}
		} catch (JsonParseException e) {
			Constants.LOGGER.warn("Bad pack.mcmeta in an exported or imported pack: {}", e.getMessage());
			throw new Refused("ucm.editor.zip.bad_meta");
		}
		return folders;
	}

	// these only load on world start, and a broken one stops it
	static boolean hasRegistries(MinecraftServer server, Set<String> names) {
		String folders = Stream.of(RegistryLayer.WORLDGEN, RegistryLayer.DIMENSIONS).flatMap(layer -> server.registries().getLayer(layer).registries())
			.map(entry -> Registries.elementsDirPath(entry.key())).distinct().collect(Collectors.joining("|"));
		Pattern file = Pattern.compile("([^/]+/)?data/[^/]+/(" + folders + ")/.+\\.json");
		return names.stream().anyMatch(name -> file.matcher(name).matches());
	}

	static void unpack(Map<String, byte[]> files, Path folder) throws IOException, Refused {
		for (Map.Entry<String, byte[]> entry : files.entrySet()) {
			Path file;
			try {
				file = folder.resolve(entry.getKey());
			} catch (InvalidPathException e) {
				// Windows allows fewer file names than Linux
				Constants.LOGGER.warn("Can't have a file named {} here", new JsonPrimitive(entry.getKey()));
				throw new Refused("ucm.editor.zip.bad_file");
			}
			Files.createDirectories(file.getParent());
			Files.write(file, entry.getValue(), StandardOpenOption.CREATE_NEW);
		}
		// the game would skip the whole pack
		PackLocationInfo info = new PackLocationInfo(folder.getFileName().toString(), Component.empty(), PackSource.WORLD, Optional.empty());
		int version = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
		if (Pack.readPackMetadata(info, new PathPackResources.PathResourcesSupplier(folder), version) == null) throw new Refused("ucm.editor.zip.bad_meta");
	}

	private PackZip() {
	}
}
