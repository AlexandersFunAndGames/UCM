package com.alexander.ucm.anim.molang;

import com.alexander.ucm.anim.molang.MolangNode.Assign;
import com.alexander.ucm.anim.molang.MolangNode.Binary;
import com.alexander.ucm.anim.molang.MolangNode.Call;
import com.alexander.ucm.anim.molang.MolangNode.Coalesce;
import com.alexander.ucm.anim.molang.MolangNode.Negate;
import com.alexander.ucm.anim.molang.MolangNode.Not;
import com.alexander.ucm.anim.molang.MolangNode.Num;
import com.alexander.ucm.anim.molang.MolangNode.Operator;
import com.alexander.ucm.anim.molang.MolangNode.Query;
import com.alexander.ucm.anim.molang.MolangNode.Ternary;
import com.alexander.ucm.anim.molang.MolangNode.Variable;
import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class MolangParser {
	private final String source;
	private final String text;
	private final Where where;
	private final Map<String, Integer> slots = new HashMap<>();
	private final Set<String> queries = new LinkedHashSet<>();
	private final List<Molang.Custom> custom = new ArrayList<>();
	private final Set<String> reads = new LinkedHashSet<>(), assigned = new HashSet<>();
	private int globals;
	private int pos;

	MolangParser(String source, Where where) {
		this.source = source;
		this.text = source.toLowerCase(Locale.ROOT);
		this.where = where;
	}

	Molang program() {
		List<MolangNode> statements = new ArrayList<>();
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
		reads.removeAll(assigned);
		return new Molang(statements.toArray(new MolangNode[0]), flags, slots.size(), globals, queries, reads, custom, source, where);
	}

	private MolangNode statement() {
		int start = pos;
		String name = identifier();
		skip();
		if (name != null && peek() == '=' && peek(1) != '=') {
			pos++;
			Variable variable = variable(name, start);
			assigned.add(variable.name());
			return new Assign(variable, expr());
		}
		pos = start;
		return expr();
	}

	private MolangNode expr() {
		MolangNode left = ternary();
		return eat("??") ? new Coalesce(left, expr()) : left;
	}

	private MolangNode ternary() {
		MolangNode condition = or();
		skip();
		if (peek() != '?' || peek(1) == '?') return condition;
		pos++;
		MolangNode yes = ternary();
		return new Ternary(condition, yes, eat(':') ? ternary() : null);
	}

	private MolangNode or() {
		MolangNode left = and();
		while (eat("||")) left = new Binary(Operator.OR, left, and());
		return left;
	}

	private MolangNode and() {
		MolangNode left = equality();
		while (eat("&&")) left = new Binary(Operator.AND, left, equality());
		return left;
	}

	private MolangNode equality() {
		MolangNode left = comparison();
		while (true) {
			if (eat("==")) left = new Binary(Operator.EQUAL, left, comparison());
			else if (eat("!=")) left = new Binary(Operator.NOT_EQUAL, left, comparison());
			else return left;
		}
	}

	private MolangNode comparison() {
		MolangNode left = additive();
		while (true) {
			if (eat("<=")) left = new Binary(Operator.AT_MOST, left, additive());
			else if (eat(">=")) left = new Binary(Operator.AT_LEAST, left, additive());
			else if (eat('<')) left = new Binary(Operator.LESS, left, additive());
			else if (eat('>')) left = new Binary(Operator.MORE, left, additive());
			else return left;
		}
	}

	private MolangNode additive() {
		MolangNode left = multiplicative();
		while (true) {
			if (eat('+')) left = new Binary(Operator.ADD, left, multiplicative());
			else if (eat('-')) left = new Binary(Operator.SUBTRACT, left, multiplicative());
			else return left;
		}
	}

	private MolangNode multiplicative() {
		MolangNode left = unary();
		while (true) {
			if (eat('*')) left = new Binary(Operator.MULTIPLY, left, unary());
			else if (eat('/')) left = new Binary(Operator.DIVIDE, left, unary());
			else return left;
		}
	}

	private MolangNode unary() {
		if (eat('-')) return new Negate(unary());
		if (peek() == '!' && peek(1) != '=') {
			pos++;
			return new Not(unary());
		}
		return primary();
	}

	private MolangNode primary() {
		skip();
		if (end()) throw error("expression ended early", pos);
		int start = pos;
		char ch = peek();
		if (ch == '(') {
			pos++;
			MolangNode inner = expr();
			if (!eat(')')) throw error("missing )", pos);
			return inner;
		}
		if (Character.isDigit(ch) || ch == '.') {
			while (!end() && (Character.isDigit(peek()) || peek() == '.')) pos++;
			try {
				return new Num(Float.parseFloat(text.substring(start, pos)), null);
			} catch (NumberFormatException e) {
				throw error("bad number '" + text.substring(start, pos) + "'", start);
			}
		}
		String name = identifier();
		if (name == null) throw error("unexpected '" + ch + "'", pos);
		if (name.equals("true")) return new Num(1, name);
		if (name.equals("false")) return new Num(0, name);
		int dot = name.indexOf('.');
		String prefix = dot < 0 ? name : name.substring(0, dot), rest = dot < 0 ? "" : name.substring(dot + 1);
		return switch (prefix) {
			case "math" -> function(name, rest, start);
			case "q", "query" -> query(name, rest, start);
			case "t", "temp", "v", "variable" -> {
				Variable variable = variable(name, start);
				if (!variable.temp()) reads.add(variable.name());
				yield variable;
			}
			default -> throw error("unknown name '" + name + "'", start);
		};
	}

	private MolangNode query(String name, String query, int start) {
		Expr builtIn = Queries.get(query);
		queries.add(query);
		if (builtIn != null) return new Query(query, builtIn);
		ResourceLocation id = Molang.queryId(query, where.file().getNamespace());
		if (id == null) throw error("unknown query '" + name + "'", start);
		custom.add(new Molang.Custom(id, name, start));
		return new Query(query, c -> SentQuery.get(c.entity, id, c.partialTick));
	}

	private MolangNode function(String name, String function, int start) {
		int arity = Functions.arity(function);
		if (arity < 0) throw error("unknown function '" + name + "'", start);
		List<MolangNode> args = new ArrayList<>();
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
		return new Call(function, args, Functions.make(function, args.toArray(new MolangNode[0])));
	}

	private Variable variable(String name, int start) {
		int dot = name.indexOf('.');
		if (dot < 0 || dot == name.length() - 1) throw error("expected a name after " + name, start);
		String prefix = name.substring(0, dot);
		boolean temp = prefix.equals("t") || prefix.equals("temp");
		if (!temp && !prefix.equals("v") && !prefix.equals("variable")) throw error("can't assign to '" + name + "', use t. or v.", start);
		String key = name.substring(dot + 1);
		if (temp) return new Variable(true, key, slots.computeIfAbsent(key, k -> slots.size()));
		int slot = MolangContext.globalSlot(key);
		globals = Math.max(globals, slot + 1);
		return new Variable(false, key, slot);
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
