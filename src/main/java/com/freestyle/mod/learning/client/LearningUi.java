package com.freestyle.mod.learning.client;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Shared RPG visual language for the learning screens (pure GuiGraphics, no textures). */
final class LearningUi {
  static final int GOLD = 0xFFFFD166;
  static final int GOLD_DARK = 0xFFB8874B;
  static final int TEXT = 0xFFE8ECF7;
  static final int MUTED = 0xFF9FB0D6;
  static final int CYAN = 0xFF66E3FF;
  static final int GREEN = 0xFF77DD77;
  static final int RED = 0xFFFF6B6B;
  static final int PURPLE = 0xFFB78BFF;
  static final int BG_TOP = 0xF20A0F1D;
  static final int BG_BOTTOM = 0xF2191126;
  static final int PANEL_TOP = 0xEE1D263C;
  static final int PANEL_BOTTOM = 0xEE111827;
  static final int PANEL_DARK = 0xE60C1220;
  static final int BORDER = 0xFFB8874B;
  static final int BORDER_DIM = 0xFF3F4660;
  static final int SHADOW = 0x55000000;
  static final int CRYSTAL_EMPTY = 0xFF2B3350;

  private static final Map<String, ItemStack> ICON_CACHE = new HashMap<>();

  private LearningUi() {}

  static void backdrop(GuiGraphics g, int width, int height) {
    g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
    // Fine vertical vignette bands + ornamental outer frame.
    g.fillGradient(0, 0, width, 28, 0x66000000, 0x00000000);
    g.fillGradient(0, height - 24, width, height, 0x00000000, 0x77000000);
    border(g, 0, 0, width, height, 0xFF3A3142);
    border(g, 3, 3, width - 6, height - 6, 0x884C3F55);
    ornament(g, 5, 5, GOLD_DARK);
    ornament(g, width - 10, 5, GOLD_DARK);
    ornament(g, 5, height - 10, GOLD_DARK);
    ornament(g, width - 10, height - 10, GOLD_DARK);
  }

  static void panel(GuiGraphics g, int x, int y, int w, int h, boolean active) {
    g.fill(x + 3, y + 3, x + w + 3, y + h + 3, SHADOW);
    g.fillGradient(
        x, y, x + w, y + h, active ? 0xEE202A42 : PANEL_TOP, active ? 0xEE141D30 : PANEL_BOTTOM);
    border(g, x, y, w, h, active ? BORDER : BORDER_DIM);
    g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x22FFFFFF);
    g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0x55000000);
    ornament(g, x + 2, y + 2, active ? GOLD : GOLD_DARK);
    ornament(g, x + w - 7, y + 2, active ? GOLD : GOLD_DARK);
    ornament(g, x + 2, y + h - 7, active ? GOLD : GOLD_DARK);
    ornament(g, x + w - 7, y + h - 7, active ? GOLD : GOLD_DARK);
  }

  static void darkPanel(GuiGraphics g, int x, int y, int w, int h) {
    g.fill(x, y, x + w, y + h, PANEL_DARK);
    border(g, x, y, w, h, BORDER_DIM);
  }

  static void border(GuiGraphics g, int x, int y, int w, int h, int color) {
    g.fill(x, y, x + w, y + 1, color);
    g.fill(x, y + h - 1, x + w, y + h, color);
    g.fill(x, y, x + 1, y + h, color);
    g.fill(x + w - 1, y, x + w, y + h, color);
  }

  static void ornament(GuiGraphics g, int x, int y, int color) {
    g.fill(x, y, x + 5, y + 1, color);
    g.fill(x, y, x + 1, y + 5, color);
    g.fill(x + 4, y + 4, x + 5, y + 5, color);
  }

  static void divider(GuiGraphics g, int x, int y, int w, int color) {
    g.fill(x, y, x + w, y + 1, color);
    g.fill(x, y + 1, x + w, y + 2, 0x22000000);
  }

  static int badge(GuiGraphics g, Font font, int x, int y, String text, int color) {
    int w = font.width(text) + 12;
    g.fill(x, y, x + w, y + 15, 0xDD0B1020);
    border(g, x, y, w, 15, color & 0xFF000000 | 0xAA000000);
    border(g, x + 1, y + 1, w - 2, 13, 0x33FFFFFF);
    g.drawString(font, text, x + 6, y + 4, color, false);
    return w;
  }

  static int badgeWidth(Font font, String text) {
    return font.width(text) + 12;
  }

  static void progressBar(GuiGraphics g, int x, int y, int w, int h, float progress, int color) {
    float pct = Math.max(0.0F, Math.min(1.0F, progress));
    g.fill(x, y, x + w, y + h, 0xFF0A0F1C);
    int inner = Math.max(0, w - 2);
    int filled = Math.round(inner * pct);
    if (filled > 0) {
      g.fillGradient(x + 1, y + 1, x + 1 + filled, y + h - 1, color, darken(color, 0.62F));
      g.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x55FFFFFF);
    }
    border(g, x, y, w, h, 0xFF3A3550);
  }

  static void charges(GuiGraphics g, int x, int y, int charges, int max) {
    for (int i = 0; i < max; i++) {
      int cx = x + i * 13;
      boolean on = i < charges;
      int color = on ? GOLD : CRYSTAL_EMPTY;
      g.fill(cx + 2, y, cx + 9, y + 11, on ? 0x66000000 : 0x33000000);
      g.fill(cx + 1, y + 2, cx + 10, y + 9, on ? 0xFF141826 : 0xFF101420);
      g.fill(cx + 2, y + 1, cx + 9, y + 10, color);
      g.fill(cx + 3, y + 2, cx + 8, y + 3, on ? 0x88FFFFFF : 0x22222222);
      border(g, cx + 1, y + 1, 9, 9, on ? 0xFF6B552F : 0xFF2A2D3D);
    }
  }

  static void item(GuiGraphics g, String itemId, int x, int y) {
    if (itemId == null || itemId.isBlank()) {
      return;
    }
    ItemStack stack =
        ICON_CACHE.computeIfAbsent(
            itemId,
            id -> {
              Item item = BuiltInRegistries.ITEM.get(new ResourceLocation(id));
              if (item == null || item == Items.AIR) {
                item = Items.BOOK;
              }
              return new ItemStack(item);
            });
    g.renderItem(stack, x, y);
  }

  static void iconFrame(
      GuiGraphics g, String itemId, int x, int y, int size, int accent, boolean glow) {
    g.fill(x, y, x + size, y + size, glow ? 0xEE141C30 : 0xEE0C1220);
    border(g, x, y, size, size, glow ? accent : BORDER_DIM);
    g.fill(x + 1, y + 1, x + size - 1, y + 2, 0x22FFFFFF);
    if (glow) {
      ornament(g, x + 1, y + 1, accent);
      ornament(g, x + size - 6, y + 1, accent);
      ornament(g, x + 1, y + size - 6, accent);
      ornament(g, x + size - 6, y + size - 6, accent);
    }
    int ix = x + (size - 16) / 2;
    int iy = y + (size - 16) / 2;
    item(g, itemId, ix, iy);
  }

  static String spellIcon(String spellId) {
    if (spellId == null) {
      return "minecraft:book";
    }
    return switch (spellId) {
      case "dash" -> "minecraft:feather";
      case "haste" -> "minecraft:golden_pickaxe";
      case "prospect" -> "minecraft:spyglass";
      case "heal" -> "minecraft:golden_apple";
      case "shield" -> "minecraft:shield";
      case "fireball" -> "minecraft:fire_charge";
      case "frost" -> "minecraft:snowball";
      case "leap" -> "minecraft:rabbit_foot";
      case "lightning" -> "minecraft:lightning_rod";
      case "veil" -> "minecraft:phantom_membrane";
      case "lumen" -> "minecraft:glowstone_dust";
      case "strength" -> "minecraft:blaze_powder";
      case "tide" -> "minecraft:nautilus_shell";
      default -> "minecraft:book";
    };
  }

  static int spellAccent(String spellId) {
    if (spellId == null) {
      return GOLD;
    }
    return switch (spellId) {
      case "dash" -> CYAN;
      case "haste" -> GOLD;
      case "prospect" -> GREEN;
      case "heal" -> 0xFFFF8FA3;
      case "shield" -> 0xFF9FB8FF;
      case "fireball" -> 0xFFFF9F43;
      case "frost" -> 0xFF9BE7FF;
      case "leap" -> 0xFFC6FF7A;
      case "lightning" -> 0xFFFFE66D;
      case "veil" -> PURPLE;
      case "lumen" -> 0xFFFFF3B0;
      case "strength" -> RED;
      case "tide" -> 0xFF5AD8E6;
      default -> GOLD;
    };
  }

  static int difficultyColor(int difficulty) {
    return switch (difficulty) {
      case 1 -> GREEN;
      case 2 -> GOLD;
      default -> RED;
    };
  }

  static String stars(int level, int max) {
    int l = Math.max(0, Math.min(max, level));
    return "★".repeat(l) + "☆".repeat(max - l);
  }

  static int darken(int color, float factor) {
    int a = (color >>> 24) & 0xFF;
    int r = (int) (((color >>> 16) & 0xFF) * factor);
    int gr = (int) (((color >>> 8) & 0xFF) * factor);
    int b = (int) ((color & 0xFF) * factor);
    return (a << 24) | (r << 16) | (gr << 8) | b;
  }

  static int blend(int c1, int c2, float t) {
    int a = (c1 >>> 24) & 0xFF;
    int r = (int) (((c1 >>> 16) & 0xFF) * (1 - t) + ((c2 >>> 16) & 0xFF) * t);
    int gr = (int) (((c1 >>> 8) & 0xFF) * (1 - t) + ((c2 >>> 8) & 0xFF) * t);
    int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
    return (a << 24) | (r << 16) | (gr << 8) | b;
  }

  /** Custom bronze-framed RPG button with optional item icon. */
  static final class RpgButton extends Button {
    private final int accent;
    private final String icon;

    RpgButton(
        int x, int y, int w, int h, Component label, OnPress onPress, int accent, String icon) {
      super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
      this.accent = accent;
      this.icon = icon;
    }

    RpgButton(int x, int y, int w, int h, Component label, OnPress onPress, int accent) {
      this(x, y, w, h, label, onPress, accent, null);
    }

    static RpgButton of(
        int x,
        int y,
        int w,
        int h,
        String label,
        Consumer<RpgButton> click,
        int accent,
        String icon) {
      return new RpgButton(
          x,
          y,
          w,
          h,
          Component.literal(label),
          button -> click.accept((RpgButton) button),
          accent,
          icon);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
      boolean hover = this.isHovered() || this.isFocused();
      boolean enabled = this.active;
      int top;
      int bottom;
      if (!enabled) {
        top = 0xCC121826;
        bottom = 0xCC0B101B;
      } else if (hover) {
        top = 0xFF2C3A5C;
        bottom = 0xFF18233B;
      } else {
        top = 0xEE1E2942;
        bottom = 0xEE121A2C;
      }
      g.fillGradient(
          this.getX(),
          this.getY(),
          this.getX() + this.width,
          this.getY() + this.height,
          top,
          bottom);
      int borderColor =
          !enabled
              ? 0xFF3A4058
              : (hover ? blend(accent, 0xFFFFFFFF, 0.25F) : blend(accent, 0xFF000000, 0.35F));
      border(g, this.getX(), this.getY(), this.width, this.height, borderColor);
      g.fill(
          this.getX() + 1,
          this.getY() + 1,
          this.getX() + this.width - 1,
          this.getY() + 2,
          hover && enabled ? 0x44FFFFFF : 0x22FFFFFF);
      g.fill(
          this.getX() + 1,
          this.getY() + this.height - 2,
          this.getX() + this.width - 1,
          this.getY() + this.height - 1,
          0x55000000);
      Font font = Minecraft.getInstance().font;
      int textColor = !enabled ? 0xFF77819A : (hover ? 0xFFFFFFFF : TEXT);
      int textX = this.getX() + this.width / 2;
      if (this.icon != null && !this.icon.isBlank()) {
        item(g, this.icon, this.getX() + 5, this.getY() + (this.height - 16) / 2);
        textX += 8;
      }
      g.drawCenteredString(
          font, this.getMessage(), textX, this.getY() + (this.height - 8) / 2, textColor);
    }
  }
}
