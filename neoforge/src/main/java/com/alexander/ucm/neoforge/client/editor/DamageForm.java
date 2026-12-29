package com.alexander.ucm.neoforge.client.editor;

import com.alexander.ucm.editor.DeathMessages;
import com.alexander.ucm.editor.EditorFiles;
import com.alexander.ucm.neoforge.EditorAskDeathPayload;
import com.alexander.ucm.neoforge.EditorChangeDeathPayload;
import com.alexander.ucm.neoforge.EditorClient;
import com.alexander.ucm.script.ValueType;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.AlignItems;
import dev.vfyjxf.taffy.style.FlexDirection;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

class DamageForm {
	private final BlockView view;
	private final Header header;
	private final Map<String, JsonElement> values;
	private String pack;
	private DeathMessages.Info shown;

	DamageForm(BlockView view) {
		this.view = view;
		header = new Header(view);
		values = view.file.header();
	}

	UIElement form() {
		UIElement form = new UIElement().layout(l -> l.gapAll(4).paddingVertical(2));
		if (view.editable()) form.addChild(TagForm.note(Component.translatable("ucm.editor.damage_type.reload")));
		form.addChild(row("scaling", "", "never", "when_caused_by_living_non_player", "always"));
		form.addChild(Header.row("damage_type", "exhaustion", exhaustion(values.get("exhaustion"))));
		form.addChild(row("effects", "hurt", "hurt", "thorns", "drowning", "burning", "poking", "freezing"));
		form.addChild(deathMessage());
		form.addChild(row("death_message_type", "default", "default", "fall_variants", "intentional_game_design"));
		return form;
	}

	// lives in the pack's language file, so it saves apart from the damage type
	private UIElement deathMessage() {
		String id = view.schema.file().toString();
		String lang = view.schema.file().withPath("lang/en_us").toString();
		EditorScreen screen = (EditorScreen) view.host;
		TextField field = new TextField().setTextRegexValidator(".{0," + DeathMessages.MAX_TEXT + "}");
		Button save = new Button().setText("ucm.editor.save");
		save.style(s -> s.tooltips(Component.translatable("ucm.editor.damage_type.death.save")));
		field.setActive(false);
		save.setActive(false);
		Label problem = TagForm.note(Component.translatable("ucm.editor.damage_type.death.save_first"));
		problem.setDisplay(view.editable() && TableForm.listed(id) == null);
		UIElement input = new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).alignItems(AlignItems.CENTER).gapAll(4))
			.addChildren(field.layout(l -> l.flex(1)), save);
		UIElement column = new UIElement().layout(l -> l.widthPercent(100).gapAll(2))
			.addChildren(Header.row("damage_type", "death_message", input), problem, TagForm.note(Component.translatable("ucm.editor.damage_type.death.hint")));
		if (!view.editable()) return column;
		save.setOnClick(e -> PacketDistributor.sendToServer(new EditorChangeDeathPayload(pack, id, field.getValue().trim())));
		column.addEventListener(UIEvents.TICK, e -> {
			// a new file has no pack until its first save
			if (pack == null) {
				EditorFiles.File listed = TableForm.listed(id);
				if (listed == null) return;
				pack = listed.in(EditorClient.pack).pack();
				EditorClient.death = null;
				PacketDistributor.sendToServer(new EditorAskDeathPayload(pack, id));
				return;
			}
			DeathMessages.Info info = EditorClient.death;
			if (info == null || info == shown || !info.id().equals(id)) return;
			shown = info;
			problem.setDisplay(!info.message().isEmpty());
			if (!info.message().isEmpty()) problem.setText(Component.translatable(info.message()));
			field.setActive(info.message().isEmpty());
			field.setTextResponder(text -> {
				boolean changed = !text.trim().equals(info.text());
				save.setActive(changed);
				screen.side(changed ? new SideText(id, lang, text,
					() -> PacketDistributor.sendToServer(new EditorChangeDeathPayload(pack, id, text.trim()))) : null);
			});
			field.setText(info.text(), false);
			save.setActive(false);
			// a rebuild keeps what was typed
			String typed = screen.typed(id);
			if (typed != null && info.message().isEmpty()) field.setText(typed, true);
		});
		view.fields.put("death_message", field);
		return column;
	}

	// mods can add their own values, those show as the id
	private UIElement row(String key, String fallback, String... choices) {
		JsonElement value = values.get(key);
		if (value != null && !(value instanceof JsonPrimitive p && p.isString())) {
			return Header.row("damage_type", key, view.raw(key, value));
		}
		String current = value == null ? fallback : value.getAsString();
		List<String> options = new ArrayList<>(List.of(choices));
		if (!options.contains(current)) options.add(current);
		Selector<String> selector = header.picker(options, current, "ucm.editor.damage_type." + key + ".", picked -> {
			if (picked.equals(fallback)) view.file.clear(key);
			else view.file.setHeader(key, new JsonPrimitive(picked));
		});
		view.fields.put(key, selector);
		return Header.row("damage_type", key, selector);
	}

	private UIElement exhaustion(@Nullable JsonElement value) {
		if (value != null && !value.isJsonPrimitive()) return view.raw("exhaustion", value);
		TextField field = new DataForm(view).field(ValueType.NUMBER, value, Component.literal("0.1"), typed -> {
			if (typed == null) view.file.clear("exhaustion");
			else view.file.setHeader("exhaustion", typed);
		});
		view.fields.put("exhaustion", field);
		return field;
	}
}
