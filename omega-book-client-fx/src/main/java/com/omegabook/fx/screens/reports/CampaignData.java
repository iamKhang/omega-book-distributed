package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

import com.omegabook.client.format.Formats;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportText;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.PromotionReportRow;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.dto.report.VoucherReportRow;
import com.omegabook.common.dto.report.VoucherVatLine;

/**
 * Số liệu của thống kê khuyến mãi và voucher (không dính giao diện): so sánh hoá đơn có / không có, tiền giảm theo
 * thuế suất, điểm biểu đồ.
 */
public final class CampaignData {

	/** Số chương trình / đợt nhiều nhất trên biểu đồ tiền giảm (đủ danh sách ở bảng). */
	public static final int CHART_LIMIT = 10;

	private CampaignData() {
	}

	/** Một dòng so sánh hoá đơn có / không có khuyến mãi (voucher). */
	public record BillGroup(String label, int bills, Double billShare, double sales) {

		public Double average() {
			return bills == 0 ? null : sales / bills;
		}
	}

	/** Một dòng tiền giảm theo thuế suất (hoặc dòng tổng). */
	public record VatRow(String label, double amount) {
	}

	/** Hai dòng có / không có và dòng tổng (thứ ba). */
	public static List<BillGroup> billGroups(String withLabel, int withBills, double withSales, String withoutLabel,
			int withoutBills, double withoutSales) {
		int bills = withBills + withoutBills;
		return List.of(new BillGroup(withLabel, withBills, ReportFormat.share(withBills, bills), withSales),
				new BillGroup(withoutLabel, withoutBills, ReportFormat.share(withoutBills, bills), withoutSales),
				new BillGroup("Tổng", bills, bills == 0 ? null : 100.0, withSales + withoutSales));
	}

	public static List<BillGroup> promotionGroups(PromotionReportDto data) {
		return billGroups("Có khuyến mãi", data.billsWithPromotion(), data.salesWithPromotion(),
				"Không có khuyến mãi", data.billsWithoutPromotion(), data.salesWithoutPromotion());
	}

	public static List<BillGroup> voucherGroups(VoucherReportDto data) {
		return billGroups("Có dùng mã voucher", data.billsWithVoucher(), data.salesWithVoucher(),
				"Không dùng mã voucher", data.billsWithoutVoucher(), data.salesWithoutVoucher());
	}

	/** Biểu đồ tròn số hoá đơn có / không có (hai dòng đầu). */
	public static List<ReportChart.Series> billPie(List<BillGroup> groups) {
		List<ChartPoint> points = new ArrayList<>();
		for (BillGroup group : groups.subList(0, 2)) {
			points.add(new ChartPoint(group.label(), group.bills(), group.label() + ": "
					+ Formats.number(group.bills()) + " hoá đơn"
					+ (group.billShare() == null ? "" : " (" + ReportFormat.percent(group.billShare()) + ")")
					+ "\nDoanh số: " + ReportFormat.money(group.sales())));
		}
		return List.of(new ReportChart.Series("Số hoá đơn", points));
	}

	public static List<VatRow> vatRows(VoucherReportDto data) {
		List<VatRow> rows = new ArrayList<>();
		for (VoucherVatLine line : data.discountByVat() == null ? List.<VoucherVatLine>of() : data.discountByVat()) {
			rows.add(new VatRow(ReportText.voucherVatRate(line.rate()), line.discountAmount()));
		}
		return rows;
	}

	public static double promotionDiscount(PromotionReportDto data) {
		return data.rows().stream().mapToDouble(PromotionReportRow::discountAmount).sum();
	}

	public static List<ReportChart.Series> promotionChart(PromotionReportDto data) {
		return topDiscount(data.rows(), PromotionReportRow::discountAmount,
				row -> row.name() == null ? row.promotionId() : row.name(),
				row -> row.promotionId() + " · " + Formats.number(row.billCount()) + " hoá đơn");
	}

	public static List<ReportChart.Series> voucherChart(VoucherReportDto data) {
		return topDiscount(data.rows(), VoucherReportRow::discountAmount,
				row -> row.name() == null ? row.batchId() : row.name(),
				row -> row.batchId() + " · đã dùng " + Formats.number(row.used()) + " mã");
	}

	/** {@value #CHART_LIMIT} dòng tiền giảm nhiều nhất, lớn nhất trước (dòng giảm 0 bỏ qua). */
	static <T> List<ReportChart.Series> topDiscount(List<T> rows, ToDoubleFunction<T> discount,
			java.util.function.Function<T, String> name, java.util.function.Function<T, String> detail) {
		List<T> sorted = rows.stream().filter(row -> discount.applyAsDouble(row) > 0)
				.sorted(Comparator.comparingDouble(discount).reversed()).toList();
		List<ChartPoint> points = new ArrayList<>();
		for (T row : sorted) {
			double value = discount.applyAsDouble(row);
			points.add(new ChartPoint(name.apply(row), value,
					name.apply(row) + "\nTiền giảm: " + ReportFormat.money(value) + "\n" + detail.apply(row)));
		}
		return List.of(new ReportChart.Series("Tiền giảm",
				ChartPoint.top(ChartPoint.uniqueCategories(points), CHART_LIMIT)));
	}

	/** Ghi chú dưới biểu đồ khi bị cắt bớt, rỗng nếu đủ. */
	public static String limitNote(int total, String unit) {
		return total > CHART_LIMIT ? "Biểu đồ hiện " + CHART_LIMIT + " " + unit + " giảm nhiều nhất trên tổng số "
				+ total + "; đủ danh sách ở bảng bên dưới" : "";
	}
}
