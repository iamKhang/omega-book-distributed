package com.omegabook.client.report;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.knowm.xchart.CategoryChart;
import org.knowm.xchart.CategoryChartBuilder;
import org.knowm.xchart.CategorySeries;
import org.knowm.xchart.XChartPanel;
import org.knowm.xchart.style.CategoryStyler;
import org.knowm.xchart.style.Styler;

/**
 * Biểu đồ cột (XChart) của một chuỗi số theo nhóm, có thể kèm chuỗi kỳ so sánh. Trục tung luôn bắt đầu từ 0 (xuống
 * dưới 0 khi có giá trị âm) và được tính lại mỗi lần vẽ số liệu mới; màu theo giao diện sáng/tối đang dùng. Bấm vào
 * một cột báo vị trí nhóm qua {@link #onBarClicked}.
 */
public final class CategoryBarChart extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final Logger LOGGER = Logger.getLogger(CategoryBarChart.class.getName());
	private static final Locale VIETNAM = Locale.of("vi", "VN");

	private final JLabel lbl_empty = new JLabel("", SwingConstants.CENTER);
	private transient IntConsumer clickListener;
	private transient ChartPanel panel;
	private int categoryCount;

	public CategoryBarChart() {
		super(new BorderLayout());
		lbl_empty.putClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE,
				"foreground: $Label.disabledForeground");
		clear("");
	}

	/** Bấm vào cột thứ {@code index} (đếm từ 0) của nhóm. */
	public void onBarClicked(IntConsumer listener) {
		clickListener = listener;
	}

	/** Bỏ biểu đồ, hiện dòng chữ thay thế. */
	public void clear(String message) {
		removeAll();
		panel = null;
		categoryCount = 0;
		lbl_empty.setText(message);
		add(lbl_empty, BorderLayout.CENTER);
		revalidate();
		repaint();
	}

	/**
	 * Vẽ số liệu mới.
	 *
	 * @param categories    nhãn trục hoành
	 * @param seriesName    tên chuỗi chính
	 * @param values        giá trị chuỗi chính, cùng số phần tử với {@code categories}
	 * @param compareName   tên chuỗi so sánh, {@code null} nếu không có
	 * @param compareValues giá trị so sánh (phần tử thứ i đối chiếu với nhóm thứ i; thiếu thì coi là 0)
	 */
	public void show(List<String> categories, String seriesName, List<Double> values, String compareName,
			List<Double> compareValues) {
		if (categories.isEmpty()) {
			clear("Không có số liệu trong kỳ");
			return;
		}
		CategoryChart chart = new CategoryChartBuilder().width(800).height(320).build();
		CategoryStyler styler = chart.getStyler();
		styler.setLegendPosition(Styler.LegendPosition.OutsideS);
		styler.setLegendLayout(Styler.LegendLayout.Horizontal);
		styler.setLegendVisible(compareName != null);
		styler.setChartTitleVisible(false);
		styler.setAxisTitlesVisible(false);
		styler.setPlotGridVerticalLinesVisible(false);
		styler.setToolTipsEnabled(true);
		styler.setLocale(VIETNAM);
		styler.setYAxisDecimalPattern("#,##0");
		styler.setAvailableSpaceFill(compareName == null ? 0.7 : 0.8);
		styler.setOverlapped(false);
		styler.setXAxisMaxLabelCount(31);
		if (categories.size() > 12) {
			styler.setXAxisLabelRotation(categories.size() > 24 ? 90 : 45);
		}
		chart.setCustomYAxisTickLabelsFormatter(ReportFormat::compactMoney);

		List<Double> compare = new ArrayList<>();
		double min = 0;
		double max = 0;
		for (int i = 0; i < categories.size(); i++) {
			double value = i < values.size() ? values.get(i) : 0;
			min = Math.min(min, value);
			max = Math.max(max, value);
			if (compareName != null) {
				double other = compareValues != null && i < compareValues.size() ? compareValues.get(i) : 0;
				compare.add(other);
				min = Math.min(min, other);
				max = Math.max(max, other);
			}
		}
		styler.setYAxisMin(min);
		if (max == min) {
			styler.setYAxisMax(min + 1);
		}
		List<Double> main = new ArrayList<>();
		for (int i = 0; i < categories.size(); i++) {
			main.add(i < values.size() ? values.get(i) : 0);
		}
		chart.addSeries(seriesName, new ArrayList<>(categories), main);
		if (compareName != null) {
			chart.addSeries(compareName, new ArrayList<>(categories), compare);
		}

		removeAll();
		categoryCount = categories.size();
		panel = new ChartPanel(chart);
		add(panel, BorderLayout.CENTER);
		revalidate();
		repaint();
	}

	/** XChartPanel tô màu theo giao diện ngay trước mỗi lần vẽ (giao diện sáng/tối đổi được lúc đang chạy). */
	private final class ChartPanel extends XChartPanel<CategoryChart> {

		private static final long serialVersionUID = 1L;

		ChartPanel(CategoryChart chart) {
			super(chart);
			setSaveAsString("Lưu ảnh...");
			setExportAsString("Xuất dữ liệu...");
			setPrintString("In...");
			setResetString("Đặt lại");
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			setToolTipText(null);
			addMouseListener(new MouseAdapter() {
				@Override
				public void mouseClicked(MouseEvent e) {
					if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 1) {
						clicked(e.getX());
					}
				}
			});
		}

		private void clicked(int x) {
			if (clickListener == null || categoryCount == 0) {
				return;
			}
			try {
				// Trục hoành của biểu đồ nhóm: giá trị từ 0 tới số nhóm, mỗi nhóm rộng 1
				double position = getChart().getChartXFromCoordinate(x);
				int index = (int) Math.floor(position);
				if (position >= 0 && index < categoryCount) {
					clickListener.accept(index);
				}
			} catch (RuntimeException e) {
				LOGGER.log(Level.FINE, "Không xác định được cột được bấm", e);
			}
		}

		@Override
		protected void paintComponent(Graphics g) {
			theme(getChart());
			super.paintComponent(g);
		}
	}

	private static void theme(CategoryChart chart) {
		CategoryStyler styler = chart.getStyler();
		Color background = color("Panel.background", Color.WHITE);
		Color foreground = color("Label.foreground", Color.DARK_GRAY);
		Color grid = color("Component.borderColor", Color.LIGHT_GRAY);
		Color accent = color("Component.accentColor", new Color(0x2675BF));
		Font base = UIManager.getFont("Label.font");
		styler.setChartBackgroundColor(background);
		styler.setPlotBackgroundColor(background);
		styler.setPlotBorderVisible(false);
		styler.setLegendBackgroundColor(background);
		styler.setLegendBorderColor(background);
		styler.setChartFontColor(foreground);
		styler.setAxisTickLabelsColor(foreground);
		styler.setAxisTickMarksColor(grid);
		styler.setPlotGridLinesColor(grid);
		styler.setToolTipBackgroundColor(color("ToolTip.background", background));
		styler.setToolTipBorderColor(grid);
		Color[] seriesColors = { accent, color("Label.disabledForeground", Color.GRAY) };
		styler.setSeriesColors(seriesColors);
		int index = 0;
		for (CategorySeries series : chart.getSeriesMap().values()) {
			series.setFillColor(seriesColors[index++ % seriesColors.length]);
		}
		if (base != null) {
			styler.setBaseFont(base);
			styler.setAxisTickLabelsFont(base.deriveFont(base.getSize2D() - 2));
			styler.setLegendFont(base.deriveFont(base.getSize2D() - 1));
			styler.setToolTipFont(base.deriveFont(base.getSize2D() - 1));
		}
	}

	private static Color color(String key, Color fallback) {
		Color color = UIManager.getColor(key);
		return color == null ? fallback : color;
	}
}
