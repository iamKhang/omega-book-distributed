package ui;

import java.awt.Image;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;

import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumnModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.api.ProductQuery;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.export.ProductExcel;
import com.omegabook.client.print.BarcodeSheetWriter;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.ImageFiles;
import com.omegabook.client.swing.SVGIcon;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Quản lý sản phẩm qua REST API: danh sách phân trang, lọc, thêm/sửa, ảnh, xuất Excel và tạo tem mã vạch.
 *
 * @author thanhcanhit
 */
public class ProductManagement_GUI extends javax.swing.JPanel {

	private static final long serialVersionUID = -7735722976684885532L;
	private static final int PAGE_SIZE = 50;
	private static final String[] COLUMNS = { "Mã sản phẩm", "Tên sản phẩm", "Giá vốn", "Giá bán", "Tồn cửa hàng",
			"Tồn toàn chuỗi" };
	private static final String ALL = "Tất cả";
	private static final String NO_IMAGE = "Không có hình ảnh mô tả";

	/** Dữ liệu tải lúc mở màn hình. */
	private record InitialData(List<BrandDto> brands, PageResponse<ProductDto> page) {
	}

	/** Kết quả thêm/sửa: sản phẩm đã lưu và lỗi khi lưu ảnh (nếu có). */
	private record SaveResult(ProductDto product, Throwable imageError) {
	}

	private final transient OmegaBookApi api = ClientContext.api();
	private final transient BusyGuard guard;
	private final JFileChooser fileChooser_productImg = new JFileChooser();
	private DefaultTableModel tblModel_products;

	private transient List<BrandDto> brands = List.of();
	/** Bộ lọc và trang (đánh số từ 0) đang hiển thị. */
	private transient ProductQuery query = ProductQuery.ALL;
	private int page;
	/** Sản phẩm của trang đang hiển thị, cùng thứ tự với các dòng của {@link #tblModel_products}. */
	private transient List<ProductDto> products = List.of();
	/** Sản phẩm đang mở trên form, {@code null} khi đang nhập sản phẩm mới. */
	private transient ProductDto currentProduct;
	/** Ảnh người dùng vừa chọn, chỉ gửi lên server khi bấm "Thêm" hoặc "Cập nhật". */
	private byte[] pendingImage;
	/** Tăng mỗi lần đổi sản phẩm, để bỏ qua ảnh của sản phẩm trước tải về muộn. */
	private int imageRequest;

	public ProductManagement_GUI() {
		initComponents();
		guard = new BusyGuard(this, btn_search, btn_filter, btn_reset, btn_previous, btn_next, btn_add, btn_update,
				btn_clear, btn_selectImg, btn_exportExcel, btn_export, btn_generateBarcode);
		Ui.lockWithout(Permission.PRODUCT_EDIT, btn_add, btn_update, btn_selectImg);
		init();
		guard.run(() -> new InitialData(api.brands(null), api.searchProducts(ProductQuery.ALL, 0, PAGE_SIZE)),
				data -> {
					renderBrands(data.brands());
					showPage(ProductQuery.ALL, data.page(), null);
				}, "Không thể tải danh sách sản phẩm: ");
	}

	private void init() {
		fileChooser_productImg.setCurrentDirectory(new File(System.getProperty("user.home")));
		fileChooser_productImg.setFileFilter(
				new FileNameExtensionFilter("Hình ảnh JPEG, PNG, GIF (tối đa 2 MB)", "jpg", "jpeg", "png", "gif"));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm (VD: SP1102)");
		txt_search.addActionListener(event -> btn_search.doClick());
		txt_name.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Tên sản phẩm");
		txt_name.addActionListener(event -> btn_filter.doClick());
		txt_productId.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Tự tạo khi thêm mới");
		// Giai đoạn 4: sách bán theo giá bìa, văn phòng phẩm theo giá cửa hàng đặt; giá vốn và tồn kho chỉ thay
		// đổi qua chứng từ kho (phiếu nhập, bán hàng, chuyển kho, kiểm kê...).
		txt_productPrice.setEditable(true);
		txt_productPrice.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Giá bìa / giá bán (VD: 86000)");
		txt_productPrice.setToolTipText("Giá bán đã gồm VAT: sách là giá bìa in trên sách, văn phòng phẩm do cửa hàng đặt");
		lbl_productCostPrice.setText("Giá vốn");
		txt_productCostPrice.setEditable(false);
		txt_productCostPrice.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Tính từ phiếu nhập");
		txt_productCostPrice.setToolTipText("Giá vốn bình quân gia quyền, cập nhật mỗi lần nhận hàng nhập kho");
		txt_productInventory.setEditable(false);
		txt_productInventory.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Nhập kho qua phiếu nhập");
		txt_productInventory.setToolTipText("Tồn bán được tại cửa hàng của bạn / toàn chuỗi");
		btn_stockByStore.setToolTipText("Xem tồn từng cửa hàng");
		btn_stockByStore.addActionListener(event -> showStockByStore());
		pnl_container5.add(btn_stockByStore);
		lbl_pageNumber.setText("");

		initTable();
		cmb_type.setModel(new DefaultComboBoxModel<>(new String[] { ALL, "Sách", "Văn phòng phẩm" }));
		renderComboboxType();
		cmb_bookCategory.setModel(new DefaultComboBoxModel<>(names(BookCategory.values())));
		cmb_bookType.setModel(new DefaultComboBoxModel<>(names(BookOrigin.values())));
		cmb_stationeryType.setModel(new DefaultComboBoxModel<>(names(StationeryType.values())));
		cmb_stationeryBrand.setModel(new DefaultComboBoxModel<>());
		renderComboboxTypeEx();

		cmb_productType.addActionListener(event -> toggleProductDetail());
		toggleProductDetail();
		renderImage(null);
	}

	private void formatTable() {
		DefaultTableCellRenderer rightAlign = new DefaultTableCellRenderer();
		rightAlign.setHorizontalAlignment(JLabel.RIGHT);
		TableColumnModel columnModel = tbl_products.getColumnModel();
		for (int index : new int[] { 2, 3, 4 }) {
			columnModel.getColumn(index).setCellRenderer(rightAlign);
		}
	}

	private void initTable() {
		tblModel_products = new DefaultTableModel(COLUMNS, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
		tbl_products.setModel(tblModel_products);
		tbl_products.getSelectionModel().addListSelectionListener(event -> {
			if (!event.getValueIsAdjusting()) {
				showSelectedProduct();
			}
		});
		formatTable();
	}

	private static String[] names(Enum<?>[] values) {
		String[] names = new String[values.length];
		for (int i = 0; i < values.length; i++) {
			names[i] = switch (values[i]) {
			case BookCategory category -> category.displayName();
			case BookOrigin origin -> origin.displayName();
			case StationeryType type -> type.displayName();
			default -> values[i].name();
			};
		}
		return names;
	}

	private static String[] withAll(String[] names) {
		String[] result = new String[names.length + 1];
		result[0] = ALL;
		System.arraycopy(names, 0, result, 1, names.length);
		return result;
	}

	// ------------------------------------------------------------------------------- Danh sách

	private void renderBrands(List<BrandDto> list) {
		brands = list;
		DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
		for (BrandDto brand : brands) {
			model.addElement(brand.name() + " (" + brand.brandId() + ")");
		}
		cmb_stationeryBrand.setModel(model);
	}

	private void loadPage(ProductQuery newQuery, int newPage, String selectId) {
		guard.run(() -> api.searchProducts(newQuery, newPage, PAGE_SIZE),
				result -> showPage(newQuery, result, selectId), "Không thể tải danh sách sản phẩm: ");
	}

	private void showPage(ProductQuery newQuery, PageResponse<ProductDto> result, String selectId) {
		// Trang đang xem không còn (ví dụ số sản phẩm khớp bộ lọc giảm đi): chuyển về trang cuối
		if (result.content().isEmpty() && result.page() > 0 && result.totalPages() > 0) {
			loadPage(newQuery, result.totalPages() - 1, selectId);
			return;
		}
		query = newQuery;
		page = result.page();
		products = result.content();
		tblModel_products.setRowCount(0);
		for (ProductDto product : products) {
			tblModel_products.addRow(new Object[] { product.productId(), product.name(),
					Money.vnd(product.costPrice()), Money.vnd(product.price()), product.storeInventory(),
					product.inventory() });
		}
		lbl_pageNumber.setText((result.totalElements() == 0 ? 0 : page + 1) + "/" + result.totalPages());
		lbl_pageNumber.setToolTipText(result.totalElements() + " sản phẩm");
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(result.hasNext());
		if (products.isEmpty() && newQuery != ProductQuery.ALL) {
			Toasts.info("Không có sản phẩm nào khớp điều kiện tìm kiếm");
		}
		selectProduct(selectId);
	}

	/** Chọn dòng của sản phẩm trên trang hiện tại; không có thì giữ nguyên form. */
	private void selectProduct(String productId) {
		for (int row = 0; productId != null && row < products.size(); row++) {
			if (products.get(row).productId().equals(productId)) {
				int viewRow = tbl_products.convertRowIndexToView(row);
				if (viewRow >= 0) {
					tbl_products.setRowSelectionInterval(viewRow, viewRow);
					tbl_products.scrollRectToVisible(tbl_products.getCellRect(viewRow, 0, true));
				}
				return;
			}
		}
	}

	private void renderComboboxType() {
		int kind = cmb_type.getSelectedIndex();
		String[] items = switch (kind) {
		case 1 -> withAll(names(BookCategory.values()));
		case 2 -> withAll(names(StationeryType.values()));
		default -> new String[] { ALL };
		};
		cmb_typeDetail.setModel(new DefaultComboBoxModel<>(items));
		cmb_typeDetail.setEnabled(kind > 0);
	}

	private void renderComboboxTypeEx() {
		int kind = cbo_typeEx.getSelectedIndex();
		String[] items = switch (kind) {
		case 1 -> withAll(names(BookCategory.values()));
		case 2 -> withAll(names(StationeryType.values()));
		default -> new String[] { ALL };
		};
		cbo_categoryEx.setModel(new DefaultComboBoxModel<>(items));
		// Bản cũ khóa nhầm ô "Loại sản phẩm" khi chọn "Tất cả", không đổi lại được nữa
		cbo_categoryEx.setEnabled(kind > 0);
	}

	/** Loại sản phẩm theo vị trí trong danh sách chọn có mục "Tất cả" đứng đầu. */
	private static ProductKind kindOf(int index) {
		return switch (index) {
		case 1 -> ProductKind.BOOK;
		case 2 -> ProductKind.STATIONERY;
		default -> null;
		};
	}

	private static ProductQuery queryOf(String name, int kindIndex, int detailIndex, boolean outOfStock) {
		ProductKind kind = kindOf(kindIndex);
		BookCategory category = kind == ProductKind.BOOK && detailIndex > 0 ? BookCategory.values()[detailIndex - 1]
				: null;
		StationeryType type = kind == ProductKind.STATIONERY && detailIndex > 0
				? StationeryType.values()[detailIndex - 1]
				: null;
		return new ProductQuery(null, name, kind, category, type, outOfStock ? Boolean.TRUE : null);
	}

	private void resetFilters() {
		txt_name.setText("");
		chk_empty.setSelected(false);
		cmb_type.setSelectedIndex(0);
		renderComboboxType();
	}

	// ------------------------------------------------------------------------------- Form sản phẩm

	private void toggleProductDetail() {
		boolean isBook = cmb_productType.getSelectedIndex() == 0;
		scr_bookDetail.setVisible(isBook);
		scr_stationeryDetail.setVisible(!isBook);
		pnl_rightCenter.revalidate();
		pnl_rightCenter.repaint();
	}

	private void showSelectedProduct() {
		int viewRow = tbl_products.getSelectedRow();
		if (viewRow < 0) {
			return;
		}
		ProductDto product = products.get(tbl_products.convertRowIndexToModel(viewRow));
		boolean sameProduct = currentProduct != null && currentProduct.productId().equals(product.productId());
		if (sameProduct && product.equals(currentProduct)) {
			return; // Chọn lại đúng sản phẩm đang mở (ví dụ sau khi tải lại trang): giữ nguyên form và ảnh
		}
		if (!sameProduct) {
			pendingImage = null;
		}
		showProduct(product);
	}

	/** Hiện sản phẩm lên form. Ảnh đang chờ lưu (nếu có) được giữ nguyên. */
	private void showProduct(ProductDto product) {
		currentProduct = product;
		txt_productId.setText(product.productId());
		txa_productName.setText(product.name());
		txt_productCostPrice.setText(Money.vnd(product.costPrice()));
		txt_productPrice.setText(plain(product.price()));
		txt_productVAT.setText(plain(product.vat()));
		txt_productInventory.setText(product.storeInventory() + " / " + product.inventory());
		cmb_productType.setSelectedIndex(product.kind() == ProductKind.BOOK ? 0 : 1);
		// Server không cho đổi loại sản phẩm (mã sản phẩm phụ thuộc vào loại)
		cmb_productType.setEnabled(false);
		cmb_productType.setToolTipText("Không thể đổi loại của sản phẩm đã có");

		clearDetailFields();
		BookDetails book = product.book();
		if (book != null) {
			txt_bookAuthor.setText(book.author());
			txt_bookLanguage.setText(book.language());
			txt_bookPublisher.setText(book.publisher());
			txt_bookPublishDate.setText(book.publishYear() == null ? "" : book.publishYear().toString());
			txt_bookTranslator.setText(book.translator() == null ? "" : book.translator());
			txt_bookQuantityPage.setText(book.pageQuantity() == null ? "" : book.pageQuantity().toString());
			txa_bookDescription.setText(book.description() == null ? "" : book.description());
			cmb_bookCategory.setSelectedIndex(book.category().ordinal());
			cmb_bookHardCover.setSelectedIndex(book.hardCover() ? 0 : 1);
			cmb_bookType.setSelectedIndex(book.origin().ordinal());
		}
		StationeryDetails stationery = product.stationery();
		if (stationery != null) {
			txt_stationeryColor.setText(stationery.color());
			txt_stationeryOrigin.setText(stationery.origin());
			txt_stationeryWeight.setText(stationery.weight() == null ? "" : plain(stationery.weight()));
			txt_stationeryMaterial.setText(stationery.material());
			cmb_stationeryType.setSelectedIndex(stationery.type().ordinal());
			cmb_stationeryBrand.setSelectedIndex(brandIndex(stationery.brandId()));
		}
		toggleProductDetail();

		if (pendingImage != null) {
			imageRequest++;
			renderImage(pendingImage);
		} else {
			loadImage(product);
		}
	}

	private int brandIndex(String brandId) {
		for (int i = 0; i < brands.size(); i++) {
			if (brands.get(i).brandId().equals(brandId)) {
				return i;
			}
		}
		return -1;
	}

	/** Tải ảnh ở nền, không khóa màn hình; chỉ tải khi sản phẩm có ảnh. */
	private void loadImage(ProductDto product) {
		int request = ++imageRequest;
		if (!product.hasImage()) {
			renderImage(null);
			return;
		}
		lbl_productImg.setIcon(null);
		lbl_productImg.setText("Đang tải hình ảnh...");
		Background.run(() -> api.productImage(product.productId()), image -> {
			if (request == imageRequest) {
				renderImage(image);
			}
		}, error -> {
			if (request == imageRequest) {
				lbl_productImg.setText("Không tải được hình ảnh");
			}
		});
	}

	/** Hiện ảnh vừa khung, giữ đúng tỉ lệ (bản cũ kéo giãn ảnh theo khung vuông). */
	private void renderImage(byte[] data) {
		if (data == null) {
			lbl_productImg.setIcon(null);
			lbl_productImg.setText(NO_IMAGE);
			return;
		}
		ImageIcon icon = new ImageIcon(data);
		if (icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) {
			lbl_productImg.setIcon(null);
			lbl_productImg.setText("Không đọc được hình ảnh");
			return;
		}
		int boxWidth = lbl_productImg.getWidth() > 0 ? lbl_productImg.getWidth() : 200;
		int boxHeight = lbl_productImg.getHeight() > 0 ? lbl_productImg.getHeight() : 200;
		double scale = Math.min((double) boxWidth / icon.getIconWidth(), (double) boxHeight / icon.getIconHeight());
		int width = Math.max(1, (int) Math.round(icon.getIconWidth() * scale));
		int height = Math.max(1, (int) Math.round(icon.getIconHeight() * scale));
		lbl_productImg.setIcon(new ImageIcon(icon.getImage().getScaledInstance(width, height, Image.SCALE_SMOOTH)));
		lbl_productImg.setText("");
	}

	private void clearDetailFields() {
		for (JTextField field : new JTextField[] { txt_bookAuthor, txt_bookLanguage, txt_bookPublishDate,
				txt_bookPublisher, txt_bookQuantityPage, txt_bookTranslator, txt_stationeryColor, txt_stationeryOrigin,
				txt_stationeryWeight, txt_stationeryMaterial }) {
			field.setText("");
		}
		txa_bookDescription.setText("");
		cmb_bookCategory.setSelectedIndex(0);
		cmb_bookType.setSelectedIndex(0);
		cmb_bookHardCover.setSelectedIndex(0);
		cmb_stationeryType.setSelectedIndex(0);
		cmb_stationeryBrand.setSelectedIndex(brands.isEmpty() ? -1 : 0);
	}

	public void clearAllValue() {
		tbl_products.clearSelection();
		currentProduct = null;
		pendingImage = null;
		imageRequest++;
		for (JTextField field : new JTextField[] { txt_productId, txt_productCostPrice, txt_productPrice,
				txt_productInventory, txt_productVAT }) {
			field.setText("");
		}
		txa_productName.setText("");
		clearDetailFields();
		cmb_productType.setEnabled(true);
		cmb_productType.setToolTipText(null);
		cmb_productType.setSelectedIndex(0);
		toggleProductDetail();
		fileChooser_productImg.setSelectedFile(null);
		renderImage(null);
	}

	public void showMessageFocus(String message, JComponent item) {
		Toasts.warning(message);
		item.requestFocusInWindow();
		if (item instanceof JTextField field) {
			field.selectAll();
		}
		if (item instanceof JTextArea area) {
			area.selectAll();
		}
	}

	/** Số dạng "131400" thay vì "131400.0" để sửa lại cho dễ. */
	private static String plain(double value) {
		return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
	}

	private static Double parseDecimal(JTextField field) {
		String text = field.getText().trim().replace(" ", "");
		if (text.indexOf(',') >= 0 && text.indexOf('.') < 0) {
			text = text.replace(',', '.');
		}
		try {
			double value = Double.parseDouble(text);
			return Double.isFinite(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static Integer parseInteger(JTextField field) {
		try {
			return Integer.valueOf(field.getText().trim().replace(" ", ""));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String textOrNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	/** Đọc và kiểm tra form. Trả về {@code null} (đã báo lỗi và đặt con trỏ vào ô sai) nếu dữ liệu không hợp lệ. */
	private ProductRequest formRequest() {
		String name = txa_productName.getText().trim();
		if (name.isEmpty()) {
			showMessageFocus("Tên sản phẩm không được rỗng", txa_productName);
			return null;
		}
		Double price = parseDecimal(txt_productPrice);
		if (price == null || price <= 0) {
			showMessageFocus("Giá bán phải là số lớn hơn 0 (VD: 86000). Sách nhập đúng giá bìa", txt_productPrice);
			return null;
		}
		Double vat = parseDecimal(txt_productVAT);
		if (vat == null || vat < 0 || vat > 100) {
			showMessageFocus("VAT phải là số từ 0 đến 100 (VD: 5, 10)", txt_productVAT);
			return null;
		}

		if (cmb_productType.getSelectedIndex() == 0) {
			BookDetails book = bookFromForm();
			return book == null ? null
					: new ProductRequest(name, ProductKind.BOOK, price, vat, book, null);
		}
		StationeryDetails stationery = stationeryFromForm();
		return stationery == null ? null
				: new ProductRequest(name, ProductKind.STATIONERY, price, vat, null, stationery);
	}

	private BookDetails bookFromForm() {
		String author = txt_bookAuthor.getText().trim();
		if (author.isEmpty()) {
			showMessageFocus("Tác giả sách không được rỗng", txt_bookAuthor);
			return null;
		}
		String publisher = txt_bookPublisher.getText().trim();
		if (publisher.isEmpty()) {
			showMessageFocus("Nhà xuất bản sách không được rỗng", txt_bookPublisher);
			return null;
		}
		Integer publishYear = parseInteger(txt_bookPublishDate);
		int thisYear = Year.now().getValue();
		if (publishYear == null || publishYear < 1900 || publishYear > thisYear) {
			showMessageFocus("Năm xuất bản phải là số từ 1900 đến " + thisYear, txt_bookPublishDate);
			return null;
		}
		String language = txt_bookLanguage.getText().trim();
		if (language.isEmpty()) {
			showMessageFocus("Ngôn ngữ sách không được rỗng", txt_bookLanguage);
			return null;
		}
		Integer pageQuantity = parseInteger(txt_bookQuantityPage);
		if (pageQuantity == null || pageQuantity <= 0) {
			showMessageFocus("Số trang sách phải là số nguyên lớn hơn 0", txt_bookQuantityPage);
			return null;
		}
		return new BookDetails(author, publisher, publishYear, textOrNull(txa_bookDescription.getText()),
				pageQuantity, cmb_bookHardCover.getSelectedIndex() == 0, language,
				textOrNull(txt_bookTranslator.getText()), BookOrigin.values()[cmb_bookType.getSelectedIndex()],
				BookCategory.values()[cmb_bookCategory.getSelectedIndex()]);
	}

	private StationeryDetails stationeryFromForm() {
		String origin = txt_stationeryOrigin.getText().trim();
		if (origin.isEmpty()) {
			showMessageFocus("Xuất xứ văn phòng phẩm không được rỗng", txt_stationeryOrigin);
			return null;
		}
		String color = txt_stationeryColor.getText().trim();
		if (color.isEmpty() || color.length() > 255) {
			showMessageFocus("Màu sắc văn phòng phẩm không được rỗng và tối đa 255 kí tự", txt_stationeryColor);
			return null;
		}
		String material = txt_stationeryMaterial.getText().trim();
		if (material.isEmpty()) {
			showMessageFocus("Chất liệu văn phòng phẩm không được rỗng", txt_stationeryMaterial);
			return null;
		}
		Double weight = parseDecimal(txt_stationeryWeight);
		if (weight == null || weight <= 0) {
			showMessageFocus("Trọng lượng phải là số lớn hơn 0 (VD: 5, 10.5)", txt_stationeryWeight);
			return null;
		}
		int brand = cmb_stationeryBrand.getSelectedIndex();
		if (brand < 0 || brand >= brands.size()) {
			showMessageFocus("Chưa chọn thương hiệu (thêm thương hiệu ở mục \"Quản lí thương hiệu\")",
					cmb_stationeryBrand);
			return null;
		}
		return new StationeryDetails(color, weight, material, origin,
				StationeryType.values()[cmb_stationeryType.getSelectedIndex()], brands.get(brand).brandId(), null);
	}

	// ------------------------------------------------------------------------------- Lưu

	/** Chạy ở luồng nền: lưu sản phẩm rồi lưu ảnh (nếu có ảnh mới). */
	private SaveResult save(String productId, ProductRequest request, byte[] image) {
		ProductDto saved = productId == null ? api.createProduct(request) : api.updateProduct(productId, request);
		if (image == null) {
			return new SaveResult(saved, null);
		}
		try {
			api.saveProductImage(saved.productId(), image);
		} catch (RuntimeException e) {
			return new SaveResult(saved, e);
		}
		return new SaveResult(api.product(saved.productId()), null);
	}

	private void afterSave(SaveResult result, String action) {
		ProductDto product = result.product();
		if (result.imageError() == null) {
			pendingImage = null;
			Toasts.success("Đã " + action + " sản phẩm " + product.productId());
		} else {
			// Giữ ảnh đang chờ để người dùng bấm "Cập nhật" lưu lại
			Toasts.error("Đã " + action + " sản phẩm " + product.productId() + " nhưng chưa lưu được hình ảnh: ",
					result.imageError());
		}
		showProduct(product);
	}

	private String printedBy() {
		EmployeeDto employee = ClientContext.employee();
		return employee == null ? null : employee.employeeId() + " - " + employee.name();
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the Form Editor.
	 */
	// <editor-fold defaultstate="collapsed" desc="Generated
	// Code">//GEN-BEGIN:initComponents
	private void initComponents() {

		pnl_exportOption = new javax.swing.JFrame();
		pnl_header1 = new javax.swing.JPanel();
		lbl_title = new javax.swing.JLabel();
		pnl_body = new javax.swing.JPanel();
		pnl_type1 = new javax.swing.JPanel();
		lbl_type1 = new javax.swing.JLabel();
		cbo_typeEx = new javax.swing.JComboBox<>();
		pnl_category = new javax.swing.JPanel();
		lbl_category = new javax.swing.JLabel();
		cbo_categoryEx = new javax.swing.JComboBox<>();
		pnl_footer = new javax.swing.JPanel();
		bnt_cancel = new javax.swing.JButton();
		btn_export = new javax.swing.JButton();
		splitPane_main = new javax.swing.JSplitPane();
		pnl_left = new javax.swing.JPanel();
		pnl_header = new javax.swing.JPanel();
		pnl_search = new javax.swing.JPanel();
		txt_search = new javax.swing.JTextField();
		btn_search = new javax.swing.JButton();
		pnl_filter = new javax.swing.JPanel();
		pnl_container20 = new javax.swing.JPanel();
		pnl_name = new javax.swing.JPanel();
		lbl_name = new javax.swing.JLabel();
		txt_name = new javax.swing.JTextField();
		pnl_empty = new javax.swing.JPanel();
		chk_empty = new javax.swing.JCheckBox();
		pnl_type = new javax.swing.JPanel();
		lbl_type = new javax.swing.JLabel();
		cmb_type = new javax.swing.JComboBox<>();
		pnl_typeDetail = new javax.swing.JPanel();
		lbl_typeDetail = new javax.swing.JLabel();
		cmb_typeDetail = new javax.swing.JComboBox<>();
		pnl_container21 = new javax.swing.JPanel();
		btn_filter = new javax.swing.JButton();
		pnl_cart = new javax.swing.JPanel();
		scr_cart = new javax.swing.JScrollPane();
		tbl_products = new javax.swing.JTable();
		pnl_cartFooter = new javax.swing.JPanel();
		btn_reset = new javax.swing.JButton();
		btn_previous = new javax.swing.JButton();
		lbl_pageNumber = new javax.swing.JLabel();
		btn_next = new javax.swing.JButton();
		btn_generateBarcode = new javax.swing.JButton();
		btn_exportExcel = new javax.swing.JButton();
		pnl_right = new javax.swing.JPanel();
		pnl_control = new javax.swing.JPanel();
		btn_clear = new javax.swing.JButton();
		btn_update = new javax.swing.JButton();
		btn_add = new javax.swing.JButton();
		pnl_rightCenter = new javax.swing.JPanel();
		scr_productInfo = new javax.swing.JScrollPane();
		pnl_productInfo = new javax.swing.JPanel();
		pnl_productTop = new javax.swing.JPanel();
		pnl_productTopLeft = new javax.swing.JPanel();
		lbl_productImg = new javax.swing.JLabel();
		btn_selectImg = new javax.swing.JButton();
		pnl_productTopRight = new javax.swing.JPanel();
		pnl_orderId = new javax.swing.JPanel();
		pnl_container = new javax.swing.JPanel();
		lbl_productId = new javax.swing.JLabel();
		txt_productId = new javax.swing.JTextField();
		pnl_container1 = new javax.swing.JPanel();
		pnl_containerName = new javax.swing.JPanel();
		lbl_productName = new javax.swing.JLabel();
		scr_productName = new javax.swing.JScrollPane();
		txa_productName = new javax.swing.JTextArea();
		pnl_productCenter = new javax.swing.JPanel();
		pnl_container3 = new javax.swing.JPanel();
		lbl_productCostPrice = new javax.swing.JLabel();
		txt_productCostPrice = new javax.swing.JTextField();
		pnl_container4 = new javax.swing.JPanel();
		lbl_productPrice = new javax.swing.JLabel();
		txt_productPrice = new javax.swing.JTextField();
		pnl_container5 = new javax.swing.JPanel();
		lbl_productInventory = new javax.swing.JLabel();
		txt_productInventory = new javax.swing.JTextField();
		pnl_container6 = new javax.swing.JPanel();
		lbl_productVAT = new javax.swing.JLabel();
		txt_productVAT = new javax.swing.JTextField();
		pnl_container2 = new javax.swing.JPanel();
		lbl_productType = new javax.swing.JLabel();
		cmb_productType = new javax.swing.JComboBox<>();
		filler1 = new javax.swing.Box.Filler(new java.awt.Dimension(0, 10), new java.awt.Dimension(0, 10),
				new java.awt.Dimension(32767, 10));
		scr_stationeryDetail = new javax.swing.JScrollPane();
		pnl_stationeryDetail = new javax.swing.JPanel();
		pnl_stationery = new javax.swing.JPanel();
		pnl_container23 = new javax.swing.JPanel();
		lbl_stationeryColor = new javax.swing.JLabel();
		txt_stationeryColor = new javax.swing.JTextField();
		pnl_container24 = new javax.swing.JPanel();
		lbl_stationeryType = new javax.swing.JLabel();
		cmb_stationeryType = new javax.swing.JComboBox<>();
		pnl_container25 = new javax.swing.JPanel();
		lbl_stationeryOrigin = new javax.swing.JLabel();
		txt_stationeryOrigin = new javax.swing.JTextField();
		pnl_container26 = new javax.swing.JPanel();
		lbl_stationeryWeight = new javax.swing.JLabel();
		txt_stationeryWeight = new javax.swing.JTextField();
		pnl_container27 = new javax.swing.JPanel();
		lbl_stationeryMaterial = new javax.swing.JLabel();
		txt_stationeryMaterial = new javax.swing.JTextField();
		pnl_container28 = new javax.swing.JPanel();
		lbl_stationeryBrand = new javax.swing.JLabel();
		cmb_stationeryBrand = new javax.swing.JComboBox<>();
		scr_bookDetail = new javax.swing.JScrollPane();
		pnl_bookDetail = new javax.swing.JPanel();
		pnl_bookAuthor = new javax.swing.JPanel();
		lbl_bookAuthor = new javax.swing.JLabel();
		txt_bookAuthor = new javax.swing.JTextField();
		pnl_bookPublisher = new javax.swing.JPanel();
		lbl_bookPublisher = new javax.swing.JLabel();
		txt_bookPublisher = new javax.swing.JTextField();
		pnl_container15 = new javax.swing.JPanel();
		lbl_bookTranslator = new javax.swing.JLabel();
		txt_bookTranslator = new javax.swing.JTextField();
		pnl_container17 = new javax.swing.JPanel();
		lbl_bookType = new javax.swing.JLabel();
		cmb_bookType = new javax.swing.JComboBox<>();
		pnl_container18 = new javax.swing.JPanel();
		lbl_bookCategory1 = new javax.swing.JLabel();
		cmb_bookCategory = new javax.swing.JComboBox<>();
		pnl_bookCenter = new javax.swing.JPanel();
		pnl_container11 = new javax.swing.JPanel();
		lbl_bookPublishDate = new javax.swing.JLabel();
		txt_bookPublishDate = new javax.swing.JTextField();
		pnl_container12 = new javax.swing.JPanel();
		lbl_bookHardCover = new javax.swing.JLabel();
		cmb_bookHardCover = new javax.swing.JComboBox<>();
		pnl_container13 = new javax.swing.JPanel();
		lbl_bookQuantityPage = new javax.swing.JLabel();
		txt_bookQuantityPage = new javax.swing.JTextField();
		pnl_container14 = new javax.swing.JPanel();
		lbl_bookLanguage = new javax.swing.JLabel();
		txt_bookLanguage = new javax.swing.JTextField();
		pnl_container7 = new javax.swing.JPanel();
		pnl_container16 = new javax.swing.JPanel();
		lbl_bookDescription = new javax.swing.JLabel();
		scr_productDescription = new javax.swing.JScrollPane();
		txa_bookDescription = new javax.swing.JTextArea();

		pnl_exportOption.setMinimumSize(new java.awt.Dimension(400, 300));
		pnl_exportOption.setLocationRelativeTo(null);
		pnl_exportOption.setResizable(false);

		pnl_header1.setPreferredSize(new java.awt.Dimension(400, 40));

		lbl_title.setFont(new java.awt.Font("Segoe UI", 1, 18)); // NOI18N
		lbl_title.setText("TÙY CHỌN");
		lbl_title.setToolTipText("");
		lbl_title.setPreferredSize(new java.awt.Dimension(95, 40));
		pnl_header1.add(lbl_title);

		pnl_exportOption.getContentPane().add(pnl_header1, java.awt.BorderLayout.NORTH);

		pnl_body.setPreferredSize(new java.awt.Dimension(400, 150));
		pnl_body.setLayout(new javax.swing.BoxLayout(pnl_body, javax.swing.BoxLayout.Y_AXIS));

		pnl_type1.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 5, 1, 5));
		pnl_type1.setMaximumSize(new java.awt.Dimension(32805, 50));
		pnl_type1.setPreferredSize(new java.awt.Dimension(100, 50));
		pnl_type1.setLayout(new javax.swing.BoxLayout(pnl_type1, javax.swing.BoxLayout.LINE_AXIS));

		lbl_type1.setText("Loại sản phẩm:");
		lbl_type1.setMaximumSize(new java.awt.Dimension(100, 16));
		lbl_type1.setMinimumSize(new java.awt.Dimension(100, 16));
		lbl_type1.setPreferredSize(new java.awt.Dimension(110, 16));
		pnl_type1.add(lbl_type1);

		cbo_typeEx.setModel(
				new javax.swing.DefaultComboBoxModel<>(new String[] { "Tất cả", "Sách", "Văn phòng phẩm" }));
		cbo_typeEx.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				cbo_typeExActionPerformed(evt);
			}
		});
		pnl_type1.add(cbo_typeEx);

		pnl_body.add(pnl_type1);

		pnl_category.setBorder(javax.swing.BorderFactory
				.createCompoundBorder(javax.swing.BorderFactory.createEmptyBorder(10, 5, 1, 5), null));
		pnl_category.setMaximumSize(new java.awt.Dimension(32805, 50));
		pnl_category.setPreferredSize(new java.awt.Dimension(110, 50));
		pnl_category.setLayout(new javax.swing.BoxLayout(pnl_category, javax.swing.BoxLayout.LINE_AXIS));

		lbl_category.setText("Danh mục:");
		lbl_category.setToolTipText("");
		lbl_category.setPreferredSize(new java.awt.Dimension(110, 16));
		pnl_category.add(lbl_category);

		cbo_categoryEx.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Tất cả" }));
		pnl_category.add(cbo_categoryEx);

		pnl_body.add(pnl_category);

		pnl_exportOption.getContentPane().add(pnl_body, java.awt.BorderLayout.CENTER);

		pnl_footer.setPreferredSize(new java.awt.Dimension(400, 50));

		bnt_cancel.setText("Hủy");
		bnt_cancel.setPreferredSize(new java.awt.Dimension(72, 40));
		bnt_cancel.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				bnt_cancelActionPerformed(evt);
			}
		});
		pnl_footer.add(bnt_cancel);

		btn_export.setText("Xuất");
		btn_export.setPreferredSize(new java.awt.Dimension(72, 40));
		btn_export.addAncestorListener(new javax.swing.event.AncestorListener() {
			public void ancestorAdded(javax.swing.event.AncestorEvent evt) {
				btn_exportAncestorAdded(evt);
			}

			public void ancestorMoved(javax.swing.event.AncestorEvent evt) {
			}

			public void ancestorRemoved(javax.swing.event.AncestorEvent evt) {
			}
		});
		btn_export.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_exportActionPerformed(evt);
			}
		});
		pnl_footer.add(btn_export);

		pnl_exportOption.getContentPane().add(pnl_footer, java.awt.BorderLayout.SOUTH);

		setPreferredSize(new java.awt.Dimension(400, 300));
		setLayout(new java.awt.BorderLayout());

		splitPane_main.setResizeWeight(0.7);
		splitPane_main.setMinimumSize(new java.awt.Dimension(1305, 768));

		pnl_left.setMinimumSize(new java.awt.Dimension(400, 59));
		pnl_left.setPreferredSize(new java.awt.Dimension(800, 768));
		pnl_left.setLayout(new java.awt.BorderLayout());

		pnl_header
				.setBorder(javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Tìm kiếm & Lọc",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		pnl_header.setMinimumSize(new java.awt.Dimension(516, 150));
		pnl_header.setPreferredSize(new java.awt.Dimension(1366, 150));
		pnl_header.setLayout(new javax.swing.BoxLayout(pnl_header, javax.swing.BoxLayout.Y_AXIS));

		pnl_search.setMaximumSize(new java.awt.Dimension(2147483647, 40));
		pnl_search.setMinimumSize(new java.awt.Dimension(164, 40));
		pnl_search.setPreferredSize(new java.awt.Dimension(100, 40));
		pnl_search.setLayout(new javax.swing.BoxLayout(pnl_search, javax.swing.BoxLayout.LINE_AXIS));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm");
		pnl_search.add(txt_search);

		btn_search.setText("Tìm kiếm");
		btn_search.setMaximumSize(new java.awt.Dimension(100, 50));
		btn_search.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_search.setPreferredSize(new java.awt.Dimension(100, 50));
		btn_search.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_search.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_searchActionPerformed(evt);
			}
		});
		pnl_search.add(btn_search);

		pnl_header.add(pnl_search);

		pnl_filter.setMaximumSize(new java.awt.Dimension(32867, 80));
		pnl_filter.setMinimumSize(new java.awt.Dimension(506, 80));
		pnl_filter.setOpaque(false);
		pnl_filter.setPreferredSize(new java.awt.Dimension(100, 80));
		pnl_filter.setLayout(new javax.swing.BoxLayout(pnl_filter, javax.swing.BoxLayout.LINE_AXIS));

		pnl_container20.setMinimumSize(new java.awt.Dimension(406, 80));
		pnl_container20.setPreferredSize(new java.awt.Dimension(100, 80));
		pnl_container20.setLayout(new java.awt.GridLayout(2, 2, 5, 5));

		pnl_name.setLayout(new javax.swing.BoxLayout(pnl_name, javax.swing.BoxLayout.LINE_AXIS));

		lbl_name.setText("Tên sản phẩm");
		lbl_name.setPreferredSize(new java.awt.Dimension(110, 35));
		pnl_name.add(lbl_name);

		txt_name.setMinimumSize(new java.awt.Dimension(100, 22));
		pnl_name.add(txt_name);

		pnl_container20.add(pnl_name);

		pnl_empty.setMaximumSize(new java.awt.Dimension(100, 20));
		pnl_empty.setLayout(new javax.swing.BoxLayout(pnl_empty, javax.swing.BoxLayout.LINE_AXIS));

		chk_empty.setText("Sản phẩm hết hàng");
		chk_empty.setPreferredSize(new java.awt.Dimension(140, 35));
		pnl_empty.add(chk_empty);

		pnl_container20.add(pnl_empty);

		pnl_type.setLayout(new javax.swing.BoxLayout(pnl_type, javax.swing.BoxLayout.LINE_AXIS));

		lbl_type.setText("Loại sản phẩm");
		lbl_type.setPreferredSize(new java.awt.Dimension(110, 35));
		pnl_type.add(lbl_type);

		cmb_type.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Sách", "Văn phòng phẩm" }));
		cmb_type.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				cmb_typeActionPerformed(evt);
			}
		});
		pnl_type.add(cmb_type);

		pnl_container20.add(pnl_type);

		pnl_typeDetail.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 5, 0, 0));
		pnl_typeDetail.setPreferredSize(new java.awt.Dimension(140, 35));
		pnl_typeDetail.setLayout(new javax.swing.BoxLayout(pnl_typeDetail, javax.swing.BoxLayout.LINE_AXIS));

		lbl_typeDetail.setText("Loại chi tiết");
		lbl_typeDetail.setPreferredSize(new java.awt.Dimension(110, 35));
		pnl_typeDetail.add(lbl_typeDetail);

		cmb_typeDetail.setMinimumSize(new java.awt.Dimension(100, 22));
		pnl_typeDetail.add(cmb_typeDetail);

		pnl_container20.add(pnl_typeDetail);

		pnl_filter.add(pnl_container20);

		pnl_container21.setMaximumSize(new java.awt.Dimension(100, 32767));
		pnl_container21.setLayout(new java.awt.GridLayout(1, 0));

		btn_filter.setText("Lọc");
		btn_filter.setMaximumSize(new java.awt.Dimension(100, 50));
		btn_filter.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_filter.setPreferredSize(new java.awt.Dimension(100, 50));
		btn_filter.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_filter.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_filterActionPerformed(evt);
			}
		});
		pnl_container21.add(btn_filter);

		pnl_filter.add(pnl_container21);

		pnl_header.add(pnl_filter);

		pnl_left.add(pnl_header, java.awt.BorderLayout.NORTH);

		pnl_cart.setBorder(
				javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Danh sách sản phẩm",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		pnl_cart.setLayout(new java.awt.BorderLayout());

		tbl_products.setCursor(new java.awt.Cursor(java.awt.Cursor.DEFAULT_CURSOR));
		tbl_products.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
		tbl_products.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
		scr_cart.setViewportView(tbl_products);

		pnl_cart.add(scr_cart, java.awt.BorderLayout.CENTER);

		pnl_cartFooter.setMinimumSize(new java.awt.Dimension(509, 50));
		pnl_cartFooter.setPreferredSize(new java.awt.Dimension(800, 50));
		pnl_cartFooter.setLayout(new javax.swing.BoxLayout(pnl_cartFooter, javax.swing.BoxLayout.LINE_AXIS));

		btn_reset.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_reset.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/refresh.svg"));
		btn_reset.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_resetActionPerformed(evt);
			}
		});
		pnl_cartFooter.add(btn_reset);

		btn_previous.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_previous.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/prev.svg"));
		btn_previous.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_previousActionPerformed(evt);
			}
		});
		pnl_cartFooter.add(btn_previous);

		lbl_pageNumber.setHorizontalAlignment(javax.swing.SwingConstants.TRAILING);
		lbl_pageNumber.setText("1/10");
		lbl_pageNumber.setToolTipText("");
		lbl_pageNumber.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
		lbl_pageNumber.setMaximumSize(null);
		lbl_pageNumber.setMinimumSize(new java.awt.Dimension(100, 50));
		pnl_cartFooter.add(lbl_pageNumber);

		btn_next.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_next.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/next.svg"));
		btn_next.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_nextActionPerformed(evt);
			}
		});
		pnl_cartFooter.add(btn_next);

		btn_generateBarcode.setText("Tạo file barcode");
		btn_generateBarcode.setFocusPainted(false);
		btn_generateBarcode.setMaximumSize(null);
		btn_generateBarcode.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_generateBarcode.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_generateBarcodeActionPerformed(evt);
			}
		});
		btn_generateBarcode.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/barcode.svg"));
		pnl_cartFooter.add(btn_generateBarcode);

		btn_exportExcel.setText("Xuất");
		btn_exportExcel.setActionCommand("");
		btn_exportExcel.setMaximumSize(null);
		btn_exportExcel.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_exportExcel.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/excel.svg"));
		btn_exportExcel.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_exportExcelActionPerformed(evt);
			}
		});
		pnl_cartFooter.add(btn_exportExcel);

		pnl_cart.add(pnl_cartFooter, java.awt.BorderLayout.PAGE_END);

		pnl_left.add(pnl_cart, java.awt.BorderLayout.CENTER);

		splitPane_main.setLeftComponent(pnl_left);

		pnl_right.setMaximumSize(new java.awt.Dimension(500, 2147483647));
		pnl_right.setMinimumSize(new java.awt.Dimension(350, 39));
		pnl_right.setPreferredSize(new java.awt.Dimension(400, 768));
		pnl_right.setLayout(new java.awt.BorderLayout());

		pnl_control.setPreferredSize(new java.awt.Dimension(281, 50));
		pnl_control.setLayout(new java.awt.GridLayout(1, 3));

		btn_clear.setText("Xóa trắng");
		btn_clear.setToolTipText("");
		btn_clear.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/clear.svg"));
		btn_clear.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_clearActionPerformed(evt);
			}
		});
		pnl_control.add(btn_clear);

		btn_update.setText("Cập nhật");
		btn_update.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/update.svg"));
		btn_update.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_updateActionPerformed(evt);
			}
		});
		pnl_control.add(btn_update);

		btn_add.setText("Thêm");
		btn_add.setActionCommand("");
		btn_add.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/add.svg"));
		btn_add.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_addActionPerformed(evt);
			}
		});
		pnl_control.add(btn_add);

		pnl_right.add(pnl_control, java.awt.BorderLayout.SOUTH);

		pnl_rightCenter.setMinimumSize(new java.awt.Dimension(420, 2000));
		pnl_rightCenter.setName(""); // NOI18N
		pnl_rightCenter.setPreferredSize(new java.awt.Dimension(400, 600));
		pnl_rightCenter.setLayout(new javax.swing.BoxLayout(pnl_rightCenter, javax.swing.BoxLayout.Y_AXIS));

		scr_productInfo
				.setBorder(javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Thông tin sản phẩm",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		scr_productInfo.setMaximumSize(new java.awt.Dimension(32767, 800));
		scr_productInfo.setMinimumSize(new java.awt.Dimension(400, 400));

		pnl_productInfo.setMinimumSize(new java.awt.Dimension(400, 500));
		pnl_productInfo.setPreferredSize(new java.awt.Dimension(400, 500));
		pnl_productInfo.setLayout(new javax.swing.BoxLayout(pnl_productInfo, javax.swing.BoxLayout.Y_AXIS));

		pnl_productTop.setMinimumSize(new java.awt.Dimension(400, 250));
		pnl_productTop.setPreferredSize(new java.awt.Dimension(400, 250));
		pnl_productTop.setLayout(new java.awt.GridLayout(1, 0));

		pnl_productTopLeft.setMinimumSize(new java.awt.Dimension(109, 150));
		pnl_productTopLeft.setLayout(new java.awt.BorderLayout());

		lbl_productImg.putClientProperty(FlatClientProperties.STYLE, "" + "background:$Menu.background;");
		lbl_productImg.setFont(
				lbl_productImg.getFont().deriveFont((lbl_productImg.getFont().getStyle() | java.awt.Font.ITALIC)));
		lbl_productImg.setForeground(new java.awt.Color(153, 153, 153));
		lbl_productImg.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
		lbl_productImg.setMaximumSize(new java.awt.Dimension(200, 200));
		lbl_productImg.setMinimumSize(new java.awt.Dimension(200, 200));
		pnl_productTopLeft.add(lbl_productImg, java.awt.BorderLayout.CENTER);

		btn_selectImg.setText("Chọn hình ảnh");
		btn_selectImg.setIcon(SVGIcon.getSVGIcon("resources/imgs/productManagement/imgEdit.svg"));
		btn_selectImg.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_selectImgActionPerformed(evt);
			}
		});
		pnl_productTopLeft.add(btn_selectImg, java.awt.BorderLayout.SOUTH);

		pnl_productTop.add(pnl_productTopLeft);

		pnl_productTopRight.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 5, 0, 0));
		pnl_productTopRight.setMinimumSize(new java.awt.Dimension(300, 132));
		pnl_productTopRight.setPreferredSize(new java.awt.Dimension(200, 100));
		pnl_productTopRight.setLayout(new java.awt.BorderLayout());

		pnl_orderId.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderId.setLayout(new javax.swing.BoxLayout(pnl_orderId, javax.swing.BoxLayout.Y_AXIS));

		pnl_container.setMaximumSize(new java.awt.Dimension(2147483647, 40));
		pnl_container.setPreferredSize(new java.awt.Dimension(100, 40));
		pnl_container.setLayout(new javax.swing.BoxLayout(pnl_container, javax.swing.BoxLayout.LINE_AXIS));

		lbl_productId.setText("Mã sản phẩm");
		lbl_productId.setPreferredSize(new java.awt.Dimension(100, 25));
		pnl_container.add(lbl_productId);

		txt_productId.setEditable(false);
		txt_productId.setText(" SP01221232");
		pnl_container.add(txt_productId);

		pnl_orderId.add(pnl_container);

		pnl_container1.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 5, 0));
		pnl_container1.setMinimumSize(new java.awt.Dimension(200, 110));
		pnl_container1.setPreferredSize(new java.awt.Dimension(279, 140));
		pnl_container1.setLayout(new javax.swing.BoxLayout(pnl_container1, javax.swing.BoxLayout.Y_AXIS));

		pnl_containerName.setMaximumSize(new java.awt.Dimension(32767, 40));
		pnl_containerName.setLayout(new java.awt.GridLayout(1, 0));

		lbl_productName.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
		lbl_productName.setText("Tên sản phẩm");
		lbl_productName.setMaximumSize(new java.awt.Dimension(74, 49));
		lbl_productName.setPreferredSize(new java.awt.Dimension(100, 25));
		pnl_containerName.add(lbl_productName);

		pnl_container1.add(pnl_containerName);

		scr_productName.setMinimumSize(new java.awt.Dimension(100, 100));

		txa_productName.setColumns(15);
		txa_productName.setLineWrap(true);
		txa_productName.setRows(4);
		txa_productName.setTabSize(4);
		txa_productName.setText("Cuộc đời của thanhcanhit");
		scr_productName.setViewportView(txa_productName);

		pnl_container1.add(scr_productName);

		pnl_orderId.add(pnl_container1);

		pnl_productTopRight.add(pnl_orderId, java.awt.BorderLayout.CENTER);

		pnl_productTop.add(pnl_productTopRight);

		pnl_productInfo.add(pnl_productTop);

		pnl_productCenter.setLayout(new javax.swing.BoxLayout(pnl_productCenter, javax.swing.BoxLayout.Y_AXIS));

		pnl_container3.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
		pnl_container3.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_container3.setLayout(new javax.swing.BoxLayout(pnl_container3, javax.swing.BoxLayout.LINE_AXIS));

		lbl_productCostPrice.setText("Giá nhập");
		lbl_productCostPrice.setMaximumSize(null);
		lbl_productCostPrice.setMinimumSize(new java.awt.Dimension(110, 30));
		lbl_productCostPrice.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container3.add(lbl_productCostPrice);

		txt_productCostPrice.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_productCostPrice.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_productCostPrice.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container3.add(txt_productCostPrice);

		pnl_productCenter.add(pnl_container3);

		pnl_container4.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
		pnl_container4.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_container4.setLayout(new javax.swing.BoxLayout(pnl_container4, javax.swing.BoxLayout.LINE_AXIS));

		lbl_productPrice.setText("Giá bán");
		lbl_productPrice.setMinimumSize(new java.awt.Dimension(110, 30));
		lbl_productPrice.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container4.add(lbl_productPrice);

		txt_productPrice.setEditable(false);
		txt_productPrice.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_productPrice.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_productPrice.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container4.add(txt_productPrice);

		pnl_productCenter.add(pnl_container4);

		pnl_container5.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
		pnl_container5.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_container5.setLayout(new javax.swing.BoxLayout(pnl_container5, javax.swing.BoxLayout.LINE_AXIS));

		lbl_productInventory.setText("Tồn kho");
		lbl_productInventory.setMinimumSize(new java.awt.Dimension(110, 30));
		lbl_productInventory.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container5.add(lbl_productInventory);

		txt_productInventory.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_productInventory.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_productInventory.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container5.add(txt_productInventory);

		pnl_productCenter.add(pnl_container5);

		pnl_container6.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
		pnl_container6.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_container6.setLayout(new javax.swing.BoxLayout(pnl_container6, javax.swing.BoxLayout.LINE_AXIS));

		lbl_productVAT.setText("VAT");
		lbl_productVAT.setMinimumSize(new java.awt.Dimension(110, 30));
		lbl_productVAT.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container6.add(lbl_productVAT);

		txt_productVAT.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_productVAT.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_productVAT.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container6.add(txt_productVAT);

		pnl_productCenter.add(pnl_container6);

		pnl_container2.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
		pnl_container2.setLayout(new javax.swing.BoxLayout(pnl_container2, javax.swing.BoxLayout.LINE_AXIS));

		lbl_productType.setText("Loại sản phẩm");
		lbl_productType.setMaximumSize(null);
		lbl_productType.setMinimumSize(new java.awt.Dimension(110, 30));
		lbl_productType.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container2.add(lbl_productType);

		cmb_productType.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Sách", "Văn phòng phẩm" }));
		cmb_productType.setMaximumSize(new java.awt.Dimension(9999, 40));
		cmb_productType.setMinimumSize(new java.awt.Dimension(100, 35));
		cmb_productType.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container2.add(cmb_productType);

		pnl_productCenter.add(pnl_container2);

		pnl_productInfo.add(pnl_productCenter);

		scr_productInfo.setViewportView(pnl_productInfo);

		pnl_rightCenter.add(scr_productInfo);
		pnl_rightCenter.add(filler1);

		scr_stationeryDetail
				.setBorder(javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Chi tiết văn phòng phẩm",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		scr_stationeryDetail.setMinimumSize(new java.awt.Dimension(300, 300));
		scr_stationeryDetail.setPreferredSize(new java.awt.Dimension(420, 300));

		pnl_stationeryDetail.setMaximumSize(new java.awt.Dimension(899999, 9999));
		pnl_stationeryDetail.setMinimumSize(new java.awt.Dimension(425, 200));
		pnl_stationeryDetail.setPreferredSize(new java.awt.Dimension(400, 300));
		pnl_stationeryDetail.setLayout(new javax.swing.BoxLayout(pnl_stationeryDetail, javax.swing.BoxLayout.Y_AXIS));

		pnl_stationery.setLayout(new javax.swing.BoxLayout(pnl_stationery, javax.swing.BoxLayout.Y_AXIS));

		pnl_container23.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container23.setMaximumSize(new java.awt.Dimension(899999, 35));
		pnl_container23.setMinimumSize(new java.awt.Dimension(100, 35));
		pnl_container23.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container23.setLayout(new javax.swing.BoxLayout(pnl_container23, javax.swing.BoxLayout.LINE_AXIS));

		lbl_stationeryColor.setText("Màu sắc");
		lbl_stationeryColor.setToolTipText("");
		lbl_stationeryColor.setPreferredSize(new java.awt.Dimension(110, 30));
		lbl_stationeryColor.setRequestFocusEnabled(false);
		pnl_container23.add(lbl_stationeryColor);

		txt_stationeryColor.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_stationeryColor.setMinimumSize(new java.awt.Dimension(100, 30));
		txt_stationeryColor.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container23.add(txt_stationeryColor);

		pnl_stationery.add(pnl_container23);

		pnl_container24.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container24.setMaximumSize(new java.awt.Dimension(899999, 35));
		pnl_container24.setMinimumSize(new java.awt.Dimension(100, 35));
		pnl_container24.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container24.setLayout(new javax.swing.BoxLayout(pnl_container24, javax.swing.BoxLayout.LINE_AXIS));

		lbl_stationeryType.setText("Loại VPP");
		lbl_stationeryType.setMinimumSize(new java.awt.Dimension(120, 30));
		lbl_stationeryType.setPreferredSize(new java.awt.Dimension(110, 30));
		lbl_stationeryType.setRequestFocusEnabled(false);
		pnl_container24.add(lbl_stationeryType);

		cmb_stationeryType.setMaximumSize(new java.awt.Dimension(9999, 40));
		cmb_stationeryType.setMinimumSize(new java.awt.Dimension(100, 30));
		cmb_stationeryType.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container24.add(cmb_stationeryType);

		pnl_stationery.add(pnl_container24);

		pnl_container25.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container25.setMaximumSize(new java.awt.Dimension(899999, 35));
		pnl_container25.setMinimumSize(new java.awt.Dimension(100, 35));
		pnl_container25.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container25.setLayout(new javax.swing.BoxLayout(pnl_container25, javax.swing.BoxLayout.LINE_AXIS));

		lbl_stationeryOrigin.setText("Xuất xứ");
		lbl_stationeryOrigin.setPreferredSize(new java.awt.Dimension(110, 30));
		lbl_stationeryOrigin.setRequestFocusEnabled(false);
		pnl_container25.add(lbl_stationeryOrigin);

		txt_stationeryOrigin.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_stationeryOrigin.setMinimumSize(new java.awt.Dimension(100, 30));
		txt_stationeryOrigin.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container25.add(txt_stationeryOrigin);

		pnl_stationery.add(pnl_container25);

		pnl_container26.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container26.setMaximumSize(new java.awt.Dimension(899999, 35));
		pnl_container26.setMinimumSize(new java.awt.Dimension(100, 35));
		pnl_container26.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container26.setLayout(new javax.swing.BoxLayout(pnl_container26, javax.swing.BoxLayout.LINE_AXIS));

		lbl_stationeryWeight.setText("Trọng lượng");
		lbl_stationeryWeight.setPreferredSize(new java.awt.Dimension(110, 30));
		lbl_stationeryWeight.setRequestFocusEnabled(false);
		pnl_container26.add(lbl_stationeryWeight);

		txt_stationeryWeight.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_stationeryWeight.setMinimumSize(new java.awt.Dimension(100, 30));
		txt_stationeryWeight.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container26.add(txt_stationeryWeight);

		pnl_stationery.add(pnl_container26);

		pnl_container27.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container27.setMaximumSize(new java.awt.Dimension(899999, 35));
		pnl_container27.setMinimumSize(new java.awt.Dimension(100, 35));
		pnl_container27.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container27.setLayout(new javax.swing.BoxLayout(pnl_container27, javax.swing.BoxLayout.LINE_AXIS));

		lbl_stationeryMaterial.setText("Chất liệu");
		lbl_stationeryMaterial.setPreferredSize(new java.awt.Dimension(110, 30));
		lbl_stationeryMaterial.setRequestFocusEnabled(false);
		pnl_container27.add(lbl_stationeryMaterial);

		txt_stationeryMaterial.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_stationeryMaterial.setMinimumSize(new java.awt.Dimension(100, 30));
		txt_stationeryMaterial.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container27.add(txt_stationeryMaterial);

		pnl_stationery.add(pnl_container27);

		pnl_container28.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container28.setMaximumSize(new java.awt.Dimension(899999, 35));
		pnl_container28.setMinimumSize(new java.awt.Dimension(100, 35));
		pnl_container28.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container28.setLayout(new javax.swing.BoxLayout(pnl_container28, javax.swing.BoxLayout.LINE_AXIS));

		lbl_stationeryBrand.setText("Nhãn hàng");
		lbl_stationeryBrand.setMinimumSize(new java.awt.Dimension(120, 30));
		lbl_stationeryBrand.setPreferredSize(new java.awt.Dimension(110, 30));
		lbl_stationeryBrand.setRequestFocusEnabled(false);
		pnl_container28.add(lbl_stationeryBrand);

		cmb_stationeryBrand
				.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Nhãn hàng 1", "Nhãn hàng 2", " " }));
		cmb_stationeryBrand.setMaximumSize(new java.awt.Dimension(9999, 40));
		cmb_stationeryBrand.setMinimumSize(new java.awt.Dimension(100, 30));
		cmb_stationeryBrand.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container28.add(cmb_stationeryBrand);

		pnl_stationery.add(pnl_container28);

		pnl_stationeryDetail.add(pnl_stationery);

		scr_stationeryDetail.setViewportView(pnl_stationeryDetail);

		pnl_rightCenter.add(scr_stationeryDetail);

		scr_bookDetail
				.setBorder(javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Thông tin chi tiết sách",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		scr_bookDetail.setMinimumSize(new java.awt.Dimension(300, 300));

		pnl_bookDetail.setMinimumSize(new java.awt.Dimension(300, 500));
		pnl_bookDetail.setPreferredSize(new java.awt.Dimension(400, 400));
		pnl_bookDetail.setLayout(new javax.swing.BoxLayout(pnl_bookDetail, javax.swing.BoxLayout.Y_AXIS));

		pnl_bookAuthor.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_bookAuthor.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_bookAuthor.setLayout(new javax.swing.BoxLayout(pnl_bookAuthor, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookAuthor.setText("Tác giả");
		lbl_bookAuthor.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_bookAuthor.add(lbl_bookAuthor);

		txt_bookAuthor.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_bookAuthor.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_bookAuthor.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_bookAuthor.add(txt_bookAuthor);

		pnl_bookDetail.add(pnl_bookAuthor);

		pnl_bookPublisher.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_bookPublisher.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_bookPublisher.setLayout(new javax.swing.BoxLayout(pnl_bookPublisher, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookPublisher.setText("NXB");
		lbl_bookPublisher.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_bookPublisher.add(lbl_bookPublisher);

		txt_bookPublisher.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_bookPublisher.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_bookPublisher.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_bookPublisher.add(txt_bookPublisher);

		pnl_bookDetail.add(pnl_bookPublisher);

		pnl_container15.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container15.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container15.setLayout(new javax.swing.BoxLayout(pnl_container15, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookTranslator.setText("Dịch giả");
		lbl_bookTranslator.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container15.add(lbl_bookTranslator);

		txt_bookTranslator.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_bookTranslator.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_bookTranslator.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container15.add(txt_bookTranslator);

		pnl_bookDetail.add(pnl_container15);

		pnl_container17.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container17.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container17.setLayout(new javax.swing.BoxLayout(pnl_container17, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookType.setText("Nguồn gốc");
		lbl_bookType.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container17.add(lbl_bookType);

		cmb_bookType.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Trong nước", "Ngoài nước" }));
		cmb_bookType.setMaximumSize(new java.awt.Dimension(9999, 40));
		cmb_bookType.setMinimumSize(new java.awt.Dimension(100, 35));
		cmb_bookType.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container17.add(cmb_bookType);

		pnl_bookDetail.add(pnl_container17);

		pnl_container18.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 5, 0));
		pnl_container18.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container18.setLayout(new javax.swing.BoxLayout(pnl_container18, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookCategory1.setText("Danh mục");
		lbl_bookCategory1.setMaximumSize(new java.awt.Dimension(40, 40));
		lbl_bookCategory1.setMinimumSize(new java.awt.Dimension(40, 30));
		lbl_bookCategory1.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container18.add(lbl_bookCategory1);

		cmb_bookCategory.setMaximumSize(new java.awt.Dimension(9999, 40));
		cmb_bookCategory.setMinimumSize(new java.awt.Dimension(100, 40));
		cmb_bookCategory.setPreferredSize(new java.awt.Dimension(120, 35));
		pnl_container18.add(cmb_bookCategory);

		pnl_bookDetail.add(pnl_container18);

		pnl_bookCenter.setMinimumSize(new java.awt.Dimension(300, 135));
		pnl_bookCenter.setLayout(new java.awt.GridLayout(2, 2, 5, 5));

		pnl_container11.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container11.setLayout(new javax.swing.BoxLayout(pnl_container11, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookPublishDate.setText("Năm xuất bản");
		lbl_bookPublishDate.setToolTipText("");
		lbl_bookPublishDate.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container11.add(lbl_bookPublishDate);

		txt_bookPublishDate.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_bookPublishDate.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_bookPublishDate.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container11.add(txt_bookPublishDate);

		pnl_bookCenter.add(pnl_container11);

		pnl_container12.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container12.setLayout(new javax.swing.BoxLayout(pnl_container12, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookHardCover.setText("Loại bìa");
		lbl_bookHardCover.setPreferredSize(new java.awt.Dimension(100, 40));
		pnl_container12.add(lbl_bookHardCover);

		cmb_bookHardCover.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Bìa cứng", "Bìa mềm" }));
		cmb_bookHardCover.setMaximumSize(new java.awt.Dimension(9999, 40));
		cmb_bookHardCover.setMinimumSize(new java.awt.Dimension(100, 35));
		cmb_bookHardCover.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container12.add(cmb_bookHardCover);

		pnl_bookCenter.add(pnl_container12);

		pnl_container13.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container13.setLayout(new javax.swing.BoxLayout(pnl_container13, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookQuantityPage.setText("Số trang");
		lbl_bookQuantityPage.setPreferredSize(new java.awt.Dimension(110, 40));
		pnl_container13.add(lbl_bookQuantityPage);

		txt_bookQuantityPage.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_bookQuantityPage.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_bookQuantityPage.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container13.add(txt_bookQuantityPage);

		pnl_bookCenter.add(pnl_container13);

		pnl_container14.setPreferredSize(new java.awt.Dimension(100, 35));
		pnl_container14.setLayout(new javax.swing.BoxLayout(pnl_container14, javax.swing.BoxLayout.LINE_AXIS));

		lbl_bookLanguage.setText("Ngôn ngữ");
		lbl_bookLanguage.setPreferredSize(new java.awt.Dimension(100, 40));
		pnl_container14.add(lbl_bookLanguage);

		txt_bookLanguage.setMaximumSize(new java.awt.Dimension(9999, 40));
		txt_bookLanguage.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_bookLanguage.setPreferredSize(new java.awt.Dimension(100, 30));
		pnl_container14.add(txt_bookLanguage);

		pnl_bookCenter.add(pnl_container14);

		pnl_bookDetail.add(pnl_bookCenter);

		pnl_container7.setMinimumSize(new java.awt.Dimension(200, 70));
		pnl_container7.setPreferredSize(new java.awt.Dimension(279, 120));
		pnl_container7.setLayout(new java.awt.BorderLayout());

		pnl_container16.setLayout(new java.awt.GridLayout(1, 0));

		lbl_bookDescription.setText("Mô tả");
		lbl_bookDescription.setPreferredSize(new java.awt.Dimension(100, 20));
		pnl_container16.add(lbl_bookDescription);

		pnl_container7.add(pnl_container16, java.awt.BorderLayout.NORTH);

		scr_productDescription.setMinimumSize(new java.awt.Dimension(100, 100));

		txa_bookDescription.setColumns(15);
		txa_bookDescription.setLineWrap(true);
		txa_bookDescription.setRows(3);
		txa_bookDescription.setTabSize(4);
		txa_bookDescription.setBorder(null);
		scr_productDescription.setViewportView(txa_bookDescription);

		pnl_container7.add(scr_productDescription, java.awt.BorderLayout.CENTER);

		pnl_bookDetail.add(pnl_container7);

		scr_bookDetail.setViewportView(pnl_bookDetail);

		pnl_rightCenter.add(scr_bookDetail);

		pnl_right.add(pnl_rightCenter, java.awt.BorderLayout.CENTER);

		splitPane_main.setRightComponent(pnl_right);

		add(splitPane_main, java.awt.BorderLayout.CENTER);
	}// </editor-fold>//GEN-END:initComponents

	private void cmb_typeActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_cmb_typeActionPerformed
		renderComboboxType();
	}// GEN-LAST:event_cmb_typeActionPerformed

	private void btn_nextActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_nextActionPerformed
		loadPage(query, page + 1, null);
	}// GEN-LAST:event_btn_nextActionPerformed

	private void btn_previousActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_previousActionPerformed
		loadPage(query, Math.max(0, page - 1), null);
	}// GEN-LAST:event_btn_previousActionPerformed

	/** Tìm theo mã (mã bắt đầu bằng chuỗi đã nhập), bỏ qua bộ lọc bên dưới. */
	private void btn_searchActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_searchActionPerformed
		String id = txt_search.getText().trim();
		if (id.isEmpty()) {
			Toasts.info("Vui lòng điền mã sản phẩm");
			txt_search.requestFocusInWindow();
			return;
		}
		resetFilters();
		loadPage(new ProductQuery(id, null, null, null, null, null), 0, null);
	}// GEN-LAST:event_btn_searchActionPerformed

	private void btn_resetActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_resetActionPerformed
		txt_search.setText("");
		resetFilters();
		loadPage(ProductQuery.ALL, 0, currentProduct == null ? null : currentProduct.productId());
	}// GEN-LAST:event_btn_resetActionPerformed

	private void btn_filterActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_filterActionPerformed
		txt_search.setText("");
		loadPage(queryOf(txt_name.getText().trim(), cmb_type.getSelectedIndex(), cmb_typeDetail.getSelectedIndex(),
				chk_empty.isSelected()), 0, null);
	}// GEN-LAST:event_btn_filterActionPerformed

	private void btn_clearActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_clearActionPerformed
		clearAllValue();
	}// GEN-LAST:event_btn_clearActionPerformed

	private void btn_updateActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_updateActionPerformed
		ProductDto current = currentProduct;
		if (current == null) {
			Toasts.warning("Hãy chọn sản phẩm cần cập nhật trong danh sách");
			return;
		}
		ProductRequest request = formRequest();
		if (request == null) {
			return;
		}
		byte[] image = pendingImage;
		ProductQuery shownQuery = query;
		int shownPage = page;
		guard.run(() -> save(current.productId(), request, image), result -> {
			afterSave(result, "cập nhật");
			loadPage(shownQuery, shownPage, result.product().productId());
		}, "Cập nhật sản phẩm thất bại: ");
	}// GEN-LAST:event_btn_updateActionPerformed

	/** Tồn bán được, hàng lỗi và tồn tối thiểu của sản phẩm đang chọn ở từng cửa hàng. */
	private void showStockByStore() {
		ProductDto current = currentProduct;
		if (current == null) {
			Toasts.warning("Hãy chọn sản phẩm trong danh sách");
			return;
		}
		guard.run(() -> api.productStock(current.productId()), stock -> {
			DefaultTableModel model = Ui.readOnlyModel("Cửa hàng", "Bán được", "Hàng lỗi", "Tồn tối thiểu");
			stock.forEach(level -> model.addRow(new Object[] { level.storeName(), level.onHand(), level.damaged(),
					level.minQuantity() }));
			JTable table = Ui.table(model);
			JScrollPane scroll = new JScrollPane(table);
			scroll.setPreferredSize(new java.awt.Dimension(460, 140));
			JOptionPane.showMessageDialog(this, scroll, "Tồn kho " + current.productId() + " - " + current.name(),
					JOptionPane.PLAIN_MESSAGE);
		}, "Không thể tải tồn kho theo cửa hàng: ");
	}

	private void btn_addActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_addActionPerformed
		ProductRequest request = formRequest();
		if (request == null) {
			return;
		}
		// Chỉ gửi ảnh vừa chọn (bản cũ chép nhầm ảnh của sản phẩm đang chọn, hoặc lỗi khi chưa chọn dòng nào)
		byte[] image = pendingImage;
		guard.run(() -> save(null, request, image), result -> {
			afterSave(result, "thêm");
			String id = result.product().productId();
			txt_search.setText(id);
			resetFilters();
			loadPage(new ProductQuery(id, null, null, null, null, null), 0, id);
		}, "Thêm sản phẩm thất bại: ");
	}// GEN-LAST:event_btn_addActionPerformed

	private void btn_exportExcelActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_exportExcelActionPerformed
		pnl_exportOption.setLocationRelativeTo(this);
		pnl_exportOption.setVisible(true);
	}// GEN-LAST:event_btn_exportExcelActionPerformed

	private void cbo_typeExActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_cbo_typeExActionPerformed
		renderComboboxTypeEx();
	}// GEN-LAST:event_cbo_typeExActionPerformed

	private void bnt_cancelActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_bnt_cancelActionPerformed
		int choice = JOptionPane.showConfirmDialog(pnl_exportOption, "Bạn không muốn tiếp tục xuất file?",
				"Xác nhận đóng", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (choice == JOptionPane.YES_OPTION) {
			pnl_exportOption.setVisible(false);
		}
	}// GEN-LAST:event_bnt_cancelActionPerformed

	private void btn_exportAncestorAdded(javax.swing.event.AncestorEvent evt) {// GEN-FIRST:event_btn_exportAncestorAdded
	}// GEN-LAST:event_btn_exportAncestorAdded

	private void btn_selectImgActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_selectImgActionPerformed
		if (fileChooser_productImg.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File file = fileChooser_productImg.getSelectedFile();
		if (file == null || !file.isFile()) {
			Toasts.warning("Hãy chọn một file hình ảnh");
			return;
		}
		if (file.length() > ImageFiles.MAX_BYTES) {
			Toasts.warning("Hình ảnh không được lớn hơn 2 MB");
			return;
		}
		byte[] image;
		try {
			image = Files.readAllBytes(file.toPath());
		} catch (IOException e) {
			Toasts.error("Không đọc được file " + file.getName() + ": ", e);
			return;
		}
		if (!ImageFiles.isSupported(image)) {
			Toasts.warning("Chỉ hỗ trợ hình ảnh JPEG, PNG hoặc GIF");
			return;
		}
		pendingImage = image;
		imageRequest++;
		renderImage(image);
		Toasts.info("Hình ảnh sẽ được lưu khi bấm \"" + (currentProduct == null ? "Thêm" : "Cập nhật") + "\"");
	}// GEN-LAST:event_btn_selectImgActionPerformed

	/** Xuất theo loại/danh mục đã chọn trong hộp thoại (bản cũ: chọn "Tất cả" danh mục thì file rỗng). */
	private void btn_exportActionPerformed(java.awt.event.ActionEvent evt) {
		ProductQuery exportQuery = queryOf(null, cbo_typeEx.getSelectedIndex(), cbo_categoryEx.getSelectedIndex(),
				false);
		Path file = ExcelFiles.chooseSaveFile(pnl_exportOption, switch (cbo_typeEx.getSelectedIndex()) {
		case 1 -> "DanhSachSach.xlsx";
		case 2 -> "DanhSachVanPhongPham.xlsx";
		default -> "DanhSachSanPham.xlsx";
		});
		if (file == null) {
			return;
		}
		String printedBy = printedBy();
		guard.run(() -> {
			List<ProductDto> list = api.allProducts(exportQuery);
			if (list.isEmpty()) {
				return 0;
			}
			ExcelTable table = exportQuery.kind() == null ? ProductExcel.all(list)
					: exportQuery.kind() == ProductKind.BOOK ? ProductExcel.books(list, exportQuery.bookCategory())
							: ProductExcel.stationery(list, exportQuery.stationeryType());
			table.writeTo(file, LocalDateTime.now(), printedBy);
			return list.size();
		}, count -> {
			if (count == 0) {
				JOptionPane.showMessageDialog(pnl_exportOption, "Không có sản phẩm nào thuộc loại đã chọn",
						"Xuất file", JOptionPane.INFORMATION_MESSAGE);
				return;
			}
			pnl_exportOption.setVisible(false);
			Toasts.success("Đã xuất " + count + " sản phẩm ra " + file.getFileName());
		}, error -> JOptionPane.showMessageDialog(pnl_exportOption, Toasts.message(error), "Xuất file thất bại",
				JOptionPane.ERROR_MESSAGE));
	}

	private void btn_generateBarcodeActionPerformed(java.awt.event.ActionEvent evt) {
		ProductDto product = currentProduct;
		if (product == null) {
			Toasts.info("Vui lòng chọn sản phẩm muốn tạo mã");
			return;
		}
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Chọn nơi lưu file mã vạch");
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		chooser.setFileFilter(new FileNameExtensionFilter("PDF (*.pdf)", "pdf"));
		chooser.setSelectedFile(new File("MaVach_" + product.productId() + ".pdf"));
		if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path file = BarcodeSheetWriter.withExtension(chooser.getSelectedFile().toPath());
		if (Files.exists(file) && JOptionPane.showConfirmDialog(this, "File " + file.getFileName()
				+ " đã tồn tại. Ghi đè?", "Xác nhận", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		guard.run(() -> {
			BarcodeSheetWriter.write(file, product.productId(), product.name());
			return BillPdfWriter.open(file);
		}, opened -> Toasts.success("Đã tạo file mã vạch " + file.getFileName()
				+ (opened ? "" : " (máy không tự mở được, hãy mở file bằng trình xem PDF)")),
				"Không thể tạo file mã vạch: ");
	}
	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JButton bnt_cancel;
	private javax.swing.JButton btn_add;
	private javax.swing.JButton btn_clear;
	private javax.swing.JButton btn_export;
	private javax.swing.JButton btn_exportExcel;
	private javax.swing.JButton btn_filter;
	private javax.swing.JButton btn_generateBarcode;
	private final javax.swing.JButton btn_stockByStore = new javax.swing.JButton("Theo cửa hàng");
	private javax.swing.JButton btn_next;
	private javax.swing.JButton btn_previous;
	private javax.swing.JButton btn_reset;
	private javax.swing.JButton btn_search;
	private javax.swing.JButton btn_selectImg;
	private javax.swing.JButton btn_update;
	private javax.swing.JComboBox<String> cbo_categoryEx;
	private javax.swing.JComboBox<String> cbo_typeEx;
	private javax.swing.JCheckBox chk_empty;
	private javax.swing.JComboBox<String> cmb_bookCategory;
	private javax.swing.JComboBox<String> cmb_bookHardCover;
	private javax.swing.JComboBox<String> cmb_bookType;
	private javax.swing.JComboBox<String> cmb_productType;
	private javax.swing.JComboBox<String> cmb_stationeryBrand;
	private javax.swing.JComboBox<String> cmb_stationeryType;
	private javax.swing.JComboBox<String> cmb_type;
	private javax.swing.JComboBox<String> cmb_typeDetail;
	private javax.swing.Box.Filler filler1;
	private javax.swing.JLabel lbl_bookAuthor;
	private javax.swing.JLabel lbl_bookCategory1;
	private javax.swing.JLabel lbl_bookDescription;
	private javax.swing.JLabel lbl_bookHardCover;
	private javax.swing.JLabel lbl_bookLanguage;
	private javax.swing.JLabel lbl_bookPublishDate;
	private javax.swing.JLabel lbl_bookPublisher;
	private javax.swing.JLabel lbl_bookQuantityPage;
	private javax.swing.JLabel lbl_bookTranslator;
	private javax.swing.JLabel lbl_bookType;
	private javax.swing.JLabel lbl_category;
	private javax.swing.JLabel lbl_name;
	private javax.swing.JLabel lbl_pageNumber;
	private javax.swing.JLabel lbl_productCostPrice;
	private javax.swing.JLabel lbl_productId;
	private javax.swing.JLabel lbl_productImg;
	private javax.swing.JLabel lbl_productInventory;
	private javax.swing.JLabel lbl_productName;
	private javax.swing.JLabel lbl_productPrice;
	private javax.swing.JLabel lbl_productType;
	private javax.swing.JLabel lbl_productVAT;
	private javax.swing.JLabel lbl_stationeryBrand;
	private javax.swing.JLabel lbl_stationeryColor;
	private javax.swing.JLabel lbl_stationeryMaterial;
	private javax.swing.JLabel lbl_stationeryOrigin;
	private javax.swing.JLabel lbl_stationeryType;
	private javax.swing.JLabel lbl_stationeryWeight;
	private javax.swing.JLabel lbl_title;
	private javax.swing.JLabel lbl_type;
	private javax.swing.JLabel lbl_type1;
	private javax.swing.JLabel lbl_typeDetail;
	private javax.swing.JPanel pnl_body;
	private javax.swing.JPanel pnl_bookAuthor;
	private javax.swing.JPanel pnl_bookCenter;
	private javax.swing.JPanel pnl_bookDetail;
	private javax.swing.JPanel pnl_bookPublisher;
	private javax.swing.JPanel pnl_cart;
	private javax.swing.JPanel pnl_cartFooter;
	private javax.swing.JPanel pnl_category;
	private javax.swing.JPanel pnl_container;
	private javax.swing.JPanel pnl_container1;
	private javax.swing.JPanel pnl_container11;
	private javax.swing.JPanel pnl_container12;
	private javax.swing.JPanel pnl_container13;
	private javax.swing.JPanel pnl_container14;
	private javax.swing.JPanel pnl_container15;
	private javax.swing.JPanel pnl_container16;
	private javax.swing.JPanel pnl_container17;
	private javax.swing.JPanel pnl_container18;
	private javax.swing.JPanel pnl_container2;
	private javax.swing.JPanel pnl_container20;
	private javax.swing.JPanel pnl_container21;
	private javax.swing.JPanel pnl_container23;
	private javax.swing.JPanel pnl_container24;
	private javax.swing.JPanel pnl_container25;
	private javax.swing.JPanel pnl_container26;
	private javax.swing.JPanel pnl_container27;
	private javax.swing.JPanel pnl_container28;
	private javax.swing.JPanel pnl_container3;
	private javax.swing.JPanel pnl_container4;
	private javax.swing.JPanel pnl_container5;
	private javax.swing.JPanel pnl_container6;
	private javax.swing.JPanel pnl_container7;
	private javax.swing.JPanel pnl_containerName;
	private javax.swing.JPanel pnl_control;
	private javax.swing.JPanel pnl_empty;
	private javax.swing.JFrame pnl_exportOption;
	private javax.swing.JPanel pnl_filter;
	private javax.swing.JPanel pnl_footer;
	private javax.swing.JPanel pnl_header;
	private javax.swing.JPanel pnl_header1;
	private javax.swing.JPanel pnl_left;
	private javax.swing.JPanel pnl_name;
	private javax.swing.JPanel pnl_orderId;
	private javax.swing.JPanel pnl_productCenter;
	private javax.swing.JPanel pnl_productInfo;
	private javax.swing.JPanel pnl_productTop;
	private javax.swing.JPanel pnl_productTopLeft;
	private javax.swing.JPanel pnl_productTopRight;
	private javax.swing.JPanel pnl_right;
	private javax.swing.JPanel pnl_rightCenter;
	private javax.swing.JPanel pnl_search;
	private javax.swing.JPanel pnl_stationery;
	private javax.swing.JPanel pnl_stationeryDetail;
	private javax.swing.JPanel pnl_type;
	private javax.swing.JPanel pnl_type1;
	private javax.swing.JPanel pnl_typeDetail;
	private javax.swing.JScrollPane scr_bookDetail;
	private javax.swing.JScrollPane scr_cart;
	private javax.swing.JScrollPane scr_productDescription;
	private javax.swing.JScrollPane scr_productInfo;
	private javax.swing.JScrollPane scr_productName;
	private javax.swing.JScrollPane scr_stationeryDetail;
	private javax.swing.JSplitPane splitPane_main;
	private javax.swing.JTable tbl_products;
	private javax.swing.JTextArea txa_bookDescription;
	private javax.swing.JTextArea txa_productName;
	private javax.swing.JTextField txt_bookAuthor;
	private javax.swing.JTextField txt_bookLanguage;
	private javax.swing.JTextField txt_bookPublishDate;
	private javax.swing.JTextField txt_bookPublisher;
	private javax.swing.JTextField txt_bookQuantityPage;
	private javax.swing.JTextField txt_bookTranslator;
	private javax.swing.JTextField txt_name;
	private javax.swing.JTextField txt_productCostPrice;
	private javax.swing.JTextField txt_productId;
	private javax.swing.JTextField txt_productInventory;
	private javax.swing.JTextField txt_productPrice;
	private javax.swing.JTextField txt_productVAT;
	private javax.swing.JTextField txt_search;
	private javax.swing.JTextField txt_stationeryColor;
	private javax.swing.JTextField txt_stationeryMaterial;
	private javax.swing.JTextField txt_stationeryOrigin;
	private javax.swing.JTextField txt_stationeryWeight;
	// End of variables declaration//GEN-END:variables
}
