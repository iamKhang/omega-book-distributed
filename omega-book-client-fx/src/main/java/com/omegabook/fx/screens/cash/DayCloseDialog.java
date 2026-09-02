package com.omegabook.fx.screens.cash;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.staff.Staff;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.screens.staff.StaffStyles;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Số liệu một ngày của một cửa hàng ({@code closing = false}: chỉ xem) và kết toán ngày ({@code closing = true}): tổng
 * tiền nổi bật, các ca (dòng lệch tô màu), điều còn chặn, đối soát máy POS với chênh lệch so với hệ thống tính ngay khi
 * gõ. Đổi cửa hàng hay ngày thì tải lại; kết quả cũ về muộn bị bỏ.
 */
final class DayCloseDialog {

	private final boolean closing;
	private final ChoiceField<String> store;
	private final DatePicker date = DatePickers.create(LocalDate.now());
	private final MoneyField atm = new MoneyField();
	private final TextField note = new TextField();
	private final Label atmHint = Ui.label("", "ob-money-hint");
	private final StackPane totalsSlot = new StackPane();
	private final StackPane sessionsSlot = new StackPane();
	private final VBox message = new VBox();
	private final Form form = new Form(2);
	private DayClosePreviewDto preview;
	private int request;

	private DayCloseDialog(boolean closing, List<StoreDto> stores) {
		this.closing = closing;
		Permission permission = closing ? Permission.CASH_MANAGE : Permission.CASH_VIEW;
		List<Choice<String>> choices = Staff.storeChoices(stores, null, permission);
		store = new ChoiceField<>(choices);
		store.setId("day-close-store");
		String home = Staff.home();
		if (home != null && choices.stream().anyMatch(c -> home.equals(c.value()))) {
			store.select(home);
		} else if (!choices.isEmpty()) {
			store.getSelectionModel().select(0);
		}
		store.setMaxWidth(Double.MAX_VALUE);
		date.setId("day-close-date");
		atm.setId("day-close-atm");
		note.setId("day-close-note");
		atmHint.setId("day-close-atm-diff");
		message.setId("day-close-message");
		form.add("Cửa hàng", store).required();
		form.add("Ngày làm việc", date).required();
		if (closing) {
			form.add("Tổng tiền theo phiếu chốt máy POS", atm)
					.hint("Nhập 0 nếu trong ngày không có giao dịch thẻ.");
			form.add("Ghi chú", note);
		}
		store.valueProperty().addListener((obs, old, value) -> load());
		date.valueProperty().addListener((obs, old, value) -> load());
		atm.valueProperty().addListener((obs, old, value) -> updateAtm());
	}

	private Node content() {
		VBox box = new VBox(Ui.SPACE_4, form, totalsSlot, message, StaffParts.section("Các ca trong ngày", sessionsSlot));
		if (closing) {
			box.getChildren().add(1, StaffParts.callout(Icons.INFO,
					"Kết toán chốt sổ quỹ một ngày: mọi ca phải đã kết và chênh lệch vượt ngưỡng phải được quản lý "
							+ "xác nhận. Sau khi chốt không mở thêm ca trong ngày này được.",
					Tone.INFO));
			HBox atmRow = new HBox(atmHint);
			box.getChildren().add(2, atmRow);
		}
		box.setPrefWidth(860);
		return StaffStyles.apply(box);
	}

	void load() {
		String storeId = store.selectedValue();
		LocalDate day = date.getValue();
		int current = ++request;
		preview = null;
		render();
		if (storeId == null || day == null) {
			return;
		}
		totalsSlot.getChildren().setAll(com.omegabook.fx.ui.Skeleton.lines(2, 600));
		Tasks.call(() -> ClientContext.api().dayClosePreview(storeId, day)).onSuccess(result -> {
			if (current == request) {
				preview = result;
				render();
			}
		}).onError(error -> {
			if (current == request) {
				render();
				message.getChildren().setAll(StaffParts.callout(Icons.ERROR, Toasts.message(error), Tone.DANGER));
			}
		}).start();
	}

	private void render() {
		CashTotalsDto totals = preview == null ? null : preview.totals();
		if (preview == null) {
			totalsSlot.getChildren().clear();
			message.getChildren().clear();
			sessionsSlot.getChildren().setAll(StaffParts.note("Chọn cửa hàng và ngày để xem số liệu."));
			updateAtm();
			return;
		}
		Tone variance = StaffParts.varianceTone(preview.varianceTotal());
		VBox totalsBox = new VBox(Ui.SPACE_3,
				StaffParts.totalBar(
						StaffParts.total("day-deposit", "Tiền mặt phải nộp", Formats.money(preview.cashToDeposit()),
								Tone.ACCENT),
						StaffParts.total("day-variance", "Chênh lệch các ca",
								StaffParts.varianceText(preview.varianceTotal()), variance),
						StaffParts.total("day-atm", "Thu ATM", Formats.money(totals.atmIn()), Tone.NEUTRAL)),
				StaffParts.stats(
						StaffParts.stat("day-cash-sales", Formats.money(totals.cashSales()),
								"Tiền mặt bán hàng · " + totals.billCount() + " hoá đơn", Tone.NEUTRAL),
						StaffParts.stat("day-cash-exchange", Formats.money(totals.cashExchange()), "Tiền mặt đổi hàng",
								Tone.NEUTRAL),
						StaffParts.stat("day-drops", Formats.money(totals.drops()), "Đã nộp giữa ca", Tone.NEUTRAL),
						StaffParts.stat("day-gateway", Formats.money(totals.gatewayIn()),
								"PayOS " + Formats.money(totals.payosSales()) + " · MoMo "
										+ Formats.money(totals.momoSales()) + " (đối soát riêng)",
								Tone.NEUTRAL),
						StaffParts.stat("day-sessions", Integer.toString(preview.sessions().size()), "Ca trong ngày",
								Tone.NEUTRAL)));
		totalsSlot.getChildren().setAll(totalsBox);
		String text = CashRules.previewMessage(preview);
		Tone tone = CashRules.previewTone(preview);
		message.getChildren().setAll(StaffParts.callout(
				tone == Tone.DANGER ? Icons.WARNING : tone == Tone.SUCCESS ? Icons.SUCCESS : Icons.INFO, text, tone));
		sessionsSlot.getChildren().setAll(sessionsTable(preview.sessions()));
		updateAtm();
	}

	static Node sessionsTable(List<CashSessionSummaryDto> sessions) {
		List<TableColumn<CashSessionSummaryDto, ?>> columns = List.of(
				com.omegabook.fx.view.Columns.text("Mã ca", CashSessionSummaryDto::sessionId, 90),
				com.omegabook.fx.view.Columns.text("Quầy", s -> StaffParts.text(s.registerName()), 100),
				com.omegabook.fx.view.Columns.text("Thu ngân", s -> StaffParts.text(s.openedByName()), 130),
				com.omegabook.fx.view.Columns.label("Trạng thái", CashSessionSummaryDto::status, 90),
				com.omegabook.fx.view.Columns.dateTime("Mở lúc", CashSessionSummaryDto::openedAt),
				com.omegabook.fx.view.Columns.dateTime("Kết lúc", CashSessionSummaryDto::closedAt),
				com.omegabook.fx.view.Columns.formatted("Tiền đếm", CashSessionSummaryDto::counted,
						v -> v == null ? "" : Formats.money(v), 110),
				StaffParts.variance("Chênh lệch", CashSessionSummaryDto::variance, 110),
				com.omegabook.fx.view.Columns.text("Xử lí chênh lệch", CashRules::handling, 150));
		var table = StaffParts.table("day-sessions", sessions, columns, 8);
		table.setRowFactory(view -> {
			var row = new javafx.scene.control.TableRow<CashSessionSummaryDto>();
			row.itemProperty().addListener((obs, old, item) -> row.pseudoClassStateChanged(
					javafx.css.PseudoClass.getPseudoClass("attention"), item != null && CashRules.attention(item)));
			return row;
		});
		table.setPlaceholder(Ui.label("Không có ca nào trong ngày", "text-muted"));
		return table;
	}

	private void updateAtm() {
		atmHint.getStyleClass().removeAll("danger", "warning", "success");
		Double value = atm.getValue();
		if (!closing || preview == null || value == null) {
			atmHint.setText(preview == null || !closing ? ""
					: "Hệ thống ghi nhận " + Formats.money(preview.totals().atmIn()) + " thu qua thẻ");
			return;
		}
		atmHint.setText(CashRules.atmDifference(value, preview));
		Tone tone = StaffParts.varianceTone(value - preview.totals().atmIn());
		atmHint.getStyleClass().add(tone == Tone.SUCCESS ? "success" : tone == Tone.DANGER ? "danger" : "warning");
	}

	/** Chỉ xem số liệu ngày. */
	static void view(Node owner, List<StoreDto> stores) {
		DayCloseDialog editor = new DayCloseDialog(false, stores);
		Dialog<Void> dialog = new Dialog<>();
		dialog.setTitle("Số liệu ngày");
		dialog.setHeaderText("Số liệu ngày");
		dialog.getDialogPane().setContent(editor.content());
		dialog.getDialogPane().getButtonTypes().add(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE));
		dialog.getDialogPane().setId("day-preview-dialog");
		editor.load();
		Dialogs.prepare(dialog, owner).showAndWait();
		editor.request++;
	}

	/** Kết toán ngày; kết quả là phiếu vừa lập. */
	static Optional<DayCloseDto> close(Node owner, List<StoreDto> stores) {
		DayCloseDialog editor = new DayCloseDialog(true, stores);
		@SuppressWarnings("unchecked")
		FormDialog<DayCloseDto>[] holder = new FormDialog[1];
		holder[0] = FormDialog.create(owner, "Kết toán ngày", editor.content(), "Chốt kết toán", () -> {
			String storeId = editor.store.selectedValue();
			LocalDate day = DatePickers.commit(editor.date);
			String error = CashRules.closeError(editor.preview, storeId, day);
			if (error != null) {
				holder[0].error(error);
				return null;
			}
			if (!editor.form.validate()) {
				return null;
			}
			Double atmValue = editor.atm.getValue();
			String atmError = CashRules.atmError(atmValue);
			if (atmError != null) {
				return editor.form.invalid(editor.atm, atmError);
			}
			if (!Dialogs.confirm(editor.form, "Kết toán ngày", "Chốt kết toán ngày " + Formats.date(day) + "?",
					"Sau khi chốt không mở thêm ca trong ngày này được.", "Chốt sổ")) {
				return null;
			}
			String text = editor.note.getText().strip();
			DayCloseRequest request = new DayCloseRequest(storeId, day, atmValue, text.isEmpty() ? null : text);
			return () -> ClientContext.api().createDayClose(request);
		});
		holder[0].dialog().getDialogPane().setId("day-close-dialog");
		editor.load();
		Optional<DayCloseDto> result = holder[0].dialog().showAndWait();
		editor.request++;
		return result;
	}
}
