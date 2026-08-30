package com.omegabook.fx.screens.admin;

import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.fx.screens.catalog.DialogFit;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.view.Form;

import javafx.scene.Node;
import javafx.scene.control.TextField;

/** Biểu mẫu thêm, sửa cửa hàng. Mã chỉ nhập khi thêm (để trống thì server cấp mã STxxx kế tiếp), sau đó không đổi. */
final class StoreForm {

	static final String ID_PATTERN = "[A-Za-z0-9]{2,20}";
	static final String PHONE_PATTERN = "0\\d{9,10}";

	private final Form form = new Form(1);
	private final TextField storeId = new TextField();
	private final TextField name = new TextField();
	private final TextField address = new TextField();
	private final TextField phone = new TextField();
	private final ServerErrors serverErrors;

	StoreForm(StoreAdminDto store) {
		storeId.setId("store-id");
		name.setId("store-name");
		address.setId("store-address");
		phone.setId("store-phone");
		storeId.setPromptText("Để trống: tự cấp mã, ví dụ ST003");
		name.setPromptText("Ví dụ: Omega Book Thủ Đức");
		address.setPromptText("Số nhà, đường, phường, quận, tỉnh/thành");
		phone.setPromptText("Ví dụ: 02838123456");
		if (store == null) {
			form.add("Mã cửa hàng", storeId).check(() -> {
				String text = storeId.getText().strip();
				return text.isEmpty() || text.matches(ID_PATTERN) ? null
						: "Mã gồm 2 đến 20 chữ cái, chữ số, không dấu, không khoảng trắng";
			}).hint("Không đổi được sau khi tạo. Mã quầy đầu tiên là <mã>-Q1.");
		}
		form.add("Tên cửa hàng", name).required().check(() -> name.getText().strip().length() > 100
				? "Tên tối đa 100 kí tự" : null);
		form.add("Địa chỉ", address).required().check(() -> address.getText().strip().length() > 255
				? "Địa chỉ tối đa 255 kí tự" : null).hint("In trên hoá đơn bán tại cửa hàng này");
		form.add("Số điện thoại", phone).check(() -> {
			String text = Inputs.phone(phone.getText());
			return text.isEmpty() || text.matches(PHONE_PATTERN) ? null
					: "Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0";
		}).hint("Không bắt buộc; in trên hoá đơn nếu có");
		if (store != null) {
			name.setText(store.name());
			address.setText(store.address());
			phone.setText(store.phoneNumber() == null ? "" : store.phoneNumber());
		}
		form.setPrefWidth(460);
		AdminStyles.apply(form);
		serverErrors = new ServerErrors().field("storeId", form, storeId).field("name", form, name)
				.field("address", form, address).field("phoneNumber", form, phone);
	}

	/** Yêu cầu gửi server, {@code null} (đã báo dưới ô) nếu chưa hợp lệ. */
	StoreRequest request() {
		if (!form.validate()) {
			return null;
		}
		return new StoreRequest(Inputs.textOrNull(storeId.getText()), Inputs.text(name.getText()),
				Inputs.text(address.getText()), Inputs.textOrNull(Inputs.phone(phone.getText())));
	}

	Form form() {
		return form;
	}

	static Optional<StoreAdminDto> open(Node owner, OmegaBookApi api, StoreAdminDto store) {
		StoreForm view = new StoreForm(store);
		return DialogFit.show(owner, store == null ? "Thêm cửa hàng" : "Sửa cửa hàng " + store.storeId(), view.form,
				store == null ? "Thêm cửa hàng" : "Lưu thay đổi", () -> view.submit(api, store));
	}

	private Callable<StoreAdminDto> submit(OmegaBookApi api, StoreAdminDto store) {
		StoreRequest request = request();
		if (request == null) {
			return null;
		}
		return () -> {
			try {
				return store == null ? api.createStore(request) : api.updateStore(store.storeId(), request);
			} catch (RuntimeException e) {
				throw serverErrors.mark(e);
			}
		};
	}
}
