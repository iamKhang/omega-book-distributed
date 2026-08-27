package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.omegabook.client.format.Formats;
import com.omegabook.client.report.ReportDelta;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportText;
import com.omegabook.common.dto.report.CustomerFigures;
import com.omegabook.common.dto.report.DemographicRow;
import com.omegabook.common.dto.report.RankRow;
import com.omegabook.common.dto.report.TopCustomerRow;
import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.fx.screens.reports.SalesData.Tile;

/**
 * Số liệu thống kê khách hàng (không dính giao diện): ô số có so sánh (tỉ lệ so bằng điểm %), bảng theo hạng (theo
 * thứ tự hạng), theo giới tính × nhóm tuổi (đủ mọi nhóm, thêm "Không rõ"), khách mua nhiều nhất, điểm biểu đồ.
 */
public final class CustomerData {

	private CustomerData() {
	}

	/** Một dòng theo hạng (hoặc dòng tổng). */
	public record RankLine(String label, int customers, int bills, double revenue, Double share) {

		public Double averageBill() {
			return bills == 0 ? null : revenue / bills;
		}
	}

	/** Một nhóm giới tính × tuổi (hoặc dòng tổng). */
	public record GroupLine(String gender, String ageGroup, int customers, Double customerShare, double revenue) {

		public Double revenuePerCustomer() {
			return customers == 0 ? null : revenue / customers;
		}

		public String label() {
			return gender + " · " + ageGroup;
		}
	}

	/** Dòng bảng khách mua nhiều nhất, có số thứ tự. */
	public record TopLine(int no, TopCustomerRow row) {
	}

	/** Bảng (các dòng và dòng tổng, {@code null} khi không có dòng nào). */
	public record Lines<T>(List<T> rows, T total) {
	}

	// ---------------------------------------------------------------- ô số

	public static Tile memberShare(CustomerFigures now, CustomerFigures before) {
		Double revenueShare = ReportFormat.share(now.memberNetRevenue(), now.netRevenue());
		return new Tile(ReportFormat.percent(now.memberBillShare()),
				ReportFormat.number(now.memberBillCount()) + " / " + ReportFormat.number(now.billCount()) + " hoá đơn"
						+ (revenueShare == null ? "" : "  ·  " + ReportFormat.percent(revenueShare) + " doanh thu"),
				ReportDelta.rate(now.memberBillShare(), before == null ? null : before.memberBillShare(), true));
	}

	public static Tile customers(CustomerFigures now, CustomerFigures before) {
		return new Tile(ReportFormat.number(now.customers()), "Khách thành viên có hoá đơn trong kỳ",
				ReportDelta.count(now.customers(), before == null ? null : (long) before.customers(), true));
	}

	public static Tile newCustomers(CustomerFigures now, CustomerFigures before) {
		return new Tile(ReportFormat.number(now.newCustomers()),
				shareText(now.newCustomers(), now.customers()) + "Mua lần đầu",
				ReportDelta.count(now.newCustomers(), before == null ? null : (long) before.newCustomers(), true));
	}

	public static Tile returning(CustomerFigures now, CustomerFigures before) {
		return new Tile(ReportFormat.number(now.returningCustomers()),
				shareText(now.returningCustomers(), now.customers()) + "Đã mua trước kỳ", ReportDelta
						.count(now.returningCustomers(), before == null ? null : (long) before.returningCustomers(), true));
	}

	public static Tile repeat(CustomerFigures now, CustomerFigures before) {
		return new Tile(ReportFormat.percent(now.repeatRate()),
				ReportFormat.number(now.repeatCustomers()) + " khách mua từ 2 hoá đơn",
				ReportDelta.rate(now.repeatRate(), before == null ? null : before.repeatRate(), true));
	}

	public static Tile revenuePerCustomer(CustomerFigures now, CustomerFigures before) {
		return new Tile(ReportFormat.money(now.revenuePerCustomer()),
				"Khách thành viên: " + ReportFormat.money(now.memberNetRevenue()),
				ReportDelta.money(now.revenuePerCustomer(), before == null ? null : before.revenuePerCustomer(), true));
	}

	private static String shareText(int part, int whole) {
		Double share = ReportFormat.share(part, whole);
		return share == null ? "" : ReportFormat.percent(share) + " khách mua  ·  ";
	}

	// ---------------------------------------------------------------- bảng

	/** Theo thứ tự hạng (không hạng, bạc, vàng, kim cương), không theo thứ tự server trả; hạng không rõ ở cuối. */
	public static Lines<RankLine> rankLines(List<RankRow> rows) {
		int customers = 0;
		int bills = 0;
		double revenue = 0;
		for (RankRow row : rows) {
			customers += row.customers();
			bills += row.billCount();
			revenue += row.netRevenue();
		}
		List<RankLine> lines = new ArrayList<>();
		for (CustomerRank rank : CustomerRank.values()) {
			for (RankRow row : rows) {
				if (row.rank() == rank) {
					lines.add(rankLine(ReportText.rankName(rank), row, revenue));
				}
			}
		}
		for (RankRow row : rows) {
			if (row.rank() == null) {
				lines.add(rankLine(ReportText.UNKNOWN, row, revenue));
			}
		}
		return new Lines<>(lines,
				rows.isEmpty() ? null : new RankLine("Tổng", customers, bills, revenue, revenue == 0 ? null : 100.0));
	}

	private static RankLine rankLine(String label, RankRow row, double total) {
		return new RankLine(label, row.customers(), row.billCount(), row.netRevenue(),
				ReportFormat.share(row.netRevenue(), total));
	}

	/** Giới tính của bảng, biểu đồ: Nam, Nữ, thêm "Không rõ" nếu có khách chưa ghi giới tính. */
	static List<Gender> genders(List<DemographicRow> rows) {
		List<Gender> genders = new ArrayList<>(Arrays.asList(Gender.values()));
		if (rows.stream().anyMatch(row -> row.gender() == null)) {
			genders.add(null);
		}
		return genders;
	}

	static List<AgeGroup> ages() {
		List<AgeGroup> ages = new ArrayList<>(Arrays.asList(AgeGroup.values()));
		ages.add(null);
		return ages;
	}

	/** Đủ mọi nhóm giới tính × tuổi (kể cả nhóm không có khách), theo thứ tự tự nhiên; thêm nhóm "Không rõ". */
	public static Lines<GroupLine> groupLines(List<DemographicRow> rows) {
		int customers = rows.stream().mapToInt(DemographicRow::customers).sum();
		double revenue = rows.stream().mapToDouble(DemographicRow::netRevenue).sum();
		List<GroupLine> lines = new ArrayList<>();
		for (Gender gender : genders(rows)) {
			for (AgeGroup age : ages()) {
				int count = 0;
				double amount = 0;
				for (DemographicRow row : rows) {
					if (row.gender() == gender && Objects.equals(row.ageGroup(), age)) {
						count += row.customers();
						amount += row.netRevenue();
					}
				}
				lines.add(new GroupLine(genderName(gender), ageName(age), count, ReportFormat.share(count, customers),
						amount));
			}
		}
		return new Lines<>(lines, rows.isEmpty() ? null
				: new GroupLine("Tổng", "", customers, customers == 0 ? null : 100.0, revenue));
	}

	static String genderName(Gender gender) {
		return gender == null ? ReportText.UNKNOWN : gender.displayName();
	}

	static String ageName(AgeGroup age) {
		return age == null ? ReportText.UNKNOWN : age.displayName();
	}

	public static List<TopLine> topLines(List<TopCustomerRow> top) {
		List<TopLine> lines = new ArrayList<>();
		for (int i = 0; i < top.size(); i++) {
			lines.add(new TopLine(i + 1, top.get(i)));
		}
		return lines;
	}

	// ---------------------------------------------------------------- biểu đồ

	/** Tỉ trọng doanh thu thuần theo hạng (biểu đồ tròn). */
	public static List<ReportChart.Series> rankPie(List<RankLine> lines) {
		List<ChartPoint> points = new ArrayList<>();
		for (RankLine line : lines) {
			points.add(new ChartPoint(line.label(), line.revenue(),
					line.label() + ": " + ReportFormat.money(line.revenue())
							+ (line.share() == null ? "" : " (" + ReportFormat.percent(line.share()) + ")") + "\n"
							+ Formats.number(line.customers()) + " khách · " + Formats.number(line.bills())
							+ " hoá đơn"));
		}
		return List.of(new ReportChart.Series("Doanh thu thuần", ChartPoint.uniqueCategories(points)));
	}

	/**
	 * Thanh xếp chồng: mỗi nhóm tuổi một thanh, mỗi giới tính một phần; {@code byRevenue}: doanh thu thuần, không thì
	 * số khách mua. Không có khách nào thì rỗng.
	 */
	public static List<ReportChart.Series> demographicSeries(List<GroupLine> lines, List<DemographicRow> rows,
			boolean byRevenue) {
		if (rows.isEmpty()) {
			return List.of();
		}
		List<ReportChart.Series> series = new ArrayList<>();
		for (Gender gender : genders(rows)) {
			String name = genderName(gender);
			List<ChartPoint> points = new ArrayList<>();
			for (GroupLine line : lines) {
				if (line.gender().equals(name)) {
					double value = byRevenue ? line.revenue() : line.customers();
					points.add(new ChartPoint(line.ageGroup(), value, line.label() + ": "
							+ ReportFormat.number(line.customers()) + " khách, " + ReportFormat.money(line.revenue())));
				}
			}
			series.add(new ReportChart.Series(name, points));
		}
		return series;
	}
}
