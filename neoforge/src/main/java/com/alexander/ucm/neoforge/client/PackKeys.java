package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.input.PackKey;
import com.alexander.ucm.mixin.KeyMappingAccessor;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.neoforge.PackKeyPayload;
import com.alexander.ucm.platform.PlatformHelper;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.StringUtil;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.commons.lang3.ArrayUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public final class PackKeys {
	public static final String CATEGORY = "key.categories.ucm.pack";
	private static final Path FILE = PlatformHelper.getInstance().getConfigDir().resolve("ucm-keys.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final List<Mapping> MAPPINGS = new ArrayList<>();
	private static final List<Move.Trigger> CLICKED = new ArrayList<>();
	private static final JsonObject PICKED = read();

	private static final class Mapping extends KeyMapping {
		private final PackKey key;
		private String binding;
		private boolean told;

		private Mapping(PackKey key) {
			super("key.ucm.pack." + key.id(), KeyConflictContext.IN_GAME, button(key.standard()), CATEGORY);
			this.key = key;
			if (PICKED.get(key.id().toString()) instanceof JsonPrimitive p) {
				String[] parts = p.getAsString().split(":", 2);
				setKeyModifierAndCode(parts.length > 1 ? KeyModifier.valueFromString(parts[1]) : KeyModifier.NONE, button(parts[0]));
			}
			binding = binding();
		}

		@Override
		public String getName() {
			return StringUtil.filterText(key.name().getString());
		}

		// same format as options.txt
		private String binding() {
			return getKeyModifier() == KeyModifier.NONE ? saveString() : saveString() + ":" + getKeyModifier();
		}

		private void tell(boolean down) {
			told = down;
			PacketDistributor.sendToServer(new PackKeyPayload(key.id(), down));
		}
	}

	public static void load(List<PackKey> keys) {
		List<Mapping> gone = MAPPINGS.stream().filter(mapping -> !keys.contains(mapping.key)).toList();
		// release held keys first, one that only got renamed is still known to the server
		gone.stream().filter(mapping -> mapping.told).forEach(mapping -> mapping.tell(false));
		remove(gone);
		List<PackKey> known = MAPPINGS.stream().map(mapping -> mapping.key).toList();
		List<Mapping> added = keys.stream().filter(key -> !known.contains(key)).map(Mapping::new).toList();
		MAPPINGS.addAll(added);
		Options options = Minecraft.getInstance().options;
		options.keyMappings = ArrayUtils.addAll(options.keyMappings, added.toArray(KeyMapping[]::new));
		KeyMapping.resetMapping();
	}

	public static void clear() {
		remove(List.copyOf(MAPPINGS));
		CLICKED.clear();
	}

	private static void remove(List<Mapping> gone) {
		save();
		MAPPINGS.removeAll(gone);
		Options options = Minecraft.getInstance().options;
		options.keyMappings = ArrayUtils.removeElements(options.keyMappings, gone.toArray(KeyMapping[]::new));
		KeyMappingAccessor.ucm$getAll().values().removeAll(gone);
		if (MAPPINGS.isEmpty()) KeyMappingAccessor.ucm$getCategories().remove(CATEGORY);
		KeyMapping.resetMapping();
	}

	public static void tick() {
		CLICKED.clear();
		if (Minecraft.getInstance().player == null) return;
		save();
		for (Mapping mapping : MAPPINGS) {
			boolean clicked = false;
			while (mapping.consumeClick()) clicked = true;
			if (clicked) CLICKED.add(new Move.Trigger(mapping.key.id()));
			// a quick tap is already released by now
			if (!mapping.told && (clicked || mapping.isDown())) mapping.tell(true);
			if (mapping.told && !mapping.isDown()) mapping.tell(false);
		}
	}

	public static String name(String id) {
		KeyMapping mapping = mapping(id);
		return mapping == null ? id : mapping.getName();
	}

	@Nullable
	public static KeyMapping mapping(String id) {
		for (Mapping mapping : MAPPINGS) {
			if (mapping.key.id().toString().equals(id)) return mapping;
		}
		return null;
	}

	public static List<String> ids() {
		return MAPPINGS.stream().map(mapping -> mapping.key.id().toString()).sorted().toList();
	}

	public static List<Move.Trigger> clicked() {
		return CLICKED;
	}

	public static boolean isDown(Move.Trigger input) {
		return MAPPINGS.stream().anyMatch(mapping -> mapping.isDown() && input.equals(new Move.Trigger(mapping.key.id())));
	}

	// there's no rebind event, and key screens don't all use the same method
	private static void save() {
		boolean changed = false;
		for (Mapping mapping : MAPPINGS) {
			String binding = mapping.binding();
			if (binding.equals(mapping.binding)) continue;
			changed = true;
			mapping.binding = binding;
			if (mapping.isDefault()) PICKED.remove(mapping.key.id().toString());
			else PICKED.addProperty(mapping.key.id().toString(), binding);
		}
		if (!changed) return;
		try {
			Files.writeString(FILE, GSON.toJson(PICKED));
		} catch (IOException e) {
			Constants.LOGGER.warn("Couldn't save {}", FILE, e);
		}
	}

	private static JsonObject read() {
		if (!Files.exists(FILE)) return new JsonObject();
		try (Reader reader = Files.newBufferedReader(FILE)) {
			return GsonHelper.parse(reader);
		} catch (IOException | JsonParseException e) {
			Path aside = FILE.resolveSibling("ucm-keys.json.broken");
			Constants.LOGGER.warn("Couldn't read {}, pack keys start with their defaults and the old file goes to {}", FILE, aside, e);
			try {
				Files.move(FILE, aside, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException moving) {
				Constants.LOGGER.warn("Couldn't move {}", FILE, moving);
			}
			return new JsonObject();
		}
	}

	public static InputConstants.Key button(String name) {
		try {
			return InputConstants.getKey(name);
		} catch (IllegalArgumentException | StringIndexOutOfBoundsException e) {
			Constants.LOGGER.warn("There's no key '{}', the pack key stays unbound", name);
			return InputConstants.UNKNOWN;
		}
	}

	private PackKeys() {
	}
}
