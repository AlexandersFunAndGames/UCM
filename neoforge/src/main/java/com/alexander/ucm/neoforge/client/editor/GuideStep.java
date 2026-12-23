package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.model.Block;
import com.alexander.ucm.editor.model.Slot;
import com.alexander.ucm.neoforge.EditorClient;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;

public record GuideStep(String chapter, String name, Need needs, BiPredicate<Showing, Showing> done, List<String> outline, @Nullable Link link) {
	private static final List<String> NEW_PACK = List.of("pack_create", "pack_name"), NEW_THING = List.of("new_create", "new_name");
	private static final List<String> NEW_ANIMATION = List.of("new_play", "new_create", "new_name");
	private static final List<String> PLAY_BLOCK = List.of("block_play_animation", "block_search", "start_end");

	public static final List<GuideStep> ALL = List.of(
		new GuideStep("pack", "new", Need.EDITOR, (start, now) -> !EditorClient.isListed(start.packs()) && EditorClient.isListed(now.packs()), List.of("pack_create", "pack_name", "manage"), Link.DATA_PACK),
		end("pack", null),
		new GuideStep("behavior", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_behavior") || now.goal(), List.of("start_behavior")),
		new GuideStep("behavior", "name", Need.NEW_BEHAVIOR, (start, now) -> now.goal(), NEW_THING),
		new GuideStep("behavior", "change", Need.BLOCKS, (start, now) -> now.goal() && !now.text().get().equals(start.text().get()), List.of("start[0].value")),
		new GuideStep("behavior", "save", Need.GOAL, (start, now) -> now.goal() && now.saved(), List.of("save")),
		new GuideStep("behavior", "watch", Need.WORLD, (start, now) -> false, List.of("close")),
		new GuideStep("behavior", "block", Need.BLOCKS, (start, now) -> now.goal() && now.onStart().size() > start.onStart().size() && now.onStart().stream().allMatch(GuideStep::isFilled),
			List.of("block_add_effect", "block_search", "start_end"), Link.EFFECTS),
		new GuideStep("behavior", "save2", Need.GOAL, (start, now) -> now.goal() && now.saved(), List.of("save")),
		end("behavior", Link.SOUNDS),
		new GuideStep("animation", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_animation") || isNew(now), List.of("start_animation")),
		new GuideStep("animation", "name", Need.NEW_ANIMATION, (start, now) -> isNew(now), NEW_ANIMATION),
		new GuideStep("animation", "key", Need.ANIMATION, (start, now) -> now.animation() && now.motion().keys() > 0, List.of("add_key")),
		new GuideStep("animation", "time", Need.ANIMATION, (start, now) -> now.animation() && now.motion().time() > 0 && !now.motion().held(), List.of("ruler")),
		new GuideStep("animation", "pose", Need.ANIMATION, (start, now) -> now.animation() && now.motion().times() > 1 && !now.motion().held(), List.of("axis_x")),
		new GuideStep("animation", "play", Need.ANIMATION, (start, now) -> now.animation() && now.motion().playing(), List.of("play")),
		new GuideStep("animation", "easing", Need.ANIMATION, (start, now) -> now.animation() && now.motion().eased(), List.of("easing", "bone_row"), Link.EASINGS),
		new GuideStep("animation", "save", Need.ANIMATION, (start, now) -> now.animation() && now.saved(), List.of("save")),
		new GuideStep("animation", "back", Need.ANIMATOR, (start, now) -> now.script(), List.of("close")),
		new GuideStep("animation", "open", Need.MADE_GOAL, (start, now) -> now.goal(), List.of("recent_goals")),
		new GuideStep("animation", "block", Need.BLOCKS, (start, now) -> now.goal() && now.plays().getAsBoolean(), PLAY_BLOCK),
		new GuideStep("animation", "save2", Need.PLAYS, (start, now) -> now.goal() && now.saved() && now.plays().getAsBoolean(), List.of("save")),
		new GuideStep("animation", "watch", Need.WORLD, (start, now) -> false, List.of("close")),
		end("animation", null),
		new GuideStep("event", "card", Need.START_PAGE, (start, now) -> now.asking().equals("new_event") || now.event(), List.of("start_event")),
		new GuideStep("event", "name", Need.NEW_EVENT, (start, now) -> now.event(), NEW_THING),
		new GuideStep("event", "save", Need.EVENT, (start, now) -> now.event() && now.saved(), List.of("save")),
		new GuideStep("event", "watch", Need.HIT, (start, now) -> false, List.of("close")),
		end("event", null),
		new GuideStep("share", "export", Need.PACK, (start, now) -> false, List.of("manage"), Link.INSTALL),
		end("share", null));

	public static final List<String> CHAPTERS = ALL.stream().map(GuideStep::chapter).distinct().toList();

	private GuideStep(String chapter, String name, Need needs, BiPredicate<Showing, Showing> done, List<String> outline) {
		this(chapter, name, needs, done, outline, null);
	}

	private static GuideStep end(String chapter, @Nullable Link link) {
		return new GuideStep(chapter, "end", Need.EDITOR, (start, now) -> false, List.of(), link);
	}

	public boolean isEnd() {
		return name.equals("end");
	}

	static List<GuideStep> chapter(String chapter) {
		return ALL.stream().filter(step -> step.chapter.equals(chapter)).toList();
	}

	@Nullable
	GuideStep next() {
		int next = ALL.indexOf(this) + 1;
		return next == ALL.size() ? null : ALL.get(next);
	}

	private static boolean isNew(Showing now) {
		return now.animation() && now.motion().fresh();
	}

	private static boolean isFilled(Slot slot) {
		if (!(slot instanceof Block block)) return true;
		if (block.type().equals("add_effect") && !block.inputs().containsKey("duration")) return false;
		return block.nodeType().inputs().stream().allMatch(input -> !input.required() || block.inputs().containsKey(input.name()));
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
		SOUNDS("https://minecraft.wiki/w/Sounds.json/Java_Edition_values"),
		EASINGS("https://easings.net/"),
		INSTALL("https://minecraft.wiki/w/Tutorial:Installing_a_data_pack");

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
		private static final Back PACK = new Back("pack", NEW_PACK);
		private static final Back ANIMATION = new Back("new_animation", List.of("start_animation"));
		private static final Back BEHAVIOR = new Back("behavior", List.of("start_behavior"));
		private static final Back EVENT = new Back("event", List.of("start_event"));

		public String lang() {
			return "ucm.tutorial.back." + text;
		}
	}

	public enum Need {
		EDITOR, START_PAGE, NEW_BEHAVIOR, GOAL, MADE_GOAL, BLOCKS, PLAYS, WORLD, NEW_ANIMATION, ANIMATION, ANIMATOR, NEW_EVENT, EVENT, HIT, PACK;

		public boolean isOutside() {
			return this == WORLD || this == HIT;
		}

		@Nullable
		Back back(Showing now) {
			boolean animates = this == ANIMATION || this == ANIMATOR;
			if (now.script() == animates) return animates ? new Back("animations", List.of("animations")) : new Back("animator", List.of("close"));
			return switch (this) {
				case EDITOR, ANIMATOR -> null;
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
					yield now.plays().getAsBoolean() ? null : new Back("play_animation", PLAY_BLOCK);
				}
				case WORLD -> now.goal() || Guide.knowsMob() ? null : goal(now);
				case EVENT -> now.event() ? null : event(now);
				case HIT -> now.event() || Guide.knowsMob() ? null : event(now);
				case PACK -> {
					if (EditorClient.isListed(now.packs())) yield null;
					yield now.asking().equals("new_pack") ? Back.PACK : new Back("no_pack", List.of("manage"));
				}
				case BLOCKS -> {
					if (!now.goal()) yield goal(now);
					yield now.blocks() ? null : new Back("blocks", List.of("blocks"));
				}
			};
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

		private static Back goal(Showing now) {
			return file(now, "goals", "new_behavior", "open", Back.BEHAVIOR);
		}

		private static Back event(Showing now) {
			return file(now, "events", "new_event", "open_event", Back.EVENT);
		}

		private static Back file(Showing now, String folder, String dialog, String open, Back card) {
			Back page = page(now);
			if (page != null) return page;
			if (now.asking().equals(dialog)) return new Back("name", NEW_THING);
			boolean made = EditorClient.files.stream().anyMatch(file -> file.pack().equals(EditorClient.pack) && file.id().contains(":" + folder + "/"));
			return made ? new Back(open, List.of("recent_" + folder)) : card;
		}
	}
}
