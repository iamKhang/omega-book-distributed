package com.omegabook.client.report;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

/**
 * Biểu đồ thanh ngang đơn giản (XChart không có loại này): mỗi dòng một nhãn, một thanh dài theo giá trị (trục bắt đầu
 * từ 0) và giá trị đã định dạng. Thứ tự các dòng do nơi gọi quyết định (thường giảm dần). Đặt trong JScrollPane khi có
 * nhiều dòng.
 */
public final class HorizontalBarChart extends JComponent implements Scrollable {

	private static final long serialVersionUID = 1L;
	private static final int ROW_HEIGHT = 26;
	private static final int PADDING = 8;
	private static final int GAP = 8;

	/**
	 * Một thanh.
	 *
	 * @param valueText giá trị in cạnh thanh (đã định dạng)
	 * @param tooltip   chú thích khi rê chuột, {@code null} để dùng nhãn và giá trị
	 */
	public record Bar(String label, double value, String valueText, String tooltip) {
	}

	private transient List<Bar> bars = List.of();
	private String emptyText = "Không có số liệu";

	public HorizontalBarChart() {
		setOpaque(false);
		setToolTipText("");
	}

	public void setBars(List<Bar> newBars) {
		bars = List.copyOf(newBars);
		revalidate();
		repaint();
	}

	public void setEmptyText(String text) {
		emptyText = text;
		repaint();
	}

	@Override
	public Dimension getPreferredSize() {
		return new Dimension(420, Math.max(3, bars.size()) * ROW_HEIGHT + 2 * PADDING);
	}

	@Override
	protected void paintComponent(Graphics graphics) {
		Graphics2D g = (Graphics2D) graphics.create();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setFont(getFont() != null ? getFont() : UIManager.getFont("Label.font"));
			Color text = color("Label.foreground", Color.DARK_GRAY);
			FontMetrics metrics = g.getFontMetrics();
			if (bars.isEmpty()) {
				g.setColor(color("Label.disabledForeground", Color.GRAY));
				g.drawString(emptyText, PADDING, PADDING + metrics.getAscent());
				return;
			}
			Layout layout = layout(metrics);
			Color barColor = color("Component.accentColor", new Color(0x2675BF));
			for (int i = 0; i < bars.size(); i++) {
				Bar bar = bars.get(i);
				int y = PADDING + i * ROW_HEIGHT;
				int textY = y + (ROW_HEIGHT - metrics.getHeight()) / 2 + metrics.getAscent();
				g.setColor(text);
				g.drawString(clip(bar.label(), metrics, layout.labelWidth), PADDING, textY);
				int length = layout.max <= 0 ? 0 : (int) Math.round(Math.max(0, bar.value()) / layout.max * layout.barWidth);
				g.setColor(barColor);
				g.fillRoundRect(layout.barX, y + 5, Math.max(length, bar.value() > 0 ? 2 : 0), ROW_HEIGHT - 10, 4, 4);
				g.setColor(bar.value() < 0 ? color("Actions.Red", Color.RED) : text);
				g.drawString(bar.valueText(), layout.barX + length + GAP, textY);
			}
		} finally {
			g.dispose();
		}
	}

	private record Layout(int labelWidth, int barX, int barWidth, double max) {
	}

	private Layout layout(FontMetrics metrics) {
		int width = getWidth() - 2 * PADDING;
		int labelWidth = 0;
		int valueWidth = 0;
		double max = 0;
		for (Bar bar : bars) {
			labelWidth = Math.max(labelWidth, metrics.stringWidth(bar.label()));
			valueWidth = Math.max(valueWidth, metrics.stringWidth(bar.valueText()));
			max = Math.max(max, bar.value());
		}
		labelWidth = Math.min(labelWidth, Math.max(80, width * 2 / 5));
		int barX = PADDING + labelWidth + GAP;
		int barWidth = Math.max(10, width - labelWidth - GAP - valueWidth - GAP);
		return new Layout(labelWidth, barX, barWidth, max);
	}

	private static String clip(String text, FontMetrics metrics, int width) {
		if (text == null) {
			return "";
		}
		if (metrics.stringWidth(text) <= width) {
			return text;
		}
		String ellipsis = "…";
		int end = text.length();
		while (end > 0 && metrics.stringWidth(text.substring(0, end) + ellipsis) > width) {
			end--;
		}
		return text.substring(0, end) + ellipsis;
	}

	private static Color color(String key, Color fallback) {
		Color color = UIManager.getColor(key);
		return color == null ? fallback : color;
	}

	@Override
	public String getToolTipText(MouseEvent event) {
		int index = (event.getY() - PADDING) / ROW_HEIGHT;
		if (event.getY() < PADDING || index < 0 || index >= bars.size()) {
			return null;
		}
		Bar bar = bars.get(index);
		return bar.tooltip() != null ? bar.tooltip() : bar.label() + ": " + bar.valueText();
	}

	@Override
	public Dimension getPreferredScrollableViewportSize() {
		Dimension preferred = getPreferredSize();
		return new Dimension(preferred.width, Math.min(preferred.height, 12 * ROW_HEIGHT));
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
		return ROW_HEIGHT;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
		return orientation == SwingConstants.VERTICAL ? Math.max(ROW_HEIGHT, visibleRect.height - ROW_HEIGHT)
				: visibleRect.width;
	}

	@Override
	public boolean getScrollableTracksViewportWidth() {
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight() {
		return false;
	}
}
