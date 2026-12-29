package com.alexander.ucm.editor.anim;

import com.alexander.ucm.Constants;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

// never saved, a draft only so it shares undo and redo
public final class HingeSetups extends Draft {
	public HingeSetups() {
		super(Constants.id("hinges"), new JsonObject());
	}

	@Override
	protected void compile() {
	}

	// 0 when the last step is from before that
	public int undoAtSince(int stamp) {
		return undoAt() > stamp ? undoAt() : 0;
	}

	public boolean on(String bone) {
		JsonObject setup = setup(bone);
		return setup.has("on") && setup.get("on").getAsBoolean();
	}

	public void on(String bone, boolean on) {
		change(bone, setup -> setup.addProperty("on", on));
	}

	// false while it still sits on the part's own joint
	public boolean moved(String bone) {
		return setup(bone).has("point");
	}

	public Vector3f point(String bone) {
		if (!moved(bone)) return new Vector3f();
		JsonArray point = setup(bone).getAsJsonArray("point");
		return new Vector3f(point.get(0).getAsFloat(), point.get(1).getAsFloat(), point.get(2).getAsFloat());
	}

	// null once it was dragged somewhere without a name
	@Nullable
	public String name(String bone) {
		JsonObject setup = setup(bone);
		return setup.has("name") ? setup.get("name").getAsString() : null;
	}

	public void point(String bone, Vector3f point, @Nullable String name) {
		change(bone, setup -> {
			JsonArray values = new JsonArray();
			values.add(point.x);
			values.add(point.y);
			values.add(point.z);
			setup.add("point", values);
			if (name == null) setup.remove("name");
			else setup.addProperty("name", name);
		});
	}

	public Set<String> along(String bone) {
		Set<String> along = new LinkedHashSet<>();
		JsonObject setup = setup(bone);
		if (setup.has("along")) setup.getAsJsonArray("along").forEach(other -> along.add(other.getAsString()));
		return along;
	}

	public void attach(String bone, String other) {
		Set<String> along = along(bone);
		if (!along.remove(other)) along.add(other);
		change(bone, setup -> {
			JsonArray names = new JsonArray();
			along.forEach(name -> names.add(new JsonPrimitive(name)));
			setup.add("along", names);
		});
	}

	private JsonObject setup(String bone) {
		return json.has(bone) ? json.getAsJsonObject(bone) : new JsonObject();
	}

	private void change(String bone, Consumer<JsonObject> change) {
		grouped(() -> edit(() -> {
			JsonObject setup = setup(bone);
			change.accept(setup);
			json.add(bone, setup);
		}));
	}
}
