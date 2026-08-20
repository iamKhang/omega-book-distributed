package com.omegabook.fx.screens.catalog.suppliers;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.DialogFit;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.view.Form;

import javafx.scene.Node;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

/**
 * Biểu mẫu thêm, sửa nhà cung cấp. Kiểm tra ngay trên máy theo đúng quy tắc của server ({@link SupplierRequest}):
 * điện thoại, email, mã số thuế, chiết khấu 0–100%, số ngày nợ 0–365 (trống thì 30).
 */
final class SupplierForm {

	static final Pattern PHONE = Pattern.compile("^\\+?[0-9 .-]{8,20}$");
	static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
	static final Pattern TAX_CODE = Pattern.compile("^\\d{10}(-\\d{3})?$|^\\d{12}$");

	private final Form form = new Form(2);
	private final TextField name = new TextField();
	private final TextArea address = new TextArea();
	private final TextField phone = new TextField();
	private final TextField email = new TextField();
	private final TextField taxCode = new TextField();
	private final TextField discount = new TextField();
	private final TextField paymentTerm = new TextField();
	private final ServerErrors serverErrors;

	SupplierForm(SupplierDto supplier) {
		name.setId("supplier-name");
		address.setId("supplier-address");
		phone.setId("supplier-phone");
		email.setId("supplier-email");
		taxCode.setId("supplier-tax-code");
		discount.setId("supplier-discount");
		paymentTerm.setId("supplier-payment-term");
		address.setPrefRowCount(2);
		address.setWrapText(true);
		discount.setPromptText("Ví dụ: 30");
		paymentTerm.setPromptText("30");

		form.add("Tên nhà cung cấp", name, 2).required();
		form.add("Địa chỉ", address, 2).required();
		form.add("Số điện thoại", phone).check(() -> matches(PHONE, phone.getText()) ? null : "Số điện thoại không hợp lệ");
		form.add("Email", email).check(() -> matches(EMAIL, email.getText()) ? null : "Email không hợp lệ");
		form.add("Mã số thuế", taxCode, 2).check(() -> matches(TAX_CODE, taxCode.getText()) ? null
				: "Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số");
		form.add("Chiết khấu sách (%)", discount).check(() -> discountError(discount.getText()))
				.hint("Giá nhập = giá bìa × (100 − CK)%");
		form.add("Số ngày nợ", paymentTerm).check(() -> termError(paymentTerm.getText()))
				.hint("Tính hạn thanh toán công nợ, trống là 30 ngày");
		if (supplier != null) {
			name.setText(supplier.name());
			address.setText(supplier.address());
			phone.setText(Inputs.text(supplier.phone()));
			email.setText(Inputs.text(supplier.email()));
			taxCode.setText(Inputs.text(supplier.taxCode()));
			discount.setText(Inputs.plain(supplier.defaultDiscount()));
			paymentTerm.setText(Integer.toString(supplier.paymentTermDays()));
		}
		form.setPrefWidth(560);
		CatalogStyles.apply(form);
		serverErrors = new ServerErrors().field("name", form, name).field("address", form, address)
				.field("phone", form, phone).field("email", form, email).field("taxCode", form, taxCode)
				.field("defaultDiscount", form, discount).field("paymentTermDays", form, paymentTerm);
	}

	/** Trống là hợp lệ (trường không bắt buộc). */
	static boolean matches(Pattern pattern, String text) {
		String value = Inputs.text(text);
		return value.isEmpty() || pattern.matcher(value).matches();
	}

	static String discountError(String text) {
		if (Inputs.text(text).isEmpty()) {
			return null;
		}
		Double value = Inputs.decimal(text);
		return value == null || value < 0 || value > 100 ? "Chiết khấu phải là số từ 0 đến 100" : null;
	}

	static String termError(String text) {
		if (Inputs.text(text).isEmpty()) {
			return null;
		}
		Integer value = Inputs.integer(text);
		if (value == null) {
			return "Số ngày nợ phải là số nguyên";
		}
		return value < 0 || value > 365 ? "Số ngày nợ từ 0 đến 365" : null;
	}

	SupplierRequest request() {
		if (!form.validate()) {
			return null;
		}
		return new SupplierRequest(Inputs.text(name.getText()), Inputs.text(address.getText()),
				Inputs.textOrNull(phone.getText()), Inputs.textOrNull(email.getText()),
				Inputs.textOrNull(taxCode.getText()), Inputs.decimal(discount.getText()),
				Inputs.integer(paymentTerm.getText()));
	}

	Form form() {
		return form;
	}

	static Optional<SupplierDto> open(Node owner, OmegaBookApi api, SupplierDto supplier) {
		SupplierForm view = new SupplierForm(supplier);
		return DialogFit.show(owner,
				supplier == null ? "Thêm nhà cung cấp" : "Sửa nhà cung cấp " + supplier.supplierId(), view.form,
				supplier == null ? "Thêm nhà cung cấp" : "Lưu thay đổi", () -> view.submit(api, supplier));
	}

	private Callable<SupplierDto> submit(OmegaBookApi api, SupplierDto supplier) {
		SupplierRequest request = request();
		if (request == null) {
			return null;
		}
		return () -> {
			try {
				return supplier == null ? api.createSupplier(request)
						: api.updateSupplier(supplier.supplierId(), request);
			} catch (RuntimeException e) {
				throw serverErrors.mark(e);
			}
		};
	}
}
