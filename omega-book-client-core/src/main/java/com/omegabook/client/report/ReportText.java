package com.omegabook.client.report;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;

/**
 * Chữ dùng chung của các màn hình thống kê, không phụ thuộc giao diện (chép từ bản Swing để bản JavaFX dùng chung):
 * mô tả phạm vi số liệu, kiểm tra kỳ, nhãn thuế suất, nhãn khoảng ngày theo cách nhóm, tên hạng.
 */
public final class ReportText {

	private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");
	private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yy");
	private static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MM/yyyy");

	/** Tên nhóm không rõ (khách chưa có ngày sinh, sản phẩm chưa có nhóm...). */
	public static final String UNKNOWN = "Không rõ";

	private ReportText() {
	}

	/**
	 * Lỗi của kỳ đang chọn, {@code null} nếu kỳ hợp lệ: thiếu ngày, ngày đầu sau ngày cuối, dài quá
	 * {@link ReportPeriod#MAX_DAYS} ngày.
	 */
	public static String periodProblem(LocalDate from, LocalDate to) {
		if (from == null || to == null) {
			return "Chọn ngày bắt đầu và ngày kết thúc của kỳ";
		}
		if (from.isAfter(to)) {
			return "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc";
		}
		if (new ReportPeriod.Range(from, to).days() > ReportPeriod.MAX_DAYS) {
			return "Kỳ thống kê dài tối đa " + ReportPeriod.MAX_DAYS + " ngày";
		}
		return null;
	}

	/**
	 * Các dòng mô tả phạm vi số liệu server đã trả về (dòng trạng thái, đầu file Excel), ví dụ "Cửa hàng: Toàn chuỗi",
	 * "Kỳ: 01/12/2026 – 31/12/2026 (số liệu tới 14/12/2026)", "So sánh: Kỳ trước (01/11/2026 – 14/11/2026)".
	 *
	 * @param compare kỳ so sánh đã chọn; {@code null} với báo cáo không có so sánh
	 */
	public static List<String> describeLines(ReportHeader header, ReportCompare compare) {
		List<String> lines = new ArrayList<>();
		lines.add("Cửa hàng: " + Formats.text(header.storeName()));
		String period = "Kỳ: " + ReportFormat.range(header.from(), header.to());
		if (header.effectiveTo() != null && header.to() != null && header.effectiveTo().isBefore(header.to())) {
			period += " (số liệu tới " + Formats.date(header.effectiveTo()) + ")";
		}
		lines.add(period);
		if (compare != null) {
			String text = "So sánh: " + compare.displayName();
			if (compare != ReportCompare.NONE && header.compareFrom() != null) {
				text += " (" + ReportFormat.range(header.compareFrom(), header.compareTo()) + ")";
			}
			lines.add(text);
		}
		return lines;
	}

	/** Thuế suất của bảng doanh thu: {@code null} là chứng từ cũ thiếu dòng hoặc thuế suất. */
	public static String salesVatRate(Double rate) {
		if (rate == null) {
			return "Không rõ thuế suất";
		}
		return rate == 0 ? "Không chịu thuế" : ReportFormat.decimal(rate, 1) + "%";
	}

	/** Thuế suất của bảng tiền voucher đã giảm. */
	public static String voucherVatRate(Double rate) {
		if (rate == null) {
			return "Không rõ thuế suất";
		}
		return rate == 0 ? "0% / không chịu thuế" : ReportFormat.decimal(rate, 1) + "%";
	}

	/** Nhãn ngắn trên trục biểu đồ: ngày/tháng (thêm năm nếu kỳ qua hai năm) hoặc tháng/năm. */
	public static String chartLabel(ReportGrouping grouping, SalesPoint point, boolean sameYear) {
		return switch (grouping) {
		case MONTH -> MONTH_YEAR.format(point.from());
		case DAY, WEEK -> (sameYear ? DAY_MONTH : DAY_MONTH_YEAR).format(point.from());
		};
	}

	/** Nhãn đầy đủ ở bảng theo thời gian; tháng không trọn vẹn ghi thêm khoảng ngày. */
	public static String tableLabel(ReportGrouping grouping, SalesPoint point) {
		return switch (grouping) {
		case DAY -> Formats.date(point.from());
		case WEEK -> ReportFormat.range(point.from(), point.to());
		case MONTH -> "Tháng " + MONTH_YEAR.format(point.from())
				+ (point.from().getDayOfMonth() != 1 || point.to().plusDays(1).getDayOfMonth() != 1
						? " (" + ReportFormat.range(point.from(), point.to()) + ")"
						: "");
		};
	}

	/** Mọi điểm của chuỗi nằm trong cùng một năm (nhãn trục không cần ghi năm). */
	public static boolean sameYear(List<SalesPoint> series) {
		return series.isEmpty() || series.get(0).from().getYear() == series.get(series.size() - 1).to().getYear();
	}

	/** Tên hạng thành viên; {@code null} là "Không rõ". */
	public static String rankName(CustomerRank rank) {
		if (rank == null) {
			return UNKNOWN;
		}
		return rank == CustomerRank.NOTHING ? "Chưa có hạng" : rank.displayName();
	}
}
