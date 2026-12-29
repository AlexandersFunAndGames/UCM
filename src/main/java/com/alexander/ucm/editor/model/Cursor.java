package com.alexander.ucm.editor.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// when inKey, stack has one more entry than path
public record Cursor(List<Object> path, List<Tree> stack, boolean inKey, String prefix, String word, int start, int end, boolean colon) {
	private static final Pattern TOKEN = Pattern.compile("\"[^\"\\\\\n]*+(?:\\\\.[^\"\\\\\n]*+)*+\"?|[{}\\[\\]:,]|[^\\s{}\\[\\]:,\"]+");
	private static final Pattern STEP = Pattern.compile("[^.\\[\\]]+");

	public static Cursor at(String text, int caret) {
		return new Scan(text, caret).run();
	}

	public static int line(String text, String path) {
		return lines(text, List.of(path)).getFirst();
	}

	public static List<Integer> lines(String text, List<String> paths) {
		Tree root = tree(text);
		List<Integer> lines = new ArrayList<>();
		for (String path : paths) {
			Tree tree = root;
			int offset = 0;
			Matcher steps = STEP.matcher(path);
			while (tree != null && steps.find()) {
				String step = steps.group();
				Object key = tree.array && step.matches("\\d+") ? (Object) Integer.parseInt(step) : step;
				if (!tree.offsets.containsKey(key)) break;
				offset = tree.offsets.get(key);
				tree = tree.children.get(key) instanceof Tree child ? child : null;
			}
			lines.add((int) text.substring(0, offset).chars().filter(c -> c == '\n').count() + 1);
		}
		return lines;
	}

	@Nullable
	public static Tree tree(String text) {
		Scan scan = new Scan(text, text.length());
		scan.run();
		return scan.root;
	}

	static Cursor of(String text, String path) {
		List<Object> steps = new ArrayList<>();
		List<Tree> stack = new ArrayList<>();
		Tree tree = tree(text);
		Matcher matcher = STEP.matcher(path);
		while (tree != null && matcher.find()) {
			String step = matcher.group();
			Object key = step.matches("\\d+") ? (Object) Integer.parseInt(step) : step;
			// a list with one item can be written without []
			if (key instanceof Integer && !tree.array) continue;
			steps.add(key);
			stack.add(tree);
			tree = tree.get(key) instanceof Tree child ? child : null;
		}
		return new Cursor(steps, stack, false, "", "", 0, 0, false);
	}

	@Nullable
	public String key() {
		for (int i = path.size() - 1; i >= 0; i--) {
			if (path.get(i) instanceof String key) return key;
		}
		return null;
	}

	public static final class Tree {
		private final boolean array;
		private final Map<Object, Object> children = new LinkedHashMap<>();
		private final Map<Object, Integer> offsets = new LinkedHashMap<>();

		private Tree(boolean array) {
			this.array = array;
		}

		static Tree of(JsonObject object) {
			Tree tree = new Tree(false);
			object.entrySet().forEach(entry -> tree.put(entry.getKey(), entry.getValue() instanceof JsonPrimitive p ? p.getAsString() : null, 0));
			return tree;
		}

		public boolean has(Object key) {
			return children.containsKey(key);
		}

		public Set<Object> keys() {
			return children.keySet();
		}

		@Nullable
		public Object get(Object key) {
			return children.get(key);
		}

		@Nullable
		public String string(Object key) {
			return children.get(key) instanceof String s ? s : null;
		}

		private void put(Object key, @Nullable Object value, int offset) {
			children.put(key, value);
			offsets.putIfAbsent(key, offset);
		}
	}

	private static final class Scan {
		private final String text;
		private final int caret;
		private final Deque<Frame> frames = new ArrayDeque<>();
		@Nullable
		private Tree root;
		@Nullable
		private Cursor found;
		private boolean afterColon;
		private boolean rootClosed;

		private Scan(String text, int caret) {
			this.text = text;
			this.caret = caret;
		}

		private Cursor run() {
			List<Token> tokens = TOKEN.matcher(text).results().map(m -> new Token(m.group(), m.start(), m.end())).toList();
			for (int i = 0; i < tokens.size(); i++) {
				Token token = tokens.get(i);
				boolean colonNext = i + 1 < tokens.size() && tokens.get(i + 1).text.equals(":");
				boolean touched = found == null && token.touches(caret);
				if (touched) found = capture(token, colonNext, closed(token));
				else if (found == null && token.start >= caret) found = capture(null, token.text.equals(":"), false);
				read(token, colonNext, touched);
			}
			return found != null ? found : capture(null, false, false);
		}

		// a quote typed before another string would pair with its quote
		private boolean closed(Token token) {
			return token.closed() && (token.end == text.length() || " \t\r\n:,}]".indexOf(text.charAt(token.end)) >= 0);
		}

		private void read(Token token, boolean colonNext, boolean touched) {
			switch (token.text) {
				case "{", "[" -> open(token);
				case "}", "]" -> close(token.text.equals("]"));
				case "," -> {
					if (!frames.isEmpty()) frames.peek().key = null;
				}
				case ":" -> {
				}
				default -> {
					Frame frame = frames.peek();
					if (frame == null) break;
					if (frame.tree.array) {
						frame.tree.put(frame.tree.children.size(), token.content(), token.start);
					} else if (colonNext) {
						frame.key = token.content();
						if (!touched) frame.tree.put(frame.key, null, token.start);
					} else if (frame.key != null && afterColon) {
						frame.tree.put(frame.key, token.content(), token.start);
						frame.key = null;
					}
				}
			}
			afterColon = token.text.equals(":");
		}

		private void open(Token token) {
			Tree tree = new Tree(token.text.equals("["));
			Frame parent = frames.peek();
			// a { where a key should be means the last item is missing its }
			if (parent != null && !parent.tree.array && parent.key == null && frames.size() > 1) {
				frames.pop();
				parent = frames.peek();
			}
			Object step = null;
			if (parent == null) {
				root = tree;
			} else {
				// a stray { in the root still needs a step, path and stack line up
				step = parent.tree.array ? (Object) parent.tree.children.size() : parent.key == null ? "" : parent.key;
				parent.tree.put(step, tree, token.start);
				parent.key = null;
			}
			frames.push(new Frame(tree, step));
		}

		// the root frame stays open, a stray } shouldn't end the file
		private void close(boolean array) {
			if (!array && frames.size() == 1) rootClosed = true;
			if (frames.size() < 2 || frames.stream().limit(frames.size() - 1).noneMatch(f -> f.tree.array == array)) return;
			while (frames.size() > 1) {
				if (frames.pop().tree.array == array) return;
			}
		}

		private Cursor capture(@Nullable Token token, boolean colon, boolean closed) {
			List<Object> path = new ArrayList<>();
			List<Tree> stack = new ArrayList<>();
			if (rootClosed && text.indexOf('}', caret) < 0) return new Cursor(path, stack, false, "", "", caret, caret, colon);
			frames.descendingIterator().forEachRemaining(frame -> {
				stack.add(frame.tree);
				if (frame.step != null) path.add(frame.step);
			});
			Frame frame = frames.peek();
			boolean inKey = false;
			if (frame != null && frame.tree.array) path.add(frame.tree.children.size());
			else if (frame != null && frame.key != null && afterColon && !(token != null && colon)) path.add(frame.key);
			else inKey = frame != null;

			if (token == null) return new Cursor(path, stack, inKey, "", "", caret, caret, colon);
			int tokenStart = token.quoted() ? token.start + 1 : token.start;
			if (token.quoted() && !closed) return new Cursor(path, stack, inKey, text.substring(tokenStart, caret), token.content(), token.start, caret, colon);
			return new Cursor(path, stack, inKey, text.substring(tokenStart, caret), token.content(), token.start, token.end, colon);
		}
	}

	private static final class Frame {
		private final Tree tree;
		@Nullable
		private final Object step;
		@Nullable
		private String key;

		private Frame(Tree tree, @Nullable Object step) {
			this.tree = tree;
			this.step = step;
		}
	}

	private record Token(String text, int start, int end) {
		boolean quoted() {
			return text.startsWith("\"");
		}

		boolean closed() {
			return text.length() > 1 && text.endsWith("\"");
		}

		String content() {
			return quoted() ? text.substring(1, text.length() - (closed() ? 1 : 0)) : text;
		}

		boolean touches(int caret) {
			if ("{}[]:,".contains(text)) return false;
			return caret > start && (quoted() && closed() ? caret < end : caret <= end);
		}
	}
}
