package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Component;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.api.StockMovementQuery;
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
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.StockBucket;
import com.toedter.calendar.JDateChooser;

/**
 * Thẻ kho (mọi phát sinh nhập/xuất kèm chứng từ và tồn sau phát sinh) và báo cáo nhập - xuất - tồn theo kỳ của
 * một cửa hàng.
 */
public final class StockCard_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int PAGE_SIZE = 100;

	private final transient OmegaBookApi api = ClientContext.api();
	private final transient Map<String, String> storeNames = new HashMap<>();

	// Thẻ kho
	private final JComboBox<Choice<String>> cmb_cardStore = new JComboBox<>();
	private final JTextField txt_product = new JTextField(12);
	private final JComboBox<MovementType> cmb_type = Ui.enumCombo(true, MovementType.values());
	private final JComboBox<StockBucket> cmb_bucket = Ui.enumCombo(true, StockBucket.values());
	private final JTextField txt_reference = new JTextField(12);
	private final JDateChooser date_from = Ui.dateChooser();
	private final JDateChooser date_to = Ui.dateChooser();
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JButton btn_cardExcel = Ui.button("Xuất Excel", "excel.svg");
	private final DefaultTableModel cardModel = Ui.readOnlyModel("Thời gian", "Cửa hàng", "Mã sản phẩm",
			"Tên sản phẩm", "Nghiệp vụ", "Kho", "Nhập/xuất", "Tồn sau", "Giá vốn", "Chứng từ", "Nhân viên", "Ghi chú");
	private final JTable cardTable = Ui.table(cardModel);

	// Nhập - xuất - tồn
	private final JComboBox<Choice<String>> cmb_reportStore = new JComboBox<>();
	private final JComboBox<StockBucket> cmb_reportBucket = Ui.enumCombo(false, StockBucket.values());
	private final JDateChooser date_reportFrom = Ui.dateChooser();
	private final JDateChooser date_reportTo = Ui.dateChooser();
	private final JButton btn_report = Ui.button("Xem báo cáo", "filter.svg");
	private final JButton btn_reportExcel = Ui.button("Xuất Excel", "excel.svg");
	private final JLabel lbl_reportTotal = Ui.bold("");
	private final DefaultTableModel reportModel = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Tồn đầu kỳ",
			"Nhập trong kỳ", "Xuất trong kỳ", "Tồn cuối kỳ", "Giá vốn", "Giá trị tồn cuối");
	private final JTable reportTable = Ui.table(reportModel);

	private final transient BusyGuard guard = new BusyGuard(this, btn_search, btn_previous, btn_next, btn_cardExcel,
			btn_report, btn_reportExcel);

	private transient StockMovementQuery query;
	private int page;
	private int totalPages;
	private transient List<StockSummaryDto> report = List.of();
	private transient ReportQuery reportQuery;

	private record ReportQuery(String storeId, StockBucket bucket, LocalDate from, LocalDate to) {
	}

	/** Thẻ kho của cửa hàng mình; {@code productId} để lọc sẵn một sản phẩm ({@code null}: mọi sản phẩm). */
	public StockCard_GUI(String productId) {
		this(null, productId);
	}

	public StockCard_GUI(String storeId, String productId) {
		setLayout(new BorderLayout());
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		String myStore = StockLevel_GUI.defaultStoreId();
		String initialStore = storeId == null ? myStore : storeId;
		storeNames.put(myStore, StockLevel_GUI.defaultStoreName());
		boolean chooseStore = StockLevel_GUI.canChooseStore();
		if (chooseStore) {
			cmb_cardStore.addItem(Choice.all("Tất cả cửa hàng"));
		}
		cmb_cardStore.addItem(new Choice<>(storeNames.get(myStore), myStore));
		cmb_reportStore.addItem(new Choice<>(storeNames.get(myStore), myStore));
		txt_product.setText(productId == null ? "" : productId);

		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Thẻ kho", cardTab(chooseStore));
		tabs.addTab("Nhập - xuất - tồn", reportTab(chooseStore));
		add(tabs, BorderLayout.CENTER);

		LocalDate today = LocalDate.now();
		date_reportFrom.setDate(toDate(today.withDayOfMonth(1)));
		date_reportTo.setDate(toDate(today));
		Background.run(api::stores, stores -> {
			for (StoreDto store : stores) {
				storeNames.put(store.storeId(), store.name());
				if (chooseStore && !store.storeId().equals(myStore) && StockLevel_GUI.canView(store.storeId())) {
					cmb_cardStore.addItem(new Choice<>(store.name(), store.storeId()));
					cmb_reportStore.addItem(new Choice<>(store.name(), store.storeId()));
				}
			}
			Choice.select(cmb_cardStore, initialStore);
			Choice.select(cmb_reportStore, initialStore);
			searchCard();
		}, error -> {
			Toasts.error("Không tải được danh sách cửa hàng: ", error);
			searchCard();
		});
	}

	private JPanel cardTab(boolean chooseStore) {
		txt_product.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm");
		txt_reference.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã chứng từ");
		txt_product.addActionListener(e -> searchCard());
		txt_reference.addActionListener(e -> searchCard());
		btn_search.addActionListener(e -> searchCard());
		btn_previous.addActionListener(e -> loadCard(page - 1));
		btn_next.addActionListener(e -> loadCard(page + 1));
		btn_cardExcel.addActionListener(e -> exportCard());
		List<Component> filters = new ArrayList<>();
		if (chooseStore) {
			filters.addAll(List.of(new JLabel("Cửa hàng:"), cmb_cardStore));
		}
		filters.addAll(List.of(new JLabel("Sản phẩm:"), txt_product, new JLabel("Nghiệp vụ:"), cmb_type,
				new JLabel("Kho:"), cmb_bucket, txt_reference, new JLabel("Từ:"), date_from, new JLabel("Đến:"),
				date_to, btn_search));
		Ui.alignRight(cardTable, 6, 7, 8);
		Ui.columnWidths(cardTable, 130, 130, 100, 220, 140, 110, 80, 70, 100, 150, 140, 200);
		JPanel paging = new JPanel(new BorderLayout());
		paging.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		paging.add(Ui.row(btn_cardExcel), BorderLayout.EAST);
		JPanel panel = new JPanel(new BorderLayout(0, 6));
		panel.add(Ui.row(filters.toArray(Component[]::new)), BorderLayout.NORTH);
		panel.add(new JScrollPane(cardTable), BorderLayout.CENTER);
		panel.add(paging, BorderLayout.SOUTH);
		return panel;
	}

	private JPanel reportTab(boolean chooseStore) {
		btn_report.addActionListener(e -> loadReport());
		btn_reportExcel.addActionListener(e -> exportReport());
		List<Component> filters = new ArrayList<>();
		if (chooseStore) {
			filters.addAll(List.of(new JLabel("Cửa hàng:"), cmb_reportStore));
		}
		filters.addAll(List.of(new JLabel("Kho:"), cmb_reportBucket, new JLabel("Từ ngày:"), date_reportFrom,
				new JLabel("Đến ngày:"), date_reportTo, btn_report));
		Ui.alignRight(reportTable, 2, 3, 4, 5, 6, 7);
		Ui.columnWidths(reportTable, 110, 320, 90, 100, 100, 90, 110, 130);
		JPanel footer = new JPanel(new BorderLayout());
		footer.add(Ui.row(lbl_reportTotal), BorderLayout.WEST);
		footer.add(Ui.row(btn_reportExcel), BorderLayout.EAST);
		JPanel panel = new JPanel(new BorderLayout(0, 6));
		panel.add(Ui.row(filters.toArray(Component[]::new)), BorderLayout.NORTH);
		panel.add(new JScrollPane(reportTable), BorderLayout.CENTER);
		panel.add(footer, BorderLayout.SOUTH);
		return panel;
	}

	private static Date toDate(LocalDate date) {
		return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private static String blankToNull(String text) {
		String trimmed = text.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	private void searchCard() {
		LocalDate from = Ui.localDate(date_from);
		LocalDate to = Ui.localDate(date_to);
		if (from != null && to != null && from.isAfter(to)) {
			Toasts.warning("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			return;
		}
		query = new StockMovementQuery(Choice.selected(cmb_cardStore), blankToNull(txt_product.getText()),
				Ui.selected(cmb_type), Ui.selected(cmb_bucket), blankToNull(txt_reference.getText()), from, to);
		loadCard(0);
	}

	private void loadCard(int newPage) {
		StockMovementQuery current = query;
		guard.run(() -> api.stockMovements(current, Math.max(0, newPage), PAGE_SIZE), this::renderCard,
				"Không tải được thẻ kho: ");
	}

	private void renderCard(PageResponse<StockMovementDto> result) {
		page = result.page();
		totalPages = result.totalPages();
		cardModel.setRowCount(0);
		for (StockMovementDto movement : result.content()) {
			cardModel.addRow(new Object[] { Ui.format(movement.createdAt()),
					storeNames.getOrDefault(movement.storeId(), movement.storeId()), movement.productId(),
					movement.productName(), Ui.label(movement.type()), Ui.label(movement.bucket()),
					movement.quantity() > 0 ? "+" + movement.quantity() : movement.quantity(), movement.balanceAfter(),
					Money.vnd(movement.unitCost()), Ui.text(movement.referenceId()), Ui.text(movement.employeeName()),
					Ui.text(movement.note()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
	}

	private void exportCard() {
		Path file = ExcelChooser.chooseSaveFile(this, "TheKho.xlsx");
		if (file == null) {
			return;
		}
		StockMovementQuery current = query;
		guard.run(() -> {
			List<StockMovementDto> all = api.allStockMovements(current);
			List<List<Object>> rows = new ArrayList<>();
			for (StockMovementDto m : all) {
				rows.add(Arrays.asList(m.createdAt(), storeNames.getOrDefault(m.storeId(), m.storeId()), m.productId(),
						m.productName(), Ui.label(m.type()), Ui.label(m.bucket()), m.quantity(), m.balanceAfter(),
						m.unitCost(), Ui.text(m.referenceId()), Ui.text(m.employeeName()), Ui.text(m.note())));
			}
			new ExcelTable("Thẻ kho",
					List.of("Thời gian", "Cửa hàng", "Mã sản phẩm", "Tên sản phẩm", "Nghiệp vụ", "Kho", "Nhập/xuất",
							"Tồn sau", "Giá vốn", "Chứng từ", "Nhân viên", "Ghi chú"),
					rows).writeTo(file, LocalDateTime.now());
			return all.size();
		}, count -> Toasts.success("Đã xuất " + count + " dòng ra " + file.getFileName()),
				"Không thể xuất file Excel: ");
	}

	private void loadReport() {
		LocalDate from = Ui.localDate(date_reportFrom);
		LocalDate to = Ui.localDate(date_reportTo);
		if (from == null || to == null) {
			Toasts.warning("Chọn khoảng ngày báo cáo");
			return;
		}
		if (from.isAfter(to)) {
			Toasts.warning("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			return;
		}
		ReportQuery current = new ReportQuery(Choice.selected(cmb_reportStore), Ui.selected(cmb_reportBucket), from,
				to);
		guard.run(() -> api.stockSummary(current.storeId(), current.bucket(), current.from(), current.to()), rows -> {
			reportQuery = current;
			renderReport(rows);
			if (rows.isEmpty()) {
				Toasts.info("Không có phát sinh hay tồn kho trong kỳ");
			}
		}, "Không tải được báo cáo: ");
	}

	private void renderReport(List<StockSummaryDto> rows) {
		report = rows;
		reportModel.setRowCount(0);
		int received = 0;
		int issued = 0;
		int closing = 0;
		double value = 0;
		for (StockSummaryDto row : rows) {
			reportModel.addRow(new Object[] { row.productId(), row.productName(), row.opening(), row.received(),
					row.issued(), row.closing(), Money.vnd(row.costPrice()), Money.vnd(row.closingValue()) });
			received += row.received();
			issued += row.issued();
			closing += row.closing();
			value += row.closingValue();
		}
		lbl_reportTotal.setText(rows.isEmpty() ? ""
				: rows.size() + " sản phẩm · nhập " + received + " · xuất " + issued + " · tồn cuối " + closing
						+ " · giá trị " + Money.vnd(value));
	}

	private void exportReport() {
		if (reportQuery == null) {
			Toasts.info("Bấm \"Xem báo cáo\" trước khi xuất");
			return;
		}
		Path file = ExcelChooser.chooseSaveFile(this, "NhapXuatTon.xlsx");
		if (file == null) {
			return;
		}
		List<StockSummaryDto> rows = report;
		ReportQuery current = reportQuery;
		guard.run(() -> {
			List<List<Object>> data = new ArrayList<>();
			for (StockSummaryDto row : rows) {
				data.add(Arrays.asList(row.productId(), row.productName(), row.opening(), row.received(), row.issued(),
						row.closing(), row.costPrice(), row.closingValue()));
			}
			String store = current.storeId() == null ? "" : storeNames.getOrDefault(current.storeId(), current.storeId());
			new ExcelTable("Nhập - xuất - tồn " + store + " từ " + Ui.format(current.from()) + " đến "
					+ Ui.format(current.to()) + " (" + Ui.label(current.bucket()) + ")",
					List.of("Mã sản phẩm", "Tên sản phẩm", "Tồn đầu kỳ", "Nhập trong kỳ", "Xuất trong kỳ",
							"Tồn cuối kỳ", "Giá vốn", "Giá trị tồn cuối"),
					data).writeTo(file, LocalDateTime.now());
			return data.size();
		}, count -> Toasts.success("Đã xuất " + count + " sản phẩm ra " + file.getFileName()),
				"Không thể xuất file Excel: ");
	}
}
