package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.Schema;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.LanguageDefinition;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.StyleManager;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.TokenType;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.TokenTypes;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import dev.vfyjxf.taffy.style.FlexDirection;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class JsonArea extends CodeEditor {
	private static final String QUOTED = "\"(?:[^\"\\\\]++|\\\\.)*+";
	private static final TokenType KEY = new TokenType("Key").setPattern(QUOTED + "\"(?=\\s*:)");
	private static final TokenType VARIABLE = new TokenType("Variable").setPattern("\"\\$(?!\\$)(?:[^\"\\\\]++|\\\\.)*+\"?");
	private static final TokenType STRING = new TokenType("String").setPattern(QUOTED + "\"?");
	private static final TokenType NUMBER = new TokenType("Number").setPattern("-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");
	private static final TokenType KEYWORD = new TokenType("Keyword").setPattern("\\b(?:true|false|null)\\b");
	private static final TokenType PUNCTUATION = new TokenType("Punctuation").setPattern("[{}\\[\\]:,]");
	private static final LanguageDefinition JSON = new LanguageDefinition("JSON",
		List.of(KEY, VARIABLE, STRING, NUMBER, KEYWORD, PUNCTUATION, TokenTypes.WHITESPACE, TokenTypes.OTHER), Set.of("{", "["));
	private static final int ROW = 12, ROWS = 8, MOST = 50, WIDTH = 190;

	@Nullable
	ResourceLocation file;
	@Nullable
	Runnable moved;
	private final ScrollerView popup = new ScrollerView();
	private final List<UIElement> rows = new ArrayList<>();
	private List<Completion> shown = List.of();
	private int picked;
	private int tokenStart;
	private Set<Integer> marked = Set.of();
	private int broken = -1;
	private int line = -1, col;
	private float scrollX, scrollY;
	private boolean stale, offscreen;
	@Nullable
	private Cursor scanned;
	private String scannedText = "";
	private int scannedOffset;

	JsonArea() {
		setLanguage(JSON);
		recolor();
		popup.addClass("__selector_dialog__");
		popup.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(WIDTH).paddingAll(2)).style(s -> s.zIndex(2));
		popup.stopInteractionEventsPropagation();
	}

	void recolor() {
		EditorTheme theme = EditorTheme.current();
		StyleManager styles = new StyleManager();
		styles.setDefaultStyle(Style.EMPTY.withColor(theme.text & 0xFFFFFF));
		color(styles, KEY, theme.syntax.key());
		color(styles, VARIABLE, theme.syntax.variable());
		color(styles, STRING, theme.syntax.string());
		color(styles, NUMBER, theme.syntax.number());
		color(styles, KEYWORD, theme.syntax.keyword());
		color(styles, PUNCTUATION, theme.syntax.punctuation());
		setStyleManager(styles);
		boolean vanilla = theme == EditorTheme.MINECRAFT || theme == EditorTheme.DEEPSLATE;
		textAreaStyle(s -> s.cursorColor(theme.text).textShadow(vanilla));
		onRawLinesUpdated();
	}

	private static void color(StyleManager styles, TokenType type, int color) {
		styles.getStyleMap().put(type.name, Style.EMPTY.withColor(color));
	}

	@Override
	public boolean ownsKey(UIEvent event) {
		return popupOpen() && List.of(GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN).contains(event.keyCode) || super.ownsKey(event);
	}

	@Override
	protected void onKeyDown(UIEvent event) {
		if (popupOpen() && popupKey(event.keyCode)) {
			event.stopPropagation();
			return;
		}
		if (event.keyCode == GLFW.GLFW_KEY_SLASH && event.isCtrlDown()) return; // CodeEditor's ctrl+/ writes comments
		if (event.keyCode == GLFW.GLFW_KEY_SPACE && (event.modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && isEditable()) {
			event.stopPropagation();
			tokenStart = cursor().start();
			refill();
			return;
		}
		if (event.keyCode == GLFW.GLFW_KEY_TAB && isEditable()) {
			event.stopPropagation();
			insertText("\t");
			return;
		}
		super.onKeyDown(event);
		if (popupOpen()) refill();
	}

	private boolean popupKey(int key) {
		switch (key) {
			case GLFW.GLFW_KEY_UP -> pick(picked - 1);
			case GLFW.GLFW_KEY_DOWN -> pick(picked + 1);
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_TAB -> accept();
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	protected void onCharTyped(UIEvent event) {
		super.onCharTyped(event);
		if (popupOpen()) {
			refill();
			return;
		}
		char typed = (char) event.codePoint;
		if (!isEditable() || !Character.isLetter(typed) && typed != '"' && typed != '$') return;
		Cursor cursor = cursor();
		String text = text();
		int before = cursor.start() - 1;
		while (before >= 0 && Character.isWhitespace(text.charAt(before))) before--;
		if (before >= 0 && "{[,:".indexOf(text.charAt(before)) < 0) return;
		tokenStart = cursor.start();
		refill();
	}

	@Override
	protected void onMouseDown(UIEvent event) {
		super.onMouseDown(event);
		hidePopup();
	}

	@Override
	protected void onBlur(UIEvent event) {
		super.onBlur(event);
		if (!popup.isSelfOrChildHover()) hidePopup();
	}

	@Override
	protected void onRawLinesUpdated() {
		super.onRawLinesUpdated();
		stale = true;
	}

	@Override
	public void screenTick() {
		super.screenTick();
		if (offscreen) {
			offscreen = false;
			hidePopup();
		}
		boolean caretMoved = getCursorLine() != line || getCursorCol() != col;
		if (!stale && !caretMoved) return;
		stale = false;
		line = getCursorLine();
		col = getCursorCol();
		if (caretMoved && popupOpen()) refill();
		if (moved != null) moved.run();
	}

	boolean popupOpen() {
		return popup.getParent() != null;
	}

	List<Completion> shown() {
		return shown;
	}

	void hidePopup() {
		if (!popupOpen()) return;
		removeChild(popup);
		shown = List.of();
		stale = true;
	}

	private void refill() {
		line = getCursorLine();
		col = getCursorCol();
		Cursor cursor = cursor();
		shown = file == null || cursor.start() != tokenStart ? List.of() : new Schema(file, ClientIds::ids).complete(cursor);
		if (shown.isEmpty()) {
			hidePopup();
			return;
		}
		popup.clearAllScrollViewChildren();
		rows.clear();
		int dim = EditorTheme.current().syntax.punctuation();
		for (Completion completion : shown.subList(0, Math.min(shown.size(), MOST))) {
			MutableComponent text = Component.literal(completion.name());
			String label = completion.label().getString();
			if (!label.equalsIgnoreCase(completion.name().replace('_', ' '))) text.append(Component.literal(" " + label).withStyle(s -> s.withColor(dim)));
			Label name = new Label();
			name.setText(text);
			name.textStyle(s -> s.adaptiveWidth(false).textWrap(TextWrap.HOVER_ROLL)).setOverflowVisible(false);
			Label type = new Label();
			type.setText(Component.literal(completion.type()).withStyle(s -> s.withColor(dim)));
			type.textStyle(s -> s.adaptiveWidth(true));
			UIElement row = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).widthPercent(100).height(ROW).paddingHorizontal(2).gapAll(6))
				.addChildren(name.layout(l -> l.flex(1)), type);
			int index = rows.size();
			row.addEventListener(UIEvents.MOUSE_DOWN, e -> {
				if (e.button != 0) return;
				picked = index;
				accept();
				focus();
			});
			rows.add(row);
			popup.addScrollViewChild(row);
		}
		place();
		if (!popupOpen()) addChild(popup);
		pick(0);
	}

	private boolean place() {
		float height = Math.min(rows.size(), ROWS) * ROW + 10;
		float caretX = getFont().getSplitter().stringWidth(styledLineComponent(getCursorLine(), 0, getCursorCol())) * scale();
		float x = contentView.getContentX() - getPositionX() + caretX - getScrollX();
		float y = contentView.getContentY() - getPositionY() + getCursorLine() * lineHeight() - getScrollY();
		float top = y + lineHeight() + height > getSizeHeight() && y > height ? y - height - 1 : y + lineHeight() + 1;
		float left = Math.max(0, Math.min(x, getSizeWidth() - WIDTH));
		popup.layout(l -> l.left(left).top(top).height(height));
		return y >= 0 && y < getSizeHeight();
	}

	private void pick(int index) {
		picked = Math.floorMod(index, rows.size());
		for (int i = 0; i < rows.size(); i++) {
			IGuiTexture back = i == picked ? Themes.picked() : IGuiTexture.EMPTY;
			rows.get(i).style(s -> s.backgroundTexture(back));
		}
		popup.scrollToChildDelayed(rows.get(picked));
		stale = true;
	}

	private void accept() {
		Completion completion = shown.get(picked);
		Cursor cursor = cursor();
		hidePopup();
		int caret = offset();
		setCursor(getCursorLine(), getCursorCol() - caret + cursor.start());
		var start = cursorPos();
		setCursor(getCursorLine(), getCursorCol() + cursor.end() - cursor.start());
		setSelection(start, cursorPos());
		insertText(completion.insert());
		if (completion.insert().endsWith("}")) setCursor(getCursorLine(), getCursorCol() - 1);
		collapseSelectionToCursor();
	}

	@Nullable
	Component info() {
		if (file == null) return null;
		Completion completion = popupOpen() ? shown.get(picked) : describe(file);
		return completion == null ? null : line(completion);
	}

	static Component line(Completion completion) {
		Component head;
		if (completion.required()) head = Component.translatable("ucm.editor.info.required", completion.label(), completion.type());
		else if (completion.fallback() != null) head = Component.translatable("ucm.editor.info.default", completion.label(), completion.type(), completion.fallback());
		else head = Component.translatable("ucm.editor.info", completion.label(), completion.type());
		return completion.desc() == null ? head : Component.translatable("ucm.editor.info.desc", head, completion.desc());
	}

	@Nullable
	private Completion describe(ResourceLocation file) {
		Schema schema = new Schema(file, ClientIds::ids);
		Completion here = schema.describe(cursor());
		int offset = offset();
		return here != null || offset == 0 ? here : schema.describe(Cursor.at(text(), offset - 1));
	}

	void mark(Set<Integer> errors, int syntaxLine) {
		marked = errors;
		broken = syntaxLine;
	}

	Set<Integer> marked() {
		return marked;
	}

	void reveal(int target) {
		focus();
		String text = lines.get(Math.min(target, lines.size() - 1));
		setCursor(target, text.length() - text.stripLeading().length());
		collapseSelectionToCursor();
	}

	@Override
	public void drawContentView(GUIContext context) {
		super.drawContentView(context);
		if (popupOpen() && (getScrollX() != scrollX || getScrollY() != scrollY)) {
			scrollX = getScrollX();
			scrollY = getScrollY();
			offscreen = !place();
		}
		int color = getTextAreaStyle().errorColor();
		for (int error : marked) bar(context, error, color);
		if (broken >= 0) bar(context, broken, color & 0xFFFFFF | 0x80000000);
	}

	private void bar(GUIContext context, int at, int color) {
		float x = contentView.getContentX(), y = contentView.getContentY();
		float lineY = y + at * lineHeight() - getScrollY();
		if (lineY < y - lineHeight() || lineY > y + contentView.getContentHeight()) return;
		DrawerHelper.drawSolidRect(context.graphics, x - 3, lineY, 2, getTextAreaStyle().fontSize(), color);
	}

	private Cursor cursor() {
		String text = text();
		int offset = offset();
		if (scanned == null || scannedOffset != offset || !scannedText.equals(text)) {
			scanned = Cursor.at(text, offset);
			scannedText = text;
			scannedOffset = offset;
		}
		return scanned;
	}

	private String text() {
		return String.join("\n", lines);
	}

	private int offset() {
		int offset = getCursorCol();
		for (int i = 0; i < getCursorLine(); i++) offset += lines.get(i).length() + 1;
		return offset;
	}

	@Override
	protected void insertNewLine() {
		int line = getCursorLine();
		int col = getCursorCol();
		if (hasSelection()) {
			boolean forward = getSelStartLine() < getSelEndLine() || getSelStartLine() == getSelEndLine() && getSelStartCol() < getSelEndCol();
			line = forward ? getSelStartLine() : getSelEndLine();
			col = forward ? getSelStartCol() : getSelEndCol();
		}
		String before = lines.get(line).substring(0, col);
		int end = 0;
		while (end < before.length() && (before.charAt(end) == '\t' || before.charAt(end) == ' ')) end++;
		insertText("\n" + before.substring(0, end) + (JSON.shouldIncreaseIndentation(before.stripTrailing()) ? "\t" : ""));
	}
}
