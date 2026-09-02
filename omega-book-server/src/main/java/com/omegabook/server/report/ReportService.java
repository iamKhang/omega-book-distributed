package com.omegabook.server.report;

import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import org.springframework.stereotype.Service;

import com.omegabook.common.dto.auth.AccessDto;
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
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.report.ReportFacts.BillFact;
import com.omegabook.server.report.ReportFacts.CustomerInfo;
import com.omegabook.server.report.ReportFacts.EmployeeInfo;
import com.omegabook.server.report.ReportFacts.ProductInfo;
import com.omegabook.server.report.ReportFacts.PromotionInfo;
import com.omegabook.server.report.ReportFacts.ReturnFact;
import com.omegabook.server.report.ReportFacts.ReturnLine;
import com.omegabook.server.report.ReportFacts.SaleLine;

/**
 * Thống kê (docs/nghiep-vu-thong-ke.md). Chỉ đọc. Mọi báo cáo dùng chung {@link ReportFacts}: hoá đơn theo giờ thanh
 * toán, đơn đổi trả đã duyệt theo giờ duyệt ở cửa hàng lập đơn, giá vốn lúc bán.
 */
@Service
public class ReportService {

	static final String UNKNOWN_STORE = "Không rõ cửa hàng";
	private static final String UNKNOWN_EMPLOYEE = "Không rõ nhân viên";

	static final int MAX_DOCUMENTS = 1000;
	static final int TOP_CUSTOMERS = 20;
	static final int MAX_SLOW_DAYS = 3650;

	private static final Collator VIETNAMESE = Collator.getInstance(Locale.forLanguageTag("vi"));

	private final AccessService accessService;
	private final ReportFactLoader loader;
	private final Clock clock;
	private final String walkInCustomerId;

	ReportService(AccessService accessService, ReportFactLoader loader, Clock clock, OmegaProperties properties) {
		this.accessService = accessService;
		this.loader = loader;
		this.clock = clock;
		this.walkInCustomerId = properties.sales().defaultCustomerId();
	}

	// ---------------------------------------------------------------- doanh thu

	public SalesReportDto sales(CurrentEmployee current, String storeId, LocalDate from, LocalDate to,
			ReportCompare compare, ReportGrouping grouping) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportPeriod comparePeriod = period.compare(compare);
		ReportGrouping group = grouping == null ? ReportGrouping.DAY : grouping;
		boolean profit = scope.profitVisible();

		ReportFacts facts = loader.facts(period, scope);
		List<ReportPeriod> buckets = period.buckets(group);
		SalesFigures compareTotals = null;
		List<SalesPoint> compareSeries = List.of();
		if (comparePeriod != null) {
			ReportFacts compareFacts = loader.facts(comparePeriod, scope);
			compareTotals = totals(compareFacts, profit);
			compareSeries = series(compareFacts, period.compareBuckets(compare, comparePeriod, buckets), profit);
		}
		return new SalesReportDto(header(scope, period, comparePeriod), group, totals(facts, profit), compareTotals,
				series(facts, buckets, profit), compareSeries, byStore(facts, scope),
				byVatRate(facts), payments(facts, period, scope));
	}

	private static SalesFigures totals(ReportFacts facts, boolean profit) {
		FiguresBuilder builder = new FiguresBuilder(profit);
		facts.bills().forEach(builder::addBill);
		facts.returns().forEach(builder::addReturn);
		return builder.build();
	}

	/** Một điểm cho mỗi nhóm; nhóm {@code null} (không có ngày tương ứng ở kỳ so sánh) thành điểm {@code null}. */
	private static List<SalesPoint> series(ReportFacts facts, List<ReportPeriod> buckets, boolean profit) {
		ReportPeriod.BucketIndex index = new ReportPeriod.BucketIndex(buckets);
		List<FiguresBuilder> builders = new ArrayList<>();
		buckets.forEach(bucket -> builders.add(new FiguresBuilder(profit)));
		for (BillFact bill : facts.bills()) {
			int i = index.indexOf(bill.at());
			if (i >= 0) {
				builders.get(i).addBill(bill);
			}
		}
		for (ReturnFact returnFact : facts.returns()) {
			int i = index.indexOf(returnFact.at());
			if (i >= 0) {
				builders.get(i).addReturn(returnFact);
			}
		}
		List<SalesPoint> result = new ArrayList<>();
		for (int i = 0; i < buckets.size(); i++) {
			ReportPeriod bucket = buckets.get(i);
			result.add(bucket == null ? null : new SalesPoint(bucket.from(), bucket.effectiveTo(), builders.get(i).build()));
		}
		return result;
	}

	/** Mọi cửa hàng trong phạm vi (kể cả chưa bán), cộng nhóm hoá đơn cũ không rõ cửa hàng nếu có. */
	private List<StoreSales> byStore(ReportFacts facts, ReportScope scope) {
		Map<String, String> names = loader.storeNames();
		Map<String, FiguresBuilder> builders = new LinkedHashMap<>();
		for (String store : names.keySet()) {
			if (scope.includes(store)) {
				builders.put(store, new FiguresBuilder(scope.profitVisible()));
			}
		}
		Function<String, FiguresBuilder> builderOf = store -> builders.computeIfAbsent(store,
				key -> new FiguresBuilder(scope.profitVisible()));
		facts.bills().forEach(bill -> builderOf.apply(bill.storeId()).addBill(bill));
		facts.returns().forEach(returnFact -> builderOf.apply(returnFact.storeId()).addReturn(returnFact));

		List<StoreSales> result = new ArrayList<>();
		builders.forEach((store, builder) -> {
			if (store != null) {
				result.add(new StoreSales(store, names.getOrDefault(store, store), builder.build()));
			}
		});
		if (builders.containsKey(null)) {
			result.add(new StoreSales(null, UNKNOWN_STORE, builders.get(null).build()));
		}
		return result;
	}

	/** Theo thuế suất tăng dần; phần không rõ thuế suất (dữ liệu cũ) là dòng cuối, thuế suất {@code null}. */
	private static List<VatRateLine> byVatRate(ReportFacts facts) {
		Map<Double, double[]> rates = new TreeMap<>(Comparator.nullsLast(Comparator.naturalOrder()));
		for (BillFact bill : facts.bills()) {
			for (SaleLine line : bill.lines()) {
				double[] sums = rates.computeIfAbsent(rateKey(line.vatRate()), key -> new double[2]);
				sums[0] += line.net();
				sums[1] += line.vat();
			}
		}
		for (ReturnFact returnFact : facts.returns()) {
			for (ReturnLine line : returnFact.lines()) {
				double[] sums = rates.computeIfAbsent(rateKey(line.vatRate()), key -> new double[2]);
				sums[0] += line.sign() * line.amount();
				sums[1] += line.sign() * line.vat();
			}
		}
		List<VatRateLine> result = new ArrayList<>();
		rates.forEach((rate, sums) -> result.add(new VatRateLine(rate, sums[0], sums[1], sums[0] - sums[1])));
		return result;
	}

	private static Double rateKey(Double rate) {
		return rate == null ? null : Math.round(rate * 100) / 100.0;
	}

	private PaymentSummary payments(ReportFacts facts, ReportPeriod period, ReportScope scope) {
		int cashBills = 0;
		int atmBills = 0;
		int payosBills = 0;
		int momoBills = 0;
		double cashSales = 0;
		double atmSales = 0;
		double payosSales = 0;
		double momoSales = 0;
		for (BillFact bill : facts.bills()) {
			switch (bill.paymentMethod()) {
			case CASH -> {
				cashBills++;
				cashSales += bill.totalDue();
			}
			case ATM -> {
				atmBills++;
				atmSales += bill.totalDue();
			}
			case PAYOS -> {
				payosBills++;
				payosSales += bill.totalDue();
			}
			case MOMO -> {
				momoBills++;
				momoSales += bill.totalDue();
			}
			}
		}
		double exchangeCash = 0;
		double exchangeAtm = 0;
		for (ReturnFact returnFact : facts.returns()) {
			if (returnFact.amountDue() > 0) {
				if (returnFact.amountDueAtm()) {
					exchangeAtm += returnFact.amountDue();
				} else {
					exchangeCash += returnFact.amountDue();
				}
			}
		}
		return new PaymentSummary(cashBills, cashSales, atmBills, atmSales, exchangeCash, exchangeAtm,
				loader.refundsTransferred(period, scope), loader.pendingReturns(scope), payosBills, payosSales,
				momoBills, momoSales, loader.refundsViaGateway(period, scope));
	}

	// ---------------------------------------------------------------- chứng từ

	public ReportDocumentsDto documents(CurrentEmployee current, String storeId, LocalDate from, LocalDate to) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportFacts facts = loader.facts(period, scope);
		Map<String, String> stores = loader.storeNames();
		Map<String, EmployeeInfo> employees = loader.employees();
		Map<String, CustomerInfo> customers = loader.customers(period, scope);
		boolean profit = scope.profitVisible();

		List<ReportDocumentDto> documents = new ArrayList<>();
		for (BillFact bill : facts.bills()) {
			double revenue = 0;
			double cost = 0;
			for (SaleLine line : bill.lines()) {
				revenue += line.net() - line.vat();
				cost += line.cost() == null ? 0 : line.cost();
			}
			documents.add(new ReportDocumentDto(false, bill.orderId(), bill.at(), storeName(stores, bill.storeId()),
					employeeName(employees, bill.employeeId()), customerName(customers, bill.customerId()),
					bill.atm(), bill.lines().stream().mapToDouble(SaleLine::net).sum(), revenue,
					profit && bill.costed() ? revenue - cost : null, bill.paymentMethod()));
		}
		for (ReturnFact returnFact : facts.returns()) {
			double sales = 0;
			double revenue = 0;
			double cost = 0;
			for (ReturnLine line : returnFact.lines()) {
				sales += line.sign() * line.amount();
				revenue += line.sign() * (line.amount() - line.vat());
				cost += line.cost() == null ? 0 : line.sign() * line.cost();
			}
			documents.add(new ReportDocumentDto(true, returnFact.returnOrderId(), returnFact.at(),
					storeName(stores, returnFact.storeId()), employeeName(employees, returnFact.employeeId()),
					customerName(customers, returnFact.customerId()), null, sales, revenue,
					profit && returnFact.costed() ? revenue - cost : null));
		}
		documents.sort(Comparator.comparing(ReportDocumentDto::at, Comparator.nullsLast(Comparator.reverseOrder()))
				.thenComparing(ReportDocumentDto::documentId, Comparator.reverseOrder()));
		boolean truncated = documents.size() > MAX_DOCUMENTS;
		return new ReportDocumentsDto(header(scope, period, null),
				List.copyOf(truncated ? documents.subList(0, MAX_DOCUMENTS) : documents), truncated);
	}

	// ---------------------------------------------------------------- hàng hoá

	public ProductReportDto products(CurrentEmployee current, String storeId, LocalDate from, LocalDate to) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportFacts facts = loader.facts(period, scope);

		Map<String, ProductTotals> totals = new LinkedHashMap<>();
		for (BillFact bill : facts.bills()) {
			for (SaleLine line : bill.lines()) {
				if (line.productId() != null) {
					totals.computeIfAbsent(line.productId(), id -> new ProductTotals()).addSale(line);
				}
			}
		}
		for (ReturnFact returnFact : facts.returns()) {
			for (ReturnLine line : returnFact.lines()) {
				if (line.productId() != null) {
					totals.computeIfAbsent(line.productId(), id -> new ProductTotals()).addReturn(line);
				}
			}
		}

		Map<String, ProductInfo> products = totals.isEmpty() ? Map.of() : loader.products();
		Map<String, Integer> onHand = totals.isEmpty() ? Map.of() : loader.onHand(scope);
		boolean profit = scope.profitVisible();
		List<ProductSalesRow> rows = new ArrayList<>();
		totals.forEach((productId, sums) -> {
			ProductInfo info = products.get(productId);
			rows.add(new ProductSalesRow(productId, info == null ? productId : info.name(),
					info == null ? null : info.kind(), info == null ? null : info.bookCategory(),
					info == null ? null : info.stationeryType(), info == null ? null : info.publisher(),
					info == null ? null : info.brandName(), sums.sold, sums.returned, sums.netSales, sums.netRevenue,
					profit ? sums.costedRevenue : null, profit ? sums.cost : null,
					profit ? sums.costedRevenue - sums.cost : null, onHand.getOrDefault(productId, 0)));
		});
		rows.sort(Comparator.comparingInt(ProductSalesRow::netQuantity).reversed()
				.thenComparing(Comparator.comparingDouble(ProductSalesRow::netRevenue).reversed())
				.thenComparing(ProductSalesRow::productId));
		return new ProductReportDto(header(scope, period, null), List.copyOf(rows));
	}

	private static final class ProductTotals {
		int sold;
		int returned;
		double netSales;
		double netRevenue;
		double costedRevenue;
		double cost;

		void addSale(SaleLine line) {
			sold += line.quantity();
			double revenue = line.net() - line.vat();
			netSales += line.net();
			netRevenue += revenue;
			if (line.cost() != null) {
				costedRevenue += revenue;
				cost += line.cost();
			}
		}

		void addReturn(ReturnLine line) {
			if (line.exchange()) {
				sold += line.quantity();
			} else {
				returned += line.quantity();
			}
			double revenue = line.sign() * (line.amount() - line.vat());
			netSales += line.sign() * line.amount();
			netRevenue += revenue;
			if (line.cost() != null) {
				costedRevenue += revenue;
				cost += line.sign() * line.cost();
			}
		}
	}

	/**
	 * Hàng còn tồn tại cửa hàng mà không bán từ {@code days} ngày trước; hàng nhập (hoặc nhận chuyển kho) trong
	 * khoảng đó chưa tính là chậm bán.
	 */
	public SlowMoversDto slowMovers(CurrentEmployee current, String storeId, int days) {
		if (days < 1 || days > MAX_SLOW_DAYS) {
			throw FieldErrors.invalid("days", "Số ngày không bán phải từ 1 đến " + MAX_SLOW_DAYS);
		}
		ReportScope scope = scope(current, storeId);
		LocalDate since = today().minusDays(days);
		LocalDateTime cutoff = since.atStartOfDay();
		boolean profit = scope.profitVisible();
		List<SlowMoverRow> rows = loader.stockWithLastMovements(scope).stream()
				.filter(row -> row.lastSoldAt() == null || row.lastSoldAt().isBefore(cutoff))
				.filter(row -> row.lastReceivedAt() == null || row.lastReceivedAt().isBefore(cutoff))
				.map(row -> new SlowMoverRow(row.storeId(), row.storeName(), row.productId(), row.name(), row.kind(),
						row.onHand(), row.lastSoldAt(), row.lastReceivedAt(),
						profit ? row.onHand() * row.costPrice() : null))
				.sorted(Comparator.comparing(SlowMoverRow::storeId)
						.thenComparing(SlowMoverRow::lastSoldAt, Comparator.nullsFirst(Comparator.naturalOrder()))
						.thenComparing(SlowMoverRow::productId))
				.toList();
		return new SlowMoversDto(scope.storeId(), scope.storeName(), days, since, profit, rows);
	}

	// ---------------------------------------------------------------- khuyến mãi

	public PromotionReportDto promotions(CurrentEmployee current, String storeId, LocalDate from, LocalDate to) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportFacts facts = loader.facts(period, scope);

		Map<String, PromotionTotals> totals = new LinkedHashMap<>();
		int billsWith = 0;
		int billsWithout = 0;
		double salesWith = 0;
		double salesWithout = 0;
		for (BillFact bill : facts.bills()) {
			boolean promoted = false;
			if (bill.promotionId() != null) {
				PromotionTotals sums = totals.computeIfAbsent(bill.promotionId(),
						id -> new PromotionTotals(PromotionKind.ORDER));
				sums.bills.add(bill.orderId());
				sums.discount += bill.orderDiscount();
				sums.sales += bill.totalDue();
				promoted = true;
			}
			for (SaleLine line : bill.lines()) {
				if (line.promotionId() != null) {
					PromotionTotals sums = totals.computeIfAbsent(line.promotionId(),
							id -> new PromotionTotals(PromotionKind.PRODUCT));
					sums.bills.add(bill.orderId());
					sums.quantity += line.quantity();
					sums.discount += line.productDiscount();
					sums.sales += line.net();
					promoted = true;
				}
			}
			if (promoted) {
				billsWith++;
				salesWith += bill.totalDue();
			} else {
				billsWithout++;
				salesWithout += bill.totalDue();
			}
		}

		Map<String, PromotionInfo> promotions = totals.isEmpty() ? Map.of() : loader.promotions();
		List<PromotionReportRow> rows = new ArrayList<>();
		totals.forEach((promotionId, sums) -> {
			PromotionInfo info = promotions.get(promotionId);
			rows.add(new PromotionReportRow(promotionId, info == null ? promotionId : info.name(),
					info == null ? sums.kind : info.kind(), sums.bills.size(), sums.quantity, sums.discount,
					sums.sales));
		});
		rows.sort(Comparator.comparingDouble(PromotionReportRow::discountAmount).reversed()
				.thenComparing(PromotionReportRow::promotionId));
		return new PromotionReportDto(header(scope, period, null), List.copyOf(rows), billsWith, salesWith,
				billsWithout, salesWithout);
	}

	private static final class PromotionTotals {
		final PromotionKind kind;
		final Set<String> bills = new HashSet<>();
		int quantity;
		double discount;
		double sales;

		PromotionTotals(PromotionKind kind) {
			this.kind = kind;
		}
	}

	// ---------------------------------------------------------------- khách hàng

	public CustomerReportDto customers(CurrentEmployee current, String storeId, LocalDate from, LocalDate to,
			ReportCompare compare) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportPeriod comparePeriod = period.compare(compare);

		ReportFacts facts = loader.facts(period, scope);
		Map<String, CustomerInfo> infos = loader.customers(period, scope);
		Map<String, MemberTotals> members = members(facts);
		CustomerFigures totals = customerFigures(facts, members, infos, period);
		CustomerFigures compareTotals = null;
		if (comparePeriod != null) {
			ReportFacts compareFacts = loader.facts(comparePeriod, scope);
			compareTotals = customerFigures(compareFacts, members(compareFacts),
					loader.customers(comparePeriod, scope), comparePeriod);
		}

		List<String> buyers = members.entrySet().stream().filter(entry -> entry.getValue().bills > 0)
				.map(Map.Entry::getKey).toList();

		Map<CustomerRank, MemberTotals> ranks = new LinkedHashMap<>();
		for (CustomerRank rank : CustomerRank.values()) {
			ranks.put(rank, new MemberTotals());
		}
		Map<String, DemographicTotals> demographics = new LinkedHashMap<>();
		for (Gender gender : Gender.values()) {
			for (AgeGroup group : AgeGroup.values()) {
				demographics.put(demographicKey(gender, group), new DemographicTotals(gender, group));
			}
			demographics.put(demographicKey(gender, null), new DemographicTotals(gender, null));
		}
		List<TopCustomerRow> top = new ArrayList<>();
		for (String customerId : buyers) {
			MemberTotals sums = members.get(customerId);
			CustomerInfo info = infos.get(customerId);
			CustomerRank rank = CustomerRank.fromScore(info == null ? 0 : info.score());
			MemberTotals rankTotals = ranks.get(rank);
			rankTotals.customers++;
			rankTotals.bills += sums.bills;
			rankTotals.revenue += sums.revenue;
			if (info != null) {
				Gender gender = Gender.fromLegacy(info.male());
				DemographicTotals group = demographics
						.get(demographicKey(gender, ageGroup(info.dateOfBirth(), period.effectiveTo())));
				group.customers++;
				group.revenue += sums.revenue;
			}
			top.add(new TopCustomerRow(info == null ? customerId : info.name(),
					maskPhone(info == null ? null : info.phone()), rank, sums.bills, sums.revenue,
					sums.lastPurchaseAt));
		}
		top.sort(Comparator.comparingDouble(TopCustomerRow::netRevenue).reversed()
				.thenComparing(TopCustomerRow::lastPurchaseAt, Comparator.nullsLast(Comparator.reverseOrder())));

		List<RankRow> byRank = new ArrayList<>();
		ranks.forEach((rank, sums) -> byRank.add(new RankRow(rank, sums.customers, sums.bills, sums.revenue)));
		List<DemographicRow> byDemographic = demographics.values().stream()
				.map(group -> new DemographicRow(group.gender, group.ageGroup, group.customers, group.revenue))
				.toList();
		return new CustomerReportDto(header(scope, period, comparePeriod), totals, compareTotals, byRank,
				byDemographic, List.copyOf(top.subList(0, Math.min(TOP_CUSTOMERS, top.size()))));
	}

	/** Hoá đơn và đơn đổi trả (tính cho khách của hoá đơn gốc) của từng khách thành viên. */
	private Map<String, MemberTotals> members(ReportFacts facts) {
		Map<String, MemberTotals> result = new HashMap<>();
		for (BillFact bill : facts.bills()) {
			if (member(bill.customerId())) {
				MemberTotals sums = result.computeIfAbsent(bill.customerId(), id -> new MemberTotals());
				sums.bills++;
				sums.revenue += revenue(bill);
				if (sums.lastPurchaseAt == null || bill.at().isAfter(sums.lastPurchaseAt)) {
					sums.lastPurchaseAt = bill.at();
				}
			}
		}
		for (ReturnFact returnFact : facts.returns()) {
			if (member(returnFact.customerId())) {
				result.computeIfAbsent(returnFact.customerId(), id -> new MemberTotals()).revenue += revenue(
						returnFact);
			}
		}
		return result;
	}

	private CustomerFigures customerFigures(ReportFacts facts, Map<String, MemberTotals> members,
			Map<String, CustomerInfo> infos, ReportPeriod period) {
		int memberBills = 0;
		double revenue = 0;
		double memberRevenue = 0;
		for (BillFact bill : facts.bills()) {
			double billRevenue = revenue(bill);
			revenue += billRevenue;
			if (member(bill.customerId())) {
				memberBills++;
				memberRevenue += billRevenue;
			}
		}
		for (ReturnFact returnFact : facts.returns()) {
			double returnRevenue = revenue(returnFact);
			revenue += returnRevenue;
			if (member(returnFact.customerId())) {
				memberRevenue += returnRevenue;
			}
		}
		int buyers = 0;
		int newCustomers = 0;
		int repeat = 0;
		for (Map.Entry<String, MemberTotals> entry : members.entrySet()) {
			MemberTotals sums = entry.getValue();
			if (sums.bills == 0) {
				continue;
			}
			buyers++;
			if (sums.bills >= 2) {
				repeat++;
			}
			CustomerInfo info = infos.get(entry.getKey());
			if (info != null && info.firstPurchaseAt() != null && !info.firstPurchaseAt().isBefore(period.start())) {
				newCustomers++;
			}
		}
		return new CustomerFigures(facts.bills().size(), memberBills, revenue, memberRevenue, buyers, newCustomers,
				buyers - newCustomers, repeat);
	}

	private boolean member(String customerId) {
		return customerId != null && !customerId.equals(walkInCustomerId);
	}

	private static final class MemberTotals {
		int customers;
		int bills;
		double revenue;
		LocalDateTime lastPurchaseAt;
	}

	private static final class DemographicTotals {
		final Gender gender;
		final AgeGroup ageGroup;
		int customers;
		double revenue;

		DemographicTotals(Gender gender, AgeGroup ageGroup) {
			this.gender = gender;
			this.ageGroup = ageGroup;
		}
	}

	private static String demographicKey(Gender gender, AgeGroup group) {
		return gender + "/" + group;
	}

	/** Nhóm tuổi tại một ngày, cùng cách tính với bộ lọc tuổi ở màn hình Khách hàng. */
	static AgeGroup ageGroup(LocalDate dateOfBirth, LocalDate on) {
		if (dateOfBirth == null) {
			return null;
		}
		if (dateOfBirth.isAfter(on.minusYears(18))) {
			return AgeGroup.UNDER_18;
		}
		return dateOfBirth.isAfter(on.minusYears(41)) ? AgeGroup.FROM_18_TO_40 : AgeGroup.OVER_40;
	}

	/** Che giữa số điện thoại: {@code 0901234567} thành {@code 090****567}. */
	static String maskPhone(String phone) {
		if (phone == null || phone.isBlank()) {
			return null;
		}
		String value = phone.trim();
		if (value.length() < 7) {
			return "*".repeat(value.length());
		}
		return value.substring(0, 3) + "*".repeat(value.length() - 6) + value.substring(value.length() - 3);
	}

	// ---------------------------------------------------------------- nhân viên

	public EmployeeReportDto employees(CurrentEmployee current, String storeId, LocalDate from, LocalDate to) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportFacts facts = loader.facts(period, scope);
		Map<String, EmployeeInfo> employees = loader.employees();

		Map<String, SellerTotals> sellers = new HashMap<>();
		for (BillFact bill : facts.bills()) {
			SellerTotals sums = sellers.computeIfAbsent(bill.employeeId(), id -> new SellerTotals());
			sums.days.add(bill.at().toLocalDate());
			sums.bills++;
			sums.sales += bill.totalDue();
			for (SaleLine line : bill.lines()) {
				sums.quantity += line.quantity();
				sums.discount += line.productDiscount() + line.lineTotal() - line.net();
				double revenue = line.net() - line.vat();
				sums.revenue += revenue;
				if (line.cost() != null) {
					sums.costedRevenue += revenue;
					sums.cost += line.cost();
				}
			}
		}
		for (ReturnFact returnFact : facts.returns()) {
			SellerTotals sums = sellers.computeIfAbsent(returnFact.sellerId(), id -> new SellerTotals());
			for (ReturnLine line : returnFact.lines()) {
				if (!line.exchange()) {
					sums.returns += line.amount();
				}
				double revenue = line.sign() * (line.amount() - line.vat());
				sums.revenue += revenue;
				if (line.cost() != null) {
					sums.costedRevenue += revenue;
					sums.cost += line.sign() * line.cost();
				}
			}
		}
		boolean profit = scope.profitVisible();
		List<SellerRow> sellerRows = new ArrayList<>();
		sellers.forEach((employeeId, sums) -> {
			EmployeeInfo info = employeeId == null ? null : employees.get(employeeId);
			sellerRows.add(new SellerRow(employeeId,
					employeeId == null ? UNKNOWN_EMPLOYEE : info == null ? employeeId : info.name(),
					info == null ? null : info.storeName(), sums.days.size(), sums.bills, sums.quantity, sums.sales,
					sums.discount, sums.returns, sums.revenue, profit ? sums.costedRevenue - sums.cost : null));
		});
		sellerRows.sort(Comparator.comparing((SellerRow row) -> row.employeeId() == null)
				.thenComparing(SellerRow::name, Comparator.nullsLast(VIETNAMESE))
				.thenComparing(SellerRow::employeeId, Comparator.nullsLast(Comparator.naturalOrder())));

		List<CashierRow> cashiers = cashVisible(current, scope) ? cashiers(period, scope, employees) : null;
		return new EmployeeReportDto(header(scope, period, null), List.copyOf(sellerRows), cashiers);
	}

	private List<CashierRow> cashiers(ReportPeriod period, ReportScope scope, Map<String, EmployeeInfo> employees) {
		Map<String, int[]> counts = new HashMap<>();
		Map<String, double[]> amounts = new HashMap<>();
		for (ReportFactLoader.SessionRow session : loader.cashSessions(period, scope)) {
			String employeeId = session.openedBy();
			int[] count = counts.computeIfAbsent(employeeId, id -> new int[3]);
			double[] amount = amounts.computeIfAbsent(employeeId, id -> new double[2]);
			count[0]++;
			if (session.closed()) {
				count[1]++;
			}
			Double variance = session.variance();
			if (variance != null) {
				if (variance > 0) {
					amount[0] += variance;
				} else {
					amount[1] -= variance;
				}
				// Cùng ngưỡng với lúc kết ca (bỏ qua lệch dưới nửa đồng do làm tròn).
				if (Math.abs(variance) >= 0.5 && Math.abs(variance) > session.tolerance()) {
					count[2]++;
				}
			}
		}
		List<CashierRow> rows = new ArrayList<>();
		counts.forEach((employeeId, count) -> {
			EmployeeInfo info = employees.get(employeeId);
			double[] amount = amounts.get(employeeId);
			rows.add(new CashierRow(employeeId, info == null ? employeeId : info.name(),
					info == null ? null : info.storeName(), count[0], count[1], amount[0], amount[1], count[2]));
		});
		rows.sort(Comparator.comparing(CashierRow::name, Comparator.nullsLast(VIETNAMESE))
				.thenComparing(CashierRow::employeeId));
		return List.copyOf(rows);
	}

	private static final class SellerTotals {
		final Set<LocalDate> days = new HashSet<>();
		int bills;
		int quantity;
		double sales;
		double discount;
		double returns;
		double revenue;
		double costedRevenue;
		double cost;
	}

	// ---------------------------------------------------------------- voucher

	/**
	 * Báo cáo voucher (giai đoạn 10). Số lần dùng, tiền giảm, doanh số tính theo hoá đơn thanh toán trong kỳ ở các cửa
	 * hàng trong phạm vi, chỉ các lần dùng còn hiệu lực: hoá đơn mà khách đã trả toàn bộ và mã được khôi phục không
	 * tính vào nhóm có mã lẫn nhóm không có mã. Số mã tạo, phát hành, hết hạn chưa dùng, huỷ tính cho cả đợt (mã chưa
	 * gắn cửa hàng), với các đợt áp dụng ở cửa hàng trong phạm vi.
	 */
	public VoucherReportDto vouchers(CurrentEmployee current, String storeId, LocalDate from, LocalDate to) {
		ReportScope scope = scope(current, storeId);
		ReportPeriod period = ReportPeriod.of(from, to, today());
		ReportFacts facts = loader.facts(period, scope);

		Map<String, VoucherTotals> used = new HashMap<>();
		Map<Double, double[]> byRate = new TreeMap<>(Comparator.nullsLast(Comparator.naturalOrder()));
		int billsWith = 0;
		int billsWithout = 0;
		double salesWith = 0;
		double salesWithout = 0;
		double discount = 0;
		for (BillFact bill : facts.bills()) {
			if (!bill.hasVoucher()) {
				billsWithout++;
				salesWithout += bill.totalDue();
				continue;
			}
			if (!bill.voucherLive()) {
				continue;
			}
			VoucherTotals sums = used.computeIfAbsent(bill.voucherBatchId(), id -> new VoucherTotals());
			sums.bills++;
			sums.discount += bill.voucherDiscount();
			sums.sales += bill.totalDue();
			billsWith++;
			salesWith += bill.totalDue();
			discount += bill.voucherDiscount();
			for (SaleLine line : bill.lines()) {
				if (line.voucherDiscount() > 0) {
					byRate.computeIfAbsent(rateKey(line.vatRate()), key -> new double[1])[0] += line.voucherDiscount();
				}
			}
		}

		LocalDate today = today();
		List<VoucherReportRow> rows = new ArrayList<>();
		for (ReportFactLoader.VoucherBatchRow batch : loader.voucherBatches(period, scope, today)) {
			VoucherTotals sums = used.getOrDefault(batch.batchId(), new VoucherTotals());
			boolean codes = batch.created() + batch.issued() + batch.expiredUnused() + batch.cancelled() > 0;
			if (sums.bills == 0 && !(batch.inScope() && codes)) {
				continue;
			}
			rows.add(new VoucherReportRow(batch.batchId(), batch.name(), batchStatus(batch, today), batch.created(),
					batch.issued(), sums.bills, batch.expiredUnused(), batch.cancelled(), sums.bills, sums.discount,
					sums.sales));
		}
		rows.sort(Comparator.comparingDouble(VoucherReportRow::discountAmount).reversed()
				.thenComparing(Comparator.comparingInt(VoucherReportRow::issued).reversed())
				.thenComparing(VoucherReportRow::batchId));
		List<VoucherVatLine> vatLines = new ArrayList<>();
		byRate.forEach((rate, sums) -> vatLines.add(new VoucherVatLine(rate, sums[0])));
		return new VoucherReportDto(header(scope, period, null), List.copyOf(rows), billsWith, salesWith, discount,
				billsWithout, salesWithout, List.copyOf(vatLines));
	}

	/** Trạng thái hiển thị của đợt: đợt đang chạy mà qua ngày kết thúc là "Hết hạn". */
	private static VoucherBatchStatus batchStatus(ReportFactLoader.VoucherBatchRow batch, LocalDate today) {
		return switch (batch.state()) {
		case "DRAFT" -> VoucherBatchStatus.DRAFT;
		case "STOPPED" -> VoucherBatchStatus.STOPPED;
		default -> batch.endDate() != null && today.isAfter(batch.endDate()) ? VoucherBatchStatus.ENDED
				: VoucherBatchStatus.ACTIVE;
		};
	}

	private static final class VoucherTotals {
		private int bills;
		private double discount;
		private double sales;
	}

	// ---------------------------------------------------------------- phạm vi, tiện ích

	/**
	 * Cửa hàng được tính: cửa hàng được chọn (phải có quyền xem thống kê ở đó) hoặc mọi cửa hàng có quyền. Thấy mọi
	 * cửa hàng thì tính cả hoá đơn cũ không rõ cửa hàng. Giá vốn, lợi nhuận chỉ hiện khi có quyền ở mọi cửa hàng được
	 * tính.
	 */
	ReportScope scope(CurrentEmployee current, String storeId) {
		StoreScope storeScope = accessService.listScope(current, Permission.REPORT_VIEW, storeId);
		AccessDto access = accessService.of(current);
		Collection<String> stores = storeScope.isAll() ? accessService.storeIds() : storeScope.stores();
		boolean profit = stores.stream().allMatch(store -> access.canAt(Permission.REPORT_PROFIT_VIEW, store));
		String requested = storeId == null || storeId.isBlank() ? null : storeId.trim();
		String name;
		if (requested != null) {
			name = loader.storeNames().getOrDefault(requested, requested);
		} else {
			name = storeScope.isAll() ? "Toàn chuỗi" : "Các cửa hàng được xem";
		}
		return new ReportScope(requested, name, storeScope.isAll() ? null : Set.copyOf(storeScope.stores()), profit);
	}

	private boolean cashVisible(CurrentEmployee current, ReportScope scope) {
		AccessDto access = accessService.of(current);
		Collection<String> stores = scope.allStores() ? accessService.storeIds() : scope.stores();
		return stores.stream().allMatch(store -> access.canAt(Permission.CASH_VIEW, store));
	}

	private static ReportHeader header(ReportScope scope, ReportPeriod period, ReportPeriod compare) {
		return new ReportHeader(scope.storeId(), scope.storeName(), scope.allStores(), period.from(), period.to(),
				period.effectiveTo(), compare == null ? null : compare.from(),
				compare == null ? null : compare.effectiveTo(), scope.profitVisible());
	}

	private LocalDate today() {
		return LocalDate.now(clock);
	}

	private static double revenue(BillFact bill) {
		return bill.lines().stream().mapToDouble(line -> line.net() - line.vat()).sum();
	}

	private static double revenue(ReturnFact returnFact) {
		return returnFact.lines().stream().mapToDouble(line -> line.sign() * (line.amount() - line.vat())).sum();
	}

	private static String storeName(Map<String, String> stores, String storeId) {
		return storeId == null ? UNKNOWN_STORE : stores.getOrDefault(storeId, storeId);
	}

	private static String employeeName(Map<String, EmployeeInfo> employees, String employeeId) {
		EmployeeInfo info = employeeId == null ? null : employees.get(employeeId);
		return info == null ? employeeId : info.name();
	}

	private static String customerName(Map<String, CustomerInfo> customers, String customerId) {
		CustomerInfo info = customerId == null ? null : customers.get(customerId);
		return info == null ? customerId : Objects.requireNonNullElse(info.name(), customerId);
	}
}
