package com.freestyle.mod.client;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.JudgeFail;
import com.freestyle.mod.battle.Layer;
import com.freestyle.mod.battle.Round;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

public final class TabletScreen extends Screen {
  private static final int GOLD = 16766554;
  private static final int MOB = 16751164;
  private static final int PLAYER = 7268095;
  private static final int ICE = 12448767;
  private static final int HEAT = 16747088;
  private static final int TEXT = 15264498;
  private static final int DIM = 10133684;
  private static final int CELL = -14934486;
  private static final int CELL_ON = -13946810;
  private static final int ACCENT = -10662;
  private static final int BODY_W = 500;
  private static final int BEZEL_X = 12;
  private static final int BEZEL_TOP = 20;
  private static final int BEZEL_BOT = 16;
  private static final int HEADER_H = 16;
  private static final int ROW_H = 28;
  private static final int INK = 1381660;
  private List<BattleLog.Entry> entries = List.of();
  private int selected;
  private int listScroll;
  private int cardScroll;
  private List<TabletScreen.Row> rows = new ArrayList<>();
  private int contentH;
  private final Map<String, List<TabletScreen.Row>> rowsByLang = new HashMap<>();
  private String rowsLang = "";

  private TabletScreen() {
    super(Component.translatableWithFallback("key.freestyle.tablet", "История экзаменов IELTS"));
  }

  public static void open() {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player != null) {
      if (Session.inBattle() && Session.current().phase != Session.Phase.RESULT) {
        Notices.add(
            Component.translatableWithFallback(
                "freestyle.tablet.busy", "Журнал откроется после экзамена"),
            16766554);
      } else {
        mc.setScreen(new TabletScreen());
        FreestyleMod.LOGGER.info("Tablet open battles={}", BattleLog.entries().size());
      }
    }
  }

  protected void init() {
    this.entries = BattleLog.entries();
    this.selected = Mth.clamp(this.selected, 0, Math.max(0, this.entries.size() - 1));
    this.rebuild();
  }

  public boolean isPauseScreen() {
    return true;
  }

  private int bodyW() {
    return Math.min(500, this.width - 16);
  }

  private int bodyH() {
    return Math.min(this.height - 12, 330);
  }

  private int bodyX() {
    return (this.width - this.bodyW()) / 2;
  }

  private int bodyY() {
    return (this.height - this.bodyH()) / 2;
  }

  private int glassX() {
    return this.bodyX() + 12;
  }

  private int glassW() {
    return this.bodyW() - 24;
  }

  private int glassTop() {
    return this.bodyY() + 20;
  }

  private int glassBottom() {
    return this.bodyY() + this.bodyH() - 16;
  }

  private int listX() {
    return this.glassX() + 3;
  }

  private int listW() {
    return Math.min(150, this.glassW() * 34 / 100);
  }

  private int viewTop() {
    return this.glassTop() + 16 + 2;
  }

  private int viewBottom() {
    return this.glassBottom() - 3;
  }

  private int cardX() {
    return this.listX() + this.listW() + 5;
  }

  private int cardW() {
    return this.glassX() + this.glassW() - 3 - this.cardX();
  }

  public boolean keyPressed(int key, int scan, int mods) {
    if (ClientEvents.TABLET.matches(key, scan)) {
      this.onClose();
      return true;
    } else if (!this.entries.isEmpty() && (key == 264 || key == 265)) {
      this.select(this.selected + (key == 264 ? 1 : -1));
      return true;
    } else {
      return super.keyPressed(key, scan, mods);
    }
  }

  public boolean mouseClicked(double mx, double my, int button) {
    if (mx >= this.listX()
        && mx < this.listX() + this.listW()
        && my >= this.viewTop()
        && my < this.viewBottom()) {
      int i = (int) ((my - this.viewTop() + this.listScroll) / 28.0);
      if (i >= 0 && i < this.entries.size()) {
        this.select(i);
      }

      return true;
    } else {
      return super.mouseClicked(mx, my, button);
    }
  }

  public boolean mouseScrolled(double mx, double my, double delta) {
    if (mx < this.cardX()) {
      int max = Math.max(0, this.entries.size() * 28 - (this.viewBottom() - this.viewTop()));
      this.listScroll = Mth.clamp(this.listScroll - (int) (delta * 28.0), 0, max);
    } else {
      this.cardScroll = Mth.clamp(this.cardScroll - (int) (delta * 20.0), 0, this.cardMax());
    }

    return true;
  }

  private void select(int i) {
    this.selected = Mth.clamp(i, 0, this.entries.size() - 1);
    this.cardScroll = 0;
    int view = this.viewBottom() - this.viewTop();
    if (this.selected * 28 < this.listScroll) {
      this.listScroll = this.selected * 28;
    }

    if ((this.selected + 1) * 28 > this.listScroll + view) {
      this.listScroll = (this.selected + 1) * 28 - view;
    }

    this.rebuild();
  }

  private int cardMax() {
    return Math.max(0, this.contentH - (this.viewBottom() - this.viewTop()) + 6);
  }

  public void render(GuiGraphics g, int mx, int my, float partial) {
    this.rowsFor(Layer.now());
    this.renderBackground(g);
    g.fillGradient(0, 0, this.width, this.height, -1073081312, -536870912);
    this.drawBody(g);
    int gx = this.glassX();
    int gw = this.glassW();
    int top = this.glassTop();
    g.drawString(
        this.font,
        Component.translatableWithFallback("freestyle.tablet.title", "ИСТОРИЯ ЭКЗАМЕНОВ IELTS"),
        gx + 5,
        top + 5,
        16766554,
        false);
    Component who =
        Component.literal(ShowHud.alias())
            .withStyle(s -> s.withColor(7268095))
            .append(Component.literal(" · ").withStyle(ChatFormatting.GRAY))
            .append(
                Component.translatableWithFallback(
                        "freestyle.tablet.count",
                        "экзаменов: %s",
                        new Object[] {this.entries.size()})
                    .withStyle(s -> s.withColor(10133684)));
    int wx = gx + gw - 5 - this.font.width(who);
    g.drawString(this.font, who, wx, top + 5, 16777215, false);
    if (ClientBattle.loyaltyNow != 0) {
      String loy = "LOYALTY " + ShowHud.signed(ClientBattle.loyaltyNow);
      int lw = this.font.width(loy) + 8;
      g.fill(
          wx - 6 - lw,
          top + 3,
          wx - 6,
          top + 14,
          0xFF000000 | ShowHud.loyaltyColor(ClientBattle.loyaltyNow));
      g.drawString(this.font, loy, wx - 6 - lw + 4, top + 5, 1381660, false);
    }
    g.fill(gx + 3, top + 16, gx + gw - 3, top + 16 + 1, 1090519039);
    this.renderList(g, mx, my);
    this.renderCard(g);
  }

  private void renderList(GuiGraphics g, int mx, int my) {
    int x = this.listX();
    int w = this.listW();
    int top = this.viewTop();
    int bottom = this.viewBottom();
    g.fill(x, top, x + w, bottom, -15986922);
    g.enableScissor(x, top, x + w, bottom);

    for (int i = 0; i < this.entries.size(); i++) {
      int y = top + i * 28 - this.listScroll;
      if (y + 28 >= top && y <= bottom) {
        BattleLog.Entry e = this.entries.get(i);
        boolean hover =
            mx >= x && mx < x + w && my >= Math.max(y, top) && my < Math.min(y + 28, bottom);
        int bg = i == this.selected ? -13946810 : (hover ? -14539462 : -15460833);
        g.fill(x + 1, y + 1, x + w - 1, y + 28 - 1, bg);
        if (i == this.selected) {
          outline(g, x + 1, y + 1, x + w - 1, y + 28 - 1, -10662);
        }

        boolean draw = e.ai && !e.judge.equals("ok");
        g.fill(
            x + 1,
            y + 1,
            x + 4,
            y + 28 - 1,
            0xFF000000 | (draw ? 10133684 : (e.won ? 12448767 : 16747088)));
        int d = Round.degrees(e.total);
        String deg = draw ? "—" : ShowHud.deg(d);
        int dw = this.font.width(deg);
        g.drawString(
            this.font, deg, x + w - 5 - dw, y + 5, draw ? 10133684 : ShowHud.degColor(d), false);
        String name = alias(e);
        g.drawString(this.font, this.clip(name, w - 16 - dw), x + 8, y + 5, 16751164, false);
        String sub =
            e.pvp
                ? "PVP · " + e.mobName
                : mobName(e) + (e.challengeMax > 1 ? " " + e.challenge + "/" + e.challengeMax : "");
        g.drawString(this.font, this.clip(sub, w - 12), x + 8, y + 16, 10133684, false);
      }
    }

    g.disableScissor();
    if (this.entries.isEmpty()) {
      Component c = Component.translatableWithFallback("freestyle.tablet.list_empty", "пусто");
      g.drawString(this.font, c, x + w / 2 - this.font.width(c) / 2, top + 8, 10133684, false);
    }
  }

  private void renderCard(GuiGraphics g) {
    int x = this.cardX();
    int w = this.cardW();
    int top = this.viewTop();
    int bottom = this.viewBottom();
    g.fill(x, top, x + w, bottom, -15723488);
    g.enableScissor(x, top, x + w, bottom);
    int y = top + 4 - this.cardScroll;

    for (TabletScreen.Row r : this.rows) {
      if (y + r.h >= top && y <= bottom) {
        r.draw.draw(g, x + 6, y, w - 14);
      }

      y += r.h;
    }

    g.disableScissor();
    int max = this.cardMax();
    if (max > 0) {
      int track = bottom - top;
      int barH = Math.max(14, track * track / Math.max(1, this.contentH + 6));
      int barY = top + (track - barH) * this.cardScroll / max;
      g.fill(x + w - 4, top, x + w - 1, bottom, 587202559);
      g.fill(x + w - 4, barY, x + w - 1, barY + barH, -10662);
    }
  }

  private void drawBody(GuiGraphics g) {
    int bx = this.bodyX();
    int by = this.bodyY();
    int bw = this.bodyW();
    int bh = this.bodyH();
    roundRect(g, bx - 1, by - 1, bw + 2, bh + 2, 6, -16447734);
    roundRect(g, bx, by, bw, bh, 5, -14670804);
    roundRect(g, bx + 1, by + 1, bw - 2, 2, 2, -13025205);
    int camX = bx + bw / 2;
    int camY = by + 10 - 1;
    g.fill(camX - 2, camY - 2, camX + 2, camY + 2, -16118768);
    g.fill(camX - 1, camY - 1, camX + 1, camY + 1, -14009782);
    int btnW = 26;
    int hbX = bx + (bw - btnW) / 2;
    int hbY = by + bh - 8 - 3;
    g.fill(hbX, hbY, hbX + btnW, hbY + 4, -15460579);
    outline(g, hbX, hbY, hbX + btnW, hbY + 4, -13025205);
    Component brand =
        Component.translatableWithFallback("key.categories.freestyle", "IELTS Exam Mod");
    g.pose().pushPose();
    g.pose().translate(bx + 12, hbY - 1, 0.0F);
    g.pose().scale(0.75F, 0.75F, 1.0F);
    g.drawString(this.font, brand.getString().toUpperCase(Locale.ROOT), 0, 0, -10854288, false);
    g.pose().popPose();
    g.fillGradient(
        this.glassX(),
        this.glassTop(),
        this.glassX() + this.glassW(),
        this.glassBottom(),
        -15920616,
        -16118253);
    outline(
        g,
        this.glassX() - 1,
        this.glassTop() - 1,
        this.glassX() + this.glassW() + 1,
        this.glassBottom() + 1,
        1442829914);
  }

  private void rebuild() {
    this.rowsByLang.clear();
    this.rowsLang = "";
    this.rowsFor(Layer.now());
    this.cardScroll = Mth.clamp(this.cardScroll, 0, this.cardMax());
  }

  private void rowsFor(String lang) {
    if (!lang.equals(this.rowsLang)) {
      this.rowsLang = lang;
      List<TabletScreen.Row> ready = this.rowsByLang.get(lang);
      if (ready != null) {
        this.rows = ready;
      } else {
        this.rows = new ArrayList<>();
        this.fill();
        this.rowsByLang.put(lang, this.rows);
      }

      this.contentH = 0;

      for (TabletScreen.Row r : this.rows) {
        this.contentH = this.contentH + r.h;
      }
    }
  }

  private void fill() {
    int w = this.cardW() - 14;
    if (this.entries.isEmpty()) {
      this.gap(20);
      this.text(
          Component.translatableWithFallback(
              "freestyle.tablet.empty",
              "В этом мире ещё не было экзаменов. Ударь моба — начнётся IELTS тест, а разбор появится здесь."),
          15264498,
          1.2F,
          w,
          true);
    } else {
      this.build(this.entries.get(this.selected), w);
    }
  }

  private void build(BattleLog.Entry e, int w) {
    boolean judged = e.ai || e.judge.equals("ok");
    boolean draw = e.ai && !e.judge.equals("ok");
    Component result =
        draw
            ? Component.translatableWithFallback("freestyle.tablet.draw", "ОТМЕНА")
            : (e.won
                ? Component.translatableWithFallback("freestyle.tablet.win", "СДАНО")
                : Component.translatableWithFallback("freestyle.tablet.lose", "НЕ СДАНО"));
    this.rows.add(
        new TabletScreen.Row(
            22,
            (g, x, y, ww) ->
                this.scaled(
                    g, result, x, y + 2, 2.0F, draw ? 15264498 : (e.won ? 12448767 : 16747088))));
    MutableComponent vs = Component.literal(e.player).withStyle(s -> s.withColor(7268095));
    if (e.partner != null && !e.partner.isEmpty()) {
      vs.append(Component.literal(" + " + e.partner).withStyle(s -> s.withColor(7268095)));
    }

    vs.append(Component.literal("  VS  ").withStyle(ChatFormatting.WHITE))
        .append(Component.literal(alias(e)).withStyle(s -> s.withColor(16751164)));
    this.text(vs, 16777215, 1.0F, w, false);
    MutableComponent info =
        e.pvp
            ? Component.translatableWithFallback("freestyle.tablet.pvp", "Баттл игроков")
                .append(" · " + e.mobName)
            : BattleHud.tierName(e.tier).copy();
    if (e.stage > 0) {
      info.append(" · ")
          .append(
              e.stage == 1
                  ? Component.translatableWithFallback("freestyle.hud.stage1", "ЗЛОЙ")
                  : Component.translatableWithFallback("freestyle.hud.stage2", "В ЯРОСТИ"));
    }

    this.text(info, 10133684, 1.0F, w, false);
    this.gap(5);
    float mob = e.mobAccuracy >= 0.0F ? e.mobAccuracy : e.threshold;
    Component evaluator =
        judged
            ? Component.translatableWithFallback("freestyle.tablet.judge", "СУДЬЯ")
            : Component.translatableWithFallback("freestyle.tablet.rhythm", "РИТМ");
    this.rows.add(
        new TabletScreen.Row(
            40,
            (g, x, y, ww) -> {
              int cw = (ww - 8) / 3;
              String rival = e.pvp ? alias(e) : mobName(e).toUpperCase(Locale.ROOT);
              this.tempPlate(
                  g,
                  Component.literal(rival),
                  16751164,
                  draw ? null : Round.degrees(mob),
                  !draw && !e.won,
                  x,
                  y,
                  cw);
              this.tugPlate(
                  g,
                  evaluator,
                  draw ? 0.0F / 0.0F : e.total - mob,
                  e.won,
                  x + cw + 4,
                  y,
                  ww - 2 * cw - 8);
              this.tempPlate(
                  g,
                  Component.literal(e.player),
                  7268095,
                  draw ? null : Round.degrees(e.total),
                  !draw && e.won,
                  x + ww - cw,
                  y,
                  cw);
            }));
    if (draw) {
      this.text(
          Component.translatableWithFallback(
              "freestyle.hud.card.no_contest", "Судья не ответил — ничья"),
          16747088,
          1.0F,
          w,
          false);
      if (e.judgeError != null && !e.judgeError.isEmpty()) {
        this.text(
            Component.translatableWithFallback(
                "freestyle.hud.card.why",
                "Причина: %s",
                new Object[] {JudgeFail.reason(e.judgeError)}),
            10133684,
            1.0F,
            w,
            false);
      }
    }

    if (e.judge.equals("ok")) {
      this.header(
          Component.translatableWithFallback("freestyle.tablet.judge_says", "СУДЬЯ ГОВОРИТ"));
      String comment = alt(e) && !e.commentAlt.isEmpty() ? e.commentAlt : e.comment;
      this.text(
          Component.literal(comment.isEmpty() ? "…" : "«" + comment + "»"),
          16777215,
          1.25F,
          w,
          false);
    }

    boolean duo = e.partner != null && !e.partner.isEmpty();
    this.header(
        duo
            ? Component.translatableWithFallback("freestyle.tablet.team_lines", "СТРОКИ КОМАНДЫ")
            : Component.translatableWithFallback("freestyle.tablet.lines", "ТВОИ СТРОКИ"));
    int per = Math.max(1, e.verses.isEmpty() ? e.lines.size() : e.lines.size() / e.verses.size());

    for (int i = 0; i < e.lines.size(); i++) {
      if (e.verses.size() > 1 && i % per == 0) {
        this.text(
            Component.translatableWithFallback(
                "freestyle.tablet.round", "Раунд %s", new Object[] {i / per + 1}),
            10133684,
            1.0F,
            w,
            false);
      }

      this.playerLine(i + 1, e.lines.get(i), e.ai, alt(e), w);
    }

    if (e.pvp) {
      this.header(
          Component.translatableWithFallback("freestyle.tablet.rival_lines", "СТРОКИ СОПЕРНИКА"));

      for (int i = 0; i < e.rivalLines.size(); i++) {
        this.playerLine(i + 1, e.rivalLines.get(i), true, alt(e), w);
      }

      this.gap(6);
    } else {
      this.header(Component.translatableWithFallback("freestyle.tablet.verse", "КУПЛЕТ МОБА"));
      List<List<String>> verses =
          alt(e) && e.versesAlt.size() == e.verses.size() ? e.versesAlt : e.verses;

      for (int r = 0; r < verses.size(); r++) {
        if (verses.size() > 1) {
          this.text(
              Component.translatableWithFallback(
                  "freestyle.tablet.round", "Раунд %s", new Object[] {r + 1}),
              10133684,
              1.0F,
              w,
              false);
        }

        for (String l : verses.get(r)) {
          this.text(Component.literal(l), 16769224, 1.0F, w, false);
        }
      }

      if (e.loyaltyFrom != null && e.loyaltyTo != null) {
        int from = e.loyaltyFrom;
        int to = e.loyaltyTo;
        this.gap(8);
        String t = "LOYALTY " + ShowHud.signed(to - from);
        this.rows.add(
            new TabletScreen.Row(
                14,
                (g, x, y, ww) -> {
                  int bw = this.font.width(t) + 10;
                  g.fill(x, y, x + bw, y + 13, 0xFF000000 | ShowHud.loyaltyColor(to - from));
                  g.drawString(this.font, t, x + 5, y + 3, 1381660, false);
                }));
      }

      this.gap(6);
    }
  }

  private static boolean alt(BattleLog.Entry e) {
    return Layer.alt(e.altLang);
  }

  private static String mobName(BattleLog.Entry e) {
    if (!e.pvp) {
      ResourceLocation id = ResourceLocation.tryParse(e.mobType);
      EntityType<?> type =
          id == null ? null : (EntityType) ForgeRegistries.ENTITY_TYPES.getValue(id);
      if (type != null && id.equals(ForgeRegistries.ENTITY_TYPES.getKey(type))) {
        return type.getDescription().getString();
      }
    }

    return e.mobName;
  }

  private static String alias(BattleLog.Entry e) {
    String a = alt(e) ? e.mobAliasAlt : e.mobAlias;
    return a.isEmpty() ? mobName(e) : a;
  }

  private void playerLine(int n, BattleLog.Line l, boolean ai, boolean alt, int w) {
    boolean byJudge = !l.said.isEmpty() || l.fit >= 0;
    Integer deg = null;
    MutableComponent text = Component.literal(n + ". ").withStyle(ChatFormatting.GRAY);
    if (byJudge) {
      if (l.fit >= 0) {
        deg = Round.degrees(l.fit / 100.0);
      }

      text.append(
          l.said.isBlank()
              ? Component.translatableWithFallback("freestyle.tablet.silence", "— тишина —")
                  .withStyle(s -> s.withColor(10133684))
              : Component.literal("«" + l.said + "»").withStyle(s -> s.withColor(15264498)));
    } else {
      Round.Grade grade = Round.Grade.NONE;

      for (Round.Grade gr : Round.Grade.values()) {
        if (!ai && gr.name().equals(l.grade)) {
          grade = gr;
        }
      }

      if (grade != Round.Grade.NONE) {
        deg = Round.degrees(grade.value);
      }

      text.append(
          Component.literal("… " + (alt && !l.wordAlt.isEmpty() ? l.wordAlt : l.word))
              .withStyle(s -> s.withColor(15264498)));
      if (grade == Round.Grade.MISS) {
        text.append(
            Component.literal("  ")
                .append(Component.translatableWithFallback("freestyle.grade.miss", "МИМО"))
                .withStyle(s -> s.withColor(10133684)));
      }
    }

    if (l.by != null && !l.by.isEmpty()) {
      text.append(
          Component.literal("  · ")
              .append(
                  Component.translatableWithFallback(
                      "freestyle.hud.pvp_reads", "читает %s", new Object[] {l.by}))
              .withStyle(s -> s.withColor(10133684)));
    }

    String t = deg == null ? "—" : ShowHud.deg(deg);
    int color = deg == null ? 10133684 : ShowHud.degColor(deg);
    List<FormattedCharSequence> lines = this.font.split(text, w - 44);

    for (int i = 0; i < lines.size(); i++) {
      FormattedCharSequence line = lines.get(i);
      boolean first = i == 0;
      this.rows.add(
          new TabletScreen.Row(
              11,
              (g, x, y, ww) -> {
                g.drawString(this.font, line, x + (first ? 0 : 12), y, 15264498, false);
                if (first) {
                  g.drawString(this.font, t, x + ww - this.font.width(t), y, color, false);
                }
              }));
    }
  }

  private void tempPlate(
      GuiGraphics g,
      Component name,
      int nameColor,
      Integer degrees,
      boolean winner,
      int x,
      int y,
      int w) {
    g.fill(x, y, x + w, y + 38, -14934486);
    if (winner) {
      outline(g, x - 1, y - 1, x + w + 1, y + 39, -10662);
    }

    float ls = Math.min(1.0F, (w - 6.0F) / Math.max(1, this.font.width(name)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 4, 0.0F);
    g.pose().scale(ls, ls, 1.0F);
    g.drawString(this.font, name, -this.font.width(name) / 2, 0, nameColor, false);
    g.pose().popPose();
    String t = degrees == null ? "—" : ShowHud.deg(degrees);
    float sc = Math.min(1.8F, (w - 6.0F) / Math.max(1, this.font.width(t)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 17, 0.0F);
    g.pose().scale(sc, sc, 1.0F);
    g.drawString(
        this.font,
        t,
        -this.font.width(t) / 2,
        0,
        degrees == null ? 10133684 : ShowHud.degColor(degrees),
        false);
    g.pose().popPose();
  }

  private void tugPlate(
      GuiGraphics g, Component label, float lead, boolean won, int x, int y, int w) {
    g.fill(x, y, x + w, y + 38, -13751782);
    float ls = Math.min(1.0F, (w - 6.0F) / Math.max(1, this.font.width(label)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 4, 0.0F);
    g.pose().scale(ls, ls, 1.0F);
    g.drawString(this.font, label, -this.font.width(label) / 2, 0, 16766554, false);
    g.pose().popPose();
    int bx0 = x + 6;
    int bx1 = x + w - 6;
    int by = y + 20;
    if (Float.isNaN(lead)) {
      Component c = Component.translatableWithFallback("freestyle.tablet.no_result", "ничья");
      g.drawString(this.font, c, x + w / 2 - this.font.width(c) / 2, by, 10133684, false);
    } else {
      g.fill(bx0 - 1, by - 1, bx1 + 1, by + 9, -16777216);
      float shift = Mth.clamp(Math.abs(lead) * 1.5F, 0.06F, 0.42F) * (won ? -1 : 1);
      int split = Math.round(Mth.lerp(0.5F + shift, bx0, bx1));
      g.fill(bx0, by, split, by + 8, -26052);
      g.fill(split, by, bx1, by + 8, -9509121);
      int mid = (bx0 + bx1) / 2;
      g.fill(mid, by - 3, mid + 1, by + 11, -1);
      g.fill(split - 1, by - 2, split + 1, by + 10, -16777216);
    }
  }

  private void header(Component c) {
    this.gap(6);
    this.rows.add(
        new TabletScreen.Row(
            14,
            (g, x, y, w) -> {
              g.drawString(this.font, c, x, y + 2, 16766554, false);
              g.fill(x, y + 12, x + w, y + 13, 1442829914);
            }));
    this.gap(2);
  }

  private void text(Component c, int color, float scale, int w, boolean center) {
    for (FormattedCharSequence line : this.font.split(c, (int) (w / scale))) {
      int h = Math.round(10.0F * scale) + 1;
      this.rows.add(
          new TabletScreen.Row(
              h,
              (g, x, y, ww) -> {
                g.pose().pushPose();
                float lx = center ? x + ww / 2.0F - this.font.width(line) * scale / 2.0F : x;
                g.pose().translate(lx, y, 0.0F);
                g.pose().scale(scale, scale, 1.0F);
                g.drawString(this.font, line, 0, 0, color, false);
                g.pose().popPose();
              }));
    }
  }

  private void bar(Component label, int value, int color) {
    this.rows.add(
        new TabletScreen.Row(
            20,
            (g, x, y, ww) -> {
              g.drawString(this.font, label, x, y + 1, 15264498, false);
              int bw = Math.min(160, ww);
              g.fill(x, y + 11, x + bw, y + 16, -14013126);
              g.fill(x, y + 11, x + bw * value / 100, y + 16, 0xFF000000 | color);
            }));
  }

  private void gap(int h) {
    this.rows.add(new TabletScreen.Row(h, (g, x, y, w) -> {}));
  }

  private void scaled(GuiGraphics g, Component c, int x, int y, float scale, int color) {
    g.pose().pushPose();
    g.pose().translate(x, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, c, 0, 0, color, false);
    g.pose().popPose();
  }

  private String clip(String s, int w) {
    return this.font.width(s) <= w
        ? s
        : this.font.plainSubstrByWidth(s, w - this.font.width("…")) + "…";
  }

  private static void outline(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
    g.fill(x0, y0, x1, y0 + 1, color);
    g.fill(x0, y1 - 1, x1, y1, color);
    g.fill(x0, y0, x0 + 1, y1, color);
    g.fill(x1 - 1, y0, x1, y1, color);
  }

  private static void roundRect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
    g.fill(x + r, y, x + w - r, y + h, color);
    g.fill(x, y + r, x + r, y + h - r, color);
    g.fill(x + w - r, y + r, x + w, y + h - r, color);

    for (int i = 0; i < r; i++) {
      int inset = r - i;
      g.fill(x + inset, y + i, x + r, y + i + 1, color);
      g.fill(x + w - r, y + i, x + w - inset, y + i + 1, color);
      g.fill(x + inset, y + h - i - 1, x + r, y + h - i, color);
      g.fill(x + w - r, y + h - i - 1, x + w - inset, y + h - i, color);
    }
  }

  private interface Draw {
    void draw(GuiGraphics var1, int var2, int var3, int var4);
  }

  private record Row(int h, TabletScreen.Draw draw) {}
}
