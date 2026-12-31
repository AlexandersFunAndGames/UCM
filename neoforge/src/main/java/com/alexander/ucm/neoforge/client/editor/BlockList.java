package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.client.editor.anim.Popup;
import com.alexander.ucm.neoforge.client.editor.anim.SearchList;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

class BlockList extends SearchList {
	private final BlockView view;
	private final Map<String, End> ends = new HashMap<>();
	@Nullable
	private End end;

	private record End(UIElement box, String to, boolean insert, Function<Slot, Slot> put) {}

	BlockList(BlockView view) {
		this.view = view;
		layout(l -> l.positionType(TaffyPosition.ABSOLUTE));
		list.style(s -> s.zIndex(4));
	}

	void clear() {
		ends.clear();
	}

	void at(String listPath, UIElement box, String to, boolean insert, Function<Slot, Slot> put) {
		ends.put(listPath, new End(box, to, insert, put));

		boolean onWhite = EditorTheme.current() == EditorTheme.LIGHT && !listPath.contains("[");
		int color = onWhite ? EditorTheme.LIGHT.faded : 0xE0E0E0;
		SpriteTexture icon = SpriteTexture.of(Themes.SHEET).setSprite(96, 0, 10, 10).setColor(0xFF000000 | color);
		UIElement plus = new UIElement().layout(l -> l.width(10).height(10)).style(s -> s.background(icon));
		Label hint = BlockView.white(Component.translatable("ucm.editor.actions.drop"));
		hint.textStyle(s -> s.textColor(color).textShadow(!onWhite));
		box.layout(l -> l.paddingLeft(4).paddingTop(3));
		box.addChild(new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(3)).addChildren(plus, hint));

		box.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			// the press may have rebuilt the blocks, look the box up by path
			if (e.button == 0) BlockView.later(() -> toggle(listPath));
			else Popup.close();
		});
	}

	private void toggle(String listPath) {
		End clicked = ends.get(listPath);
		if (clicked == null) return;
		if (Popup.open() == this && end == clicked) {
			Popup.close();
			return;
		}
		end = clicked;
		if (clicked.box.getSizeHeight() > 0) show();
		// a freshly rebuilt box isn't laid out yet
		else clicked.box.addEventListener(UIEvents.TICK, e -> {
			if (clicked.box.getSizeHeight() == 0) return;
			clicked.box.removeEventListener(UIEvents.TICK, e.currentListener);
			show();
		});
	}

	// false when the list's search isn't where the paste goes
	boolean paste(Block block, UIElement focused) {
		if (Popup.open() != this || focused != search) return false;
		if (view.refuse(end.to, block)) return true;
		if (view.file.takes(end.to, block)) {
			Popup.close();
			view.drops.add(end.to, end.insert, end.put.apply(view.file.freeIds(block, null)));
		} else view.say(Component.translatable("ucm.editor.paste.no_fit"));
		return true;
	}

	@Override
	protected UIElement anchor() {
		return end.box;
	}

	@Override
	protected boolean onOpener() {
		return end.box.isSelfOrChildHover();
	}

	@Override
	protected int hover() {
		return 0x40000000;
	}

	@Override
	public void screenTick() {
		super.screenTick();
		if (Popup.open() == this && !SuggestField.inSight(end.box)) Popup.close();
	}

	@Override
	protected void fill() {
		String typed = search.getText().toLowerCase(Locale.ROOT);
		Palette palette = view.host.palette();
		boolean headed = false;
		for (Completion variable : palette.variables) {
			Slot slot = new Slot.Var(variable.name().substring(1));
			if (Palette.rank(variable, typed) > 2 || !view.drops.offers(end.to, slot)) continue;
			if (!headed) header(Component.translatable("ucm.editor.category.variables"));
			headed = true;
			entry(variable.label(), variable.name(), "variables", slot).style(s -> s.tooltips(JsonArea.line(variable)));
		}
		for (Map.Entry<String, List<ResourceLocation>> group : palette.groups.entrySet()) {
			headed = false;
			for (ResourceLocation id : group.getValue()) {
				Block block = palette.create(id);
				if (palette.rank(id, typed) > 2 || !view.drops.offers(end.to, block)) continue;
				if (!headed) header(Component.translatableWithFallback("ucm.editor.category." + group.getKey(), group.getKey()));
				headed = true;
				Palette.explain(entry(BlockView.name(id), id.toString(), group.getKey(), block), id);
			}
		}
		if (!typed.isEmpty()) described(typed, palette);
	}

	private void described(String typed, Palette palette) {
		boolean headed = false;
		for (Completion variable : palette.variables) {
			Slot slot = new Slot.Var(variable.name().substring(1));
			if (Palette.rank(variable, typed) != 3 || !view.drops.offers(end.to, slot)) continue;
			if (!headed) header(Component.translatable("ucm.editor.search.described"));
			headed = true;
			entry(variable.label(), variable.name(), "variables", slot).style(s -> s.tooltips(JsonArea.line(variable)));
		}
		for (Map.Entry<String, List<ResourceLocation>> group : palette.groups.entrySet()) {
			for (ResourceLocation id : group.getValue()) {
				if (palette.rank(id, typed) != 3) continue;
				Block block = palette.create(id);
				if (!view.drops.offers(end.to, block)) continue;
				if (!headed) header(Component.translatable("ucm.editor.search.described"));
				headed = true;
				Palette.explain(entry(BlockView.name(id), id.toString(), group.getKey(), block), id);
			}
		}
	}

	private UIElement entry(Component name, String id, String group, Slot slot) {
		UIElement row = row(name.copy().withStyle(ChatFormatting.WHITE), id, false, 4, () -> view.drops.add(end.to, end.insert, end.put.apply(slot)));
		row.layout(l -> l.height(14).paddingAll(1)).style(s -> s.background(BlockView.sprite(0, 2, BlockView.color(group))));
		return row.getChildren().getFirst();
	}
}
