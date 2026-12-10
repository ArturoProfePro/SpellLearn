package com.freestyle.mod.battle;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

public record PvpResult(
    PvpResult.Side a,
    PvpResult.Side b,
    boolean aWon,
    String comment,
    String bestLine,
    String commentAlt,
    String lang) {
  public PvpResult.Side mine(boolean iAmA) {
    return iAmA ? this.a : this.b;
  }

  public PvpResult.Side rival(boolean iAmA) {
    return iAmA ? this.b : this.a;
  }

  public void write(FriendlyByteBuf buf) {
    this.a.write(buf);
    this.b.write(buf);
    buf.writeBoolean(this.aWon);
    buf.writeUtf(cut(this.comment, 400), 400);
    buf.writeUtf(cut(this.bestLine, 240), 240);
    buf.writeUtf(cut(this.commentAlt, 400), 400);
    buf.writeUtf(this.lang, 8);
  }

  public static PvpResult read(FriendlyByteBuf buf) {
    return new PvpResult(
        PvpResult.Side.read(buf),
        PvpResult.Side.read(buf),
        buf.readBoolean(),
        buf.readUtf(400),
        buf.readUtf(240),
        buf.readUtf(400),
        buf.readUtf(8));
  }

  public String commentFor(String lang) {
    return !lang.equals(this.lang) && !this.commentAlt.isEmpty() ? this.commentAlt : this.comment;
  }

  public String commentOther(String lang) {
    return !lang.equals(this.lang) && !this.commentAlt.isEmpty() ? this.comment : this.commentAlt;
  }

  private static String cut(String s, int max) {
    return s == null ? "" : (s.length() > max ? s.substring(0, max) : s);
  }

  public record Line(String said, boolean hit, int fit) {}

  public record Side(String transcript, int score, int coherence, List<PvpResult.Line> lines) {
    void write(FriendlyByteBuf buf) {
      buf.writeUtf(PvpResult.cut(this.transcript, 1200), 1200);
      buf.writeVarInt(this.score);
      buf.writeVarInt(this.coherence + 1);
      List<PvpResult.Line> ls = this.lines.size() > 16 ? this.lines.subList(0, 16) : this.lines;
      buf.writeCollection(
          ls,
          (bb, l) -> {
            bb.writeUtf(PvpResult.cut(l.said, 240), 240);
            bb.writeBoolean(l.hit);
            bb.writeVarInt(l.fit + 1);
          });
    }

    static PvpResult.Side read(FriendlyByteBuf buf) {
      String t = buf.readUtf(1200);
      int score = buf.readVarInt();
      int coherence = buf.readVarInt() - 1;
      List<PvpResult.Line> ls =
          (List<PvpResult.Line>)
              buf.readCollection(
                  ArrayList::new,
                  bb -> new PvpResult.Line(bb.readUtf(240), bb.readBoolean(), bb.readVarInt() - 1));
      return new PvpResult.Side(t, score, coherence, ls);
    }

    public int hits() {
      return (int) this.lines.stream().filter(PvpResult.Line::hit).count();
    }
  }
}
