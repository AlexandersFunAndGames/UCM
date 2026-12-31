package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.editor.model.Slot.ListOf;
import com.alexander.ucm.neoforge.client.EditorKeys;
import com.alexander.ucm.neoforge.client.editor.BlockView.Drag;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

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

	void target(UIElement target, String to, boolean insert, Function<Drag, Slot> slot) {
		if (!view.editable()) return;
		targets.add(target);
		target.addEventListener(UIEvents.DRAG_ENTER, e -> {
			if (e.dragHandler.draggingObject instanceof Drag drag && nearest(e.target) == target
					&& view.schema.refused(to, drag.slot()) == null && fits(drag, to, insert)) {
				target.style(s -> s.overlay(DROP));
			}
		}, true);
		target.addEventListener(UIEvents.DRAG_LEAVE, e -> {
			if (e.relatedTarget == null || nearest(e.relatedTarget) != target) {
				target.style(s -> s.overlay(view.overlays.getOrDefault(target, IGuiTexture.EMPTY)));
			}
		}, true);
		target.addEventListener(UIEvents.DRAG_PERFORM, e -> {
			// LDLib2 fires drag perform for a plain click too
			if (Math.abs(e.x - e.dragStartX) < 3 && Math.abs(e.y - e.dragStartY) < 3) return;
			if (!(e.dragHandler.draggingObject instanceof Drag drag) || nearest(e.target) != target) return;
			if (view.refuse(to, drag.slot()) || !fits(drag, to, insert)) return;
			e.stopPropagation();
			target.style(s -> s.overlay(view.overlays.getOrDefault(target, IGuiTexture.EMPTY)));
			transfer(drag.from(), slot.apply(drag), to, insert);
		});
	}

	boolean offers(String to, Slot slot) {
		return view.schema.refused(to, slot) == null && view.file.takes(to, slot);
	}

	void add(String to, boolean insert, Slot slot) {
		transfer(null, slot, to, insert);
	}

	@Nullable
	private UIElement nearest(@Nullable UIElement element) {
		for (UIElement at = element; at != null; at = at.getParent()) {
			if (targets.contains(at)) return at;
		}
		return null;
	}

	private boolean fits(Drag drag, String to, boolean insert) {
		String from = drag.from();
		if (from != null) {
			if (inside(to, from) || !insert && inside(from, to)) return false;
			if (BlockView.isRoot(to) && view.file.listsActions(to)) return false;
		}
		return view.file.takes(to, drag.slot());
	}

	// look up both places first, removing shifts list indices
	private void transfer(@Nullable String from, Slot slot, String to, boolean insert) {
		Place source = from == null ? null : place(from);
		Place dest = place(to);
		Slot[] replaced = {null};
		view.file.edit(() -> {
			int index = dest.index();
			if (source != null) {
				source.take();
				if (source.list() == dest.list() && source.index() < index) index--;
			}
			if (dest.list() == null) replaced[0] = dest.map().put(dest.key(), slot);
			else if (insert) dest.list().add(index, slot);
			else replaced[0] = dest.list().set(index, slot);
		});
		view.selected = null;
		view.edited(true);
		// a wrapped block is still there
		if (replaced[0] instanceof Block old && !(slot instanceof Block outer && outer.inputs().containsValue(old))) {
			view.say(Component.translatable("ucm.editor.drop.replaced", BlockView.name(old.typeId()), EditorKeys.name(EditorKeys.UNDO)));
		}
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
		return new Place(null, view.file.entries(path), -1, path.substring(path.lastIndexOf('.') + 1));
	}

	private static boolean inside(String path, String parent) {
		if (!path.startsWith(parent)) return false;
		return path.length() == parent.length() || path.charAt(parent.length()) == '.' || path.charAt(parent.length()) == '[';
	}
}
