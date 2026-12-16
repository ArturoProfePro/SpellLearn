package com.spelllearn.mod.learning.api;

/** Immutable evaluated answer value returned by an exercise evaluator. */
public record Evaluation(boolean correct, double score, String feedback) {
  public Evaluation {
    score = Math.max(0.0, Math.min(1.0, score));
    feedback = feedback == null ? "" : feedback;
  }

  public static Evaluation passed(String feedback) {
    return new Evaluation(true, 1.0, feedback);
  }

  public static Evaluation failed(String feedback) {
    return new Evaluation(false, 0.0, feedback);
  }
}
