package com.omegabook.fx.screens.purchasing;

import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.screens.inventory.FitDialog;
import com.omegabook.fx.screens.inventory.ServerFieldErrors;
import com.omegabook.fx.screens.inventory.StockParts;
import com.omegabook.fx.screens.inventory.StockRequests;
import com.omegabook.fx.screens.inventory.StockStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Ghi nhận thanh toán cho nhà cung cấp (kế toán): số tiền (gợi ý phần quá hạn, nút trả phần quá hạn / trả hết), hình
 * thức, mã giao dịch, ghi chú. Không trả vượt số còn nợ (kiểm tra trên máy và server).
 */
final class PaymentDialog {

	private final SupplierBalanceDto balance;
	private final Form form = new Form(2);
	private final MoneyField amount = new MoneyField();
	private final ChoiceField<SupplierPaymentMethod> method = new ChoiceField<>(
			Choice.ofEnum(null, SupplierPaymentMethod.values()));
	private final TextField reference = new TextField();
	private final TextField note = new TextField();
	private final ServerFieldErrors serverErrors;

	PaymentDialog(SupplierBalanceDto balance) {
		this.balance = balance;
		amount.setId("payment-amount");
		method.setId("payment-method");
		reference.setId("payment-reference");
		note.setId("payment-note");
		reference.setPromptText("Mã giao dịch ngân hàng, số phiếu chi");
		amount.setValue(PaymentRules.suggested(balance));
		form.add("Số tiền thanh toán", amount).check(() -> PaymentRules.amountError(amount.getValue(),
				balance.balance()));
		form.add("Hình thức", method).required();
		form.add("Mã giao dịch", reference);
		form.add("Ghi chú", note);
		serverErrors = new ServerFieldErrors().field("amount", form, amount).field("reference", form, reference)
				.field("note", form, note).code(ApiErrorCode.PAYMENT_EXCEEDS_BALANCE, "amount");
	}

	private Node content() {
		Button overdue = Ui.button("Trả phần quá hạn", Icons.WARNING);
		overdue.setId("payment-overdue");
		overdue.getStyleClass().add(Styles.SMALL);
		overdue.setOnAction(e -> amount.setValue(balance.overdueAmount()));
		Ui.show(balance.overdueAmount() > 0, overdue);
		Button all = Ui.button("Trả hết", Icons.MONEY);
		all.setId("payment-all");
		all.getStyleClass().add(Styles.SMALL);
		all.setOnAction(e -> amount.setValue(balance.balance()));
		HBox bar = StockParts.totalBar(
				StockParts.total("payment-balance", "Còn phải trả", Formats.money(balance.balance()), Tone.ACCENT),
				StockParts.total(null, "Quá hạn", Formats.money(balance.overdueAmount()),
						balance.overdueAmount() > 0 ? Tone.DANGER : null),
				StockParts.total(null, "Hạn gần nhất", StockParts.orDash(Formats.date(balance.nextDueDate())), null));
		bar.getChildren().get(2).getStyleClass().add("small");
		VBox box = new VBox(Ui.SPACE_3, bar, StockParts.callout(Icons.INFO, PaymentRules.OLDEST_FIRST, Tone.INFO),
				Ui.row(Ui.SPACE_2, overdue, all), form);
		box.getStyleClass().add("ob-doc-form");
		box.setPrefWidth(600);
		return StockStyles.apply(box);
	}

	private Callable<SupplierTransactionDto> submit(OmegaBookApi api) {
		if (!form.validate()) {
			return null;
		}
		SupplierPaymentMethod chosen = method.selectedValue();
		String ref = StockRequests.textOrNull(reference.getText());
		if (PaymentRules.missingReference(chosen, ref) && !Dialogs.confirm(reference, "Thiếu mã giao dịch",
				"Chuyển khoản nhưng chưa nhập mã giao dịch. Vẫn ghi nhận?", null, "Vẫn ghi nhận")) {
			return null;
		}
		SupplierPaymentRequest request = new SupplierPaymentRequest(amount.getValue(), chosen, ref,
				StockRequests.textOrNull(note.getText()));
		String supplierId = balance.supplierId();
		return () -> {
			try {
				return api.paySupplier(supplierId, request);
			} catch (RuntimeException e) {
				throw serverErrors.mark(e);
			}
		};
	}

	static Optional<SupplierTransactionDto> open(Node owner, OmegaBookApi api, SupplierBalanceDto balance) {
		PaymentDialog dialog = new PaymentDialog(balance);
		return FitDialog.show(owner, "Thanh toán cho " + balance.supplierName(), dialog.content(),
				"Ghi nhận thanh toán", () -> dialog.submit(api));
	}
}
