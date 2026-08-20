package com.omegabook.fx.screens.catalog.customers;

import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.DialogFit;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;

import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DateCell;
import javafx.scene.control.TextField;

/**
 * Biểu mẫu thêm, sửa khách hàng. Không có ô điểm: điểm chỉ được cộng khi thanh toán ở quầy. Ngày sinh để trống khi
 * thêm mới (bản cũ đặt sẵn hôm nay), bắt buộc chọn, không sau hôm nay. Trùng số điện thoại (server kiểm tra khi thêm,
 * và khi sửa nếu đổi số) hiện ngay dưới ô số điện thoại.
 */
final class CustomerForm {

	private static final Pattern PHONE = Pattern.compile(CustomerRequest.PHONE_PATTERN);

	private final Form form = new Form(2);
	private final TextField name = new TextField();
	private final TextField phone = new TextField();
	private final ChoiceField<Gender> gender = new ChoiceField<>(Choice.ofEnum(null, Gender.values()));
	private final DatePicker birthday = DatePickers.create();
	private final TextField address = new TextField();
	private final ServerErrors serverErrors;

	CustomerForm(CustomerDto customer) {
		name.setId("customer-name");
		phone.setId("customer-phone");
		gender.setId("customer-gender");
		birthday.setId("customer-birthday");
		address.setId("customer-address");
		phone.setPromptText("Ví dụ: 0901234567");
		birthday.setMaxWidth(Double.MAX_VALUE);
		birthday.setDayCellFactory(picker -> new DateCell() {
			@Override
			public void updateItem(LocalDate item, boolean empty) {
				super.updateItem(item, empty);
				setDisable(empty || item.isAfter(LocalDate.now()));
			}
		});

		form.add("Họ và tên", name, 2).required();
		form.add("Số điện thoại", phone).check(() -> phoneError(phone.getText()));
		form.add("Giới tính", gender).required();
		form.add("Ngày sinh", birthday).check(() -> birthdayError(DatePickers.commit(birthday), LocalDate.now()));
		form.add("Địa chỉ", address, 2).required();
		if (customer != null) {
			name.setText(customer.name());
			phone.setText(customer.phoneNumber());
			gender.select(customer.gender());
			birthday.setValue(customer.dateOfBirth());
			address.setText(customer.address());
		}
		form.setPrefWidth(520);
		CatalogStyles.apply(form);
		serverErrors = new ServerErrors().field("name", form, name).field("phoneNumber", form, phone)
				.field("gender", form, gender).field("dateOfBirth", form, birthday).field("address", form, address)
				.code(ApiErrorCode.PHONE_NUMBER_IN_USE, "phoneNumber");
	}

	/** Lỗi của ô số điện thoại (đã bỏ khoảng trắng), {@code null} nếu hợp lệ. */
	static String phoneError(String text) {
		String value = Inputs.phone(text);
		if (value.isEmpty()) {
			return "Chưa nhập số điện thoại";
		}
		return PHONE.matcher(value).matches() ? null : CustomerRequest.PHONE_MESSAGE;
	}

	static String birthdayError(LocalDate value, LocalDate today) {
		if (value == null) {
			return "Chưa chọn ngày sinh của khách hàng";
		}
		return value.isAfter(today) ? "Ngày sinh không được sau ngày hiện tại" : null;
	}

	CustomerRequest request() {
		if (!form.validate()) {
			return null;
		}
		return new CustomerRequest(Inputs.text(name.getText()), Inputs.phone(phone.getText()),
				gender.selectedValue(), birthday.getValue(), Inputs.text(address.getText()));
	}

	Form form() {
		return form;
	}

	static Optional<CustomerDto> open(Node owner, OmegaBookApi api, CustomerDto customer) {
		CustomerForm view = new CustomerForm(customer);
		return DialogFit.show(owner, customer == null ? "Thêm khách hàng" : "Sửa khách hàng " + customer.customerId(),
				view.form, customer == null ? "Thêm khách hàng" : "Lưu thay đổi", () -> view.submit(api, customer));
	}

	private Callable<CustomerDto> submit(OmegaBookApi api, CustomerDto customer) {
		CustomerRequest request = request();
		if (request == null) {
			return null;
		}
		return () -> {
			try {
				return customer == null ? api.createCustomer(request)
						: api.updateCustomer(customer.customerId(), request);
			} catch (RuntimeException e) {
				throw serverErrors.mark(e);
			}
		};
	}
}
