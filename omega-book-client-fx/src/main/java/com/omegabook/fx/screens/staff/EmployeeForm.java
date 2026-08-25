package com.omegabook.fx.screens.staff;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Biểu mẫu hồ sơ nhân viên (thêm, sửa), thay form của {@code EmployeeManagement_GUI}. Mã nhân viên do server sinh;
 * cửa hàng gốc chỉ chọn được nơi mình có "Quản lý nhân viên" (giữ cửa hàng cũ khi sửa); không tự đổi cửa hàng gốc
 * của mình. Thôi việc, làm lại là nút riêng trên chi tiết.
 */
final class EmployeeForm {

	private final Form form = new Form(2);
	private final TextField name = new TextField();
	private final TextField title = new TextField();
	private final ChoiceField<Boolean> gender = new ChoiceField<>(
			List.of(new Choice<>("Nam", Boolean.TRUE), new Choice<>("Nữ", Boolean.FALSE)));
	private final DatePicker birth = DatePickers.create();
	private final TextField phone = new TextField();
	private final TextField citizenId = new TextField();
	private final TextField address = new TextField();
	private final ChoiceField<String> store;

	private EmployeeForm(EmployeeDetailDto existing, List<StoreDto> stores) {
		List<Choice<String>> storeChoices = new ArrayList<>();
		for (StoreDto s : stores) {
			boolean current = existing != null && s.storeId().equals(existing.storeId());
			if (current || ClientContext.canAt(Permission.EMPLOYEE_MANAGE, s.storeId())) {
				storeChoices.add(new Choice<>(s.name(), s.storeId()));
			}
		}
		store = new ChoiceField<>(storeChoices);
		name.setId("employee-name");
		title.setId("employee-title");
		gender.setId("employee-gender");
		birth.setId("employee-birth");
		phone.setId("employee-phone");
		citizenId.setId("employee-citizen-id");
		address.setId("employee-address");
		store.setId("employee-store");
		title.setPromptText("Ví dụ: Thu ngân, Kế toán");
		phone.setPromptText("0901234567");
		citizenId.setPromptText("12 chữ số");

		form.add("Họ tên", name, 2).check(() -> EmployeeRules.name(name.getText()));
		form.add("Chức danh", title).check(() -> EmployeeRules.title(title.getText()))
				.hint("Chỉ để hiển thị; quyền theo vai trò được phân công");
		form.add("Giới tính", gender).required();
		form.add("Ngày sinh", birth)
				.check(() -> EmployeeRules.dateOfBirth(DatePickers.commit(birth), LocalDate.now()));
		form.add("Số điện thoại", phone).check(() -> EmployeeRules.phone(phone.getText()));
		form.add("Số CCCD", citizenId).check(() -> EmployeeRules.citizenId(citizenId.getText()));
		form.add("Cửa hàng gốc", store).required();
		form.add("Địa chỉ", address, 2).check(() -> EmployeeRules.address(address.getText()));

		if (existing != null) {
			name.setText(existing.name());
			title.setText(StaffParts.text(existing.title()));
			gender.select(existing.male());
			birth.setValue(existing.dateOfBirth());
			phone.setText(existing.phoneNumber());
			citizenId.setText(StaffParts.text(existing.citizenId()));
			address.setText(StaffParts.text(existing.address()));
			store.select(existing.storeId());
			if (Staff.isMe(existing.employeeId())) {
				store.setDisable(true);
			}
		} else {
			store.select(ClientContext.homeStoreId());
		}
	}

	private EmployeeRequest request(boolean active) {
		return new EmployeeRequest(name.getText().trim(), EmployeeRules.blankToNull(title.getText()),
				gender.selectedValue(), birth.getValue(), EmployeeRules.digits(phone.getText()),
				EmployeeRules.digits(citizenId.getText()), EmployeeRules.blankToNull(address.getText()),
				store.selectedValue(), active);
	}

	private Node content(String note) {
		VBox box = new VBox(Ui.SPACE_3);
		if (note != null) {
			box.getChildren().add(StaffParts.callout(Icons.INFO, note, Tone.INFO));
		}
		box.getChildren().add(form);
		box.setPrefWidth(560);
		return StaffStyles.apply(box);
	}

	private <T> Optional<T> show(Node owner, String dialogTitle, String okText, String note,
			Supplier<Callable<T>> submit) {
		FormDialog<T> dialog = FormDialog.create(owner, dialogTitle, content(note), okText, submit);
		dialog.dialog().getDialogPane().setId("employee-dialog");
		dialog.dialog().setOnShown(e -> name.requestFocus());
		return dialog.dialog().showAndWait();
	}

	/** Thêm nhân viên; kết quả có mật khẩu tạm (chỉ một lần). */
	static Optional<EmployeeCreatedDto> create(Node owner, List<StoreDto> stores) {
		EmployeeForm editor = new EmployeeForm(null, stores);
		return editor.show(owner, "Thêm nhân viên", "Thêm nhân viên",
				"Mã nhân viên do hệ thống sinh. Sau khi thêm, hệ thống tạo tài khoản với mật khẩu tạm (chỉ hiện một "
						+ "lần) và nhân viên chưa có vai trò nào.",
				() -> {
					if (!editor.form.validate()) {
						return null;
					}
					EmployeeRequest request = editor.request(true);
					return () -> ClientContext.api().createEmployee(request);
				});
	}

	/** Sửa hồ sơ (giữ trạng thái làm việc). */
	static Optional<EmployeeDetailDto> edit(Node owner, EmployeeDetailDto existing, List<StoreDto> stores) {
		EmployeeForm editor = new EmployeeForm(existing, stores);
		String note = Staff.isMe(existing.employeeId())
				? "Đây là hồ sơ của bạn: không tự đổi cửa hàng gốc được."
				: null;
		return editor.show(owner, "Sửa hồ sơ " + existing.employeeId(), "Lưu", note, () -> {
			if (!editor.form.validate()) {
				return null;
			}
			EmployeeRequest request = editor.request(existing.active());
			return () -> ClientContext.api().updateEmployee(existing.employeeId(), request);
		});
	}
}
