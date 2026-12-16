package com.spelllearn.mod.client;

import com.spelllearn.mod.battle.IeltsTask1Chart;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Native GuiGraphics renderer for IELTS Writing Task 1 charts, tables, processes, and maps. */
public final class IeltsChartRenderer {
  private static final int BG_CARD = 0xFF0D1422;
  private static final int BORDER_CARD = 0xFF345078;
  private static final int GRID_LINE = 0xFF202D44;
  private static final int AXIS_LINE = 0xFF566B8E;
  private static final int TEXT_TITLE = 0xFF66E3FF;
  private static final int TEXT_SUB = 0xFFB8C6DB;
  private static final int TEXT_DIM = 0xFF7D8BA8;

  private record HoverTip(List<String> lines, int color) {}

  private IeltsChartRenderer() {}

  public static int measureHeight(IeltsTask1Chart.Spec spec, int width, boolean zoomed) {
    if (spec == null) {
      return 0;
    }
    int base =
        switch (spec.kind()) {
          case BAR, LINE -> zoomed ? 280 : 162;
          case HBAR -> 24 + Math.max(1, spec.categories().size()) * (zoomed ? 24 : 16) + 10;
          case PIE -> zoomed ? 250 : 148;
          case MULTI_PIE -> zoomed ? 310 : 196;
          case TABLE -> 26 + (1 + Math.max(1, spec.tableRows().size())) * (zoomed ? 22 : 16) + 8;
          case PROCESS -> zoomed ? 250 : 152;
          case MAP_COMPARE -> zoomed ? 290 : 166;
          case COMPOSITE -> {
            int sum = 22;
            for (int i = 0; i < spec.subCharts().size(); i++) {
              if (i > 0) {
                sum += 6;
              }
              sum += measureHeight(spec.subCharts().get(i), width - 8, zoomed);
            }
            yield sum + 4;
          }
        };
    return base;
  }

  public static void render(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int width,
      int height,
      int mouseX,
      int mouseY,
      boolean zoomed) {
    if (spec == null || width < 60 || height < 40) {
      return;
    }
    g.fill(x, y, x + width, y + height, BG_CARD);
    g.renderOutline(x, y, width, height, zoomed ? 0xFF5AA0E6 : BORDER_CARD);

    String hint = zoomed ? "[ESC / Click to Close]" : "[Zoom]";
    int hintW = font.width(hint);
    int titleMax = Math.max(40, width - hintW - 18);
    String title = clip(font, spec.title(), titleMax);
    g.drawString(font, title, x + 6, y + 5, TEXT_TITLE, true);
    int hintCol = hovered(mouseX, mouseY, x, y, width, 16) ? 0xFFFFD86B : TEXT_DIM;
    g.drawString(font, hint, x + width - hintW - 6, y + 5, hintCol, false);
    g.fill(x + 4, y + 16, x + width - 4, y + 17, 0xFF223350);

    int cx = x + 6;
    int cy = y + 20;
    int cw = width - 12;
    int ch = height - 24;

    HoverTip tip =
        switch (spec.kind()) {
          case BAR -> renderBar(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case HBAR -> renderHBar(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case LINE -> renderLine(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case PIE ->
              renderPie(g, font, spec.pies().get(0), cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case MULTI_PIE -> renderMultiPie(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case TABLE -> renderTable(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case PROCESS -> renderProcess(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case MAP_COMPARE -> renderMaps(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
          case COMPOSITE -> renderComposite(g, font, spec, cx, cy, cw, ch, mouseX, mouseY, zoomed);
        };

    if (tip != null && mouseX >= 0 && mouseY >= 0) {
      drawTooltip(g, font, tip, mouseX, mouseY, x, y, width, height);
    }
  }

  private static HoverTip renderBar(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    int legendH = drawLegend(g, font, spec.series(), x, y, w);
    int yLabelW = font.width(formatNum(spec.yMax()) + spec.unit()) + 6;
    int plotX = x + yLabelW;
    int plotY = y + legendH + 4;
    int plotW = Math.max(40, w - yLabelW - 4);
    int plotH = Math.max(30, h - legendH - 20);
    drawYGrid(g, font, spec.yMax(), spec.yStep(), spec.unit(), x, plotX, plotY, plotW, plotH);

    int cats = spec.categories().size();
    int sc = spec.series().size();
    if (cats == 0 || sc == 0) {
      return null;
    }
    HoverTip tip = null;
    int groupW = Math.max(10, plotW / cats);
    int barGap = zoomed ? 2 : 1;
    int innerPad = Math.max(3, groupW / 7);
    int usable = Math.max(sc * 3, groupW - innerPad * 2);
    int barW = Math.max(2, (usable - barGap * (sc - 1)) / sc);
    int totalBarsW = barW * sc + barGap * (sc - 1);

    for (int c = 0; c < cats; c++) {
      int gx = plotX + c * groupW + (groupW - totalBarsW) / 2;
      for (int sIdx = 0; sIdx < sc; sIdx++) {
        IeltsTask1Chart.Series ser = spec.series().get(sIdx);
        double val = c < ser.values().length ? ser.values()[c] : 0.0;
        int bh = Math.max(1, (int) Math.round((val / Math.max(1.0, spec.yMax())) * plotH));
        int bx = gx + sIdx * (barW + barGap);
        int by = plotY + plotH - bh;
        boolean hit = hovered(mx, my, bx, by, barW, bh);
        int fill = hit ? brighten(ser.color()) : ser.color();
        g.fill(bx, by, bx + barW, plotY + plotH, fill);
        if (bh >= 3) {
          g.fill(bx, by, bx + barW, by + 1, 0x55FFFFFF);
        }
        if (zoomed && barW >= 18) {
          String vs = formatNum(val);
          if (font.width(vs) <= barW + 6) {
            g.drawString(font, vs, bx + (barW - font.width(vs)) / 2, by - 9, TEXT_SUB, false);
          }
        }
        if (hit) {
          tip =
              new HoverTip(
                  List.of(
                      ser.name() + " (" + spec.categories().get(c) + ")",
                      formatNum(val) + spec.unit()),
                  ser.color());
        }
      }
      String catLbl = clip(font, spec.categories().get(c), groupW - 2);
      int lx = plotX + c * groupW + (groupW - font.width(catLbl)) / 2;
      g.drawString(font, catLbl, lx, plotY + plotH + 4, TEXT_SUB, false);
    }
    return tip;
  }

  private static HoverTip renderHBar(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    if (spec.series().isEmpty() || spec.categories().isEmpty()) {
      return null;
    }
    IeltsTask1Chart.Series ser = spec.series().get(0);
    int n = spec.categories().size();
    int rowH = Math.max(12, h / n);
    int labelW = Math.min(82, w / 3);
    int valColW = 30;
    int barMaxW = Math.max(30, w - labelW - valColW - 8);
    HoverTip tip = null;

    for (int i = 0; i < n; i++) {
      int ry = y + i * rowH;
      double val = i < ser.values().length ? ser.values()[i] : 0.0;
      String lbl = clip(font, spec.categories().get(i), labelW - 4);
      g.drawString(font, lbl, x, ry + (rowH - 8) / 2, TEXT_SUB, false);

      int bx = x + labelW;
      int barH = Math.max(6, rowH - (zoomed ? 8 : 5));
      int by = ry + (rowH - barH) / 2;
      int bw = Math.max(2, (int) Math.round((val / Math.max(1.0, spec.yMax())) * barMaxW));
      boolean hit = hovered(mx, my, bx, by, barMaxW, barH);
      g.fill(bx, by, bx + barMaxW, by + barH, 0xFF151E30);
      g.fill(bx, by, bx + bw, by + barH, hit ? brighten(ser.color()) : ser.color());
      String vs = formatNum(val) + spec.unit();
      g.drawString(font, vs, bx + bw + 4, ry + (rowH - 8) / 2, 0xFFFFFFFF, false);
      if (hit) {
        tip = new HoverTip(List.of(spec.categories().get(i) + ": " + vs), ser.color());
      }
    }
    return tip;
  }

  private static HoverTip renderLine(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    int legendH = drawLegend(g, font, spec.series(), x, y, w);
    int yLabelW = font.width(formatNum(spec.yMax()) + spec.unit()) + 6;
    int plotX = x + yLabelW;
    int plotY = y + legendH + 4;
    int plotW = Math.max(40, w - yLabelW - 8);
    int plotH = Math.max(30, h - legendH - 20);
    drawYGrid(g, font, spec.yMax(), spec.yStep(), spec.unit(), x, plotX, plotY, plotW, plotH);

    int cats = spec.categories().size();
    if (cats == 0 || spec.series().isEmpty()) {
      return null;
    }
    int[] xs = new int[cats];
    int padX = Math.max(12, plotW / (cats * 3));
    int spanW = Math.max(20, plotW - padX * 2);
    for (int c = 0; c < cats; c++) {
      xs[c] = cats == 1 ? plotX + plotW / 2 : plotX + padX + c * spanW / (cats - 1);
      g.fill(xs[c], plotY, xs[c] + 1, plotY + plotH, 0x66253552);
      String lbl = clip(font, spec.categories().get(c), Math.max(24, plotW / cats));
      g.drawString(font, lbl, xs[c] - font.width(lbl) / 2, plotY + plotH + 4, TEXT_SUB, false);
    }

    int hoverCol = -1;
    if (hovered(mx, my, plotX - 8, plotY, plotW + 16, plotH)) {
      int bestDist = 20;
      for (int c = 0; c < cats; c++) {
        int d = Math.abs(mx - xs[c]);
        if (d < bestDist) {
          bestDist = d;
          hoverCol = c;
        }
      }
    }
    if (hoverCol >= 0) {
      g.fill(xs[hoverCol], plotY, xs[hoverCol] + 1, plotY + plotH, 0x88FFFFFF);
    }

    for (IeltsTask1Chart.Series ser : spec.series()) {
      int[] ys = new int[cats];
      for (int c = 0; c < cats; c++) {
        double val = c < ser.values().length ? ser.values()[c] : 0.0;
        ys[c] = plotY + plotH - (int) Math.round((val / Math.max(1.0, spec.yMax())) * plotH);
      }
      for (int c = 0; c + 1 < cats; c++) {
        drawThickLine(g, xs[c], ys[c], xs[c + 1], ys[c + 1], ser.color());
      }
      for (int c = 0; c < cats; c++) {
        int r = hoverCol == c ? 3 : 2;
        g.fill(xs[c] - r, ys[c] - r, xs[c] + r + 1, ys[c] + r + 1, ser.color());
        if (zoomed && (c == 0 || c == cats - 1 || hoverCol == c)) {
          String vs = formatNum(c < ser.values().length ? ser.values()[c] : 0.0);
          g.drawString(font, vs, xs[c] + 4, ys[c] - 9, ser.color(), false);
        }
      }
    }

    if (hoverCol >= 0) {
      List<String> lines = new ArrayList<>();
      lines.add(spec.categories().get(hoverCol) + ":");
      for (IeltsTask1Chart.Series ser : spec.series()) {
        double v = hoverCol < ser.values().length ? ser.values()[hoverCol] : 0.0;
        lines.add(ser.name() + ": " + formatNum(v) + spec.unit());
      }
      return new HoverTip(lines, TEXT_TITLE);
    }
    return null;
  }

  private static HoverTip renderPie(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.PieData pie,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    int radius = Math.max(22, Math.min((h - 10) / 2, (w / 3) - 6));
    int cx = x + radius + 8;
    int cy = y + h / 2;
    int hoverSlice = drawPieDisc(g, pie, cx, cy, radius, mx, my);

    int lx = cx + radius + 14;
    int ly = y + 4;
    int lw = Math.max(40, x + w - lx - 4);
    int rowStep = zoomed ? 13 : 10;
    for (int i = 0; i < pie.slices().size(); i++) {
      IeltsTask1Chart.PieSlice sl = pie.slices().get(i);
      if (ly + rowStep > y + h) {
        break;
      }
      boolean active = i == hoverSlice || hovered(mx, my, lx - 2, ly, lw, rowStep);
      g.fill(lx, ly + 1, lx + 6, ly + 7, active ? brighten(sl.color()) : sl.color());
      String text =
          clip(font, sl.label() + " " + String.format(Locale.ROOT, "%.1f%%", sl.value()), lw - 10);
      g.drawString(font, text, lx + 9, ly, active ? 0xFFFFFFFF : TEXT_SUB, false);
      if (active) {
        hoverSlice = i;
      }
      ly += rowStep;
    }

    if (hoverSlice >= 0 && hoverSlice < pie.slices().size()) {
      IeltsTask1Chart.PieSlice sl = pie.slices().get(hoverSlice);
      return new HoverTip(
          List.of(sl.label() + ": " + String.format(Locale.ROOT, "%.1f%%", sl.value())),
          sl.color());
    }
    return null;
  }

  private static HoverTip renderMultiPie(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    List<IeltsTask1Chart.PieData> pies = spec.pies();
    if (pies.isEmpty()) {
      return null;
    }
    // Shared legend from first pie
    List<IeltsTask1Chart.Series> leg = new ArrayList<>();
    for (IeltsTask1Chart.PieSlice sl : pies.get(0).slices()) {
      leg.add(new IeltsTask1Chart.Series(sl.label(), sl.color(), new double[0]));
    }
    int legendH = drawLegend(g, font, leg, x, y, w);
    int gridY = y + legendH + 4;
    int gridH = Math.max(40, h - legendH - 6);

    int cols = 2;
    int rows = (pies.size() + 1) / 2;
    int cellW = w / cols;
    int cellH = gridH / Math.max(1, rows);
    int radius = Math.max(14, Math.min(cellW / 3, (cellH - 16) / 2));

    HoverTip tip = null;
    for (int i = 0; i < pies.size(); i++) {
      int col = i % cols;
      int row = i / cols;
      int bx = x + col * cellW;
      int by = gridY + row * cellH;
      IeltsTask1Chart.PieData pd = pies.get(i);
      String pTitle = clip(font, pd.title(), cellW - 8);
      g.drawString(font, pTitle, bx + (cellW - font.width(pTitle)) / 2, by + 1, 0xFFFFFFFF, false);

      int pcx = bx + cellW / 2;
      int pcy = by + 12 + (cellH - 14) / 2;
      int hitIdx = drawPieDisc(g, pd, pcx, pcy, radius, mx, my);
      if (hitIdx >= 0 && hitIdx < pd.slices().size()) {
        IeltsTask1Chart.PieSlice sl = pd.slices().get(hitIdx);
        tip =
            new HoverTip(
                List.of(
                    pd.title() + " · " + sl.label(),
                    String.format(Locale.ROOT, "%.1f%%", sl.value())),
                sl.color());
      } else if (zoomed && !pd.slices().isEmpty()) {
        IeltsTask1Chart.PieSlice max = pd.slices().get(0);
        for (IeltsTask1Chart.PieSlice s : pd.slices()) {
          if (s.value() > max.value()) {
            max = s;
          }
        }
        String topTxt = formatNum(max.value()) + "%";
        g.drawString(font, topTxt, pcx - font.width(topTxt) / 2, pcy - 4, 0xFFFFFFFF, true);
      }
    }
    return tip;
  }

  private static HoverTip renderTable(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    List<String> hdrs = spec.tableHeaders();
    List<List<String>> rows = spec.tableRows();
    int cols = hdrs.size();
    if (cols == 0) {
      return null;
    }
    int firstColW = Math.min(92, w * 32 / 100);
    int otherColW = Math.max(24, (w - firstColW) / Math.max(1, cols - 1));
    int rowH = Math.max(13, Math.min(24, h / (1 + Math.max(1, rows.size()))));

    // Header row
    g.fill(x, y, x + w, y + rowH, 0xFF1A2942);
    int cx = x;
    for (int c = 0; c < cols; c++) {
      int cw = c == 0 ? firstColW : otherColW;
      String lbl = clip(font, hdrs.get(c), cw - 6);
      g.drawString(font, lbl, cx + 4, y + (rowH - 8) / 2, TEXT_TITLE, false);
      cx += cw;
    }

    HoverTip tip = null;
    for (int r = 0; r < rows.size(); r++) {
      int ry = y + (r + 1) * rowH;
      boolean rowHit = hovered(mx, my, x, ry, w, rowH);
      int rowBg = rowHit ? 0xFF1F2F4A : (r % 2 == 0 ? 0xFF101829 : 0xFF131D30);
      g.fill(x, ry, x + w, ry + rowH, rowBg);
      g.fill(x, ry, x + w, ry + 1, 0xFF1F2C44);

      List<String> row = rows.get(r);
      cx = x;
      for (int c = 0; c < cols && c < row.size(); c++) {
        int cw = c == 0 ? firstColW : otherColW;
        String val = row.get(c);
        if (c > 0 && val.endsWith("%") && !val.startsWith("+") && !val.startsWith("-")) {
          try {
            double pct = Double.parseDouble(val.substring(0, val.length() - 1).strip());
            int barW = Math.max(0, (int) Math.round((cw - 4) * Math.min(100.0, pct) / 100.0));
            if (barW > 0) {
              g.fill(cx + 2, ry + 2, cx + 2 + barW, ry + rowH - 2, 0x334DA3FF);
            }
          } catch (NumberFormatException ignored) {
          }
        }
        int col = 0xFFE6EAFF;
        if (c == 0) {
          col = 0xFFAAC4E8;
        } else if (val.startsWith("+")) {
          col = 0xFF55FF77;
        } else if (val.startsWith("-")) {
          col = 0xFFFF7777;
        }
        String cellTxt = clip(font, val, cw - 6);
        g.drawString(font, cellTxt, cx + 4, ry + (rowH - 8) / 2, col, false);
        if (c > 0) {
          g.fill(cx, y, cx + 1, y + (1 + rows.size()) * rowH, 0xFF1F2C44);
        }
        cx += cw;
      }
      if (rowHit && !row.isEmpty()) {
        tip = new HoverTip(List.of(String.join(" · ", row)), TEXT_TITLE);
      }
    }
    g.renderOutline(x, y, w, (1 + rows.size()) * rowH, BORDER_CARD);
    return tip;
  }

  private static HoverTip renderProcess(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    List<IeltsTask1Chart.ProcessNode> nodes = spec.processNodes();
    if (nodes.isEmpty()) {
      return null;
    }
    int cols = 4;
    int rows = 2;
    int gapX = zoomed ? 18 : 10;
    int gapY = zoomed ? 22 : 14;
    int boxW = Math.max(36, (w - gapX * (cols - 1)) / cols);
    int boxH = Math.max(30, (h - gapY) / rows);

    // Draw edges first
    for (IeltsTask1Chart.ProcessEdge edge : spec.processEdges()) {
      IeltsTask1Chart.ProcessNode from = findNode(nodes, edge.fromStep());
      IeltsTask1Chart.ProcessNode to = findNode(nodes, edge.toStep());
      if (from == null || to == null) {
        continue;
      }
      int fx = x + from.col() * (boxW + gapX) + boxW / 2;
      int fy = y + from.row() * (boxH + gapY) + boxH / 2;
      int tx = x + to.col() * (boxW + gapX) + boxW / 2;
      int ty = y + to.row() * (boxH + gapY) + boxH / 2;
      if (from.row() == to.row()) {
        int sx = from.col() < to.col() ? fx + boxW / 2 : fx - boxW / 2;
        int ex = from.col() < to.col() ? tx - boxW / 2 : tx + boxW / 2;
        drawArrow(g, sx, fy, ex, fy, 0xFF8FB8EE);
      } else {
        int sy = fy + boxH / 2;
        int ey = ty - boxH / 2;
        drawArrow(g, fx, sy, fx, ey, 0xFF8FB8EE);
      }
    }

    HoverTip tip = null;
    for (IeltsTask1Chart.ProcessNode n : nodes) {
      int bx = x + n.col() * (boxW + gapX);
      int by = y + n.row() * (boxH + gapY);
      boolean hit = hovered(mx, my, bx, by, boxW, boxH);
      g.fill(bx, by, bx + boxW, by + boxH, hit ? 0xFF1D2940 : 0xFF141D2F);
      g.renderOutline(bx, by, boxW, boxH, hit ? brighten(n.color()) : n.color());
      g.fill(bx, by, bx + boxW, by + 3, n.color());

      String head = clip(font, n.step() + "." + n.title(), boxW - 6);
      g.drawString(font, head, bx + 3, by + 7, 0xFFFFFFFF, false);
      String det = clip(font, n.detail(), boxW - 6);
      g.drawString(font, det, bx + 3, by + 18, TEXT_SUB, false);
      if (hit) {
        tip = new HoverTip(List.of("Step " + n.step() + ": " + n.title(), n.detail()), n.color());
      }
    }
    return tip;
  }

  private static HoverTip renderMaps(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    List<IeltsTask1Chart.MapPanel> panels = spec.mapPanels();
    if (panels.isEmpty()) {
      return null;
    }
    int gap = 8;
    int pw = (w - gap * (panels.size() - 1)) / panels.size();
    int hdrH = 12;
    int mapH = Math.max(40, h - hdrH);

    HoverTip tip = null;
    for (int i = 0; i < panels.size(); i++) {
      IeltsTask1Chart.MapPanel mp = panels.get(i);
      int px = x + i * (pw + gap);
      String title = clip(font, mp.title(), pw - 16);
      g.drawString(font, title, px + 2, y + 1, 0xFFFFD86B, false);
      g.drawString(font, "N^", px + pw - font.width("N^") - 2, y + 1, TEXT_DIM, false);

      int my0 = y + hdrH;
      g.fill(px, my0, px + pw, my0 + mapH, mp.bgColor());
      g.renderOutline(px, my0, pw, mapH, BORDER_CARD);

      for (IeltsTask1Chart.MapZone z : mp.zones()) {
        int zx = px + Math.round(z.x() * pw);
        int zy = my0 + Math.round(z.y() * mapH);
        int zw = Math.max(4, Math.round(z.w() * pw));
        int zh = Math.max(6, Math.round(z.h() * mapH));
        boolean hit = hovered(mx, my, zx, zy, zw, zh);
        g.fill(zx, zy, zx + zw, zy + zh, hit ? brighten(z.fillColor()) : z.fillColor());
        if (!z.isPath()) {
          g.renderOutline(zx, zy, zw, zh, hit ? 0xFFFFFFFF : z.borderColor());
        }
        String zLbl = clip(font, z.label(), Math.max(10, zw - 4));
        if (zw >= 16 && zh >= 10) {
          g.drawString(
              font, zLbl, zx + (zw - font.width(zLbl)) / 2, zy + (zh - 8) / 2, 0xFFFFFFFF, true);
        }
        if (hit) {
          tip = new HoverTip(List.of(mp.title() + ": " + z.label()), z.borderColor());
        }
      }
    }
    return tip;
  }

  private static HoverTip renderComposite(
      GuiGraphics g,
      Font font,
      IeltsTask1Chart.Spec spec,
      int x,
      int y,
      int w,
      int h,
      int mx,
      int my,
      boolean zoomed) {
    List<IeltsTask1Chart.Spec> subs = spec.subCharts();
    if (subs.isEmpty()) {
      return null;
    }
    int[] subHeights = new int[subs.size()];
    int totalMeasured = 0;
    for (int i = 0; i < subs.size(); i++) {
      subHeights[i] = measureHeight(subs.get(i), w, zoomed);
      totalMeasured += subHeights[i];
    }
    int gap = 6;
    int avail = Math.max(40, h - gap * (subs.size() - 1));
    int curY = y;
    for (int i = 0; i < subs.size(); i++) {
      int sh =
          i == subs.size() - 1
              ? Math.max(30, y + h - curY)
              : Math.max(30, avail * subHeights[i] / Math.max(1, totalMeasured));
      render(g, font, subs.get(i), x, curY, w, sh, mx, my, zoomed);
      curY += sh + gap;
    }
    return null;
  }

  private static int drawPieDisc(
      GuiGraphics g, IeltsTask1Chart.PieData pie, int cx, int cy, int r, int mx, int my) {
    List<IeltsTask1Chart.PieSlice> slices = pie.slices();
    if (slices.isEmpty() || r < 4) {
      return -1;
    }
    double total = 0.0;
    for (IeltsTask1Chart.PieSlice sl : slices) {
      total += Math.max(0.0, sl.value());
    }
    if (total <= 0.0) {
      return -1;
    }

    int hoverSlice = -1;
    double hoverAngle = -1.0;
    int dxm = mx - cx;
    int dym = my - cy;
    if (mx >= 0 && my >= 0 && dxm * dxm + dym * dym <= r * r) {
      double a = Math.atan2(dym, dxm) + Math.PI / 2.0;
      if (a < 0) {
        a += Math.PI * 2.0;
      }
      hoverAngle = a / (Math.PI * 2.0);
    }

    double[] cumEnds = new double[slices.size()];
    double acc = 0.0;
    for (int i = 0; i < slices.size(); i++) {
      acc += Math.max(0.0, slices.get(i).value()) / total;
      cumEnds[i] = acc;
      if (hoverSlice < 0 && hoverAngle >= 0.0 && hoverAngle <= acc) {
        hoverSlice = i;
      }
    }

    int rSq = r * r;
    for (int dy = -r; dy <= r; dy++) {
      int halfW = (int) Math.floor(Math.sqrt(rSq - dy * dy));
      int runStart = -halfW;
      int prevIdx = -1;
      for (int dx = -halfW; dx <= halfW; dx++) {
        double a = Math.atan2(dy, dx) + Math.PI / 2.0;
        if (a < 0) {
          a += Math.PI * 2.0;
        }
        double norm = a / (Math.PI * 2.0);
        int idx = slices.size() - 1;
        for (int i = 0; i < cumEnds.length; i++) {
          if (norm <= cumEnds[i]) {
            idx = i;
            break;
          }
        }
        if (prevIdx != -1 && idx != prevIdx) {
          int col =
              prevIdx == hoverSlice
                  ? brighten(slices.get(prevIdx).color())
                  : slices.get(prevIdx).color();
          g.fill(cx + runStart, cy + dy, cx + dx, cy + dy + 1, col);
          runStart = dx;
        }
        prevIdx = idx;
      }
      if (prevIdx >= 0) {
        int col =
            prevIdx == hoverSlice
                ? brighten(slices.get(prevIdx).color())
                : slices.get(prevIdx).color();
        g.fill(cx + runStart, cy + dy, cx + halfW + 1, cy + dy + 1, col);
      }
    }
    return hoverSlice;
  }

  private static int drawLegend(
      GuiGraphics g, Font font, List<IeltsTask1Chart.Series> series, int x, int y, int maxW) {
    int cx = x;
    int cy = y;
    int rowH = 10;
    for (IeltsTask1Chart.Series s : series) {
      int sw = 7 + font.width(s.name()) + 8;
      if (cx > x && cx + sw > x + maxW) {
        cx = x;
        cy += rowH;
      }
      g.fill(cx, cy + 1, cx + 5, cy + 6, s.color());
      g.drawString(font, s.name(), cx + 7, cy, TEXT_SUB, false);
      cx += sw;
    }
    return (cy - y) + rowH;
  }

  private static void drawYGrid(
      GuiGraphics g,
      Font font,
      double yMax,
      double yStep,
      String unit,
      int labelX,
      int plotX,
      int plotY,
      int plotW,
      int plotH) {
    double step = yStep > 0 ? yStep : Math.max(1.0, yMax / 4.0);
    int steps = Math.max(1, (int) Math.round(yMax / step));
    for (int i = 0; i <= steps; i++) {
      double val = i * step;
      if (val > yMax + 1.0E-6) {
        break;
      }
      int gy = plotY + plotH - (int) Math.round((val / yMax) * plotH);
      g.fill(plotX, gy, plotX + plotW, gy + 1, i == 0 ? AXIS_LINE : GRID_LINE);
      String lbl = formatNum(val) + (i == steps ? unit : "");
      g.drawString(font, lbl, labelX, gy - 4, TEXT_DIM, false);
    }
    g.fill(plotX, plotY, plotX + 1, plotY + plotH, AXIS_LINE);
  }

  private static void drawThickLine(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
    int dx = Math.abs(x1 - x0);
    int dy = Math.abs(y1 - y0);
    int sx = x0 < x1 ? 1 : -1;
    int sy = y0 < y1 ? 1 : -1;
    int err = dx - dy;
    int x = x0;
    int y = y0;
    while (true) {
      g.fill(x, y, x + 2, y + 2, color);
      if (x == x1 && y == y1) {
        break;
      }
      int e2 = 2 * err;
      if (e2 > -dy) {
        err -= dy;
        x += sx;
      }
      if (e2 < dx) {
        err += dx;
        y += sy;
      }
    }
  }

  private static void drawArrow(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
    drawThickLine(g, x0, y0, x1, y1, color);
    if (Math.abs(x1 - x0) >= Math.abs(y1 - y0)) {
      int dir = x1 >= x0 ? -1 : 1;
      g.fill(x1 + dir * 3, y1 - 2, x1 + dir * 3 + 2, y1 + 4, color);
    } else {
      int dir = y1 >= y0 ? -1 : 1;
      g.fill(x1 - 2, y1 + dir * 3, x1 + 4, y1 + dir * 3 + 2, color);
    }
  }

  private static void drawTooltip(
      GuiGraphics g, Font font, HoverTip tip, int mx, int my, int bx, int by, int bw, int bh) {
    int tw = 12;
    for (String line : tip.lines()) {
      tw = Math.max(tw, font.width(line) + 12);
    }
    int th = tip.lines().size() * 10 + 6;
    int tx = Math.min(mx + 8, bx + bw - tw - 2);
    tx = Math.max(bx + 2, tx);
    int ty = my - th - 6;
    if (ty < by + 2) {
      ty = my + 12;
    }
    ty = Math.min(ty, by + bh - th - 2);

    g.pose().pushPose();
    g.pose().translate(0.0F, 0.0F, 40.0F);
    g.fill(tx, ty, tx + tw, ty + th, 0xF0080D18);
    g.renderOutline(tx, ty, tw, th, tip.color());
    for (int i = 0; i < tip.lines().size(); i++) {
      g.drawString(font, tip.lines().get(i), tx + 6, ty + 4 + i * 10, 0xFFFFFFFF, false);
    }
    g.pose().popPose();
  }

  private static IeltsTask1Chart.ProcessNode findNode(
      List<IeltsTask1Chart.ProcessNode> nodes, int step) {
    for (IeltsTask1Chart.ProcessNode n : nodes) {
      if (n.step() == step) {
        return n;
      }
    }
    return null;
  }

  private static boolean hovered(int mx, int my, int x, int y, int w, int h) {
    return mx >= x && mx < x + w && my >= y && my < y + h;
  }

  private static String clip(Font font, String s, int maxW) {
    if (s == null) {
      return "";
    }
    if (font.width(s) <= maxW) {
      return s;
    }
    String ell = "..";
    int cut = s.length();
    while (cut > 1 && font.width(s.substring(0, cut) + ell) > maxW) {
      cut--;
    }
    return s.substring(0, Math.max(1, cut)) + ell;
  }

  private static String formatNum(double v) {
    if (Math.abs(v - Math.rint(v)) < 1.0E-6) {
      return Long.toString(Math.round(v));
    }
    return String.format(Locale.ROOT, "%.1f", v);
  }

  private static int brighten(int argb) {
    int a = (argb >>> 24) & 0xFF;
    int r = Math.min(255, ((argb >>> 16) & 0xFF) + 38);
    int gg = Math.min(255, ((argb >>> 8) & 0xFF) + 38);
    int b = Math.min(255, (argb & 0xFF) + 38);
    return (a << 24) | (r << 16) | (gg << 8) | b;
  }
}
