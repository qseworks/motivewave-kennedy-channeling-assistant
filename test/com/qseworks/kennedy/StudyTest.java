package com.qseworks.kennedy;

import com.motivewave.platform.sdk.common.SettingsBase;
import com.motivewave.platform.sdk.common.menu.Menu;
import com.motivewave.platform.sdk.common.menu.MenuItem;
import java.awt.Point;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarFile;
import static com.qseworks.kennedy.Channels.*;
import static com.qseworks.kennedy.SyntheticChart.*;

public final class StudyTest {
  private static int checks;

  // The workstation provides Settings and a repaint service only after UI startup.
  // Substitute those two desktop services, retaining SDK serialization and callbacks.
  static final class Headless extends KennedyChannelingAssistant {
    final SettingsBase prefs;
    int redraws;
    Headless(SyntheticChart chart) {
      initialize(null);
      prefs = new SettingsBase(getSettingsDescriptor());
      onNewDataSeries(chart.data);
    }
    @Override SettingsBase preferences() { return prefs; }
    @Override protected void notifyRedraw() { redraws++; }
    ChannelFigure figure() {
      check(getFigures().size() == 1, "exactly one figure");
      return (ChannelFigure)getFigures().get(0);
    }
    ChannelFigure.View view(SyntheticChart chart) {
      var f = figure();
      f.layout(chart.ctx);
      return f.view(chart.ctx);
    }
    void click(SyntheticChart chart, Point p) {
      var f = figure();
      f.layout(chart.ctx);
      check(f.contains(p.x, p.y, chart.ctx), "hit test " + p);
      check(!onClick(p, 0), "study consumes its own click");
    }
    void button(SyntheticChart chart, Rectangle r) {
      click(chart, new Point((int)r.getCenterX(), (int)r.getCenterY()));
    }
    void menu(SyntheticChart chart, Point pt, String text) {
      var items = onMenu("Price", pt, chart.ctx).getMenuItems();
      MenuItem item = find(items, text);
      check(item != null, "menu " + text);
      item.getAction().run();
    }
    private static MenuItem find(List<?> items, String text) {
      for (Object obj : items) {
        MenuItem item = (MenuItem)obj;
        if (item.getText() != null && item.getText().startsWith(text)) return item;
        if (item instanceof Menu menu) {
          var child = find(menu.getItems(), text);
          if (child != null) return child;
        }
      }
      return null;
    }
  }

  private static void check(boolean value, String message) {
    checks++;
    if (!value) throw new AssertionError(message);
  }

  private static void near(double a, double b) {
    check(Math.abs(a - b) < 1e-7, a + " != " + b);
  }

  private static void packageCheck() throws Exception {
    var type = KennedyChannelingAssistant.class;
    var jar = Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    check(jar.getFileName().toString().equals("KennedyChannelingAssistant.jar"), "loaded release JAR");
    try (var file = new JarFile(jar.toFile())) {
      for (var entry : file.stream().filter(e -> !e.isDirectory()).toList()) {
        check(entry.getName().matches("com/qseworks/kennedy/[A-Za-z0-9$]+[.]class"), "study classes only");
        byte[] bytes = file.getInputStream(entry).readNBytes(8);
        check(bytes[6] == 0 && bytes[7] == 69, "Java 25 bytecode");
      }
    }
    var study = type.getConstructor().newInstance();
    var header = study.getHeader();
    check(header.overlay() && !header.signals() && !header.strategy(), "overlay only");
    check(header.name().equals("Kennedy Channeling Assistant"), "discoverable name");
    check(header.menu().equals("qseworks"), "study menu");
    study.initialize(null);
    for (Slot slot : Slot.values())
      check(!study.getSettingsDescriptor().getSetting(slot.key()).isAllowUserDefaults(), "per-instance anchors");
    System.out.println("PASS  Packaged entry point, descriptors and Java 25 classes");
  }

  private static void geometry(SyntheticChart chart, ChartState state) {
    check(state.channels().size() == 3 && state.problem().isEmpty(), "three complete channels");
    int[][] references = {{0, 2, 1}, {1, 3, 2}, {3, 5, 4}};
    for (int i = 0; i < references.length; i++) {
      var channel = state.channels().get(i);
      check(channel.stage() == Stage.values()[i], "channel order");
      for (int j = 0; j < 3; j++) {
        int n = references[i][j];
        near(channel.yAt(chart.x(BARS[n]), j == 2 ? 1 : 0), chart.y(chart.price(PRICES[n])));
      }
      for (double x : new double[]{0, 351.5, 832, 1159}) {
        near(channel.yAt(x, .5), (channel.yAt(x, 0) + channel.yAt(x, 1)) / 2);
        for (double f : new double[]{0, .5, 1})
          near((channel.yAt(x + 10, f) - channel.yAt(x, f)) / 10, channel.slope());
      }
      check(channel.stage().upper(state.rising()) == (i == 1 ? !chart.bullish : chart.bullish), "breakout side");
      check(channel.stage().wave == 3 + i, "hypothesis");
    }
  }

  private static Headless mark(SyntheticChart chart) {
    var s = new Headless(chart);
    var controls = s.view(chart).controls();
    check(!s.figure().contains(700, 300, chart.ctx), "unused plot is free");
    check(s.onClick(new Point(700, 300), 0), "normal click passes through");
    s.button(chart, controls.pick());
    int[] counts = {0, 0, 1, 2, 2, 3};
    for (int i = 0; i < 6; i++) {
      if (i == 2) {
        var saved = s.prefs.toJson();
        s.click(chart, chart.pivot(0));
        check(!s.message().isEmpty() && saved.equals(s.prefs.toJson()), "refuse out-of-order placement");
        s.click(chart, new Point(1155, 218));
        check(!s.message().isEmpty() && saved.equals(s.prefs.toJson()), "ignore future blank area");
      }
      s.click(chart, chart.pivot(i));
      var state = s.view(chart).state();
      check(state.channels().size() == counts[i], "progressive drawing after " + i + " " + state.problem());
      check(state.marks().size() == i + 1, "saved mark");
    }
    check(s.target() == null && s.redraws > 0, "finished and disarmed");
    geometry(chart, s.view(chart).state());
    return s;
  }

  private static void chartTests(boolean rising, Path output) throws Exception {
    var c = new SyntheticChart(rising);
    var s = mark(c);
    c.render(s.figure(), output.resolve(rising ? "bullish.png" : "bearish.png"));
    check(s.view(c).rails().size() == 9, "three channels with midlines");
    var saved = s.prefs.toJson();
    var restored = new Headless(c);
    restored.prefs.fromJson(saved);
    restored.onNewDataSeries(c.data);
    geometry(c, restored.view(c).state());
    check(saved.equals(restored.prefs.toJson()), "SDK setting round-trip");
    var old = restored.figure();
    restored.onDataSeriesUpdated(c.data);
    check(old != restored.figure(), "replace instead of appending");
    restored.onSettingsUpdated(c.data);
    restored.onDataSeriesUpdated(c.data);
    c.left = -283.125;
    c.spacing = 23.375;
    c.scale = 13.5;
    restored.onDataSeriesMoved(c.data);
    geometry(c, restored.view(c).state());
    check(restored.view(c).marks().size() < 6, "offscreen marks clipped");
    c.logarithmic = true;
    geometry(c, restored.view(c).state()); // Only verifies transformed screen space.
    c.logarithmic = false;
    c.left = 35;
    c.spacing = 17;
    c.scale = 10;
    s.prefs.setValue(KennedyChannelingAssistant.MID, false);
    check(s.view(c).rails().size() == 6 && s.view(c).rails().stream().noneMatch(ChannelFigure.Rail::middle), "midline off");
    s.prefs.setValue(KennedyChannelingAssistant.EXTEND, false);
    for (var rail : s.view(c).rails()) {
      var ch = s.view(c).state().channels().get(rail.stage().ordinal());
      near(rail.line().getX2(), ch.end().x());
    }
    s.prefs.setValue(Stage.BASE.visibleKey(), false);
    check(s.view(c).rails().size() == 4, "hide single stage");
    s.prefs.setValue(KennedyChannelingAssistant.LABELS, false);
    check(s.view(c).marks().stream().allMatch(m -> m.label().isEmpty()), "labels off");

    c.first = 2;
    restored.onDataSeriesUpdated(c.data);
    geometry(c, restored.view(c).state());
    c.first = 0;
    restored.onDataSeriesUpdated(c.data);
    geometry(c, restored.view(c).state());
    c.count = BARS[5];
    check(restored.view(c).state().channels().size() == 2 && restored.view(c).rails().size() == 6, "B unloaded");
    c.count = 0;
    check(restored.view(c).rails().isEmpty(), "no data");
    c.count = c.times.length;
    long oldTime = c.times[BARS[2] + 1];
    c.times[BARS[2] + 1] = c.times[BARS[2]];
    check(restored.view(c).rails().isEmpty(), "ambiguous bar time");
    c.times[BARS[2] + 1] = oldTime;
    c.symbol = "OTHER";
    check(restored.view(c).state().wrongChart() && restored.view(c).rails().isEmpty(), "wrong instrument");
    c.symbol = "SYNTH";
    c.rth = false;
    check(restored.view(c).state().wrongChart(), "wrong session");
    c.rth = true;
    geometry(c, restored.view(c).state());
    restored.clearState();
    check(restored.getFigures().isEmpty() && restored.onClick(c.pivot(1), 0), "discard stale hit targets");
    restored.onDataSeriesUpdated(c.data);
    check(restored.view(c).rails().size() == 9, "restore after invalidation");
    restored.destroy();
    check(restored.getFigures().isEmpty() && restored.onClick(c.pivot(1), 0), "destroy drops figure and hits");
    System.out.println("PASS  " + (rising ? "Bullish" : "Bearish") + " placement, geometry, projection, zoom, reload and replacement");
  }

  private static void edits() {
    var c = new SyntheticChart(true);
    var s = mark(c);
    var controls = s.view(c).controls();
    s.click(c, c.pivot(2));
    check(s.target() == Slot.P2, "select pivot for editing");
    s.click(c, c.at(21, c.low[21]));
    check(s.target() == null && s.view(c).state().marks().get(Slot.P2).x() == c.x(21), "move existing pivot");
    s.menu(c, c.pivot(3), "A0 ");
    s.menu(c, c.at(39, c.low[39]), "Set A0 at high");
    near(s.view(c).state().channels().get(2).start().x(), c.x(39));
    check(s.view(c).state().channels().size() == 3, "override A origin");
    s.menu(c, c.pivot(3), "Use P3");
    near(s.view(c).state().channels().get(2).start().x(), c.x(BARS[3]));
    s.button(c, controls.back());
    check(s.view(c).state().next() == Slot.B && s.view(c).rails().size() == 6, "remove B");
    s.button(c, controls.pick());
    s.menu(c, c.pivot(5), "Set B at low");
    near(Pivot.parse(s.prefs.getString(Slot.B.key())).price(), 123.6);
    s.button(c, controls.reset());
    check(s.confirming() && !s.view(c).rails().isEmpty(), "first reset waits");
    s.button(c, controls.reset());
    check(s.view(c).rails().isEmpty() && ChartState.fields(s.prefs).isEmpty(), "no ghost after reset");
    check(s.prefs.getString(ChartState.SERIES).isEmpty(), "scope cleared");
    System.out.println("PASS  Editing, alternate A origin, explicit high/low, Back and Reset");
  }

  private static void style() {
    var c = new SyntheticChart(true);
    var s = mark(c);
    s.prefs.setValue(KennedyChannelingAssistant.TOP, true);
    check(s.view(c).controls().panel().getY() < 15, "controls moved");
    var color = new java.awt.Color(0xCCD911);
    s.prefs.setValue(Stage.BASE.colorKey(), color);
    s.prefs.setValue(KennedyChannelingAssistant.WIDTH, 4);
    var image = new java.awt.image.BufferedImage(c.bounds.width, c.bounds.height, 1);
    var g = image.createGraphics();
    var originalStroke = g.getStroke();
    var originalColor = g.getColor();
    s.figure().draw(g, c.ctx);
    check(g.getStroke().equals(originalStroke) && g.getColor().equals(originalColor), "graphics state restored");
    double expectedY = s.view(c).state().channels().getFirst().yAt(c.x(9), 0);
    check(image.getRGB((int)c.x(9), (int)expectedY) == color.getRGB(), "configured base color rendered");
    g.dispose();
    System.out.println("PASS  Configurable colors, controls and graphics isolation");
  }

  private static void invalid() {
    var c = new SyntheticChart(false);
    var s = mark(c);
    var fields = ChartState.fields(s.prefs);
    for (String bad : Arrays.asList("nonsense", "0 NaN", "12 Infinity", "0 -Infinity",
        c.times[2] + " 93", c.times[13] + " 98", (c.times[20] + 1) + " 103", "")) {
      s.prefs.setValue(Slot.P2.key(), bad);
      var view = s.view(c);
      check(!view.state().problem().isEmpty() && view.rails().isEmpty(), "reject invalid P2 " + bad);
    }
    fields.forEach((slot, text) -> s.prefs.setValue(slot.key(), text));
    s.prefs.setValue(Slot.P1.key(), c.times[13] + " " + c.price(PRICES[0]));
    check(s.view(c).rails().isEmpty(), "zero first wave");
    s.prefs.setValue(Slot.P0.key(), c.times[3] + " 103");
    s.prefs.setValue(Slot.P1.key(), c.times[13] + " 113");
    s.prefs.setValue(Slot.P2.key(), c.times[20] + " 120");
    check(s.view(c).state().problem().contains("width") && s.view(c).rails().isEmpty(), "collinear");
    s.prefs.setValue(Slot.P2.key(), c.times[20] + " 103");
    check(s.view(c).state().channels().getFirst().slope() == 0, "valid horizontal baseline");
    s.prefs.setValue(Slot.A.key(), "");
    check(s.view(c).state().channels().size() == 2, "A required, B cannot replace A");
    System.out.println("PASS  Manual settings, missing, malformed, unordered and degenerate pivots");
  }

  public static void main(String[] args) throws Exception {
    packageCheck();
    chartTests(true, Path.of(args[0]));
    chartTests(false, Path.of(args[0]));
    edits();
    style();
    invalid();
    System.out.println("PASS  " + checks + " checks");
  }
}
