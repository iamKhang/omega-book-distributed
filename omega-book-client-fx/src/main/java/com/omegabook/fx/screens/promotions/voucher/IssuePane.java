package com.omegabook.fx.screens.promotions.voucher;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.print.VoucherText;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.FieldTargets;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Form;

import javafx.beans.property.BooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thẻ "Phát hành" của chi tiết đợt: chọn cách phát hành (mọi mã chưa phát hành, các mã đang chọn ở thẻ Mã, một khoảng
 * mã, hoặc một mã cho một khách tìm theo số điện thoại), ghi chú, rồi phát hành. Đợt gắn tên khách chỉ phát hành cho
 * từng khách. Mã vừa phát hành cho khách hiện đầy đủ để đọc hoặc gửi cho khách.
 */
final class IssuePane {

	private final OmegaBookApi api;
	private final Supplier<List<VoucherCodeDto>> selection;
	private final Consumer<VoucherCodesResult> issued;
	private final BooleanProperty busy;
	private VoucherBatchDetailDto detail;

	private final VBox root = new VBox(Ui.SPACE_3);
	private final VBox notice = new VBox(Ui.SPACE_2);
	private final ToggleGroup group = new ToggleGroup();
	private final RadioButton all = new RadioButton();
	private final RadioButton selected = new RadioButton();
	private final RadioButton range = new RadioButton("Khoảng mã theo thứ tự tạo");
	private final RadioButton customer = new RadioButton("Cho một khách hàng (hệ thống lấy một mã chưa phát hành)");
	private final TextField from = new TextField();
	private final TextField to = new TextField();
	private final TextField phone = new TextField();
	private final Button find = Ui.button("Tìm", Icons.SEARCH);
	private final Label customerLabel = Ui.label("", "text-muted");
	private final TextField note = new TextField();
	private final Button submit = Ui.primary("Phát hành", Icons.SAVE);
	private final VBox result = new VBox(Ui.SPACE_2);
	private final Form rangeForm = new Form(2);
	private final Form phoneForm = new Form(1);
	private final Form noteForm = new Form(1);
	private final FieldTargets targets = new FieldTargets();
	private final VBox modes = new VBox(Ui.SPACE_2);
	private CustomerDto found;
	private int findRequest;

	IssuePane(OmegaBookApi api, Supplier<List<VoucherCodeDto>> selection, Consumer<VoucherCodesResult> issued,
			BooleanProperty busy) {
		this.api = api;
		this.selection = selection;
		this.issued = issued;
		this.busy = busy;
		build();
	}

	Node node() {
		return root;
	}

	private void build() {
		all.setId("issue-all");
		selected.setId("issue-selected");
		range.setId("issue-range");
		customer.setId("issue-customer");
		from.setId("issue-from");
		to.setId("issue-to");
		phone.setId("issue-phone");
		find.setId("issue-find");
		customerLabel.setId("issue-customer-label");
		note.setId("issue-note");
		submit.setId("issue-submit");
		result.setId("issue-result");
		from.setPromptText("Mã đầu (in trên phiếu)");
		to.setPromptText("Mã cuối");
		phone.setPromptText("Số điện thoại của khách");
		note.setPromptText("Ví dụ: Tặng khách hội sách");
		for (RadioButton radio : List.of(all, selected, range, customer)) {
			radio.setToggleGroup(group);
			radio.setWrapText(true);
		}
		rangeForm.add("Từ mã", from);
		rangeForm.add("Đến mã", to);
		phoneForm.add("Số điện thoại", phone);
		noteForm.add("Ghi chú", note).hint("Tối đa 200 kí tự");
		targets.field("fromCode", rangeForm, from).field("toCode", rangeForm, to)
				.field("customerId", phoneForm, phone).field("note", noteForm, note);
		from.disableProperty().bind(range.selectedProperty().not());
		to.disableProperty().bind(range.selectedProperty().not());
		phone.disableProperty().bind(customer.selectedProperty().not());
		find.disableProperty().bind(customer.selectedProperty().not());
		phone.setOnAction(e -> findCustomer());
		find.setOnAction(e -> findCustomer());
		phone.textProperty().addListener((obs, old, now) -> {
			found = null;
			findRequest++;
			customerLabel.setText("");
		});
		submit.setOnAction(e -> submit());
		Ui.show(false, result);

		HBox phoneRow = new HBox(Ui.SPACE_2, phoneForm, find);
		phoneRow.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
		HBox.setHgrow(phoneForm, Priority.ALWAYS);
		modes.getChildren().setAll(option(all), option(selected), option(range, rangeForm),
				option(customer, phoneRow, customerLabel));
		modes.getStyleClass().add("promo-mode");
		HBox actions = new HBox(Ui.SPACE_2, Ui.spacer(), submit);
		root.getChildren().setAll(notice, PromoParts.section("Cách phát hành", modes),
				PromoParts.section("Ghi chú", noteForm), actions, result);
	}

	private static VBox option(RadioButton radio, Node... extra) {
		VBox box = new VBox(Ui.SPACE_2, radio);
		box.getChildren().addAll(extra);
		box.getStyleClass().add("promo-mode-option");
		return box;
	}

	void update(VoucherBatchDetailDto value) {
		this.detail = value;
		boolean bound = value.batch().customerBound();
		int unissued = value.counts() == null ? 0 : value.counts().unissued();
		all.setText("Mọi mã chưa phát hành của đợt (" + Formats.number(unissued) + " mã)");
		notice.getChildren().clear();
		boolean active = value.status() == VoucherBatchStatus.ACTIVE;
		if (!active) {
			notice.getChildren().add(PromoParts.callout(Icons.INFO, "Chỉ phát hành được mã khi đợt đang chạy (trạng"
					+ " thái hiện tại: " + Formats.label(value.status()) + ").", Tone.WARNING));
		} else if (!value.manageable()) {
			notice.getChildren().add(PromoParts.callout(Icons.LOCK, BatchPanel.NO_MANAGE, Tone.WARNING));
		}
		if (bound) {
			notice.getChildren().add(PromoParts.callout(Icons.PERSON,
					"Đợt gắn tên khách: mỗi mã phải phát hành cho một thành viên.", Tone.INFO));
		}
		all.setDisable(bound);
		range.setDisable(bound);
		if (bound) {
			customer.setSelected(true);
		} else if (group.getSelectedToggle() == null) {
			all.setSelected(true);
		}
		boolean allowed = active && value.manageable();
		modes.setDisable(!allowed);
		noteForm.setDisable(!allowed);
		submit.disableProperty().unbind();
		submit.disableProperty().bind(busy.or(new javafx.beans.property.SimpleBooleanProperty(!allowed)));
		selectionChanged();
	}

	/** Số mã đang chọn ở thẻ Mã thay đổi. */
	void selectionChanged() {
		if (detail == null) {
			return;
		}
		int count = selection.get().size();
		selected.setText("Các mã đang chọn ở thẻ Mã (" + Formats.number(count) + " mã)");
		boolean bound = detail.batch().customerBound();
		selected.setDisable(bound || count == 0);
		if (selected.isSelected() && count == 0) {
			all.setSelected(!bound);
		}
	}

	/** Chọn trước khoảng mã theo các mã đang chọn (dùng khi bấm "Phát hành" từ thẻ Mã). */
	void prefill() {
		List<VoucherCodeDto> chosen = selection.get();
		if (!chosen.isEmpty() && !detail.batch().customerBound()) {
			selected.setSelected(true);
		}
		CodeDialogs.prefillRange(chosen, from, to);
	}

	private void findCustomer() {
		String digits = phone.getText() == null ? "" : phone.getText().replaceAll("\\D", "");
		phoneForm.clearErrors();
		if (digits.isEmpty()) {
			customerLabel.setText("Nhập số điện thoại của khách");
			return;
		}
		found = null;
		int request = ++findRequest;
		customerLabel.setText("Đang tìm...");
		Tasks.call(() -> java.util.Optional.ofNullable(api.findCustomerByPhone(digits))).disable(find)
				.onSuccess(answer -> {
					if (request != findRequest) {
						return;
					}
					CustomerDto value = answer.orElse(null);
					if (value == null) {
						customerLabel.setText("Không có khách hàng có số " + digits);
					} else if (value.defaultCustomer()) {
						customerLabel.setText("Không phát hành mã cho khách lẻ");
					} else {
						found = value;
						customerLabel.setText(value.customerId() + " - " + value.name() + " (hạng "
								+ Formats.label(value.rank()) + ")");
					}
				}).onError(error -> {
					if (request == findRequest) {
						customerLabel.setText(Toasts.message(error));
					}
				}).start();
	}

	private void submit() {
		if (busy.get() || detail == null) {
			return;
		}
		targets.clear();
		String id = detail.batch().batchId();
		String text = CodeDialogs.text(note);
		String noteValue = text.isEmpty() ? null : text;
		if (text.length() > 200) {
			noteForm.invalid(note, "Ghi chú tối đa 200 kí tự");
			return;
		}
		int unissued = detail.counts() == null ? 0 : detail.counts().unissued();
		IssueCodesRequest request;
		String question;
		CustomerDto target = null;
		if (all.isSelected()) {
			request = IssueCodesRequest.allCodes(noteValue);
			question = "Phát hành mọi mã chưa phát hành (" + Formats.number(unissued) + " mã) của đợt " + id + "?";
		} else if (selected.isSelected()) {
			List<VoucherCodeDto> codes = selection.get();
			if (codes.isEmpty()) {
				Toasts.warning("Chưa chọn mã nào ở thẻ Mã");
				return;
			}
			request = IssueCodesRequest.codes(codes.stream().map(VoucherCodeDto::codeId).toList(), noteValue);
			question = "Phát hành " + Formats.number(codes.size()) + " mã đang chọn?";
		} else if (range.isSelected()) {
			String a = CodeDialogs.text(from);
			String b = CodeDialogs.text(to);
			String problem = CodeDialogs.rangeProblem(a, b);
			if (problem != null) {
				rangeForm.invalid(a.isEmpty() || a.contains("*") ? from : to, problem);
				return;
			}
			request = IssueCodesRequest.range(a, b, noteValue);
			question = "Phát hành các mã chưa phát hành từ " + a + " đến " + b + "?";
		} else {
			if (found == null) {
				phoneForm.invalid(phone, "Hãy tìm khách hàng theo số điện thoại");
				return;
			}
			target = found;
			request = IssueCodesRequest.customer(found.customerId(), noteValue);
			question = null;
		}
		if (question != null && !Dialogs.confirm(root, "Phát hành mã", question, null, "Phát hành")) {
			return;
		}
		CustomerDto who = target;
		IssueCodesRequest send = request;
		busy.set(true);
		Tasks.call(() -> api.issueVoucherCodes(id, send)).onSuccess(done -> {
			note.clear();
			showResult(who, done);
			issued.accept(done);
		}).onError(error -> {
			targets.show(FieldTargets.serverErrors(error));
			Toasts.error("Không phát hành được: ", error);
		}).onFinally(() -> busy.set(false)).start();
	}

	private void showResult(CustomerDto who, VoucherCodesResult done) {
		result.getChildren().clear();
		if (who == null || done.codes().isEmpty()) {
			Ui.show(false, result);
			return;
		}
		VoucherCodeDto code = done.codes().get(0);
		Label big = Ui.label(code.code(), "promo-code-big");
		big.setId("issue-code");
		TextField copy = new TextField(code.code());
		copy.setEditable(false);
		copy.setId("issue-code-copy");
		VBox card = new VBox(Ui.SPACE_2, Ui.label("Mã đã phát hành cho " + who.name(), "promo-preview-label"), big);
		String validity = VoucherText.codeValidity(code);
		if (!validity.isEmpty()) {
			card.getChildren().add(Ui.label("Hạn dùng: " + validity, "promo-preview-sub"));
		}
		if (code.masked()) {
			card.getChildren().add(PromoParts.note("Mã bị che vì bạn không có quyền xem toàn bộ mã."));
		} else {
			card.getChildren().add(copy);
		}
		card.getStyleClass().add("promo-code-card");
		result.getChildren().add(card);
		Ui.show(true, result);
	}
}
