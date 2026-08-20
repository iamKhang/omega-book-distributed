package com.omegabook.fx.screens.catalog.products;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.api.ProductQuery;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.export.ProductExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.screens.catalog.CatalogFiles;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.DialogFit;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.layout.VBox;

/**
 * Hộp thoại xuất danh sách sản phẩm ra Excel theo loại và danh mục (mặc định theo bộ lọc đang chọn), giống bản Swing:
 * file DanhSachSach / DanhSachVanPhongPham / DanhSachSanPham.xlsx, ghi người xuất; không có sản phẩm nào thì báo và
 * không ghi file.
 */
final class ProductExport {

	/** Số sản phẩm đã xuất (0: không có sản phẩm nào, chưa ghi file). */
	record Outcome(int count, Path file) {
	}

	private final Form form = new Form(1);
	private final ChoiceField<ProductKind> kind = new ChoiceField<>(Choice.ofEnum("Tất cả sản phẩm", ProductKind.values()));
	private final ChoiceField<Enum<?>> category = new ChoiceField<>(ProductSearch.categories(null, "Tất cả danh mục"));
	private FormDialog<Outcome> dialog;

	ProductExport(ProductKind initialKind, Enum<?> initialCategory) {
		kind.setId("export-kind");
		category.setId("export-category");
		form.add("Loại sản phẩm", kind);
		form.add("Danh mục", category).hint("Chọn loại sản phẩm để lọc theo danh mục");
		kind.valueProperty().addListener((obs, old, now) -> updateCategories());
		kind.select(initialKind);
		updateCategories();
		category.select(initialCategory);
		form.setPrefWidth(380);
	}

	private void updateCategories() {
		category.getItems().setAll(ProductSearch.categories(kind.selectedValue(), "Tất cả danh mục"));
		category.getSelectionModel().selectFirst();
		category.setDisable(kind.selectedValue() == null);
	}

	static String fileName(ProductKind kind) {
		return kind == null ? "DanhSachSanPham.xlsx"
				: kind == ProductKind.BOOK ? "DanhSachSach.xlsx" : "DanhSachVanPhongPham.xlsx";
	}

	static ExcelTable table(List<ProductDto> list, ProductQuery query) {
		return query.kind() == null ? ProductExcel.all(list)
				: query.kind() == ProductKind.BOOK ? ProductExcel.books(list, query.bookCategory())
						: ProductExcel.stationery(list, query.stationeryType());
	}

	private Callable<Outcome> submit(Node owner, OmegaBookApi api) {
		ProductQuery query = ProductSearch.query(null, kind.selectedValue(), category.selectedValue(), null, false);
		Path file = CatalogFiles.picker().saveExcel(owner, fileName(query.kind()));
		if (file == null) {
			return null;
		}
		String printedBy = printedBy();
		return () -> {
			List<ProductDto> list = api.allProducts(query);
			if (list.isEmpty()) {
				return new Outcome(0, file);
			}
			table(list, query).writeTo(file, LocalDateTime.now(), printedBy);
			return new Outcome(list.size(), file);
		};
	}

	static String printedBy() {
		EmployeeDto employee = ClientContext.employee();
		return employee == null ? null : employee.employeeId() + " - " + employee.name();
	}

	/** Mở hộp thoại xuất (chặn tới khi đóng). */
	static void open(Node owner, OmegaBookApi api, ProductKind initialKind, Enum<?> initialCategory) {
		ProductExport export = new ProductExport(initialKind, initialCategory);
		VBox content = new VBox(8, Parts.note("Xuất mọi sản phẩm thuộc loại, danh mục đã chọn ra file Excel."),
				export.form);
		CatalogStyles.apply(content);
		export.dialog = FormDialog.create(owner, "Xuất danh sách sản phẩm", content, "Xuất Excel",
				() -> export.submit(owner, api));
		DialogFit.install(export.dialog.dialog()).showAndWait().ifPresent(outcome -> {
			if (outcome.count() == 0) {
				Toasts.info("Không có sản phẩm nào thuộc loại đã chọn");
			} else {
				Toasts.success("Đã xuất " + Formats.number(outcome.count()) + " sản phẩm ra "
						+ outcome.file().getFileName());
			}
		});
	}
}
