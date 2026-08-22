package com.omegabook.fx.screens.inventory;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.omegabook.client.api.StockMovementQuery;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thẻ kho và báo cáo nhập – xuất – tồn (thay {@code StockCard_GUI}). Thẻ kho là sổ cái: mỗi dòng một lần tồn thay
 * đổi, số nhập/xuất có dấu và tồn sau đó (số dư chạy). Báo cáo tính tồn đầu kỳ, nhập, xuất, tồn cuối kỳ theo cửa hàng
 * và loại hàng.
 */
public final class StockCardView extends BorderPane {

	/** Giá trị chip "Tất cả cửa hàng" (khác {@code null} = cửa hàng mặc định). */
	static final String ALL_STORES = "*";

	private final String initialStore;
	private final Map<String, String> storeNames = new ConcurrentHashMap<>();
	private final Ledger ledger;
	private final Summary summary;

	/** Thẻ kho của cửa hàng mặc định, mọi sản phẩm. */
	public StockCardView() {
		this(null, null);
	}

	/**
	 * @param storeId   cửa hàng xem ({@code null}: cửa hàng mặc định)
	 * @param productId lọc sẵn một sản phẩm ({@code null}: mọi sản phẩm)
	 */
	public StockCardView(String storeId, String productId) {
		StockStyles.apply(this);
		setId("stock-card-view");
		initialStore = storeId == null ? Stores.defaultStore(Permission.STOCK_VIEW) : storeId;
		if (Stores.home() != null && Stores.homeName() != null) {
			storeNames.put(Stores.home(), Stores.homeName());
		}
		ledger = new Ledger(productId);
		summary = new Summary();
		Tab card = new Tab("Thẻ kho", ledger);
		card.setId("tab-card");
		Tab report = new Tab("Nhập – xuất – tồn", summary);
		report.setId("tab-summary");
		TabPane tabs = new TabPane(card, report);
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getStyleClass().add(Styles.TABS_FLOATING);
		tabs.setId("stock-card-tabs");
		setCenter(tabs);
		Tasks.call(() -> ClientContext.api().stores()).onSuccess(this::storesLoaded)
				.errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	private void storesLoaded(List<StoreDto> stores) {
		for (StoreDto store : stores) {
			storeNames.put(store.storeId(), store.name());
		}
		boolean choose = Stores.canChoose(Permission.STOCK_VIEW);
		List<Choice<String>> card = new ArrayList<>();
		List<Choice<String>> report = new ArrayList<>();
		card.add(new Choice<>(storeName(initialStore), initialStore));
		report.add(new Choice<>(storeName(initialStore), initialStore));
		if (choose) {
			card.add(new Choice<>("Tất cả cửa hàng", ALL_STORES));
			for (StoreDto store : stores) {
				if (!store.storeId().equals(initialStore) && Stores.canAt(Permission.STOCK_VIEW, store.storeId())) {
					card.add(new Choice<>(store.name(), store.storeId()));
					report.add(new Choice<>(store.name(), store.storeId()));
				}
			}
		}
		if (ledger.store != null) {
			ledger.store.setChoices(card);
		}
		summary.store.getItems().setAll(report);
		summary.store.select(initialStore);
		ledger.table().refresh();
	}

	private String storeName(String storeId) {
		return storeId == null ? "" : storeNames.getOrDefault(storeId, storeId);
	}

	Ledger ledger() {
		return ledger;
	}

	Summary summary() {
		return summary;
	}

	/** Cột gọn của thẻ kho (chi tiết tồn kho): thời gian, nghiệp vụ, kho, nhập/xuất, tồn sau, chứng từ. */
	static List<TableColumn<StockMovementDto, ?>> compactColumns() {
		return List.of(Columns.dateTime("Thời gian", StockMovementDto::createdAt),
				Columns.badge("Nghiệp vụ", StockMovementDto::type, Tones::movement, 130),
				Columns.label("Kho", StockMovementDto::bucket, 110),
				StockParts.signed("Nhập/xuất", StockMovementDto::quantity, 80, false), balance(),
				Columns.text("Chứng từ", StockMovementDto::referenceId, 130));
	}

	private static TableColumn<StockMovementDto, Number> balance() {
		TableColumn<StockMovementDto, Number> column = Columns.integer("Tồn sau", StockMovementDto::balanceAfter, 80);
		column.getStyleClass().add("balance");
		return column;
	}

	// ---------------------------------------------------------------- thẻ kho

	/** Sổ thẻ kho có chia trang; tìm theo mã sản phẩm. */
	final class Ledger extends ListDetailView<StockMovementDto, StockMovementDto> {

		final FilterChip<String> store;
		final FilterChip<MovementType> type = FilterChip.ofEnum("Nghiệp vụ", MovementType.values());
		final FilterChip<StockBucket> bucket = FilterChip.ofEnum("Kho", StockBucket.values());
		final TextFilter reference = new TextFilter("card-reference", "Mã chứng từ", 150);
		final DateRangeFilter dates = new DateRangeFilter("Ngày");
		private final String initialProduct;
		private volatile boolean first = true;
		private volatile StockMovementQuery lastQuery;
		private volatile long lastTotal;

		Ledger(String productId) {
			initialProduct = productId;
			store = Stores.canChoose(Permission.STOCK_VIEW)
					? new FilterChip<>("Cửa hàng", List.of(new Choice<>(storeName(initialStore), initialStore)))
					: null;
			setId("stock-card-ledger");
			if (productId != null) {
				searchField().setText(productId);
			}
			build();
		}

		@Override
		protected String title() {
			return "Thẻ kho";
		}

		@Override
		protected String subtitle() {
			return "Mỗi dòng là một lần tồn thay đổi; cột Tồn sau là số dư sau nghiệp vụ";
		}

		@Override
		protected String searchHint() {
			return "Mã sản phẩm";
		}

		@Override
		protected DetailMode detailMode() {
			return DetailMode.NONE;
		}

		@Override
		protected List<Filter> filters() {
			List<Filter> list = new ArrayList<>();
			if (store != null) {
				list.add(store);
			}
			list.addAll(List.of(type, bucket, reference, dates));
			return list;
		}

		@Override
		protected List<TableColumn<StockMovementDto, ?>> columns() {
			return List.of(Columns.dateTime("Thời gian", StockMovementDto::createdAt),
					Columns.text("Cửa hàng", m -> storeName(m.storeId()), 130),
					Columns.text("Mã sản phẩm", StockMovementDto::productId, 100),
					Columns.text("Tên sản phẩm", StockMovementDto::productName, 200),
					Columns.badge("Nghiệp vụ", StockMovementDto::type, Tones::movement, 130),
					Columns.label("Kho", StockMovementDto::bucket, 110),
					StockParts.signed("Nhập/xuất", StockMovementDto::quantity, 80, false), balance(),
					Columns.money("Giá vốn", StockMovementDto::unitCost, 100),
					Columns.text("Chứng từ", StockMovementDto::referenceId, 130),
					Columns.text("Nhân viên", StockMovementDto::employeeName, 140),
					Columns.text("Ghi chú", StockMovementDto::note, 180));
		}

		StockMovementQuery toQuery(ListQuery query) {
			boolean initial = first;
			first = false;
			String chosen = store == null ? null : query.value(store);
			String storeId = chosen == null ? initialStore : ALL_STORES.equals(chosen) ? null : chosen;
			String product = initial && query.text() == null ? initialProduct : query.text();
			DateRangeFilter.Range range = query.range(dates);
			return new StockMovementQuery(storeId, product, query.value(type), query.value(bucket),
					(String) query.value(reference), range.from(), range.to());
		}

		@Override
		protected PageResponse<StockMovementDto> search(ListQuery query, int page, int size) {
			StockMovementQuery movements = toQuery(query);
			PageResponse<StockMovementDto> result = api().stockMovements(movements, page, size);
			lastQuery = movements;
			lastTotal = result.totalElements();
			return result;
		}

		@Override
		protected String idOf(StockMovementDto item) {
			return String.valueOf(item.id());
		}

		@Override
		protected StockMovementDto load(StockMovementDto item) {
			return item;
		}

		@Override
		protected String detailId(StockMovementDto value) {
			return String.valueOf(value.id());
		}

		@Override
		protected Node detail(StockMovementDto value) {
			return null;
		}

		@Override
		protected EmptyState emptyState() {
			return new EmptyState(Icons.feature(Feature.STOCK_CARD), "Chưa có dòng thẻ kho",
					"Mỗi lần bán, nhập, trả, chuyển, kiểm kê hay xuất huỷ ghi một dòng thẻ kho.");
		}

		@Override
		protected List<Action<StockMovementDto>> actions() {
			return List.of(Action.<StockMovementDto>global("Xuất Excel", Icons.EXPORT, this::export));
		}

		private void export() {
			StockMovementQuery query = lastQuery;
			if (query == null || lastTotal == 0) {
				Toasts.warning("Thẻ kho đang trống, không có gì để xuất");
				return;
			}
			Path file = StockFiles.saveExcel(this, "TheKho.xlsx");
			if (file == null) {
				return;
			}
			Tasks.call(() -> {
				List<StockMovementDto> all = api().allStockMovements(query);
				List<List<Object>> rows = new ArrayList<>();
				for (StockMovementDto m : all) {
					rows.add(Arrays.asList(m.createdAt(), storeName(m.storeId()), m.productId(), m.productName(),
							Formats.label(m.type()), Formats.label(m.bucket()), m.quantity(), m.balanceAfter(),
							m.unitCost(), StockParts.text(m.referenceId()), StockParts.text(m.employeeName()),
							StockParts.text(m.note())));
				}
				new ExcelTable("Thẻ kho",
						List.of("Thời gian", "Cửa hàng", "Mã sản phẩm", "Tên sản phẩm", "Nghiệp vụ", "Kho",
								"Nhập/xuất", "Tồn sau", "Giá vốn", "Chứng từ", "Nhân viên", "Ghi chú"),
						rows).writeTo(file, LocalDateTime.now());
				return all.size();
			}).waitCursor(this).onSuccess(count -> Toasts.success("Đã xuất " + Formats.number(count) + " dòng ra "
					+ file.getFileName())).errorPrefix("Không thể xuất file Excel: ").start();
		}
	}

	// ---------------------------------------------------------------- nhập – xuất – tồn

	/** Báo cáo nhập – xuất – tồn theo kỳ. */
	final class Summary extends VBox {

		private record Query(String storeId, StockBucket bucket, LocalDate from, LocalDate to) {
		}

		final ChoiceField<String> store = new ChoiceField<>(List.of());
		final ChoiceField<StockBucket> bucket = new ChoiceField<>(Choice.ofEnum(null, StockBucket.values()));
		final DatePicker from = DatePickers.create(LocalDate.now().withDayOfMonth(1));
		final DatePicker to = DatePickers.create(LocalDate.now());
		final Button run = Ui.primary("Xem báo cáo", Icons.SEARCH);
		final Button excel = Ui.button("Xuất Excel", Icons.EXPORT);
		final Label total = Ui.label("", "ob-note");
		final TableView<StockSummaryDto> table = new TableView<>();
		private List<StockSummaryDto> report = List.of();
		private Query reportQuery;

		Summary() {
			setId("stock-summary");
			getStyleClass().add("ob-page");
			setSpacing(Ui.SPACE_3);
			store.setId("summary-store");
			store.getItems().setAll(new Choice<>(storeName(initialStore), initialStore));
			store.select(initialStore);
			store.setPrefWidth(200);
			bucket.setId("summary-bucket");
			bucket.select(StockBucket.SELLABLE);
			from.setId("summary-from");
			to.setId("summary-to");
			run.setId("summary-run");
			excel.setId("summary-excel");
			total.setId("summary-total");
			run.setOnAction(e -> load());
			excel.setOnAction(e -> export());
			table.setId("summary-table");
			table.getStyleClass().addAll("ob-table", Styles.STRIPED);
			table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
			table.getColumns().setAll(List.of(Columns.text("Mã sản phẩm", StockSummaryDto::productId, 110),
					Columns.text("Tên sản phẩm", StockSummaryDto::productName, 240),
					Columns.integer("Tồn đầu kỳ", StockSummaryDto::opening, 100),
					StockParts.signed("Nhập trong kỳ", StockSummaryDto::received, 100, true),
					StockParts.signed("Xuất trong kỳ", s -> -s.issued(), 100, true),
					closing(), Columns.money("Giá vốn", StockSummaryDto::costPrice, 100),
					Columns.money("Giá trị tồn cuối", StockSummaryDto::closingValue, 130)));
			table.setPlaceholder(new EmptyState(Icons.feature(Feature.STOCK_CARD), "Chọn kỳ rồi bấm Xem báo cáo",
					"Báo cáo tính tồn đầu kỳ, nhập, xuất và tồn cuối kỳ của từng sản phẩm."));
			VBox.setVgrow(table, Priority.ALWAYS);
			HBox filters = new HBox(Ui.SPACE_3);
			if (Stores.canChoose(Permission.STOCK_VIEW)) {
				filters.getChildren().add(StockParts.field("Cửa hàng", store));
			}
			filters.getChildren().addAll(StockParts.field("Kho", bucket), StockParts.field("Từ ngày", from),
					StockParts.field("Đến ngày", to), run, Ui.spacer(), excel);
			filters.setAlignment(Pos.BOTTOM_LEFT);
			filters.getStyleClass().add("ob-form-row");
			Label title = Ui.label("Nhập – xuất – tồn", "ob-page-title");
			getChildren().addAll(new VBox(2, title, Ui.label("Tồn đầu kỳ + nhập − xuất = tồn cuối kỳ, theo giá vốn"
					+ " hiện tại", "ob-page-subtitle")), filters, table, total);
		}

		private TableColumn<StockSummaryDto, Number> closing() {
			TableColumn<StockSummaryDto, Number> column = Columns.integer("Tồn cuối kỳ", StockSummaryDto::closing,
					100);
			column.getStyleClass().add("balance");
			return column;
		}

		/** Lỗi của khoảng ngày (câu như bản Swing), {@code null} nếu được. */
		static String rangeError(LocalDate from, LocalDate to) {
			if (from == null || to == null) {
				return "Chọn khoảng ngày báo cáo";
			}
			return from.isAfter(to) ? "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc" : null;
		}

		void load() {
			LocalDate f = DatePickers.commit(from);
			LocalDate t = DatePickers.commit(to);
			String problem = rangeError(f, t);
			if (problem != null) {
				Toasts.warning(problem);
				return;
			}
			StockBucket b = bucket.selectedValue() == null ? StockBucket.SELLABLE : bucket.selectedValue();
			Query query = new Query(store.selectedValue() == null ? initialStore : store.selectedValue(), b, f, t);
			Tasks.call(() -> ClientContext.api().stockSummary(query.storeId(), query.bucket(), query.from(),
					query.to())).disable(run, excel).waitCursor(this).onSuccess(rows -> {
						reportQuery = query;
						render(rows);
						if (rows.isEmpty()) {
							Toasts.info("Không có phát sinh hay tồn kho trong kỳ");
						}
					}).errorPrefix("Không tải được báo cáo: ").start();
		}

		private void render(List<StockSummaryDto> rows) {
			report = List.copyOf(rows);
			table.setItems(FXCollections.observableArrayList(rows));
			int received = rows.stream().mapToInt(StockSummaryDto::received).sum();
			int issued = rows.stream().mapToInt(StockSummaryDto::issued).sum();
			int closingQuantity = rows.stream().mapToInt(StockSummaryDto::closing).sum();
			double value = rows.stream().mapToDouble(StockSummaryDto::closingValue).sum();
			total.setText(rows.isEmpty() ? ""
					: rows.size() + " sản phẩm · nhập " + Formats.number(received) + " · xuất "
							+ Formats.number(issued) + " · tồn cuối " + Formats.number(closingQuantity)
							+ " · giá trị " + Formats.money(value));
		}

		private void export() {
			if (reportQuery == null) {
				Toasts.info("Bấm \"Xem báo cáo\" trước khi xuất");
				return;
			}
			Path file = StockFiles.saveExcel(this, "NhapXuatTon.xlsx");
			if (file == null) {
				return;
			}
			Query query = reportQuery;
			List<StockSummaryDto> rows = report;
			String title = "Nhập - xuất - tồn " + storeName(query.storeId()) + " từ " + Formats.date(query.from())
					+ " đến " + Formats.date(query.to()) + " (" + Formats.label(query.bucket()) + ")";
			Tasks.call(() -> {
				List<List<Object>> data = new ArrayList<>();
				for (StockSummaryDto row : rows) {
					data.add(Arrays.asList(row.productId(), row.productName(), row.opening(), row.received(),
							row.issued(), row.closing(), row.costPrice(), row.closingValue()));
				}
				new ExcelTable(title, List.of("Mã sản phẩm", "Tên sản phẩm", "Tồn đầu kỳ", "Nhập trong kỳ",
						"Xuất trong kỳ", "Tồn cuối kỳ", "Giá vốn", "Giá trị tồn cuối"), data)
						.writeTo(file, LocalDateTime.now());
				return rows.size();
			}).waitCursor(this).onSuccess(count -> Toasts.success("Đã xuất " + Formats.number(count)
					+ " sản phẩm ra " + file.getFileName())).errorPrefix("Không thể xuất file Excel: ").start();
		}
	}
}
