package com.alexander.ucm.neoforge;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.Recovery;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.neoforge.client.anim.ClientAnimations;
import com.alexander.ucm.neoforge.client.editor.EditorWindow;
import com.alexander.ucm.neoforge.client.editor.FittedScreen;
import com.alexander.ucm.neoforge.client.editor.PackPicker;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class RecoveryClient {
	private static final int EVERY = 100;

	// null outside a world
	@Nullable
	private static Path file;
	// what's on disk from last time, nothing gets written until it's answered
	@Nullable
	private static Recovery.Saved pending;
	// what the file was last made from, empty without a file
	@Nullable
	private static List<Object> written = List.of();
	private static volatile boolean failed;
	// what restoring couldn't bring back, waits for the editor that can say it
	@Nullable
	private static Component notice;
	private static CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);
	private static int ticks;

	static void login() {
		writing.join();
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer server = mc.getSingleplayerServer();
		ServerData other = mc.getCurrentServer();
		Path folder = mc.gameDirectory.toPath().resolve(Constants.MOD_ID).resolve("recovery");
		// replay mods and the like connect with neither
		if (server != null) file = folder.resolve(server.getWorldPath(LevelResource.ROOT).normalize().getFileName() + ".json");
		else if (other != null) file = folder.resolve("servers").resolve(other.ip.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.-]", "_") + ".json");
		else file = null;
		pending = file == null ? null : Recovery.load(file);
		written = List.of();
		failed = false;
		notice = null;
		ticks = 0;
	}

	// has to run before the editors are cleared
	static void logout() {
		// text still being typed counts too
		if (ModList.get().isLoaded("ldlib2") && screen() != null) screen().commit();
		write();
		file = null;
		pending = null;
	}

	static void tick() {
		if (++ticks < EVERY) return;
		ticks = 0;
		write();
	}

	@Nullable
	public static Recovery.Saved pending() {
		return pending;
	}

	@Nullable
	public static Component takeNotice() {
		Component taken = notice;
		notice = null;
		return taken;
	}

	// puts everything back where a closed editor leaves it
	public static void restore() {
		List<Recovery.Entry> entries = pending.entries();
		pending = null;
		written = null;
		MutableComponent said = Component.empty();
		String pack = entries.getFirst().pack();
		if (EditorClient.packs.stream().anyMatch(listed -> listed.id().equals(pack))) {
			EditorClient.pack = pack;
			EditorClient.packGone = false;
		} else if (!EditorClient.packs.isEmpty()) {
			said.append(Component.translatable("ucm.editor.pack.gone.now", PackPicker.name(EditorClient.pack, false)));
		}
		for (Recovery.Entry entry : entries) {
			if (entry.kind() == Recovery.Kind.SCRIPT) EditorClient.script = new EditorClient.Script(entry.file(), entry.json(), entry.saved());
		}
		List<String> gone = new ArrayList<>();
		EditorClient.DRAFTS.addAll(Recovery.drafts(entries, ClientAnimations.files(), gone));
		if (!gone.isEmpty()) {
			if (!said.getSiblings().isEmpty()) said.append(". ");
			said.append(Component.translatable("ucm.editor.recovery.left_out", String.join(", ", gone)));
			// their pack may only be switched off
			Path from = file;
			writing = writing.thenRunAsync(() -> Recovery.keep(from), Util.ioPool());
		}
		if (!said.getSiblings().isEmpty()) notice = said;
	}

	public static void throwAway() {
		pending = null;
		written = List.of();
		store(null);
	}

	private static void write() {
		// without ldlib2 there are no editors, and the file stays for when it's back
		if (file == null || pending != null || !ModList.get().isLoaded("ldlib2")) return;
		FittedScreen screen = screen();
		List<Draft> drafts = screen == null ? EditorClient.DRAFTS : screen.drafts();
		EditorClient.Script script = screen == null ? EditorClient.script : screen.script();
		// cheap to compare, so nothing is turned into text while nothing changes
		List<Object> from = new ArrayList<>();
		if (script != null || !drafts.isEmpty()) Collections.addAll(from, EditorClient.pack, Draft.edits(), script);
		for (Draft draft : drafts) Collections.addAll(from, draft, draft.saved(), draft instanceof Clip clip ? clip.goal() : null);
		if (!failed && from.equals(written)) return;
		failed = false;
		written = from;
		if (from.isEmpty()) {
			store(null);
			return;
		}
		List<Recovery.Entry> entries = new ArrayList<>();
		if (script != null) entries.add(new Recovery.Entry(Recovery.Kind.SCRIPT, EditorClient.pack, script.id(), "", script.text(), script.base(), 0, null));
		drafts.forEach(draft -> entries.add(Recovery.Entry.of(EditorClient.pack, draft)));
		store(new Recovery.Saved(System.currentTimeMillis(), entries));
	}

	private static void store(@Nullable Recovery.Saved saved) {
		Path to = file;
		writing = writing.thenRunAsync(() -> {
			if (!Recovery.store(to, saved == null ? null : Recovery.write(saved))) failed = true;
		}, Util.ioPool());
	}

	@Nullable
	private static FittedScreen screen() {
		FittedScreen hosted = EditorWindow.screen();
		if (hosted != null) return hosted;
		return Minecraft.getInstance().screen instanceof FittedScreen open ? open : null;
	}

	private RecoveryClient() {
	}
}
