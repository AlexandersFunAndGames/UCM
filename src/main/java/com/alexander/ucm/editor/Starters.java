package com.alexander.ucm.editor;

public final class Starters {
	public static String of(String folder) {
		return switch (folder) {
			case "events" -> "{\n\t\"trigger\": \"entity_hurt\",\n\t\"entities\": \"minecraft:zombie\",\n\t\"actions\": []\n}";
			case "functions" -> "{\n\t\"params\": {},\n\t\"body\": []\n}";
			case "overrides" -> "{\n\t\"target\": \"\",\n\t\"replace\": {}\n}";
			case "goals" -> "{\n\t\"entities\": \"minecraft:zombie\",\n\t\"priority\": 5,\n\t\"can_start\": false,\n\t\"tick\": []\n}";
			case "ai" -> "{\n\t\"entities\": \"minecraft:zombie\",\n\t\"remove\": []\n}";
			case "data" -> "{\n\t\"type\": \"number\"\n}";
			default -> "{\n}";
		};
	}

	private Starters() {
	}
}
