package com.qseworks.kennedy;

import java.awt.Color;
import java.awt.geom.Line2D;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Geometry uses chart x and y coordinates. Screen y increases downwards. */
final class Channels {
  private Channels() {}

  enum Slot {
    P0("Origin of 1"), P1("End of 1"), P2("End of 2"), P3("End of 3"),
    A0("A origin override"), A("End of A"), B("End of B");

    final String description;
    Slot(String description) { this.description = description; }
    String key() { return "pivot." + name(); }
  }

  enum Stage {
    BASE("Base", 3, 0x139BE8),
    ACCELERATION("Acceleration", 4, 0xEB8B22),
    DECELERATION("Deceleration", 5, 0xB174E9);

    final String title;
    final int wave;
    final Color color;
    Stage(String title, int wave, int rgb) {
      this.title = title;
      this.wave = wave;
      this.color = new Color(rgb);
    }
    String colorKey() { return name().toLowerCase(Locale.ROOT) + ".color"; }
    String visibleKey() { return name().toLowerCase(Locale.ROOT) + ".visible"; }

    // The side to watch is a hypothesis, never a detected crossing.
    boolean upper(boolean rising) { return (this == ACCELERATION) != rising; }
    String hint(boolean rising) { return title + (upper(rising) ? " ↑ " : " ↓ ") + "W" + wave + "?"; }
  }

  record Pivot(long time, double price) {
    Pivot {
      if (!Double.isFinite(price)) throw new IllegalArgumentException("Non-finite price");
    }

    static Pivot parse(String value) {
      String[] parts = value.strip().split("\\s+");
      if (parts.length != 2) throw new IllegalArgumentException("Expected time and price");
      try {
        long t = parts[0].matches("-?[0-9]+") ? Long.parseLong(parts[0])
            : Instant.parse(parts[0]).toEpochMilli();
        return new Pivot(t, Double.parseDouble(parts[1]));
      } catch (DateTimeParseException | ArithmeticException ex) {
        throw new IllegalArgumentException("Invalid timestamp", ex);
      }
    }

    String encode() { return Instant.ofEpochMilli(time) + " " + price; }
  }

  record Point(double x, double y) {
    Point {
      if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Invalid scale");
    }
  }

  /** All rails share one slope. Offset 0 is the direct rail and 1 the parallel. */
  record Channel(Stage stage, Point start, Point end, double slope, double offset) {
    static Channel through(Stage stage, Point start, Point end, Point parallel) {
      if (!(start.x < parallel.x && parallel.x < end.x))
        throw new IllegalArgumentException("Check bar spacing");
      double slope = (end.y - start.y) / (end.x - start.x);
      double offset = parallel.y - Math.fma(slope, parallel.x - start.x, start.y);
      double magnitude = Math.max(Math.abs(parallel.y), Math.max(Math.abs(start.y), Math.abs(end.y)));
      if (!Double.isFinite(slope) || !Double.isFinite(offset) || Math.abs(offset) <= 32 * Math.ulp(magnitude))
        throw new IllegalArgumentException(stage.title + " has no width");
      return new Channel(stage, start, end, slope, offset);
    }

    double yAt(double x, double fraction) {
      return Math.fma(slope, x - start.x, start.y) + fraction * offset;
    }

    Line2D.Double segment(double left, double right, double fraction, boolean extend) {
      double x1 = Math.max(left, start.x);
      double x2 = extend ? right : Math.min(right, end.x);
      if (x1 >= x2) return null;
      double y1 = yAt(x1, fraction), y2 = yAt(x2, fraction);
      if (!Double.isFinite(y1) || !Double.isFinite(y2)) return null;
      return new Line2D.Double(x1, y1, x2, y2);
    }
  }
}
