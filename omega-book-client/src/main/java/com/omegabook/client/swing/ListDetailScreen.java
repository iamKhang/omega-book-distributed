package com.omegabook.client.swing;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.toedter.calendar.JDateChooser;

/**
 * Khung chung cho màn hình danh sách và chi tiết: bộ lọc, danh sách phân trang do server lọc, phần chi tiết tải lại
 * từ server khi chọn một dòng, và các nút thao tác.
 * <p>
 * {@code S} là kiểu một dòng danh sách, {@code T} là kiểu chi tiết (hai kiểu trùng nhau thì dùng
 * {@link DocumentScreen}). Lớp con khai báo cột, cách tải dữ liệu và các nút, rồi gọi {@link #build()} ở cuối
 * constructor.
 */
public abstract class ListDetailScreen<S, T> extends JPanel {

	private static final long serialVersionUID = 1L;
	protected static final int PAGE_SIZE = 50;

	protected final transient OmegaBookApi api = ClientContext.api();

	private final JTextField txt_search = new JTextField(14);
	private final JComboBox<Choice<Enum<?>>> cmb_status = new JComboBox<>();
	private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
	private final JComboBox<Choice<String>> cmb_supplier = new JComboBox<>();
	private final JDateChooser date_from = Ui.dateChooser();
	private final JDateChooser date_to = Ui.dateChooser();
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final Map<String, JLabel> infoValues = new LinkedHashMap<>();

	private DefaultTableModel listModel;
	private JTable listTable;
	private DefaultTableModel detailModel;
	private JTable detailTable;
	protected transient BusyGuard guard;

	private transient DocumentQuery query = DocumentQuery.ALL;
	private transient List<S> items = List.of();
	private int page;
	private int totalPages;
	private transient T shown;
	private int detailRequest;
	private transient List<StoreDto> stores = List.of();

	/** Tiêu đề danh sách, ví dụ "Danh sách đơn đặt hàng". */
	protected abstract String listTitle();

	/** Quyền xem loại chứng từ này (gắn cửa hàng): quyết định những cửa hàng được chọn trong ô lọc. */
	protected abstract Permission viewPermission();

	protected abstract String[] columns();

	protected abstract Object[] row(S item);

	protected abstract String idOf(S item);

	protected abstract PageResponse<S> search(DocumentQuery query, int page, int size) throws Exception;

	/** Tải lại một chứng từ (đủ các dòng) từ server. */
	protected abstract T load(String id) throws Exception;

	/** Mã của chứng từ chi tiết (để chọn lại dòng tương ứng sau khi tải lại danh sách). */
	protected abstract String detailId(T document);

	/** Nhãn các thông tin chung của chứng từ, hiển thị thành lưới 2 cột phía trên bảng dòng hàng. */
	protected abstract String[] infoFields();

	protected abstract String[] detailColumns();

	/** Hiển thị chứng từ: gọi {@link #info} cho từng nhãn và thêm dòng vào {@link #detailModel()}. */
	protected abstract void showDetail(T document);

	/** Trạng thái để lọc ({@code null}: màn hình không lọc theo trạng thái). */
	protected Enum<?>[] statuses() {
		return null;
	}

	protected boolean supplierFilter() {
		return false;
	}

	protected String searchHint() {
		return "Mã chứng từ";
	}

	/** Có ô tìm theo mã hay không (một số danh sách chỉ lọc theo cửa hàng, trạng thái, ngày). */
	protected boolean textSearch() {
		return true;
	}

	/** Các nút thao tác đặt dưới danh sách. Được khóa khi đang chờ server. */
	protected List<JButton> actions() {
		return List.of();
	}

	/** Bật/tắt các nút theo chứng từ đang xem ({@code null}: chưa chọn chứng từ). */
	protected void updateActions(T document) {
	}

	protected int[] rightAlignedColumns() {
		return new int[0];
	}

	protected int[] rightAlignedDetailColumns() {
		return new int[0];
	}

	protected int[] columnWidths() {
		return new int[0];
	}

	protected int[] detailColumnWidths() {
		return new int[0];
	}

	/** Bảng dòng hàng; lớp con có thể trả về model cho phép sửa (ví dụ nhập số đếm kiểm kê). */
	protected DefaultTableModel createDetailModel(String[] columns) {
		return Ui.readOnlyModel(columns);
	}

	/** Phần hiển thị dưới bảng dòng hàng (ví dụ ô quét mã), {@code null} nếu không có. */
	protected JComponent detailFooter() {
		return null;
	}

	protected final void build() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, searchHint());
		txt_search.addActionListener(e -> search());
		btn_search.addActionListener(e -> search());
		btn_refresh.addActionListener(e -> resetFilters());
		List<JComponent> filters = new ArrayList<>();
		if (textSearch()) {
			filters.add(new JLabel("Tìm:"));
			filters.add(txt_search);
		}
		Enum<?>[] statuses = statuses();
		if (statuses != null) {
			cmb_status.addItem(Choice.all("Tất cả"));
			for (Enum<?> status : statuses) {
				cmb_status.addItem(new Choice<>(Ui.label(status), status));
			}
			filters.add(new JLabel("Trạng thái:"));
			filters.add(cmb_status);
		}
		if (supplierFilter()) {
			cmb_supplier.addItem(Choice.all("Tất cả nhà cung cấp"));
			filters.add(new JLabel("Nhà cung cấp:"));
			filters.add(cmb_supplier);
		}
		if (canChooseStore()) {
			cmb_store.addItem(Choice.all("Tất cả cửa hàng"));
			filters.add(new JLabel("Cửa hàng:"));
			filters.add(cmb_store);
		}
		filters.addAll(List.of(new JLabel("Từ ngày:"), date_from, new JLabel("Đến ngày:"), date_to, btn_search,
				btn_refresh));
		JPanel filterPanel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 4));
		filters.forEach(filterPanel::add);
		add(Ui.titled("Lọc", filterPanel), BorderLayout.NORTH);

		listModel = Ui.readOnlyModel(columns());
		listTable = Ui.table(listModel);
		Ui.alignRight(listTable, rightAlignedColumns());
		Ui.columnWidths(listTable, columnWidths());
		listTable.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				showSelected();
			}
		});
		btn_previous.addActionListener(e -> load(query, page - 1, null));
		btn_next.addActionListener(e -> load(query, page + 1, null));

		List<JButton> actions = actions();
		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(listTable), BorderLayout.CENTER);
		JPanel paging = new JPanel(new BorderLayout());
		paging.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		paging.add(Ui.row(actions.toArray(JButton[]::new)), BorderLayout.EAST);
		list.add(paging, BorderLayout.SOUTH);

		String[] fields = infoFields();
		JPanel info = new JPanel(new GridLayout((fields.length + 1) / 2, 4, 8, 4));
		for (String field : fields) {
			JLabel value = new JLabel();
			infoValues.put(field, value);
			info.add(Ui.bold(field + ":"));
			info.add(value);
		}
		String[] detailColumns = detailColumns();
		detailModel = createDetailModel(detailColumns);
		detailTable = Ui.table(detailModel);
		detailTable.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		Ui.alignRight(detailTable, rightAlignedDetailColumns());
		Ui.columnWidths(detailTable, detailColumnWidths());
		JPanel detail = new JPanel(new BorderLayout(0, 6));
		detail.add(info, BorderLayout.NORTH);
		if (detailColumns.length > 0) {
			detail.add(new JScrollPane(detailTable), BorderLayout.CENTER);
		}
		JComponent footer = detailFooter();
		if (footer != null) {
			detail.add(footer, BorderLayout.SOUTH);
		}

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, Ui.titled(listTitle(), list),
				Ui.titled("Chi tiết", detail));
		split.setResizeWeight(0.5);
		add(split, BorderLayout.CENTER);

		List<java.awt.Component> controls = new ArrayList<>(
				List.of(btn_search, btn_refresh, btn_previous, btn_next));
		controls.addAll(actions);
		guard = new BusyGuard(this, controls.toArray(java.awt.Component[]::new));
		clearDetail();
		loadLookups();
		load(DocumentQuery.ALL, 0, null);
	}

	/** Có quyền xem chứng từ ở hơn một cửa hàng thì được lọc theo cửa hàng. */
	protected boolean canChooseStore() {
		return ClientContext.storesWith(viewPermission()).size() > 1;
	}

	/** Cửa hàng gốc của nhân viên đang đăng nhập (nơi lập chứng từ). */
	protected static String myStoreId() {
		return ClientContext.homeStoreId();
	}

	/** Có quyền tại cửa hàng của chứng từ (để bật nút duyệt, huỷ...). */
	protected static boolean canAt(Permission permission, String storeId) {
		return ClientContext.canAt(permission, storeId);
	}

	/** Danh sách cửa hàng (tải khi mở màn hình; rỗng nếu chưa tải xong). */
	protected List<StoreDto> stores() {
		return stores;
	}

	private void loadLookups() {
		boolean wantSuppliers = supplierFilter();
		Background.run(() -> new Lookups(api.stores(), wantSuppliers ? api.suppliers(null) : List.of()), lookups -> {
			stores = lookups.stores();
			if (canChooseStore()) {
				for (StoreDto store : stores) {
					if (ClientContext.canAt(viewPermission(), store.storeId())) {
						cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
					}
				}
			}
			for (SupplierDto supplier : lookups.suppliers()) {
				cmb_supplier.addItem(new Choice<>(supplier.supplierId() + " - " + supplier.name(), supplier.supplierId()));
			}
		}, error -> Toasts.error("Không tải được danh sách cửa hàng/nhà cung cấp: ", error));
	}

	private record Lookups(List<StoreDto> stores, List<SupplierDto> suppliers) {
	}

	private void resetFilters() {
		txt_search.setText("");
		if (cmb_status.getItemCount() > 0) {
			cmb_status.setSelectedIndex(0);
		}
		if (cmb_store.getItemCount() > 0) {
			cmb_store.setSelectedIndex(0);
		}
		if (cmb_supplier.getItemCount() > 0) {
			cmb_supplier.setSelectedIndex(0);
		}
		date_from.setDate(null);
		date_to.setDate(null);
		load(DocumentQuery.ALL, 0, null);
	}

	private void search() {
		LocalDate from = Ui.localDate(date_from);
		LocalDate to = Ui.localDate(date_to);
		if (from != null && to != null && from.isAfter(to)) {
			Toasts.warning("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			return;
		}
		String text = txt_search.getText().trim();
		load(new DocumentQuery(text.isEmpty() ? null : text, Choice.selected(cmb_status),
				Choice.selected(cmb_supplier), Choice.selected(cmb_store), from, to), 0, null);
	}

	private void load(DocumentQuery newQuery, int newPage, String selectId) {
		guard.run(() -> search(newQuery, Math.max(0, newPage), PAGE_SIZE), result -> {
			query = newQuery;
			render(result);
			if (selectId != null) {
				select(selectId);
			} else if (result.content().isEmpty() && newQuery != DocumentQuery.ALL) {
				Toasts.info("Không có chứng từ nào khớp điều kiện lọc");
			}
		}, "Không thể tải danh sách: ");
	}

	/** Tải lại trang đang xem và chọn lại chứng từ {@code id}. */
	protected final void reload(String id) {
		load(query, page, id);
	}

	/** Về trang đầu (chứng từ mới nhất) và chọn chứng từ {@code id}, ví dụ ngay sau khi tạo. */
	protected final void reloadFirstPage(String id) {
		load(query, 0, id);
	}

	private void render(PageResponse<S> result) {
		items = result.content();
		page = result.page();
		totalPages = result.totalPages();
		listModel.setRowCount(0);
		for (S item : items) {
			listModel.addRow(row(item));
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		clearDetail();
	}

	private void select(String id) {
		for (int i = 0; i < items.size(); i++) {
			if (idOf(items.get(i)).equals(id)) {
				int view = listTable.convertRowIndexToView(i);
				listTable.setRowSelectionInterval(view, view);
				listTable.scrollRectToVisible(listTable.getCellRect(view, 0, true));
				return;
			}
		}
	}

	private S selectedItem() {
		int row = listTable.getSelectedRow();
		return row < 0 ? null : items.get(listTable.convertRowIndexToModel(row));
	}

	private void showSelected() {
		S item = selectedItem();
		int request = ++detailRequest;
		if (item == null) {
			clearDetail();
			return;
		}
		String id = idOf(item);
		Background.run(() -> load(id), document -> {
			if (request == detailRequest) {
				display(document);
			}
		}, error -> {
			if (request == detailRequest) {
				Toasts.error("Không thể tải chi tiết: ", error);
			}
		});
	}

	/** Hiển thị lại chứng từ vừa được server trả về sau một thao tác. */
	protected final void display(T document) {
		shown = document;
		infoValues.values().forEach(label -> label.setText(""));
		detailModel.setRowCount(0);
		showDetail(document);
		updateActions(guard.isBusy() ? null : document);
	}

	private void clearDetail() {
		shown = null;
		infoValues.values().forEach(label -> label.setText(""));
		detailModel.setRowCount(0);
		updateActions(null);
	}

	/** Chứng từ đang xem chi tiết, {@code null} nếu chưa chọn. */
	protected final T shown() {
		return shown;
	}

	protected final void info(String field, String value) {
		JLabel label = infoValues.get(field);
		if (label == null) {
			throw new IllegalArgumentException("Không có ô thông tin " + field);
		}
		label.setText(value == null ? "" : value);
		label.setToolTipText(value == null || value.length() < 40 ? null : value);
	}

	protected final DefaultTableModel detailModel() {
		return detailModel;
	}

	protected final JTable detailTable() {
		return detailTable;
	}

	/** Chạy thao tác trên chứng từ, hiển thị kết quả và tải lại danh sách. */
	protected final void act(java.util.concurrent.Callable<T> work, String success, String errorPrefix) {
		guard.run(work, document -> {
			Toasts.success(success);
			display(document);
			reload(detailId(document));
		}, errorPrefix);
	}
}
