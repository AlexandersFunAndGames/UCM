package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.editor.model.Slot.MapOf;
import com.alexander.ucm.neoforge.client.editor.BlockView.Drag;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

class BlockDrops {
	private static final IGuiTexture DROP = BlockView.sprite(48, 0, 0xFFFFA0);

	private final BlockView view;
	private final Set<UIElement> targets = new HashSet<>();

	BlockDrops(BlockView view) {
		this.view = view;
	}

	void clear() {
		targets.clear();
	}

	void target(UIElement target, String path, Consumer<Drag> drop) {
		if (!view.editable()) return;
		targets.add(target);
		target.addEventListener(UIEvents.DRAG_ENTER, e -> {
			if (e.dragHandler.draggingObject instanceof Drag drag && view.schema.refused(path, drag.slot()) == null && view.file.takes(path, drag.slot()) && nearest(e.target) == target) target.style(s -> s.overlay(DROP));
		}, true);
		target.addEventListener(UIEvents.DRAG_LEAVE, e -> {
			if (e.relatedTarget == null || nearest(e.relatedTarget) != target) target.style(s -> s.overlay(view.overlays.getOrDefault(target, IGuiTexture.EMPTY)));
		}, true);
		target.addEventListener(UIEvents.DRAG_PERFORM, e -> {
			if (!(e.dragHandler.draggingObject instanceof Drag drag) || view.refuse(path, drag.slot()) || !view.file.takes(path, drag.slot())) return;
			e.stopPropagation();
			target.style(s -> s.overlay(view.overlays.getOrDefault(target, IGuiTexture.EMPTY)));
			drop.accept(drag);
		});
	}

	@Nullable
	private UIElement nearest(@Nullable UIElement element) {
		for (UIElement at = element; at != null; at = at.getParent()) {
			if (targets.contains(at)) return at;
		}
		return null;
	}

	void transfer(Drag drag, Slot slot, String to, boolean insert) {
		String from = drag.from();
		if (from != null && (inside(to, from) || BlockView.isRoot(from))) return;
		if (BlockView.isRoot(to)) {
			if (from != null) return;
			view.file.set(to, slot);
			view.edited(true);
			return;
		}
		Place source = from == null ? null : place(from);
		Place dest = place(to);
		view.file.edit(() -> {
			int index = dest.index();
			if (source != null) {
				source.take();
				if (source.list() == dest.list() && source.index() < index) index--;
			}
			if (dest.list() == null) dest.map().put(dest.key(), slot);
			else if (insert) dest.list().add(index, slot);
			else dest.list().set(index, slot);
		});
		view.selected = null;
		view.edited(true);
	}

	private record Place(@Nullable List<Slot> list, @Nullable Map<String, Slot> map, int index, String key) {
		void take() {
			if (list != null) list.remove(index);
			else map.remove(key);
		}
	}

	private Place place(String path) {
		if (path.endsWith("]")) {
			int open = path.lastIndexOf('[');
			ListOf list = (ListOf) view.file.get(path.substring(0, open));
			return new Place(list.items(), null, Integer.parseInt(path.substring(open + 1, path.length() - 1)), "");
		}
		int dot = path.lastIndexOf('.');
		Slot parent = view.file.get(path.substring(0, dot));
		Map<String, Slot> map = parent instanceof Block block ? block.inputs() : ((MapOf) parent).entries();
		return new Place(null, map, -1, path.substring(dot + 1));
	}

	private static boolean inside(String path, String parent) {
		if (!path.startsWith(parent)) return false;
		return path.length() == parent.length() || path.charAt(parent.length()) == '.' || path.charAt(parent.length()) == '[';
	}
}
