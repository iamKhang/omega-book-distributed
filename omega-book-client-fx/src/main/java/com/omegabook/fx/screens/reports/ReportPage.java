package com.omegabook.fx.screens.reports;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportText;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Khung chung của các màn hình thống kê (thay {@code ReportScreen} của bản Swing): tiêu đề, nút Làm mới / Xuất Excel,
 * bộ lọc ở trên, số liệu ở dưới. Mỗi lần đổi bộ lọc hoặc bấm Làm mới (F5), số liệu được tải trên luồng nền; chỉ kết
 * quả của lần tải mới nhất được hiển thị (kết quả về muộn của bộ lọc cũ bị bỏ), và chỉ hiển thị khi đã tải đủ. Lỗi thì
 * xoá hết số liệu cũ, hiện trạng thái lỗi có nút Thử lại (không để màn hình nửa cũ nửa mới). Trong lúc tải: thanh tiến
 * trình, ô số hiện khung xương (lần đầu), nút Xuất Excel bị khoá; các ô lọc vẫn đổi được.
 * <p>
 * Lớp con dựng phần nội dung rồi gọi {@link #start(Node)} ở cuối constructor.
 *
 * @param <D> kiểu số liệu một lần tải
 */
public abstract class ReportPage<D> extends BorderPane {

	private static final Logger LOGGER = Logger.getLogger(ReportPage.class.getName());

	protected final ReportFilterBar filterBar;
	private final Button refresh = Ui.button("Làm mới", Icons.REFRESH);
	private final Button export = Ui.primary("Xuất Excel", Icons.EXPORT);
	private final ProgressBar progress = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
	private final EmptyState errorState = new EmptyState(Icons.ERROR, "Không tải được số liệu", "");
	private final Label emptyBanner = Ui.label("", "ob-report-banner");
	private final StackPane body = new StackPane();
	private final BooleanProperty loading = new SimpleBooleanProperty(this, "loading");
	private final VBox page = new VBox();
	private Node content;
	private int request;
	private D data;
	private ReportFilter loadedFilter;
	private boolean exporting;

	/**
	 * @param withCompare báo cáo có kỳ so sánh
	 */
	protected ReportPage(String id, String title, String subtitle, Ikon icon, boolean withCompare) {
		ReportStyles.apply(this);
		setId(id);
		getStyleClass().add("ob-report");
		filterBar = new ReportFilterBar(withCompare);

		Label titleLabel = Ui.label(title, "ob-page-title");
		VBox titles = new VBox(2, titleLabel, Ui.label(subtitle, "ob-page-subtitle"));
		refresh.setId("report-refresh");
		refresh.setTooltip(new javafx.scene.control.Tooltip("Tải lại số liệu từ máy chủ (F5)"));
		export.setId("report-export");
		export.setDisable(true);
		HBox header = new HBox(Ui.SPACE_2, titles, Ui.spacer(), refresh, export);
		header.getStyleClass().add("ob-page-header");
		if (icon != null) {
			StackPane mark = new StackPane(Icons.of(icon, 22));
			mark.getStyleClass().add("ob-report-mark");
			header.getChildren().add(0, mark);
		}

		progress.setId("report-progress");
		progress.getStyleClass().add("ob-report-progress");
		progress.setMaxWidth(Double.MAX_VALUE);
		progress.visibleProperty().bind(loading);
		progress.managedProperty().bind(loading);

		Button retry = Ui.button("Thử lại", Icons.REFRESH);
		retry.setId("report-retry");
		retry.setOnAction(e -> refresh());
		errorState.action(retry);
		errorState.setId("report-error");
		Ui.show(false, errorState);
		emptyBanner.setId("report-empty");
		emptyBanner.setGraphic(Icons.of(Icons.INFO));
		emptyBanner.setWrapText(true);
		emptyBanner.setMaxWidth(Double.MAX_VALUE);
		Ui.show(false, emptyBanner);

		Card filters = new Card().body(filterBar);
		filters.getStyleClass().add("ob-report-filter-card");
		page.getStyleClass().addAll("ob-page", "ob-report-page");
		page.getChildren().addAll(header, filters, progress, emptyBanner, body);
		ScrollPane scroll = new ScrollPane(page);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		setCenter(scroll);

		refresh.setOnAction(e -> refresh());
		export.setOnAction(e -> export());
		setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.F5) {
				refresh();
				e.consume();
			}
		});
	}

	/** Đặt phần nội dung và tải lần đầu; gọi ở cuối constructor của lớp con. */
	protected final void start(Node contentNode) {
		content = contentNode;
		body.getChildren().setAll(content, errorState);
		filterBar.onChange(this::reload);
		clearContent();
		setTilesLoading(true);
		filterBar.loadStores();
		reload();
	}

	// ---------------------------------------------------------------- lớp con

	/** Tên báo cáo, ví dụ "Thống kê doanh thu" (tiêu đề file Excel). */
	protected abstract String reportTitle();

	/** Tên file Excel gợi ý, không dấu, không đuôi, ví dụ "ThongKeDoanhThu". */
	protected abstract String fileName();

	/** Gọi server (chạy nền). */
	protected abstract D fetch(ReportFilter filter) throws Exception;

	protected abstract ReportHeader header(D data);

	/** Hiển thị số liệu mới (luồng JavaFX); thay toàn bộ số liệu cũ. */
	protected abstract void render(D data, ReportFilter filter);

	/** Xoá mọi số liệu đang hiện. */
	protected abstract void clearContent();

	/** Các trang tính Excel của số liệu đang xem (đọc từ các bảng trên màn hình). */
	protected abstract List<ReportExcel.SheetData> sheets(D data, ReportFilter filter);

	/** Câu báo khi kỳ không có số liệu (dải thông tin trên nội dung), {@code null} nếu có số liệu. */
	protected String emptyMessage(D data) {
		return null;
	}

	/** Bật/tắt khung xương của các ô số (lần tải đầu). */
	protected void setTilesLoading(boolean value) {
	}

	protected static OmegaBookApi api() {
		return ClientContext.api();
	}

	/** Số liệu đang hiển thị, {@code null} nếu chưa tải được. */
	public final D data() {
		return data;
	}

	/** Bộ lọc của số liệu đang hiển thị. */
	public final ReportFilter loadedFilter() {
		return loadedFilter;
	}

	public final BooleanProperty loadingProperty() {
		return loading;
	}

	public final ReportFilterBar filterBar() {
		return filterBar;
	}

	public final Button exportButton() {
		return export;
	}

	public final EmptyState errorState() {
		return errorState;
	}

	/** Câu báo kỳ không có số liệu đang hiện, rỗng nếu không có. */
	public final String emptyText() {
		return emptyBanner.isVisible() ? emptyBanner.getText() : "";
	}

	// ---------------------------------------------------------------- tải

	/** Bấm Làm mới: kỳ chọn nhanh được tính lại theo ngày hiện tại (màn hình mở qua nửa đêm) rồi tải lại. */
	protected void refresh() {
		filterBar.applyPeriod();
		reload();
	}

	/** Tải lại theo bộ lọc đang chọn. */
	protected void reload() {
		ReportFilter filter = filterBar.filter();
		if (filter == null) {
			// Bỏ kết quả của lần tải đang chạy (nếu có): bộ lọc đã đổi
			request++;
			loading.set(false);
			showFailure(null);
			return;
		}
		int current = ++request;
		loading.set(true);
		filterBar.showLoading();
		updateExportAvailability();
		Tasks.call(() -> fetch(filter)).onSuccess(result -> {
			if (current != request) {
				return;
			}
			loading.set(false);
			try {
				setTilesLoading(false);
				render(result, filter);
				data = result;
				loadedFilter = filter;
				Ui.show(false, errorState);
				Ui.show(true, content);
				String empty = emptyMessage(result);
				emptyBanner.setText(empty == null ? "" : empty);
				Ui.show(empty != null, emptyBanner);
				filterBar.showHeader(header(result), filter.compare());
				updateExportAvailability();
			} catch (RuntimeException e) {
				LOGGER.log(Level.SEVERE, "Không hiển thị được số liệu thống kê", e);
				showFailure("Không hiển thị được số liệu: " + Toasts.message(e));
			}
		}).onError(error -> {
			if (current != request) {
				return;
			}
			loading.set(false);
			showFailure("Không tải được số liệu: " + Toasts.message(error));
			Toasts.error("Không tải được số liệu thống kê: ", error);
		}).start();
	}

	/** Đang có lần tải chưa xong (cho lớp con: đổi ô lọc riêng). */
	protected final boolean isLoading() {
		return loading.get();
	}

	/** Xoá số liệu cũ; {@code message = null}: chỉ báo lỗi bộ lọc đang hiện ở dòng trạng thái. */
	private void showFailure(String message) {
		data = null;
		loadedFilter = null;
		clearContent();
		setTilesLoading(false);
		Ui.show(false, emptyBanner);
		if (message != null) {
			filterBar.showError(message);
			errorState.set(Icons.ERROR, "Không tải được số liệu", message);
			Ui.show(false, content);
			Ui.show(true, errorState);
		} else {
			Ui.show(false, errorState);
			Ui.show(true, content);
		}
		updateExportAvailability();
	}

	// ---------------------------------------------------------------- Excel

	/** Các dòng đầu file Excel: phạm vi số liệu (cửa hàng, kỳ, so sánh). */
	protected List<String> filterLines(D current, ReportFilter filter) {
		return ReportText.describeLines(header(current),
				filterBar.withCompare() ? filter.compare() : (ReportCompare) null);
	}

	/** Có số liệu để xuất hay không; lớp con có thể thay (ví dụ theo thẻ đang mở). */
	protected boolean canExport() {
		return data != null && !loading.get();
	}

	/** Gọi lại khi điều kiện của {@link #canExport()} thay đổi. */
	protected final void updateExportAvailability() {
		export.setDisable(exporting || !canExport());
	}

	/** File Excel của số liệu đang xem, {@code null} nếu chưa có; lớp con có thể thay (ví dụ theo thẻ đang mở). */
	protected ReportExcel excel() {
		D current = data;
		ReportFilter filter = loadedFilter;
		return current == null || filter == null ? null
				: new ReportExcel(reportTitle(), filterLines(current, filter), sheets(current, filter));
	}

	/** Tên file gợi ý kèm kỳ, ví dụ "ThongKeDoanhThu_2026-12-01_2026-12-31.xlsx". */
	protected String suggestedFileName() {
		ReportFilter filter = loadedFilter;
		return filter == null ? fileName() + ".xlsx" : fileName() + "_" + filter.from() + "_" + filter.to() + ".xlsx";
	}

	private void export() {
		if (exporting) {
			return;
		}
		ReportExcel workbook;
		try {
			workbook = excel();
		} catch (RuntimeException e) {
			LOGGER.log(Level.SEVERE, "Không tạo được file Excel", e);
			Toasts.error("Không thể xuất file Excel: ", e);
			return;
		}
		if (workbook == null) {
			Toasts.info("Chưa có số liệu để xuất");
			return;
		}
		Path file = ReportFiles.picker().saveExcel(this, suggestedFileName());
		if (file == null) {
			return;
		}
		writeExcel(workbook, file);
	}

	private void writeExcel(ReportExcel workbook, Path file) {
		exporting = true;
		updateExportAvailability();
		String by = exportedBy();
		LocalDateTime now = LocalDateTime.now();
		Tasks.call(() -> {
			workbook.writeTo(file, now, by);
			return file;
		}).onSuccess(saved -> Toasts.success("Đã xuất số liệu ra " + saved.getFileName()))
				.errorPrefix("Không thể xuất file Excel: ").onFinally(() -> {
					exporting = false;
					updateExportAvailability();
				}).start();
	}

	/** Nhân viên đang đăng nhập, ghi vào file xuất. */
	public static String exportedBy() {
		EmployeeDto employee = ClientContext.isLoggedIn() ? ClientContext.employee() : null;
		return employee == null ? null : employee.employeeId() + " - " + employee.name();
	}
}
