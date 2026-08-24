package com.omegabook.fx.screens.promotions.voucher;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Thanh tiến độ xếp chồng của một đợt: đã dùng, đã phát hành (chưa dùng), hết hạn, đã huỷ trên tổng số mã; phần còn
 * lại (chưa phát hành) để nền. Màu theo biến {@code -ob-*} trong {@code promotions.css}.
 */
final class VoucherProgress {

	private VoucherProgress() {
	}

	/** Thanh có độ rộng các đoạn tỉ lệ với số mã. */
	static HBox bar(VoucherCodeCounts counts, boolean large) {
		VoucherCodeCounts c = counts == null ? VoucherCodeCounts.EMPTY : counts;
		HBox bar = new HBox();
		bar.getStyleClass().add("promo-progress");
		if (large) {
			bar.getStyleClass().add("large");
		}
		bar.setMaxWidth(Double.MAX_VALUE);
		bar.setMinWidth(60);
		List<Region> segments = new ArrayList<>();
		if (c.total() > 0) {
			add(segments, "used", c.used(), c.total());
			add(segments, "issued", c.issued(), c.total());
			add(segments, "expired", c.expired(), c.total());
			add(segments, "cancelled", c.cancelled(), c.total());
		}
		if (!segments.isEmpty()) {
			segments.get(0).getStyleClass().add("first");
			if (c.unissued() == 0) {
				segments.get(segments.size() - 1).getStyleClass().add("last");
			}
		}
		bar.getChildren().addAll(segments);
		bar.widthProperty().addListener((obs, old, width) -> layout(bar, c));
		Tooltip.install(bar, new Tooltip(VoucherPreview.counts(c)));
		return bar;
	}

	private static void add(List<Region> segments, String kind, int count, int total) {
		if (count <= 0) {
			return;
		}
		Region segment = new Region();
		segment.getStyleClass().addAll("promo-seg", kind);
		segment.setUserData((double) count / total);
		segments.add(segment);
	}

	private static void layout(HBox bar, VoucherCodeCounts c) {
		double width = bar.getWidth() - bar.snappedLeftInset() - bar.snappedRightInset();
		for (Node node : bar.getChildren()) {
			if (node instanceof Region segment && segment.getUserData() instanceof Double share) {
				double w = Math.max(3, Math.floor(width * share));
				segment.setMinWidth(w);
				segment.setPrefWidth(w);
				segment.setMaxWidth(w);
			}
		}
	}

	/** Ô của bảng danh sách đợt: thanh và dòng chữ "500 mã · 300 chưa phát hành · 30 đã dùng". */
	static VBox cell(VoucherCodeCounts counts) {
		HBox bar = bar(counts, false);
		VBox box = new VBox(bar, Ui.label(VoucherPreview.progress(counts), "promo-progress-text"));
		box.getStyleClass().add("promo-progress-cell");
		return box;
	}

	/** Chú thích màu dưới thanh lớn của chi tiết đợt. */
	static HBox legend(VoucherCodeCounts counts) {
		VoucherCodeCounts c = counts == null ? VoucherCodeCounts.EMPTY : counts;
		HBox legend = new HBox(item("", "Chưa phát hành", c.unissued()), item("issued", "Đã phát hành", c.issued()),
				item("used", "Đã dùng", c.used()), item("expired", "Hết hạn", c.expired()),
				item("cancelled", "Đã huỷ", c.cancelled()));
		legend.getStyleClass().add("promo-legend");
		return legend;
	}

	private static HBox item(String kind, String text, int count) {
		Region dot = new Region();
		dot.getStyleClass().add("promo-legend-dot");
		if (!kind.isEmpty()) {
			dot.getStyleClass().add(kind);
		}
		HBox item = new HBox(dot, Ui.label(text + " " + Formats.number(count), "promo-legend-text"));
		item.getStyleClass().add("promo-legend-item");
		HBox.setHgrow(item, Priority.NEVER);
		return item;
	}
}
