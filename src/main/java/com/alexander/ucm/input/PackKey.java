package com.alexander.ucm.input;

import com.alexander.ucm.move.Fields;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public record PackKey(ResourceLocation id, Component name, String standard) {
	public static final String KEYS = "keys/";
	public static final StreamCodec<RegistryFriendlyByteBuf, PackKey> STREAM_CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, PackKey::id,
		ComponentSerialization.STREAM_CODEC, PackKey::name,
		ByteBufCodecs.STRING_UTF8, PackKey::standard,
		PackKey::new);
	private static final Set<String> FIELDS = Set.of("name", "default");
	private static final String UNBOUND = "key.keyboard.unknown";
	// a dedicated server doesn't have the game's key list
	private static final Pattern BUTTON = Pattern.compile("(key\\.(keyboard|mouse)|scancode)\\.[a-z0-9.]+");

	@Nullable
	public static PackKey parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		Fields.unknownKeys(object, FIELDS, "", parser);
		Component name = object.has("name") ? MoveParser.name(object.get("name"), parser) : parser.fail("name", "missing \"name\"");
		String standard = object.get("default") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : UNBOUND;
		if (object.has("default") && !(object.get("default") instanceof JsonPrimitive p && p.isString() && BUTTON.matcher(standard).matches())) {
			parser.fail("default", "expected a key like \"key.keyboard.g\" or \"key.mouse.4\", leave it out to start unbound");
		}
		return parser.failed() ? null : new PackKey(file.withPath(file.getPath().substring(KEYS.length())), name, standard);
	}

	public static String unknown(ResourceLocation id) {
		return "unknown key '" + id + "', declare it in data/" + id.getNamespace() + "/ucm/keys/" + id.getPath() + ".json";
	}
}
