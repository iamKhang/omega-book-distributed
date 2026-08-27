package com.omegabook.fx.screens.reports;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ProductGroups;
import com.omegabook.client.report.ProductGroups.GroupRow;
import com.omegabook.client.report.ProductGroups.Grouping;
import com.omegabook.client.report.ProductGroups.Measure;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.common.dto.report.ProductReportDto;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SlowMoverRow;
import com.omegabook.common.dto.report.SlowMoversDto;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.FilterChip;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/**
 * Thống kê hàng hoá (thay {@code ProductReport_GUI}): bảng sản phẩm bán trong kỳ (lọc thêm trên máy theo mã/tên, loại,
 * thể loại sách, loại văn phòng phẩm, nhà xuất bản, thương hiệu), số liệu theo nhóm với biểu đồ thanh ngang, và hàng
 * chậm bán (còn tồn, không bán trong N ngày; không phụ thuộc kỳ, tải riêng khi mở thẻ). Server không có kỳ so sánh
 * cho báo cáo này.
 */
public final class ProductReportView extends ReportPage<ProductReportDto> {

	/** Số nhóm nhiều nhất trên biểu đồ (đủ danh sách ở bảng). */
	static final int GROUP_CHART_LIMIT = 15;
	private static final int[] SLOW_DAYS = { 30, 60, 90, 180, 365 };
	private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

	private final ReportTile productsTile = new ReportTile("tile-products", "Sản phẩm bán trong kỳ",
			Icons.feature(Feature.PRODUCTS));
	private final ReportTile quantityTile = new ReportTile("tile-net-quantity", "Số lượng thực bán", Icons.RECEIPT);
	private final ReportTile revenueTile = new ReportTile("tile-product-revenue", "Doanh thu thuần", Icons.MONEY);
	private final List<ReportTile> tiles = List.of(productsTile, quantityTile, revenueTile);
	private final GridPane tileGrid = ReportParts.tiles("product-tiles");

	private final TabPane tabs = ReportParts.tabs("product-tabs");
	private final Tab salesTab;
	private final Tab slowTab;
	private final TabPane salesTabs = ReportParts.tabs("product-sales-tabs");

	// ---------------------------------------------------------------- lọc trên máy

	private final TextField search = new TextField();
	private final FilterChip<ProductKind> kind = FilterChip.ofEnum("Loại", ProductKind.values());
	private final FilterChip<BookCategory> category = FilterChip.ofEnum("Thể loại sách", BookCategory.values());
	private final FilterChip<StationeryType> stationeryType = FilterChip.ofEnum("Loại VPP", StationeryType.values());
	private final FilterChip<String> publisher = new FilterChip<>("Nhà xuất bản",
			List.of(Choice.all("Tất cả nhà xuất bản")));
	private final FilterChip<String> brand = new FilterChip<>("Thương hiệu",
			List.of(Choice.all("Tất cả thương hiệu")));
	private final Button clearFilters = Ui.button("Bỏ lọc", Icons.CLOSE);
	private final Label salesTotals = ReportParts.note("");

	private final FilterChip<Grouping> grouping = new FilterChip<>("Nhóm theo", groupingChoices());
	private final FilterChip<Measure> measure = new FilterChip<>("Sắp xếp theo", measureChoices(true));
	private final ReportChart groupChart = ReportChart.bars("product-group-chart", true);
	private final Label groupNote = ReportParts.note("");
	private final Card groupCard;

	private final ReportTable<ProductSalesRow> productTable = new ReportTable<ProductSalesRow>("product-table", true,
			ReportColumn.<ProductSalesRow>text("Mã sản phẩm", ProductSalesRow::productId, 110),
			ReportColumn.<ProductSalesRow>text("Tên sản phẩm", ProductSalesRow::name, 260),
			ReportColumn.<ProductSalesRow>text("Loại", ProductSalesRow::kind, 110),
			ReportColumn.<ProductSalesRow>text("Nhóm", ProductGroups::groupName, 160),
			ReportColumn.<ProductSalesRow>text("Nhà xuất bản / thương hiệu", ProductGroups::makerName, 170),
			ReportColumn.<ProductSalesRow>integer("SL bán", ProductSalesRow::soldQuantity),
			ReportColumn.<ProductSalesRow>integer("SL trả", ProductSalesRow::returnedQuantity),
			ReportColumn.<ProductSalesRow>integer("SL thực bán", ProductSalesRow::netQuantity).withWidth(90),
			ReportColumn.<ProductSalesRow>money("Doanh thu thuần", ProductSalesRow::netRevenue),
			ReportColumn.<ProductSalesRow>money("Giá bán TB (gồm VAT)", ProductSalesRow::averagePrice).withWidth(140),
			ReportColumn.<ProductSalesRow>money("Giá vốn", ProductSalesRow::cost).profitOnly().whenEmpty("Chưa có"),
			ReportColumn.<ProductSalesRow>money("Lợi nhuận gộp", ProductSalesRow::grossProfit).profitOnly()
					.whenEmpty("Chưa có"),
			ReportColumn.<ProductSalesRow>percent("% lợi nhuận gộp", ProductSalesRow::grossMargin).withWidth(110)
					.profitOnly(),
			ReportColumn.<ProductSalesRow>integer("Tồn hiện tại", ProductSalesRow::onHand).withWidth(90))
			.defaultSort("SL thực bán", TableColumn.SortType.DESCENDING);

	private final ReportTable<GroupRow> groupTable = new ReportTable<GroupRow>("product-group-table", true,
			ReportColumn.<GroupRow>text("Nhóm", GroupRow::label, 220),
			ReportColumn.<GroupRow>integer("Số sản phẩm", GroupRow::products).withWidth(100),
			ReportColumn.<GroupRow>integer("SL bán", GroupRow::soldQuantity),
			ReportColumn.<GroupRow>integer("SL trả", GroupRow::returnedQuantity),
			ReportColumn.<GroupRow>integer("SL thực bán", GroupRow::netQuantity).withWidth(90),
			ReportColumn.<GroupRow>money("Doanh số thuần (gồm VAT)", GroupRow::netSalesAmount).withWidth(170),
			ReportColumn.<GroupRow>money("Doanh thu thuần", GroupRow::netRevenue),
			ReportColumn.<GroupRow>percent("Tỉ trọng doanh thu", GroupRow::share).withWidth(130),
			ReportColumn.<GroupRow>money("Giá vốn", GroupRow::cost).profitOnly(),
			ReportColumn.<GroupRow>money("Lợi nhuận gộp", GroupRow::grossProfit).profitOnly(),
			ReportColumn.<GroupRow>percent("% lợi nhuận gộp", GroupRow::grossMargin).withWidth(110).profitOnly());

	/** Đang nạp lại danh sách lọc: không lọc lại bảng ở mỗi thay đổi. */
	private boolean adjustingFilters;

	// ---------------------------------------------------------------- hàng chậm bán

	private final FilterChip<Integer> days = new FilterChip<>("Không bán trong", dayChoices());
	private final Label slowStatus = Ui.label("", "ob-report-status");
	private final Label slowTotals = ReportParts.note("");
	private final ReportTable<SlowMoverRow> slowTable = new ReportTable<SlowMoverRow>("product-slow-table", true,
			ReportColumn.<SlowMoverRow>text("Cửa hàng", SlowMoverRow::storeName, 160),
			ReportColumn.<SlowMoverRow>text("Mã sản phẩm", SlowMoverRow::productId, 110),
			ReportColumn.<SlowMoverRow>text("Tên sản phẩm", SlowMoverRow::name, 260),
			ReportColumn.<SlowMoverRow>text("Loại", SlowMoverRow::kind, 110),
			ReportColumn.<SlowMoverRow>integer("Tồn", SlowMoverRow::onHand),
			ReportColumn.<SlowMoverRow>dateTime("Bán gần nhất", SlowMoverRow::lastSoldAt).withWidth(140)
					.whenEmpty("Chưa bán"),
			ReportColumn.<SlowMoverRow>dateTime("Nhập gần nhất", SlowMoverRow::lastReceivedAt).withWidth(140)
					.whenEmpty("Không rõ"),
			ReportColumn.<SlowMoverRow>money("Giá trị tồn (giá vốn)", SlowMoverRow::stockValue).withWidth(150)
					.profitOnly())
			.defaultSort("Bán gần nhất", TableColumn.SortType.ASCENDING);

	private int slowRequest;
	private boolean slowStale = true;
	private boolean slowLoading;
	private SlowMoversDto slowData;

	public ProductReportView() {
		super("product-report", "Thống kê hàng hoá",
				"Sản phẩm bán trong kỳ, số liệu theo nhóm và hàng chậm bán",
				Icons.feature(Feature.PRODUCT_REPORT), false);

		// Bán hàng
		search.setId("product-search");
		search.setPromptText("Mã hoặc tên sản phẩm");
		search.setPrefColumnCount(16);
		search.textProperty().addListener((obs, old, value) -> applyFilters());
		kind.setOnChange(() -> {
			updateKindFilters();
			applyFilters();
		});
		category.setOnChange(this::applyFilters);
		stationeryType.setOnChange(this::applyFilters);
		publisher.setOnChange(this::applyFilters);
		brand.setOnChange(this::applyFilters);
		clearFilters.setId("product-clear-filters");
		clearFilters.setOnAction(e -> clearFilters());
		FlowPane localFilters = new FlowPane(Ui.SPACE_2, Ui.SPACE_2, Icons.of(Icons.SEARCH), search, kind.node(),
				category.node(), stationeryType.node(), publisher.node(), brand.node(), clearFilters);
		localFilters.getStyleClass().add("ob-report-filter-row");
		salesTotals.setId("product-sales-totals");

		grouping.select(Grouping.BOOK_CATEGORY);
		measure.select(Measure.NET_REVENUE);
		grouping.setOnChange(this::renderGroups);
		measure.setOnChange(this::renderGroups);
		groupNote.setId("product-group-note");
		groupCard = ReportParts.card("Theo nhóm", new VBox(6, groupChart.node(), groupNote));
		groupCard.actions(grouping.node(), measure.node());
		productTable.placeholder("Không có sản phẩm nào bán trong kỳ");
		groupTable.placeholder("Không có sản phẩm nào bán trong kỳ");

		salesTabs.getTabs().addAll(ReportParts.tab("product-tab-products", "Theo sản phẩm", productTable.node()),
				ReportParts.tab("product-tab-groups", "Theo nhóm",
						ReportParts.column(groupCard, groupTable.node())));
		salesTab = ReportParts.tab("product-tab-sales", "Bán hàng",
				ReportParts.column(tileGrid, localFilters, salesTabs, salesTotals));

		// Hàng chậm bán
		days.select(90);
		days.setOnChange(this::loadSlow);
		slowStatus.setId("product-slow-status");
		slowTotals.setId("product-slow-totals");
		slowTable.placeholder("Không có sản phẩm chậm bán");
		slowTab = ReportParts.tab("product-tab-slow", "Hàng chậm bán", ReportParts.column(
				Ui.row(Ui.SPACE_3, days.node(), slowStatus),
				ReportParts.note("Sản phẩm còn tồn tại cửa hàng, không bán và không nhập thêm trong số ngày đã chọn"
						+ " (không phụ thuộc kỳ thống kê ở trên)."),
				slowTable.node(), slowTotals));

		tabs.getTabs().addAll(salesTab, slowTab);
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
			if (selected == slowTab && slowStale) {
				loadSlow();
			}
			updateExportAvailability();
		});
		ReportParts.layoutTiles(tileGrid, tiles);
		updateKindFilters();
		start(tabs);
	}

	private static List<Choice<Grouping>> groupingChoices() {
		List<Choice<Grouping>> choices = new ArrayList<>();
		for (Grouping value : Grouping.values()) {
			choices.add(new Choice<>(value.displayName(), value));
		}
		return choices;
	}

	private static List<Choice<Measure>> measureChoices(boolean profit) {
		return Measure.available(profit).stream().map(value -> new Choice<>(value.displayName(), value)).toList();
	}

	private static List<Choice<Integer>> dayChoices() {
		List<Choice<Integer>> choices = new ArrayList<>();
		for (int value : SLOW_DAYS) {
			choices.add(new Choice<>(value + " ngày", value));
		}
		return choices;
	}

	@Override
	protected String reportTitle() {
		return "Thống kê hàng hoá";
	}

	@Override
	protected String fileName() {
		return "ThongKeHangHoa";
	}

	// ---------------------------------------------------------------- cho test

	public TextField searchField() {
		return search;
	}

	public FilterChip<ProductKind> kindChip() {
		return kind;
	}

	public FilterChip<BookCategory> categoryChip() {
		return category;
	}

	public FilterChip<StationeryType> stationeryTypeChip() {
		return stationeryType;
	}

	public FilterChip<String> publisherChip() {
		return publisher;
	}

	public FilterChip<String> brandChip() {
		return brand;
	}

	public FilterChip<Grouping> groupingChip() {
		return grouping;
	}

	public FilterChip<Measure> measureChip() {
		return measure;
	}

	public FilterChip<Integer> daysChip() {
		return days;
	}

	public ReportTable<ProductSalesRow> productTable() {
		return productTable;
	}

	public ReportTable<GroupRow> groupTable() {
		return groupTable;
	}

	public ReportTable<SlowMoverRow> slowTable() {
		return slowTable;
	}

	public ReportChart groupChart() {
		return groupChart;
	}

	public TabPane tabs() {
		return tabs;
	}

	public TabPane salesTabs() {
		return salesTabs;
	}

	public String salesTotalsText() {
		return salesTotals.getText();
	}

	public String slowStatusText() {
		return slowStatus.getText();
	}

	public String slowTotalsText() {
		return slowTotals.getText();
	}

	public String groupNoteText() {
		return groupNote.getText();
	}

	public ReportTile tile(String id) {
		return tiles.stream().filter(t -> t.getId().equals(id)).findFirst().orElseThrow();
	}

	// ---------------------------------------------------------------- tải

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
		return api().productReport(filter.storeId(), filter.from(), filter.to());
	}

	@Override
	protected ReportHeader header(ProductReportDto data) {
		return data.header();
	}

	@Override
	protected void setTilesLoading(boolean value) {
		tiles.forEach(tile -> tile.setLoading(value));
	}

	@Override
	protected void clearContent() {
		tiles.forEach(ReportTile::clear);
		productTable.clear();
		groupTable.clear();
		groupChart.clear("");
		salesTotals.setText("");
		groupNote.setText("");
	}

	@Override
	protected String emptyMessage(ProductReportDto data) {
		return data.rows().isEmpty() ? "Không có sản phẩm nào bán trong kỳ này" : null;
	}

	@Override
	protected void render(ProductReportDto data, ReportFilter filter) {
		boolean profit = data.header().profitVisible();
		adjustingFilters = true;
		try {
			publisher.setChoices(makerChoices("Tất cả nhà xuất bản", data.rows(), ProductKind.BOOK));
			brand.setChoices(makerChoices("Tất cả thương hiệu", data.rows(), ProductKind.STATIONERY));
			Measure chosen = measure.value();
			measure.setChoices(measureChoices(profit));
			if (chosen == null || !Measure.available(profit).contains(chosen)) {
				measure.select(Measure.NET_REVENUE);
			}
		} finally {
			adjustingFilters = false;
		}
		showFiltered(data, profit);
	}

	private static List<Choice<String>> makerChoices(String allLabel, List<ProductSalesRow> rows, ProductKind kind) {
		List<Choice<String>> choices = new ArrayList<>();
		choices.add(Choice.all(allLabel));
		for (Map.Entry<String, String> entry : ProductGroups.makers(rows, kind).entrySet()) {
			choices.add(new Choice<>(entry.getValue(), entry.getKey()));
		}
		return choices;
	}

	// ---------------------------------------------------------------- lọc trên máy

	/** Bộ lọc trên máy đang chọn. */
	public ProductGroups.Filter localFilter() {
		return new ProductGroups.Filter(search.getText(), kind.value(), category.value(), stationeryType.value(),
				publisher.value(), brand.value());
	}

	private void applyFilters() {
		ProductReportDto current = data();
		if (adjustingFilters || current == null) {
			return;
		}
		showFiltered(current, current.header().profitVisible());
	}

	private void showFiltered(ProductReportDto data, boolean profit) {
		List<ProductSalesRow> rows = ProductGroups.filter(data.rows(), localFilter());
		productTable.show(rows, null, profit);
		salesTotals.setText(ProductGroups.totalsText(rows, data.rows().size(), profit));
		renderTiles(rows, data.rows().size(), profit);
		renderGroups(rows, rows.size() != data.rows().size(), profit);
	}

	private void renderTiles(List<ProductSalesRow> rows, int all, boolean profit) {
		long net = rows.stream().mapToLong(ProductSalesRow::netQuantity).sum();
		long sold = rows.stream().mapToLong(ProductSalesRow::soldQuantity).sum();
		long returned = rows.stream().mapToLong(ProductSalesRow::returnedQuantity).sum();
		double revenue = rows.stream().mapToDouble(ProductSalesRow::netRevenue).sum();
		productsTile.show(Formats.number(rows.size()), rows.size() == all ? "Tất cả sản phẩm có bán trong kỳ"
				: "Theo bộ lọc, trên tổng " + Formats.number(all) + " sản phẩm");
		quantityTile.show(Formats.number(net),
				"Bán " + Formats.number(sold) + " · trả " + Formats.number(returned));
		String detail = "";
		if (profit) {
			double grossProfit = rows.stream().mapToDouble(row -> row.grossProfit() == null ? 0 : row.grossProfit())
					.sum();
			double costed = rows.stream().mapToDouble(row -> row.costedRevenue() == null ? 0 : row.costedRevenue())
					.sum();
			Double margin = ReportFormat.share(grossProfit, costed);
			detail = "Lợi nhuận gộp: " + ReportFormat.money(grossProfit)
					+ (margin == null ? "" : " (" + ReportFormat.percent(margin) + ")");
		}
		revenueTile.show(ReportFormat.money(revenue), detail);
	}

	/** Chọn sách thì khoá các ô lọc chỉ có ở văn phòng phẩm và ngược lại. */
	private void updateKindFilters() {
		ProductKind value = kind.value();
		boolean books = value != ProductKind.STATIONERY;
		boolean stationery = value != ProductKind.BOOK;
		boolean previous = adjustingFilters;
		adjustingFilters = true;
		try {
			if (!books) {
				category.reset();
				publisher.reset();
			}
			if (!stationery) {
				stationeryType.reset();
				brand.reset();
			}
		} finally {
			adjustingFilters = previous;
		}
		category.node().setDisable(!books);
		publisher.node().setDisable(!books);
		stationeryType.node().setDisable(!stationery);
		brand.node().setDisable(!stationery);
	}

	private void clearFilters() {
		adjustingFilters = true;
		try {
			search.setText("");
			kind.reset();
			updateKindFilters();
			category.reset();
			stationeryType.reset();
			publisher.reset();
			brand.reset();
		} finally {
			adjustingFilters = false;
		}
		applyFilters();
	}

	// ---------------------------------------------------------------- theo nhóm

	private void renderGroups() {
		ProductReportDto current = data();
		if (adjustingFilters || current == null) {
			return;
		}
		List<ProductSalesRow> rows = ProductGroups.filter(current.rows(), localFilter());
		renderGroups(rows, rows.size() != current.rows().size(), current.header().profitVisible());
	}

	/** @param filtered đang lọc bớt sản phẩm */
	private void renderGroups(List<ProductSalesRow> rows, boolean filtered, boolean profit) {
		Grouping by = grouping.value();
		Measure on = measure.value();
		if (by == null || on == null) {
			return;
		}
		List<GroupRow> groups = ProductGroups.group(rows, by, on, profit);
		groupTable.show(groups, ProductGroups.total(rows, by, profit), profit);
		String kindName = by.kind().displayName().toLowerCase(Locale.ROOT);
		groupChart.show(groupSeries(groups, on),
				"Không có " + kindName + " nào bán trong kỳ" + (filtered ? " (theo bộ lọc)" : ""));
		String note = ProductGroups.groupNote(by, on);
		if (groups.size() > GROUP_CHART_LIMIT) {
			note += " Biểu đồ hiện " + GROUP_CHART_LIMIT + " nhóm đầu trên " + groups.size()
					+ " nhóm; đủ danh sách ở bảng bên dưới.";
		}
		groupNote.setText(note);
		groupCard.setTitle("Theo " + by.displayName().toLowerCase(Locale.ROOT));
	}

	/** Điểm biểu đồ nhóm: {@value #GROUP_CHART_LIMIT} nhóm đầu theo chỉ số đang chọn (đã sắp giảm dần). */
	static List<ReportChart.Series> groupSeries(List<GroupRow> groups, Measure on) {
		List<ChartPoint> points = new ArrayList<>();
		for (GroupRow group : groups) {
			double value = on.value(group);
			points.add(new ChartPoint(group.label(), value, group.label() + ": " + on.format(value) + " · "
					+ ReportFormat.number(group.products()) + " sản phẩm"));
		}
		return List.of(new ReportChart.Series(on.displayName(),
				ChartPoint.top(ChartPoint.uniqueCategories(points), GROUP_CHART_LIMIT)));
	}

	// ---------------------------------------------------------------- hàng chậm bán

	private boolean slowSelected() {
		return tabs.getSelectionModel().getSelectedItem() == slowTab;
	}

	private void loadSlow() {
		Integer chosen = days.value();
		int dayCount = chosen == null ? 90 : chosen;
		String storeId = filterBar.storeId();
		int current = ++slowRequest;
		slowStale = false;
		slowLoading = true;
		slowData = null;
		slowTable.clear();
		slowTotals.setText("");
		updateExportAvailability();
		slowStatus("Đang tải...", false);
		Tasks.call(() -> api().slowMovers(storeId, dayCount)).onSuccess(result -> {
			if (current != slowRequest) {
				return;
			}
			slowLoading = false;
			slowData = result;
			slowTable.show(result.rows(), null, result.profitVisible());
			slowStatus("Cửa hàng: " + Formats.text(result.storeName()) + "  ·  không bán từ "
					+ Formats.date(result.since()), false);
			slowTotals.setText(slowTotals(result));
			updateExportAvailability();
		}).onError(error -> {
			if (current != slowRequest) {
				return;
			}
			slowLoading = false;
			slowStale = true;
			slowStatus("Không tải được hàng chậm bán: " + Toasts.message(error), true);
			Toasts.error("Không tải được hàng chậm bán: ", error);
			updateExportAvailability();
		}).start();
	}

	private void slowStatus(String text, boolean error) {
		slowStatus.setText(text);
		slowStatus.getStyleClass().remove("text-danger");
		if (error) {
			slowStatus.getStyleClass().add("text-danger");
		}
	}

	static String slowTotals(SlowMoversDto result) {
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
		return slowSelected() ? slowData != null && !slowLoading : super.canExport();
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
		List<String> lines = List.of("Cửa hàng: " + Formats.text(current.storeName()),
				"Còn tồn, không bán và không nhập thêm trong " + current.days() + " ngày (từ "
						+ Formats.date(current.since()) + ")",
				slowTotals.getText().trim());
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
		if (!search.getText().isBlank()) {
			applied.add("tìm \"" + search.getText().trim() + "\"");
		}
		addFilter(applied, "loại", kind.value());
		addFilter(applied, "thể loại", category.value());
		addFilter(applied, "loại VPP", stationeryType.value());
		if (publisher.value() != null) {
			applied.add("NXB " + selectedLabel(publisher));
		}
		if (brand.value() != null) {
			applied.add("thương hiệu " + selectedLabel(brand));
		}
		if (!applied.isEmpty()) {
			lines.add("Lọc sản phẩm: " + String.join(", ", applied));
		}
		lines.add(salesTotals.getText().trim());
		return lines;
	}

	private static String selectedLabel(FilterChip<String> chip) {
		return chip.choices().stream().filter(c -> c.value() != null && c.value().equals(chip.value()))
				.map(Choice::label).findFirst().orElse(chip.value());
	}

	private static void addFilter(List<String> applied, String name, Enum<?> value) {
		if (value != null) {
			applied.add(name + " " + Formats.label(value));
		}
	}

	@Override
	protected List<ReportExcel.SheetData> sheets(ProductReportDto data, ReportFilter filter) {
		Grouping by = grouping.value();
		return List.of(new ReportExcel.SheetData("Theo sản phẩm", List.of(productTable.toExcel(null))),
				new ReportExcel.SheetData("Theo nhóm", List.of(groupTable.toExcel(
						"Theo " + (by == null ? "nhóm" : by.displayName().toLowerCase(Locale.ROOT))))));
	}
}
