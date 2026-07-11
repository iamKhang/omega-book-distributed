package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.api.ProductQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionProductDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.common.enums.StationeryType;
import com.toedter.calendar.JDateChooser;

/**
 * Hộp thoại thêm, sửa chương trình khuyến mãi. Chương trình đang diễn ra chỉ sửa được tên, mô tả, ngày kết thúc và
 * "cho đổi trả" (server kiểm tra lại); các ô khác bị khoá.
 */
final class PromotionEditor {

	private final transient OmegaBookApi api = ClientContext.api();
	private final PromotionKind kind;
	private final PromotionDetailDto editing;
	private final boolean limited;
	private final List<StoreDto> stores;

	private final JTextField txt_name = new JTextField(30);
	private final JTextArea txt_description = new JTextArea(2, 30);
	private final JComboBox<DiscountType> cmb_discountType;
	private final JTextField txt_discount = new JTextField(10);
	private final JLabel lbl_discountUnit = new JLabel();
	private final JTextField txt_maxDiscount = new JTextField(10);
	private final JTextField txt_minSubtotal = new JTextField("0", 10);
	private final JRadioButton rad_everyone = new JRadioButton("Mọi khách (kể cả khách lẻ)", true);
	private final JRadioButton rad_members = new JRadioButton("Thành viên từ hạng");
	private final JComboBox<CustomerRank> cmb_rank = Ui.enumCombo(false, CustomerRank.values());
	private final JCheckBox chk_excludeDiscounted = new JCheckBox("Không áp dụng cho hàng đang giảm giá");
	private final JCheckBox chk_allowReturns = new JCheckBox("Cho đổi trả hàng mua theo chương trình này");
	private final JDateChooser date_start = Ui.dateChooser();
	private final JDateChooser date_end = Ui.dateChooser();
	private final JRadioButton rad_allStores = new JRadioButton("Toàn chuỗi", true);
	private final JRadioButton rad_someStores = new JRadioButton("Chọn cửa hàng:");
	private final Map<String, JCheckBox> storeBoxes = new LinkedHashMap<>();

	// Sản phẩm
	private final DefaultTableModel productModel = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Giá bán");
	private final JTable productTable = Ui.table(productModel);
	private final JTextField txt_productId = new JTextField(14);
	private final JButton btn_addProduct = Ui.button("Thêm", "add.svg");
	private final JButton btn_addFiltered = Ui.button("Thêm theo bộ lọc...", "filter.svg");
	private final JButton btn_removeProduct = Ui.button("Bỏ dòng chọn", "close.svg");
	private final JButton btn_clearProducts = Ui.button("Bỏ hết", "clear.svg");
	private final JLabel lbl_productCount = new JLabel();
	private final Map<String, Object[]> products = new LinkedHashMap<>();

	private PromotionEditor(PromotionKind kind, PromotionDetailDto editing, List<StoreDto> stores) {
		this.kind = kind;
		this.editing = editing;
		this.limited = editing != null && !editing.status().fullyEditable();
		this.stores = stores;
		this.cmb_discountType = kind == PromotionKind.PRODUCT
				? Ui.enumCombo(false, DiscountType.PERCENT, DiscountType.PRICE, DiscountType.FIXED_PRICE)
				: Ui.enumCombo(false, DiscountType.PERCENT, DiscountType.PRICE);
	}

	/** Thêm chương trình mới (lưu thành nháp). */
	static PromotionDetailDto create(Component parent, PromotionKind kind, List<StoreDto> stores) {
		PromotionEditor editor = new PromotionEditor(kind, null, stores);
		editor.fillDefaults();
		return FormDialog.show(parent, "Thêm khuyến mãi " + kindName(kind), editor.content(), "Lưu nháp",
				editor::submit);
	}

	static PromotionDetailDto edit(Component parent, PromotionDetailDto promotion, List<StoreDto> stores) {
		PromotionEditor editor = new PromotionEditor(promotion.promotion().kind(), promotion, stores);
		editor.fill(promotion);
		return FormDialog.show(parent, "Sửa chương trình " + promotion.promotion().promotionId(), editor.content(),
				"Lưu", editor::submit);
	}

	private static String kindName(PromotionKind kind) {
		return kind == PromotionKind.PRODUCT ? "sản phẩm" : "hoá đơn";
	}

	// ---------------------------------------------------------------- giao diện

	private JComponent content() {
		JPanel form = new JPanel(new GridBagLayout());
		int row = 0;
		if (limited) {
			JLabel note = new JLabel("<html>Chương trình đang diễn ra: chỉ sửa được tên, mô tả, ngày kết thúc"
					+ (kind == PromotionKind.PRODUCT ? ", cho đổi trả" : "")
					+ ".<br>Muốn đổi mức giảm, sản phẩm, cửa hàng... hãy dừng chương trình rồi tạo chương trình mới.</html>");
			note.putClientProperty(FlatClientProperties.STYLE, "foreground:$Component.warning.focusedBorderColor");
			addRow(form, row++, null, note);
		}
		txt_name.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Ví dụ: Tuần lễ sách thiếu nhi");
		addRow(form, row++, "Tên chương trình (*)", txt_name);
		txt_description.setLineWrap(true);
		txt_description.setWrapStyleWord(true);
		addRow(form, row++, "Mô tả", new JScrollPane(txt_description));

		addRow(form, row++, "Cách giảm", Ui.row(cmb_discountType, new JLabel("Mức:"), txt_discount, lbl_discountUnit));
		cmb_discountType.addActionListener(e -> updateDiscountFields());
		if (kind == PromotionKind.ORDER) {
			addRow(form, row++, "Giảm tối đa", Ui.row(txt_maxDiscount, new JLabel("(để trống: không giới hạn)")));
			addRow(form, row++, "Đơn tối thiểu", Ui.row(txt_minSubtotal,
					new JLabel("(tính trên tổng sau giảm giá sản phẩm)")));
			ButtonGroup audience = new ButtonGroup();
			audience.add(rad_everyone);
			audience.add(rad_members);
			rad_everyone.addActionListener(e -> cmb_rank.setEnabled(false));
			rad_members.addActionListener(e -> cmb_rank.setEnabled(!limited));
			addRow(form, row++, "Đối tượng", Ui.row(rad_everyone, rad_members, cmb_rank));
			chk_excludeDiscounted.setToolTipText("Bật thì hàng đang hưởng khuyến mãi sản phẩm không tính vào đơn tối "
					+ "thiểu và không được giảm thêm");
			addRow(form, row++, null, chk_excludeDiscounted);
		} else {
			chk_allowReturns.setToolTipText("Mặc định hàng khuyến mãi không đổi trả (chỉ đổi hàng lỗi 1-1)");
			addRow(form, row++, null, chk_allowReturns);
		}
		addRow(form, row++, "Thời gian", Ui.row(new JLabel("Từ"), date_start, new JLabel("đến"), date_end,
				new JLabel("(tính cả hai ngày)")));
		addRow(form, row++, "Áp dụng tại", storesPanel());

		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(form, BorderLayout.NORTH);
		if (kind == PromotionKind.PRODUCT) {
			content.add(productsPanel(), BorderLayout.CENTER);
		}
		lock();
		updateDiscountFields();
		return content;
	}

	private static void addRow(JPanel form, int row, String label, Component field) {
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = row;
		c.insets = new Insets(3, 0, 3, 8);
		c.anchor = GridBagConstraints.WEST;
		if (label != null) {
			c.gridx = 0;
			form.add(new JLabel(label + ":"), c);
		}
		c.gridx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		form.add(field, c);
	}

	private JComponent storesPanel() {
		ButtonGroup group = new ButtonGroup();
		group.add(rad_allStores);
		group.add(rad_someStores);
		JPanel list = new JPanel(new GridLayout(0, 2, 8, 0));
		for (StoreDto store : stores) {
			JCheckBox box = new JCheckBox(store.name());
			box.setToolTipText(store.storeId() + " - " + store.address());
			boolean allowed = ClientContext.canAt(Permission.PROMOTION_MANAGE, store.storeId());
			box.setEnabled(allowed);
			if (!allowed) {
				box.setToolTipText("Bạn không có quyền quản lí khuyến mãi tại cửa hàng này");
			}
			storeBoxes.put(store.storeId(), box);
			list.add(box);
		}
		rad_allStores.addActionListener(e -> updateStoreBoxes());
		rad_someStores.addActionListener(e -> updateStoreBoxes());
		JPanel panel = new JPanel(new BorderLayout());
		panel.add(Ui.row(rad_allStores, rad_someStores), BorderLayout.NORTH);
		panel.add(list, BorderLayout.CENTER);
		return panel;
	}

	private void updateStoreBoxes() {
		boolean some = rad_someStores.isSelected() && !limited;
		storeBoxes.forEach((id, box) -> box.setEnabled(some && ClientContext.canAt(Permission.PROMOTION_MANAGE, id)));
	}

	private JComponent productsPanel() {
		Ui.columnWidths(productTable, 130, 380, 110);
		Ui.alignRight(productTable, 2);
		JScrollPane scroll = new JScrollPane(productTable);
		scroll.setPreferredSize(new Dimension(640, 220));
		txt_productId.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm");
		txt_productId.addActionListener(e -> addProductById());
		btn_addProduct.addActionListener(e -> addProductById());
		btn_addFiltered.addActionListener(e -> addFiltered());
		btn_removeProduct.addActionListener(e -> removeSelectedProducts());
		btn_clearProducts.addActionListener(e -> {
			products.clear();
			renderProducts();
		});
		JPanel panel = new JPanel(new BorderLayout(0, 4));
		panel.add(Ui.row(txt_productId, btn_addProduct, btn_addFiltered, btn_removeProduct, btn_clearProducts,
				lbl_productCount), BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);
		return Ui.titled("Sản phẩm áp dụng (lưu thành danh sách cố định, sản phẩm tạo sau không tự vào chương trình)",
				panel);
	}

	private void lock() {
		if (!limited) {
			return;
		}
		for (JComponent field : List.of(cmb_discountType, txt_discount, txt_maxDiscount, txt_minSubtotal, rad_everyone,
				rad_members, cmb_rank, chk_excludeDiscounted, rad_allStores, rad_someStores, txt_productId,
				btn_addProduct, btn_addFiltered, btn_removeProduct, btn_clearProducts)) {
			field.setEnabled(false);
		}
		date_start.setEnabled(false);
		storeBoxes.values().forEach(box -> box.setEnabled(false));
	}

	private void updateDiscountFields() {
		DiscountType type = Ui.selected(cmb_discountType);
		lbl_discountUnit.setText(switch (type) {
		case PERCENT -> "% giá bán";
		case PRICE -> kind == PromotionKind.PRODUCT ? "đ trên mỗi sản phẩm" : "đ trên hoá đơn";
		case FIXED_PRICE -> "đ (giá bán sau giảm; sản phẩm rẻ hơn giữ giá cũ)";
		});
		txt_maxDiscount.setEnabled(!limited && type == DiscountType.PERCENT);
		if (type != DiscountType.PERCENT) {
			txt_maxDiscount.setText("");
		}
	}

	// ---------------------------------------------------------------- dữ liệu

	private void fillDefaults() {
		LocalDate today = LocalDate.now();
		date_start.setDate(toDate(today));
		date_end.setDate(toDate(today.plusDays(7)));
		cmb_rank.setEnabled(false);
		boolean everyStore = stores.stream()
				.allMatch(store -> ClientContext.canAt(Permission.PROMOTION_MANAGE, store.storeId()));
		if (everyStore) {
			rad_allStores.setSelected(true);
		} else {
			rad_someStores.setSelected(true);
			rad_allStores.setEnabled(false);
			rad_allStores.setToolTipText("Chương trình toàn chuỗi cần quyền quản lí khuyến mãi ở mọi cửa hàng");
			JCheckBox home = storeBoxes.get(ClientContext.homeStoreId());
			if (home != null && home.isEnabled()) {
				home.setSelected(true);
			}
		}
		updateStoreBoxes();
		renderProducts();
	}

	private void fill(PromotionDetailDto detail) {
		PromotionDto promotion = detail.promotion();
		txt_name.setText(promotion.name());
		txt_description.setText(Ui.text(detail.description()));
		cmb_discountType.setSelectedItem(promotion.discountType());
		txt_discount.setText(number(promotion.discount()));
		txt_maxDiscount.setText(promotion.maxDiscount() == null ? "" : number(promotion.maxDiscount()));
		txt_minSubtotal.setText(number(promotion.minSubtotal()));
		rad_members.setSelected(promotion.membersOnly());
		rad_everyone.setSelected(!promotion.membersOnly());
		cmb_rank.setSelectedItem(promotion.minimumRank() == null ? CustomerRank.NOTHING : promotion.minimumRank());
		cmb_rank.setEnabled(promotion.membersOnly() && !limited);
		chk_excludeDiscounted.setSelected(promotion.excludeDiscountedItems());
		chk_allowReturns.setSelected(promotion.allowReturns());
		date_start.setDate(toDate(promotion.startedDate()));
		date_end.setDate(toDate(promotion.endedDate()));
		rad_allStores.setSelected(detail.allStores());
		rad_someStores.setSelected(!detail.allStores());
		detail.stores().forEach(store -> {
			JCheckBox box = storeBoxes.get(store.storeId());
			if (box != null) {
				box.setSelected(true);
			}
		});
		updateStoreBoxes();
		for (PromotionProductDto product : detail.products()) {
			products.put(product.productId(),
					new Object[] { product.productId(), product.name(), Money.vnd(product.price()) });
		}
		renderProducts();
	}

	private void renderProducts() {
		productModel.setRowCount(0);
		products.values().forEach(productModel::addRow);
		lbl_productCount.setText(products.size() + " sản phẩm");
	}

	private void addProducts(List<ProductDto> found) {
		int before = products.size();
		for (ProductDto product : found) {
			products.putIfAbsent(product.productId(),
					new Object[] { product.productId(), product.name(), Money.vnd(product.price()) });
		}
		renderProducts();
		Toasts.info("Đã thêm " + (products.size() - before) + " sản phẩm");
	}

	private void addProductById() {
		String id = txt_productId.getText().trim();
		if (id.isEmpty()) {
			return;
		}
		if (products.containsKey(id)) {
			FormDialog.error(productTable, "Sản phẩm " + id + " đã có trong danh sách");
			return;
		}
		btn_addProduct.setEnabled(false);
		Background.run(() -> api.product(id), product -> {
			btn_addProduct.setEnabled(true);
			txt_productId.setText("");
			addProducts(List.of(product));
		}, error -> {
			btn_addProduct.setEnabled(true);
			FormDialog.error(productTable, Toasts.message(error));
		});
	}

	/** Thêm mọi sản phẩm khớp bộ lọc (danh mục sách, loại văn phòng phẩm, nhà xuất bản, thương hiệu). */
	private void addFiltered() {
		JComboBox<ProductKind> cmb_kind = Ui.enumCombo(true, ProductKind.values());
		JComboBox<BookCategory> cmb_category = Ui.enumCombo(true, BookCategory.values());
		JComboBox<StationeryType> cmb_stationery = Ui.enumCombo(true, StationeryType.values());
		JTextField txt_publisher = new JTextField(16);
		JTextField txt_name = new JTextField(16);
		JComboBox<Choice<String>> cmb_brand = new JComboBox<>();
		cmb_brand.addItem(Choice.all("Tất cả"));
		Background.run(() -> api.brands(null), brands -> {
			for (BrandDto brand : brands) {
				cmb_brand.addItem(new Choice<>(brand.name(), brand.brandId()));
			}
		}, error -> Toasts.error("Không tải được thương hiệu: ", error));

		JPanel filters = new JPanel(new GridLayout(0, 2, 8, 4));
		filters.add(new JLabel("Loại sản phẩm:"));
		filters.add(cmb_kind);
		filters.add(new JLabel("Tên chứa:"));
		filters.add(txt_name);
		filters.add(new JLabel("Danh mục sách:"));
		filters.add(cmb_category);
		filters.add(new JLabel("Nhà xuất bản chứa:"));
		filters.add(txt_publisher);
		filters.add(new JLabel("Loại văn phòng phẩm:"));
		filters.add(cmb_stationery);
		filters.add(new JLabel("Thương hiệu:"));
		filters.add(cmb_brand);

		List<ProductDto> found = FormDialog.show(productTable, "Thêm sản phẩm theo bộ lọc", filters, "Thêm",
				() -> {
					ProductQuery query = new ProductQuery(null, blankToNull(txt_name.getText()),
							Ui.selected(cmb_kind), Ui.selected(cmb_category), Ui.selected(cmb_stationery), null,
							blankToNull(txt_publisher.getText()), Choice.selected(cmb_brand));
					if (query.equals(ProductQuery.ALL)) {
						return FormDialog.invalid(cmb_kind, "Hãy chọn ít nhất một điều kiện lọc");
					}
					return () -> api.allProducts(query);
				});
		if (found != null) {
			if (found.isEmpty()) {
				Toasts.info("Không có sản phẩm nào khớp bộ lọc");
			} else {
				addProducts(found);
			}
		}
	}

	private void removeSelectedProducts() {
		int[] rows = productTable.getSelectedRows();
		List<String> ids = new ArrayList<>();
		for (int row : rows) {
			ids.add((String) productModel.getValueAt(productTable.convertRowIndexToModel(row), 0));
		}
		ids.forEach(products::remove);
		renderProducts();
	}

	// ---------------------------------------------------------------- gửi

	private Callable<PromotionDetailDto> submit() {
		String name = txt_name.getText().trim();
		if (name.isEmpty()) {
			return FormDialog.invalid(txt_name, "Vui lòng nhập tên chương trình");
		}
		DiscountType type = Ui.selected(cmb_discountType);
		Double discount = type == DiscountType.PERCENT ? percent(txt_discount) : Ui.amount(txt_discount);
		if (discount == null || discount <= 0) {
			return FormDialog.invalid(txt_discount, "Mức giảm phải là số lớn hơn 0");
		}
		if (type == DiscountType.PERCENT && discount > 100) {
			return FormDialog.invalid(txt_discount, "Mức giảm theo % không được lớn hơn 100");
		}
		Double maxDiscount = null;
		double minSubtotal = 0;
		boolean membersOnly = false;
		CustomerRank rank = null;
		if (kind == PromotionKind.ORDER) {
			if (!txt_maxDiscount.getText().isBlank()) {
				maxDiscount = Ui.amount(txt_maxDiscount);
				if (maxDiscount == null || maxDiscount <= 0) {
					return FormDialog.invalid(txt_maxDiscount, "Giảm tối đa phải là số tiền lớn hơn 0");
				}
			}
			Double min = txt_minSubtotal.getText().isBlank() ? Double.valueOf(0) : Ui.amount(txt_minSubtotal);
			if (min == null || min < 0) {
				return FormDialog.invalid(txt_minSubtotal, "Đơn tối thiểu phải là số tiền không âm");
			}
			minSubtotal = min;
			membersOnly = rad_members.isSelected();
			rank = membersOnly ? Ui.selected(cmb_rank) : null;
		}
		LocalDate start = Ui.localDate(date_start);
		LocalDate end = Ui.localDate(date_end);
		if (start == null) {
			return FormDialog.invalid(date_start, "Vui lòng chọn ngày bắt đầu");
		}
		if (end == null) {
			return FormDialog.invalid(date_end, "Vui lòng chọn ngày kết thúc");
		}
		if (end.isBefore(start)) {
			return FormDialog.invalid(date_end, "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		}
		List<String> storeIds = new ArrayList<>();
		if (rad_someStores.isSelected()) {
			storeBoxes.forEach((id, box) -> {
				if (box.isSelected()) {
					storeIds.add(id);
				}
			});
			if (storeIds.isEmpty()) {
				return FormDialog.invalid(rad_someStores, "Hãy chọn ít nhất một cửa hàng");
			}
		}
		List<String> productIds = kind == PromotionKind.PRODUCT ? new ArrayList<>(products.keySet()) : List.of();
		if (kind == PromotionKind.PRODUCT && productIds.isEmpty()) {
			return FormDialog.invalid(txt_productId, "Hãy thêm sản phẩm cho chương trình");
		}
		PromotionRequest request = new PromotionRequest(name, blankToNull(txt_description.getText()), kind, type,
				discount, maxDiscount, minSubtotal, membersOnly, rank, chk_excludeDiscounted.isSelected(),
				chk_allowReturns.isSelected(), start, end, storeIds, productIds);
		if (editing == null) {
			return () -> api.createPromotion(request);
		}
		String id = editing.promotion().promotionId();
		return () -> api.updatePromotion(id, request);
	}

	/** Phần trăm, chấp nhận dấu phẩy hoặc chấm thập phân ("12,5" hoặc "12.5"). */
	private static Double percent(JTextField field) {
		try {
			double value = Double.parseDouble(field.getText().trim().replace("%", "").replace(',', '.'));
			return Double.isFinite(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String number(double value) {
		return value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value)
				: String.format(Locale.ROOT, "%s", value);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static Date toDate(LocalDate date) {
		return date == null ? null : Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	static boolean editable(PromotionStatus status) {
		return status == PromotionStatus.DRAFT || status == PromotionStatus.SCHEDULED
				|| status == PromotionStatus.RUNNING;
	}
}
