package com.spelllearn.mod.learning.api;

/** A concrete exercise instance with a server-side answer key. */
public record Exercise<P, A>(
    String id, String typeId, String prompt, P payload, A answerKey, int difficulty) {}
