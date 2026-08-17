package com.omegabook.fx.screens.home;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.omegabook.client.api.ReturnQuery;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.fx.app.Fxml;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.shell.Screens;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.KpiTile;
import com.omegabook.fx.ui.Ui;

import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/**
 * Trang chủ: lời chào, số liệu hôm nay theo quyền (ô nào không có quyền thì không hiện), lối tắt tới việc hay làm.
 * Mỗi ô tải riêng trên luồng nền; một ô lỗi không làm hỏng các ô khác.
 */
public final class HomeController {

	private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", Formats.VIETNAM);
	private static final List<Feature> QUICK = List.of(Feature.SALES, Feature.BILLS, Feature.RETURN_CREATE,
			Feature.PRODUCTS, Feature.CUSTOMERS, Feature.STOCK_LEVELS, Feature.PURCHASE_ORDERS, Feature.SALES_REPORT,
			Feature.CASH_SESSIONS, Feature.VOUCHERS);

	@FXML
	private ScrollPane root;
	@FXML
	private Label greeting;
	@FXML
	private Label today;
	@FXML
	private Label storeName;
	@FXML
	private VBox figuresSection;
	@FXML
	private Label figuresNote;
	@FXML
	private FlowPane kpis;
	@FXML
	private FlowPane quickLinks;
	@FXML
	private VBox notice;

	private final Consumer<Feature> open;

	private HomeController(Consumer<Feature> open) {
		this.open = open;
	}

	/** Dựng trang chủ; {@code open} mở một chức năng (qua thanh bên, có kiểm tra quyền). */
	public static Parent create(Consumer<Feature> open) {
		HomeController controller = new HomeController(open);
		return Fxml.load(HomeController.class, "/com/omegabook/fx/screens/home/home.fxml", controller);
	}

	@FXML
	private void initialize() {
		EmployeeDto employee = ClientContext.employee();
		String name = employee == null ? "" : lastName(employee.name());
		greeting.setText(greetingFor(LocalTime.now()) + (name.isEmpty() ? "" : ", " + name));
		String date = TODAY.format(LocalDate.now());
		today.setText(Character.toUpperCase(date.charAt(0)) + date.substring(1));
		storeName.setText(employee == null || employee.storeName() == null ? "" : employee.storeName());
		Ui.show(!storeName.getText().isEmpty(), storeName);
		buildFigures();
		buildQuickLinks();
		Card info = new Card("Giao diện mới đang được chuyển dần",
				"Màn hình nào chưa chuyển sẽ báo \"dùng bản cũ\". Bản Swing vẫn dùng song song, cùng máy chủ và dữ liệu.");
		info.flat();
		notice.getChildren().add(info);
	}

	/** "Chào buổi sáng/chiều/tối". */
	public static String greetingFor(LocalTime time) {
		int hour = time.getHour();
		return hour < 11 ? "Chào buổi sáng" : hour < 14 ? "Chào buổi trưa" : hour < 18 ? "Chào buổi chiều"
				: "Chào buổi tối";
	}

	/** Tên gọi (chữ cuối của họ tên Việt Nam). */
	static String lastName(String fullName) {
		if (fullName == null || fullName.isBlank()) {
			return "";
		}
		String[] parts = fullName.trim().split("\\s+");
		return parts[parts.length - 1];
	}

	private void buildFigures() {
		boolean reports = ClientContext.canAnywhere(Permission.REPORT_VIEW);
		boolean cash = ClientContext.canAnywhere(Permission.CASH_VIEW);
		boolean stock = ClientContext.canAnywhere(Permission.STOCK_VIEW);
		boolean returns = ClientContext.can(Permission.RETURN_VIEW);
		if (reports) {
			KpiTile sales = tile("kpi-sales", "Doanh số hôm nay", Icons.MONEY);
			KpiTile bills = tile("kpi-bills", "Số hoá đơn", Icons.RECEIPT);
			LocalDate day = LocalDate.now();
			Tasks.call(() -> ClientContext.api().salesReport(null, day, day, ReportCompare.PREVIOUS_PERIOD,
					ReportGrouping.DAY)).onSuccess(report -> showSales(report, sales, bills)).onError(error -> {
						failed(sales);
						failed(bills);
					}).start();
		}
		if (cash) {
			KpiTile open = tile("kpi-cash", "Ca đang mở", Icons.REGISTER);
			Tasks.call(() -> ClientContext.api().cashSessions(null, null, CashSessionStatus.OPEN, false, null, null,
					0, 1)).onSuccess(page -> open.value(Formats.number(page.totalElements()))
							.caption("ở các cửa hàng bạn được xem"))
					.onError(error -> failed(open)).start();
		}
		if (stock) {
			KpiTile low = tile("kpi-low-stock", "Hàng sắp hết", Icons.STOCK_LOW);
			String store = stockStore();
			Tasks.call(() -> ClientContext.api().stockLevels(store, null, null, true, 0, 1))
					.onSuccess(page -> low.value(Formats.number(page.totalElements()))
							.caption("sản phẩm dưới tồn tối thiểu"))
					.onError(error -> failed(low)).start();
		}
		if (returns) {
			KpiTile pending = tile("kpi-returns", "Đổi trả chờ duyệt", Icons.RETURN);
			Tasks.call(() -> ClientContext.api().searchReturns(
					new ReturnQuery(null, null, ReturnStatus.PENDING, null, null, null), 0, 1))
					.onSuccess(page -> pending.value(Formats.number(page.totalElements())).caption("đơn"))
					.onError(error -> failed(pending)).start();
		}
		boolean any = reports || cash || stock || returns;
		Ui.show(any, figuresSection);
		figuresNote.setText("Chỉ hiện số liệu bạn có quyền xem");
	}

	/** Cửa hàng xem tồn: cửa hàng gốc nếu có quyền ở đó, không thì cửa hàng đầu tiên được xem. */
	private static String stockStore() {
		if (ClientContext.can(Permission.STOCK_VIEW)) {
			return ClientContext.homeStoreId();
		}
		Set<String> stores = ClientContext.storesWith(Permission.STOCK_VIEW);
		return stores.isEmpty() ? null : stores.iterator().next();
	}

	private KpiTile tile(String id, String label, org.kordamp.ikonli.Ikon icon) {
		KpiTile tile = new KpiTile(label, icon);
		tile.setId(id);
		tile.setPrefWidth(250);
		tile.setLoading(true);
		kpis.getChildren().add(tile);
		return tile;
	}

	private static void failed(KpiTile tile) {
		tile.value("—").caption("Không tải được");
	}

	private static void showSales(SalesReportDto report, KpiTile sales, KpiTile bills) {
		SalesFigures totals = report.totals();
		SalesFigures previous = report.compareTotals();
		sales.value(Formats.money(totals.salesAmount()));
		bills.value(Formats.number(totals.billCount()));
		if (previous != null) {
			sales.delta(ReportFormat.change(totals.salesAmount(), previous.salesAmount())).caption("so với hôm qua");
			bills.delta(ReportFormat.change(totals.billCount(), previous.billCount())).caption("so với hôm qua");
		}
	}

	private void buildQuickLinks() {
		for (Feature feature : QUICK) {
			if (!feature.allowed()) {
				continue;
			}
			Button link = new Button(feature.fullTitle(), Icons.of(Icons.feature(feature)));
			link.setId("quick-" + feature.name());
			link.getStyleClass().add("ob-quick-link");
			link.setMaxWidth(Double.MAX_VALUE);
			if (!Screens.isBuilt(feature)) {
				link.setTooltip(new javafx.scene.control.Tooltip("Đang chuyển sang giao diện mới"));
			}
			link.setOnAction(e -> open.accept(feature));
			quickLinks.getChildren().add(link);
		}
	}
}
