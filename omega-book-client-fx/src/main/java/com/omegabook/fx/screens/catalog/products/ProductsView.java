package com.omegabook.fx.screens.catalog.products;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.print.BarcodeSheetWriter;
import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.ProductStockDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.CatalogFiles;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.Lists;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.screens.catalog.importer.ImportWizard;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Images;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyObjectWrapper;

/**
 * Sản phẩm (thay {@code ProductManagement_GUI}): một ô tìm theo tên hoặc mã sản phẩm/ISBN/mã vạch, lọc loại, danh
 * mục, thương hiệu, hết hàng; chi tiết có thư viện ảnh, mã, giá, tồn kho từng cửa hàng; thêm, sửa sản phẩm và ảnh cần
 * {@link Permission#PRODUCT_EDIT}; nhập từ Excel cần {@link Permission#PRODUCT_IMPORT}; xuất Excel và in tem mã vạch
 * cho mọi nhân viên xem được danh mục.
 */
public final class ProductsView extends ListDetailView<ProductDto, ProductsView.ProductDetail> {

	/** Sản phẩm và tồn kho từng cửa hàng ({@code null}: không tải được tồn kho). */
	public record ProductDetail(ProductDto product, List<ProductStockDto> stock) {
	}

	private static final double THUMB = 36;

	private final KindFilter kind = new KindFilter();
	/** Đang tải dữ liệu để mở, hoặc đang mở biểu mẫu sản phẩm. */
	private boolean opening;
	private final FilterChip<String> brand = new FilterChip<>("Thương hiệu", List.of(Choice.all("Tất cả")));
	private final FilterChip<Boolean> stock = new FilterChip<>("Tồn kho",
			List.of(Choice.all("Tất cả"), new Choice<>("Hết hàng ở cửa hàng", Boolean.TRUE)));

	public ProductsView() {
		CatalogStyles.apply(this);
		setId("products-view");
		build();
		loadChoices(brand, () -> {
			List<Choice<String>> choices = new ArrayList<>();
			choices.add(Choice.all("Tất cả"));
			for (BrandDto value : api().brands(null)) {
				choices.add(new Choice<>(value.name(), value.brandId()));
			}
			return choices;
		}, "Không tải được danh sách thương hiệu: ");
	}

	@Override
	protected String title() {
		return "Sản phẩm";
	}

	@Override
	protected String subtitle() {
		return "Sách, văn phòng phẩm, ảnh và tồn kho";
	}

	@Override
	protected String searchHint() {
		return "Tên, mã sản phẩm, ISBN hoặc mã vạch";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(kind, brand, stock);
	}

	@Override
	protected List<TableColumn<ProductDto, ?>> columns() {
		return List.of(imageColumn(), Columns.text("Mã", ProductDto::productId, 100),
				Columns.text("Tên sản phẩm", ProductDto::name, 300),
				Columns.badge("Loại", ProductDto::kind, ProductsView::tone, 130),
				Columns.text("Danh mục", ProductSearch::category, 170),
				Columns.money("Giá bán", ProductDto::price, 110), Columns.money("Giá vốn", ProductDto::costPrice, 110),
				Columns.integer("Tồn cửa hàng", ProductDto::storeInventory, 110),
				Columns.integer("Toàn chuỗi", ProductDto::inventory, 100));
	}

	static Tone tone(ProductKind value) {
		return value == ProductKind.BOOK ? Tone.ACCENT : Tone.INFO;
	}

	/** Ảnh chính thu nhỏ (tải nền, nhớ chung với các màn hình khác). */
	private static TableColumn<ProductDto, ProductDto> imageColumn() {
		TableColumn<ProductDto, ProductDto> column = new TableColumn<>("");
		column.setPrefWidth(THUMB + 16);
		column.setMinWidth(THUMB + 16);
		column.setMaxWidth(THUMB + 16);
		column.setSortable(false);
		column.setReorderable(false);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
		column.setCellFactory(c -> new TableCell<>() {
			private final ImageView view = new ImageView();
			{
				view.setFitWidth(THUMB);
				view.setFitHeight(THUMB);
				view.setPreserveRatio(true);
				setAlignment(Pos.CENTER);
			}

			@Override
			protected void updateItem(ProductDto item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					Images.showProduct(null, view, THUMB); // bỏ ảnh đang chờ của dòng cũ
					setGraphic(null);
					return;
				}
				Images.showProduct(item.hasImage() ? item.productId() : null, view, THUMB);
				setGraphic(item.hasImage() ? view : Icons.of(Icons.IMAGE, 16));
			}
		});
		return column;
	}

	@Override
	protected PageResponse<ProductDto> search(ListQuery query, int page, int size) {
		KindFilter.Value value = (KindFilter.Value) query.value(kind);
		return api().searchProducts(ProductSearch.query(query.text(), value == null ? null : value.kind(),
				value == null ? null : value.category(), query.value(brand), Boolean.TRUE.equals(query.value(stock))),
				page, size);
	}

	@Override
	protected String idOf(ProductDto item) {
		return item.productId();
	}

	@Override
	protected ProductDetail load(ProductDto item) {
		ProductDto product = api().product(item.productId());
		List<ProductStockDto> levels;
		try {
			levels = api().productStock(item.productId());
		} catch (RuntimeException e) {
			levels = null;
		}
		return new ProductDetail(product, levels);
	}

	@Override
	protected String detailId(ProductDetail value) {
		return value.product().productId();
	}

	@Override
	protected String detailTitle(ProductDetail value) {
		return "Sản phẩm " + value.product().productId();
	}

	@Override
	protected Node detail(ProductDetail value) {
		ProductDto product = value.product();
		ProductGallery gallery = new ProductGallery(false, 400, 270, 52);
		gallery.setImages(product.productId(), product.imageIds());

		HBox badges = Parts.badges(Parts.badge(product.kind().displayName(), tone(product.kind())));
		String category = ProductSearch.category(product);
		if (!category.isEmpty()) {
			badges.getChildren().add(Parts.badge(category, Tone.NEUTRAL));
		}
		badges.getChildren().add(product.storeInventory() > 0
				? Parts.badge("Còn " + Formats.number(product.storeInventory()) + " ở cửa hàng", Tone.SUCCESS)
				: Parts.badge("Hết hàng ở cửa hàng", Tone.DANGER));
		Label price = Ui.label(Formats.money(product.price()), "ob-detail-price");
		price.setId("product-detail-price");
		VBox hero = Parts.hero(product.name(), badges,
				Ui.row(Ui.SPACE_2, price, Ui.label("VAT " + com.omegabook.fx.screens.catalog.Inputs.plain(product.vat()) + "%", "text-muted")));

		VBox box = new VBox(Ui.SPACE_4, gallery, hero,
				Parts.stats(Parts.stat(Formats.money(product.costPrice()), "giá vốn"),
						Parts.stat(Formats.number(product.storeInventory()), "tồn cửa hàng"),
						Parts.stat(Formats.number(product.inventory()), "toàn chuỗi")));
		box.getChildren().add(Parts.section("Mã", grid().field("Mã sản phẩm", product.productId())
				.field("ISBN", dash(product.isbn())).field("Mã vạch", dash(product.barcode()))));
		if (product.book() != null) {
			BookDetails book = product.book();
			box.getChildren().add(Parts.section("Chi tiết sách",
					grid().field("Tác giả", book.author()).field("Nhà xuất bản", book.publisher())
							.field("Năm xuất bản", book.publishYear() == null ? "" : book.publishYear().toString())
							.field("Số trang", book.pageQuantity() == null ? "" : Formats.number(book.pageQuantity()))
							.field("Ngôn ngữ", book.language()).field("Dịch giả", dash(book.translator()))
							.field("Loại bìa", book.hardCover() ? "Bìa cứng" : "Bìa mềm")
							.field("Nguồn gốc", Formats.label(book.origin()))));
			if (book.description() != null && !book.description().isBlank()) {
				Label text = Ui.label(book.description());
				text.setWrapText(true);
				box.getChildren().add(Parts.section("Mô tả", text));
			}
		}
		if (product.stationery() != null) {
			StationeryDetails item = product.stationery();
			box.getChildren().add(Parts.section("Chi tiết văn phòng phẩm",
					grid().field("Thương hiệu", dash(item.brandName())).field("Xuất xứ", item.origin())
							.field("Màu sắc", item.color()).field("Chất liệu", item.material())
							.field("Trọng lượng", item.weight() == null ? "" : com.omegabook.fx.screens.catalog.Inputs.plain(item.weight()) + " g")));
		}
		box.getChildren().add(Parts.section("Tồn kho theo cửa hàng", stockTable(value.stock())));
		return CatalogStyles.apply(box);
	}

	private static String dash(String text) {
		return text == null || text.isBlank() ? "—" : text;
	}

	private static Node stockTable(List<ProductStockDto> levels) {
		if (levels == null) {
			return Parts.note("Không tải được tồn kho theo cửa hàng.");
		}
		if (levels.isEmpty()) {
			return Parts.note("Chưa có cửa hàng nào có sản phẩm này.");
		}
		GridPane grid = new GridPane();
		grid.getStyleClass().add("ob-mini-table");
		grid.setId("product-stock");
		String[] heads = { "Cửa hàng", "Bán được", "Hàng lỗi", "Tối thiểu" };
		for (int i = 0; i < heads.length; i++) {
			grid.add(Ui.label(heads[i], "ob-mini-head"), i, 0);
		}
		int row = 1;
		for (ProductStockDto level : levels) {
			grid.add(Ui.label(level.storeName()), 0, row);
			Label onHand = Ui.label(Formats.number(level.onHand()));
			if (level.onHand() <= level.minQuantity()) {
				onHand.getStyleClass().add("ob-low");
			}
			grid.add(onHand, 1, row);
			grid.add(Ui.label(Formats.number(level.damaged())), 2, row);
			grid.add(Ui.label(Formats.number(level.minQuantity())), 3, row);
			row++;
		}
		return grid;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.PRODUCTS), "Không có sản phẩm nào",
				"Thử đổi từ khoá hoặc bộ lọc, hoặc thêm sản phẩm mới.");
	}

	@Override
	protected List<Action<ProductDetail>> actions() {
		return List.of(
				Action.<ProductDetail>global("Nhập từ Excel", Material2OutlinedAL.CLOUD_UPLOAD, this::importExcel)
						.requires(Permission.PRODUCT_IMPORT),
				Action.<ProductDetail>global("Xuất Excel", Icons.EXPORT, this::export),
				Action.<ProductDetail>global("Thêm sản phẩm", Icons.ADD, this::create)
						.requires(Permission.PRODUCT_EDIT).primary(),
				Action.<ProductDetail>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.PRODUCT_EDIT),
				Action.<ProductDetail>onItem("In tem mã vạch", Material2OutlinedMZ.QR_CODE, this::printBarcode));
	}

	/** Danh mục đang lọc, để đặt sẵn cho sản phẩm mới, hộp thoại xuất. */
	private KindFilter.Value currentKind() {
		return kind.value();
	}

	private void create() {
		withBrands(brands -> ProductEditor.open(this, api(), null, brands, currentKind().kind())
				.ifPresent(result -> {
					String id = result.product().productId();
					if (result.complete()) {
						Toasts.success("Đã thêm sản phẩm " + id);
					}
					Lists.searchNow(this, id);
				}));
	}

	private void edit(ProductDetail current) {
		withBrands(brands -> ProductEditor.open(this, api(), current.product(), brands, current.product().kind())
				.ifPresent(result -> {
					ProductDto product = result.product();
					if (result.complete()) {
						Toasts.success("Đã cập nhật sản phẩm " + product.productId());
					}
					display(new ProductDetail(product, current.stock()));
					reload(product.productId());
				}));
	}

	/**
	 * Thương hiệu cho ô chọn của văn phòng phẩm (tải mỗi lần mở để có thương hiệu vừa thêm). Bấm nhiều lần trong lúc
	 * đang tải hoặc đang mở biểu mẫu thì bỏ qua (không mở hai biểu mẫu chồng nhau).
	 */
	private void withBrands(java.util.function.Consumer<List<BrandDto>> then) {
		if (opening) {
			return;
		}
		opening = true;
		Tasks.call(() -> api().brands(null)).waitCursor(this).onSuccess(then::accept)
				.errorPrefix("Không tải được danh sách thương hiệu: ").onFinally(() -> opening = false).start();
	}

	private void export() {
		KindFilter.Value value = currentKind();
		ProductExport.open(this, api(), value.kind(), value.category());
	}

	private void importExcel() {
		if (ImportWizard.show(this, api())) {
			Node clear = lookup("#list-clear-filters");
			if (clear instanceof Button button && button.isVisible() && !button.isDisabled()) {
				button.fire();
			} else {
				searchField().clear();
				reloadFirstPage(null);
			}
		}
	}

	private void printBarcode(ProductDetail current) {
		ProductDto product = current.product();
		Path chosen = CatalogFiles.picker().savePdf(this, "MaVach_" + product.productId() + ".pdf");
		if (chosen == null) {
			return;
		}
		Path file = BarcodeSheetWriter.withExtension(chosen);
		Tasks.call(() -> {
			BarcodeSheetWriter.write(file, product.productId(), product.name());
			return CatalogFiles.picker().open(file);
		}).waitCursor(this).onSuccess(opened -> Toasts.success("Đã tạo file mã vạch " + file.getFileName()
				+ (opened ? "" : " (máy không tự mở được, hãy mở file bằng trình xem PDF)")))
				.errorPrefix("Không thể tạo file mã vạch: ").start();
	}
}
