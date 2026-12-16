package com.spelllearn.mod.battle;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Structured chart, table, diagram, and map specifications for IELTS Academic Writing Task 1
 * prompts (`t1-01` through `t1-18`). Pure data class so unit tests can verify every prompt.
 */
public final class IeltsTask1Chart {
  public enum Kind {
    BAR,
    HBAR,
    LINE,
    PIE,
    MULTI_PIE,
    TABLE,
    PROCESS,
    MAP_COMPARE,
    COMPOSITE
  }

  public record Series(String name, int color, double[] values) {}

  public record PieSlice(String label, double value, int color) {}

  public record PieData(String title, List<PieSlice> slices) {}

  public record ProcessNode(int step, String title, String detail, int col, int row, int color) {}

  public record ProcessEdge(int fromStep, int toStep) {}

  public record MapZone(
      String label,
      float x,
      float y,
      float w,
      float h,
      int fillColor,
      int borderColor,
      boolean isPath) {}

  public record MapPanel(String title, int bgColor, List<MapZone> zones) {}

  public record Spec(
      Kind kind,
      String title,
      String unit,
      double yMax,
      double yStep,
      List<String> categories,
      List<Series> series,
      List<PieData> pies,
      List<String> tableHeaders,
      List<List<String>> tableRows,
      List<ProcessNode> processNodes,
      List<ProcessEdge> processEdges,
      List<MapPanel> mapPanels,
      List<Spec> subCharts) {}

  private static final int COL_BLUE = 0xFF4DA3FF;
  private static final int COL_CORAL = 0xFFFF6B7A;
  private static final int COL_GREEN = 0xFF4CD97B;
  private static final int COL_GOLD = 0xFFFFC845;
  private static final int COL_PURPLE = 0xFFB87BFF;
  private static final int COL_CYAN = 0xFF3EDBF0;
  private static final int COL_ORANGE = 0xFFFF964F;
  private static final int COL_PINK = 0xFFFF79C6;
  private static final int COL_SLATE = 0xFF8B9BB4;

  private static final Map<String, Spec> SPECS = buildSpecs();

  private IeltsTask1Chart() {}

  public static Spec forPrompt(String promptId) {
    if (promptId == null || promptId.isBlank()) {
      return null;
    }
    return SPECS.get(promptId.strip().toLowerCase(Locale.ROOT));
  }

  /** Strips the compact `DATA (...)` text block so the GUI displays only the question + chart. */
  public static String stripDataBlock(String fullPrompt) {
    if (fullPrompt == null) {
      return "";
    }
    int idx = fullPrompt.indexOf("\n\nDATA");
    if (idx < 0) {
      idx = fullPrompt.indexOf("\nDATA");
    }
    if (idx < 0) {
      return fullPrompt.strip();
    }
    return fullPrompt.substring(0, idx).strip();
  }

  private static Spec bar(
      String title,
      String unit,
      double yMax,
      double yStep,
      List<String> cats,
      List<Series> series) {
    return new Spec(
        Kind.BAR, title, unit, yMax, yStep, cats, series, List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of());
  }

  private static Spec hbar(
      String title, String unit, double yMax, List<String> cats, Series series) {
    return new Spec(
        Kind.HBAR,
        title,
        unit,
        yMax,
        0.0,
        cats,
        List.of(series),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static Spec line(
      String title,
      String unit,
      double yMax,
      double yStep,
      List<String> cats,
      List<Series> series) {
    return new Spec(
        Kind.LINE, title, unit, yMax, yStep, cats, series, List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of());
  }

  private static Spec pie(String title, PieData pie) {
    return new Spec(
        Kind.PIE,
        title,
        "%",
        100.0,
        25.0,
        List.of(),
        List.of(),
        List.of(pie),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static Spec multiPie(String title, List<PieData> pies) {
    return new Spec(
        Kind.MULTI_PIE,
        title,
        "%",
        100.0,
        25.0,
        List.of(),
        List.of(),
        pies,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static Spec table(String title, List<String> headers, List<List<String>> rows) {
    return new Spec(
        Kind.TABLE,
        title,
        "",
        100.0,
        0.0,
        List.of(),
        List.of(),
        List.of(),
        headers,
        rows,
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static Spec process(String title, List<ProcessNode> nodes, List<ProcessEdge> edges) {
    return new Spec(
        Kind.PROCESS,
        title,
        "",
        0.0,
        0.0,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        nodes,
        edges,
        List.of(),
        List.of());
  }

  private static Spec mapCompare(String title, MapPanel before, MapPanel after) {
    return new Spec(
        Kind.MAP_COMPARE,
        title,
        "",
        0.0,
        0.0,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(before, after),
        List.of());
  }

  private static Spec composite(String title, List<Spec> subCharts) {
    return new Spec(
        Kind.COMPOSITE,
        title,
        "",
        0.0,
        0.0,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        subCharts);
  }

  private static Map<String, Spec> buildSpecs() {
    return Map.ofEntries(
        Map.entry(
            "t1-01",
            bar(
                "Regular Physical Activity in Australia (2010)",
                "%",
                60.0,
                15.0,
                List.of("15-24", "25-34", "35-44", "45-54", "55-64", "65+"),
                List.of(
                    new Series("Men", COL_BLUE, new double[] {52.8, 42.2, 39.5, 43.1, 45.1, 46.7}),
                    new Series(
                        "Women", COL_CORAL, new double[] {47.7, 48.9, 52.5, 53.3, 53.0, 47.1})))),
        Map.entry(
            "t1-02",
            bar(
                "UK Telephone Calls by Type (Billion Minutes)",
                "B",
                100.0,
                25.0,
                List.of("1995", "1999", "2002"),
                List.of(
                    new Series("Local fixed", COL_BLUE, new double[] {72, 90, 72}),
                    new Series("Nat / Intl", COL_GOLD, new double[] {38, 49, 61}),
                    new Series("Mobiles", COL_GREEN, new double[] {3, 18, 45})))),
        Map.entry(
            "t1-03",
            bar(
                "US Households by Annual Income (Millions)",
                "M",
                40.0,
                10.0,
                List.of("<$25k", "$25-49k", "$50-74k", "$75-99k", "$100k+"),
                List.of(
                    new Series("2007", COL_BLUE, new double[] {25, 27, 21, 14, 29}),
                    new Series("2011", COL_GOLD, new double[] {28, 29, 20, 14, 27}),
                    new Series("2015", COL_GREEN, new double[] {27, 27, 21, 15, 34})))),
        Map.entry(
            "t1-04",
            bar(
                "UK Further Education (Thousands)",
                "k",
                1200.0,
                300.0,
                List.of("1970/71", "1980/81", "1990/91"),
                List.of(
                    new Series("Men FT", COL_BLUE, new double[] {100, 140, 220}),
                    new Series("Men PT", COL_CYAN, new double[] {1000, 850, 720}),
                    new Series("Wom FT", COL_CORAL, new double[] {60, 140, 230}),
                    new Series("Wom PT", COL_GOLD, new double[] {700, 810, 1100})))),
        Map.entry(
            "t1-05",
            line(
                "Australian Exports Share to 4 Countries (%)",
                "%",
                30.0,
                10.0,
                List.of("1990", "2000", "2012"),
                List.of(
                    new Series("Japan", COL_BLUE, new double[] {26, 18, 17}),
                    new Series("US", COL_GOLD, new double[] {11, 10, 5}),
                    new Series("China", COL_CORAL, new double[] {3, 6, 28}),
                    new Series("India", COL_GREEN, new double[] {2, 2, 7})))),
        Map.entry(
            "t1-06",
            line(
                "Urban Population in 4 Asian Countries (%)",
                "%",
                90.0,
                30.0,
                List.of("1970", "2020", "2040*"),
                List.of(
                    new Series("Malaysia", COL_CORAL, new double[] {30, 75, 83}),
                    new Series("Indonesia", COL_GREEN, new double[] {14, 46, 62}),
                    new Series("Philippines", COL_BLUE, new double[] {33, 43, 55}),
                    new Series("Thailand", COL_GOLD, new double[] {19, 38, 48})))),
        Map.entry(
            "t1-07",
            line(
                "Consumption of 3 Spreads (g / person / week)",
                "g",
                160.0,
                40.0,
                List.of("1981", "1991", "2007"),
                List.of(
                    new Series("Butter", COL_GOLD, new double[] {143, 70, 49}),
                    new Series("Margarine", COL_BLUE, new double[] {90, 100, 40}),
                    new Series("Low/Red Fat", COL_GREEN, new double[] {0, 70, 72})))),
        Map.entry(
            "t1-08",
            process(
                "Milk & Dairy Production Process (8 Stages)",
                List.of(
                    new ProcessNode(1, "Grazing", "Cows graze", 0, 0, COL_GREEN),
                    new ProcessNode(2, "Milking", "2x/day machine", 1, 0, COL_CYAN),
                    new ProcessNode(3, "Cooling", "Cold storage", 2, 0, COL_BLUE),
                    new ProcessNode(4, "Tanker", "Daily to dairy", 3, 0, COL_GOLD),
                    new ProcessNode(5, "Dairy Split", "Cheese/Cream", 3, 1, COL_ORANGE),
                    new ProcessNode(6, "Pasteurize", "Heat & bottle", 2, 1, COL_PURPLE),
                    new ProcessNode(7, "Pack", "Retail cartons", 1, 1, COL_PINK),
                    new ProcessNode(8, "Retail", "Supermarkets", 0, 1, COL_CORAL)),
                List.of(
                    new ProcessEdge(1, 2),
                    new ProcessEdge(2, 3),
                    new ProcessEdge(3, 4),
                    new ProcessEdge(4, 5),
                    new ProcessEdge(5, 6),
                    new ProcessEdge(6, 7),
                    new ProcessEdge(7, 8)))),
        Map.entry(
            "t1-09",
            mapCompare(
                "Southwest Airport Redevelopment Plan",
                new MapPanel(
                    "NOW",
                    0xFF141B29,
                    List.of(
                        new MapZone(
                            "Check-in & Cafe",
                            0.06f,
                            0.72f,
                            0.38f,
                            0.20f,
                            0xFF284870,
                            COL_BLUE,
                            false),
                        new MapZone(
                            "Security", 0.06f, 0.50f, 0.38f, 0.16f, 0xFF3A355E, COL_PURPLE, false),
                        new MapZone(
                            "Sky Train", 0.08f, 0.32f, 0.34f, 0.12f, 0xFF22505A, COL_CYAN, false),
                        new MapZone(
                            "8 Gates (Y)",
                            0.08f,
                            0.08f,
                            0.34f,
                            0.18f,
                            0xFF2A5A3A,
                            COL_GREEN,
                            false),
                        new MapZone(
                            "Runways N-S",
                            0.64f,
                            0.08f,
                            0.28f,
                            0.84f,
                            0xFF2B313F,
                            COL_SLATE,
                            false))),
                new MapPanel(
                    "NEXT YEAR",
                    0xFF141B29,
                    List.of(
                        new MapZone(
                            "Drop-off N", 0.06f, 0.78f, 0.36f, 0.14f, 0xFF5A4A24, COL_GOLD, false),
                        new MapZone(
                            "Bag Drop W", 0.06f, 0.58f, 0.20f, 0.16f, 0xFF284870, COL_BLUE, false),
                        new MapZone(
                            "Shops", 0.28f, 0.58f, 0.26f, 0.16f, 0xFF6B354B, COL_CORAL, false),
                        new MapZone(
                            "18 Gates", 0.06f, 0.08f, 0.48f, 0.26f, 0xFF2A5A3A, COL_GREEN, false),
                        new MapZone(
                            "Hotel & Rail",
                            0.58f,
                            0.70f,
                            0.36f,
                            0.22f,
                            0xFF5A3B22,
                            COL_ORANGE,
                            false),
                        new MapZone(
                            "Car Hire", 0.58f, 0.46f, 0.36f, 0.18f, 0xFF22505A, COL_CYAN, false),
                        new MapZone(
                            "Runways",
                            0.62f,
                            0.08f,
                            0.32f,
                            0.32f,
                            0xFF2B313F,
                            COL_SLATE,
                            false))))),
        Map.entry(
            "t1-10",
            mapCompare(
                "Paradise Island: Past vs Now",
                new MapPanel(
                    "PAST (Uninhabited)",
                    0xFF102A44,
                    List.of(
                        new MapZone(
                            "Natural Spring",
                            0.30f,
                            0.08f,
                            0.40f,
                            0.18f,
                            0xFF225D7A,
                            COL_CYAN,
                            false),
                        new MapZone(
                            "Beach W", 0.08f, 0.28f, 0.22f, 0.46f, 0xFF8C7A42, COL_GOLD, false),
                        new MapZone(
                            "Palm Trees", 0.34f, 0.28f, 0.56f, 0.46f, 0xFF235D3A, COL_GREEN, false),
                        new MapZone(
                            "Small Path", 0.45f, 0.30f, 0.06f, 0.44f, 0xFFB09B64, COL_GOLD, true),
                        new MapZone(
                            "Old Pier S",
                            0.40f,
                            0.78f,
                            0.20f,
                            0.16f,
                            0xFF5C4430,
                            COL_ORANGE,
                            false))),
                new MapPanel(
                    "NOW (Developed)",
                    0xFF102A44,
                    List.of(
                        new MapZone(
                            "Track Loop", 0.24f, 0.14f, 0.60f, 0.62f, 0xFF474E5E, COL_SLATE, false),
                        new MapZone(
                            "Swim Area", 0.06f, 0.48f, 0.22f, 0.28f, 0xFF1F6B88, COL_CYAN, false),
                        new MapZone(
                            "Hotels & Recep.",
                            0.20f,
                            0.20f,
                            0.36f,
                            0.32f,
                            0xFF6B3A4E,
                            COL_CORAL,
                            false),
                        new MapZone(
                            "Restaur. & Cafe",
                            0.60f,
                            0.24f,
                            0.32f,
                            0.40f,
                            0xFF6A4E24,
                            COL_GOLD,
                            false),
                        new MapZone(
                            "Pier & Jetty S",
                            0.32f,
                            0.78f,
                            0.36f,
                            0.16f,
                            0xFF6E5035,
                            COL_ORANGE,
                            false))))),
        Map.entry(
            "t1-11",
            composite(
                "Appliance Ownership & Housework (1920-2019)",
                List.of(
                    line(
                        "A: Households Owning Appliances (%)",
                        "%",
                        100.0,
                        25.0,
                        List.of("1920", "1960", "2019"),
                        List.of(
                            new Series("Fridge", COL_GREEN, new double[] {2, 90, 100}),
                            new Series("Vacuum", COL_CYAN, new double[] {30, 70, 100}),
                            new Series("Washer", COL_BLUE, new double[] {40, 66, 72}))),
                    line(
                        "B: Housework Hours per Week",
                        "h",
                        50.0,
                        25.0,
                        List.of("1920", "1960", "1980", "2019"),
                        List.of(
                            new Series(
                                "Housework hrs", COL_CORAL, new double[] {50, 20, 15, 10})))))),
        Map.entry(
            "t1-12",
            composite(
                "Adult Education Survey: Reasons & Cost Share",
                List.of(
                    hbar(
                        "Chart 1: Reasons Why Adults Study (%)",
                        "%",
                        45.0,
                        List.of(
                            "Interest",
                            "Qualif.",
                            "Curr. job",
                            "Promot.",
                            "Enjoy",
                            "Change",
                            "Meet ppl"),
                        new Series("Reasons", COL_BLUE, new double[] {40, 38, 22, 20, 20, 12, 9})),
                    pie(
                        "Chart 2: How Costs Should Be Shared (%)",
                        new PieData(
                            "Cost Share",
                            List.of(
                                new PieSlice("Individual", 40.0, COL_BLUE),
                                new PieSlice("Employer", 35.0, COL_GREEN),
                                new PieSlice("Taxpayer", 25.0, COL_GOLD))))))),
        Map.entry(
            "t1-13",
            table(
                "Internet Activities by Age Group (%)",
                List.of("Activity", "Teens", "20s", "40s", "60s"),
                List.of(
                    List.of("News", "76%", "73%", "72%", "70%"),
                    List.of("Games", "81%", "54%", "37%", "32%"),
                    List.of("Downloads", "52%", "46%", "27%", "6%"),
                    List.of("Products", "43%", "68%", "69%", "41%"),
                    List.of("Research", "0%", "79%", "83%", "70%")))),
        Map.entry(
            "t1-14",
            table(
                "New Zealand Population (2011 vs 2012)",
                List.of("Age Group", "2011", "2012", "Change"),
                List.of(
                    List.of("All ages", "4,405,200", "4,433,100", "+0.6%"),
                    List.of("Under 15", "898,100", "896,300", "-0.2%"),
                    List.of("15-39", "1,577,200", "1,574,100", "-0.2%"),
                    List.of("40-64", "1,331,900", "1,339,900", "+0.6%"),
                    List.of("65+", "598,000", "622,800", "+4.0%")))),
        Map.entry(
            "t1-15",
            mapCompare(
                "Central Library Floor Plan: 20 Years Ago vs Now",
                new MapPanel(
                    "20 YEARS AGO",
                    0xFF151C2B,
                    List.of(
                        new MapZone(
                            "Children NW", 0.06f, 0.08f, 0.34f, 0.28f, 0xFF284870, COL_BLUE, false),
                        new MapZone(
                            "CDs/Videos NE",
                            0.60f,
                            0.08f,
                            0.34f,
                            0.28f,
                            0xFF453564,
                            COL_PURPLE,
                            false),
                        new MapZone(
                            "Adult Fiction/NF",
                            0.32f,
                            0.38f,
                            0.36f,
                            0.24f,
                            0xFF2A5A3A,
                            COL_GREEN,
                            false),
                        new MapZone(
                            "Reading SW", 0.06f, 0.64f, 0.32f, 0.24f, 0xFF5A4B24, COL_GOLD, false),
                        new MapZone(
                            "Enquiry SE", 0.64f, 0.64f, 0.30f, 0.24f, 0xFF6B354B, COL_CORAL, false),
                        new MapZone(
                            "Entrance S",
                            0.42f,
                            0.86f,
                            0.16f,
                            0.10f,
                            0xFF22505A,
                            COL_CYAN,
                            false))),
                new MapPanel(
                    "NOW",
                    0xFF151C2B,
                    List.of(
                        new MapZone(
                            "Storytelling",
                            0.06f,
                            0.08f,
                            0.34f,
                            0.28f,
                            0xFF284870,
                            COL_BLUE,
                            false),
                        new MapZone(
                            "Events Room NE",
                            0.60f,
                            0.08f,
                            0.34f,
                            0.28f,
                            0xFF453564,
                            COL_PURPLE,
                            false),
                        new MapZone(
                            "Open Area", 0.32f, 0.38f, 0.36f, 0.24f, 0xFF2B313F, COL_SLATE, false),
                        new MapZone(
                            "Computer SW", 0.06f, 0.64f, 0.32f, 0.24f, 0xFF22505A, COL_CYAN, false),
                        new MapZone(
                            "Self-Svc & Cafe",
                            0.62f,
                            0.64f,
                            0.32f,
                            0.24f,
                            0xFF6A4E24,
                            COL_GOLD,
                            false),
                        new MapZone(
                            "Entrance S",
                            0.42f,
                            0.86f,
                            0.16f,
                            0.10f,
                            0xFF2A5A3A,
                            COL_GREEN,
                            false))))),
        Map.entry(
            "t1-16",
            mapCompare(
                "Science Park: 2008 vs Today",
                new MapPanel(
                    "2008",
                    0xFF151C2B,
                    List.of(
                        new MapZone(
                            "Reception NW",
                            0.06f,
                            0.10f,
                            0.28f,
                            0.24f,
                            0xFF284870,
                            COL_BLUE,
                            false),
                        new MapZone(
                            "Grassland NE",
                            0.58f,
                            0.10f,
                            0.36f,
                            0.28f,
                            0xFF2A5A3A,
                            COL_GREEN,
                            false),
                        new MapZone(
                            "Offices C", 0.30f, 0.38f, 0.30f, 0.24f, 0xFF453564, COL_PURPLE, false),
                        new MapZone(
                            "Car Park E", 0.66f, 0.42f, 0.28f, 0.26f, 0xFF333B4C, COL_SLATE, false),
                        new MapZone(
                            "Bus Stop SW", 0.08f, 0.70f, 0.26f, 0.20f, 0xFF5A4B24, COL_GOLD, false),
                        new MapZone(
                            "Woodland SE",
                            0.58f,
                            0.72f,
                            0.34f,
                            0.20f,
                            0xFF235D3A,
                            COL_GREEN,
                            false))),
                new MapPanel(
                    "TODAY",
                    0xFF151C2B,
                    List.of(
                        new MapZone(
                            "Cycle Path N-S",
                            0.32f,
                            0.06f,
                            0.05f,
                            0.88f,
                            0xFFB09B64,
                            COL_GOLD,
                            true),
                        new MapZone(
                            "Cyber Lab", 0.06f, 0.10f, 0.24f, 0.24f, 0xFF22505A, COL_CYAN, false),
                        new MapZone(
                            "Innovation Ctr",
                            0.56f,
                            0.08f,
                            0.38f,
                            0.30f,
                            0xFF6B354B,
                            COL_CORAL,
                            false),
                        new MapZone(
                            "IT Ctr Exp.", 0.39f, 0.36f, 0.25f, 0.26f, 0xFF284870, COL_BLUE, false),
                        new MapZone(
                            "Car Park+", 0.68f, 0.42f, 0.26f, 0.28f, 0xFF333B4C, COL_SLATE, false),
                        new MapZone(
                            "Train Stn S",
                            0.40f,
                            0.74f,
                            0.38f,
                            0.18f,
                            0xFF5A3B22,
                            COL_ORANGE,
                            false))))),
        Map.entry(
            "t1-17",
            multiPie(
                "Population Age Split: Yemen & Italy (2000 vs 2050)",
                List.of(
                    new PieData(
                        "Yemen 2000",
                        List.of(
                            new PieSlice("0-14", 50.1, COL_BLUE),
                            new PieSlice("15-59", 46.3, COL_GREEN),
                            new PieSlice("60+", 3.6, COL_CORAL))),
                    new PieData(
                        "Yemen 2050*",
                        List.of(
                            new PieSlice("0-14", 37.0, COL_BLUE),
                            new PieSlice("15-59", 57.3, COL_GREEN),
                            new PieSlice("60+", 5.7, COL_CORAL))),
                    new PieData(
                        "Italy 2000",
                        List.of(
                            new PieSlice("0-14", 14.3, COL_BLUE),
                            new PieSlice("15-59", 61.6, COL_GREEN),
                            new PieSlice("60+", 24.1, COL_CORAL))),
                    new PieData(
                        "Italy 2050*",
                        List.of(
                            new PieSlice("0-14", 11.5, COL_BLUE),
                            new PieSlice("15-59", 46.2, COL_GREEN),
                            new PieSlice("60+", 42.3, COL_CORAL)))))),
        Map.entry(
            "t1-18",
            pie(
                "Brighton Univ 2019 Graduate Employment (%)",
                new PieData(
                    "Sectors",
                    List.of(
                        new PieSlice("Service", 33.0, COL_BLUE),
                        new PieSlice("Manuf.", 16.3, COL_CORAL),
                        new PieSlice("Schools", 14.7, COL_GREEN),
                        new PieSlice("Public", 11.5, COL_GOLD),
                        new PieSlice("Transp.", 7.8, COL_CYAN),
                        new PieSlice("Sport/Sci", 7.3, COL_PURPLE),
                        new PieSlice("Other", 4.6, COL_SLATE),
                        new PieSlice("Politics", 4.5, COL_ORANGE),
                        new PieSlice("Charity", 0.3, COL_PINK))))));
  }
}
