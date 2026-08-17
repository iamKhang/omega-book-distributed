package com.omegabook.client.report;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.enums.ReportCompare;

/**
 * Khung chung của các màn hình thống kê: bộ lọc ở trên, số liệu ở giữa. Mỗi lần đổi bộ lọc hoặc bấm Làm mới, số liệu
 * được tải trên luồng nền; chỉ kết quả của lần tải mới nhất được hiển thị, và chỉ hiển thị khi đã tải đủ (lỗi thì xoá
 * hết số liệu cũ và báo lỗi, không để màn hình nửa cũ nửa mới).
 * <p>
 * Lớp con dựng phần nội dung rồi gọi {@link #start(JComponent)} ở cuối constructor.
 *
 * @param <D> kiểu số liệu một lần tải
 */
public abstract class ReportScreen<D> extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final Logger LOGGER = Logger.getLogger(ReportScreen.class.getName());

	protected final transient OmegaBookApi api = ClientContext.api();
	protected final ReportFilterBar filterBar;
	private int request;
	private transient D data;
	private transient ReportFilter loadedFilter;

	/** @param withCompare báo cáo có kỳ so sánh */
	protected ReportScreen(boolean withCompare) {
		super(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		filterBar = new ReportFilterBar(withCompare);
		add(Ui.titled("Lọc", filterBar), BorderLayout.NORTH);
	}

	/** Đặt phần nội dung và tải lần đầu; gọi ở cuối constructor của lớp con. */
	protected final void start(JComponent content) {
		add(content, BorderLayout.CENTER);
		filterBar.onChange(this::reload);
		filterBar.onRefresh(this::reload);
		filterBar.onExport(this::export);
		clearContent();
		filterBar.loadStores();
		reload();
	}

	/** Tên báo cáo, ví dụ "Thống kê doanh thu" (tiêu đề file Excel). */
	protected abstract String reportTitle();

	/** Tên file Excel gợi ý, không dấu, không đuôi, ví dụ "ThongKeDoanhThu". */
	protected abstract String fileName();

	/** Gọi server (chạy nền). */
	protected abstract D fetch(ReportFilter filter) throws Exception;

	protected abstract ReportHeader header(D data);

	/** Hiển thị số liệu mới (EDT); thay toàn bộ số liệu cũ. */
	protected abstract void render(D data, ReportFilter filter);

	/** Xoá mọi số liệu đang hiện. */
	protected abstract void clearContent();

	/** Các trang tính Excel của số liệu đang xem (EDT, đọc từ các bảng trên màn hình). */
	protected abstract List<ReportExcel.SheetData> sheets(D data, ReportFilter filter);

	/** Số liệu đang hiển thị, {@code null} nếu chưa tải được. */
	protected final D data() {
		return data;
	}

	/** Bộ lọc của số liệu đang hiển thị. */
	protected final ReportFilter loadedFilter() {
		return loadedFilter;
	}

	/** Tải lại theo bộ lọc đang chọn. */
	protected void reload() {
		ReportFilter filter = filterBar.filter();
		if (filter == null) {
			// Bỏ qua kết quả của lần tải đang chạy (nếu có): bộ lọc đã đổi
			request++;
			finishLoading();
			showFailure(null);
			return;
		}
		int current = ++request;
		filterBar.setBusy(true);
		setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
		Background.run(() -> fetch(filter), result -> {
			if (current != request) {
				return;
			}
			finishLoading();
			try {
				render(result, filter);
				data = result;
				loadedFilter = filter;
				filterBar.showHeader(header(result), filter.compare());
				updateExportAvailability();
			} catch (RuntimeException e) {
				LOGGER.log(Level.SEVERE, "Không hiển thị được số liệu thống kê", e);
				showFailure("Không hiển thị được số liệu: " + Toasts.message(e));
				Toasts.error("Không hiển thị được số liệu: ", e);
			}
		}, error -> {
			if (current != request) {
				return;
			}
			finishLoading();
			showFailure("Không tải được số liệu: " + Toasts.message(error));
			Toasts.error("Không tải được số liệu thống kê: ", error);
		});
	}

	private void finishLoading() {
		filterBar.setBusy(false);
		setCursor(Cursor.getDefaultCursor());
	}

	/** Xoá số liệu cũ; {@code message = null}: giữ thông báo lỗi bộ lọc đang hiện. */
	private void showFailure(String message) {
		data = null;
		loadedFilter = null;
		clearContent();
		updateExportAvailability();
		if (message != null) {
			filterBar.showError(message);
		}
	}

	/** Các dòng đầu file Excel: phạm vi số liệu (cửa hàng, kỳ, so sánh). */
	protected List<String> filterLines(D current, ReportFilter filter) {
		return ReportFilterBar.describeLines(header(current),
				filterBar.withCompare() ? filter.compare() : (ReportCompare) null);
	}

	/** Có số liệu để xuất hay không (bật nút Xuất Excel); lớp con có thể thay (ví dụ theo thẻ đang mở). */
	protected boolean canExport() {
		return data != null;
	}

	/** Gọi lại khi điều kiện của {@link #canExport()} thay đổi. */
	protected final void updateExportAvailability() {
		filterBar.setExportAvailable(canExport());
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
		return filter == null ? fileName() + ".xlsx"
				: fileName() + "_" + filter.from() + "_" + filter.to() + ".xlsx";
	}

	private void export() {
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
		Path file = ExcelChooser.chooseSaveFile(this, suggestedFileName());
		if (file == null) {
			return;
		}
		String exportedBy = exportedBy();
		LocalDateTime now = LocalDateTime.now();
		Background.run(() -> {
			workbook.writeTo(file, now, exportedBy);
			return file;
		}, saved -> Toasts.success("Đã xuất số liệu ra " + saved.getFileName()),
				error -> Toasts.error("Không thể xuất file Excel: ", error));
	}

	/** Nhân viên đang đăng nhập, ghi vào file xuất. */
	public static String exportedBy() {
		EmployeeDto employee = ClientContext.employee();
		return employee == null ? null : employee.employeeId() + " - " + employee.name();
	}
}
