package com.freestyle.mod.battle;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public record BattlePlan(
    int id,
    int mobEntity,
    String mobType,
    Component mobName,
    String mobAlias,
    String mobLang,
    String intro,
    int tier,
    int challenge,
    int challengeMax,
    int stage,
    String beatId,
    float window,
    float threshold,
    String verseKey,
    List<Integer> verseNumbers,
    List<List<String>> verses,
    List<List<String>> words,
    int loyalty,
    String lang,
    int pvp,
    int judge,
    BattlePlan.Alt alt,
    BattlePlan.Duo duo) {
  public static final int DUO_BLOCK = 4;
  public static final int DUO_MIN_LINES = 8;
  public static final int PVP_FIRST = 1;
  public static final int PVP_SECOND = 2;
  public static final int JUDGE_NONE = 0;
  public static final int JUDGE_FAST = 1;
  public static final int JUDGE_ACCURATE = 2;

  public static int judgeCode(String mode) {
    return "fast".equals(mode) ? 1 : ("accurate".equals(mode) ? 2 : 0);
  }

  public boolean ai() {
    return this.judge != 0;
  }

  public String judgeMode() {
    return this.judge == 1 ? "fast" : (this.judge == 2 ? "accurate" : "rhythm");
  }

  public boolean isPvp() {
    return this.pvp != 0;
  }

  public boolean isDuo() {
    return this.duo.seat() != 0;
  }

  public static boolean byFirst(int i) {
    return i / 4 % 2 == 0;
  }

  public boolean mine(int i) {
    return !this.isDuo() || byFirst(i) == (this.duo.seat() == 1);
  }

  public static String split(int lines) {
    StringBuilder sb = new StringBuilder();

    for (int i = 0; i < lines; i += 4) {
      sb.append(sb.length() == 0 ? "" : ",").append(Math.min(4, lines - i));
    }

    return sb.toString();
  }

  public BattlePlan withDuo(BattlePlan.Duo d, int loyalty) {
    return new BattlePlan(
        this.id,
        this.mobEntity,
        this.mobType,
        this.mobName,
        this.mobAlias,
        this.mobLang,
        this.intro,
        this.tier,
        this.challenge,
        this.challengeMax,
        this.stage,
        this.beatId,
        this.window,
        this.threshold,
        this.verseKey,
        this.verseNumbers,
        this.verses,
        this.words,
        loyalty,
        this.lang,
        this.pvp,
        this.judge,
        this.alt,
        d);
  }

  public BattlePlan withDuo(
      BattlePlan.Duo d, int loyalty, String lang, List<List<String>> words, BattlePlan.Alt alt) {
    return new BattlePlan(
        this.id,
        this.mobEntity,
        this.mobType,
        this.mobName,
        this.mobAlias,
        this.mobLang,
        this.intro,
        this.tier,
        this.challenge,
        this.challengeMax,
        this.stage,
        this.beatId,
        this.window,
        this.threshold,
        this.verseKey,
        this.verseNumbers,
        this.verses,
        words,
        loyalty,
        lang,
        this.pvp,
        this.judge,
        alt,
        d);
  }

  public boolean playerFirst() {
    return this.pvp == 1;
  }

  public int rounds() {
    return this.verses.size();
  }

  public int playerLines() {
    return this.words.isEmpty() ? 0 : this.words.get(0).size();
  }

  public int rivalLines() {
    if (IeltsBank.isIelts(this)) {
      return 1;
    }
    return this.isPvp() && !this.verses.isEmpty() ? this.verses.get(0).size() : 4;
  }

  public int countIn(int bpl) {
    return IeltsBank.isIelts(this) ? 1 : 2 * bpl;
  }

  public int roundStart(int round, int bpl) {
    return this.countIn(bpl) + round * (this.rivalLines() + this.playerLines()) * bpl;
  }

  public int mobStart(int round, int bpl) {
    return this.roundStart(round, bpl) + (this.playerFirst() ? this.playerLines() * bpl : 0);
  }

  public int playerStart(int round, int bpl) {
    return this.roundStart(round, bpl) + (this.playerFirst() ? 0 : this.rivalLines() * bpl);
  }

  public int endBeat(int bpl) {
    return this.roundStart(this.rounds(), bpl);
  }

  public void write(FriendlyByteBuf buf) {
    buf.writeVarInt(this.id);
    buf.writeVarInt(this.mobEntity);
    buf.writeUtf(this.mobType);
    buf.writeComponent(this.mobName);
    buf.writeUtf(this.mobAlias);
    buf.writeUtf(this.mobLang);
    buf.writeUtf(this.intro);
    buf.writeVarInt(this.tier);
    buf.writeVarInt(this.challenge);
    buf.writeVarInt(this.challengeMax);
    buf.writeVarInt(this.stage);
    buf.writeUtf(this.beatId);
    buf.writeFloat(this.window);
    buf.writeFloat(this.threshold);
    buf.writeUtf(this.verseKey);
    buf.writeCollection(this.verseNumbers, FriendlyByteBuf::writeVarInt);
    buf.writeCollection(this.verses, (b, v) -> b.writeCollection(v, FriendlyByteBuf::writeUtf));
    buf.writeCollection(this.words, (b, v) -> b.writeCollection(v, FriendlyByteBuf::writeUtf));
    buf.writeVarInt(this.loyalty);
    buf.writeUtf(this.lang);
    buf.writeByte(this.pvp);
    buf.writeByte(this.judge);
    buf.writeUtf(this.alt.lang);
    buf.writeUtf(this.alt.mobAlias);
    buf.writeUtf(this.alt.mobLang);
    buf.writeCollection(this.alt.verses, (b, v) -> b.writeCollection(v, FriendlyByteBuf::writeUtf));
    buf.writeCollection(this.alt.words, (b, v) -> b.writeCollection(v, FriendlyByteBuf::writeUtf));
    buf.writeByte(this.duo.seat());
    buf.writeUtf(this.duo.partner());
    buf.writeVarInt(this.duo.partnerEntity());
  }

  public static BattlePlan read(FriendlyByteBuf buf) {
    return new BattlePlan(
        buf.readVarInt(),
        buf.readVarInt(),
        buf.readUtf(),
        buf.readComponent(),
        buf.readUtf(),
        buf.readUtf(),
        buf.readUtf(),
        buf.readVarInt(),
        buf.readVarInt(),
        buf.readVarInt(),
        buf.readVarInt(),
        buf.readUtf(),
        buf.readFloat(),
        buf.readFloat(),
        buf.readUtf(),
        buf.readList(FriendlyByteBuf::readVarInt),
        buf.readList(b -> b.readList(FriendlyByteBuf::readUtf)),
        buf.readList(b -> b.readList(FriendlyByteBuf::readUtf)),
        buf.readVarInt(),
        buf.readUtf(),
        buf.readByte(),
        buf.readByte(),
        new BattlePlan.Alt(
            buf.readUtf(),
            buf.readUtf(),
            buf.readUtf(),
            buf.readList(b -> b.readList(FriendlyByteBuf::readUtf)),
            buf.readList(b -> b.readList(FriendlyByteBuf::readUtf))),
        new BattlePlan.Duo(buf.readByte(), buf.readUtf(), buf.readVarInt()));
  }

  public int rhymeBlock(int round, int line) {
    int perRound = (this.playerLines() + 4 - 1) / 4;
    return round * perRound + line / 4;
  }

  public boolean showAlt() {
    return Layer.alt(this.alt.lang);
  }

  public String shownAlias() {
    return this.showAlt() ? this.alt.mobAlias : this.mobAlias;
  }

  public String shownMobLang() {
    return this.showAlt() ? this.alt.mobLang : this.mobLang;
  }

  public Component aliasComponent() {
    if (this.mobAlias.isEmpty() && this.alt.mobAlias.isEmpty()) {
      return this.mobName;
    }

    if (this.alt.lang.isEmpty()) {
      return Component.literal(this.mobAlias);
    }

    Component main =
        (Component) (this.mobAlias.isEmpty() ? this.mobName : Component.literal(this.mobAlias));
    Component other =
        (Component)
            (this.alt.mobAlias.isEmpty() ? this.mobName : Component.literal(this.alt.mobAlias));
    return "ru".equals(this.lang) ? Layer.dual(main, other) : Layer.dual(other, main);
  }

  public Component mobTitleCounted() {
    String count = this.challengeMax > 1 ? " " + this.challenge + "/" + this.challengeMax : "";
    return this.mobAlias.isEmpty()
        ? this.mobName.copy().append(count)
        : Component.literal(this.mobAlias + " (").append(this.mobName).append(count + ")");
  }

  public Component mobTitle() {
    return (Component)
        (this.mobAlias.isEmpty() && this.alt.mobAlias.isEmpty()
            ? this.mobName
            : Component.empty()
                .append(this.aliasComponent())
                .append(" (")
                .append(this.mobName)
                .append(")"));
  }

  public record Alt(
      String lang,
      String mobAlias,
      String mobLang,
      List<List<String>> verses,
      List<List<String>> words) {
    public static final BattlePlan.Alt NONE = new BattlePlan.Alt("", "", "", List.of(), List.of());
  }

  public record Duo(int seat, String partner, int partnerEntity) {
    public static final BattlePlan.Duo NONE = new BattlePlan.Duo(0, "", -1);
  }
}
