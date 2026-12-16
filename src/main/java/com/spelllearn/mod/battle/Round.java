package com.spelllearn.mod.battle;

import java.util.ArrayList;
import java.util.List;

public final class Round {
  public static final double TEST_WINDOW = 0.75;
  static final double RECOGNITION_GRACE = 1.2;
  public final BeatInfo beat;
  public final double window;
  public final List<Round.Line> lines = new ArrayList<>();
  public boolean freeOrder;
  public static final int CHILL_FROM = -35;

  public Round(BeatInfo beat, double window) {
    this.beat = beat;
    this.window = window;
  }

  public Round.Line add(String word, double startBeat) {
    Round.Line l = new Round.Line(word, startBeat, startBeat + this.beat.beatsPerLine() - 1.0);
    this.lines.add(l);
    return l;
  }

  public double endBeat() {
    return this.lines.isEmpty()
        ? 0.0
        : this.lines.get(this.lines.size() - 1).startBeat + 2.0 * this.beat.beatsPerLine();
  }

  public List<String> vocabulary() {
    List<String> out = new ArrayList<>();

    for (Round.Line l : this.lines) {
      if (!out.contains(l.word)) {
        out.add(l.word);
      }
    }

    return out;
  }

  public int lineAt(double beatPos) {
    for (int i = this.lines.size() - 1; i >= 0; i--) {
      Round.Line l = this.lines.get(i);
      if (beatPos >= l.startBeat) {
        return beatPos < l.startBeat + this.beat.beatsPerLine() ? i : -1;
      }
    }

    return -1;
  }

  public Round.Line onWord(String word, double time) {
    String w = RhymeBank.norm(word);
    double beatPos = this.beat.beatAt(time);
    Round.Line best = null;
    double bestErr = 1.7976931348623157E308;

    for (Round.Line l : this.lines) {
      if (!l.partner && l.grade == Round.Grade.NONE && l.key.equals(w)) {
        double err = beatPos - l.targetBeat;
        if (this.freeOrder) {
          best = l;
          bestErr = 0.0;
          break;
        }
        if (!(err < -this.window) && !(err > this.window) && Math.abs(err) < Math.abs(bestErr)) {
          best = l;
          bestErr = err;
        }
      }
    }

    int idx = this.lineAt(beatPos);
    if (idx >= 0 && !this.lines.get(idx).partner) {
      List<String> heard = this.lines.get(idx).heard;
      if (heard.isEmpty() || !heard.get(heard.size() - 1).equals(w)) {
        heard.add(w);
      }
    }

    if (best == null) {
      return null;
    }

    if (this.freeOrder) {
      best.errorMs = 0.0;
      best.grade = Round.Grade.PERFECT;
      return best;
    }

    best.errorMs = bestErr * this.beat.beatLength() * 1000.0;
    double windowMs = this.window * this.beat.beatLength() * 1000.0;
    double perfect = Math.max(0.3 * windowMs, 70.0);
    double good = Math.max(0.6 * windowMs, perfect);
    double abs = Math.abs(best.errorMs);
    best.grade =
        abs <= perfect ? Round.Grade.PERFECT : (abs <= good ? Round.Grade.GOOD : Round.Grade.OK);
    capByVoice(best);
    return best;
  }

  public static void capByVoice(Round.Line l) {
    if (l.frames > 0 && l.fill() < 0.25F && l.grade.ordinal() < Round.Grade.OK.ordinal()) {
      l.grade = Round.Grade.OK;
    }
  }

  public static int degrees(double accuracy) {
    return (int) Math.round(30.0 - 90.0 * accuracy);
  }

  public static float chill(double accuracy) {
    double a = Math.min(1.0, Math.max(0.0, accuracy));
    return degrees(a) > -35 ? -1.0F : (float) Math.max(0.0, (-35.0 - (30.0 - 90.0 * a)) / 16.0);
  }

  public void onVoice(double time, boolean voiced) {
    int idx = this.lineAt(this.beat.beatAt(time));
    if (idx >= 0 && !this.lines.get(idx).partner) {
      Round.Line l = this.lines.get(idx);
      l.frames++;
      if (voiced) {
        l.voiced++;
      }
    }
  }

  public void expire(double time) {
    if (this.freeOrder) {
      return;
    }
    double beatPos = this.beat.beatAt(time - 1.2);

    for (Round.Line l : this.lines) {
      if (!l.partner && l.grade == Round.Grade.NONE && beatPos > l.targetBeat + this.window) {
        l.grade = Round.Grade.MISS;
      }
    }
  }

  public void missRemaining() {
    for (Round.Line l : this.lines) {
      if (!l.partner && l.grade == Round.Grade.NONE) {
        l.grade = Round.Grade.MISS;
      }
    }
  }

  public boolean done() {
    for (Round.Line l : this.lines) {
      if (!l.partner && l.grade == Round.Grade.NONE) {
        return false;
      }
    }

    return true;
  }

  public double accuracy() {
    double sum = 0.0;
    int n = 0;

    for (Round.Line l : this.lines) {
      if (!l.partner) {
        sum += l.grade.value;
        n++;
      }
    }

    return n == 0 ? 0.0 : sum / n;
  }

  public double gradedAccuracy() {
    double sum = 0.0;
    int n = 0;

    for (Round.Line l : this.lines) {
      if (l.grade != Round.Grade.NONE) {
        sum += l.grade.value;
        n++;
      }
    }

    return n == 0 ? 0.0 / 0.0 : sum / n;
  }

  public int score() {
    int s = 0;
    int streak = 0;

    for (Round.Line l : this.lines) {
      if (!l.partner) {
        int base =
            switch (l.grade) {
              case PERFECT -> 300;
              case GOOD -> 200;
              case OK -> 100;
              default -> 0;
            };
        if (base == 0) {
          streak = 0;
        } else {
          s += base * Math.min(++streak, 4) + Math.round(l.fill() * 100.0F);
        }
      }
    }

    return s;
  }

  public enum Grade {
    NONE(0.0),
    PERFECT(1.0),
    GOOD(0.8),
    OK(0.5),
    MISS(0.0);

    public final double value;

    Grade(double value) {
      this.value = value;
    }
  }

  public static final class Line {
    public final String word;
    final String key;
    public final double startBeat;
    public final double targetBeat;
    public Round.Grade grade = Round.Grade.NONE;
    public double errorMs = 0.0 / 0.0;
    public int voiced;
    public int frames;
    public final List<String> heard = new ArrayList<>();
    public boolean partner;

    Line(String word, double startBeat, double targetBeat) {
      this.word = word;
      this.key = RhymeBank.norm(word);
      this.startBeat = startBeat;
      this.targetBeat = targetBeat;
    }

    public float fill() {
      return this.frames == 0 ? 0.0F : (float) this.voiced / this.frames;
    }
  }
}
