package com.omegabook.fx.screens.sales;

import com.omegabook.common.dto.sales.VoucherApplied;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;

/**
 * Voucher của hoá đơn. Chưa có mã: ô nhập (gõ hoặc quét, máy quét không bắt chữ trong ô này) và nút Áp dụng; có mã:
 * chip "MÃ · −số tiền" với nút bỏ. Mỗi hoá đơn tối đa một mã. Chỉ hiển thị, việc gọi server do màn hình làm.
 */
final class VoucherBox extends HBox {

	interface Actions {
		void apply(String text);

		void remove();
	}

	static final String HINT = "Mỗi hoá đơn tối đa một mã. Enter hoặc bấm \"Áp dụng\" để kiểm tra mã";

	private final TextField input = new TextField();
	private final Button apply = new Button("Áp dụng");
	private final Button clear = Ui.iconButton(Icons.CLOSE, "Xoá chữ trong ô");
	private final Label chip = new Label();
	private final Button remove = Ui.iconButton(Icons.CLOSE, "Bỏ mã voucher");
	private String applied;

	VoucherBox(Actions actions) {
		setId("voucher-box");
		setSpacing(6);
		setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		input.setId("voucher-input");
		input.setPromptText("Mã voucher (F7)");
		input.getStyleClass().add("ob-voucher-field");
		input.setTooltip(new Tooltip(HINT));
		apply.setId("voucher-apply");
		clear.setId("voucher-clear");
		chip.setId("voucher-chip");
		remove.setId("voucher-remove");
		chip.getStyleClass().addAll("ob-sales-chip", "active");
		chip.setGraphic(Icons.of(SalesIcons.VOUCHER, 16));
		apply.setFocusTraversable(false);
		clear.setFocusTraversable(false);
		remove.setFocusTraversable(false);
		input.setOnAction(e -> actions.apply(input.getText()));
		input.setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.ESCAPE && !input.getText().isEmpty()) {
				input.clear();
				e.consume();
			}
		});
		apply.setOnAction(e -> actions.apply(input.getText()));
		// Gõ (hoặc quét nhầm) vào ô trống cũng xoá được chữ chưa áp dụng
		clear.setOnAction(e -> {
			input.clear();
			input.requestFocus();
		});
		remove.setOnAction(e -> actions.remove());
		input.textProperty().addListener((obs, old, text) -> render());
		render();
	}

	/** Mã đang áp dụng ({@code null}: chưa có) và kết quả của báo giá đang hiện ({@code null} nếu chưa khớp). */
	void show(String code, VoucherApplied quoted) {
		applied = code;
		if (code != null) {
			input.clear();
			String amount = quoted == null ? "đang tính…" : "−" + SalesText.money(quoted.discountAmount());
			chip.setText((quoted != null ? quoted.code() : code) + " · " + amount);
			String tip = quoted == null ? null
					: quoted.batchName() + (quoted.description() == null || quoted.description().isBlank() ? ""
							: ": " + quoted.description());
			chip.setTooltip(tip == null ? null : new Tooltip(tip));
		}
		render();
	}

	private void render() {
		boolean has = applied != null;
		getChildren().setAll(has ? new javafx.scene.Node[] { chip, remove }
				: new javafx.scene.Node[] { input, apply, clear });
		Ui.show(!input.getText().isEmpty(), clear);
	}

	/** Có chữ trong ô mà chưa áp dụng (không cho thanh toán khi khách tưởng đã được giảm). */
	boolean hasUnappliedText() {
		return applied == null && !input.getText().isBlank();
	}

	void clearText() {
		input.clear();
	}

	void focus() {
		if (applied == null) {
			input.requestFocus();
			input.selectAll();
		}
	}

	TextField input() {
		return input;
	}
}
