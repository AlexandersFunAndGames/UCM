package com.alexander.ucm.anim.molang;

import com.alexander.ucm.script.Where;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class MolangParser {
	private record Variable(int slot, @Nullable String name) implements Expr {
		@Override
		public float eval(MolangContext c) {
			float value = get(c);
			return Float.isNaN(value) ? 0 : value;
		}

		boolean assigned(MolangContext c) {
			return !Float.isNaN(get(c));
		}

		private float get(MolangContext c) {
			Float given = name == null ? null : c.values.get(name);
			return given == null ? values(c)[slot] : given;
		}

		void set(MolangContext c, float value) {
			values(c)[slot] = value;
		}

		private float[] values(MolangContext c) {
			return name == null ? c.variables() : c.globals();
		}
	}

	private final String source;
	private final String text;
	private final Where where;
	private final Map<String, Integer> slots = new HashMap<>();
	private int globals;
	private int pos;

	MolangParser(String source, Where where) {
		this.source = source;
		this.text = source.toLowerCase(Locale.ROOT);
		this.where = where;
	}

	Molang program() {
		List<Expr> statements = new ArrayList<>();
		List<Boolean> returns = new ArrayList<>();
		boolean complex = false;
		skip();
		if (end()) throw error("empty expression", 0);
		while (true) {
			boolean returned = word("return");
			statements.add(returned ? expr() : statement());
			returns.add(returned);
			skip();
			if (end()) break;
			if (!eat(';')) throw error("expected ; or the end", pos);
			complex = true;
			skip();
			if (end()) break;
		}
		boolean[] flags = new boolean[statements.size()];
		for (int i = 0; i < flags.length; i++) flags[i] = !complex || returns.get(i);
		return new Molang(statements.toArray(new Expr[0]), flags, slots.size(), globals);
	}

	private Expr statement() {
		int start = pos;
		String name = identifier();
		skip();
		if (name != null && peek() == '=' && peek(1) != '=') {
			pos++;
			Variable variable = variable(name, start);
			Expr value = expr();
			return c -> {
				float result = value.eval(c);
				if (!Float.isFinite(result)) result = 0;
				variable.set(c, result);
				return result;
			};
		}
		pos = start;
		return expr();
	}

	private Expr expr() {
		Expr left = ternary();
		if (!eat("??")) return left;
		Expr right = expr();
		if (!(left instanceof Variable v)) return left;
		return c -> v.assigned(c) ? v.eval(c) : right.eval(c);
	}

	private Expr ternary() {
		Expr condition = or();
		skip();
		if (peek() != '?' || peek(1) == '?') return condition;
		pos++;
		Expr yes = ternary();
		if (!eat(':')) return c -> condition.eval(c) != 0 ? yes.eval(c) : 0;
		Expr no = ternary();
		return c -> condition.eval(c) != 0 ? yes.eval(c) : no.eval(c);
	}

	private Expr or() {
		Expr left = and();
		while (eat("||")) {
			Expr a = left, b = and();
			left = c -> a.eval(c) != 0 || b.eval(c) != 0 ? 1 : 0;
		}
		return left;
	}

	private Expr and() {
		Expr left = equality();
		while (eat("&&")) {
			Expr a = left, b = equality();
			left = c -> a.eval(c) != 0 && b.eval(c) != 0 ? 1 : 0;
		}
		return left;
	}

	private Expr equality() {
		Expr left = comparison();
		while (true) {
			Expr a = left;
			if (eat("==")) {
				Expr b = comparison();
				left = c -> a.eval(c) == b.eval(c) ? 1 : 0;
			} else if (eat("!=")) {
				Expr b = comparison();
				left = c -> a.eval(c) != b.eval(c) ? 1 : 0;
			} else {
				return left;
			}
		}
	}

	private Expr comparison() {
		Expr left = additive();
		while (true) {
			Expr a = left;
			if (eat("<=")) {
				Expr b = additive();
				left = c -> a.eval(c) <= b.eval(c) ? 1 : 0;
			} else if (eat(">=")) {
				Expr b = additive();
				left = c -> a.eval(c) >= b.eval(c) ? 1 : 0;
			} else if (eat('<')) {
				Expr b = additive();
				left = c -> a.eval(c) < b.eval(c) ? 1 : 0;
			} else if (eat('>')) {
				Expr b = additive();
				left = c -> a.eval(c) > b.eval(c) ? 1 : 0;
			} else {
				return left;
			}
		}
	}

	private Expr additive() {
		Expr left = multiplicative();
		while (true) {
			Expr a = left;
			if (eat('+')) {
				Expr b = multiplicative();
				left = c -> a.eval(c) + b.eval(c);
			} else if (eat('-')) {
				Expr b = multiplicative();
				left = c -> a.eval(c) - b.eval(c);
			} else {
				return left;
			}
		}
	}

	private Expr multiplicative() {
		Expr left = unary();
		while (true) {
			Expr a = left;
			if (eat('*')) {
				Expr b = unary();
				left = c -> a.eval(c) * b.eval(c);
			} else if (eat('/')) {
				Expr b = unary();
				left = c -> {
					float divisor = b.eval(c);
					return divisor == 0 ? 0 : a.eval(c) / divisor;
				};
			} else {
				return left;
			}
		}
	}

	private Expr unary() {
		if (eat('-')) {
			Expr value = unary();
			return c -> -value.eval(c);
		}
		if (peek() == '!' && peek(1) != '=') {
			pos++;
			Expr value = unary();
			return c -> value.eval(c) == 0 ? 1 : 0;
		}
		return primary();
	}

	private Expr primary() {
		skip();
		if (end()) throw error("expression ended early", pos);
		int start = pos;
		char ch = peek();
		if (ch == '(') {
			pos++;
			Expr inner = expr();
			if (!eat(')')) throw error("missing )", pos);
			return inner;
		}
		if (Character.isDigit(ch) || ch == '.') {
			while (!end() && (Character.isDigit(peek()) || peek() == '.')) pos++;
			float value;
			try {
				value = Float.parseFloat(text.substring(start, pos));
			} catch (NumberFormatException e) {
				throw error("bad number '" + text.substring(start, pos) + "'", start);
			}
			return c -> value;
		}
		String name = identifier();
		if (name == null) throw error("unexpected '" + ch + "'", pos);
		if (name.equals("true")) return c -> 1;
		if (name.equals("false")) return c -> 0;
		int dot = name.indexOf('.');
		String prefix = dot < 0 ? name : name.substring(0, dot), rest = dot < 0 ? "" : name.substring(dot + 1);
		return switch (prefix) {
			case "math" -> function(name, rest, start);
			case "q", "query" -> {
				Expr query = Queries.get(rest);
				if (query == null) throw error("unknown query '" + name + "'", start);
				yield query;
			}
			case "t", "temp", "v", "variable" -> variable(name, start);
			default -> throw error("unknown name '" + name + "'", start);
		};
	}

	private Expr function(String name, String function, int start) {
		int arity = Functions.arity(function);
		if (arity < 0) throw error("unknown function '" + name + "'", start);
		List<Expr> args = new ArrayList<>();
		skip();
		if (eat('(')) {
			skip();
			if (!eat(')')) {
				do {
					args.add(expr());
				} while (eat(','));
				if (!eat(')')) throw error("missing ) after the arguments of " + name, pos);
			}
		}
		if (args.size() != arity) throw error(name + " takes " + arity + (arity == 1 ? " argument" : " arguments") + ", got " + args.size(), start);
		return Functions.make(function, args.toArray(new Expr[0]));
	}

	private Variable variable(String name, int start) {
		int dot = name.indexOf('.');
		if (dot < 0 || dot == name.length() - 1) throw error("expected a name after " + name, start);
		String prefix = name.substring(0, dot);
		boolean temp = prefix.equals("t") || prefix.equals("temp");
		if (!temp && !prefix.equals("v") && !prefix.equals("variable")) throw error("can't assign to '" + name + "', use t. or v.", start);
		String key = name.substring(dot + 1);
		if (temp) return new Variable(slots.computeIfAbsent(key, k -> slots.size()), null);
		int slot = MolangContext.globalSlot(key);
		globals = Math.max(globals, slot + 1);
		return new Variable(slot, key);
	}

	private String identifier() {
		skip();
		int start = pos;
		if (end() || !(Character.isLetter(peek()) || peek() == '_')) return null;
		while (!end() && (Character.isLetterOrDigit(peek()) || peek() == '_' || peek() == '.')) pos++;
		return text.substring(start, pos);
	}

	private boolean word(String word) {
		skip();
		int after = pos + word.length();
		if (!text.startsWith(word, pos) || after < text.length()
			&& (Character.isLetterOrDigit(text.charAt(after)) || text.charAt(after) == '_' || text.charAt(after) == '.')) return false;
		pos = after;
		return true;
	}

	private boolean eat(char ch) {
		skip();
		if (peek() != ch) return false;
		pos++;
		return true;
	}

	private boolean eat(String token) {
		skip();
		if (!text.startsWith(token, pos)) return false;
		pos += token.length();
		return true;
	}

	private void skip() {
		while (!end() && Character.isWhitespace(peek())) pos++;
	}

	private boolean end() {
		return pos >= text.length();
	}

	private char peek() {
		return peek(0);
	}

	private char peek(int ahead) {
		return pos + ahead < text.length() ? text.charAt(pos + ahead) : '\0';
	}

	private MolangException error(String message, int at) {
		return new MolangException(where, source, message + " at character " + (at + 1));
	}
}
