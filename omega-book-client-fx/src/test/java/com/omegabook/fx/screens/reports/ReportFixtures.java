package com.omegabook.fx.screens.reports;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.report.CashierRow;
import com.omegabook.common.dto.report.CustomerFigures;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.DemographicRow;
import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.PaymentSummary;
import com.omegabook.common.dto.report.ProductReportDto;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.PromotionReportRow;
import com.omegabook.common.dto.report.RankRow;
import com.omegabook.common.dto.report.ReportDocumentDto;
import com.omegabook.common.dto.report.ReportDocumentsDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesPoint;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.SellerRow;
import com.omegabook.common.dto.report.SlowMoverRow;
import com.omegabook.common.dto.report.SlowMoversDto;
import com.omegabook.common.dto.report.StoreSales;
import com.omegabook.common.dto.report.TopCustomerRow;
import com.omegabook.common.dto.report.VatRateLine;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.dto.report.VoucherReportRow;
import com.omegabook.common.dto.report.VoucherVatLine;
import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.common.enums.VoucherBatchStatus;

/** Số liệu mẫu của các báo cáo thống kê (test). */
final class ReportFixtures {

	static final StoreDto HOME = new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi");
	static final StoreDto OTHER = new StoreDto("CH02", "Omega Thủ Đức", "2 Võ Văn Ngân");

	private ReportFixtures() {
	}

	static ReportHeader header(LocalDate from, LocalDate to, boolean profit, boolean compare) {
		long days = to.toEpochDay() - from.toEpochDay() + 1;
		return new ReportHeader(null, "Toàn chuỗi", true, from, to, to, compare ? from.minusDays(days) : null,
				compare ? from.minusDays(1) : null, profit);
	}

	static SalesFigures figures(int bills, double revenue, Double profit) {
		return new SalesFigures(bills, bills * 2, 1, 1, 0, revenue * 1.2, 10, 5, revenue * 1.1, 100, 0,
				revenue * 1.08, revenue * 0.08, revenue, profit == null ? null : revenue,
				profit == null ? null : 0.0, profit == null ? null : revenue - profit, profit, 20);
	}

	/** Báo cáo doanh thu theo ngày: mỗi ngày {@code revenues[i]}; kỳ so sánh (nếu có) bằng một nửa. */
	static SalesReportDto sales(LocalDate from, boolean profit, boolean compare, int stores, double... revenues) {
		LocalDate to = from.plusDays(revenues.length - 1);
		List<SalesPoint> series = new ArrayList<>();
		List<SalesPoint> compareSeries = new ArrayList<>();
		double total = 0;
		int bills = 0;
		for (int i = 0; i < revenues.length; i++) {
			LocalDate day = from.plusDays(i);
			series.add(new SalesPoint(day, day, figures(i + 1, revenues[i], profit ? revenues[i] * 0.3 : null)));
			compareSeries.add(new SalesPoint(day.minusDays(revenues.length), day.minusDays(revenues.length),
					figures(1, revenues[i] / 2, profit ? revenues[i] * 0.1 : null)));
			total += revenues[i];
			bills += i + 1;
		}
		SalesFigures totals = figures(bills, total, profit ? total * 0.3 : null);
		SalesFigures before = compare ? figures(revenues.length, total / 2, profit ? total * 0.1 : null) : null;
		List<StoreSales> byStore = new ArrayList<>();
		byStore.add(new StoreSales("CH01", "Omega Quận 1", figures(bills, total * 0.6, null)));
		if (stores > 1) {
			byStore.add(new StoreSales("CH02", "Omega Thủ Đức", figures(0, total * 0.4, null)));
		}
		return new SalesReportDto(header(from, to, profit, compare), ReportGrouping.DAY, totals, before, series,
				compare ? compareSeries : null, byStore,
				List.of(new VatRateLine(0.0, 100, 0, 100), new VatRateLine(8.0, total * 1.08, total * 0.08, total)),
				new PaymentSummary(3, 300_000, 2, 200_000, 10_000, 0, 5_000, 1));
	}

	static ReportDocumentsDto documents(LocalDate from, LocalDate to, boolean truncated) {
		return new ReportDocumentsDto(header(from, to, true, false), List.of(
				new ReportDocumentDto(false, "HD0001", from.atTime(9, 0), "Omega Quận 1", "Nguyễn Văn An", "Lê Thu",
						false, 108_000, 100_000, 30_000.0),
				new ReportDocumentDto(true, "DT0001", from.atTime(15, 0), "Omega Quận 1", "Nguyễn Văn An", null,
						null, -54_000, -50_000, null)),
				truncated);
	}

	static ProductReportDto products(LocalDate from, LocalDate to, boolean profit) {
		List<ProductSalesRow> rows = List.of(
				new ProductSalesRow("SP1", "Dế Mèn phiêu lưu ký", ProductKind.BOOK, BookCategory.CHILDRENS_BOOK, null,
						"NXB Kim Đồng", null, 10, 1, 900_000, 830_000, profit ? 830_000.0 : null,
						profit ? 500_000.0 : null, profit ? 330_000.0 : null, 4),
				new ProductSalesRow("SP2", "Nhà giả kim", ProductKind.BOOK, BookCategory.LITERATURE, null,
						"nxb  kim đồng", null, 5, 0, 500_000, 460_000, profit ? 460_000.0 : null,
						profit ? 300_000.0 : null, profit ? 160_000.0 : null, 7),
				new ProductSalesRow("SP3", "Bút bi Thiên Long", ProductKind.STATIONERY, null, StationeryType.PEN,
						null, "Thiên Long", 40, 2, 200_000, 185_000, null, null, null, 120));
		return new ProductReportDto(header(from, to, profit, false), rows);
	}

	static SlowMoversDto slowMovers(int days, boolean profit) {
		return new SlowMoversDto(null, "Toàn chuỗi", days, LocalDate.of(2026, 9, 1), profit, List.of(
				new SlowMoverRow("CH01", "Omega Quận 1", "SP9", "Sách cũ", ProductKind.BOOK, 3, null,
						LocalDateTime.of(2026, 5, 1, 8, 0), profit ? 150_000.0 : null),
				new SlowMoverRow("CH01", "Omega Quận 1", "SP8", "Thước kẻ", ProductKind.STATIONERY, 12,
						LocalDateTime.of(2026, 6, 1, 8, 0), null, profit ? 60_000.0 : null)));
	}

	static PromotionReportDto promotions(LocalDate from, LocalDate to) {
		List<PromotionReportRow> rows = new ArrayList<>();
		for (int i = 1; i <= 12; i++) {
			rows.add(new PromotionReportRow("KM" + i, "Chương trình " + i,
					i % 2 == 0 ? PromotionKind.ORDER : PromotionKind.PRODUCT, i, i * 2, i * 1000.0, i * 10_000.0));
		}
		return new PromotionReportDto(header(from, to, false, false), rows, 30, 900_000, 70, 1_400_000);
	}

	static VoucherReportDto vouchers(LocalDate from, LocalDate to) {
		return new VoucherReportDto(header(from, to, false, false), List.of(
				new VoucherReportRow("DV1", "Tết", VoucherBatchStatus.ACTIVE, 100, 80, 20, 3, 1, 20, 400_000,
						4_000_000),
				new VoucherReportRow("DV2", "Sinh nhật", VoucherBatchStatus.ACTIVE, 50, 20, 5, 0, 0, 5, 50_000,
						600_000)),
				25, 4_600_000, 450_000, 75, 3_000_000,
				List.of(new VoucherVatLine(0.0, 100_000), new VoucherVatLine(8.0, 350_000)));
	}

	static CustomerFigures customerFigures(int bills, int members, int customers, int repeat) {
		return new CustomerFigures(bills, members, bills * 100_000.0, members * 100_000.0, customers,
				customers / 2, customers - customers / 2, repeat);
	}

	static CustomerReportDto customers(LocalDate from, LocalDate to, boolean compare) {
		return new CustomerReportDto(header(from, to, false, compare), customerFigures(100, 48, 40, 10),
				compare ? customerFigures(100, 45, 30, 6) : null,
				List.of(new RankRow(CustomerRank.GOLD, 5, 20, 2_000_000), new RankRow(CustomerRank.NOTHING, 30, 40,
						1_500_000), new RankRow(CustomerRank.SILVER, 5, 8, 800_000)),
				List.of(new DemographicRow(Gender.FEMALE, AgeGroup.FROM_18_TO_40, 20, 2_500_000),
						new DemographicRow(Gender.MALE, AgeGroup.OVER_40, 10, 1_000_000),
						new DemographicRow(Gender.MALE, null, 5, 300_000),
						new DemographicRow(null, AgeGroup.UNDER_18, 5, 500_000)),
				List.of(new TopCustomerRow("Lê Thu", "090****123", CustomerRank.GOLD, 8, 1_200_000,
						LocalDateTime.of(2026, 12, 10, 10, 0)),
						new TopCustomerRow("Trần Minh", "091****456", CustomerRank.SILVER, 3, 500_000,
								LocalDateTime.of(2026, 12, 9, 10, 0))));
	}

	static EmployeeReportDto employees(LocalDate from, LocalDate to, boolean profit, boolean cashiers) {
		return new EmployeeReportDto(header(from, to, profit, false), List.of(
				new SellerRow("NV0002", "Trần Bình", "Omega Quận 1", 10, 40, 80, 4_000_000, 100_000, 50_000,
						3_600_000, profit ? 1_000_000.0 : null),
				new SellerRow("NV0001", "Nguyễn Văn An", "Omega Quận 1", 12, 60, 100, 6_000_000, 200_000, 0,
						5_400_000, profit ? 1_500_000.0 : null)),
				cashiers ? List.of(new CashierRow("NV0001", "Nguyễn Văn An", "Omega Quận 1", 10, 9, 5_000, 2_000, 1))
						: null);
	}
}
