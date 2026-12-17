package com.spelllearn.mod.learning.core;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Encapsulated German B1→B2 learning state; unreachable for non-German races.
 *
 * <p>{@code taught} records lessons whose explanation has been learned (through a lesson mob or the
 * course reader); {@code courseDone} records lessons whose test has been passed. Both count as
 * learned when picking tests, and legacy {@code courseDone} entries remain learned.
 */
public final class GermanDomain {
  private TrackState track = new TrackState();
  private Set<String> courseDone = new HashSet<>();
  private Set<String> taught = new HashSet<>();

  public GermanDomain() {}

  public TrackState track() {
    return this.track;
  }

  public Set<String> courseDone() {
    return Collections.unmodifiableSet(this.courseDone);
  }

  public Set<String> taught() {
    return Collections.unmodifiableSet(this.taught);
  }

  /** Union of taught lessons and passed course lessons; the only lessons allowed in tests. */
  public Set<String> learned() {
    Set<String> all = new HashSet<>(this.courseDone);
    all.addAll(this.taught);
    return Collections.unmodifiableSet(all);
  }

  public boolean completeLesson(String lessonId) {
    return lessonId != null && !lessonId.isBlank() && this.courseDone.add(lessonId);
  }

  public boolean reopenLesson(String lessonId) {
    return lessonId != null && this.courseDone.remove(lessonId);
  }

  public boolean markTaught(String lessonId) {
    return lessonId != null && !lessonId.isBlank() && this.taught.add(lessonId);
  }

  public boolean unteachLesson(String lessonId) {
    return lessonId != null && this.taught.remove(lessonId);
  }

  /** Manual course reset: the lesson becomes unlearned again. */
  public boolean forgetLesson(String lessonId) {
    if (lessonId == null) {
      return false;
    }
    boolean removedPassed = this.courseDone.remove(lessonId);
    boolean removedTaught = this.taught.remove(lessonId);
    return removedPassed || removedTaught;
  }

  public int completedLessons() {
    return this.courseDone.size();
  }

  public int taughtCount() {
    return this.taught.size();
  }

  public int learnedCount() {
    return this.learned().size();
  }

  public int courseHash() {
    return 31 * this.courseDone.hashCode() + this.taught.hashCode();
  }

  void ensure() {
    if (this.track == null) {
      this.track = new TrackState();
    }
    if (this.courseDone == null) {
      this.courseDone = new HashSet<>();
    }
    if (this.taught == null) {
      this.taught = new HashSet<>();
    }
  }

  void legacy(TrackState track, Set<String> courseDone) {
    this.legacy(track, courseDone, Set.of());
  }

  void legacy(TrackState track, Set<String> courseDone, Set<String> taught) {
    this.track = track == null ? new TrackState() : track;
    this.courseDone = courseDone == null ? new HashSet<>() : new HashSet<>(courseDone);
    this.taught = taught == null ? new HashSet<>() : new HashSet<>(taught);
  }

  void resetProgress() {
    this.track = new TrackState();
    this.courseDone.clear();
    this.taught.clear();
  }
}
