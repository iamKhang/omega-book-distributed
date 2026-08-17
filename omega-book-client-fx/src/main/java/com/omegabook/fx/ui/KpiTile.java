package com.omegabook.fx.ui;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.format.Formats;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

/**
 * Ô số liệu: nhãn, giá trị lớn, % thay đổi có mũi tên tăng/giảm (xanh/đỏ) và chú thích. Đang tải thì hiện khung
 * xương thay cho giá trị.
 */
public final class KpiTile extends Card {

	private final Label label = Ui.label("", "ob-kpi-label");
	private final Label value = Ui.label("", "ob-kpi-value");
	private final Label delta = Ui.label("", "ob-kpi-delta");
	private final Label caption = Ui.label("", "ob-kpi-caption");
	private final StackPane valueSlot = new StackPane(value);

	public KpiTile(String labelText, Ikon icon) {
		getStyleClass().add("ob-kpi");
		label.setText(labelText);
		HBox top = new HBox(Ui.SPACE_3);
		top.setAlignment(Pos.CENTER_LEFT);
		if (icon != null) {
			StackPane badge = new StackPane(Icons.of(icon));
			badge.getStyleClass().add("ob-kpi-icon");
			top.getChildren().add(badge);
		}
		top.getChildren().addAll(label, Ui.spacer());
		valueSlot.setAlignment(Pos.CENTER_LEFT);
		HBox bottom = Ui.row(Ui.SPACE_2, delta, caption);
		Ui.show(false, delta, caption);
		getChildren().addAll(top, valueSlot, bottom);
	}

	public String label() {
		return label.getText();
	}

	public String value() {
		return value.getText();
	}

	public KpiTile value(String text) {
		setLoading(false);
		value.setText(text);
		return this;
	}

	/**
	 * % thay đổi so với kỳ trước: dương tăng (xanh), âm giảm (đỏ), {@code null} ẩn. {@code higherIsBetter = false} cho
	 * chỉ tiêu càng thấp càng tốt (hàng trả lại): màu đảo ngược, mũi tên giữ nguyên chiều.
	 */
	public KpiTile delta(Double percent, boolean higherIsBetter) {
		delta.getStyleClass().removeAll("up", "down", "flat");
		if (percent == null) {
			Ui.show(false, delta);
			return this;
		}
		double rounded = Math.round(percent * 10) / 10.0;
		boolean better = higherIsBetter ? rounded > 0 : rounded < 0;
		String style = rounded == 0 ? "flat" : better ? "up" : "down";
		delta.getStyleClass().add(style);
		delta.setGraphic(Icons.of(rounded == 0 ? Icons.FLAT : rounded > 0 ? Icons.UP : Icons.DOWN));
		delta.setText(rounded == 0 ? "0%" : (rounded > 0 ? "+" : "−") + Formats.decimal(Math.abs(rounded), 1) + "%");
		Ui.show(true, delta);
		return this;
	}

	public KpiTile delta(Double percent) {
		return delta(percent, true);
	}

	/** Chữ đã định dạng ở ô thay đổi ("+12,5%"), rỗng nếu đang ẩn. */
	public String deltaText() {
		return delta.isVisible() ? delta.getText() : "";
	}

	public KpiTile caption(String text) {
		caption.setText(text);
		Ui.show(text != null && !text.isEmpty(), caption);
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
