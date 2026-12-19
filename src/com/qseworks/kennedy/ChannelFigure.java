package com.qseworks.kennedy;

import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.common.SettingsBase;
import com.motivewave.platform.sdk.draw.Figure;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;
import static com.qseworks.kennedy.Channels.*;
import static com.qseworks.kennedy.KennedyChannelingAssistant.*;

/** One figure per study. Every layout reprojects the actual marked bars. */
final class ChannelFigure extends Figure {
  private static final Color PANEL = new Color(16, 28, 46, 242);
  private static final Color LIGHT = new Color(242, 248, 255);
  private static final Color MUTED = new Color(160, 179, 201);
  private static final Color AQUA = new Color(91, 219, 201);
  private static final Color ALERT = new Color(255, 180, 98);
  private static final Font FONT = new Font(Font.SANS_SERIF, Font.BOLD, 12);

  private final KennedyChannelingAssistant owner;
  final SettingsBase settings;
  volatile DrawContext context;
  private volatile View cached;

  ChannelFigure(KennedyChannelingAssistant owner, SettingsBase settings) {
    this.owner = owner;
    this.settings = settings;
  }

  record Controls(Rectangle panel, Rectangle pick, Rectangle back, Rectangle reset) {
    static Controls at(Rectangle bounds, boolean top) {
      int x = bounds.x + 9, y = bounds.y + (top ? 9 : bounds.height - 45);
      return new Controls(new Rectangle(x, y, 300, 36), new Rectangle(x + 83, y + 5, 95, 26),
          new Rectangle(x + 183, y + 5, 48, 26), new Rectangle(x + 236, y + 5, 58, 26));
    }
  }

  record Rail(Stage stage, Line2D line, boolean middle) {}
  record Mark(Slot slot, Point point, Rectangle label) {}
  record View(ChartState state, Controls controls, List<Mark> marks, List<Rail> rails) {
    Slot hitMark(double x, double y) {
      for (Mark mark : marks) {
        var point = mark.point;
        if (Math.hypot(point.x() - x, point.y() - y) <= 7 || mark.label.contains(x, y))
          return mark.slot;
      }
      return null;
    }
  }

  View view(DrawContext ctx) {
    var bounds = ctx.getBounds();
    var state = ChartState.read(ctx, settings);
    var controls = Controls.at(bounds, settings.is(TOP, false));
    var rails = new ArrayList<Rail>();
    for (Channel channel : state.channels()) {
      if (!settings.is(channel.stage().visibleKey(), true)) continue;
      for (int n = 0; n <= 2; n++) {
        if (n == 1 && !settings.is(MID, true)) continue;
        var line = channel.segment(bounds.getMinX(), bounds.getMaxX(), n * 0.5, settings.is(EXTEND, true));
        if (line != null && bounds.intersectsLine(line)) rails.add(new Rail(channel.stage(), line, n == 1));
      }
    }
    var marks = new ArrayList<Mark>();
    for (Slot slot : Slot.values()) {
      Point point = state.marks().get(slot);
      if (point == null || !bounds.contains(point.x(), point.y())) continue;
      var label = new Rectangle();
      if (settings.is(LABELS, true)) {
        boolean upper = switch (slot) {
          case P1, P3, A0, B -> state.rising();
          case P0, P2, A -> !state.rising();
        };
        int x = (int)Math.round(point.x()), y = (int)Math.round(point.y());
        int offset = upper ? -29 : 9;
        if (y + offset < bounds.y || y + offset + 20 > bounds.getMaxY()) offset = upper ? 9 : -29;
        int left = Math.max(bounds.x, Math.min(x - 14, bounds.x + bounds.width - 28));
        label.setBounds(left, y + offset, 28, 20);
      }
      marks.add(new Mark(slot, point, label));
    }
    var result = new View(state, controls, marks, rails);
    context = ctx;
    cached = result;
    return result;
  }

  @Override public boolean isVisible(DrawContext ctx) { return true; }

  @Override public void layout(DrawContext ctx) {
    setBounds(new Rectangle(ctx.getBounds()));
    view(ctx);
  }

  @Override public boolean contains(double x, double y, DrawContext ctx) {
    if (!ctx.getBounds().contains(x, y)) return false;
    if (owner.target() != null || owner.confirming()) return true;
    View v = cached;
    if (v == null || context != ctx) v = view(ctx);
    if (v.controls.panel.contains(x, y) || v.hitMark(x, y) != null) return true;
    for (Rail rail : v.rails) if (rail.line.ptSegDist(x, y) < 4) return true;
    return false;
  }

  @Override public String getPopupMessage(double x, double y, DrawContext ctx) {
    if (owner.target() != null) return null;
    var v = cached;
    if (v == null) return null;
    Slot slot = v.hitMark(x, y);
    if (slot != null) return slot.description + "   " + settings.getString(slot.key(), "") + "   ·   Click to move";
    if (v.controls.panel.contains(x, y)) return "Mark each pivot near the bar high or low. Click a label to move it.";
    for (Rail rail : v.rails) {
      if (rail.line.ptSegDist(x, y) < 4)
        return rail.stage.title + (rail.middle ? " midline" : " boundary");
    }
    return null;
  }

  @Override public void draw(Graphics2D graphics, DrawContext ctx) {
    Graphics2D g = (Graphics2D)graphics.create();
    try {
      var v = view(ctx);
      g.clip(ctx.getBounds());
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setFont(FONT);
      int width = Math.clamp(settings.getInteger(WIDTH, 2), 1, 5);
      var edge = new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
      var center = new BasicStroke(Math.max(1f, width * .65f), BasicStroke.CAP_BUTT,
          BasicStroke.JOIN_ROUND, 10, new float[]{6, 5}, 0);
      for (Rail rail : v.rails) {
        Color color = color(rail.stage);
        g.setColor(rail.middle ? new Color(color.getRed(), color.getGreen(), color.getBlue(), 165) : color);
        g.setStroke(rail.middle ? center : edge);
        g.draw(rail.line);
      }
      for (Mark mark : v.marks) {
        var p = mark.point;
        var dot = new Ellipse2D.Double(p.x() - 4, p.y() - 4, 8, 8);
        g.setColor(PANEL);
        g.fill(dot);
        g.setStroke(new BasicStroke(2));
        g.setColor(owner.target() == mark.slot ? AQUA : LIGHT);
        g.draw(dot);
        if (!mark.label.isEmpty()) pill(g, mark.label, mark.slot.name(), PANEL, g.getColor());
      }
      drawControls(g, v, ctx.getBounds());
    } finally {
      g.dispose();
    }
  }

  private Color color(Stage stage) { return settings.getColor(stage.colorKey(), stage.color); }

  private static void pill(Graphics2D g, Rectangle r, String text, Color fill, Color ink) {
    g.setColor(fill);
    g.fillRoundRect(r.x, r.y, r.width, r.height, 9, 9);
    var fm = g.getFontMetrics();
    g.setColor(ink);
    g.drawString(text, r.x + (r.width - fm.stringWidth(text)) / 2, r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent());
  }

  private void drawControls(Graphics2D g, View v, Rectangle bounds) {
    var state = v.state;
    var c = v.controls;
    var box = c.panel;
    g.setColor(PANEL);
    g.fillRoundRect(box.x, box.y, box.width, box.height, 12, 12);
    g.setColor(LIGHT);
    g.drawString("Kennedy", box.x + 12, box.y + 23);
    String label = owner.target() != null ? "Stop · " + owner.target()
        : state.wrongChart() ? "Paused" : state.next() == null ? "Marked" : "Mark " + state.next();
    boolean enabled = !state.wrongChart() && (state.next() != null || owner.target() != null);
    var button = new Color(44, 60, 82);
    pill(g, c.pick, label, enabled ? AQUA : button, enabled ? PANEL : LIGHT);
    pill(g, c.back, "Back", button, state.marks().isEmpty() ? MUTED : LIGHT);
    pill(g, c.reset, owner.confirming() ? "Clear?" : "Reset", button, owner.confirming() ? ALERT : LIGHT);

    String warning = owner.message().isEmpty() ? state.problem() : owner.message();
    if (owner.confirming()) warning = "Click Clear? to remove all pivots";
    if (!warning.isEmpty()) {
      var r = new Rectangle(box.x, box.y + (settings.is(TOP, false) ? 40 : -30),
          g.getFontMetrics().stringWidth(warning) + 24, 26);
      pill(g, r, warning, PANEL, ALERT);
    }
    if (!settings.is(LEGEND, true) || state.channels().isEmpty()) return;
    int x = box.x + box.width + 6;
    for (var channel : state.channels()) {
      var stage = channel.stage();
      if (!settings.is(stage.visibleKey(), true)) continue;
      String text = stage.hint(state.rising());
      int width = g.getFontMetrics().stringWidth(text) + 34;
      if (x + width > bounds.getMaxX()) break;
      g.setColor(PANEL);
      g.fillRoundRect(x, box.y, width, box.height, 12, 12);
      g.setColor(color(stage));
      g.fillRoundRect(x + 10, box.y + 10, 5, 16, 4, 4);
      g.setColor(LIGHT);
      g.drawString(text, x + 22, box.y + 23);
      x += width + 5;
    }
  }
}
