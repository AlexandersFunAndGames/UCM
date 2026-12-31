package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.neoforge.EditorClient;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

public record GuideStep(String chapter, String name, Need needs, BiPredicate<Showing, Showing> done, List<String> outline, @Nullable Link link) {
	private static final List<String> NEW_PACK = List.of("pack_create", "pack_name"), NEW_THING = List.of("new_create", "new_name");
	private static final List<String> IF_START = List.of("block_search", "start_end"), IF_ACTIONS = List.of("block_search", "actions_end");
	private static final List<String> CHANCE = List.of("@if.condition", "@if.condition.a", "@if.condition.b"), THEN = List.of("@if.then_end");
	private static final List<String> STORE = List.of("@store.key", "block_search", "actions_end");
	private static final List<String> COUNT = List.of("@store.value", "@store.value.a", "@store.value.a.key", "@store.value.b");
	private static final List<String> THIRD = List.of("@third.condition", "@third.condition.a", "@third.condition.a.key", "@third.condition.b",
		"block_search", "actions_end");
	private static final List<String> THIRD_THEN = List.of("@third.then_end");
	private static final List<String> CALL = List.of("prompt", "@call.function", "@call.args.who", "@call.args", "block_search", "actions_end");
	private static final List<String> OPEN_EVENT = List.of("recent_events", "close");
	private static final List<String> INPUT = List.of("params_row", "params_add");
	private static final List<String> PLAY_BLOCK = List.of("block_play_animation", "block_search", "start_end");

	public static final List<GuideStep> ALL = List.of(
		new GuideStep("pack", "new", Need.EDITOR, (start, now) -> !EditorClient.isListed(start.packs()) && EditorClient.isListed(now.packs()),
			List.of("pack_create", "pack_name", "manage"), Link.DATA_PACK),
		end("pack", null),
		new GuideStep("behavior", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_behavior") || now.goal() && opened(start, now),
			List.of("kind_goals", "new_file")),
		new GuideStep("behavior", "name", Need.NEW_BEHAVIOR, (start, now) -> now.goal() && opened(start, now), NEW_THING),
		new GuideStep("behavior", "change", Need.BLOCKS, (start, now) -> now.goal() && !now.text().get().equals(start.text().get()),
			List.of("start[0].value")),
		new GuideStep("behavior", "save", Need.GOAL, (start, now) -> now.goal() && now.saved(), List.of("save")),
		new GuideStep("behavior", "watch", Need.WORLD, (start, now) -> false, List.of("close")),
		new GuideStep("behavior", "block", Need.BLOCKS, (start, now) -> now.goal() && now.count("add_effect") > 0 && now.filled(),
			List.of("block_add_effect", "block_search", "start_end"), Link.EFFECTS),
		new GuideStep("behavior", "save2", Need.GOAL, (start, now) -> now.goal() && now.saved(), List.of("save")),
		end("behavior", Link.SOUNDS),
		new GuideStep("smarter", "open", Need.MADE_GOAL, (start, now) -> now.goal(), List.of("recent_goals")),
		new GuideStep("smarter", "radius", Need.NEARBY, (start, now) -> now.goal() && now.radius() < 16, List.of(Showing.RADIUS)),
		new GuideStep("smarter", "if", Need.BLOCKS, (start, now) -> now.goal() && now.count("if") > start.count("if"), IF_START),
		new GuideStep("smarter", "chance", Need.START_IF, (start, now) -> now.goal() && now.chance(), CHANCE),
		new GuideStep("smarter", "then", Need.START_IF, (start, now) -> now.goal() && now.then("add_effect"), THEN),
		new GuideStep("smarter", "save", Need.FLOATS, (start, now) -> now.goal() && now.saved() && now.floats(), List.of("save")),
		new GuideStep("smarter", "watch", Need.CLOSE, (start, now) -> false, List.of("close")),
		end("smarter", null),
		new GuideStep("animation", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_animation") || isNew(now),
			List.of("kind_animations", "new_file")),
		new GuideStep("animation", "name", Need.NEW_ANIMATION, (start, now) -> isNew(now), NEW_THING),
		new GuideStep("animation", "key", Need.ANIMATION, (start, now) -> now.animation() && now.motion().keys() > 0, List.of("add_key")),
		new GuideStep("animation", "time", Need.ANIMATION, (start, now) -> now.animation() && now.motion().time() > 0 && !now.motion().held(), List.of("ruler")),
		new GuideStep("animation", "pose", Need.ANIMATION, (start, now) -> now.animation() && now.motion().times() > 1 && !now.motion().held(), List.of("axis_x")),
		new GuideStep("animation", "play", Need.ANIMATION, (start, now) -> now.animation() && now.motion().playing(), List.of("play")),
		new GuideStep("animation", "easing", Need.ANIMATION, (start, now) -> now.animation() && now.motion().eased(),
			List.of("easing", "bone_row"), Link.EASINGS),
		new GuideStep("animation", "save", Need.ANIMATION, (start, now) -> now.animation() && now.saved(), List.of("save")),
		new GuideStep("animation", "back", Need.ANIMATOR, (start, now) -> now.script(), List.of("close")),
		new GuideStep("animation", "open", Need.MADE_GOAL, (start, now) -> now.goal(), List.of("recent_goals")),
		new GuideStep("animation", "block", Need.BLOCKS, (start, now) -> now.goal() && now.plays(), PLAY_BLOCK),
		new GuideStep("animation", "save2", Need.PLAYS, (start, now) -> now.goal() && now.saved() && now.plays(), List.of("save")),
		new GuideStep("animation", "watch", Need.CLOSE, (start, now) -> false, List.of("close")),
		end("animation", null),
		new GuideStep("event", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_event") || now.event() && opened(start, now),
			List.of("kind_events", "new_file")),
		new GuideStep("event", "name", Need.NEW_EVENT, (start, now) -> now.event() && opened(start, now), NEW_THING),
		new GuideStep("event", "effect", Need.ACTIONS, (start, now) -> now.event() && now.count("add_effect") > 0 && now.filled(),
			List.of("block_add_effect", "block_search", "actions_end"), Link.EFFECTS),
		new GuideStep("event", "save", Need.EVENT, (start, now) -> now.event() && now.saved(), List.of("save")),
		new GuideStep("event", "watch", Need.HIT, (start, now) -> false, List.of("close")),
		new GuideStep("event", "if", Need.ACTIONS, (start, now) -> now.event() && now.chance(), Stream.concat(CHANCE.stream(), IF_ACTIONS.stream()).toList()),
		new GuideStep("event", "cancel", Need.ACTIONS_IF, (start, now) -> now.event() && now.then("cancel"), THEN),
		new GuideStep("event", "save2", Need.DODGES, (start, now) -> now.event() && now.saved() && now.dodges(), List.of("save")),
		new GuideStep("event", "watch2", Need.DODGED, (start, now) -> false, List.of("close")),
		end("event", null),
		new GuideStep("data", "new", Need.PACK, (start, now) -> now.data() && opened(start, now), newFile("data")),
		new GuideStep("data", "save", Need.DATA, (start, now) -> now.data() && now.saved(), List.of("save")),
		new GuideStep("data", "open", Need.MADE_EVENT, (start, now) -> now.hurts(), OPEN_EVENT),
		new GuideStep("data", "store", Need.ACTIONS, (start, now) -> now.event() && now.stores(), STORE),
		new GuideStep("data", "add", Need.STORES, (start, now) -> now.event() && now.counts(), COUNT),
		new GuideStep("data", "third", Need.COUNTS, (start, now) -> now.event() && now.counts() && now.third(), THIRD),
		new GuideStep("data", "vanish", Need.THIRD, (start, now) -> now.event() && now.hides(), THIRD_THEN),
		new GuideStep("data", "forget", Need.THIRD, (start, now) -> now.event() && now.vanishes(), THIRD_THEN),
		new GuideStep("data", "save2", Need.VANISHES, (start, now) -> now.event() && now.saved() && now.vanishes(), List.of("save")),
		new GuideStep("data", "watch", Need.HITS, (start, now) -> false, List.of("close")),
		end("data", null),
		new GuideStep("function", "new", Need.PACK, (start, now) -> now.function() && opened(start, now), newFile("functions")),
		new GuideStep("function", "input", Need.BODY, (start, now) -> now.who(), INPUT),
		new GuideStep("function", "body", Need.BODY, (start, now) -> now.function() && now.rings(),
			List.of("block_play_sound", "block_search", "body_end"), Link.SOUNDS),
		new GuideStep("function", "save", Need.RINGS, (start, now) -> now.saved() && now.who() && now.rings(), List.of("save")),
		new GuideStep("function", "open", Need.MADE_EVENT, (start, now) -> now.hurts(), OPEN_EVENT),
		new GuideStep("function", "call", Need.ACTIONS, (start, now) -> now.event() && now.calls(), CALL),
		new GuideStep("function", "save2", Need.CALLS, (start, now) -> now.event() && now.saved() && now.calls(), List.of("save")),
		new GuideStep("function", "watch", Need.HIT, (start, now) -> false, List.of("close")),
		end("function", null),
		new GuideStep("ai", "new", Need.PACK, (start, now) -> now.ai() && opened(start, now), newFile("ai")),
		new GuideStep("ai", "who", Need.AI, (start, now) -> false, List.of("entities")),
		new GuideStep("ai", "remove", Need.ZOMBIE, (start, now) -> now.calms(), List.of("remove")),
		new GuideStep("ai", "save", Need.CALMS, (start, now) -> now.saved() && now.calms(), List.of("save")),
		new GuideStep("ai", "watch", Need.CALM, (start, now) -> false, List.of("close")),
		end("ai", null),
		new GuideStep("brain", "new", Need.PACK, (start, now) -> now.ai() && opened(start, now), newFile("ai")),
		new GuideStep("brain", "who", Need.NEW_VILLAGER, (start, now) -> now.ai() && now.villagers(), List.of("entities")),
		new GuideStep("brain", "remove", Need.VILLAGER, (start, now) -> now.stays(), List.of("brain.remove")),
		new GuideStep("brain", "save", Need.STAYS, (start, now) -> now.saved() && now.stays(), List.of("save")),
		new GuideStep("brain", "behavior", Need.PACK, (start, now) -> now.goal() && opened(start, now),
			List.of("new_create", "new_mob", "new_name", "kind_goals", "new_file")),
		new GuideStep("brain", "activity", Need.VILLAGER_GOAL, (start, now) -> now.goal() && now.idles(), List.of("activity", "goal_selector", "advanced")),
		new GuideStep("brain", "memory", Need.IDLES, (start, now) -> now.goal() && now.remembers(),
			List.of("can_start.b.memory", "block_has_memory", "block_search")),
		new GuideStep("brain", "save2", Need.REMEMBERS, (start, now) -> now.saved() && now.remembers(), List.of("save")),
		new GuideStep("brain", "watch", Need.GREETS, (start, now) -> false, List.of("close")),
		end("brain", null),
		new GuideStep("attack", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_attack") || isNew(now) && now.hasAttack(),
			List.of("kind_attacks", "new_file")),
		new GuideStep("attack", "name", Need.NEW_ATTACK, (start, now) -> isNew(now) && now.hasAttack(), NEW_THING),
		new GuideStep("attack", "key", Need.ATTACK, (start, now) -> now.hasAttack() && now.motion().atZero() && !now.motion().held(), List.of("add_key", "close")),
		new GuideStep("attack", "swing", Need.ATTACK, (start, now) -> now.hasAttack() && now.motion().later() && !now.motion().held(), List.of("ruler", "axis_x")),
		new GuideStep("attack", "hitbox", Need.HITBOX,
			(start, now) -> now.hasAttack() && now.motion().hit() >= 0 && now.motion().hit() != start.motion().hit() && !now.motion().held(),
			List.of("row_hitboxes_0")),
		new GuideStep("attack", "reach", Need.HITBOX,
			(start, now) -> now.hasAttack() && now.motion().reach() >= 0 && now.motion().reach() != start.motion().reach() && !now.motion().held(),
			List.of("field_range", "row_hitboxes_0")),
		new GuideStep("attack", "add", Need.ATTACK, (start, now) -> false, List.of("row_add")),
		new GuideStep("attack", "movement", Need.ATTACK, (start, now) -> now.hasAttack() && now.motion().moves(), List.of("row_add")),
		new GuideStep("attack", "value", Need.ATTACK, (start, now) -> now.hasAttack() && now.motion().damage() > 0 && !now.asking().equals("values"),
			List.of("value_name", "row_values")),
		new GuideStep("attack", "use", Need.VALUE, (start, now) -> now.hasAttack() && now.motion().reads(),
			List.of("actions[0].damage", "actions_done", "field_actions", "values_done", "row_hitboxes_0")),
		new GuideStep("attack", "play", Need.ATTACK, (start, now) -> now.hasAttack() && now.motion().playing(), List.of("play")),
		new GuideStep("attack", "save", Need.ATTACK, (start, now) -> now.hasAttack() && now.saved(), List.of("save")),
		new GuideStep("attack", "watch", Need.SWINGS, (start, now) -> false, List.of("close")),
		end("attack", null),
		new GuideStep("share", "export", Need.PACK, (start, now) -> false, List.of("manage"), Link.INSTALL),
		end("share", null));

	public static final List<String> CHAPTERS = ALL.stream().map(GuideStep::chapter).distinct().toList();

	private GuideStep(String chapter, String name, Need needs, BiPredicate<Showing, Showing> done, List<String> outline) {
		this(chapter, name, needs, done, outline, null);
	}

	private static GuideStep end(String chapter, @Nullable Link link) {
		return new GuideStep(chapter, "end", Need.EDITOR, (start, now) -> false, List.of(), link);
	}

	private static List<String> newFile(String folder) {
		return List.of(folder + "_create", folder + "_name", "kind_" + folder, "new_file");
	}

	public boolean isEnd() {
		return name.equals("end");
	}

	boolean isRead() {
		return name.equals("add") || id().equals("ai/who");
	}

	static List<GuideStep> chapter(String chapter) {
		return ALL.stream().filter(step -> step.chapter.equals(chapter)).toList();
	}

	@Nullable
	GuideStep previous() {
		int at = ALL.indexOf(this);
		return at == 0 ? null : ALL.get(at - 1);
	}

	@Nullable
	GuideStep next() {
		int next = ALL.indexOf(this) + 1;
		return next == ALL.size() ? null : ALL.get(next);
	}

	private static boolean opened(Showing start, Showing now) {
		return !now.open().equals(start.open());
	}

	private static boolean isNew(Showing now) {
		return now.animation() && now.motion().fresh();
	}

	List<String> outline(Showing now) {
		if (name.equals("swing") && now.motion() != null) return List.of(now.motion().time() > 0 ? "axis_x" : "ruler", "close");
		if (name.equals("value") && now.motion() != null && now.motion().damage() >= 0) {
			return List.of(now.motion().damage() > 0 ? "values_done" : "value_damage", "row_values");
		}
		if (name.equals("use") && now.text().get().contains("\"$damage\"")) return List.of("actions_done");
		if (outline.stream().noneMatch(id -> id.startsWith("@"))) return outline;
		boolean finished = now.chance();
		return outline.stream().filter(id -> !finished || !id.startsWith("@if.condition")).map(id -> {
			int dot = id.indexOf('.');
			if (dot < 0) return id;
			String type = id.substring(1, dot);
			return (type.equals("third") ? now.counter() : now.last(type)) + id.substring(dot);
		}).filter(id -> !id.endsWith(".key") && !id.endsWith(".function") || now.isOpen(id)).toList();
	}

	public String id() {
		return chapter + "/" + name;
	}

	public String lang(String part) {
		return "ucm.tutorial." + chapter + "." + name + "." + part;
	}

	public enum Link {
		DATA_PACK("https://minecraft.wiki/w/Data_pack"),
		EFFECTS("https://minecraft.wiki/w/Effect"),
		SOUNDS(null),
		EASINGS("https://easings.net/"),
		INSTALL("https://minecraft.wiki/w/Tutorial:Installing_a_data_pack"),
		DISCORD("https://discord.gg/GCN2Hv4Qzr"),
		ISSUES("https://github.com/AlexandersFunAndGames/UCM/issues");

		public final String address;

		Link(String address) {
			this.address = address;
		}

		public String lang() {
			return "ucm.tutorial.link." + name().toLowerCase(Locale.ROOT);
		}
	}

	public record Back(String text, List<String> outline) {
		private static final Back CLOSE = new Back("close", List.of("close"));
		private static final Back ANIMATOR = new Back("animator", List.of("close"));
		private static final Back PACK = new Back("pack", NEW_PACK);
		private static final Back ANIMATION = new Back("new_animation", List.of("kind_animations", "new_file"));
		private static final Back BEHAVIOR = new Back("behavior", List.of("kind_goals", "new_file"));
		private static final Back EVENT = new Back("event", List.of("kind_events", "new_file"));
		private static final Back ATTACK = new Back("new_attack", List.of("kind_attacks", "new_file"));

		public String lang() {
			return "ucm.tutorial.back." + text;
		}
	}

	public enum Need {
		EDITOR, START_PAGE, NEW_BEHAVIOR, GOAL, MADE_GOAL, BLOCKS, NEARBY, START_IF, FLOATS, PLAYS, WORLD, CLOSE, NEW_ANIMATION, ANIMATION, ANIMATOR,
		NEW_EVENT, EVENT, ACTIONS, ACTIONS_IF, DODGES, DATA, MADE_EVENT, STORES, COUNTS, THIRD, VANISHES, BODY, RINGS, CALLS, AI, ZOMBIE, CALMS,
		NEW_VILLAGER, VILLAGER, STAYS, VILLAGER_GOAL, IDLES, REMEMBERS, GREETS, HIT, HITS, DODGED, CALM, PACK, NEW_ATTACK, ATTACK, HITBOX, VALUE, SWINGS;

		public boolean isOutside() {
			return this == WORLD || this == CLOSE || hits() || this == CALM || this == GREETS || this == SWINGS;
		}

		boolean hits() {
			return this == HIT || this == HITS || this == DODGED;
		}

		boolean hasMob() {
			return this != SWINGS;
		}

		boolean compares() {
			return this == BLOCKS || this == HITBOX;
		}

		boolean comparable(Showing start) {
			return this == HITBOX ? start.motion() != null && start.motion().hit() >= 0 : start.file().get() != null;
		}

		@Nullable
		Back back(Showing now) {
			if (this == SWINGS) return null;
			boolean onAttack = this == ATTACK || this == HITBOX || this == VALUE;
			if (onAttack && !hasMadeAttack() && now.waiting().noneMatch(id -> id.contains(":attacks/"))) return attack(now);
			boolean animates = onAttack || this == ANIMATION || this == ANIMATOR;
			if (now.script() == animates) return animates ? new Back("animations", List.of("animations")) : Back.ANIMATOR;
			return switch (this) {
				case EDITOR, ANIMATOR, SWINGS -> null;
				case NEW_ATTACK -> dialog(now, "new_attack", Back.ATTACK);
				case ATTACK -> now.hasAttack() ? null : new Back("attack", List.of(now.entities().isEmpty() ? "picker" : "who"));
				case HITBOX -> {
					Back back = ATTACK.back(now);
					yield back != null || now.motion().hit() >= 0 ? back : new Back("hitbox", List.of("row_add"));
				}
				case VALUE -> {
					Back back = HITBOX.back(now);
					yield back != null || now.motion().damage() > 0 ? back : new Back("value", List.of("value_damage", "value_name", "row_values"));
				}
				case START_PAGE -> page(now);
				case NEW_BEHAVIOR -> dialog(now, "new_behavior", Back.BEHAVIOR);
				case NEW_ANIMATION -> dialog(now, "new_animation", Back.ANIMATION);
				case NEW_EVENT -> dialog(now, "new_event", Back.EVENT);
				case ANIMATION -> now.animation() ? null : new Back("animation", List.of(now.entities().isEmpty() ? "who" : "picker"));
				case GOAL -> now.goal() ? null : goal(now);
				case MADE_GOAL -> {
					Back back = goal(now);
					yield back.text().equals("open") ? null : back;
				}
				case PLAYS -> {
					if (!now.goal()) yield goal(now);
					yield now.plays() ? null : new Back("play_animation", PLAY_BLOCK);
				}
				case WORLD, CLOSE -> now.goal() || Guide.knowsMob() ? null : goal(now);
				case EVENT -> now.event() ? null : event(now);
				case HIT, HITS, DODGED -> now.event() || Guide.knowsMob() ? null : event(now);
				case PACK -> {
					if (EditorClient.isListed(now.packs())) yield null;
					yield now.asking().equals("new_pack") ? Back.PACK : new Back("no_pack", List.of("manage"));
				}
				case BLOCKS -> blocks(now, now.goal() ? null : goal(now));
				case ACTIONS -> blocks(now, now.event() ? null : event(now));
				case NEARBY -> {
					Back back = BLOCKS.back(now);
					yield back != null || now.looksAround() ? back : new Back("nearby", List.of("close"));
				}
				case START_IF -> {
					Back back = BLOCKS.back(now);
					yield back != null || !now.last("if").isEmpty() ? back : new Back("if", IF_START);
				}
				case ACTIONS_IF -> {
					Back back = ACTIONS.back(now);
					yield back != null || !now.last("if").isEmpty() ? back : new Back("event_if", IF_ACTIONS);
				}
				case FLOATS -> {
					if (!now.goal()) yield goal(now);
					yield now.floats() ? null : new Back("floats", IF_START);
				}
				case DODGES -> {
					if (!now.event()) yield event(now);
					yield now.dodges() ? null : new Back("dodges", IF_ACTIONS);
				}
				case DATA -> now.data() ? null : made(now, "data");
				case MADE_EVENT -> isMade("events") ? null : event(now);
				case STORES -> {
					Back back = ACTIONS.back(now);
					yield back != null || now.stores() ? back : new Back("stores", IF_ACTIONS);
				}
				case COUNTS -> {
					Back back = STORES.back(now);
					yield back != null || now.counts() ? back : new Back("counts", IF_ACTIONS);
				}
				case THIRD -> {
					Back back = COUNTS.back(now);
					yield back != null || now.third() ? back : new Back("third", IF_ACTIONS);
				}
				case VANISHES -> {
					Back back = THIRD.back(now);
					yield back != null || now.vanishes() ? back : new Back("vanishes", IF_ACTIONS);
				}
				case BODY -> blocks(now, now.function() ? null : made(now, "functions"));
				case RINGS -> {
					if (!now.function()) yield made(now, "functions");
					yield now.who() && now.rings() ? null : new Back("rings", INPUT);
				}
				case CALLS -> {
					if (!now.event()) yield event(now);
					yield now.calls() ? null : new Back("calls", IF_ACTIONS);
				}
				case AI -> now.ai() ? null : made(now, "ai");
				case ZOMBIE -> {
					if (!now.ai()) yield made(now, "ai");
					yield now.entities().contains("minecraft:zombie") ? null : new Back("zombie", List.of("entities"));
				}
				case CALMS -> {
					Back back = ZOMBIE.back(now);
					yield back != null || now.calms() ? back : new Back("calms", List.of("remove"));
				}
				case CALM -> now.ai() || Guide.knowsMob() ? null : made(now, "ai");
				case NEW_VILLAGER -> {
					if (!now.ai()) {
						Back back = made(now, "ai");
						yield back.text().equals("open_ai") ? new Back("open_villager_ai", back.outline()) : back;
					}
					yield now.calms() ? new Back("other_ai", List.of("close")) : null;
				}
				case VILLAGER -> {
					Back back = NEW_VILLAGER.back(now);
					yield back != null ? back : villagerOnly(now, "other_ai");
				}
				case STAYS -> {
					Back back = VILLAGER.back(now);
					yield back != null || now.stays() ? back : new Back("stays", List.of("brain.remove"));
				}
				case VILLAGER_GOAL -> {
					if (!now.goal()) {
						Back back = goal(now);
						yield back.text().equals("open") ? new Back("open_villager_goal", back.outline()) : back;
					}
					yield villagerOnly(now, "other_goal");
				}
				case IDLES -> {
					Back back = VILLAGER_GOAL.back(now);
					if (back == null) back = BLOCKS.back(now);
					yield back != null || now.idles() ? back : new Back("idles", List.of("activity", "goal_selector", "advanced"));
				}
				case REMEMBERS -> {
					Back back = IDLES.back(now);
					yield back != null || now.remembers() ? back : new Back("remembers", List.of("can_start.b.memory", "block_has_memory", "block_search"));
				}
				case GREETS -> now.goal() || Guide.knowsMob() ? null : VILLAGER_GOAL.back(now);
			};
		}

		@Nullable
		private static Back villagerOnly(Showing now, String other) {
			if (now.villagers()) return null;
			return now.entities().contains("minecraft:villager") ? new Back("villager", List.of("entities")) : new Back(other, List.of("close"));
		}

		@Nullable
		private static Back blocks(Showing now, @Nullable Back file) {
			return file != null || now.blocks() ? file : new Back("blocks", List.of("blocks"));
		}

		@Nullable
		private static Back dialog(Showing now, String id, Back card) {
			if (now.asking().equals(id)) return null;
			Back page = page(now);
			return page == null ? card : page;
		}

		@Nullable
		private static Back page(Showing now) {
			if (!now.open().isEmpty()) return Back.CLOSE;
			return now.asking().equals("new_pack") ? Back.PACK : null;
		}

		private static Back attack(Showing now) {
			if (!now.script()) return Back.ANIMATOR;
			Back back = dialog(now, "new_attack", Back.ATTACK);
			return back == null ? new Back("name", NEW_THING) : back;
		}

		private static Back goal(Showing now) {
			return file(now, "goals", "new_behavior", "open", Back.BEHAVIOR);
		}

		private static Back event(Showing now) {
			return file(now, "events", "new_event", "open_event", Back.EVENT);
		}

		private static Back made(Showing now, String folder) {
			if (!isMade(folder)) return new Back("new_" + folder, newFile(folder));
			Back page = page(now);
			return page != null ? page : new Back("open_" + folder, List.of("recent_" + folder));
		}

		private static boolean isMade(String folder) {
			return EditorClient.files.stream().anyMatch(file -> file.pack().equals(EditorClient.pack) && file.id().contains(":" + folder + "/"));
		}

		private static boolean hasMadeAttack() {
			return EditorClient.files.stream().filter(file -> file.pack().equals(EditorClient.pack) && file.id().contains(":attacks/"))
				.anyMatch(file -> EditorClient.files.stream().anyMatch(other -> other.id().equals(file.id().replace(":attacks/", ":animations/"))));
		}

		private static Back file(Showing now, String folder, String dialog, String open, Back card) {
			Back page = page(now);
			if (page != null) return page;
			if (now.asking().equals(dialog)) return new Back("name", NEW_THING);
			return isMade(folder) ? new Back(open, List.of("recent_" + folder)) : card;
		}
	}
}
