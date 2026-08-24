package com.omegabook.fx.screens.promotions.voucher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.print.VoucherText;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherRedemptionDto;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.FitDialog;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.DetailGrid;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Tra một mã voucher (gõ hoặc quét): trạng thái, đợt, hạn dùng, khách, và dòng thời gian mọi việc đã xảy ra với mã
 * (tạo, phát hành, dùng ở hoá đơn nào, khôi phục khi trả hàng, huỷ). Tra được nhiều mã liên tiếp trong một hộp thoại.
 */
final class LookupDialog {

	private final OmegaBookApi api;
	private final TextField input = new TextField();
	private final Button search = Ui.primary("Tra", Icons.SEARCH);
	private final Label error = new Label();
	private final VBox result = new VBox(Ui.SPACE_4);
	private int request;

	private LookupDialog(OmegaBookApi api) {
		this.api = api;
	}

	static void open(Node owner, OmegaBookApi api) {
		new LookupDialog(api).show(owner);
	}

	private void show(Node owner) {
		input.setId("lookup-input");
		input.setPromptText("Nhập hoặc quét mã voucher");
		input.getStyleClass().add("promo-lookup-field");
		search.setId("lookup-search");
		error.setId("lookup-error");
		error.getStyleClass().add("ob-field-error");
		error.setWrapText(true);
		result.setId("lookup-result");
		Ui.show(false, error);
		input.setOnAction(e -> lookup());
		search.setOnAction(e -> lookup());
		HBox row = new HBox(Ui.SPACE_2, input, search);
		row.getStyleClass().add("promo-lookup-row");
		ScrollPane scroll = new ScrollPane(result);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		scroll.setPrefViewportHeight(460);
		scroll.setPrefViewportWidth(640);
		VBox content = new VBox(Ui.SPACE_3, row, error, scroll);
		result.getChildren().setAll(PromoParts.note("Mã in trên phiếu, có hoặc không có dấu gạch. Mã sinh tự động có"
				+ " kí tự kiểm tra ở cuối nên gõ nhầm một kí tự sẽ được báo ngay."));

		Dialog<Void> dialog = new Dialog<>();
		dialog.setTitle("Tra mã voucher");
		dialog.setHeaderText("Tra mã voucher");
		dialog.getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
		dialog.getDialogPane().setContent(PromoStyles.apply(content));
		Dialogs.prepare(dialog, owner);
		FitDialog.install(dialog);
		dialog.setOnShown(e -> input.requestFocus());
		dialog.showAndWait();
		request++;
	}

	/** Lời nhắn khi chuỗi gõ chắc chắn không phải mã voucher, {@code null} nếu gửi tra được. */
	static String inputProblem(String text) {
		if (text == null || text.isBlank()) {
			return "Nhập mã voucher cần tra";
		}
		if (!VoucherCodes.isPossibleCode(text)) {
			String message = VoucherCodes.checkInput(text).message();
			return message == null || message.isBlank() ? "Mã voucher không hợp lệ" : message;
		}
		return null;
	}

	private void lookup() {
		String text = input.getText() == null ? "" : input.getText().trim();
		String problem = inputProblem(text);
		if (problem != null) {
			showError(problem);
			return;
		}
		Ui.show(false, error);
		int current = ++request;
		Tasks.call(() -> api.lookupVoucherCode(text)).disable(search).onSuccess(found -> {
			if (current == request) {
				render(found);
			}
		}).onError(failure -> {
			if (current == request) {
				result.getChildren().clear();
				showError(Toasts.message(failure));
			}
		}).start();
	}

	private void showError(String message) {
		error.setText(message);
		Ui.show(true, error);
	}

	private void render(VoucherLookupDto found) {
		VoucherCodeDto code = found.code();
		VoucherBatchDto b = found.batch().batch();
		Label big = Ui.label(code.code(), "promo-code-big");
		big.setId("lookup-code");
		StatusBadge status = new StatusBadge(Formats.label(code.status()), VoucherPreview.tone(code.status()));
		status.setId("lookup-status");
		StatusBadge batchStatus = new StatusBadge("Đợt " + Formats.label(found.batch().status()).toLowerCase(),
				VoucherPreview.tone(found.batch().status()));
		HBox badges = new HBox(Ui.SPACE_2, status, batchStatus);
		VBox card = new VBox(Ui.SPACE_2, badges, big, Ui.label(VoucherText.headline(b) + (b.minSubtotal() > 0
				? " cho đơn từ " + Formats.money(b.minSubtotal()) : " cho mọi đơn"), "promo-preview-sub"));
		card.getStyleClass().add("promo-code-card");

		DetailGrid grid = new DetailGrid().field("Đợt", b.batchId() + " - " + b.name())
				.field("Hạn dùng của mã", VoucherText.codeValidity(code))
				.field("Khách hàng", code.customerId() == null ? "Vô danh"
						: code.customerId() + " - " + Formats.text(code.customerName()))
				.field("Nguồn", Formats.label(code.source()))
				.field("Phát hành", code.issuedAt() == null ? ""
						: Formats.dateTime(code.issuedAt()) + " bởi " + Formats.text(code.issuedByName()))
				.field("Huỷ", code.cancelledAt() == null ? ""
						: Formats.dateTime(code.cancelledAt()) + " bởi " + Formats.text(code.cancelledByName()))
				.wide("Lí do huỷ", code.cancelReason());
		result.getChildren().setAll(card, PromoParts.section("Thông tin", grid));
		if (code.masked()) {
			result.getChildren().add(PromoParts.note("Mã bị che vì bạn không có quyền xem toàn bộ mã."));
		}
		result.getChildren().add(PromoParts.section("Dòng thời gian",
				PromoParts.timeline("lookup-history", events(found), "Chưa có thao tác nào")));
	}

	/** Lịch sử của mã và các lần dùng, sắp theo thời gian (mới nhất trước). */
	static List<PromoParts.Event> events(VoucherLookupDto found) {
		record Timed(java.time.LocalDateTime at, PromoParts.Event event) {
		}
		List<Timed> all = new ArrayList<>();
		found.history().forEach(e -> all.add(new Timed(e.at(), BatchPanel.event(e))));
		for (VoucherRedemptionDto use : found.redemptions()) {
			String meta = Formats.dateTime(use.usedAt()) + " · " + Formats.text(use.storeName()) + " · "
					+ Formats.text(use.employeeName());
			all.add(new Timed(use.usedAt(), new PromoParts.Event("Dùng ở hoá đơn " + use.orderId(), meta,
					"Giảm " + Formats.money(use.discount()), Tone.SUCCESS)));
			if (use.reversedAt() != null) {
				all.add(new Timed(use.reversedAt(), new PromoParts.Event("Khôi phục mã",
						Formats.dateTime(use.reversedAt()), use.returnOrderId() == null ? null
								: "Trả hàng ở đơn " + use.returnOrderId(), Tone.INFO)));
			}
		}
		all.sort(Comparator.comparing(Timed::at, Comparator.nullsLast(Comparator.reverseOrder())));
		return all.stream().map(Timed::event).toList();
	}
}
