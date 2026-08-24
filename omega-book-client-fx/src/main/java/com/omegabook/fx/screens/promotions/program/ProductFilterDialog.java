package com.omegabook.fx.screens.promotions.program;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.api.ProductQuery;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.FitDialog;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Thêm hàng loạt sản phẩm vào khuyến mãi sản phẩm theo bộ lọc: loại, tên chứa, danh mục sách, nhà xuất bản chứa, loại
 * văn phòng phẩm, thương hiệu. Phải chọn ít nhất một điều kiện. Trả về mọi sản phẩm khớp (tải hết các trang).
 */
final class ProductFilterDialog {

	private ProductFilterDialog() {
	}

	static Optional<List<ProductDto>> open(Node owner, OmegaBookApi api) {
		Form form = new Form(2);
		ChoiceField<ProductKind> kind = form.add("Loại sản phẩm", ChoiceField.ofEnum("Tất cả", ProductKind.values()))
				.control();
		kind.setId("filter-kind");
		TextField name = form.add("Tên chứa", new TextField()).control();
		name.setId("filter-name");
		ChoiceField<BookCategory> category = form
				.add("Danh mục sách", ChoiceField.ofEnum("Tất cả", BookCategory.values())).control();
		TextField publisher = form.add("Nhà xuất bản chứa", new TextField()).control();
		publisher.setId("filter-publisher");
		ChoiceField<StationeryType> stationery = form
				.add("Loại văn phòng phẩm", ChoiceField.ofEnum("Tất cả", StationeryType.values())).control();
		ChoiceField<String> brand = form.add("Thương hiệu", new ChoiceField<String>(List.of(Choice.all("Tất cả"))))
				.control();
		Tasks.call(() -> api.brands(null)).onSuccess(brands -> {
			List<Choice<String>> choices = new ArrayList<>();
			choices.add(Choice.all("Tất cả"));
			for (BrandDto item : brands) {
				choices.add(new Choice<>(item.name(), item.brandId()));
			}
			brand.getItems().setAll(choices);
			brand.getSelectionModel().select(0);
		}).errorPrefix("Không tải được thương hiệu: ").start();
		VBox content = new VBox(form);
		content.setPrefWidth(560);
		PromoStyles.apply(content);
		@SuppressWarnings("unchecked")
		FormDialog<List<ProductDto>>[] dialog = new FormDialog[1];
		dialog[0] = FormDialog.create(owner, "Thêm sản phẩm theo bộ lọc", content, "Thêm", () -> {
			ProductQuery query = new ProductQuery(null, blankToNull(name.getText()), kind.selectedValue(),
					category.selectedValue(), stationery.selectedValue(), null, blankToNull(publisher.getText()),
					brand.selectedValue());
			if (query.equals(ProductQuery.ALL)) {
				dialog[0].error("Hãy chọn ít nhất một điều kiện lọc");
				return null;
			}
			return () -> api.allProducts(query);
		});
		return FitDialog.show(dialog[0]);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
