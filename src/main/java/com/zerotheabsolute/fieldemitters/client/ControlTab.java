package com.zerotheabsolute.fieldemitters.client;

enum ControlTab {
  OVERVIEW(0x1ff, 0x101, 0x101, 0x111, 0x111, 0x111, 0x101, 0x101, 0x1ff),
  PRESETS(0x000, 0x1ff, 0x101, 0x1ff, 0x000, 0x1ff, 0x101, 0x1ff, 0x000),
  FIELD(0x010, 0x06c, 0x183, 0x111, 0x111, 0x111, 0x183, 0x06c, 0x010),
  BLOCKING(0x038, 0x0c6, 0x101, 0x101, 0x101, 0x082, 0x044, 0x028, 0x010),
  SENSOR(0x000, 0x010, 0x010, 0x054, 0x155, 0x054, 0x010, 0x010, 0x000),
  DAMAGE(0x00c, 0x018, 0x030, 0x060, 0x07e, 0x00c, 0x018, 0x030, 0x060),
  APPEARANCE(0x010, 0x028, 0x044, 0x082, 0x101, 0x082, 0x044, 0x028, 0x010),
  SOUNDS(0x000, 0x010, 0x032, 0x0f1, 0x0f1, 0x0f1, 0x032, 0x010, 0x000),
  CONNECTIONS(0x000, 0x000, 0x000, 0x1c7, 0x17d, 0x1c7, 0x000, 0x000, 0x000),
  ACCESS(0x038, 0x044, 0x044, 0x0fe, 0x082, 0x092, 0x082, 0x082, 0x0fe);

  private final int[] icon;

  ControlTab(int... icon) { this.icon = icon; }

  void drawIcon(net.minecraft.client.gui.GuiGraphics graphics, int x, int y, int color) {
    for (int row = 0; row < icon.length; row++) {
      int mask = icon[row];
      while (mask != 0) {
        int from = Integer.numberOfTrailingZeros(mask);
        int to = from + Integer.numberOfTrailingZeros(~(mask >> from));
        graphics.fill(x + 9 - to, y + row, x + 9 - from, y + row + 1, color);
        mask &= -1 << to;
      }
    }
  }

  boolean hasFilter() {
    return this == BLOCKING || this == SENSOR || this == DAMAGE;
  }

  /** The key of this tab's own wording of a line that Blocking, Sensor and Damage share. */
  String wordingKey(String key) {
    return key + "." + purpose().name().toLowerCase(java.util.Locale.ROOT);
  }

  FilterPurpose purpose() {
    return switch (this) {
      case BLOCKING -> FilterPurpose.BLOCKING;
      case SENSOR -> FilterPurpose.SENSOR;
      case DAMAGE -> FilterPurpose.DAMAGE;
      default -> throw new IllegalStateException("This tab has no entity filter: " + this);
    };
  }

  String translationKey() {
    return "screen.fieldemitters.tab." + name().toLowerCase(java.util.Locale.ROOT);
  }
}
