package com.omegabook.fx.screens.promotions.voucher;

import java.util.List;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherFailedAttemptDto;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.FitDialog;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Columns;

import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Mở khoá ô nhập voucher cho thu ngân đã nhập sai mã quá nhiều lần: danh sách nhân viên đang bị đếm lần sai (lần sai
 * gần nhất, còn khoá tới lúc nào), chọn rồi mở khoá; danh sách tải lại ngay trong hộp thoại.
 */
final class UnlockDialog {

	private final OmegaBookApi api;
	private final ObservableList<VoucherEntryLockDto> locks = FXCollections.observableArrayList();
	private final TableView<VoucherEntryLockDto> table = new TableView<>(locks);
	private final Label status = Ui.label("Đang tải...", "text-muted");
	private final Button unlock = Ui.primary("Mở khoá", Icons.LOCK);
	private final Button refresh = Ui.button("Tải lại", Icons.REFRESH);
	private int request;
	private final javafx.beans.property.BooleanProperty working = new javafx.beans.property.SimpleBooleanProperty();

	private UnlockDialog(OmegaBookApi api) {
		this.api = api;
	}

	static void open(Node owner, OmegaBookApi api) {
		new UnlockDialog(api).show(owner);
	}

	static String lastAttempt(VoucherEntryLockDto lock) {
		VoucherFailedAttemptDto last = lock.attempts().isEmpty() ? null : lock.attempts().get(0);
		return last == null ? ""
				: Formats.dateTime(last.at()) + " \"" + Formats.text(last.input()) + "\" (" + Formats.label(last.reason())
						+ ")";
	}

	private void show(Node owner) {
		table.setId("unlock-table");
		status.setId("unlock-status");
		unlock.setId("unlock-submit");
		refresh.setId("unlock-refresh");
		table.getStyleClass().addAll("ob-table", Styles.STRIPED, Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(List.of(Columns.text("Mã nhân viên", VoucherEntryLockDto::employeeId, 110),
				Columns.text("Nhân viên", VoucherEntryLockDto::employeeName, 170),
				Columns.text("Cửa hàng", VoucherEntryLockDto::storeId, 80),
				Columns.integer("Số lần sai", VoucherEntryLockDto::failedAttempts, 80),
				Columns.badge("Đang khoá", l -> l.locked() ? "Có" : "Không", v -> "Có".equals(v) ? Tone.DANGER
						: Tone.NEUTRAL, 90),
				Columns.dateTime("Tự mở lúc", VoucherEntryLockDto::lockedUntil),
				Columns.text("Lần sai gần nhất", UnlockDialog::lastAttempt, 300)));
		table.setPlaceholder(Ui.label("Không có nhân viên nào đang bị đếm lần nhập sai", "text-muted"));
		table.setPrefHeight(260);
		unlock.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull().or(working));
		unlock.setOnAction(e -> unlockSelected());
		refresh.setOnAction(e -> reload());
		HBox actions = new HBox(Ui.SPACE_2, status, Ui.spacer(), refresh, unlock);
		actions.getStyleClass().add("promo-toolbar");
		VBox content = new VBox(Ui.SPACE_3,
				PromoParts.callout(Icons.INFO, "Thu ngân nhập sai mã voucher nhiều lần (mặc định 5 lần trong 10 phút)"
						+ " bị khoá ô voucher. Chọn nhân viên rồi bấm \"Mở khoá\" để xoá các lần nhập sai đang tính.",
						Tone.INFO),
				table, actions);
		content.setPrefWidth(900);

		Dialog<Void> dialog = new Dialog<>();
		dialog.setTitle("Mở khoá nhập voucher");
		dialog.setHeaderText("Mở khoá nhập voucher");
		dialog.getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
		dialog.getDialogPane().setContent(PromoStyles.apply(content));
		Dialogs.prepare(dialog, owner);
		FitDialog.install(dialog);
		reload();
		dialog.showAndWait();
	}

	private void reload() {
		status.setText("Đang tải...");
		int current = ++request;
		Tasks.call(() -> api.voucherEntryLocks(null)).disable(refresh).onSuccess(loaded -> {
			if (current != request) {
				return;
			}
			locks.setAll(loaded);
			status.setText(loaded.isEmpty() ? "Không có nhân viên nào đang bị đếm lần nhập sai"
					: loaded.size() + " nhân viên");
		}).onError(error -> {
			if (current == request) {
				status.setText("Không tải được: " + Toasts.message(error));
			}
		}).start();
	}

	private void unlockSelected() {
		VoucherEntryLockDto lock = table.getSelectionModel().getSelectedItem();
		if (lock == null || working.get()) {
			return;
		}
		if (!Dialogs.confirm(table, "Mở khoá nhập voucher", "Mở khoá ô voucher cho " + lock.employeeId() + " - "
				+ Formats.text(lock.employeeName()) + "?", null, "Mở khoá")) {
			return;
		}
		Tasks.call(() -> api.unlockVoucherEntry(lock.employeeId())).disable(refresh).busy(working).onSuccess(done -> {
			Toasts.success("Đã mở khoá ô voucher cho " + done.employeeId() + " - " + Formats.text(done.employeeName())
					+ " (xoá " + done.clearedAttempts() + " lần nhập sai)");
			reload();
		}).errorPrefix("Không mở khoá được: ").start();
	}
}
