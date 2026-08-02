package ui;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SortOrder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.HorizontalBarChart;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.report.ReportTable;
import com.omegabook.client.report.ReportTable.Column;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.report.ProductReportDto;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SlowMoverRow;
import com.omegabook.common.dto.report.SlowMoversDto;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Thống kê hàng hoá: bảng sản phẩm bán trong kỳ (lọc thêm trên máy theo loại, thể loại sách, loại văn phòng phẩm, nhà
 * xuất bản, thương hiệu), số liệu theo nhóm với biểu đồ thanh ngang, và hàng chậm bán (còn tồn, không bán trong N
 * ngày).
 */
public final class ProductReport_GUI extends ReportScreen<ProductReportDto> {

	private static final long serialVersionUID = 1L;
	private static final String UNKNOWN = "Không rõ";
	private static final int[] SLOW_DAYS = { 30, 60, 90, 180, 365 };
	private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

	/** Cách gộp nhóm. Thể loại, nhà xuất bản chỉ có ở sách; loại, thương hiệu chỉ có ở văn phòng phẩm. */
	private enum Grouping {
		BOOK_CATEGORY("Thể loại sách", ProductKind.BOOK), PUBLISHER("Nhà xuất bản", ProductKind.BOOK),
		STATIONERY_TYPE("Loại văn phòng phẩm", ProductKind.STATIONERY),
		BRAND("Thương hiệu", ProductKind.STATIONERY);

		private final String displayName;
		private final ProductKind kind;

		Grouping(String displayName, ProductKind kind) {
			this.displayName = displayName;
			this.kind = kind;
		}

		/** Tên hiển thị (combo, Excel): enum riêng của màn hình nên Ui.label dùng toString. */
		@Override
		public String toString() {
			return displayName;
		}

		/** Khoá gộp nhóm và tên hiển thị của một dòng. */
		String[] key(ProductSalesRow row) {
			return switch (this) {
			case BOOK_CATEGORY -> enumKey(row.bookCategory());
			case STATIONERY_TYPE -> enumKey(row.stationeryType());
			case PUBLISHER -> textKey(row.publisher());
			case BRAND -> textKey(row.brandName());
			};
		}

		private static String[] enumKey(Enum<?> value) {
			return value == null ? new String[] { "", UNKNOWN } : new String[] { value.name(), Ui.label(value) };
		}

		private static String[] textKey(String value) {
			String display = tidy(value);
			return display.isEmpty() ? new String[] { "", UNKNOWN } : new String[] { normalize(value), display };
		}
	}

	/** Chỉ số dùng để vẽ, sắp xếp các nhóm. */
	private enum Measure {
		NET_REVENUE("Doanh thu thuần", GroupRow::netRevenue, true),
		NET_QUANTITY("Số lượng thực bán", row -> row.netQuantity(), false),
		GROSS_PROFIT("Lợi nhuận gộp", row -> row.grossProfit() == null ? 0 : row.grossProfit(), true);

		private final String displayName;
		private final ToDoubleFunction<GroupRow> value;
		private final boolean money;

		Measure(String displayName, ToDoubleFunction<GroupRow> value, boolean money) {
			this.displayName = displayName;
			this.value = value;
			this.money = money;
		}

		@Override
		public String toString() {
			return displayName;
		}

		String format(double amount) {
			return money ? ReportFormat.money(amount) : ReportFormat.number(Math.round(amount));
		}
	}

	/** Số liệu một nhóm (hoặc dòng tổng). */
	private record GroupRow(String label, int products, int soldQuantity, int returnedQuantity, double netSalesAmount,
			double netRevenue, Double costedRevenue, Double cost, Double grossProfit, Double share) {

		int netQuantity() {
			return soldQuantity - returnedQuantity;
		}

		Double grossMargin() {
			return grossProfit == null || costedRevenue == null || costedRevenue == 0 ? null
					: grossProfit * 100 / costedRevenue;
		}
	}

	// ---------------------------------------------------------------- bán hàng

	private final JTabbedPane tabs = new JTabbedPane();
	private final JTabbedPane salesTabs = new JTabbedPane();
	private final JTextField txt_search = new JTextField(14);
	private final JComboBox<ProductKind> cmb_kind = Ui.enumCombo(true, ProductKind.values());
	private final JComboBox<BookCategory> cmb_category = Ui.enumCombo(true, BookCategory.values());
	private final JComboBox<StationeryType> cmb_stationeryType = Ui.enumCombo(true, StationeryType.values());
	private final JComboBox<Choice<String>> cmb_publisher = new JComboBox<>();
	private final JComboBox<Choice<String>> cmb_brand = new JComboBox<>();
	private final JButton btn_clearFilters = Ui.button("Bỏ lọc", "clear.svg");
	private final JLabel lbl_salesTotals = new JLabel(" ");
	private final JComboBox<Grouping> cmb_grouping = Ui.enumCombo(false, Grouping.values());
	private final JComboBox<Measure> cmb_measure = new JComboBox<>();
	private final HorizontalBarChart groupChart = new HorizontalBarChart();
	private final JLabel lbl_groupNote = new JLabel(" ");

	private final ReportTable<ProductSalesRow> productTable = new ReportTable<ProductSalesRow>(true,
			Column.<ProductSalesRow>text("Mã sản phẩm", ProductSalesRow::productId, 110),
			Column.<ProductSalesRow>text("Tên sản phẩm", ProductSalesRow::name, 260),
			Column.<ProductSalesRow>text("Loại", ProductSalesRow::kind, 110),
			Column.<ProductSalesRow>text("Nhóm", ProductReport_GUI::groupName, 160),
			Column.<ProductSalesRow>text("Nhà xuất bản / thương hiệu", ProductReport_GUI::makerName, 170),
			Column.<ProductSalesRow>integer("SL bán", ProductSalesRow::soldQuantity),
			Column.<ProductSalesRow>integer("SL trả", ProductSalesRow::returnedQuantity),
			Column.<ProductSalesRow>integer("SL thực bán", ProductSalesRow::netQuantity).withWidth(90),
			Column.<ProductSalesRow>money("Doanh thu thuần", ProductSalesRow::netRevenue),
			Column.<ProductSalesRow>money("Giá bán TB (gồm VAT)", ProductSalesRow::averagePrice).withWidth(140),
			Column.<ProductSalesRow>money("Giá vốn", ProductSalesRow::cost).profitOnly().whenEmpty("Chưa có"),
			Column.<ProductSalesRow>money("Lợi nhuận gộp", ProductSalesRow::grossProfit).profitOnly()
					.whenEmpty("Chưa có"),
			Column.<ProductSalesRow>percent("% lợi nhuận gộp", ProductSalesRow::grossMargin).withWidth(110)
					.profitOnly(),
			Column.<ProductSalesRow>integer("Tồn hiện tại", ProductSalesRow::onHand).withWidth(90))
			.defaultSort("SL thực bán", SortOrder.DESCENDING);

	private final ReportTable<GroupRow> groupTable = new ReportTable<GroupRow>(false,
			Column.<GroupRow>text("Nhóm", GroupRow::label, 220),
			Column.<GroupRow>integer("Số sản phẩm", GroupRow::products).withWidth(100),
			Column.<GroupRow>integer("SL bán", GroupRow::soldQuantity),
			Column.<GroupRow>integer("SL trả", GroupRow::returnedQuantity),
			Column.<GroupRow>integer("SL thực bán", GroupRow::netQuantity).withWidth(90),
			Column.<GroupRow>money("Doanh số thuần (gồm VAT)", GroupRow::netSalesAmount).withWidth(170),
			Column.<GroupRow>money("Doanh thu thuần", GroupRow::netRevenue),
			Column.<GroupRow>percent("Tỉ trọng doanh thu", GroupRow::share).withWidth(130),
			Column.<GroupRow>money("Giá vốn", GroupRow::cost).profitOnly(),
			Column.<GroupRow>money("Lợi nhuận gộp", GroupRow::grossProfit).profitOnly(),
			Column.<GroupRow>percent("% lợi nhuận gộp", GroupRow::grossMargin).withWidth(110).profitOnly());

	/** Đang nạp lại danh sách lọc: không lọc lại bảng ở mỗi thay đổi. */
	private boolean adjustingFilters;

	// ---------------------------------------------------------------- hàng chậm bán

	private final JComboBox<Choice<Integer>> cmb_days = new JComboBox<>();
	private final JLabel lbl_slowStatus = new JLabel(" ");
	private final JLabel lbl_slowTotals = new JLabel(" ");
	private final JPanel slowTab = new JPanel(new BorderLayout(0, 6));
	private final ReportTable<SlowMoverRow> slowTable = new ReportTable<SlowMoverRow>(true,
			Column.<SlowMoverRow>text("Cửa hàng", SlowMoverRow::storeName, 160),
			Column.<SlowMoverRow>text("Mã sản phẩm", SlowMoverRow::productId, 110),
			Column.<SlowMoverRow>text("Tên sản phẩm", SlowMoverRow::name, 260),
			Column.<SlowMoverRow>text("Loại", SlowMoverRow::kind, 110),
			Column.<SlowMoverRow>integer("Tồn", SlowMoverRow::onHand),
			Column.<SlowMoverRow>dateTime("Bán gần nhất", SlowMoverRow::lastSoldAt).withWidth(140)
					.whenEmpty("Chưa bán"),
			Column.<SlowMoverRow>dateTime("Nhập gần nhất", SlowMoverRow::lastReceivedAt).withWidth(140)
					.whenEmpty("Không rõ"),
			Column.<SlowMoverRow>money("Giá trị tồn (giá vốn)", SlowMoverRow::stockValue).withWidth(150)
					.profitOnly())
			.defaultSort("Bán gần nhất", SortOrder.ASCENDING);

	private int slowRequest;
	private boolean slowStale = true;
	private transient SlowMoversDto slowData;

	public ProductReport_GUI() {
		super(false);
		tabs.addTab("Bán hàng", salesPanel());
		tabs.addTab("Hàng chậm bán", slowPanel());
		tabs.addChangeListener(e -> {
			if (slowSelected() && slowStale) {
				loadSlow();
			}
			updateExportAvailability();
		});
		start(tabs);
	}

	private JPanel salesPanel() {
		cmb_publisher.setPrototypeDisplayValue(new Choice<>("Nhà xuất bản Kim Đồng", null));
		cmb_brand.setPrototypeDisplayValue(new Choice<>("Thiên Long Group", null));
		resetChoices(cmb_publisher, "Tất cả nhà xuất bản", List.of());
		resetChoices(cmb_brand, "Tất cả thương hiệu", List.of());
		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hoặc tên sản phẩm");
		txt_search.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				applyFilters();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				applyFilters();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				applyFilters();
			}
		});
		cmb_kind.addActionListener(e -> {
			updateKindFilters();
			applyFilters();
		});
		for (JComboBox<?> combo : List.of(cmb_category, cmb_stationeryType, cmb_publisher, cmb_brand)) {
			combo.addActionListener(e -> applyFilters());
		}
		btn_clearFilters.addActionListener(e -> clearFilters());

		JPanel filters = Ui.row(new JLabel("Tìm:"), txt_search, new JLabel("Loại:"), cmb_kind,
				new JLabel("Thể loại sách:"), cmb_category, new JLabel("Loại VPP:"), cmb_stationeryType,
				new JLabel("NXB:"), cmb_publisher, new JLabel("Thương hiệu:"), cmb_brand, btn_clearFilters);

		for (Measure measure : Measure.values()) {
			cmb_measure.addItem(measure);
		}
		@SuppressWarnings({ "unchecked", "rawtypes" })
		javax.swing.ListCellRenderer<? super Measure> renderer = (javax.swing.ListCellRenderer) Ui.enumRenderer();
		cmb_measure.setRenderer(renderer);
		cmb_grouping.addActionListener(e -> renderGroups());
		cmb_measure.addActionListener(e -> renderGroups());
		lbl_groupNote.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");

		JPanel groupTop = new JPanel(new BorderLayout());
		groupTop.add(Ui.row(new JLabel("Nhóm theo:"), cmb_grouping, new JLabel("Sắp xếp theo:"), cmb_measure),
				BorderLayout.WEST);
		groupTop.add(lbl_groupNote, BorderLayout.SOUTH);
		JScrollPane chartScroll = new JScrollPane(groupChart);
		chartScroll.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
		JSplitPane groupSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartScroll, groupTable.component());
		groupSplit.setResizeWeight(0.5);
		groupSplit.setDividerLocation(300);
		JPanel groupPanel = new JPanel(new BorderLayout(0, 6));
		groupPanel.add(groupTop, BorderLayout.NORTH);
		groupPanel.add(groupSplit, BorderLayout.CENTER);

		salesTabs.addTab("Theo sản phẩm", productTable.component());
		salesTabs.addTab("Theo nhóm", groupPanel);

		JPanel panel = new JPanel(new BorderLayout(0, 6));
		panel.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		panel.add(filters, BorderLayout.NORTH);
		panel.add(salesTabs, BorderLayout.CENTER);
		panel.add(lbl_salesTotals, BorderLayout.SOUTH);
		return panel;
	}

	private JPanel slowPanel() {
		for (int days : SLOW_DAYS) {
			cmb_days.addItem(new Choice<>(days + " ngày", days));
		}
		Choice.select(cmb_days, 90);
		cmb_days.addActionListener(e -> loadSlow());
		JLabel note = new JLabel("Sản phẩm còn tồn tại cửa hàng, không bán và không nhập thêm trong số ngày đã chọn"
				+ " (không phụ thuộc kỳ thống kê ở trên).");
		note.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		JPanel top = new JPanel(new BorderLayout(0, 2));
		top.add(Ui.row(new JLabel("Không bán trong:"), cmb_days, lbl_slowStatus), BorderLayout.NORTH);
		top.add(note, BorderLayout.SOUTH);
		slowTab.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		slowTab.add(top, BorderLayout.NORTH);
		slowTab.add(slowTable.component(), BorderLayout.CENTER);
		slowTab.add(lbl_slowTotals, BorderLayout.SOUTH);
		return slowTab;
	}

	@Override
	protected String reportTitle() {
		return "Thống kê hàng hoá";
	}

	@Override
	protected String fileName() {
		return "ThongKeHangHoa";
	}

	/** Bộ lọc đổi (hoặc Làm mới): tải lại bán hàng; hàng chậm bán tải lại ngay nếu đang xem, không thì khi mở thẻ. */
	@Override
	protected void reload() {
		super.reload();
		slowStale = true;
		if (slowSelected()) {
			loadSlow();
		}
	}

	@Override
	protected ProductReportDto fetch(ReportFilter filter) {
		return api.productReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(ProductReportDto data) {
		return data.header();
	}

	@Override
	protected void clearContent() {
		productTable.clear();
		groupTable.clear();
		groupChart.setBars(List.of());
		lbl_salesTotals.setText(" ");
		lbl_groupNote.setText(" ");
	}

	@Override
	protected void render(ProductReportDto data, ReportFilter filter) {
		boolean profit = data.header().profitVisible();
		adjustingFilters = true;
		try {
			resetChoices(cmb_publisher, "Tất cả nhà xuất bản", data.rows().stream()
					.filter(row -> row.kind() == ProductKind.BOOK).map(ProductSalesRow::publisher).toList());
			resetChoices(cmb_brand, "Tất cả thương hiệu", data.rows().stream()
					.filter(row -> row.kind() == ProductKind.STATIONERY).map(ProductSalesRow::brandName).toList());
			Measure measure = Ui.selected(cmb_measure);
			cmb_measure.removeAllItems();
			for (Measure item : Measure.values()) {
				if (profit || item != Measure.GROSS_PROFIT) {
					cmb_measure.addItem(item);
				}
			}
			cmb_measure.setSelectedItem(measure != null && (profit || measure != Measure.GROSS_PROFIT) ? measure
					: Measure.NET_REVENUE);
		} finally {
			adjustingFilters = false;
		}
		showFiltered(data, profit);
	}

	// ---------------------------------------------------------------- lọc trên máy

	private void applyFilters() {
		ProductReportDto current = data();
		if (adjustingFilters || current == null) {
			return;
		}
		showFiltered(current, current.header().profitVisible());
	}

	private void showFiltered(ProductReportDto data, boolean profit) {
		List<ProductSalesRow> rows = data.rows().stream().filter(this::matches).toList();
		productTable.show(rows, null, profit);
		lbl_salesTotals.setText(totalsText(rows, data.rows().size(), profit));
		renderGroups(rows, rows.size() != data.rows().size(), profit);
	}

	private boolean matches(ProductSalesRow row) {
		String search = txt_search.getText().trim().toLowerCase(Locale.ROOT);
		ProductKind kind = Ui.selected(cmb_kind);
		BookCategory category = Ui.selected(cmb_category);
		StationeryType type = Ui.selected(cmb_stationeryType);
		String publisher = Choice.selected(cmb_publisher);
		String brand = Choice.selected(cmb_brand);
		return (search.isEmpty() || contains(row.productId(), search) || contains(row.name(), search))
				&& (kind == null || row.kind() == kind) && (category == null || row.bookCategory() == category)
				&& (type == null || row.stationeryType() == type)
				&& (publisher == null || row.kind() == ProductKind.BOOK && publisher.equals(normalize(row.publisher())))
				&& (brand == null
						|| row.kind() == ProductKind.STATIONERY && brand.equals(normalize(row.brandName())));
	}

	private static boolean contains(String value, String search) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(search);
	}

	/** Chọn loại sách thì khoá các ô lọc chỉ có ở văn phòng phẩm và ngược lại. */
	private void updateKindFilters() {
		ProductKind kind = Ui.selected(cmb_kind);
		boolean books = kind != ProductKind.STATIONERY;
		boolean stationery = kind != ProductKind.BOOK;
		boolean previous = adjustingFilters;
		adjustingFilters = true;
		try {
			if (!books) {
				cmb_category.setSelectedItem(null);
				cmb_publisher.setSelectedIndex(0);
			}
			if (!stationery) {
				cmb_stationeryType.setSelectedItem(null);
				cmb_brand.setSelectedIndex(0);
			}
		} finally {
			adjustingFilters = previous;
		}
		cmb_category.setEnabled(books);
		cmb_publisher.setEnabled(books);
		cmb_stationeryType.setEnabled(stationery);
		cmb_brand.setEnabled(stationery);
	}

	private void clearFilters() {
		adjustingFilters = true;
		try {
			txt_search.setText("");
			cmb_kind.setSelectedItem(null);
			updateKindFilters();
			cmb_category.setSelectedItem(null);
			cmb_stationeryType.setSelectedItem(null);
			cmb_publisher.setSelectedIndex(0);
			cmb_brand.setSelectedIndex(0);
		} finally {
			adjustingFilters = false;
		}
		applyFilters();
	}

	/** Nạp lại danh sách nhà xuất bản / thương hiệu theo số liệu mới, giữ lựa chọn nếu vẫn còn. */
	private static void resetChoices(JComboBox<Choice<String>> combo, String allLabel, List<String> names) {
		String selected = combo.getItemCount() == 0 ? null : Choice.selected(combo);
		Map<String, String> unique = new LinkedHashMap<>();
		for (String name : names) {
			String display = tidy(name);
			if (!display.isEmpty()) {
				unique.putIfAbsent(normalize(name), display);
			}
		}
		DefaultComboBoxModel<Choice<String>> model = new DefaultComboBoxModel<>();
		model.addElement(Choice.all(allLabel));
		unique.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER))
				.forEach(entry -> model.addElement(new Choice<>(entry.getValue(), entry.getKey())));
		combo.setModel(model);
		combo.setSelectedIndex(0);
		if (selected != null) {
			Choice.select(combo, selected);
		}
	}

	/** Bỏ khoảng trắng thừa: "  NXB   Trẻ " thành "NXB Trẻ". */
	private static String tidy(String value) {
		return value == null ? "" : value.trim().replaceAll("\\s+", " ");
	}

	/** Khoá so sánh tên nhà xuất bản, thương hiệu (chữ tự do): bỏ khoảng trắng thừa, không phân biệt hoa thường. */
	private static String normalize(String value) {
		return tidy(value).toLowerCase(Locale.ROOT);
	}

	private static String groupName(ProductSalesRow row) {
		Enum<?> group = row.kind() == ProductKind.STATIONERY ? row.stationeryType() : row.bookCategory();
		return group == null ? "" : Ui.label(group);
	}

	private static String makerName(ProductSalesRow row) {
		return tidy(row.kind() == ProductKind.STATIONERY ? row.brandName() : row.publisher());
	}

	private static String totalsText(List<ProductSalesRow> rows, int all, boolean profit) {
		long net = 0;
		double revenue = 0;
		double costed = 0;
		double grossProfit = 0;
		for (ProductSalesRow row : rows) {
			net += row.netQuantity();
			revenue += row.netRevenue();
			costed += row.costedRevenue() == null ? 0 : row.costedRevenue();
			grossProfit += row.grossProfit() == null ? 0 : row.grossProfit();
		}
		StringBuilder text = new StringBuilder();
		text.append(ReportFormat.number(rows.size())).append(" sản phẩm");
		if (rows.size() != all) {
			text.append(" (lọc từ ").append(ReportFormat.number(all)).append(")");
		}
		text.append("  ·  SL thực bán: ").append(ReportFormat.number(net));
		text.append("  ·  Doanh thu thuần: ").append(ReportFormat.money(revenue));
		if (profit) {
			text.append("  ·  Lợi nhuận gộp: ").append(ReportFormat.money(grossProfit));
			Double margin = ReportFormat.share(grossProfit, costed);
			if (margin != null) {
				text.append(" (").append(ReportFormat.percent(margin)).append(")");
			}
		}
		return text.toString();
	}

	// ---------------------------------------------------------------- theo nhóm

	private void renderGroups() {
		ProductReportDto current = data();
		if (adjustingFilters || current == null) {
			return;
		}
		List<ProductSalesRow> rows = current.rows().stream().filter(this::matches).toList();
		renderGroups(rows, rows.size() != current.rows().size(), current.header().profitVisible());
	}

	/** @param filtered đang lọc bớt sản phẩm */
	private void renderGroups(List<ProductSalesRow> rows, boolean filtered, boolean profit) {
		Grouping grouping = Ui.selected(cmb_grouping);
		Measure measure = Ui.selected(cmb_measure);
		if (grouping == null || measure == null) {
			return;
		}
		List<ProductSalesRow> members = rows.stream().filter(row -> row.kind() == grouping.kind).toList();
		double totalRevenue = members.stream().mapToDouble(ProductSalesRow::netRevenue).sum();
		Map<String, List<ProductSalesRow>> byKey = new LinkedHashMap<>();
		Map<String, String> names = new LinkedHashMap<>();
		for (ProductSalesRow row : members) {
			String[] key = grouping.key(row);
			byKey.computeIfAbsent(key[0], k -> new ArrayList<>()).add(row);
			names.putIfAbsent(key[0], key[1]);
		}
		List<GroupRow> groups = new ArrayList<>();
		byKey.forEach((key, list) -> groups.add(sum(names.get(key), list, totalRevenue, profit)));
		groups.sort(Comparator.comparingDouble((GroupRow row) -> measure.value.applyAsDouble(row)).reversed()
				.thenComparing(GroupRow::label, String.CASE_INSENSITIVE_ORDER));
		groupTable.show(groups, members.isEmpty() ? null : sum("Tổng", members, totalRevenue, profit), profit);
		groupChart.setEmptyText("Không có " + Ui.label(grouping.kind).toLowerCase() + " nào bán trong kỳ"
				+ (filtered ? " (theo bộ lọc)" : ""));
		groupChart.setBars(groups.stream().map(group -> {
			double value = measure.value.applyAsDouble(group);
			return new HorizontalBarChart.Bar(group.label(), value, measure.format(value),
					group.label() + ": " + measure.format(value) + " · " + ReportFormat.number(group.products())
							+ " sản phẩm");
		}).toList());
		lbl_groupNote.setText("Chỉ tính " + Ui.label(grouping.kind).toLowerCase()
				+ (grouping == Grouping.PUBLISHER ? "; tên nhà xuất bản gộp không phân biệt hoa thường, khoảng trắng"
						: "")
				+ (measure == Measure.GROSS_PROFIT ? "; lợi nhuận gộp chỉ tính phần doanh thu đã có giá vốn" : "")
				+ ".");
	}

	private static GroupRow sum(String label, List<ProductSalesRow> rows, double totalRevenue, boolean profit) {
		int sold = 0;
		int returned = 0;
		double netSales = 0;
		double revenue = 0;
		double costed = 0;
		double cost = 0;
		double grossProfit = 0;
		for (ProductSalesRow row : rows) {
			sold += row.soldQuantity();
			returned += row.returnedQuantity();
			netSales += row.netSalesAmount();
			revenue += row.netRevenue();
			costed += value(row, ProductSalesRow::costedRevenue);
			cost += value(row, ProductSalesRow::cost);
			grossProfit += value(row, ProductSalesRow::grossProfit);
		}
		long products = rows.stream().map(ProductSalesRow::productId).filter(Objects::nonNull).distinct().count();
		return new GroupRow(label, (int) products, sold, returned, netSales, revenue, profit ? costed : null,
				profit ? cost : null, profit ? grossProfit : null, ReportFormat.share(revenue, totalRevenue));
	}

	private static double value(ProductSalesRow row, Function<ProductSalesRow, Double> field) {
		Double value = field.apply(row);
		return value == null ? 0 : value;
	}

	// ---------------------------------------------------------------- hàng chậm bán

	private boolean slowSelected() {
		return tabs.getSelectedComponent() == slowTab;
	}

	private void loadSlow() {
		Integer days = Choice.selected(cmb_days);
		String storeId = filterBar.storeId();
		int current = ++slowRequest;
		slowStale = false;
		slowData = null;
		slowTable.clear();
		lbl_slowTotals.setText(" ");
		updateExportAvailability();
		slowStatus("Đang tải...", null);
		slowTab.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		Background.run(() -> api.slowMovers(storeId, days), result -> {
			if (current != slowRequest) {
				return;
			}
			slowTab.setCursor(Cursor.getDefaultCursor());
			slowData = result;
			slowTable.show(result.rows(), null, result.profitVisible());
			slowStatus("Cửa hàng: " + Ui.text(result.storeName()) + "  ·  không bán từ " + Ui.format(result.since()),
					null);
			lbl_slowTotals.setText(slowTotals(result));
			updateExportAvailability();
		}, error -> {
			if (current != slowRequest) {
				return;
			}
			slowTab.setCursor(Cursor.getDefaultCursor());
			slowStale = true;
			slowStatus("Không tải được hàng chậm bán: " + Toasts.message(error), "$Actions.Red");
			Toasts.error("Không tải được hàng chậm bán: ", error);
		});
	}

	private void slowStatus(String text, String color) {
		lbl_slowStatus.setText(text);
		lbl_slowStatus.putClientProperty(FlatClientProperties.STYLE, color == null ? null : "foreground: " + color);
	}

	private static String slowTotals(SlowMoversDto result) {
		long onHand = result.rows().stream().mapToLong(SlowMoverRow::onHand).sum();
		String text = ReportFormat.number(result.rows().size()) + " dòng  ·  Tồn: " + ReportFormat.number(onHand);
		if (result.profitVisible()) {
			double value = result.rows().stream().mapToDouble(row -> row.stockValue() == null ? 0 : row.stockValue())
					.sum();
			text += "  ·  Giá trị tồn: " + ReportFormat.money(value);
		}
		return text;
	}

	// ---------------------------------------------------------------- Excel

	@Override
	protected boolean canExport() {
		return slowSelected() ? slowData != null : super.canExport();
	}

	@Override
	protected ReportExcel excel() {
		if (!slowSelected()) {
			return super.excel();
		}
		SlowMoversDto current = slowData;
		if (current == null) {
			return null;
		}
		List<String> lines = List.of("Cửa hàng: " + Ui.text(current.storeName()),
				"Còn tồn, không bán và không nhập thêm trong " + current.days() + " ngày (từ "
						+ Ui.format(current.since()) + ")",
				lbl_slowTotals.getText().trim());
		return new ReportExcel("Hàng chậm bán", lines,
				List.of(new ReportExcel.SheetData("Hàng chậm bán", List.of(slowTable.toExcel(null)))));
	}

	@Override
	protected String suggestedFileName() {
		SlowMoversDto current = slowData;
		if (slowSelected() && current != null) {
			return "HangChamBan_" + current.days() + "ngay_" + FILE_DATE.format(current.since()) + ".xlsx";
		}
		return super.suggestedFileName();
	}

	@Override
	protected List<String> filterLines(ProductReportDto current, ReportFilter filter) {
		List<String> lines = new ArrayList<>(super.filterLines(current, filter));
		List<String> applied = new ArrayList<>();
		if (!txt_search.getText().isBlank()) {
			applied.add("tìm \"" + txt_search.getText().trim() + "\"");
		}
		addFilter(applied, "loại", Ui.selected(cmb_kind));
		addFilter(applied, "thể loại", Ui.selected(cmb_category));
		addFilter(applied, "loại VPP", Ui.selected(cmb_stationeryType));
		if (Choice.selected(cmb_publisher) != null) {
			applied.add("NXB " + cmb_publisher.getSelectedItem());
		}
		if (Choice.selected(cmb_brand) != null) {
			applied.add("thương hiệu " + cmb_brand.getSelectedItem());
		}
		if (!applied.isEmpty()) {
			lines.add("Lọc sản phẩm: " + String.join(", ", applied));
		}
		lines.add(lbl_salesTotals.getText().trim());
		return lines;
	}

	private static void addFilter(List<String> applied, String name, Enum<?> value) {
		if (value != null) {
			applied.add(name + " " + Ui.label(value));
		}
	}

	@Override
	protected List<ReportExcel.SheetData> sheets(ProductReportDto data, ReportFilter filter) {
		Grouping grouping = Ui.selected(cmb_grouping);
		return List.of(new ReportExcel.SheetData("Theo sản phẩm", List.of(productTable.toExcel(null))),
				new ReportExcel.SheetData("Theo nhóm",
						List.of(groupTable.toExcel("Theo " + Ui.label(grouping).toLowerCase()))));
	}
}
