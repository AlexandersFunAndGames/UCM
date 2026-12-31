package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.alexander.ucm.neoforge.client.editor.Themes;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.texture.DynamicTexture;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Horizontal;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public abstract class Browser extends SearchPopup {
	// searched is lowercase
	record Tile(String id, Component name, @Nullable Component line, String searched, boolean current, Supplier<UIElement> picture, Runnable pick,
			@Nullable Consumer<UIEvent> menu) {
		Tile(String id, Component name, @Nullable Component line, String searched, boolean current, Supplier<UIElement> picture, Runnable pick) {
			this(id, name, line, searched, current, picture, pick, null);
		}
	}

	// no tiles is a heading
	record Category(String key, Component name, @Nullable ItemStack icon, int indent, @Nullable Supplier<List<Tile>> tiles) {
		Category(String key, Component name, Supplier<List<Tile>> tiles) {
			this(key, name, null, 0, tiles);
		}

		static Category heading(Component name) {
			return new Category("", name, null, 0, null);
		}
	}

	protected static final String ALL = "all";
	private static final int NAMES = 80;
	private static final Map<Class<?>, String> LAST = new HashMap<>();

	private final ScrollerView categories = new ScrollerView();
	private final ScrollerView grid = new ScrollerView();
	private final UIElement cells = new UIElement() {
		@Override
		public void drawBackgroundAdditional(GUIContext context) {
			frame();
		}
	};
	private final UIElement bottom = new UIElement();
	private final Map<Integer, UIElement> made = new HashMap<>();
	private final int tileWidth, tileHeight;
	// the category column grows with its longest name between these
	private final int fewestNames, mostNames;
	private int longestName;
	// built on show, a category click and new entries
	private List<Category> kinds = List.of();
	@Nullable
	private Category marked;
	private List<Tile> shown = List.of();
	private int across;

	protected Browser(int tileWidth, int tileHeight) {
		this(tileWidth, tileHeight, NAMES, NAMES);
	}

	protected Browser(int tileWidth, int tileHeight, int fewestNames, int mostNames) {
		this.tileWidth = tileWidth;
		this.tileHeight = tileHeight;
		this.fewestNames = fewestNames;
		this.mostNames = mostNames;
		list.setId("browser");
		search.setId("browser_search");
		categories.layout(l -> l.heightPercent(100).flexShrink(0));
		grid.layout(l -> l.flex(1).heightPercent(100));
		grid.scrollerStyle(s -> s.minScrollPixel(tileHeight / 2F).maxScrollPixel(tileHeight));
		grid.viewPort.addEventListener(UIEvents.LAYOUT_CHANGED, e -> lay());
		grid.verticalScroller.registerValueListener(value -> lay());
		cells.layout(l -> l.widthPercent(100));
		grid.addScrollViewChild(cells);
		UIElement body = new UIElement().layout(l -> l.widthPercent(100).flex(1).flexDirection(FlexDirection.ROW).gapAll(3));
		bottom.layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).gapAll(3).display(TaffyDisplay.NONE));
		list.addChildren(body.addChildren(categories, grid), bottom);
	}

	// a search always looks in the one with the key all
	protected abstract List<Category> categories();

	protected void button(UIElement button) {
		bottom.addChild(button);
		bottom.layout(l -> l.display(TaffyDisplay.FLEX));
	}

	protected int nameLines() {
		return 1;
	}

	// once per frame, before the tiles draw
	protected void frame() {
	}

	protected void fill() {
		if (kinds.isEmpty()) {
			kinds = categories();
			marked = null;
			// 16 for the padding and scrollbar, 18 for the icon
			Font font = Minecraft.getInstance().font;
			longestName = 16 + kinds.stream()
				.mapToInt(category -> font.width(category.name()) + category.indent() + 2 + (category.icon() == null ? 0 : 18))
				.max().orElse(0);
			place();
		}
		String key = search.getText().isBlank() ? LAST.get(getClass()) : ALL;
		Category picked = kinds.stream().filter(category -> category.key().equals(key)).findFirst().orElse(kinds.getFirst());
		shown = picked.tiles().get().stream().filter(tile -> matchesLower(tile.searched())).toList();
		if (picked == marked) return;
		marked = picked;
		categories.clearAllScrollViewChildren();
		for (Category category : kinds) categories.addScrollViewChild(category.tiles() == null ? heading(category) : categoryRow(category, category == picked));
	}

	@Override
	protected void refill() {
		split();
		fill();
		across = 0;
		made.clear();
		cells.clearAllChildren();
		grid.verticalScroller.setValue(0F);
		lay();
	}

	protected void reload() {
		kinds = List.of();
		refill();
	}

	@Override
	void hide() {
		super.hide();
		kinds = List.of();
	}

	private static UIElement heading(Category category) {
		Label label = new Label();
		label.setText(category.name().copy().withStyle(s -> s.withColor(EditorTheme.current().fadedOnList())));
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER).textWrap(TextWrap.HOVER_ROLL));
		label.setOverflowVisible(false);
		return label.layout(l -> l.widthPercent(100).height(12).marginTop(4).paddingLeft(4));
	}

	private UIElement categoryRow(Category category, boolean current) {
		UIElement row = new UIElement();
		row.setId("browser_category_" + category.key());
		Label label = new Label();
		label.setText(current ? category.name().copy().withStyle(s -> s.withColor(EditorTheme.current().selected & 0xFFFFFF)) : category.name());
		label.textStyle(s -> s.textAlignVertical(Vertical.CENTER).textWrap(TextWrap.HOVER_ROLL));
		label.setOverflowVisible(false);
		if (category.icon() != null) row.addChild(new HeldItem.Icon(category::icon).layout(l -> l.width(16).height(16).flexShrink(0)));
		row.addChild(label.layout(l -> l.flex(1).minWidth(0).heightPercent(100)));
		row.style(s -> s.backgroundTexture(lit(row, current)));
		if (category.key().startsWith("combo_")) row.style(s -> s.tooltips(category.name()));
		row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button != 0) return;
			LAST.put(getClass(), category.key());
			search.setText("", false);
			reload();
			search.focus();
		});
		return row.layout(l -> l.widthPercent(100).height(category.icon() == null ? 14 : 16).flexDirection(FlexDirection.ROW).gapAll(2)
			.paddingLeft(4 + category.indent()));
	}

	private IGuiTexture lit(UIElement element, boolean current) {
		IGuiTexture hover = new ColorRectTexture(hover());
		return DynamicTexture.of(() -> current ? Themes.picked() : element.isSelfOrChildHover() ? hover : IGuiTexture.EMPTY);
	}

	private void lay() {
		float width = grid.viewPort.getContentWidth(), height = grid.viewPort.getContentHeight();
		if (!isOpen() || width <= 0) return;
		int fit = Math.max(1, (int) (width / tileWidth));
		if (fit != across) {
			across = fit;
			made.clear();
			cells.clearAllChildren();
			float total = shown.isEmpty() ? 12 : Mth.positiveCeilDiv(shown.size(), across) * tileHeight;
			cells.layout(l -> l.height(total));
			if (shown.isEmpty()) {
				Label none = new Label();
				none.setText("ucm.animator.search.nothing");
				cells.addChild(none.layout(l -> l.widthPercent(100)));
			}
		}
		float top = grid.verticalScroller.getValue() * Math.max(0, Mth.positiveCeilDiv(shown.size(), across) * tileHeight - height);
		int first = Math.max(0, (int) (top / tileHeight) * across);
		int end = Math.min(shown.size(), ((int) ((top + height) / tileHeight) + 1) * across);
		made.entrySet().removeIf(entry -> {
			if (entry.getKey() >= first && entry.getKey() < end) return false;
			cells.removeChild(entry.getValue());
			return true;
		});
		int cell = (int) (width / across);
		for (int i = first; i < end; i++) {
			UIElement tile = made.get(i);
			if (tile == null) {
				tile = tile(shown.get(i));
				made.put(i, tile);
				cells.addChild(tile);
			}
			int column = i % across, row = i / across;
			tile.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(column * cell).top(row * tileHeight).width(cell - 1).height(tileHeight - 1));
		}
	}

	private UIElement tile(Tile tile) {
		UIElement element = new UIElement();
		element.setId(tile.id());
		UIElement picture = tile.picture().get();
		picture.setAllowHitTest(false);
		element.addChild(picture.layout(l -> l.widthPercent(100).flex(1)));
		element.addChild(text(tile.name(), nameLines()));
		if (tile.line() != null) element.addChild(text(tile.line().copy().withStyle(s -> s.withColor(EditorTheme.current().fadedOnList())), 1));
		element.style(s -> s.backgroundTexture(lit(element, tile.current()))
			.tooltips(tile.name(), Component.literal(tile.id()).withStyle(ChatFormatting.GRAY)));
		element.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (e.button == 1 && tile.menu() != null) tile.menu().accept(e);
			if (e.button != 0) return;
			hide();
			tile.pick().run();
		});
		element.layout(l -> l.paddingHorizontal(2));
		return element;
	}

	private static UIElement text(Component shown, int lines) {
		Label label = new Label();
		label.setText(shown);
		// wrapped names start at the top, anything past the last line is cut
		label.textStyle(s -> s.textAlignHorizontal(Horizontal.CENTER).textAlignVertical(lines == 1 ? Vertical.CENTER : Vertical.TOP)
			.textWrap(lines == 1 ? TextWrap.HOVER_ROLL : TextWrap.WRAP));
		label.setOverflowVisible(false);
		return label.layout(l -> l.widthPercent(100).height(lines * 10).flexShrink(0));
	}

	@Override
	protected void place() {
		UIElement root = getModularUI().ui.rootElement;
		float most = root.getSizeWidth() - 12, tallest = root.getSizeHeight() - 12;
		float width = Mth.clamp(root.getSizeWidth() * 0.8F, Math.min(520, most), Math.min(720, most));
		float height = Mth.clamp(root.getSizeHeight() * 0.8F, Math.min(360, tallest), Math.min(480, tallest));
		float left = (int) ((root.getSizeWidth() - width) / 2), top = (int) ((root.getSizeHeight() - height) / 2);
		list.layout(l -> l.left(left).top(top).width((int) width).height((int) height));
		int names = Math.max(fewestNames, Math.min(longestName, Math.min(mostNames, (int) width / 3)));
		categories.layout(l -> l.width(names));
	}

	@Override
	public void screenTick() {
		super.screenTick();
		lay();
	}

	@Override
	public boolean pressed(int key) {
		if (key != GLFW.GLFW_KEY_ENTER) return super.pressed(key);
		if (!shown.isEmpty()) {
			hide();
			shown.getFirst().pick().run();
		}
		return true;
	}
}
