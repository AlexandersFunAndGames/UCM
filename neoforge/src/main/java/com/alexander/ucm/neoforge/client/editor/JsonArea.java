package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Completion;
import com.alexander.ucm.editor.model.Cursor;
import com.alexander.ucm.editor.model.Schema;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.CodeEditor;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.LanguageDefinition;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.StyleManager;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.TokenType;
import com.lowdragmc.lowdraglib2.gui.ui.elements.codeeditor.language.TokenTypes;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

public class JsonArea extends CodeEditor {
	// possessive, a huge string would overflow the regex stack
	private static final String QUOTED = "\"(?:[^\"\\\\]++|\\\\.)*+";
	private static final TokenType KEY = new TokenType("Key").setPattern(QUOTED + "\"(?=\\s*:)");
	private static final TokenType VARIABLE = new TokenType("Variable").setPattern("\"\\$(?!\\$)(?:[^\"\\\\]++|\\\\.)*+\"?");
	private static final TokenType STRING = new TokenType("String").setPattern(QUOTED + "\"?");
	private static final TokenType NUMBER = new TokenType("Number").setPattern("-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");
	private static final TokenType KEYWORD = new TokenType("Keyword").setPattern("\\b(?:true|false|null)\\b");
	private static final TokenType PUNCTUATION = new TokenType("Punctuation").setPattern("[{}\\[\\]:,]");
	// CodeEditor only draws matched text
	private static final LanguageDefinition JSON = new LanguageDefinition("JSON",
		List.of(KEY, VARIABLE, STRING, NUMBER, KEYWORD, PUNCTUATION, TokenTypes.WHITESPACE, TokenTypes.OTHER), Set.of("{", "["));

	@Nullable
	Schema schema;
	@Nullable
	Runnable moved;
	private final Suggestions popup = new Suggestions(completion -> Component.literal(completion.type()), completion -> {
		accept(completion);
		focus();
	});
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
		popup.style(s -> s.zIndex(2));
	}

	private void recolor() {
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
		// makes CodeEditor restyle its lines
		onRawLinesUpdated();
	}

	private static void color(StyleManager styles, TokenType type, int color) {
		styles.getStyleMap().put(type.name, Style.EMPTY.withColor(color));
	}

	@Override
	public boolean ownsKey(UIEvent event) {
		return popupOpen() && popup.takes(event.keyCode) || super.ownsKey(event);
	}

	@Override
	protected void onKeyDown(UIEvent event) {
		if (popupOpen() && popup.key(event.keyCode)) {
			stale = true;
			event.stopPropagation();
			return;
		}
		if (event.keyCode == GLFW.GLFW_KEY_SLASH && event.isCtrlDown()) return; // CodeEditor inserts comments on ctrl+/, json has none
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
		return popup.shown();
	}

	void hidePopup() {
		if (!popupOpen()) return;
		popup.hide();
		stale = true;
	}

	private void refill() {
		line = getCursorLine();
		col = getCursorCol();
		Cursor cursor = cursor();
		List<Completion> found = schema == null || cursor.start() != tokenStart ? List.of() : schema.complete(cursor);
		if (found.isEmpty()) {
			hidePopup();
			return;
		}
		popup.fill(found);
		place();
		if (!popupOpen()) addChild(popup);
		stale = true;
	}

	private boolean place() {
		float height = popup.fullHeight();
		float caretX = getFont().getSplitter().stringWidth(styledLineComponent(getCursorLine(), 0, getCursorCol())) * scale();
		float x = contentView.getContentX() - getPositionX() + caretX - getScrollX();
		float y = contentView.getContentY() - getPositionY() + getCursorLine() * lineHeight() - getScrollY();
		float top = y + lineHeight() + height > getSizeHeight() && y > height ? y - height - 1 : y + lineHeight() + 1;
		float left = Math.max(0, Math.min(x, getSizeWidth() - Suggestions.WIDTH));
		popup.layout(l -> l.left(left).top(top).height(height));
		return y >= 0 && y < getSizeHeight();
	}

	private void accept(Completion completion) {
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
		if (schema == null) return null;
		Completion completion = popupOpen() ? popup.picked() : describe();
		return completion == null ? null : line(completion);
	}

	static Component line(Completion completion) {
		Component head;
		if (completion.required()) head = Component.translatable("ucm.editor.info.required", completion.label(), completion.type());
		else if (completion.fallback() != null) {
			head = Component.translatable("ucm.editor.info.default", completion.label(), completion.type(), completion.fallback());
		}
		else head = Component.translatable("ucm.editor.info", completion.label(), completion.type());
		return completion.desc() == null ? head : Component.translatable("ucm.editor.info.desc", head, completion.desc());
	}

	@Nullable
	private Completion describe() {
		Completion found = schema.describe(cursor());
		int offset = offset();
		return found != null || offset == 0 ? found : schema.describe(Cursor.at(text(), offset - 1));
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
		// move the popup while drawing, removing it waits for screenTick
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

	// CodeEditor auto indent drops tabs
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
