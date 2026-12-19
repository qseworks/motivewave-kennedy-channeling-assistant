package com.qseworks.kennedy;

import com.motivewave.platform.sdk.common.DataSeries;
import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.common.SettingsBase;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import static com.qseworks.kennedy.Channels.*;

/** Re-resolve each saved instant against the current series, even after history is prepended. */
record ChartState(Map<Slot, Point> marks, List<Channel> channels, Slot next,
                  boolean rising, String problem, boolean wrongChart) {
  static final String SERIES = "marked.series";

  static String seriesKey(DrawContext ctx) {
    var data = ctx.getDataContext();
    var series = data.getDataSeries();
    var instrument = data.getInstrument();
    var size = series.getBarSize();
    return (instrument == null ? "" : instrument.getSymbol()) + "|"
        + (size == null ? "" : size.getKey()) + "|" + data.isRTH();
  }

  static EnumMap<Slot, String> fields(SettingsBase settings) {
    var values = new EnumMap<Slot, String>(Slot.class);
    for (Slot slot : Slot.values()) {
      String text = settings.getString(slot.key(), "").strip();
      if (!text.isEmpty()) values.put(slot, text);
    }
    return values;
  }

  static ChartState read(DrawContext ctx, SettingsBase settings) {
    if (ctx.getDataContext() == null || ctx.getDataContext().getDataSeries() == null)
      return new ChartState(Map.of(), List.of(), null, false, "Waiting for chart data", true);
    var fields = fields(settings);
    String saved = settings.getString(SERIES, "");
    if (!fields.isEmpty() && !saved.isEmpty() && !saved.equals(seriesKey(ctx)))
      return new ChartState(Map.of(), List.of(), null, false, "Different chart · return or reset", true);
    return resolve(ctx, fields);
  }

  static ChartState resolve(DrawContext ctx, Map<Slot, String> values) {
    var marks = new EnumMap<Slot, Point>(Slot.class);
    var channels = new ArrayList<Channel>();
    var series = ctx.getDataContext().getDataSeries();
    long previous = Long.MIN_VALUE;
    double origin = 0;
    boolean rising = false;
    String problem = "";
    Slot next = null;
    for (Slot slot : Slot.values()) {
      String text = values.get(slot);
      if (text == null) {
        if (slot == Slot.A0) continue;  // P3 is the default origin of internal A.
        next = slot;
        if (values.size() > marks.size()) problem = "Missing " + slot;
        break;
      }
      next = slot;
      Pivot pivot;
      try {
        pivot = Pivot.parse(text);
      } catch (IllegalArgumentException ex) {
        problem = "Check " + slot + " time and price";
        break;
      }
      if (pivot.time() <= previous) {
        problem = slot + " must use a later bar";
        break;
      }
      if (uniqueIndex(series, pivot.time()) < 0) {
        problem = slot + " bar missing or ambiguous";
        break;
      }
      if (slot == Slot.P0) origin = pivot.price();
      if (slot == Slot.P1) {
        if (origin == pivot.price()) {
          problem = "P1 must differ from P0";
          break;
        }
        rising = pivot.price() > origin;
      }
      try {
        var point = new Point(ctx.translateTimeD(pivot.time()), ctx.translateValueD(pivot.price()));
        if (slot == Slot.P2)
          channels.add(Channel.through(Stage.BASE, marks.get(Slot.P0), point, marks.get(Slot.P1)));
        if (slot == Slot.P3)
          channels.add(Channel.through(Stage.ACCELERATION, marks.get(Slot.P1), point, marks.get(Slot.P2)));
        if (slot == Slot.B)
          channels.add(Channel.through(Stage.DECELERATION,
              marks.getOrDefault(Slot.A0, marks.get(Slot.P3)), point, marks.get(Slot.A)));
        marks.put(slot, point);
      } catch (IllegalArgumentException ex) {
        problem = ex.getMessage();
        break;
      }
      previous = pivot.time();
      next = null;
    }
    return new ChartState(Map.copyOf(marks), List.copyOf(channels), next, rising, problem, false);
  }

  // No nearest-bar fallback when reloading. A weekend, a duplicate time or an
  // unloaded bar cannot silently shift the saved channel to another candle.
  static int uniqueIndex(DataSeries series, long time) {
    int size = series.size();
    if (size == 0) return -1;
    int i = series.findIndex(time);
    if (i < 0 || i >= size || series.getStartTime(i) != time) return -1;
    if (i > 0 && series.getStartTime(i - 1) == time) return -1;
    if (i + 1 < size && series.getStartTime(i + 1) == time) return -1;
    return i;
  }

  // Search in chart coordinates, not elapsed milliseconds. Ignore blank future space.
  static int nearest(DrawContext ctx, double x) {
    var series = ctx.getDataContext().getDataSeries();
    int size = series.size();
    int low = 0, high = size;
    while (low < high) {
      int mid = (low + high) >>> 1;
      if (ctx.translateTimeD(series.getStartTime(mid)) < x) low = mid + 1;
      else high = mid;
    }
    int best = -1;
    double distance = Double.POSITIVE_INFINITY;
    for (int i = Math.max(0, low - 1); i <= Math.min(low, size - 1); i++) {
      long time = series.getStartTime(i);
      double delta = Math.abs(ctx.translateTimeD(time) - x);
      if (delta < distance && delta <= Math.max(0.75, ctx.getBarWidthAsDouble() * 0.55)) {
        best = i;
        distance = delta;
      }
    }
    return best < 0 ? -1 : uniqueIndex(series, series.getStartTime(best));
  }
}
