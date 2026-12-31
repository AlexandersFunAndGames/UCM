package com.alexander.ucm.editor;

import com.alexander.ucm.Constants;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Draft;
import com.alexander.ucm.editor.anim.Rows;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// unsaved editor work on disk, for after a crash or a kick
public final class Recovery {
	private static final Gson GSON = new Gson();

	public enum Kind {
		SCRIPT, CLIP, ROWS
	}

	// saved is what the work was based on, "null" for a new one
	public record Entry(Kind kind, String pack, String file, String name, String json, String saved, float length,
		@Nullable EditorFiles.Edit goal) {

		public static Entry of(String pack, Draft draft) {
			String file = draft.file().toString(), json = draft.json().toString(), saved = draft.saved().toString();
			if (draft instanceof Rows rows) return new Entry(Kind.ROWS, pack, file, rows.name(), json, saved, rows.length(), null);
			Clip clip = (Clip) draft;
			return new Entry(Kind.CLIP, pack, file, clip.name(), json, saved, 0, clip.goal());
		}

		// not for scripts, their text doesn't have to parse
		public Draft draft() {
			ResourceLocation id = ResourceLocation.parse(file);
			JsonObject object = JsonParser.parseString(json).getAsJsonObject();
			Draft draft;
			if (kind == Kind.ROWS) draft = new Rows(id, name, object, length);
			else {
				Clip clip = new Clip(id, name, object);
				clip.playedBy(goal);
				draft = clip;
			}
			draft.saved(JsonParser.parseString(saved));
			return draft;
		}
	}

	public record Saved(long time, List<Entry> entries) {
	}

	// an animation removed from its file can't be saved over, so the draft has to add it back
	// rows alone have nothing to add back, their names end up in gone
	public static List<Draft> drafts(List<Entry> entries, Map<ResourceLocation, JsonElement> files, List<String> gone) {
		List<Draft> drafts = new ArrayList<>();
		for (Entry entry : entries) {
			if (entry.kind == Kind.SCRIPT) continue;
			Draft draft = entry.draft();
			if (!(files.get(draft.file()) instanceof JsonObject file && file.get("animations") instanceof JsonObject list && list.has(entry.name))) {
				if (draft instanceof Clip) draft.saved(JsonNull.INSTANCE);
				else if (entries.stream().anyMatch(other -> other.kind == Kind.CLIP && other.file.equals(entry.file) && other.name.equals(entry.name)))
					draft.saved(new JsonObject());
				else {
					gone.add(entry.name);
					continue;
				}
			}
			drafts.add(draft);
		}
		return drafts;
	}

	public static String write(Saved saved) {
		return GSON.toJson(saved);
	}

	// null when there's nothing to bring back
	@Nullable
	public static Saved load(Path file) {
		if (!Files.exists(file)) return null;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			List<Entry> entries = new ArrayList<>();
			for (JsonElement element : root.getAsJsonArray("entries")) {
				Entry entry = entry(element);
				if (entry != null) entries.add(entry);
			}
			// set the file aside instead of writing over it later
			if (entries.isEmpty() && !root.getAsJsonArray("entries").isEmpty()) throw new IllegalStateException("no entry can be read");
			return entries.isEmpty() ? null : new Saved(root.get("time").getAsLong(), entries);
		} catch (IOException | RuntimeException e) {
			Path broken = file.resolveSibling(file.getFileName() + ".broken");
			Constants.LOGGER.warn("Can't read the unsaved editor work, moving it to {}, {}", broken, e.toString());
			try {
				Files.move(file, broken, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException moving) {
				Constants.LOGGER.warn("Can't move {}", file, moving);
			}
			return null;
		}
	}

	@Nullable
	private static Entry entry(JsonElement element) {
		try {
			Entry entry = GSON.fromJson(element, Entry.class);
			Objects.requireNonNull(entry.pack);
			Objects.requireNonNull(entry.name);
			Objects.requireNonNull(entry.saved);
			if (entry.kind == Kind.SCRIPT) {
				ResourceLocation.parse(entry.file);
				Objects.requireNonNull(entry.json);
			} else entry.draft();
			return entry;
		} catch (RuntimeException e) {
			Constants.LOGGER.warn("Left out unsaved work that can't be read, {}", e.toString());
			return null;
		}
	}

	// null text removes the file
	public static boolean store(Path file, @Nullable String text) {
		try {
			if (text == null) {
				Files.deleteIfExists(file);
				return true;
			}
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, text);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			return true;
		} catch (IOException e) {
			// off thread, nothing else would hear about it
			Constants.LOGGER.warn("Can't write the unsaved editor work to {}", file, e);
			return false;
		}
	}

	public static void keep(Path file) {
		try {
			if (Files.exists(file)) Files.copy(file, file.resolveSibling(file.getFileName() + ".left"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Constants.LOGGER.warn("Can't keep a copy of {}", file, e);
		}
	}

	private Recovery() {
	}
}
