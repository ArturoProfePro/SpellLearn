package com.spelllearn.mod.learning.core;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Encapsulated German B1→B2 learning state; unreachable for non-German races. */
public final class GermanDomain {
  private TrackState track = new TrackState();
  private Set<String> courseDone = new HashSet<>();

  public GermanDomain() {}

  public TrackState track() {
    return this.track;
  }

  public Set<String> courseDone() {
    return Collections.unmodifiableSet(this.courseDone);
  }

  public boolean completeLesson(String lessonId) {
    return lessonId != null && !lessonId.isBlank() && this.courseDone.add(lessonId);
  }

  public boolean reopenLesson(String lessonId) {
    return lessonId != null && this.courseDone.remove(lessonId);
  }

  public int completedLessons() {
    return this.courseDone.size();
  }

  public int courseHash() {
    return this.courseDone.hashCode();
  }

  void ensure() {
    if (this.track == null) {
      this.track = new TrackState();
    }
    if (this.courseDone == null) {
      this.courseDone = new HashSet<>();
    }
  }

  void legacy(TrackState track, Set<String> courseDone) {
    this.track = track == null ? new TrackState() : track;
    this.courseDone = courseDone == null ? new HashSet<>() : new HashSet<>(courseDone);
  }

  void resetProgress() {
    this.track = new TrackState();
    this.courseDone.clear();
  }
}
