package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.editor.Dropdown;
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
import com.lowdragmc.lowdraglib2.gui.ui.elements.Menu;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.event.HoverTooltips;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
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
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

public abstract class Browser extends SearchPopup {
	// searched is lowercase. a tile with a key is clicked to select and double clicked to pick
	public record Tile(String id, Component name, List<Component> lines, String searched, boolean current, Supplier<UIElement> picture, Runnable pick,
			@Nullable Object key, @Nullable Consumer<UIEvent> menu) {
		public Tile(String id, Component name, List<Component> lines, String searched, boolean current, Supplier<UIElement> picture, Runnable pick) {
			this(id, name, lines, searched, current, picture, pick, null, null);
		}
	}

	// no tiles is a heading
	public record Category(String key, Component name, @Nullable ItemStack icon, int indent, @Nullable Supplier<List<Tile>> tiles) {
		public Category(String key, Component name, Supplier<List<Tile>> tiles) {
			this(key, name, null, 0, tiles);
		}

		static Category heading(String key, Component name) {
			return new Category(key, name, null, 0, null);
		}
	}

	protected static final String ALL = "all";
	private static final int NAMES = 80;
	private static final long DOUBLE_CLICK = 300;
	private static final Map<Class<?>, String> LAST = new HashMap<>(), SECTION = new HashMap<>();

	private final UIElement dim = new UIElement();
	private final UIElement sidebar = new UIElement();
	private final Dropdown<String> section = new Dropdown<>();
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
	@Nullable
	protected Object selected;
	@Nullable
	private UIElement clicked;
	private long clickedAt;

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
		search.setTextResponder(text -> {
			selected = null;
			refill();
		});
		dim.setId("browser_dim");
		dim.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
		dim.style(s -> s.backgroundTexture(Themes.DIM));
		dim.addEventListener(UIEvents.MOUSE_DOWN, e -> hide());
		dim.stopInteractionEventsPropagation();
		section.setId("browser_section");
		section.layout(l -> l.widthPercent(100));
		section.setCandidateUIProvider(key -> new Label().setText(kinds.stream()
			.filter(category -> category.tiles() == null && category.key().equals(key)).findFirst().map(Category::name)
			.orElseGet(() -> Component.translatable("ucm.animator.browser.section.all"))));
		section.setOnValueChanged(key -> {
			SECTION.put(getClass(), key);
			rows();
			search.focus();
		});
		sidebar.layout(l -> l.heightPercent(100).flexShrink(0).gapAll(3));
		categories.layout(l -> l.widthPercent(100).flex(1));
		sidebar.addChildren(section, categories);
		grid.layout(l -> l.flex(1).heightPercent(100));
		grid.scrollerStyle(s -> s.minScrollPixel(tileHeight / 2F).maxScrollPixel(tileHeight));
		grid.viewPort.addEventListener(UIEvents.LAYOUT_CHANGED, e -> lay());
		grid.verticalScroller.registerValueListener(value -> lay());
		cells.layout(l -> l.widthPercent(100));
		grid.addScrollViewChild(cells);
		UIElement body = new UIElement().layout(l -> l.widthPercent(100).flex(1).flexDirection(FlexDirection.ROW).gapAll(3));
		bottom.layout(l -> l.widthPercent(100).flexDirection(FlexDirection.ROW).gapAll(3).display(TaffyDisplay.NONE));
		list.addChildren(body.addChildren(sidebar, grid), bottom);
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

	// the selected tile may have changed
	protected void chose() {
	}

	@Nullable
	protected Tile chosen() {
		return shown.stream().filter(tile -> tile.key() != null && tile.key().equals(selected)).findFirst().orElse(null);
	}

	protected void take(Tile tile) {
		hide();
		tile.pick().run();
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
			sections();
			place();
		}
		String key = search.getText().isBlank() ? LAST.get(getClass()) : ALL;
		Category picked = kinds.stream().filter(category -> category.key().equals(key)).findFirst().orElse(kinds.getFirst());
		shown = picked.tiles().get().stream().filter(tile -> matchesLower(tile.searched())).toList();
		if (picked != marked) {
			marked = picked;
			rows();
		}
		chose();
	}

	private void sections() {
		List<String> headings = kinds.stream().filter(category -> category.tiles() == null).map(Category::key).toList();
		boolean several = headings.size() > 1;
		section.setDisplay(several);
		section.setCandidates(Stream.concat(Stream.of(ALL), headings.stream()).toList());
		String last = SECTION.get(getClass());
		section.setSelected(several && headings.contains(last) ? last : ALL, false);
	}

	// a section is a heading and the indented rows under it
	private void rows() {
		String only = section.getValue();
		String under = "";
		categories.clearAllScrollViewChildren();
		for (Category category : kinds) {
			boolean heading = category.tiles() == null;
			if (heading) under = category.key();
			else if (category.indent() == 0) under = "";
			if (!only.equals(ALL) && (heading || !under.equals(only))) continue;
			categories.addScrollViewChild(heading ? heading(category) : categoryRow(category, category == marked));
		}
	}

	@Override
	protected void refill() {
		split();
		grid.verticalScroller.setValue(0F);
		redraw();
	}

	// new tiles, the scroll stays where it is
	protected void redraw() {
		fill();
		across = 0;
		made.clear();
		cells.clearAllChildren();
		lay();
	}

	protected void reload() {
		kinds = List.of();
		refill();
	}

	@Override
	public void show() {
		close();
		// over the gizmo balls and everything else with a zIndex. set every time, the tutorial raises open lists
		dim.style(s -> s.zIndex(10));
		list.style(s -> s.zIndex(11));
		section.dialog.style(s -> s.zIndex(12));
		getModularUI().ui.rootElement.addChild(dim);
		super.show();
	}

	@Override
	void hide() {
		super.hide();
		section.hide();
		if (dim.getParent() != null) dim.getParent().removeChild(dim);
		kinds = List.of();
	}

	// the section list and the right click menu take the focus without closing this
	@Override
	protected boolean keepsOpen(@Nullable UIElement focus) {
		return focus instanceof Menu<?, ?> || focus != null && (focus == section.dialog || section.dialog.isAncestorOf(focus));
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
		row.style(s -> s.backgroundTexture(lit(row, () -> current)));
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

	private IGuiTexture lit(UIElement element, BooleanSupplier current) {
		IGuiTexture hover = new ColorRectTexture(hover());
		return DynamicTexture.of(() -> current.getAsBoolean() ? Themes.picked() : element.isSelfOrChildHover() ? hover : IGuiTexture.EMPTY);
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
		for (Component line : tile.lines()) element.addChild(text(line.copy().withStyle(s -> s.withColor(EditorTheme.current().fadedOnList())), 1));
		element.style(s -> s.backgroundTexture(lit(element, () -> tile.current() || tile.key() != null && tile.key().equals(selected)))
			.tooltips(tile.id().equals("minecraft:air") ? new Component[] {tile.name()}
				: new Component[] {tile.name(), Component.literal(tile.id()).withStyle(ChatFormatting.GRAY)}));
		// or it covers the right click menu
		element.addEventListener(UIEvents.HOVER_TOOLTIPS, e -> {
			if (getModularUI().getFocusedElement() instanceof Menu<?, ?>) e.hoverTooltips = HoverTooltips.empty();
		});
		element.addEventListener(UIEvents.MOUSE_DOWN, e -> {
			if (tile.key() == null) {
				if (e.button == 0) take(tile);
				return;
			}
			if (e.button != 0 && e.button != 1) return;
			selected = tile.key();
			chose();
			search.focus();
			if (e.button == 1) {
				if (tile.menu() != null) tile.menu().accept(e);
				return;
			}
			// the same element twice, a new search or category makes new ones
			boolean twice = clicked == element && Util.getMillis() - clickedAt < DOUBLE_CLICK;
			clicked = element;
			clickedAt = Util.getMillis();
			if (twice) take(tile);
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
		sidebar.layout(l -> l.width(names));
	}

	@Override
	public void screenTick() {
		super.screenTick();
		lay();
	}

	@Override
	public boolean pressed(int key) {
		// escape closes what's open on top first
		if (key == GLFW.GLFW_KEY_ESCAPE && getModularUI().getFocusedElement() instanceof Menu<?, ?> menu) {
			menu.close();
			search.focus();
			return true;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE && section.isOpen()) {
			section.hide();
			search.focus();
			return true;
		}
		if (key != GLFW.GLFW_KEY_ENTER) return super.pressed(key);
		Tile tile = chosen();
		if (tile == null && !shown.isEmpty() && (shown.getFirst().key() == null || !search.getText().isBlank())) tile = shown.getFirst();
		if (tile != null) take(tile);
		return true;
	}
}
