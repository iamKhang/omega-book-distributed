package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;

/**
 * Tồn kho của từng cửa hàng: hàng bán được, hàng lỗi chờ xử lý, tồn tối thiểu và hàng đang về theo đơn đặt
 * hàng. Dòng dưới tồn tối thiểu được tô đỏ; cửa hàng trưởng đặt tồn tối thiểu cho cửa hàng mình.
 */
public final class StockLevel_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int PAGE_SIZE = 50;

	private final transient OmegaBookApi api = ClientContext.api();
	private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
	private final JTextField txt_search = new JTextField(16);
	private final JComboBox<ProductKind> cmb_kind = Ui.enumCombo(true, ProductKind.values());
	private final JCheckBox chk_low = new JCheckBox("Chỉ hàng cần nhập thêm");
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JButton btn_min = Ui.button("Đặt tồn tối thiểu", "update.svg");
	private final JButton btn_card = Ui.button("Xem thẻ kho", null);
	private final JButton btn_excel = Ui.button("Xuất Excel", "excel.svg");
	private final DefaultTableModel model = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Loại", "Giá bán",
			"Giá vốn", "Tồn bán được", "Hàng lỗi", "Tồn tối thiểu", "Đang về", "Giá trị tồn");
	private final JTable table = Ui.table(model);
	private final transient BusyGuard guard = new BusyGuard(this, btn_search, btn_refresh, btn_previous, btn_next,
			btn_min, btn_card, btn_excel);

	private transient List<StockLevelDto> levels = List.of();
	private String storeId;
	private String search;
	private ProductKind kind;
	private boolean lowOnly;
	private int page;
	private int totalPages;

	public StockLevel_GUI() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		storeId = defaultStoreId();

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hoặc tên sản phẩm");
		txt_search.addActionListener(e -> search());
		btn_search.addActionListener(e -> search());
		btn_refresh.addActionListener(e -> {
			txt_search.setText("");
			cmb_kind.setSelectedIndex(0);
			chk_low.setSelected(false);
			search();
		});
		List<Component> filters = new ArrayList<>();
		if (canChooseStore()) {
			cmb_store.addItem(new Choice<>(defaultStoreName(), storeId));
			filters.addAll(List.of(new JLabel("Cửa hàng:"), cmb_store));
			cmb_store.addActionListener(e -> search());
		}
		filters.addAll(List.of(new JLabel("Tìm:"), txt_search, new JLabel("Loại:"), cmb_kind, chk_low, btn_search,
				btn_refresh));
		add(Ui.titled("Lọc", Ui.row(filters.toArray(Component[]::new))), BorderLayout.NORTH);

		Ui.alignRight(table, 3, 4, 5, 6, 7, 8, 9);
		Ui.columnWidths(table, 110, 300, 110, 100, 100, 90, 80, 90, 80, 120);
		DefaultTableCellRenderer lowRenderer = new DefaultTableCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
					boolean hasFocus, int row, int column) {
				Component cell = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
				int modelRow = table.convertRowIndexToModel(row);
				boolean low = modelRow < levels.size() && levels.get(modelRow).low();
				if (!isSelected) {
					cell.setForeground(low ? new Color(200, 40, 40) : table.getForeground());
				}
				setHorizontalAlignment(column >= 3 ? RIGHT : LEFT);
				return cell;
			}
		};
		for (int i = 0; i < model.getColumnCount(); i++) {
			table.getColumnModel().getColumn(i).setCellRenderer(lowRenderer);
		}
		table.getSelectionModel().addListSelectionListener(e -> updateActions());
		btn_previous.addActionListener(e -> load(page - 1));
		btn_next.addActionListener(e -> load(page + 1));
		btn_min.addActionListener(e -> setMinQuantity());
		btn_card.addActionListener(e -> openStockCard());
		btn_excel.addActionListener(e -> exportExcel());
		btn_min.setToolTipText("Khi tồn bán được cộng hàng đang về không quá mức này, sản phẩm xuất hiện trong gợi ý đặt hàng");

		JPanel paging = new JPanel(new BorderLayout());
		paging.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		List<Component> actions = new ArrayList<>();
		if (ClientContext.can(Permission.STOCK_LEVEL_EDIT)) {
			actions.add(btn_min);
		}
		actions.addAll(List.of(btn_card, btn_excel));
		paging.add(Ui.row(actions.toArray(Component[]::new)), BorderLayout.EAST);
		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(table), BorderLayout.CENTER);
		list.add(paging, BorderLayout.SOUTH);
		add(Ui.titled("Tồn kho (đỏ: dưới tồn tối thiểu)", list), BorderLayout.CENTER);

		loadStores();
		load(0);
	}

	/** Xem tồn kho được ở hơn một cửa hàng. */
	static boolean canChooseStore() {
		return ClientContext.storesWith(Permission.STOCK_VIEW).size() > 1;
	}

	static boolean canView(String storeId) {
		return ClientContext.canAt(Permission.STOCK_VIEW, storeId);
	}

	/** Cửa hàng xem mặc định: cửa hàng gốc nếu có quyền xem ở đó, không thì cửa hàng đầu tiên có quyền. */
	static String defaultStoreId() {
		String home = ClientContext.homeStoreId();
		Set<String> stores = ClientContext.storesWith(Permission.STOCK_VIEW);
		return home == null || stores.isEmpty() || stores.contains(home) ? home : stores.iterator().next();
	}

	static String defaultStoreName() {
		String store = defaultStoreId();
		return store != null && store.equals(ClientContext.homeStoreId())
				? Ui.text(ClientContext.employee().storeName())
				: Ui.text(store);
	}

	/** Cửa hàng gốc của nhân viên (nơi được sửa tồn tối thiểu). */
	static String myStoreId() {
		return ClientContext.homeStoreId();
	}

	private String storeIdOfFirstChoice() {
		return cmb_store.getItemCount() == 0 ? null : cmb_store.getItemAt(0).value();
	}

	private void loadStores() {
		if (!canChooseStore()) {
			return;
		}
		Background.run(api::stores, stores -> {
			for (StoreDto store : stores) {
				if (!store.storeId().equals(storeIdOfFirstChoice()) && canView(store.storeId())) {
					cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
				}
			}
		}, error -> Toasts.error("Không tải được danh sách cửa hàng: ", error));
	}

	private void search() {
		if (canChooseStore()) {
			String selected = Choice.selected(cmb_store);
			storeId = selected == null ? defaultStoreId() : selected;
		}
		String text = txt_search.getText().trim();
		search = text.isEmpty() ? null : text;
		kind = Ui.selected(cmb_kind);
		lowOnly = chk_low.isSelected();
		load(0);
	}

	private void load(int newPage) {
		String store = storeId;
		String q = search;
		ProductKind k = kind;
		boolean low = lowOnly;
		guard.run(() -> api.stockLevels(store, q, k, low, Math.max(0, newPage), PAGE_SIZE), this::render,
				"Không tải được tồn kho: ");
	}

	private void render(PageResponse<StockLevelDto> result) {
		levels = result.content();
		page = result.page();
		totalPages = result.totalPages();
		model.setRowCount(0);
		for (StockLevelDto level : levels) {
			model.addRow(new Object[] { level.productId(), level.productName(), Ui.label(level.kind()),
					Money.vnd(level.price()), Money.vnd(level.costPrice()), level.onHand(),
					level.damaged() == 0 ? "" : level.damaged(), level.minQuantity() == 0 ? "" : level.minQuantity(),
					level.onOrder() == 0 ? "" : level.onOrder(), Money.vnd(level.costPrice() * level.onHand()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		updateActions();
	}

	private StockLevelDto selected() {
		int row = table.getSelectedRow();
		return row < 0 ? null : levels.get(table.convertRowIndexToModel(row));
	}

	private void updateActions() {
		if (guard.isBusy()) {
			return;
		}
		StockLevelDto level = selected();
		btn_min.setEnabled(level != null && level.storeId().equals(myStoreId()));
		btn_card.setEnabled(level != null);
	}

	private void setMinQuantity() {
		StockLevelDto level = selected();
		if (level == null) {
			return;
		}
		String input = JOptionPane.showInputDialog(this,
				"Tồn tối thiểu của " + level.productId() + " - " + level.productName() + " (0: không theo dõi):",
				level.minQuantity());
		if (input == null) {
			return;
		}
		int min;
		try {
			min = Integer.parseInt(input.trim());
		} catch (NumberFormatException e) {
			Toasts.warning("Tồn tối thiểu phải là số nguyên");
			return;
		}
		guard.run(() -> api.setMinQuantity(level.productId(), min), updated -> {
			Toasts.success("Đã đặt tồn tối thiểu " + updated.minQuantity() + " cho " + updated.productId());
			load(page);
		}, "Không đặt được tồn tối thiểu: ");
	}

	private void openStockCard() {
		StockLevelDto level = selected();
		if (level == null) {
			return;
		}
		JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this),
				"Thẻ kho " + level.productId() + " - " + level.productName(), Dialog.ModalityType.MODELESS);
		dialog.setContentPane(new StockCard_GUI(level.storeId(), level.productId()));
		dialog.setSize(1200, 650);
		dialog.setLocationRelativeTo(this);
		dialog.setVisible(true);
	}

	private void exportExcel() {
		Path file = ExcelChooser.chooseSaveFile(this, "TonKho.xlsx");
		if (file == null) {
			return;
		}
		String store = storeId;
		String q = search;
		ProductKind k = kind;
		boolean low = lowOnly;
		guard.run(() -> {
			List<StockLevelDto> all = api.allStockLevels(store, q, k, low);
			List<List<Object>> rows = new ArrayList<>();
			for (StockLevelDto level : all) {
				rows.add(Arrays.asList(level.productId(), level.productName(), Ui.label(level.kind()), level.price(),
						level.costPrice(), level.onHand(), level.damaged(), level.minQuantity(), level.onOrder(),
						level.costPrice() * level.onHand(), level.low() ? "Cần nhập" : ""));
			}
			new ExcelTable("Tồn kho cửa hàng " + store,
					List.of("Mã sản phẩm", "Tên sản phẩm", "Loại", "Giá bán", "Giá vốn", "Tồn bán được", "Hàng lỗi",
							"Tồn tối thiểu", "Đang về", "Giá trị tồn", "Ghi chú"),
					rows).writeTo(file, LocalDateTime.now());
			return all.size();
		}, count -> Toasts.success("Đã xuất " + count + " sản phẩm ra " + file.getFileName()),
				"Không thể xuất file Excel: ");
	}
}
