package com.alexander.ucm.editor.model;

import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

public record Completion(String name, String insert, Component label, String type, boolean required, @Nullable String fallback, @Nullable Component desc) {
}
