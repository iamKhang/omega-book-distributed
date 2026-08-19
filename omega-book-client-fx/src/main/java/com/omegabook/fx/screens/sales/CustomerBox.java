package com.omegabook.fx.screens.sales;

import java.time.LocalDate;
import java.util.Optional;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Khách hàng của đơn: khi chưa chọn là ô số điện thoại (đủ 10 số thì tự tìm, như bản Swing), nút "Khách lẻ" và nút
 * "Thêm khách" (cần quyền sửa khách hàng); khi đã chọn là chip tên, hạng, điểm. Đổi khách được khi giỏ còn trống;
 * giỏ đã có hàng thì phải huỷ đơn để đổi (như bản Swing).
 */
final class CustomerBox extends StackPane {

	/** Việc của màn hình khi người dùng thao tác. */
	interface Actions {
		void lookup(String phone);

		void chooseDefault();

		void created(CustomerDto customer);

		void clear();
	}

	private final Actions actions;
	private final TextField phone = new TextField();
	private final Button defaultButton = Ui.button("Khách lẻ", Icons.PERSON);
	private final Button createButton = Ui.button("Thêm khách", SalesIcons.PERSON_ADD);
	private final HBox picker;
	private final Label avatar = Ui.label("", "ob-avatar");
	private final Label name = Ui.label("", "ob-customer-name");
	private final Label detail = Ui.label("", "ob-customer-detail");
	private final Button change = Ui.iconButton(Icons.CLOSE, "Đổi khách (chỉ khi giỏ còn trống)");
	private final HBox chip;
	private boolean lookingUp;

	CustomerBox(Actions actions) {
		this.actions = actions;
		setId("customer-box");
		phone.setId("customer-phone");
		phone.getStyleClass().add("ob-phone-field");
		phone.setPromptText("Số điện thoại khách (F8)");
		phone.setTextFormatter(new TextFormatter<>(change -> change.getControlNewText().matches("[0-9 .]{0,14}")
				? change : null));
		phone.textProperty().addListener((obs, old, text) -> {
			String digits = SalesText.digits(text);
			if (digits.length() == 10 && !lookingUp) {
				actions.lookup(digits);
			}
		});
		phone.setOnAction(e -> {
			String digits = SalesText.digits(phone.getText());
			if (!digits.isEmpty()) {
				actions.lookup(digits);
			}
		});
		defaultButton.setId("customer-default");
		defaultButton.setTooltip(new Tooltip("Khách lẻ, không tích điểm (F6)"));
		defaultButton.setOnAction(e -> actions.chooseDefault());
		createButton.setId("customer-new");
		createButton.setTooltip(new Tooltip("Thêm khách hàng mới với số điện thoại này"));
		createButton.setOnAction(e -> create());
		Ui.show(ClientContext.can(Permission.CUSTOMER_EDIT), createButton);
		VBox phoneBox = new VBox(2, Ui.label("Khách hàng", "ob-customer-name"), phone);
		picker = Ui.row(Ui.SPACE_2, Icons.of(Icons.PERSON, 22), phoneBox, Ui.spacer(), defaultButton, createButton);
		picker.getStyleClass().add("ob-customer-card");
		picker.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);

		change.setId("customer-change");
		change.setOnAction(e -> actions.clear());
		name.setId("customer-name");
		detail.setId("customer-detail");
		chip = Ui.row(Ui.SPACE_3, avatar, new VBox(2, name, detail), Ui.spacer(), change);
		chip.getStyleClass().add("ob-customer-card");
		getChildren().addAll(picker, chip);
		show(null, true);
	}

	/** Hiện khách đã chọn ({@code null}: ô tìm), {@code changeable}: giỏ còn trống nên đổi được. */
	void show(CustomerDto customer, boolean changeable) {
		boolean chosen = customer != null;
		Ui.show(!chosen, picker);
		Ui.show(chosen, chip);
		if (chosen) {
			avatar.setText(customer.defaultCustomer() ? "KL" : Ui.initials(customer.name()));
			name.setText(SalesText.customerName(customer));
			detail.setText(SalesText.customerDetail(customer));
			change.setDisable(!changeable);
		}
	}

	/** Đưa ô số điện thoại về trống (sau khi huỷ đơn, hoặc đổi khách). */
	void clearInput() {
		lookingUp = true;
		try {
			phone.clear();
		} finally {
			lookingUp = false;
		}
	}

	void focusPhone() {
		if (phone.isVisible()) {
			phone.requestFocus();
			phone.selectAll();
		}
	}

	String phoneDigits() {
		return SalesText.digits(phone.getText());
	}

	TextField phoneField() {
		return phone;
	}

	private void create() {
		Form form = new Form(2);
		TextField fullName = form.add("Họ tên", new TextField(), 2).required().control();
		fullName.setId("new-customer-name");
		TextField phoneNumber = new TextField(phoneDigits());
		phoneNumber.setId("new-customer-phone");
		form.add("Số điện thoại", phoneNumber).required()
				.check(() -> SalesText.digits(phoneNumber.getText()).matches(CustomerRequest.PHONE_PATTERN) ? null
						: CustomerRequest.PHONE_MESSAGE);
		ChoiceField<Gender> gender = form.add("Giới tính", ChoiceField.ofEnum(null, Gender.values())).control();
		DatePicker birthday = form.add("Ngày sinh", DatePickers.create(LocalDate.now().minusYears(20))).required()
				.control();
		TextField address = form.add("Địa chỉ", new TextField(), 2).required().control();
		address.setId("new-customer-address");
		Optional<CustomerDto> created = FormDialog.show(this, "Thêm khách hàng", form, "Thêm khách", () -> {
			DatePickers.commit(birthday);
			if (!form.validate()) {
				return null;
			}
			CustomerRequest request = new CustomerRequest(fullName.getText().trim(),
					SalesText.digits(phoneNumber.getText()), gender.selectedValue(), birthday.getValue(),
					address.getText().trim());
			return () -> ClientContext.api().createCustomer(request);
		});
		created.ifPresent(actions::created);
	}

	Node pickerNode() {
		return picker;
	}
}
