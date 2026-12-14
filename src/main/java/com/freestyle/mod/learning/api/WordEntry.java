package com.freestyle.mod.learning.api;

/**
 * A single vocabulary item in a learning pack. The word itself is never shown before a successful
 * recall; only the prompt is sent to the client.
 */
public record WordEntry(String id, String word, String prompt, String example, String spell) {}
