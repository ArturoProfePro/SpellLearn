package com.spelllearn.mod.learning.api;

/**
 * Extension point for every exercise kind. New subject packs register their own types; the core
 * engine does not know whether the exercise is English, German, history or physics.
 */
public interface ExerciseType<P, A> {
  String id();

  ExerciseFamily family();

  Class<P> payloadType();

  Class<A> answerType();

  Evaluation evaluate(Exercise<P, A> exercise, A answer);
}
