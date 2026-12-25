package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.ScriptFile;
import com.alexander.ucm.editor.model.Slot;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.util.TreeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

class OverrideMenu {
	private static final Set<ScriptFile.Kind> KINDS = Set.of(ScriptFile.Kind.EVENT, ScriptFile.Kind.FUNCTION, ScriptFile.Kind.GOAL);

	private record Spot(String path, @Nullable JsonElement fallback) {
	}

	private final BlockView view;
	private final Map<UIElement, Spot> spots = new HashMap<>();

	OverrideMenu(BlockView view) {
		this.view = view;
		view.addEventListener(UIEvents.MOUSE_DOWN, this::open, true);
	}

	void clear() {
		spots.clear();
	}

	void spot(UIElement element, String path, @Nullable JsonElement fallback) {
		if (!view.editable() && KINDS.contains(view.file.kind())) spots.put(element, new Spot(path, fallback));
	}

	private void open(UIEvent e) {
		if (e.button != 1) return;
		UIElement element = e.target;
		while (element != null && !spots.containsKey(element)) element = element.getParent();
		if (element == null) return;
		e.stopPropagation();

		Spot spot = spots.get(element);
		String path = spot.path();
		boolean onBlock = view.elements.get(path) == element && view.file.find(path) instanceof Block;
		String block = onBlock ? path : blockAround(path);
		TreeBuilder.Menu menu = TreeBuilder.Menu.start();
		if (block != null) {
			view.selected = block;
			menu.leaf("ucm.editor.block.copy", view.clipboard::copy);
		}
		if (!onBlock) menu.leaf("ucm.editor.block.override.field", () -> override(path, spot.fallback()));
		if (block != null) menu.leaf("ucm.editor.block.override", () -> override(block, null));
		view.host.readOnlyMenu(menu);
		FileMenu.open(view.getModularUI(), e, menu);
	}

	@Nullable
	private String blockAround(String path) {
		String parent = BlockView.parent(path);
		while (parent != null && !(view.file.find(parent) instanceof Block)) parent = BlockView.parent(parent);
		return parent;
	}

	private void override(String spot, @Nullable JsonElement fallback) {
		String path = view.file.loaded(spot), id = null;
		for (String at = spot; at != null; at = BlockView.parent(at)) {
			if (!(view.file.find(at) instanceof Block block) || block.id() == null) continue;
			id = block.id();
			path = at.equals(spot) ? null : spot.substring(at.length() + 1);
			break;
		}
		ResourceLocation target = view.schema.file();
		String name = id == null ? path : id.replace('/', '_') + "/" + (path == null ? "whole_block" : path);
		String file = target.getNamespace() + ":" + Scripts.OVERRIDES + target.getPath() + "/"
			+ name.toLowerCase(Locale.ROOT).replace("]", "").replaceAll("[^a-z0-9_./-]", "_");
		if (file.length() > EditorFiles.MAX_ID) {
			view.say(Component.translatable("ucm.editor.block.override.long"));
			return;
		}

		JsonObject json = new JsonObject();
		json.addProperty("target", id == null ? target.toString() : target + "#" + id);
		if (path != null) json.addProperty("path", path);
		Slot slot = view.file.find(spot);
		JsonElement current = slot == null ? fallback : slot.encode();
		if (current != null) json.add("replace", current);
		view.host.openOverride(file, EditorFiles.pretty(json));
	}
}
