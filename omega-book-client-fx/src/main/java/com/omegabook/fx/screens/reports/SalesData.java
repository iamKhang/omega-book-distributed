package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.report.ReportDelta;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportText;
import com.omegabook.common.dto.report.PaymentSummary;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.StoreSales;
import com.omegabook.common.dto.report.VatRateLine;
import com.omegabook.common.enums.ReportCompare;

/**
 * Chuyển số liệu doanh thu server trả về thành dòng bảng, điểm biểu đồ, ô số (không dính giao diện, để test riêng).
 */
public final class SalesData {

	private SalesData() {
	}

	/**
	 * Một dòng của bảng theo thời gian hoặc theo cửa hàng.
	 *
	 * @param point   khoảng ngày (dòng theo thời gian), {@code null} với dòng cửa hàng, dòng tổng
	 * @param compare số liệu của nhóm tương ứng trong kỳ so sánh, {@code null} nếu không có
	 */
	public record Line(String label, SalesPoint point, SalesFigures figures, String compareLabel,
			SalesFigures compare) {

		public Double revenueChange() {
			return compare == null ? null : ReportFormat.change(figures.netRevenue(), compare.netRevenue());
		}
	}

	public record VatLine(String label, double netSalesAmount, double netRevenue, double vat) {
	}

	public record PaymentLine(String label, Integer count, Double amount) {
	}

	/** Ô số: tiêu đề, giá trị, dòng phụ, so sánh. */
	public record Tile(String value, String detail, ReportDelta delta) {
	}

	/** Dòng bảng theo thời gian, cột kỳ so sánh lấy đúng nhóm cùng vị trí. */
	public static List<Line> periodLines(SalesReportDto data) {
		List<SalesPoint> series = data.series() == null ? List.of() : data.series();
		List<SalesPoint> compareSeries = data.compareSeries() == null ? List.of() : data.compareSeries();
		List<Line> lines = new ArrayList<>();
		for (int i = 0; i < series.size(); i++) {
			SalesPoint point = series.get(i);
			SalesPoint other = i < compareSeries.size() ? compareSeries.get(i) : null;
			lines.add(new Line(ReportText.tableLabel(data.grouping(), point), point, point.figures(),
					other == null ? null : ReportFormat.range(other.from(), other.to()),
					other == null ? null : other.figures()));
		}
		return lines;
	}

	public static Line totalLine(SalesReportDto data) {
		boolean comparing = data.compareTotals() != null;
		return new Line("Tổng", null, data.totals(),
				comparing ? ReportFormat.range(data.header().compareFrom(), data.header().compareTo()) : null,
				data.compareTotals());
	}

	/** Bảng theo cửa hàng: chỉ khi xem nhiều hơn một cửa hàng. */
	public static List<Line> storeLines(SalesReportDto data) {
		List<StoreSales> stores = data.byStore() == null ? List.of() : data.byStore();
		if (stores.size() <= 1) {
			return List.of();
		}
		return stores.stream().map(store -> new Line(
				store.storeName() == null ? "Không rõ cửa hàng" : store.storeName(), null, store.figures(), null, null))
				.toList();
	}

	public static List<VatLine> vatLines(SalesReportDto data) {
		List<VatLine> vat = new ArrayList<>();
		for (VatRateLine line : data.byVatRate() == null ? List.<VatRateLine>of() : data.byVatRate()) {
			vat.add(new VatLine(ReportText.salesVatRate(line.rate()), line.netSalesAmount(), line.netRevenue(),
					line.vat()));
		}
		return vat;
	}

	public static VatLine vatTotal(SalesReportDto data) {
		SalesFigures totals = data.totals();
		return new VatLine("Tổng", totals.netSalesAmount(), totals.netRevenue(), totals.vat());
	}

	public static List<PaymentLine> paymentLines(SalesReportDto data) {
		PaymentSummary payments = data.payments();
		return payments == null ? List.of() : List.of(
				new PaymentLine("Hoá đơn thanh toán tiền mặt", payments.cashBills(), payments.cashSales()),
				new PaymentLine("Hoá đơn thanh toán ATM", payments.atmBills(), payments.atmSales()),
				new PaymentLine("Hoá đơn chuyển khoản PayOS", payments.payosBills(), payments.payosSales()),
				new PaymentLine("Hoá đơn ví MoMo", payments.momoBills(), payments.momoSales()),
				new PaymentLine("Khách trả thêm khi đổi hàng bằng tiền mặt", null, payments.exchangeCash()),
				new PaymentLine("Khách trả thêm khi đổi hàng bằng ATM", null, payments.exchangeAtm()),
				new PaymentLine("Hoàn tiền đã chuyển khoản cho khách trong kỳ", null, payments.refundsTransferred()),
				new PaymentLine("Hoàn tiền qua ví MoMo trong kỳ", null, payments.refundsGateway()),
				new PaymentLine("Đơn đổi trả đang chờ duyệt (hiện tại, chưa tính vào doanh thu)",
						payments.pendingReturns(), null));
	}

	/**
	 * Hai chuỗi của biểu đồ doanh thu thuần: kỳ này và (khi so sánh) kỳ so sánh, cùng nhóm trên trục. Điểm kỳ so sánh
	 * không có nhóm tương ứng (29–31/3 so với tháng 2) vẽ 0 và ghi rõ trong chú thích. Chỉ số điểm là vị trí trong
	 * chuỗi kỳ này (bấm để xem chứng từ).
	 */
	public static List<ReportChart.Series> chartSeries(SalesReportDto data, ReportCompare compare) {
		List<SalesPoint> series = data.series() == null ? List.of() : data.series();
		List<SalesPoint> compareSeries = data.compareSeries() == null ? List.of() : data.compareSeries();
		boolean sameYear = ReportText.sameYear(series);
		boolean comparing = data.compareTotals() != null;
		List<ChartPoint> now = new ArrayList<>();
		List<ChartPoint> before = new ArrayList<>();
		for (int i = 0; i < series.size(); i++) {
			SalesPoint point = series.get(i);
			String category = ReportText.chartLabel(data.grouping(), point, sameYear);
			double value = point.figures().netRevenue();
			now.add(new ChartPoint(category, value, ReportFormat.range(point.from(), point.to()) + "\nDoanh thu thuần: "
					+ ReportFormat.money(value) + "\n" + Formats.number(point.figures().billCount())
					+ " hoá đơn · bấm để xem chứng từ", i));
			if (comparing) {
				SalesPoint other = i < compareSeries.size() ? compareSeries.get(i) : null;
				double previous = other == null ? 0 : other.figures().netRevenue();
				before.add(new ChartPoint(category, previous, other == null ? "Không có ngày tương ứng"
						: ReportFormat.range(other.from(), other.to()) + "\nDoanh thu thuần: "
								+ ReportFormat.money(previous),
						i));
			}
		}
		List<ChartPoint> unique = ChartPoint.uniqueCategories(now);
		List<ReportChart.Series> result = new ArrayList<>();
		result.add(new ReportChart.Series("Kỳ này", unique));
		if (comparing) {
			List<ChartPoint> renamed = new ArrayList<>();
			for (int i = 0; i < before.size(); i++) {
				ChartPoint p = before.get(i);
				renamed.add(new ChartPoint(unique.get(i).category(), p.value(), p.tooltip(), p.index()));
			}
			result.add(new ReportChart.Series(compare == null ? "Kỳ so sánh" : compare.displayName(), renamed));
		}
		return result;
	}

	/** Tỉ trọng tiền mặt / ATM / PayOS / MoMo của hoá đơn (biểu đồ tròn; cổng chỉ hiện khi có). */
	public static List<ReportChart.Series> paymentSeries(SalesReportDto data) {
		PaymentSummary payments = data.payments();
		if (payments == null) {
			return List.of();
		}
		double total = payments.cashSales() + payments.atmSales() + payments.payosSales() + payments.momoSales();
		List<ChartPoint> points = new java.util.ArrayList<>(List.of(
				pie("Tiền mặt", payments.cashSales(), payments.cashBills(), total),
				pie("ATM", payments.atmSales(), payments.atmBills(), total)));
		if (payments.payosBills() > 0) {
			points.add(pie("PayOS", payments.payosSales(), payments.payosBills(), total));
		}
		if (payments.momoBills() > 0) {
			points.add(pie("MoMo", payments.momoSales(), payments.momoBills(), total));
		}
		return List.of(new ReportChart.Series("Thanh toán", points));
	}

	static ChartPoint pie(String name, double amount, int count, double total) {
		Double share = ReportFormat.share(amount, total);
		return new ChartPoint(name, amount, name + ": " + ReportFormat.money(amount) + " · "
				+ Formats.number(count) + " hoá đơn" + (share == null ? "" : " · " + ReportFormat.percent(share)));
	}

	// ---------------------------------------------------------------- ô số

	public static Tile revenue(SalesFigures now, SalesFigures before) {
		return new Tile(ReportFormat.money(now.netRevenue()), "Gồm VAT: " + ReportFormat.money(now.netSalesAmount()),
				ReportDelta.money(now.netRevenue(), before == null ? null : before.netRevenue(), true));
	}

	public static Tile bills(SalesFigures now, SalesFigures before) {
		return new Tile(ReportFormat.number(now.billCount()),
				ReportFormat.number(now.returnCount()) + " đơn đổi trả đã duyệt",
				ReportDelta.count(now.billCount(), before == null ? null : (long) before.billCount(), true));
	}

	public static Tile average(SalesFigures now, SalesFigures before) {
		return new Tile(ReportFormat.money(now.averageBill()), "Doanh số bán gồm VAT",
				ReportDelta.money(now.averageBill(), before == null ? null : before.averageBill(), true));
	}

	public static Tile quantity(SalesFigures now, SalesFigures before) {
		return new Tile(ReportFormat.decimal(now.averageQuantity(), 2),
				"Tổng: " + ReportFormat.number(now.quantitySold()) + " sản phẩm",
				ReportDelta.decimal(now.averageQuantity(), before == null ? null : before.averageQuantity(), 2, true));
	}

	public static Tile returns(SalesFigures now, SalesFigures before) {
		Double share = ReportFormat.share(now.returnAmount(), now.salesAmount());
		return new Tile(ReportFormat.money(now.returnAmount()),
				share == null ? "" : ReportFormat.percent(share) + " doanh số bán",
				ReportDelta.money(now.returnAmount(), before == null ? null : before.returnAmount(), false));
	}

	/** Lợi nhuận gộp; {@code null} khi không có quyền xem. */
	public static Tile profit(SalesFigures now, SalesFigures before) {
		if (now.grossProfit() == null) {
			return null;
		}
		Double margin = now.grossMargin();
		return new Tile(ReportFormat.money(now.grossProfit()),
				margin == null ? "" : "Tỉ suất " + ReportFormat.percent(margin),
				ReportDelta.money(now.grossProfit(), before == null ? null : before.grossProfit(), true));
	}

	/** Cảnh báo doanh thu chưa có giá vốn, {@code null} nếu không cần. */
	public static String uncostedWarning(SalesFigures totals, boolean profit) {
		if (!profit || !ReportFormat.nonZero(totals.uncostedRevenue())) {
			return null;
		}
		return "Doanh thu chưa có giá vốn: " + ReportFormat.money(totals.uncostedRevenue())
				+ " (hoá đơn trước khi có thẻ kho, sản phẩm chưa từng nhập): không tính vào giá vốn, lợi nhuận gộp"
				+ " và tỉ suất lợi nhuận";
	}
}
