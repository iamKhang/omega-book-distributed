package com.omegabook.fx.screens.catalog.products;

import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Function;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.catalog.ProductCodes;
import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.DialogFit;
import com.omegabook.fx.screens.catalog.ImageCheck;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.ui.Images;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Biểu mẫu thêm, sửa sản phẩm (thay phần nhập liệu của {@code ProductManagement_GUI}): bên trái là thư viện ảnh (kéo
 * thả, sắp xếp, đặt ảnh chính), bên phải các nhóm thông tin chung, mã, giá, chi tiết sách hoặc văn phòng phẩm. Kiểm tra
 * giống bản Swing (cùng lời nhắn) nhưng báo ngay dưới từng ô; ISBN, mã vạch kiểm tra trên máy bằng cùng quy tắc với
 * server, lỗi server (trùng mã...) cũng hiện dưới ô. Không đổi được loại của sản phẩm đã có.
 */
final class ProductEditor {

	private final ProductDto product;
	private final List<BrandDto> brands;
	private final ProductGallery gallery = new ProductGallery(true, 300, 300, 64);

	private final ToggleButton bookKind = new ToggleButton(ProductKind.BOOK.displayName());
	private final ToggleButton stationeryKind = new ToggleButton(ProductKind.STATIONERY.displayName());
	private final ToggleGroup kinds = new ToggleGroup();

	private final Form general = new Form(2);
	private final TextArea name = new TextArea();
	private final TextField isbn = new TextField();
	private final TextField barcode = new TextField();
	private final MoneyField price = new MoneyField();
	private final TextField vat = new TextField();

	private final Form book = new Form(2);
	private final TextField author = new TextField();
	private final TextField publisher = new TextField();
	private final TextField publishYear = new TextField();
	private final TextField pages = new TextField();
	private final TextField language = new TextField();
	private final TextField translator = new TextField();
	private final ChoiceField<BookOrigin> origin = new ChoiceField<>(Choice.ofEnum(null, BookOrigin.values()));
	private final ChoiceField<BookCategory> category = new ChoiceField<>(Choice.ofEnum(null, BookCategory.values()));
	private final ChoiceField<Boolean> cover = new ChoiceField<>(
			List.of(new Choice<>("Bìa cứng", Boolean.TRUE), new Choice<>("Bìa mềm", Boolean.FALSE)));
	private final TextArea description = new TextArea();

	private final Form stationery = new Form(2);
	private final ChoiceField<StationeryType> type = new ChoiceField<>(
			Choice.ofEnum(null, StationeryType.values()));
	private final ChoiceField<String> brand;
	private final TextField color = new TextField();
	private final TextField material = new TextField();
	private final TextField weight = new TextField();
	private final TextField madeIn = new TextField();

	private final VBox bookSection;
	private final VBox stationerySection;
	private final HBox root;
	private final ServerErrors serverErrors;
	/** Bộ ảnh của lần bấm lưu gần nhất (để nhớ ảnh đã giải mã theo mã ảnh mới). */
	private List<ProductGallery.Item> sent = List.of();

	ProductEditor(ProductDto product, List<BrandDto> brands, ProductKind initialKind) {
		this.product = product;
		this.brands = List.copyOf(brands);
		List<Choice<String>> brandChoices = new ArrayList<>();
		for (BrandDto value : this.brands) {
			brandChoices.add(new Choice<>(value.name() + " (" + value.country() + ")", value.brandId()));
		}
		brand = new ChoiceField<>(brandChoices);

		ids();
		bookKind.setToggleGroup(kinds);
		stationeryKind.setToggleGroup(kinds);
		bookKind.getStyleClass().add(Styles.LEFT_PILL);
		stationeryKind.getStyleClass().add(Styles.RIGHT_PILL);
		HBox segment = Ui.row(0, bookKind, stationeryKind);
		segment.getStyleClass().add("ob-segment");
		kinds.selectedToggleProperty().addListener((obs, old, now) -> {
			if (now == null) {
				old.setSelected(true); // luôn có một loại được chọn
			} else {
				showKind();
			}
		});

		name.setPrefRowCount(2);
		name.setWrapText(true);
		description.setPrefRowCount(3);
		description.setWrapText(true);
		isbn.setPromptText("ISBN-10 hoặc ISBN-13");
		barcode.setPromptText("EAN-8, UPC-A, EAN-13 hoặc GTIN-14");
		vat.setPromptText("VD: 5, 10");
		weight.setPromptText("Gam, VD: 5, 10.5");
		publishYear.setPromptText("VD: 2024");

		general.add("Tên sản phẩm", name, 2).check(() -> nameError(name.getText()));
		general.add("ISBN", isbn).check(() -> isbnError(isbn.getText())).hint("Bỏ trống nếu không có");
		general.add("Mã vạch", barcode).check(() -> barcodeError(barcode.getText())).hint("Bỏ trống nếu không có");
		general.add("Giá bán", price).check(() -> priceError(price.getValue()));
		general.add("VAT (%)", vat).check(() -> vatError(vat.getText()));

		book.add("Tác giả", author).check(() -> blank(author, "Tác giả sách không được rỗng"));
		book.add("Nhà xuất bản", publisher).check(() -> blank(publisher, "Nhà xuất bản sách không được rỗng"));
		book.add("Năm xuất bản", publishYear)
				.check(() -> publishYearError(publishYear.getText(), Year.now().getValue()));
		book.add("Số trang", pages).check(() -> pagesError(pages.getText()));
		book.add("Ngôn ngữ", language).check(() -> blank(language, "Ngôn ngữ sách không được rỗng"));
		book.add("Dịch giả", translator).hint("Bỏ trống nếu không có");
		book.add("Thể loại", category).required();
		book.add("Nguồn gốc", origin).required();
		book.add("Loại bìa", cover).required();
		book.add("Mô tả", description, 2);

		stationery.add("Loại văn phòng phẩm", type).required();
		stationery.add("Thương hiệu", brand).check(() -> brand.selectedValue() == null
				? "Chưa chọn thương hiệu (thêm thương hiệu ở mục \"Quản lí thương hiệu\")"
				: null);
		stationery.add("Màu sắc", color).check(() -> colorError(color.getText()));
		stationery.add("Chất liệu", material).check(() -> blank(material, "Chất liệu văn phòng phẩm không được rỗng"));
		stationery.add("Trọng lượng (gam)", weight).check(() -> weightError(weight.getText()));
		stationery.add("Xuất xứ", madeIn).check(() -> blank(madeIn, "Xuất xứ văn phòng phẩm không được rỗng"));

		category.select(BookCategory.values()[0]);
		origin.select(BookOrigin.LOCAL);
		cover.select(Boolean.FALSE);
		type.select(StationeryType.values()[0]);
		fill();

		VBox kindBox = new VBox(Ui.SPACE_2, Parts.sectionTitle("Loại sản phẩm"), segment);
		if (product != null) {
			bookKind.setDisable(true);
			stationeryKind.setDisable(true);
			Tooltip.install(segment, new Tooltip("Không thể đổi loại của sản phẩm đã có"));
			kindBox.getChildren().add(Parts.note("Không thể đổi loại của sản phẩm đã có."));
		}
		VBox sections = new VBox(Ui.SPACE_4, kindBox,
				new VBox(Ui.SPACE_2, Parts.formSection("Thông tin chung", "Tên, mã để quét và giá bán (sách nhập đúng giá bìa)"),
						general));
		if (product != null) {
			sections.getChildren().add(Parts.section("Kho và giá vốn",
					Parts.stats(Parts.stat(Formats.money(product.costPrice()), "giá vốn"),
							Parts.stat(Formats.number(product.storeInventory()), "tồn ở cửa hàng"),
							Parts.stat(Formats.number(product.inventory()), "tồn toàn chuỗi")),
					Parts.note("Giá vốn và tồn kho chỉ thay đổi qua nhập hàng, kiểm kho.")));
		}
		bookSection = new VBox(Ui.SPACE_2, Parts.formSection("Chi tiết sách", "Thông tin in trên bìa và trang bản quyền"),
				book);
		stationerySection = new VBox(Ui.SPACE_2,
				Parts.formSection("Chi tiết văn phòng phẩm",
						brands.isEmpty() ? "Chưa có thương hiệu nào: thêm ở mục \"Thương hiệu\" trước" : "Phân loại và đặc điểm"),
				stationery);
		sections.getChildren().addAll(bookSection, stationerySection);
		sections.getStyleClass().add("ob-editor-sections");
		ScrollPane scroll = new ScrollPane(sections);
		scroll.setFitToWidth(true);
		scroll.setPrefViewportWidth(560);
		scroll.setPrefViewportHeight(520);
		scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
		HBox.setHgrow(scroll, Priority.ALWAYS);

		VBox left = new VBox(Ui.SPACE_2, Parts.formSection("Hình ảnh",
				"Tối đa " + ImageCheck.maxImages() + " ảnh, ảnh đầu tiên là ảnh chính"), gallery);
		root = new HBox(Ui.SPACE_6, left, scroll);
		root.getStyleClass().add("ob-editor");
		root.setId("product-editor");
		CatalogStyles.apply(root);

		ProductKind startKind = product != null ? product.kind() : initialKind;
		(startKind == ProductKind.STATIONERY ? stationeryKind : bookKind).setSelected(true);
		showKind();

		serverErrors = new ServerErrors().field("name", general, name).field("isbn", general, isbn)
				.field("barcode", general, barcode).field("price", general, price).field("vat", general, vat)
				.field("book.author", book, author).field("book.publisher", book, publisher)
				.field("book.publishYear", book, publishYear).field("book.pageQuantity", book, pages)
				.field("book.language", book, language).field("book.origin", book, origin)
				.field("book.category", book, category).field("stationery.color", stationery, color)
				.field("stationery.weight", stationery, weight).field("stationery.material", stationery, material)
				.field("stationery.origin", stationery, madeIn).field("stationery.type", stationery, type)
				.field("stationery.brandId", stationery, brand);
	}

	private void ids() {
		bookKind.setId("product-kind-book");
		stationeryKind.setId("product-kind-stationery");
		name.setId("product-name");
		isbn.setId("product-isbn");
		barcode.setId("product-barcode");
		price.setId("product-price");
		vat.setId("product-vat");
		author.setId("book-author");
		publisher.setId("book-publisher");
		publishYear.setId("book-publish-year");
		pages.setId("book-pages");
		language.setId("book-language");
		translator.setId("book-translator");
		origin.setId("book-origin");
		category.setId("book-category");
		cover.setId("book-cover");
		description.setId("book-description");
		type.setId("stationery-type");
		brand.setId("stationery-brand");
		color.setId("stationery-color");
		material.setId("stationery-material");
		weight.setId("stationery-weight");
		madeIn.setId("stationery-origin");
	}

	private void fill() {
		if (product == null) {
			return;
		}
		name.setText(product.name());
		isbn.setText(product.isbn() == null ? "" : product.isbn());
		barcode.setText(product.barcode() == null ? "" : product.barcode());
		price.setValue(product.price());
		vat.setText(Inputs.plain(product.vat()));
		BookDetails details = product.book();
		if (details != null) {
			author.setText(nz(details.author()));
			publisher.setText(nz(details.publisher()));
			publishYear.setText(details.publishYear() == null ? "" : details.publishYear().toString());
			pages.setText(details.pageQuantity() == null ? "" : details.pageQuantity().toString());
			language.setText(nz(details.language()));
			translator.setText(nz(details.translator()));
			description.setText(nz(details.description()));
			origin.select(details.origin());
			category.select(details.category());
			cover.select(details.hardCover());
		}
		StationeryDetails item = product.stationery();
		if (item != null) {
			type.select(item.type());
			brand.select(item.brandId());
			color.setText(nz(item.color()));
			material.setText(nz(item.material()));
			weight.setText(item.weight() == null ? "" : Inputs.plain(item.weight()));
			madeIn.setText(nz(item.origin()));
		}
		gallery.setImages(product.productId(), product.imageIds());
	}

	private static String nz(String text) {
		return text == null ? "" : text;
	}

	ProductKind kind() {
		return stationeryKind.isSelected() ? ProductKind.STATIONERY : ProductKind.BOOK;
	}

	private void showKind() {
		boolean isBook = kind() == ProductKind.BOOK;
		Ui.show(isBook, bookSection);
		Ui.show(!isBook, stationerySection);
	}

	Node root() {
		return root;
	}

	ProductGallery gallery() {
		return gallery;
	}

	// ---------------------------------------------------------------- kiểm tra (giống bản Swing)

	static String nameError(String text) {
		String value = text == null ? "" : text.trim();
		if (value.isEmpty()) {
			return "Tên sản phẩm không được rỗng";
		}
		return value.length() > 500 ? "Tên sản phẩm tối đa 500 kí tự" : null;
	}

	static String priceError(Double value) {
		return value == null || value <= 0 ? "Giá bán phải là số lớn hơn 0 (VD: 86000). Sách nhập đúng giá bìa" : null;
	}

	static String vatError(String text) {
		Double value = Inputs.decimal(text);
		return value == null || value < 0 || value > 100 ? "VAT phải là số từ 0 đến 100 (VD: 5, 10)" : null;
	}

	static String isbnError(String text) {
		return codeError(text, ProductCodes::normalizeIsbn);
	}

	static String barcodeError(String text) {
		return codeError(text, ProductCodes::normalizeBarcode);
	}

	private static String codeError(String text, Function<String, String> normalize) {
		try {
			normalize.apply(text);
			return null;
		} catch (IllegalArgumentException e) {
			return e.getMessage();
		}
	}

	static String publishYearError(String text, int thisYear) {
		Integer value = Inputs.integer(text);
		return value == null || value < 1900 || value > thisYear ? "Năm xuất bản phải là số từ 1900 đến " + thisYear
				: null;
	}

	static String pagesError(String text) {
		Integer value = Inputs.integer(text);
		return value == null || value <= 0 ? "Số trang sách phải là số nguyên lớn hơn 0" : null;
	}

	static String colorError(String text) {
		String value = text == null ? "" : text.trim();
		return value.isEmpty() || value.length() > 255 ? "Màu sắc văn phòng phẩm không được rỗng và tối đa 255 kí tự"
				: null;
	}

	static String weightError(String text) {
		Double value = Inputs.decimal(text);
		return value == null || value <= 0 ? "Trọng lượng phải là số lớn hơn 0 (VD: 5, 10.5)" : null;
	}

	private static String blank(TextField field, String message) {
		return field.getText() == null || field.getText().isBlank() ? message : null;
	}

	/** Đọc và kiểm tra biểu mẫu (chỉ phần của loại đang chọn); {@code null} nếu có ô sai (đã đánh dấu). */
	ProductRequest request() {
		boolean isBook = kind() == ProductKind.BOOK;
		Form details = isBook ? book : stationery;
		// Kiểm tra phần chi tiết trước để con trỏ dừng ở ô sai đầu tiên tính từ trên xuống (phần chung ở trên)
		boolean okDetails = details.validate();
		boolean okGeneral = general.validate();
		if (!okGeneral || !okDetails) {
			return null;
		}
		String productName = name.getText().trim();
		Double vatValue = Inputs.decimal(vat.getText());
		String isbnValue = Inputs.textOrNull(isbn.getText());
		String barcodeValue = Inputs.textOrNull(barcode.getText());
		if (isBook) {
			BookDetails value = new BookDetails(Inputs.text(author.getText()), Inputs.text(publisher.getText()),
					Inputs.integer(publishYear.getText()), Inputs.textOrNull(description.getText()),
					Inputs.integer(pages.getText()), Boolean.TRUE.equals(cover.selectedValue()),
					Inputs.text(language.getText()), Inputs.textOrNull(translator.getText()), origin.selectedValue(),
					category.selectedValue());
			return new ProductRequest(productName, ProductKind.BOOK, price.getValue(), vatValue, value, null, isbnValue,
					barcodeValue);
		}
		StationeryDetails value = new StationeryDetails(Inputs.text(color.getText()), Inputs.decimal(weight.getText()),
				Inputs.text(material.getText()), Inputs.text(madeIn.getText()), type.selectedValue(),
				brand.selectedValue(), null);
		return new ProductRequest(productName, ProductKind.STATIONERY, price.getValue(), vatValue, null, value,
				isbnValue, barcodeValue);
	}

	/** Việc lưu (chạy nền) hoặc {@code null} nếu chưa lưu được (đã báo trên biểu mẫu). */
	Callable<ProductSaver.Result> submit(OmegaBookApi api, FormDialog<?> dialog) {
		if (gallery.readingProperty().get()) {
			dialog.error("Đang đọc ảnh vừa chọn, vui lòng chờ một chút rồi bấm lại.");
			return null;
		}
		ProductRequest request = request();
		if (request == null) {
			return null;
		}
		String productId = product == null ? null : product.productId();
		List<String> savedIds = gallery.savedIds();
		sent = gallery.items();
		List<ProductSaver.Slot> slots = gallery.slots(false);
		return () -> {
			ProductSaver.Result result;
			try {
				result = ProductSaver.save(api, productId, request, savedIds, slots);
			} catch (RuntimeException e) {
				throw serverErrors.mark(e);
			}
			return result;
		};
	}

	/**
	 * Mở biểu mẫu (chặn tới khi đóng). Ảnh trong danh sách được làm mới; lỗi ở bước lưu ảnh được báo bằng thông báo
	 * (sản phẩm đã lưu).
	 *
	 * @param product {@code null}: thêm mới
	 */
	static Optional<ProductSaver.Result> open(Node owner, OmegaBookApi api, ProductDto product, List<BrandDto> brands,
			ProductKind initialKind) {
		ImageCheck.refreshLimits(api);
		ProductEditor editor = new ProductEditor(product, brands, initialKind);
		FormDialog<ProductSaver.Result>[] holder = new FormDialog[1];
		holder[0] = FormDialog.create(owner,
				product == null ? "Thêm sản phẩm" : "Sửa sản phẩm " + product.productId(), editor.root,
				product == null ? "Thêm sản phẩm" : "Cập nhật", () -> editor.submit(api, holder[0]));
		holder[0].dialog().setResizable(true);
		holder[0].dialog().setOnHidden(e -> editor.gallery.stop());
		Optional<ProductSaver.Result> result = DialogFit.install(holder[0].dialog()).showAndWait();
		result.ifPresent(saved -> {
			ProductGallery.remember(saved.product().productId(), editor.sent, saved.imageIds());
			Images.evictProduct(saved.product().productId());
			if (!saved.complete()) {
				Toasts.warning("Đã lưu sản phẩm " + saved.product().productId() + " nhưng bước " + saved.failedStep()
						+ " bị lỗi: " + Toasts.message(saved.error()) + ". Hãy mở lại sản phẩm để kiểm tra ảnh.");
			}
		});
		return result;
	}
}
