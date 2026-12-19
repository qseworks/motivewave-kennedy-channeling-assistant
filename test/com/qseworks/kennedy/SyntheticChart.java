package com.qseworks.kennedy;

import com.motivewave.platform.sdk.common.BarSize;
import com.motivewave.platform.sdk.common.DataContext;
import com.motivewave.platform.sdk.common.DataSeries;
import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.common.Instrument;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.function.BiFunction;
import javax.imageio.ImageIO;

/** Fictional OHLC bars. The only market and chart services in the headless test. */
final class SyntheticChart {
  static final int[] BARS = {3, 13, 20, 38, 45, 51};
  static final int[] PRICES = {96, 111, 103, 132, 119, 126};
  final long[] times = new long[64];
  final double[] open = new double[64], close = new double[64], high = new double[64], low = new double[64];
  final Rectangle bounds = new Rectangle(0, 0, 1160, 590);
  final boolean bullish;
  final DataContext data;
  final DataSeries series;
  final DrawContext ctx;
  double spacing = 17, left = 35, scale = 10;
  String symbol = "SYNTH";
  boolean rth = true, logarithmic;
  int first, count = times.length;

  SyntheticChart(boolean bullish) {
    this.bullish = bullish;
    int[] k = {0, 3, 13, 20, 38, 45, 51, 56, 63};
    double[] v = {102, 97, 110, 104, 131, 120, 125, 117.5, 134};
    LocalDate date = LocalDate.of(2026, 1, 5);
    for (int i = 0, leg = 1; i < times.length; i++) {
      while (date.getDayOfWeek().getValue() > 5) date = date.plusDays(1);
      times[i] = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
      date = date.plusDays(1);
      if (i > k[leg]) leg++;
      double trend = v[leg - 1] + (v[leg] - v[leg - 1]) * (i - k[leg - 1]) / (k[leg] - k[leg - 1]);
      double center = trend + Math.sin(i * 1.7) * 0.67;
      double body = (trend > v[leg - 1] ? 0.49 : -0.49) + Math.sin(i * 2.37) * 0.9;
      open[i] = center - body;
      close[i] = center + body;
      low[i] = Math.min(open[i], close[i]) - 0.58;
      high[i] = Math.max(open[i], close[i]) + 0.58;
      int n = Arrays.binarySearch(BARS, i);
      if (n >= 0) {
        int direction = n % 2 == 0 ? 1 : -1;
        open[i] = PRICES[n] + direction * 1.7;
        close[i] = PRICES[n] + direction * 0.72;
        low[i] = Math.min(PRICES[n], PRICES[n] + direction * 2.4);
        high[i] = Math.max(PRICES[n], PRICES[n] + direction * 2.4);
      }
      if (!bullish) {
        double h = high[i];
        high[i] = price(low[i]);
        low[i] = price(h);
        open[i] = price(open[i]);
        close[i] = price(close[i]);
      }
    }
    var instrument = proxy(Instrument.class, (method, a) -> switch (method) {
      case "getSymbol" -> symbol;
      case "getTickSize" -> 0.01;
      case "round" -> Math.round((double)a[0] * 100) / 100.0;
      default -> throw new AssertionError(method);
    });
    var size = BarSize.day(1);
    series = proxy(DataSeries.class, (method, a) -> switch (method) {
      case "size" -> count - first;
      case "hasData" -> count > 0;
      case "getStartTime" -> times[first + (int)a[0]];
      case "findIndex" -> Arrays.binarySearch(times, first, count, (long)a[0]) - first;
      case "getBarSize" -> size;
      case "getHigh" -> (float)high[first + (int)a[0]];
      case "getLow" -> (float)low[first + (int)a[0]];
      default -> throw new AssertionError(method);
    });
    data = proxy(DataContext.class, (method, a) -> switch (method) {
      case "getDataSeries" -> series;
      case "getInstrument" -> instrument;
      case "isRTH" -> rth;
      default -> throw new AssertionError(method);
    });
    ctx = proxy(DrawContext.class, (method, a) -> switch (method) {
      case "getDataContext" -> data;
      case "getBounds" -> bounds;
      case "translateTimeD" -> x(Arrays.binarySearch(times, (long)a[0]));
      case "translateValueD" -> y((double)a[0]);
      case "getBarWidthAsDouble" -> spacing;
      default -> throw new AssertionError(method);
    });
  }

  private static <T> T proxy(Class<T> type, BiFunction<String, Object[], Object> execute) {
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
        (p, m, a) -> execute.apply(m.getName(), a)));
  }

  double price(double p) { return bullish ? p : 230 - p; }
  double x(int i) { return left + i * spacing; }
  double y(double p) { return 277 - scale * (logarithmic ? 115 * Math.log(p / 115) : p - 115); }
  Point at(int i, double price) { return new Point((int)Math.round(x(i)), (int)Math.round(y(price))); }
  Point pivot(int n) { return at(BARS[n], price(PRICES[n])); }

  void render(ChannelFigure figure, Path file) throws java.io.IOException {
    var image = new BufferedImage(1218, bounds.height + 64, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new Color(0x0D1727));
    g.fillRect(0, 0, image.getWidth(), image.getHeight());
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
    g.setColor(new Color(0xEFF7FF));
    g.drawString("Kennedy Channeling Assistant", 22, 37);
    g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
    g.setColor(new Color(0xAEC2DA));
    g.drawString((bullish ? "Rising" : "Falling") + " impulse   /   Synthetic daily bars", 900, 37);
    g.translate(0, 64);
    g.setColor(new Color(0x111E31));
    g.fillRect(0, 0, bounds.width, bounds.height);
    g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
    for (int p = 90; p <= 140; p += 5) {
      int y = (int)y(p);
      g.setColor(new Color(0x25364C));
      g.drawLine(0, y, bounds.width, y);
      g.setColor(new Color(0xA7B9D0));
      g.drawString(Integer.toString(p), bounds.width + 14, y + 5);
    }
    g.setStroke(new BasicStroke(1.5f));
    for (int i = 0; i < count; i++) {
      g.setColor(new Color(open[i] < close[i] ? 0x5ED4B7 : 0xEF7B85));
      int x = (int)x(i);
      g.drawLine(x, (int)y(high[i]), x, (int)y(low[i]));
      g.fillRoundRect(x - 5, (int)Math.min(y(open[i]), y(close[i])), 10,
          Math.max(2, (int)Math.abs(y(close[i]) - y(open[i]))), 2, 2);
    }
    figure.layout(ctx);
    figure.draw(g, ctx);
    g.dispose();
    ImageIO.write(image, "png", file.toFile());
  }
}
