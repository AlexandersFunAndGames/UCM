package com.alexander.ucm.neoforge.client.editor;

// a death message or subtitle typed but not sent, answer is the id the server replies with
record SideText(String file, String answer, String text, Runnable send) {
}
