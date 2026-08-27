package com.omegabook.fx.screens.reports;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.report.ReportDelta;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

/**
 * Ô số liệu của màn hình thống kê: tên chỉ số, giá trị lớn, dòng phụ, và so sánh với kỳ so sánh (viên % hoặc điểm %
 * có mũi tên, xanh khi tốt lên, đỏ khi xấu đi, kèm giá trị kỳ so sánh). Khác {@code ui.KpiTile}: so sánh được tỉ lệ
 * theo điểm phần trăm và hiện giá trị kỳ so sánh. Dùng lớp CSS {@code ob-kpi-*} của hệ thống thiết kế.
 */
public final class ReportTile extends Card {

	private final Label label = Ui.label("", "ob-kpi-label");
	private final Label value = Ui.label("", "ob-kpi-value");
	private final Label detail = Ui.label("", "ob-kpi-caption");
	private final Label delta = Ui.label("", "ob-kpi-delta");
	private final Label previous = Ui.label("", "ob-kpi-caption");
	private final StackPane valueSlot = new StackPane(value);

	public ReportTile(String id, String labelText, Ikon icon) {
		getStyleClass().addAll("ob-kpi", "ob-report-tile");
		setId(id);
		label.setText(labelText);
		label.setWrapText(true);
		HBox top = new HBox(Ui.SPACE_3);
		top.setAlignment(Pos.CENTER_LEFT);
		if (icon != null) {
			StackPane badge = new StackPane(Icons.of(icon));
			badge.getStyleClass().add("ob-kpi-icon");
			top.getChildren().add(badge);
		}
		top.getChildren().addAll(label, Ui.spacer());
		valueSlot.setAlignment(Pos.CENTER_LEFT);
		value.getStyleClass().add("ob-report-tile-value");
		detail.setWrapText(true);
		HBox bottom = Ui.row(Ui.SPACE_2, delta, previous);
		previous.setWrapText(true);
		getChildren().addAll(top, valueSlot, detail, bottom);
		clear();
	}

	public String label() {
		return label.getText();
	}

	public String value() {
		return value.getText();
	}

	public String detail() {
		return detail.getText();
	}

	/** Chữ ở viên thay đổi ("+12,5%", "−3 điểm %"), rỗng nếu không có. */
	public String deltaText() {
		return delta.isVisible() ? delta.getText() : "";
	}

	/** Chữ "Kỳ so sánh: ..." hoặc rỗng. */
	public String previousText() {
		return previous.isVisible() ? previous.getText() : "";
	}

	/** Viên thay đổi đang tô "tốt lên" ({@code up}), "xấu đi" ({@code down}), "không đổi" ({@code flat}) hay không. */
	public String deltaStyle() {
		for (String style : new String[] { "up", "down", "flat" }) {
			if (delta.getStyleClass().contains(style)) {
				return style;
			}
		}
		return "";
	}

	/** Xoá số liệu (đang tải lần đầu hoặc tải lỗi). */
	public void clear() {
		setLoading(false);
		value.setText("—");
		detail.setText("");
		Ui.show(false, detail);
		compare(null);
	}

	/** @param detailText dòng phụ, rỗng nếu không có */
	public ReportTile show(String valueText, String detailText) {
		setLoading(false);
		value.setText(valueText == null || valueText.isEmpty() ? "—" : valueText);
		detail.setText(detailText == null ? "" : detailText);
		Ui.show(detailText != null && !detailText.isEmpty(), detail);
		compare(null);
		return this;
	}

	/** So sánh với kỳ so sánh; {@code null}: không so sánh. */
	public ReportTile compare(ReportDelta change) {
		delta.getStyleClass().removeAll("up", "down", "flat");
		if (change == null) {
			Ui.show(false, delta, previous);
			return this;
		}
		previous.setText(change.caption());
		Ui.show(true, previous);
		if (change.direction() == null) {
			Ui.show(false, delta);
			return this;
		}
		delta.getStyleClass().add(change.better() == null ? "flat" : change.better() ? "up" : "down");
		delta.setGraphic(Icons.of(switch (change.direction()) {
		case UP -> Icons.UP;
		case DOWN -> Icons.DOWN;
		case FLAT -> Icons.FLAT;
		}));
		delta.setText(change.changeText());
		Ui.show(true, delta);
		return this;
	}

	/** Đang tải: hiện khung xương ở chỗ giá trị. */
	public void setLoading(boolean loading) {
		if (loading) {
			valueSlot.getChildren().setAll(Skeleton.line(140, 28));
		} else if (valueSlot.getChildren().get(0) != value) {
			valueSlot.getChildren().setAll(value);
		}
	}
}
