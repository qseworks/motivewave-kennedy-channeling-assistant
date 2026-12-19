package com.qseworks.kennedy;

import com.motivewave.platform.sdk.common.DataContext;
import com.motivewave.platform.sdk.common.Defaults;
import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.common.SettingsBase;
import com.motivewave.platform.sdk.common.desc.BooleanDescriptor;
import com.motivewave.platform.sdk.common.desc.ColorDescriptor;
import com.motivewave.platform.sdk.common.desc.IntegerDescriptor;
import com.motivewave.platform.sdk.common.desc.StringDescriptor;
import com.motivewave.platform.sdk.common.menu.Menu;
import com.motivewave.platform.sdk.common.menu.MenuDescriptor;
import com.motivewave.platform.sdk.common.menu.MenuItem;
import com.motivewave.platform.sdk.common.menu.MenuSeparator;
import com.motivewave.platform.sdk.study.Study;
import com.motivewave.platform.sdk.study.StudyHeader;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import static com.qseworks.kennedy.Channels.*;

@StudyHeader(namespace="com.qseworks", id="KENNEDY_CHANNELING_ASSISTANT",
    name="Kennedy Channeling Assistant", label="Kennedy Channels", menu="QSE Works",
    desc="Mark P0, P1, P2, P3, A and B on the chart. Use linear prices and standard time bars.",
    overlay=true, signals=false, strategy=false, supportsBarUpdates=false)
public class KennedyChannelingAssistant extends Study {
  static final String MID = "midlines", EXTEND = "extend", WIDTH = "width",
      LABELS = "labels", LEGEND = "legend", TOP = "top";

  enum Snap { NEAREST, HIGH, LOW }
  private volatile ChannelFigure figure;
  private volatile Slot target;
  private volatile boolean sequence;
  private volatile boolean confirmReset;
  private volatile String message = "";

  @Override public void initialize(Defaults defaults) {
    var sd = createSD();
    var display = sd.addTab("Display");
    var colors = display.addGroup("Channels");
    for (Stage stage : Stage.values()) {
      colors.addRow(new BooleanDescriptor(stage.visibleKey(), stage.title, true),
          new ColorDescriptor(stage.colorKey(), "Color", stage.color));
    }
    var style = display.addGroup("Lines and labels");
    style.addRow(new IntegerDescriptor(WIDTH, "Line width", 2, 1, 5, 1));
    style.addRow(new BooleanDescriptor(MID, "Show dashed midlines", true));
    style.addRow(new BooleanDescriptor(EXTEND, "Project to right edge", true));
    style.addRow(new BooleanDescriptor(LABELS, "Show pivot labels", true));
    style.addRow(new BooleanDescriptor(LEGEND, "Show breakout hypotheses", true));
    style.addRow(new BooleanDescriptor(TOP, "Move controls to top left", false));
    var pivots = sd.addTab("Pivots");
    var fields = pivots.addGroup("UTC bar start and price, e.g. 2026-01-05T14:30:00Z 102.50");
    for (Slot slot : Slot.values()) {
      var field = new StringDescriptor(slot.key(), slot + "   " + slot.description, "");
      field.setAllowUserDefaults(false);
      field.setDescription(slot == Slot.A0 ? "Optional. Leave blank to start A at P3."
          : "Use the exact bar start in UTC or epoch milliseconds, a space and a price.");
      fields.addRow(field);
    }
    var scope = new StringDescriptor(ChartState.SERIES, "Marked series", "");
    scope.setAllowUserDefaults(false);
    sd.addInvisibleSetting(scope);
    sd.addQuickSettings(MID, EXTEND, LABELS);
    createRD();
  }

  @Override public void onNewDataSeries(DataContext ctx) {
    cancel();
    figure = null;
    super.onNewDataSeries(ctx);
  }

  @Override public void clearState() {
    figure = null;
    super.clearState();
  }

  @Override public void destroy() {
    cancel();
    figure = null;
    super.destroy();
  }

  // Chart interaction needs only the SDK's setting values and update listeners.
  SettingsBase preferences() { return getSettings(); }

  @Override protected void calculateValues(DataContext ctx) {
    var replacement = new ChannelFigure(this, preferences());
    figure = replacement;
    setFigures(List.of(replacement));
  }

  @Override public void onSettingsUpdated(DataContext ctx) {
    message = "";
    calculateValues(ctx);
  }

  Slot target() { return target; }
  boolean confirming() { return confirmReset; }
  String message() { return message; }

  private void cancel() {
    target = null;
    sequence = false;
    confirmReset = false;
    message = "";
  }

  private void arm(Slot slot, boolean sequential) {
    cancel();
    target = slot;
    sequence = sequential;
    notifyRedraw();
  }

  private void changed(SettingsBase settings) {
    settings.notifyUpdated();
    notifyRedraw();
  }

  private void remove(SettingsBase settings, Slot slot) {
    cancel();
    settings.setValue(slot.key(), "");
    if (ChartState.fields(settings).isEmpty()) settings.setValue(ChartState.SERIES, "");
    changed(settings);
  }

  private void removeLast(SettingsBase settings) {
    var values = ChartState.fields(settings);
    if (values.isEmpty()) return;
    remove(settings, values.keySet().stream().max(Slot::compareTo).orElseThrow());
  }

  private void reset(SettingsBase settings) {
    if (!confirmReset) {
      cancel();
      confirmReset = true;
      notifyRedraw();
      return;
    }
    cancel();
    for (Slot slot : Slot.values()) settings.setValue(slot.key(), "");
    settings.setValue(ChartState.SERIES, "");
    changed(settings);
  }

  private void warn(String warning) {
    message = warning;
    notifyRedraw();
  }

  private void place(DrawContext ctx, SettingsBase settings, Point click, Slot slot, Snap snap) {
    var before = ChartState.read(ctx, settings);
    if (before.wrongChart()) { cancel(); warn(before.problem()); return; }
    int index = ChartState.nearest(ctx, click.x);
    if (index < 0) { warn("Choose a loaded bar with a unique time"); return; }
    var series = ctx.getDataContext().getDataSeries();
    double high = series.getHigh(index), low = series.getLow(index);
    if (!Double.isFinite(high) || !Double.isFinite(low) || high < low) {
      warn("Bar has no usable high or low");
      return;
    }
    boolean upper = snap == Snap.HIGH || (snap == Snap.NEAREST
        && Math.abs(ctx.translateValueD(high) - click.y) <= Math.abs(ctx.translateValueD(low) - click.y));
    double price = upper ? high : low;
    var instrument = ctx.getDataContext().getInstrument();
    if (instrument != null && instrument.getTickSize() > 0) price = instrument.round(price);
    if (!Double.isFinite(price)) { warn("Check bar price"); return; }
    var values = ChartState.fields(settings);
    String saved = new Pivot(series.getStartTime(index), price).encode();
    values.put(slot, saved);
    var after = ChartState.resolve(ctx, values);
    if (!after.problem().isEmpty() && (before.problem().isEmpty()
        || !after.marks().containsKey(slot) || after.marks().size() < before.marks().size())) {
      warn(after.problem());
      return;
    }
    settings.setValue(ChartState.SERIES, ChartState.seriesKey(ctx));
    settings.setValue(slot.key(), saved);
    message = "";
    target = sequence ? after.next() : null;
    if (target == null) sequence = false;
    changed(settings);
  }

  @Override public boolean onClick(Point p, int flags) {
    var active = figure;
    if (active == null || active.context == null) return true;
    var ctx = active.context;
    var settings = active.settings;
    var view = active.view(ctx);
    var controls = view.controls();
    if (controls.reset().contains(p)) reset(settings);
    else if (confirmReset) arm(null, false);
    else if (controls.back().contains(p)) {
      if (!view.state().wrongChart()) removeLast(settings);
    } else if (controls.pick().contains(p)) {
      arm(target == null ? view.state().next() : null, true);
    } else if (controls.panel().contains(p)) return true;
    else if (target != null && ctx.getBounds().contains(p)) place(ctx, settings, p, target, Snap.NEAREST);
    else {
      Slot hit = view.hitMark(p.x, p.y);
      if (hit == null) return true;
      arm(hit, false);
    }
    return false; // consume only study actions
  }

  @Override public MenuDescriptor onMenu(String plotName, Point p, DrawContext ctx) {
    var active = figure;
    if (active == null) return null;
    var settings = active.settings;
    var state = ChartState.read(ctx, settings);
    var items = new ArrayList<MenuItem>();
    if (target != null && !state.wrongChart()) {
      Slot current = target;
      var click = new Point(p);
      items.add(new MenuItem("Set " + current + " at high", () -> place(ctx, settings, click, current, Snap.HIGH)));
      items.add(new MenuItem("Set " + current + " at low", () -> place(ctx, settings, click, current, Snap.LOW)));
      items.add(new MenuItem("Stop marking", () -> arm(null, false)));
    } else if (state.next() != null) {
      items.add(new MenuItem("Mark from " + state.next(), () -> arm(state.next(), true)));
    }
    var edit = new ArrayList<MenuItem>();
    for (Slot slot : Slot.values()) {
      if (state.marks().containsKey(slot) || slot == Slot.A0 && state.marks().containsKey(Slot.P3))
        edit.add(new MenuItem(slot + "   " + slot.description, () -> arm(slot, false)));
    }
    if (!edit.isEmpty()) items.add(new Menu("Move pivot", edit));
    if (!state.wrongChart() && ChartState.fields(settings).containsKey(Slot.A0))
      items.add(new MenuItem("Use P3 as A origin", () -> remove(settings, Slot.A0)));
    if (!state.wrongChart() && !ChartState.fields(settings).isEmpty())
      items.add(new MenuItem("Remove last pivot", () -> removeLast(settings)));
    items.add(new MenuItem(confirmReset ? "Confirm reset" : "Reset pivots…", () -> reset(settings)));
    items.add(new MenuSeparator());
    return new MenuDescriptor(items, true);
  }
}
