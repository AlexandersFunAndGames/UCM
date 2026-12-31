package com.alexander.ucm.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// changes top level keys of a json file that people also edit by hand, the rest keeps its formatting
final class JsonText {
	// from is right after the { or comma before the key
	private record Member(String key, int from, int value, int end) {
	}

	// the text has to be a valid json object, a null value takes the key out
	static String edit(String text, Map<String, JsonElement> changes) {
		int open = text.indexOf('{') + 1;
		String newline = text.contains("\r\n") ? "\r\n" : "\n";
		List<Member> members = members(text, open);
		String gap = members.isEmpty() ? newline + "\t" : space(text, open);
		Map<String, JsonElement> added = new LinkedHashMap<>(changes);
		List<String> kept = new ArrayList<>();
		for (Member member : members) {
			added.remove(member.key());
			if (!changes.containsKey(member.key())) kept.add(text.substring(member.from(), member.end()));
			else if (changes.get(member.key()) != null) {
				kept.add(text.substring(member.from(), member.value()) + print(changes.get(member.key()), gap, newline));
			}
		}
		added.forEach((key, value) -> {
			String name = EditorFiles.pretty(new JsonPrimitive(key));
			if (value != null) kept.add((gap.isEmpty() && !kept.isEmpty() ? " " : gap) + name + ": " + print(value, gap, newline));
		});
		String rest = members.isEmpty() ? newline + text.substring(text.lastIndexOf('}')) : text.substring(members.getLast().end());
		return text.substring(0, open) + String.join(",", kept) + rest;
	}

	private static String print(JsonElement value, String gap, String newline) {
		if (!gap.contains("\n")) return value.toString();
		// strings have their tabs and line breaks escaped, what's left is the indent
		return EditorFiles.pretty(value).replace("\n", newline + "\t").replace("\t", gap.substring(gap.lastIndexOf('\n') + 1));
	}

	private static String space(String text, int from) {
		int end = from;
		while (Character.isWhitespace(text.charAt(end))) end++;
		return text.substring(from, end);
	}

	private static List<Member> members(String text, int open) {
		List<Member> members = new ArrayList<>();
		String key = null;
		int from = open, value = 0, depth = 0;
		for (int i = open; ; i++) {
			char c = text.charAt(i);
			if (c == '"') {
				int start = i++;
				while (text.charAt(i) != '"') i += text.charAt(i) == '\\' ? 2 : 1;
				if (key == null) key = JsonParser.parseString(text.substring(start, i + 1)).getAsString();
			} else if (c == ':' && depth == 0) value = i + 1 + space(text, i + 1).length();
			else if (c == ',' && depth == 0) {
				members.add(new Member(key, from, value, i));
				from = i + 1;
				key = null;
			} else if (c == '{' || c == '[') depth++;
			else if ((c == '}' || c == ']') && depth-- == 0) {
				int end = i;
				while (Character.isWhitespace(text.charAt(end - 1))) end--;
				if (key != null) members.add(new Member(key, from, value, end));
				return members;
			}
		}
	}

	private JsonText() {
	}
}
