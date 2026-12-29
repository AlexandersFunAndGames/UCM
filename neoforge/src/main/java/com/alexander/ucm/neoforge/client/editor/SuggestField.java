package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.script.ValueType;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.Function;

class SuggestField extends TextField {
	private final Function<String, List<Completion>> offered;
	private final Runnable picked;
	final Suggestions popup = new Suggestions(SuggestField::type, this::accept);
	// whether Enter takes the first row without picking it
	BiPredicate<Completion, String> preselects = (first, typed) -> !typed.isEmpty() && first.name().regionMatches(true, 0, typed, 0, typed.length());

	SuggestField(Function<String, List<Completion>> offered) {
		this(offered, () -> {});
	}

	SuggestField(Function<String, List<Completion>> offered, Runnable picked) {
		this.offered = offered;
		this.picked = picked;
		popup.style(s -> s.zIndex(4));
		addEventListener(UIEvents.FOCUS, e -> {
			if (getModularUI() != null && !open()) refill();
		});
		addEventListener(UIEvents.BLUR, e -> {
			if (!popup.isSelfOrChildHover()) popup.hide();
		}, true);
		popup.addEventListener(UIEvents.MOUSE_DOWN, e -> focus(), true);
		// a rebuild removes the field without a blur
		popup.addEventListener(UIEvents.TICK, e -> {
			if (getModularUI() == null || !isFocused() && !popup.isSelfOrChildHover() || !inSight(this)) BlockView.later(popup::hide);
			else place();
		});
	}

	static List<Completion> matching(List<Completion> completions, String typed) {
		String word = typed.toLowerCase(Locale.ROOT);
		List<Completion> found = completions.stream()
			.filter(c -> c.name().toLowerCase(Locale.ROOT).contains(word))
			.sorted(Comparator.comparingInt(c -> c.name().equals(typed) ? 0 : c.name().toLowerCase(Locale.ROOT).startsWith(word) ? 1 : 2))
			.toList();
		return found.size() == 1 && found.getFirst().name().equals(typed) ? List.of() : found;
	}

	private static Component type(Completion completion) {
		ValueType type = ValueType.parse(completion.type(), "", ClientIds.types());
		return type == null || type == ValueType.ANY ? Component.empty() : BlockView.typeName(type);
	}

	@Override
	public String name() {
		return "text-field";
	}

	boolean open() {
		return popup.getParent() != null;
	}

	boolean onList() {
		return open() && popup.isSelfOrChildHover();
	}

	List<Completion> shown() {
		return popup.shown();
	}

	void hide() {
		popup.hide();
	}

	@Override
	public boolean ownsKey(UIEvent event) {
		return open() && popup.takes(event.keyCode) || super.ownsKey(event);
	}

	@Override
	protected void onKeyDown(UIEvent event) {
		if (open() && popup.key(event.keyCode)) {
			event.stopImmediatePropagation();
			return;
		}
		String before = getValue();
		super.onKeyDown(event);
		if (open() && !getValue().equals(before)) refill();
	}

	@Override
	protected void onCharTyped(UIEvent event) {
		super.onCharTyped(event);
		refill();
	}

	private void refill() {
		List<Completion> found = isActive() ? offered.apply(getValue()) : List.of();
		if (found.isEmpty()) {
			popup.hide();
			return;
		}
		popup.fill(found);
		if (!preselects.test(found.getFirst(), getValue())) popup.unpick();
		if (!open()) getModularUI().ui.rootElement.addChild(popup);
		place();
	}

	static boolean inSight(UIElement element) {
		ScrollerView view = element.getFirstAncestorOfType(ScrollerView.class);
		if (view == null) return true;
		UIElement port = view.viewPort;
		return element.getPositionY() + element.getSizeHeight() > port.getContentY()
			&& element.getPositionY() < port.getContentY() + port.getContentHeight()
			&& element.getPositionX() + element.getSizeWidth() > port.getContentX()
			&& element.getPositionX() < port.getContentX() + port.getContentWidth();
	}

	private void place() {
		UIElement root = getModularUI().ui.rootElement;
		float height = popup.fullHeight();
		float below = getPositionY() + getSizeHeight();
		boolean above = below + height > getModularUI().getScreenHeight() && getPositionY() > height;
		Vector2f at = root.worldToLocalLayoutOffset(localToWorld(new Vector2f(getPositionX(), above ? getPositionY() - height : below)));
		float left = Math.max(0, Math.min(at.x, root.getSizeWidth() - Suggestions.WIDTH));
		popup.layout(l -> l.left(left).top(at.y).height(height));
	}

	private void accept(Completion completion) {
		popup.hide();
		setText(completion.name(), true);
		picked.run();
	}
}
