package ir.fusionir.analysis;

import ir.fusionir.evaluation.EvaluationReport;
import ir.fusionir.retrieval.RetrievalMethod.Id;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 使用 JDK 內建 Graphics2D 繪製實驗結果 PNG 圖表。 */
public final class ChartRenderer {

    private static final Color BG_COLOR = Color.WHITE;
    private static final Color AXIS_COLOR = new Color(60, 60, 60);
    private static final Color GRID_COLOR = new Color(225, 228, 232);
    private static final Color TEXT_COLOR = new Color(33, 37, 41);
    private static final Color LEADER_COLOR = new Color(140, 148, 158);
    private static final Color LABEL_BG = new Color(255, 255, 255, 225);

    private static final String FONT_FAMILY = pickFontFamily();

    private static final Map<Id, Color> METHOD_COLORS = Map.of(
            Id.TF_IDF, new Color(78, 121, 167),
            Id.BM25, new Color(242, 142, 43),
            Id.SEMANTIC, new Color(89, 161, 79),
            Id.HYBRID, new Color(225, 87, 89)
    );

    private ChartRenderer() {
    }

    public record MethodLatencyPoint(Id method, double ndcg, double p95Ms) {
    }

    public record QueryTypeDelta(String group, int count, double vsBm25, double vsSemantic) {
    }

    private static String pickFontFamily() {
        try {
            Set<String> available = new HashSet<>(Arrays.asList(
                    GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            for (String candidate : List.of(
                    "Microsoft JhengHei",
                    "Microsoft JhengHei UI",
                    "Noto Sans CJK TC",
                    "PingFang TC",
                    "SimHei")) {
                if (available.contains(candidate)) {
                    return candidate;
                }
            }
        } catch (Throwable ignored) {
            // Headless 或無系統字型時退回預設 SANS_SERIF
        }
        return Font.SANS_SERIF;
    }

    private static Font font(int style, int size) {
        return new Font(FONT_FAMILY, style, size);
    }

    public static void renderQualityComparison(
            Path outputFile, int cutoff, List<EvaluationReport.MethodMetrics> metrics) throws IOException {
        int width = 960;
        int height = 560;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createGraphics(img, width, height);
        try {
            drawTitle(g, width, "Retrieval Quality Comparison (@" + cutoff + ")");

            int left = 80;
            int right = width - 40;
            int top = 75;
            int bottom = height - 95;
            int plotW = right - left;
            int plotH = bottom - top;

            drawYGrid(g, left, right, top, bottom, 0.0, 1.0, 5, "%.1f");

            String[] metricNames = {"NDCG@" + cutoff, "Precision@" + cutoff, "Recall@" + cutoff, "MAP@" + cutoff};
            int groups = metricNames.length;
            int series = metrics.size();
            double groupWidth = (double) plotW / groups;
            int barWidth = Math.max(12, Math.min(36, (int) (groupWidth * 0.7 / Math.max(1, series))));
            int totalBarsWidth = barWidth * series + Math.max(0, series - 1) * 4;

            Font labelFont = font(Font.PLAIN, 12);
            Font valFont = font(Font.PLAIN, 10);
            for (int gIdx = 0; gIdx < groups; gIdx++) {
                double groupCenter = left + (gIdx + 0.5) * groupWidth;
                int startX = (int) Math.round(groupCenter - totalBarsWidth / 2.0);

                g.setColor(TEXT_COLOR);
                g.setFont(labelFont);
                drawCenteredString(g, metricNames[gIdx], (int) groupCenter, bottom + 22);

                for (int sIdx = 0; sIdx < series; sIdx++) {
                    EvaluationReport.MethodMetrics m = metrics.get(sIdx);
                    double val = switch (gIdx) {
                        case 0 -> m.meanNdcg();
                        case 1 -> m.meanPrecision();
                        case 2 -> m.meanRecall();
                        default -> m.meanAveragePrecision();
                    };
                    int barH = (int) Math.round(Math.max(0.0, Math.min(1.0, val)) * plotH);
                    int x = startX + sIdx * (barWidth + 4);
                    int y = bottom - barH;

                    g.setColor(METHOD_COLORS.getOrDefault(m.method(), Color.GRAY));
                    g.fillRect(x, y, barWidth, barH);

                    g.setColor(TEXT_COLOR);
                    g.setFont(valFont);
                    drawCenteredString(g, String.format(Locale.ROOT, "%.3f", val), x + barWidth / 2, y - 5);
                }
            }

            int legendX = left;
            int legendY = height - 42;
            g.setFont(labelFont);
            for (EvaluationReport.MethodMetrics m : metrics) {
                g.setColor(METHOD_COLORS.getOrDefault(m.method(), Color.GRAY));
                g.fillRect(legendX, legendY, 14, 14);
                g.setColor(TEXT_COLOR);
                g.drawString(m.method().name(), legendX + 20, legendY + 12);
                legendX += 115;
            }
        } finally {
            g.dispose();
        }
        savePng(img, outputFile);
    }

    public static void renderNdcgVsLatency(
            Path outputFile, int cutoff, List<MethodLatencyPoint> points) throws IOException {
        int width = 960;
        int height = 560;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createGraphics(img, width, height);
        try {
            drawTitle(g, width, "NDCG@" + cutoff + " vs. p95 Query Latency (ms)");

            int left = 95;
            int right = width - 60;
            int top = 75;
            int bottom = height - 85;
            int plotW = right - left;
            int plotH = bottom - top;

            double maxLatency = 1.0;
            for (MethodLatencyPoint p : points) {
                maxLatency = Math.max(maxLatency, p.p95Ms());
            }
            maxLatency *= 1.20;

            drawYGrid(g, left, right, top, bottom, 0.0, 1.0, 5, "%.1f");
            drawYAxisTitle(g, "NDCG@" + cutoff, 28, top + plotH / 2);

            g.setFont(font(Font.PLAIN, 11));
            for (int i = 0; i <= 5; i++) {
                double xVal = maxLatency * i / 5.0;
                int x = left + (int) Math.round(plotW * i / 5.0);
                g.setColor(GRID_COLOR);
                g.drawLine(x, top, x, bottom);
                g.setColor(TEXT_COLOR);
                drawCenteredString(g, String.format(Locale.ROOT, "%.2f", xVal), x, bottom + 18);
            }
            g.setFont(font(Font.PLAIN, 12));
            drawCenteredString(g, "p95 Latency (ms)", left + plotW / 2, bottom + 44);

            List<PlottedPoint> plotted = new ArrayList<>();
            for (MethodLatencyPoint p : points) {
                int x = left + (int) Math.round((p.p95Ms() / maxLatency) * plotW);
                int y = bottom - (int) Math.round(Math.max(0.0, Math.min(1.0, p.ndcg())) * plotH);
                String label = String.format(Locale.ROOT, "%s (%.3f, %.2f ms)",
                        p.method().name(), p.ndcg(), p.p95Ms());
                plotted.add(new PlottedPoint(p.method(), x, y, label));
            }

            // 依 Y 由上而下配置標籤位置並避免與其他標籤或圓點重疊
            List<PlottedPoint> sortedForLabels = new ArrayList<>(plotted);
            sortedForLabels.sort(Comparator.comparingInt(PlottedPoint::y).thenComparingInt(PlottedPoint::x));

            g.setFont(font(Font.BOLD, 12));
            FontMetrics fm = g.getFontMetrics();
            int labelH = fm.getHeight() + 4;
            List<Rectangle> placedBoxes = new ArrayList<>();
            List<LabelPlacement> placements = new ArrayList<>();

            for (PlottedPoint pp : sortedForLabels) {
                int labelW = fm.stringWidth(pp.label()) + 10;
                Rectangle chosen = placeLabelWithoutOverlap(
                        pp, labelW, labelH, left + 4, right - 4, top + 4, bottom - 4, plotted, placedBoxes);
                placedBoxes.add(chosen);
                placements.add(new LabelPlacement(pp, chosen));
            }

            // 先畫引線，再畫點，最後畫帶底襯的標籤
            g.setStroke(new BasicStroke(1.2f));
            for (LabelPlacement lp : placements) {
                Rectangle box = lp.box();
                int anchorX = clamp(lp.point().x(), box.x, box.x + box.width);
                int anchorY = clamp(lp.point().y(), box.y, box.y + box.height);
                g.setColor(LEADER_COLOR);
                g.drawLine(lp.point().x(), lp.point().y(), anchorX, anchorY);
            }

            for (PlottedPoint pp : plotted) {
                g.setColor(METHOD_COLORS.getOrDefault(pp.method(), Color.BLUE));
                g.fillOval(pp.x() - 7, pp.y() - 7, 14, 14);
                g.setColor(AXIS_COLOR);
                g.setStroke(new BasicStroke(1.2f));
                g.drawOval(pp.x() - 7, pp.y() - 7, 14, 14);
            }

            g.setFont(font(Font.BOLD, 12));
            for (LabelPlacement lp : placements) {
                Rectangle box = lp.box();
                g.setColor(LABEL_BG);
                g.fillRoundRect(box.x, box.y, box.width, box.height, 6, 6);
                g.setColor(new Color(215, 220, 226));
                g.setStroke(new BasicStroke(1.0f));
                g.drawRoundRect(box.x, box.y, box.width, box.height, 6, 6);
                g.setColor(TEXT_COLOR);
                g.drawString(lp.point().label(), box.x + 5, box.y + fm.getAscent() + 2);
            }
        } finally {
            g.dispose();
        }
        savePng(img, outputFile);
    }

    private static Rectangle placeLabelWithoutOverlap(
            PlottedPoint target,
            int labelW,
            int labelH,
            int minX,
            int maxX,
            int minY,
            int maxY,
            List<PlottedPoint> allPoints,
            List<Rectangle> placedBoxes) {
        int px = target.x();
        int py = target.y();

        int[][] offsets = {
                {14, -labelH / 2 - 14},
                {14, 14},
                {-labelW - 14, -labelH / 2 - 14},
                {-labelW - 14, 14},
                {-labelW / 2, -labelH - 16},
                {-labelW / 2, 16},
                {14, -labelH - 34},
                {14, 36},
                {-labelW - 14, -labelH - 34},
                {-labelW - 14, 36},
                {14, -labelH - 58},
                {14, 60},
                {-labelW - 14, -labelH - 58},
                {-labelW - 14, 60}
        };

        Rectangle bestFallback = null;
        int minCollisions = Integer.MAX_VALUE;

        for (int[] off : offsets) {
            int x = clamp(px + off[0], minX, maxX - labelW);
            int y = clamp(py + off[1], minY, maxY - labelH);
            Rectangle candidate = new Rectangle(x, y, labelW, labelH);

            int collisions = countCollisions(candidate, allPoints, placedBoxes);
            if (collisions == 0) {
                return candidate;
            }
            if (collisions < minCollisions) {
                minCollisions = collisions;
                bestFallback = candidate;
            }
        }
        return bestFallback;
    }

    private static int countCollisions(
            Rectangle box, List<PlottedPoint> allPoints, List<Rectangle> placedBoxes) {
        int collisions = 0;
        Rectangle padded = new Rectangle(box.x - 4, box.y - 4, box.width + 8, box.height + 8);
        for (Rectangle other : placedBoxes) {
            if (padded.intersects(other)) {
                collisions += 2;
            }
        }
        for (PlottedPoint p : allPoints) {
            Rectangle dot = new Rectangle(p.x() - 10, p.y() - 10, 20, 20);
            if (padded.intersects(dot)) {
                collisions += 1;
            }
        }
        return collisions;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static void renderQueryTypeDelta(
            Path outputFile, int cutoff, List<QueryTypeDelta> deltas) throws IOException {
        int width = 960;
        int height = 600;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createGraphics(img, width, height);
        try {
            drawTitle(g, width, "Hybrid NDCG@" + cutoff + " Delta by Query Type");

            int left = 90;
            int right = width - 40;
            int top = 75;
            int bottom = height - 135;
            int plotW = right - left;
            int plotH = bottom - top;

            double maxAbs = 0.05;
            for (QueryTypeDelta d : deltas) {
                maxAbs = Math.max(maxAbs, Math.abs(d.vsBm25()));
                maxAbs = Math.max(maxAbs, Math.abs(d.vsSemantic()));
            }
            double bound = Math.ceil(maxAbs * 20.0) / 20.0;

            drawYGrid(g, left, right, top, bottom, -bound, bound, 4, "%+.2f");
            int zeroY = top + plotH / 2;
            g.setColor(AXIS_COLOR);
            g.setStroke(new BasicStroke(1.5f));
            g.drawLine(left, zeroY, right, zeroY);

            int groups = Math.max(1, deltas.size());
            double groupWidth = (double) plotW / groups;
            int barWidth = Math.max(14, Math.min(38, (int) (groupWidth * 0.28)));
            int maxLabelWidth = Math.max(60, (int) Math.floor(groupWidth - 12));

            Color vsBm25Color = new Color(242, 142, 43);
            Color vsSemColor = new Color(89, 161, 79);

            for (int i = 0; i < deltas.size(); i++) {
                QueryTypeDelta d = deltas.get(i);
                int center = (int) Math.round(left + (i + 0.5) * groupWidth);

                drawSignedBar(g, center - barWidth - 3, zeroY, barWidth, plotH, bound, d.vsBm25(), vsBm25Color);
                drawSignedBar(g, center + 3, zeroY, barWidth, plotH, bound, d.vsSemantic(), vsSemColor);

                g.setColor(TEXT_COLOR);
                g.setFont(font(Font.PLAIN, 11));
                List<String> lines = wrapLabel(g.getFontMetrics(), d.group(), maxLabelWidth, 2);
                lines.add("(n=" + d.count() + ")");
                int lineHeight = g.getFontMetrics().getHeight();
                for (int li = 0; li < lines.size(); li++) {
                    drawCenteredString(g, lines.get(li), center, bottom + 18 + li * lineHeight);
                }
            }

            int legendY = height - 42;
            g.setFont(font(Font.PLAIN, 12));
            g.setColor(vsBm25Color);
            g.fillRect(left, legendY, 14, 14);
            g.setColor(TEXT_COLOR);
            g.drawString("Hybrid - BM25", left + 20, legendY + 12);

            g.setColor(vsSemColor);
            g.fillRect(left + 160, legendY, 14, 14);
            g.setColor(TEXT_COLOR);
            g.drawString("Hybrid - Semantic", left + 180, legendY + 12);
        } finally {
            g.dispose();
        }
        savePng(img, outputFile);
    }

    private static List<String> wrapLabel(FontMetrics fm, String text, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            lines.add("");
            return lines;
        }
        if (fm.stringWidth(text) <= maxWidth) {
            lines.add(text);
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (current.length() > 0 && fm.stringWidth(current.toString() + c) > maxWidth) {
                if (lines.size() + 1 == maxLines) {
                    String trimmed = current.toString();
                    while (trimmed.length() > 1 && fm.stringWidth(trimmed + "…") > maxWidth) {
                        trimmed = trimmed.substring(0, trimmed.length() - 1);
                    }
                    lines.add(trimmed + "…");
                    return lines;
                }
                lines.add(current.toString());
                current.setLength(0);
            }
            current.append(c);
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    private static void drawSignedBar(
            Graphics2D g, int x, int zeroY, int barWidth, int plotH, double bound, double val, Color color) {
        int halfH = plotH / 2;
        int h = (int) Math.round(Math.abs(val) / bound * halfH);
        int y = val >= 0 ? zeroY - h : zeroY;
        g.setColor(color);
        g.fillRect(x, y, barWidth, Math.max(1, h));

        g.setColor(TEXT_COLOR);
        g.setFont(font(Font.PLAIN, 10));
        int textY = val >= 0 ? y - 4 : y + Math.max(1, h) + 12;
        drawCenteredString(g, String.format(Locale.ROOT, "%+.3f", val), x + barWidth / 2, textY);
    }

    private static Graphics2D createGraphics(BufferedImage img, int width, int height) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(BG_COLOR);
        g.fillRect(0, 0, width, height);
        return g;
    }

    private static void drawTitle(Graphics2D g, int width, String title) {
        g.setColor(TEXT_COLOR);
        g.setFont(font(Font.BOLD, 18));
        drawCenteredString(g, title, width / 2, 38);
    }

    private static void drawYGrid(
            Graphics2D g, int left, int right, int top, int bottom,
            double minVal, double maxVal, int ticks, String fmt) {
        int plotH = bottom - top;
        g.setFont(font(Font.PLAIN, 11));
        for (int i = 0; i <= ticks; i++) {
            double frac = (double) i / ticks;
            double val = minVal + (maxVal - minVal) * frac;
            int y = bottom - (int) Math.round(plotH * frac);
            g.setColor(GRID_COLOR);
            g.drawLine(left, y, right, y);
            g.setColor(TEXT_COLOR);
            String label = String.format(Locale.ROOT, fmt, val);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(label, left - fm.stringWidth(label) - 8, y + 4);
        }
        g.setColor(AXIS_COLOR);
        g.drawLine(left, top, left, bottom);
        g.drawLine(left, bottom, right, bottom);
    }

    private static void drawYAxisTitle(Graphics2D g, String title, int x, int centerY) {
        AffineTransform original = g.getTransform();
        g.setColor(TEXT_COLOR);
        g.setFont(font(Font.PLAIN, 12));
        g.translate(x, centerY);
        g.rotate(-Math.PI / 2.0);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(title, -fm.stringWidth(title) / 2, fm.getAscent() / 2);
        g.setTransform(original);
    }

    private static void drawCenteredString(Graphics2D g, String text, int centerX, int baselineY) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, centerX - fm.stringWidth(text) / 2, baselineY);
    }

    private static void savePng(BufferedImage img, Path outputFile) throws IOException {
        if (outputFile.getParent() != null) {
            Files.createDirectories(outputFile.getParent());
        }
        ImageIO.write(img, "png", outputFile.toFile());
    }

    private record PlottedPoint(Id method, int x, int y, String label) {
    }

    private record LabelPlacement(PlottedPoint point, Rectangle box) {
    }
}
