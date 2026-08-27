package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

import com.omegabook.client.report.ReportFormat;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.Chart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.StackedBarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import javafx.util.StringConverter;

/**
 * Biểu đồ của màn hình thống kê trên {@code javafx.scene.chart}: cột đứng (theo thời gian, có cột kỳ so sánh), thanh
 * ngang (theo nhóm, nhóm lớn nhất ở trên), thanh ngang xếp chồng (nhóm × chuỗi), tròn (tỉ trọng tối đa vài phần). Màu
 * lấy từ biến {@code -ob-chart-*} của theme ({@code reports.css}), nên đổi theo sáng/tối và file màu của người dùng.
 * Trục số bắt đầu từ 0, tự co giãn theo số liệu mỗi lần vẽ. Di chuột vào cột, phần tròn hiện chú thích; bấm vào cột
 * gọi {@link #onClick(IntConsumer)} với chỉ số dòng gốc.
 * <p>
 * Mỗi lần vẽ thay toàn bộ chuỗi số liệu (không giữ node cũ), không có hiệu ứng chuyển động. Chỉ dùng trên luồng JavaFX.
 */
public final class ReportChart {

	/** Kiểu biểu đồ. */
	public enum Type {
		COLUMNS, BARS, STACKED_BARS, PIE
	}

	/** Một chuỗi số liệu. */
	public record Series(String name, List<ChartPoint> points) {
	}

	private final Type type;
	private final Chart chart;
	private final CategoryAxis categoryAxis;
	private final NumberAxis valueAxis;
	private final Label empty = new Label();
	private final StackPane node;
	private IntConsumer onClick;
	private List<Series> shown = List.of();

	private ReportChart(String id, Type type, boolean money) {
		this.type = type;
		if (type == Type.PIE) {
			categoryAxis = null;
			valueAxis = null;
			PieChart pie = new PieChart();
			pie.setLabelsVisible(false);
			pie.setLegendVisible(true);
			pie.setStartAngle(90);
			chart = pie;
		} else {
			categoryAxis = new CategoryAxis();
			valueAxis = new NumberAxis();
			valueAxis.setForceZeroInRange(true);
			valueAxis.setTickLabelFormatter(money ? MONEY : COUNT);
			valueAxis.setMinorTickVisible(false);
			categoryAxis.setAnimated(false);
			valueAxis.setAnimated(false);
			XYChart<?, ?> xy = switch (type) {
			case COLUMNS -> new BarChart<>(categoryAxis, valueAxis);
			case BARS -> new BarChart<>(valueAxis, categoryAxis);
			case STACKED_BARS -> new StackedBarChart<>(valueAxis, categoryAxis);
			default -> throw new IllegalStateException();
			};
			xy.setVerticalGridLinesVisible(type != Type.COLUMNS);
			xy.setHorizontalGridLinesVisible(type == Type.COLUMNS);
			xy.setAlternativeRowFillVisible(false);
			xy.setAlternativeColumnFillVisible(false);
			if (xy instanceof BarChart<?, ?> bar) {
				bar.setBarGap(2);
				bar.setCategoryGap(type == Type.COLUMNS ? 8 : 6);
			} else if (xy instanceof StackedBarChart<?, ?> stacked) {
				stacked.setCategoryGap(6);
			}
			chart = xy;
		}
		chart.setAnimated(false);
		chart.setId(id);
		chart.getStyleClass().addAll("ob-chart", "ob-chart-" + type.name().toLowerCase().replace('_', '-'));
		empty.getStyleClass().add("ob-chart-empty");
		empty.setWrapText(true);
		node = new StackPane(chart, empty);
		node.getStyleClass().add("ob-chart-box");
		clear("");
	}

	/** Cột đứng theo nhóm trên trục ngang (thời gian), nhiều chuỗi đặt cạnh nhau. */
	public static ReportChart columns(String id, boolean money) {
		return new ReportChart(id, Type.COLUMNS, money);
	}

	/** Thanh ngang, nhóm đầu tiên nằm trên cùng. */
	public static ReportChart bars(String id, boolean money) {
		return new ReportChart(id, Type.BARS, money);
	}

	/** Thanh ngang xếp chồng (mỗi chuỗi một phần của thanh). */
	public static ReportChart stackedBars(String id, boolean money) {
		return new ReportChart(id, Type.STACKED_BARS, money);
	}

	/** Biểu đồ tròn của chuỗi đầu tiên (phần bằng 0 không vẽ). */
	public static ReportChart pie(String id) {
		return new ReportChart(id, Type.PIE, true);
	}

	private static final StringConverter<Number> MONEY = converter(value -> ReportFormat.compactMoney(value));
	private static final StringConverter<Number> COUNT = converter(value -> ReportFormat.decimal(value, 1));

	private interface Format {
		String apply(double value);
	}

	private static StringConverter<Number> converter(Format format) {
		return new StringConverter<>() {
			@Override
			public String toString(Number value) {
				return value == null ? "" : format.apply(value.doubleValue());
			}

			@Override
			public Number fromString(String text) {
				return 0;
			}
		};
	}

	public Node node() {
		return node;
	}

	public Chart chart() {
		return chart;
	}

	public Type type() {
		return type;
	}

	/** Bấm vào cột/thanh/phần tròn: chỉ số dòng gốc ({@link ChartPoint#index()}). */
	public ReportChart onClick(IntConsumer handler) {
		onClick = handler;
		if (handler != null) {
			chart.getStyleClass().add("clickable");
		}
		return this;
	}

	/** Chiều cao ưu tiên (biểu đồ thanh ngang tự cao theo số nhóm). */
	public ReportChart height(double value) {
		chart.setPrefHeight(value);
		chart.setMinHeight(value);
		return this;
	}

	/** Xoá số liệu, hiện {@code message} ở giữa khung. */
	public void clear(String message) {
		shown = List.of();
		setData(List.of());
		empty.setText(message == null ? "" : message);
		empty.setVisible(message != null && !message.isEmpty());
	}

	/**
	 * Vẽ số liệu mới, thay toàn bộ số liệu cũ. Không có điểm nào khác 0 thì hiện {@code emptyMessage}.
	 */
	public void show(List<Series> series, String emptyMessage) {
		boolean anyValue = series.stream().flatMap(s -> s.points().stream()).anyMatch(p -> p.value() != 0);
		boolean anyPoint = series.stream().anyMatch(s -> !s.points().isEmpty());
		if (!anyPoint || type == Type.PIE && !anyValue) {
			clear(emptyMessage);
			return;
		}
		shown = List.copyOf(series);
		setData(series);
		empty.setText(anyValue ? "" : emptyMessage);
		empty.setVisible(!anyValue && emptyMessage != null && !emptyMessage.isEmpty());
		if (type == Type.BARS || type == Type.STACKED_BARS) {
			int categories = categories().size();
			double height = Math.max(200, 56 + categories * (type == Type.BARS ? 30 * Math.max(1, series.size()) : 30));
			chart.setPrefHeight(height);
			chart.setMinHeight(height);
		}
	}

	/** Số chuỗi đang vẽ. */
	public int seriesCount() {
		return shown.size();
	}

	/** Các chuỗi đang vẽ. */
	public List<Series> series() {
		return shown;
	}

	/** Các nhóm đang vẽ theo thứ tự số liệu (không đảo như trên trục thanh ngang). */
	public List<String> categories() {
		Set<String> result = new LinkedHashSet<>();
		for (Series s : shown) {
			for (ChartPoint point : s.points()) {
				result.add(point.category());
			}
		}
		return List.copyOf(result);
	}

	/** Chữ đang hiện khi không có số liệu, rỗng nếu đang có biểu đồ. */
	public String emptyText() {
		return empty.isVisible() ? empty.getText() : "";
	}

	/** Node đã vẽ của các điểm trong chuỗi {@code series} (cho test: bấm, đọc chú thích). */
	public List<Node> pointNodes(int series) {
		List<Node> nodes = new ArrayList<>();
		if (chart instanceof PieChart pie) {
			pie.getData().forEach(d -> nodes.add(d.getNode()));
		} else if (chart instanceof XYChart<?, ?> xy && series < xy.getData().size()) {
			xy.getData().get(series).getData().forEach(d -> nodes.add(d.getNode()));
		}
		return nodes;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private void setData(List<Series> series) {
		if (chart instanceof PieChart pie) {
			ObservableList<PieChart.Data> data = FXCollections.observableArrayList();
			if (!series.isEmpty()) {
				for (ChartPoint point : series.get(0).points()) {
					if (point.value() > 0) {
						PieChart.Data item = new PieChart.Data(point.category(), point.value());
						decorate(item.nodeProperty(), point);
						data.add(item);
					}
				}
			}
			pie.setData(data);
			return;
		}
		XYChart xy = (XYChart) chart;
		List<String> categories = new ArrayList<>();
		for (Series s : series) {
			for (ChartPoint point : s.points()) {
				if (!categories.contains(point.category())) {
					categories.add(point.category());
				}
			}
		}
		if (type != Type.COLUMNS) {
			java.util.Collections.reverse(categories);
		}
		categoryAxis.setAutoRanging(false);
		categoryAxis.setCategories(FXCollections.observableArrayList(categories));
		List<XYChart.Series> all = new ArrayList<>();
		for (Series s : series) {
			XYChart.Series target = new XYChart.Series();
			target.setName(s.name());
			List<ChartPoint> points = new ArrayList<>(s.points());
			if (type != Type.COLUMNS) {
				java.util.Collections.reverse(points);
			}
			for (ChartPoint point : points) {
				XYChart.Data item = type == Type.COLUMNS ? new XYChart.Data(point.category(), point.value())
						: new XYChart.Data(point.value(), point.category());
				decorate(item.nodeProperty(), point);
				target.getData().add(item);
			}
			all.add(target);
		}
		xy.getData().setAll(all);
		xy.setLegendVisible(series.size() > 1);
	}

	private void decorate(javafx.beans.value.ObservableValue<Node> property, ChartPoint point) {
		property.addListener((obs, old, created) -> {
			if (created == null) {
				return;
			}
			if (point.tooltip() != null && !point.tooltip().isEmpty()) {
				Tooltip tip = new Tooltip(point.tooltip());
				tip.setShowDelay(Duration.millis(120));
				Tooltip.install(created, tip);
				created.getProperties().put("ob.tooltip", point.tooltip());
			}
			if (point.index() >= 0) {
				created.setOnMouseClicked(e -> {
					if (e.getButton() == MouseButton.PRIMARY && onClick != null) {
						onClick.accept(point.index());
					}
				});
			}
		});
	}

	/** Chú thích của node đã vẽ (cho test). */
	public static String tooltipOf(Node node) {
		Object value = node == null ? null : node.getProperties().get("ob.tooltip");
		return value == null ? "" : value.toString();
	}
}
