package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumnModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.ApiException;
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
import com.omegabook.common.error.ApiErrorCode;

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
	/** Khung lớn nhất của ảnh xem lớn (ảnh giữ trong bộ nhớ đã thu nhỏ về cỡ này) và của ảnh thu nhỏ. */
	private static final int PREVIEW_SIZE = 480;
	private static final int THUMBNAIL_SIZE = 52;
	/** Chiều cao thêm cho hàng ảnh thu nhỏ và các nút ảnh so với bố cục cũ (chỉ có một nút chọn ảnh). */
	private static final int GALLERY_EXTRA_HEIGHT = 140;

	/** Dữ liệu tải lúc mở màn hình. */
	private record InitialData(List<BrandDto> brands, PageResponse<ProductDto> page) {
	}

	/**
	 * Một ảnh trên form: ảnh đã lưu trên server (có mã ảnh) hoặc ảnh mới chọn, chỉ gửi lên server khi bấm "Thêm"
	 * hoặc "Cập nhật". Chỉ dùng trên EDT.
	 */
	private static final class GalleryImage {
		/** Mã ảnh trên server, {@code null} khi là ảnh mới chưa lưu. */
		private String imageId;
		/** Tên file của ảnh mới, để báo lỗi. */
		private final String fileName;
		/** Nội dung ảnh mới; ảnh đã lưu chỉ giữ bản thu nhỏ, không giữ nội dung. */
		private byte[] data;
		/** Ảnh đã thu nhỏ để xem lớn và ảnh thu nhỏ, {@code null} khi chưa tải xong. */
		private BufferedImage preview;
		private ImageIcon thumbnail;
		/** Lý do không hiện được ảnh, {@code null} nếu chưa có lỗi. */
		private String problem;

		private GalleryImage(String imageId, String fileName, byte[] data) {
			this.imageId = imageId;
			this.fileName = fileName;
			this.data = data;
		}

		private boolean isNew() {
			return imageId == null;
		}
	}

	/** Ảnh đã giải mã ở luồng nền. */
	private record LoadedImage(BufferedImage preview, ImageIcon thumbnail) {
	}

	/** Một ảnh theo thứ tự cần lưu, chụp lại trên EDT: ảnh đã lưu có mã ảnh, ảnh mới có nội dung. */
	private record ImageSlot(String imageId, String fileName, byte[] data) {
	}

	/**
	 * Kết quả thêm/sửa: sản phẩm đọc lại từ server, mã ảnh của từng ảnh theo thứ tự đã gửi ({@code null} nếu ảnh mới
	 * chưa tải lên được) và bước lưu ảnh bị lỗi (nếu có).
	 */
	private record SaveResult(ProductDto product, String[] imageIds, String failedStep, Throwable error) {
	}

	private final transient OmegaBookApi api = ClientContext.api();
	private final transient BusyGuard guard;
	private final JFileChooser fileChooser_productImg = new JFileChooser();
	private final boolean canEditImages = ClientContext.can(Permission.PRODUCT_EDIT);
	private final JButton btn_deleteImg = Ui.button("Xoá ảnh", "close.svg");
	private final JButton btn_moveImgLeft = iconButton("prev.svg", "Chuyển ảnh đang chọn sang trái");
	private final JButton btn_moveImgRight = iconButton("next.svg", "Chuyển ảnh đang chọn sang phải");
	private final JButton btn_mainImg = Ui.button("Đặt làm ảnh chính", "check.svg");
	private final JPanel pnl_thumbnails = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
	private final JLabel lbl_imageCaption = new JLabel(" ", SwingConstants.CENTER);
	/** ISBN, mã vạch (giai đoạn 9): không bắt buộc ở form, server kiểm tra định dạng, số kiểm tra và trùng. */
	private final JTextField txt_isbn = new JTextField();
	private final JTextField txt_barcode = new JTextField();
	private final JButton btn_import = Ui.button("Nhập từ Excel", "excel.svg");
	private DefaultTableModel tblModel_products;

	private transient List<BrandDto> brands = List.of();
	/** Bộ lọc và trang (đánh số từ 0) đang hiển thị. */
	private transient ProductQuery query = ProductQuery.ALL;
	private int page;
	/** Sản phẩm của trang đang hiển thị, cùng thứ tự với các dòng của {@link #tblModel_products}. */
	private transient List<ProductDto> products = List.of();
	/** Sản phẩm đang mở trên form, {@code null} khi đang nhập sản phẩm mới. */
	private transient ProductDto currentProduct;
	/** Ảnh trên form theo thứ tự hiển thị (ảnh đầu là ảnh chính), gồm cả thay đổi chưa lưu. */
	private final transient List<GalleryImage> gallery = new ArrayList<>();
	/** Sản phẩm của các ảnh đã lưu trên form ({@code null} khi nhập sản phẩm mới) và mã ảnh của nó trên server. */
	private String galleryProductId;
	private transient List<String> savedImageIds = List.of();
	private int selectedImage = -1;
	/** Tăng mỗi lần hiện lại bộ ảnh, để bỏ qua ảnh của lần trước tải về muộn. */
	private int imageRequest;
	/** Đang có một chuỗi tải ảnh ở nền (tải lần lượt từng ảnh, ảnh chính trước). */
	private boolean loadingImages;

	public ProductManagement_GUI() {
		initComponents();
		guard = new BusyGuard(this, btn_search, btn_filter, btn_reset, btn_previous, btn_next, btn_add, btn_update,
				btn_clear, btn_selectImg, btn_deleteImg, btn_moveImgLeft, btn_moveImgRight, btn_mainImg,
				btn_exportExcel, btn_export, btn_generateBarcode, btn_import);
		Ui.lockWithout(Permission.PRODUCT_EDIT, btn_add, btn_update, btn_selectImg, btn_deleteImg, btn_moveImgLeft,
				btn_moveImgRight, btn_mainImg);
		Ui.lockWithout(Permission.PRODUCT_IMPORT, btn_import);
		init();
		guard.run(() -> new InitialData(api.brands(null), api.searchProducts(ProductQuery.ALL, 0, PAGE_SIZE)),
				data -> {
					renderBrands(data.brands());
					showPage(ProductQuery.ALL, data.page(), null);
				}, "Không thể tải danh sách sản phẩm: ");
	}

	private void init() {
		fileChooser_productImg.setCurrentDirectory(new File(System.getProperty("user.home")));
		fileChooser_productImg.setMultiSelectionEnabled(true);
		fileChooser_productImg.setFileFilter(new FileNameExtensionFilter(
				"Hình ảnh JPEG, PNG, GIF (tối đa " + ImageFiles.MAX_BYTES / (1024 * 1024) + " MB mỗi ảnh)", "jpg",
				"jpeg", "png", "gif"));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm (VD: SP1102), ISBN, mã vạch");
		txt_search.setToolTipText("Mã sản phẩm bắt đầu bằng chuỗi đã nhập, hoặc đúng ISBN, mã vạch");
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
		pnl_productCenter.add(codeRow("ISBN", txt_isbn, "ISBN-10 hoặc ISBN-13, có thể có gạch (VD: 978-604-1-23456-7)",
				"Không bắt buộc. ISBN-10 được đổi sang ISBN-13 khi lưu"));
		pnl_productCenter.add(codeRow("Mã vạch", txt_barcode, "EAN/GTIN 8, 12, 13 hoặc 14 số",
				"Mã vạch in trên hàng nếu khác ISBN. Không bắt buộc"));
		// Hai dòng mới: form cao thêm để không bị cắt (khung có thanh cuộn)
		pnl_productInfo.setMinimumSize(new Dimension(400, 590));
		pnl_productInfo.setPreferredSize(new Dimension(400, 590));
		btn_import.setToolTipText(ClientContext.can(Permission.PRODUCT_IMPORT)
				? "Thêm hàng loạt sách, văn phòng phẩm từ file Excel theo mẫu (kèm ảnh)"
				: btn_import.getToolTipText());
		btn_import.setMinimumSize(new Dimension(100, 50));
		btn_import.addActionListener(event -> openImport());
		pnl_cartFooter.add(btn_import);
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
		initGallery();
		resetGallery(null, List.of());
	}

	/** Một dòng nhãn + ô như các dòng có sẵn của form. */
	private static JPanel codeRow(String label, JTextField field, String placeholder, String toolTip) {
		JPanel row = new JPanel();
		row.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
		row.setPreferredSize(new Dimension(561, 40));
		row.setLayout(new javax.swing.BoxLayout(row, javax.swing.BoxLayout.LINE_AXIS));
		JLabel text = new JLabel(label);
		text.setMinimumSize(new Dimension(110, 30));
		text.setPreferredSize(new Dimension(110, 40));
		row.add(text);
		field.setMaximumSize(new Dimension(9999, 40));
		field.setMinimumSize(new Dimension(100, 35));
		field.setPreferredSize(new Dimension(100, 30));
		field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
		field.setToolTipText(toolTip);
		row.add(field);
		return row;
	}

	/** Mở hộp thoại nhập từ Excel; có sản phẩm mới thì tải lại danh sách (về trang đầu, bỏ bộ lọc). */
	private void openImport() {
		if (guard.isBusy()) {
			return;
		}
		boolean created = ProductImportDialog.show(this);
		if (created) {
			txt_search.setText("");
			resetFilters();
			loadPage(ProductQuery.ALL, 0, currentProduct == null ? null : currentProduct.productId());
		}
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
		// Thay đổi ảnh chưa lưu chỉ được giữ khi vẫn là sản phẩm đó và ảnh trên server không đổi
		showProduct(product, !sameProduct || !product.imageIds().equals(savedImageIds));
	}

	/**
	 * Hiện sản phẩm lên form.
	 *
	 * @param reloadImages bỏ các thay đổi ảnh chưa lưu, hiện ảnh đúng như trên server
	 */
	private void showProduct(ProductDto product, boolean reloadImages) {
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
		txt_isbn.setText(product.isbn() == null ? "" : product.isbn());
		txt_barcode.setText(product.barcode() == null ? "" : product.barcode());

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

		if (reloadImages) {
			resetGallery(product.productId(), product.imageIds());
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
		for (JTextField field : new JTextField[] { txt_productId, txt_productCostPrice, txt_productPrice,
				txt_productInventory, txt_productVAT, txt_isbn, txt_barcode }) {
			field.setText("");
		}
		txa_productName.setText("");
		clearDetailFields();
		cmb_productType.setEnabled(true);
		cmb_productType.setToolTipText(null);
		cmb_productType.setSelectedIndex(0);
		toggleProductDetail();
		fileChooser_productImg.setSelectedFile(null);
		resetGallery(null, List.of());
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

	/**
	 * Đọc và kiểm tra form. Trả về {@code null} (đã báo lỗi và đặt con trỏ vào ô sai) nếu dữ liệu không hợp lệ.
	 *
	 * ISBN, mã vạch chỉ được bỏ khoảng trắng: server kiểm tra định dạng, số kiểm tra, trùng với sản phẩm khác và báo lỗi
	 * theo ô ({@link #focusFieldError}). Để trống thì xoá mã khi sửa.
	 */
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

		String isbn = textOrNull(txt_isbn.getText());
		String barcode = textOrNull(txt_barcode.getText());
		if (cmb_productType.getSelectedIndex() == 0) {
			BookDetails book = bookFromForm();
			return book == null ? null
					: new ProductRequest(name, ProductKind.BOOK, price, vat, book, null, isbn, barcode);
		}
		StationeryDetails stationery = stationeryFromForm();
		return stationery == null ? null
				: new ProductRequest(name, ProductKind.STATIONERY, price, vat, null, stationery, isbn, barcode);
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

	// ------------------------------------------------------------------------------- Ảnh sản phẩm

	private static JButton iconButton(String icon, String toolTip) {
		JButton button = Ui.button(null, icon);
		button.setToolTipText(toolTip);
		return button;
	}

	/** Thay nút "Chọn hình ảnh" cũ bằng hàng ảnh thu nhỏ và các nút thêm, xoá, sắp xếp ảnh. */
	private void initGallery() {
		btn_selectImg.setText("Thêm ảnh");
		btn_selectImg.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/add.svg"));
		btn_deleteImg.addActionListener(event -> deleteSelectedImage());
		btn_moveImgLeft.addActionListener(event -> moveSelectedImage(selectedImage - 1));
		btn_moveImgRight.addActionListener(event -> moveSelectedImage(selectedImage + 1));
		btn_mainImg.addActionListener(event -> moveSelectedImage(0));

		lbl_imageCaption.setToolTipText("Thay đổi về ảnh chỉ được lưu khi bấm \"Thêm\" hoặc \"Cập nhật\"");
		lbl_imageCaption.putClientProperty(FlatClientProperties.STYLE, "font: -1");
		JScrollPane scr_thumbnails = new JScrollPane(pnl_thumbnails, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
				JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		scr_thumbnails.setBorder(BorderFactory.createEmptyBorder());
		scr_thumbnails.setPreferredSize(new Dimension(100, THUMBNAIL_SIZE + 26));
		scr_thumbnails.getHorizontalScrollBar().setUnitIncrement(THUMBNAIL_SIZE / 2);

		JPanel pnl_imageButtons = new JPanel(new GridLayout(1, 0, 4, 0));
		pnl_imageButtons.add(btn_selectImg);
		pnl_imageButtons.add(btn_deleteImg);
		JPanel pnl_imageOrder = new JPanel(new BorderLayout(4, 0));
		pnl_imageOrder.add(btn_moveImgLeft, BorderLayout.WEST);
		pnl_imageOrder.add(btn_mainImg, BorderLayout.CENTER);
		pnl_imageOrder.add(btn_moveImgRight, BorderLayout.EAST);
		JPanel pnl_imageControls = new JPanel(new GridLayout(0, 1, 0, 4));
		pnl_imageControls.add(pnl_imageButtons);
		pnl_imageControls.add(pnl_imageOrder);

		JPanel pnl_gallery = new JPanel(new BorderLayout(0, 2));
		pnl_gallery.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
		pnl_gallery.add(lbl_imageCaption, BorderLayout.NORTH);
		pnl_gallery.add(scr_thumbnails, BorderLayout.CENTER);
		pnl_gallery.add(pnl_imageControls, BorderLayout.SOUTH);
		pnl_productTopLeft.remove(btn_selectImg);
		pnl_productTopLeft.add(pnl_gallery, BorderLayout.SOUTH);
		for (JComponent panel : new JComponent[] { pnl_productTop, pnl_productInfo }) {
			Dimension size = panel.getPreferredSize();
			Dimension taller = new Dimension(size.width, size.height + GALLERY_EXTRA_HEIGHT);
			panel.setPreferredSize(taller);
			panel.setMinimumSize(new Dimension(panel.getMinimumSize().width, taller.height));
		}
		lbl_productImg.addComponentListener(new ComponentAdapter() {
			@Override
			public void componentResized(ComponentEvent event) {
				renderPreview();
			}
		});
	}

	/**
	 * Hiện bộ ảnh theo server, bỏ các thay đổi chưa lưu. Ảnh đã tải trước đó (cùng mã ảnh: nội dung một mã ảnh không
	 * bao giờ đổi) được dùng lại, ảnh còn lại tải ở nền.
	 */
	private void resetGallery(String productId, List<String> imageIds) {
		Map<String, GalleryImage> loaded = new HashMap<>();
		for (GalleryImage image : gallery) {
			if (image.imageId != null && image.preview != null) {
				loaded.put(image.imageId, image);
			}
		}
		gallery.clear();
		for (String imageId : imageIds) {
			GalleryImage image = loaded.get(imageId);
			gallery.add(image != null ? image : new GalleryImage(imageId, null, null));
		}
		galleryProductId = productId;
		savedImageIds = List.copyOf(imageIds);
		selectedImage = gallery.isEmpty() ? -1 : 0;
		imageRequest++;
		loadingImages = false; // chuỗi tải của lần trước tự dừng vì khác imageRequest
		renderGallery();
		loadNextImage();
	}

	/** Tải và giải mã lần lượt từng ảnh chưa có ở nền, không khóa màn hình. */
	private void loadNextImage() {
		if (loadingImages) {
			return;
		}
		GalleryImage next = gallery.stream().filter(image -> image.preview == null && image.problem == null)
				.findFirst().orElse(null);
		if (next == null) {
			return;
		}
		loadingImages = true;
		int request = imageRequest;
		String productId = galleryProductId;
		String imageId = next.imageId;
		byte[] data = next.data;
		Background.run(() -> {
			byte[] content = data != null ? data : api.productImage(productId, imageId);
			BufferedImage preview = ImageFiles.decode(content, PREVIEW_SIZE, PREVIEW_SIZE);
			return preview == null ? null
					: new LoadedImage(preview,
							new ImageIcon(ImageFiles.scaleToFit(preview, THUMBNAIL_SIZE, THUMBNAIL_SIZE)));
		}, loaded -> {
			if (request != imageRequest) {
				return; // Đã đổi sản phẩm: bỏ kết quả tải muộn
			}
			if (loaded == null) {
				next.problem = "Không đọc được hình ảnh";
			} else {
				next.preview = loaded.preview();
				next.thumbnail = loaded.thumbnail();
			}
			loadingImages = false;
			renderGallery();
			loadNextImage();
		}, error -> {
			if (request != imageRequest) {
				return;
			}
			next.problem = "Không tải được hình ảnh";
			loadingImages = false;
			renderGallery();
			loadNextImage();
		});
	}

	private GalleryImage selectedGalleryImage() {
		return selectedImage >= 0 && selectedImage < gallery.size() ? gallery.get(selectedImage) : null;
	}

	/** Bộ ảnh trên form khác với ảnh đã lưu trên server (thêm, xoá hoặc đổi thứ tự). */
	private boolean hasImageChanges() {
		if (gallery.size() != savedImageIds.size()) {
			return true;
		}
		for (int i = 0; i < gallery.size(); i++) {
			if (!Objects.equals(gallery.get(i).imageId, savedImageIds.get(i))) {
				return true;
			}
		}
		return false;
	}

	private void renderGallery() {
		pnl_thumbnails.removeAll();
		for (int i = 0; i < gallery.size(); i++) {
			GalleryImage image = gallery.get(i);
			JToggleButton thumbnail = new JToggleButton();
			thumbnail.putClientProperty(FlatClientProperties.BUTTON_TYPE,
					FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
			thumbnail.setMargin(new Insets(2, 2, 2, 2));
			thumbnail.setPreferredSize(new Dimension(THUMBNAIL_SIZE + 8, THUMBNAIL_SIZE + 8));
			if (image.thumbnail != null) {
				thumbnail.setIcon(image.thumbnail);
			} else {
				thumbnail.setText(image.problem == null ? "..." : "!");
			}
			thumbnail.setToolTipText("Ảnh " + (i + 1) + (i == 0 ? " (ảnh chính)" : "")
					+ (image.isNew() ? " - ảnh mới chưa lưu: " + image.fileName : "")
					+ (image.problem == null ? "" : " - " + image.problem));
			thumbnail.setSelected(i == selectedImage);
			int index = i;
			thumbnail.addActionListener(event -> selectImage(index));
			pnl_thumbnails.add(thumbnail);
		}
		pnl_thumbnails.revalidate();
		pnl_thumbnails.repaint();

		GalleryImage selected = selectedGalleryImage();
		String caption = selected == null ? "Chưa có ảnh"
				: "Ảnh " + (selectedImage + 1) + "/" + gallery.size() + (selectedImage == 0 ? " - ảnh chính" : "")
						+ (selected.isNew() ? " - ảnh mới" : "");
		lbl_imageCaption.setText(hasImageChanges() ? caption + " (chưa lưu)" : caption);
		renderPreview();
		updateGalleryButtons();
	}

	/** Hiện ảnh đang chọn vừa khung, giữ đúng tỉ lệ. */
	private void renderPreview() {
		GalleryImage selected = selectedGalleryImage();
		if (selected == null || selected.preview == null) {
			lbl_productImg.setIcon(null);
			lbl_productImg.setText(selected == null ? NO_IMAGE
					: selected.problem != null ? selected.problem : "Đang tải hình ảnh...");
			return;
		}
		int boxWidth = lbl_productImg.getWidth() > 0 ? lbl_productImg.getWidth() : 200;
		int boxHeight = lbl_productImg.getHeight() > 0 ? lbl_productImg.getHeight() : 200;
		lbl_productImg.setIcon(new ImageIcon(ImageFiles.scaleToFit(selected.preview, boxWidth, boxHeight)));
		lbl_productImg.setText("");
	}

	private void updateGalleryButtons() {
		if (guard.isBusy()) {
			return; // BusyGuard khôi phục trạng thái các nút khi xong việc
		}
		boolean selected = selectedGalleryImage() != null;
		btn_selectImg.setEnabled(canEditImages);
		btn_deleteImg.setEnabled(canEditImages && selected);
		btn_moveImgLeft.setEnabled(canEditImages && selected && selectedImage > 0);
		btn_moveImgRight.setEnabled(canEditImages && selected && selectedImage < gallery.size() - 1);
		btn_mainImg.setEnabled(canEditImages && selected && selectedImage > 0);
	}

	private void selectImage(int index) {
		selectedImage = index;
		renderGallery();
	}

	/** Xoá ảnh đang chọn khỏi form; ảnh đã lưu chỉ bị xoá trên server khi bấm "Cập nhật". */
	private void deleteSelectedImage() {
		if (selectedGalleryImage() == null) {
			return;
		}
		gallery.remove(selectedImage);
		selectedImage = Math.min(selectedImage, gallery.size() - 1);
		renderGallery();
	}

	/** Chuyển ảnh đang chọn tới vị trí {@code target}; vị trí 0 là ảnh chính. */
	private void moveSelectedImage(int target) {
		if (selectedGalleryImage() == null || target < 0 || target >= gallery.size() || target == selectedImage) {
			return;
		}
		gallery.add(target, gallery.remove(selectedImage));
		selectedImage = target;
		renderGallery();
	}

	/** Thêm các file ảnh đã chọn vào cuối bộ ảnh (chưa gửi lên server), bỏ qua file không hợp lệ. */
	private void addImages(File[] files) {
		int room = ImageFiles.MAX_IMAGES_PER_PRODUCT - gallery.size();
		List<GalleryImage> added = new ArrayList<>();
		List<String> rejected = new ArrayList<>();
		int skipped = 0;
		for (File file : files) {
			if (added.size() >= room) {
				skipped++;
				continue;
			}
			String problem;
			byte[] data = null;
			if (!file.isFile()) {
				problem = "không phải file";
			} else if (file.length() > ImageFiles.MAX_BYTES) {
				problem = "lớn hơn " + ImageFiles.MAX_BYTES / (1024 * 1024) + " MB";
			} else {
				try {
					data = Files.readAllBytes(file.toPath());
					problem = ImageFiles.problem(data);
				} catch (IOException e) {
					problem = "không đọc được file (" + e.getMessage() + ")";
				}
			}
			if (problem != null) {
				rejected.add(file.getName() + ": " + problem);
			} else {
				added.add(new GalleryImage(null, file.getName(), data));
			}
		}
		if (!added.isEmpty()) {
			gallery.addAll(added);
			selectedImage = gallery.size() - added.size();
			renderGallery();
			loadNextImage();
		}
		if (!rejected.isEmpty()) {
			Toasts.warning("Không thêm được " + rejected.size() + " ảnh. " + String.join("; ", rejected));
		}
		if (skipped > 0) {
			Toasts.warning("Mỗi sản phẩm có tối đa " + ImageFiles.MAX_IMAGES_PER_PRODUCT + " ảnh, đã bỏ qua "
					+ skipped + " ảnh");
		}
		if (!added.isEmpty()) {
			Toasts.info("Đã thêm " + added.size() + " ảnh, ảnh sẽ được lưu khi bấm \""
					+ (currentProduct == null ? "Thêm" : "Cập nhật") + "\"");
		}
	}

	private static List<ImageSlot> slots(List<GalleryImage> images) {
		return images.stream().map(image -> new ImageSlot(image.imageId, image.fileName, image.data)).toList();
	}

	// ------------------------------------------------------------------------------- Lưu

	/**
	 * Chạy ở luồng nền: lưu sản phẩm rồi lưu ảnh theo thứ tự xoá ảnh bỏ đi, tải ảnh mới lên (server thêm vào cuối),
	 * sắp xếp lại nếu thứ tự trên server khác thứ tự trên form. Xoá trước để thay ảnh khi sản phẩm đã đủ số ảnh tối
	 * đa. Lỗi ở bước lưu ảnh không hủy phần đã lưu: kết quả báo bước bị lỗi và sản phẩm được đọc lại từ server.
	 *
	 * @param savedIds mã ảnh trên server lúc mở sản phẩm, theo thứ tự
	 * @param images   bộ ảnh cần có, theo thứ tự mới
	 */
	private SaveResult save(String productId, ProductRequest request, List<String> savedIds, List<ImageSlot> images) {
		ProductDto saved = productId == null ? api.createProduct(request) : api.updateProduct(productId, request);
		String id = saved.productId();
		String[] imageIds = images.stream().map(ImageSlot::imageId).toArray(String[]::new);
		List<String> kept = Arrays.stream(imageIds).filter(Objects::nonNull).toList();
		List<String> deleted = savedIds.stream().filter(imageId -> !kept.contains(imageId)).toList();
		if (deleted.isEmpty() && kept.size() == images.size() && kept.equals(savedIds)) {
			return new SaveResult(saved, imageIds, null, null); // Không đổi ảnh
		}
		String step = "xoá ảnh";
		try {
			for (String imageId : deleted) {
				try {
					api.deleteProductImage(id, imageId);
				} catch (ApiException e) {
					if (!e.is(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND)) {
						throw e; // Ảnh đã bị xoá ở nơi khác thì coi như đã xoá xong
					}
				}
			}
			// Thứ tự trên server sau khi xoá và tải lên: ảnh giữ lại theo thứ tự cũ, rồi ảnh mới theo thứ tự tải
			List<String> serverOrder = new ArrayList<>(savedIds);
			serverOrder.removeAll(deleted);
			for (int i = 0; i < imageIds.length; i++) {
				if (imageIds[i] == null) {
					step = "tải ảnh " + images.get(i).fileName() + " lên";
					imageIds[i] = api.addProductImage(id, images.get(i).data()).imageId();
					serverOrder.add(imageIds[i]);
				}
			}
			List<String> order = List.of(imageIds);
			if (!order.equals(serverOrder)) {
				step = "sắp xếp ảnh";
				api.reorderProductImages(id, order);
			}
		} catch (RuntimeException e) {
			return new SaveResult(reload(id, saved), imageIds, step, e);
		}
		try {
			return new SaveResult(api.product(id), imageIds, null, null);
		} catch (RuntimeException e) {
			return new SaveResult(saved, imageIds, "tải lại sản phẩm", e);
		}
	}

	/** Đọc lại sản phẩm sau khi lưu ảnh lỗi giữa chừng; không đọc được thì dùng bản vừa lưu. */
	private ProductDto reload(String productId, ProductDto fallback) {
		try {
			return api.product(productId);
		} catch (RuntimeException e) {
			return fallback;
		}
	}

	/**
	 * Hiện kết quả lưu và tải lại sản phẩm từ server (kể cả khi lưu ảnh lỗi giữa chừng, để form đúng như dữ liệu
	 * đã lưu).
	 *
	 * @param images các ảnh trên form đã gửi đi, cùng thứ tự với {@link SaveResult#imageIds()}
	 */
	private void afterSave(SaveResult result, String action, List<GalleryImage> images) {
		// Ảnh mới đã tải lên được giữ lại bản đã giải mã, khỏi tải lại từ server
		for (int i = 0; i < images.size(); i++) {
			GalleryImage image = images.get(i);
			if (image.isNew() && result.imageIds()[i] != null) {
				image.imageId = result.imageIds()[i];
				image.data = null;
			}
		}
		ProductDto product = result.product();
		if (result.error() == null) {
			Toasts.success("Đã " + action + " sản phẩm " + product.productId());
		} else {
			Toasts.error("Đã " + action + " sản phẩm " + product.productId() + " nhưng bước " + result.failedStep()
					+ " bị lỗi: ", result.error());
		}
		showProduct(product, true);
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
			Toasts.info("Vui lòng điền mã sản phẩm, ISBN hoặc mã vạch");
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
		List<GalleryImage> images = List.copyOf(gallery);
		List<ImageSlot> slots = slots(images);
		List<String> savedIds = savedImageIds;
		ProductQuery shownQuery = query;
		int shownPage = page;
		guard.run(() -> save(current.productId(), request, savedIds, slots), result -> {
			afterSave(result, "cập nhật", images);
			loadPage(shownQuery, shownPage, result.product().productId());
		}, error -> focusFieldError("Cập nhật sản phẩm thất bại: ", error));
	}// GEN-LAST:event_btn_updateActionPerformed

	/** Báo lỗi lưu; lỗi ISBN, mã vạch (sai định dạng, trùng sản phẩm khác) thì đặt con trỏ vào ô đó. */
	private void focusFieldError(String prefix, Throwable error) {
		Toasts.error(prefix, error);
		if (error instanceof ApiException api && api.is(ApiErrorCode.VALIDATION_FAILED) && api.error() != null
				&& api.error().errors() != null) {
			Map<String, String> fields = api.error().errors();
			JTextField field = fields.containsKey("isbn") ? txt_isbn
					: fields.containsKey("barcode") ? txt_barcode : null;
			if (field != null) {
				field.requestFocusInWindow();
				field.selectAll();
			}
		}
	}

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
		// Chỉ gửi các ảnh mới chọn, theo thứ tự trên form (ảnh đã lưu của sản phẩm đang chọn không được chép sang)
		List<GalleryImage> images = gallery.stream().filter(GalleryImage::isNew).toList();
		List<ImageSlot> slots = slots(images);
		guard.run(() -> save(null, request, List.of(), slots), result -> {
			afterSave(result, "thêm", images);
			String id = result.product().productId();
			txt_search.setText(id);
			resetFilters();
			loadPage(new ProductQuery(id, null, null, null, null, null), 0, id);
		}, error -> focusFieldError("Thêm sản phẩm thất bại: ", error));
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
		if (gallery.size() >= ImageFiles.MAX_IMAGES_PER_PRODUCT) {
			Toasts.warning("Mỗi sản phẩm có tối đa " + ImageFiles.MAX_IMAGES_PER_PRODUCT
					+ " ảnh, hãy xoá bớt ảnh trước khi thêm");
			return;
		}
		if (fileChooser_productImg.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File[] files = fileChooser_productImg.getSelectedFiles();
		if (files.length == 0 && fileChooser_productImg.getSelectedFile() != null) {
			files = new File[] { fileChooser_productImg.getSelectedFile() };
		}
		if (files.length == 0) {
			Toasts.warning("Hãy chọn ít nhất một file hình ảnh");
			return;
		}
		addImages(files);
	}// GEN-LAST:event_btn_selectImgActionPerformed

	/** Xuất theo loại/danh mục đã chọn trong hộp thoại (bản cũ: chọn "Tất cả" danh mục thì file rỗng). */
	private void btn_exportActionPerformed(java.awt.event.ActionEvent evt) {
		ProductQuery exportQuery = queryOf(null, cbo_typeEx.getSelectedIndex(), cbo_categoryEx.getSelectedIndex(),
				false);
		Path file = ExcelChooser.chooseSaveFile(pnl_exportOption, switch (cbo_typeEx.getSelectedIndex()) {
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
