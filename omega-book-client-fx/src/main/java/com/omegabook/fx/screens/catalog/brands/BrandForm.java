package com.omegabook.fx.screens.catalog.brands;

import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.DialogFit;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.view.Form;

import javafx.scene.Node;
import javafx.scene.control.TextField;

/** Biểu mẫu thêm, sửa thương hiệu (mã do server tạo). */
final class BrandForm {

	private final Form form = new Form(1);
	private final TextField name = new TextField();
	private final TextField country = new TextField();
	private final ServerErrors serverErrors;

	BrandForm(BrandDto brand) {
		name.setId("brand-name");
		country.setId("brand-country");
		name.setPromptText("Ví dụ: Thiên Long");
		country.setPromptText("Ví dụ: Việt Nam");
		form.add("Tên thương hiệu", name).required();
		form.add("Quốc gia", country).required().hint("Nước của thương hiệu, không phải nơi sản xuất");
		if (brand != null) {
			name.setText(brand.name());
			country.setText(brand.country());
		}
		form.setPrefWidth(420);
		CatalogStyles.apply(form);
		serverErrors = new ServerErrors().field("name", form, name).field("country", form, country);
	}

	/** Đọc biểu mẫu thành yêu cầu gửi server, {@code null} (đã báo lỗi dưới ô) nếu chưa hợp lệ. */
	BrandRequest request() {
		if (!form.validate()) {
			return null;
		}
		return new BrandRequest(Inputs.text(name.getText()), Inputs.text(country.getText()));
	}

	Form form() {
		return form;
	}

	/** Mở hộp thoại thêm ({@code brand == null}) hoặc sửa; trả về thương hiệu server đã lưu. */
	static Optional<BrandDto> open(Node owner, OmegaBookApi api, BrandDto brand) {
		BrandForm view = new BrandForm(brand);
		return DialogFit.show(owner, brand == null ? "Thêm thương hiệu" : "Sửa thương hiệu " + brand.brandId(),
				view.form, brand == null ? "Thêm thương hiệu" : "Lưu thay đổi", () -> view.submit(api, brand));
	}

	private Callable<BrandDto> submit(OmegaBookApi api, BrandDto brand) {
		BrandRequest request = request();
		if (request == null) {
			return null;
		}
		return () -> {
			try {
				return brand == null ? api.createBrand(request) : api.updateBrand(brand.brandId(), request);
			} catch (RuntimeException e) {
				throw serverErrors.mark(e);
			}
		};
	}
}
