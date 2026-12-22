package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.EditorPacks;
import com.alexander.ucm.editor.PackZip;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.neoforge.EditorExportPayload;
import com.alexander.ucm.neoforge.EditorExportedPayload;
import com.alexander.ucm.neoforge.EditorImportPayload;
import com.alexander.ucm.neoforge.EditorNextPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public final class PackTransfer {
	@Nullable
	private static ByteArrayOutputStream download;
	@Nullable
	private static Upload upload;
	private static int sent;

	private record Upload(String file, byte[] zip, EditorPacks.Choice choice) {
	}

	public static void send(String file, byte[] zip, EditorPacks.Choice choice) {
		if (upload != null || zip.length > PackZip.MAX_ZIP) {
			EditorClient.imported(EditorPacks.Imported.refused("", upload != null ? "ucm.editor.zip.busy" : "ucm.editor.zip.too_big"));
			return;
		}
		upload = new Upload(file, zip, choice);
		sent = 0;
		next(0);
	}

	public static void next(int from) {
		if (upload == null || sent != from) return;
		byte[] zip = upload.zip(), piece = Arrays.copyOfRange(zip, from, Math.min(from + EditorImportPayload.PIECE, zip.length));
		PacketDistributor.sendToServer(new EditorImportPayload(upload.file(), upload.choice(), zip.length, from, piece));
		sent += piece.length;
	}

	public static void imported(EditorPacks.Imported imported) {
		upload = null;
		EditorClient.imported(imported);
	}

	public static void export(String pack) {
		if (download != null) {
			EditorClient.exported(false, "ucm.editor.zip.busy", null);
			return;
		}
		download = new ByteArrayOutputStream();
		PacketDistributor.sendToServer(new EditorExportPayload(pack));
	}

	public static void receive(EditorExportedPayload piece) {
		if (download == null || download.size() != piece.from()) return;
		if (piece.size() == 0 || piece.size() > PackZip.MAX_ZIP) {
			download = null;
			EditorClient.exported(false, piece.size() == 0 ? piece.message() : "ucm.editor.zip.too_big", null);
			return;
		}
		download.writeBytes(piece.bytes());
		if (download.size() < piece.size()) {
			PacketDistributor.sendToServer(new EditorNextPayload(download.size()));
			return;
		}
		byte[] zip = download.toByteArray();
		download = null;
		write(piece.folder(), zip, piece.message());
	}

	private static void write(String folder, byte[] zip, String message) {
		Path dir = Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize().resolve("ucm_packs");
		String clean = EditorPacks.folder(folder), name = clean.isEmpty() ? "pack" : clean;
		Path file = dir.resolve(name + ".zip");
		for (int i = 2; Files.exists(file); i++) file = dir.resolve(name + "_" + i + ".zip");
		try {
			Files.createDirectories(dir);
			Files.write(file, zip);
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't write {}", file, e);
			EditorClient.exported(false, "ucm.editor.zip.save_failed", file);
			return;
		}
		EditorClient.exported(true, message, file);
	}

	public static void clear() {
		download = null;
		upload = null;
	}

	private PackTransfer() {
	}
}
