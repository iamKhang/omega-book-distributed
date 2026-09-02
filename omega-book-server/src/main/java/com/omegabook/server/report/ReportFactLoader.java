package com.omegabook.server.report;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.report.ReportFacts.BillFact;
import com.omegabook.server.report.ReportFacts.CustomerInfo;
import com.omegabook.server.report.ReportFacts.EmployeeInfo;
import com.omegabook.server.report.ReportFacts.ProductInfo;
import com.omegabook.server.report.ReportFacts.PromotionInfo;
import com.omegabook.server.report.ReportFacts.ReturnFact;
import com.omegabook.server.report.ReportFacts.ReturnLine;
import com.omegabook.server.report.ReportFacts.SaleLine;
import com.omegabook.server.sales.BillProration;

/**
 * Đọc chứng từ cho thống kê bằng SQL PostgreSQL (chỉ đọc). Hoá đơn lọc theo giờ thanh toán; đơn đổi trả đã duyệt lọc theo giờ
 * duyệt (đơn của hệ thống cũ không có giờ duyệt: theo ngày lập). Giá vốn lấy từ thẻ kho: dòng bán hàng của hoá đơn,
 * dòng xuất đổi hàng của đơn đổi trả.
 */
@Component
class ReportFactLoader {

	private static final int SALE = MovementType.SALE.code();
	private static final int EXCHANGE_OUT = MovementType.EXCHANGE_OUT.code();
	private static final int APPROVED = ReturnStatus.APPROVED.code();

	/** Điều kiện đơn đổi trả đã duyệt trong kỳ (bảng {@code r}). */
	private static final String RETURN_IN_PERIOD = "r.status = " + APPROVED
			+ " AND ((r.decidedAt >= :start AND r.decidedAt < :end)"
			+ " OR (r.decidedAt IS NULL AND r.orderDate >= :start AND r.orderDate < :end))";

	private final NamedParameterJdbcTemplate jdbc;

	ReportFactLoader(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// ---------------------------------------------------------------- chứng từ

	ReportFacts facts(ReportPeriod period, ReportScope scope) {
		if (period.empty()) {
			return new ReportFacts(List.of(), List.of());
		}
		return new ReportFacts(bills(period, scope), returns(period, scope));
	}

	private List<BillFact> bills(ReportPeriod period, ReportScope scope) {
		MapSqlParameterSource params = range(period);
		String sql = """
				SELECT b.orderID, b.storeID, b.orderAt, b.employeeID, b.customerID, b.payment, b.paymentMethod, b.subTotal, b.totalDue,
					b.promotionID, COALESCE(p.excludeDiscountedItems, false) AS excludeDiscounted,
					b.voucherDiscount AS billVoucherDiscount, vc.batchID AS voucherBatchID,
					(vr.redemptionID IS NOT NULL AND vr.reversedAt IS NULL) AS voucherLive,
					d.productID, d.quantity, d.price, d.VAT, d.seasonalDiscount, d.lineTotal,
					d.promotionID AS linePromotionID, d.voucherDiscount AS lineVoucherDiscount, c.cost, c.minUnitCost
				FROM Bill b
				LEFT JOIN Promotion p ON p.promotionID = b.promotionID
				LEFT JOIN VoucherCode vc ON vc.codeID = b.voucherCodeID
				LEFT JOIN VoucherRedemption vr ON vr.orderID = b.orderID
				LEFT JOIN OrderDetail d ON d.orderID = b.orderID
				LEFT JOIN LATERAL (SELECT SUM(-m.quantity * m.unitCost) AS cost, MIN(m.unitCost) AS minUnitCost
					FROM StockMovement m
					WHERE m.referenceID = b.orderID AND m.productID = d.productID AND m.movementType = %d) c ON true
				WHERE b.status = true AND b.orderAt >= :start AND b.orderAt < :end%s
				ORDER BY b.orderID
				""".formatted(SALE, storeFilter(scope, "b.storeID", params));

		List<BillFact> result = new ArrayList<>();
		List<RawBillLine> lines = new ArrayList<>();
		RawBill[] current = { null };
		jdbc.query(sql, params, rs -> {
			String orderId = rs.getString("orderID");
			if (current[0] == null || !current[0].orderId().equals(orderId)) {
				if (current[0] != null) {
					result.add(current[0].toFact(lines));
				}
				lines.clear();
				current[0] = new RawBill(orderId, rs.getString("storeID"), rs.getObject("orderAt", LocalDateTime.class),
						rs.getString("employeeID"), rs.getString("customerID"), method(rs.getString("paymentMethod"), rs.getBoolean("payment")),
						rs.getDouble("subTotal"), rs.getDouble("totalDue"), rs.getString("promotionID"),
						rs.getBoolean("excludeDiscounted"), rs.getDouble("billVoucherDiscount"),
						rs.getString("voucherBatchID"), rs.getBoolean("voucherLive"));
			}
			String productId = rs.getString("productID");
			if (productId != null) {
				lines.add(new RawBillLine(productId, rs.getInt("quantity"), rs.getDouble("price"), rate(rs, "VAT"),
						rs.getDouble("seasonalDiscount"), rs.getDouble("lineTotal"), rs.getString("linePromotionID"),
						cost(rs, "cost", "minUnitCost"), rs.getDouble("lineVoucherDiscount")));
			}
		});
		if (current[0] != null) {
			result.add(current[0].toFact(lines));
		}
		return result;
	}

	private static PaymentMethod method(String name, boolean nonCash) {
		return name != null ? PaymentMethod.valueOf(name) : nonCash ? PaymentMethod.ATM : PaymentMethod.CASH;
	}

	private record RawBill(String orderId, String storeId, LocalDateTime at, String employeeId, String customerId,
			PaymentMethod paymentMethod, double subTotal, double totalDue, String promotionId, boolean excludeDiscounted,
			double voucherDiscount, String voucherBatchId, boolean voucherLive) {

		/**
		 * Chia tiền khách trả cho các dòng. Tổng tiền thực trả các dòng luôn bằng {@code totalDue}: hoá đơn cũ không còn
		 * dòng nào thành một dòng không gắn sản phẩm (tiền hàng = tạm tính, giảm giá hoá đơn = tạm tính − khách trả);
		 * hoá đơn cũ mất bớt dòng (tổng các dòng nhỏ hơn tiền khách trả) có thêm một dòng không gắn sản phẩm cho phần
		 * chênh. Hai loại dòng này không rõ thuế suất, giá vốn.
		 */
		BillFact toFact(List<RawBillLine> raw) {
			List<SaleLine> lines = new ArrayList<>();
			if (raw.isEmpty()) {
				double gross = Math.max(subTotal, totalDue);
				lines.add(new SaleLine(null, 0, gross, 0, gross, totalDue, null, null, null, 0));
			} else {
				BillProration proration = BillProration.of(excludeDiscounted, totalDue, raw.stream()
						.map(line -> new BillProration.Line(line.lineTotal(), line.discount(), line.voucherDiscount()))
						.toList());
				double paid = 0;
				for (RawBillLine line : raw) {
					double net = proration.net(line.lineTotal(), line.discount(), line.voucherDiscount());
					paid += net;
					lines.add(new SaleLine(line.productId(), line.quantity(), line.price() * line.quantity(),
							line.discount(), line.lineTotal(), net, line.vat(), line.cost(), line.promotionId(),
							line.voucherDiscount()));
				}
				double residual = totalDue - paid;
				if (Math.abs(residual) >= 0.005) {
					lines.add(new SaleLine(null, 0, residual, 0, residual, residual, null, null, null, 0));
				}
			}
			return new BillFact(orderId, storeId, at, employeeId, customerId, paymentMethod, totalDue, promotionId,
					List.copyOf(lines), voucherDiscount, voucherBatchId, voucherLive);
		}
	}

	private record RawBillLine(String productId, int quantity, double price, Double vat, double discount,
			double lineTotal, String promotionId, Double cost, double voucherDiscount) {
	}

	private List<ReturnFact> returns(ReportPeriod period, ReportScope scope) {
		MapSqlParameterSource params = range(period);
		String filter = storeFilter(scope, "r.storeID", params);

		Map<String, RawReturn> headers = new LinkedHashMap<>();
		jdbc.query("""
				SELECT r.returnOrderID, r.orderID, r.storeID, COALESCE(r.decidedAt, r.orderDate) AS effectiveAt, r.employeeID,
					r.type, r.refund, r.returnValue, r.exchangeValue, r.amountDue, r.amountDueAtm, b.employeeID AS sellerID,
					b.customerID
				FROM ReturnOrder r JOIN Bill b ON b.orderID = r.orderID
				WHERE %s%s
				ORDER BY effectiveAt, r.returnOrderID
				""".formatted(RETURN_IN_PERIOD, filter), params, rs -> {
			String id = rs.getString("returnOrderID");
			headers.put(id, new RawReturn(id, rs.getString("orderID"), rs.getString("storeID"),
					rs.getObject("effectiveAt", LocalDateTime.class), rs.getString("employeeID"), rs.getString("sellerID"),
					rs.getString("customerID"), !rs.getBoolean("type"), rs.getDouble("refund"),
					rs.getObject("returnValue") == null, rs.getDouble("returnValue"), rs.getDouble("exchangeValue"),
					rs.getDouble("amountDue"), rs.getBoolean("amountDueAtm"), new ArrayList<>(), new ArrayList<>()));
		});
		if (headers.isEmpty()) {
			return List.of();
		}

		jdbc.query("""
				SELECT rd.returnOrderID, rd.productID, rd.quantity, rd.price AS amount,
					COALESCE(od.VAT, pr.VAT) AS vat, c.cost, c.quantity AS soldQuantity, c.minUnitCost
				FROM ReturnOrderDetail rd
				JOIN ReturnOrder r ON r.returnOrderID = rd.returnOrderID
				LEFT JOIN OrderDetail od ON od.orderID = r.orderID AND od.productID = rd.productID
				LEFT JOIN Product pr ON pr.productID = rd.productID
				LEFT JOIN LATERAL (SELECT SUM(-m.quantity * m.unitCost) AS cost, SUM(-m.quantity) AS quantity,
						MIN(m.unitCost) AS minUnitCost
					FROM StockMovement m
					WHERE m.referenceID = r.orderID AND m.productID = rd.productID AND m.movementType = %d) c ON true
				WHERE %s%s
				""".formatted(SALE, RETURN_IN_PERIOD, filter), params, rs -> {
			RawReturn header = headers.get(rs.getString("returnOrderID"));
			if (header == null) {
				return;
			}
			int quantity = rs.getInt("quantity");
			Double cost = null;
			Double saleCost = cost(rs, "cost", "minUnitCost");
			double soldQuantity = rs.getDouble("soldQuantity");
			if (saleCost != null && soldQuantity > 0) {
				cost = saleCost / soldQuantity * quantity;
			}
			header.returned().add(new ReturnLine(rs.getString("productID"), quantity, rs.getDouble("amount"),
					rate(rs, "vat"), cost, false));
		});

		jdbc.query("""
				SELECT x.returnOrderID, x.productID, x.quantity, x.lineTotal, x.VAT, c.cost, c.minUnitCost
				FROM ReturnOrderExchangeItem x
				JOIN ReturnOrder r ON r.returnOrderID = x.returnOrderID
				LEFT JOIN LATERAL (SELECT SUM(-m.quantity * m.unitCost) AS cost, MIN(m.unitCost) AS minUnitCost
					FROM StockMovement m
					WHERE m.referenceID = x.returnOrderID AND m.productID = x.productID AND m.movementType = %d) c ON true
				WHERE %s%s
				""".formatted(EXCHANGE_OUT, RETURN_IN_PERIOD, filter), params, rs -> {
			RawReturn header = headers.get(rs.getString("returnOrderID"));
			if (header != null) {
				header.exchanged().add(new ReturnLine(rs.getString("productID"), rs.getInt("quantity"),
						rs.getDouble("lineTotal"), rate(rs, "VAT"), cost(rs, "cost", "minUnitCost"), true));
			}
		});

		return headers.values().stream().map(RawReturn::toFact).toList();
	}

	private record RawReturn(String returnOrderId, String orderId, String storeId, LocalDateTime at,
			String employeeId, String sellerId, String customerId, boolean exchange, double refund, boolean legacy,
			double returnValue, double exchangeValue, double amountDue, boolean amountDueAtm, List<ReturnLine> returned,
			List<ReturnLine> exchanged) {

		ReturnFact toFact() {
			List<ReturnLine> lines = new ArrayList<>();
			if (legacy) {
				lines.addAll(legacyLines());
			} else {
				lines.addAll(matchHeader(returned, returnValue));
				lines.addAll(matchHeader(exchanged, exchangeValue));
			}
			return new ReturnFact(returnOrderId, orderId, storeId, at, employeeId, sellerId, customerId, amountDue,
					amountDueAtm, List.copyOf(lines));
		}

		/**
		 * Giá trị hàng trả, hàng giao đã lưu trên đơn được làm tròn tới đồng và là số dùng để tính tiền hoàn; thành tiền
		 * từng dòng thì chưa làm tròn. Chia lại phần lệch (dưới 1 đồng mỗi đơn) theo tỉ lệ để số trên báo cáo khớp tiền
		 * hoàn tới từng đồng.
		 */
		private static List<ReturnLine> matchHeader(List<ReturnLine> lines, double headerValue) {
			double sum = lines.stream().mapToDouble(ReturnLine::amount).sum();
			if (sum <= 0 || Math.abs(sum - headerValue) < 0.005) {
				return lines;
			}
			double ratio = headerValue / sum;
			return lines.stream()
					.map(line -> new ReturnLine(line.productId(), line.quantity(), line.amount() * ratio, line.vatRate(),
							line.cost(), line.exchange()))
					.toList();
		}

		/**
		 * Đơn của hệ thống cũ: chỉ tin được số tiền hoàn. Chia số đó cho các dòng theo cột giá đã lưu (lúc là đơn giá,
		 * lúc là thành tiền), không có giá vốn. Hệ thống cũ đổi hàng là giao lại đúng sản phẩm khách trả, nên đơn đổi
		 * có thêm dòng hàng giao cùng sản phẩm, cùng số lượng, 0đ: số lượng thực bán không bị trừ.
		 */
		private List<ReturnLine> legacyLines() {
			if (returned.isEmpty()) {
				return List.of(new ReturnLine(null, 0, refund, null, null, false));
			}
			double weights = returned.stream().mapToDouble(line -> Math.max(0, line.amount())).sum();
			int quantities = returned.stream().mapToInt(ReturnLine::quantity).sum();
			List<ReturnLine> result = new ArrayList<>();
			for (ReturnLine line : returned) {
				double share = weights > 0 ? Math.max(0, line.amount()) / weights
						: quantities > 0 ? (double) line.quantity() / quantities : 1.0 / returned.size();
				result.add(new ReturnLine(line.productId(), line.quantity(), refund * share, line.vatRate(), null,
						false));
				if (exchange) {
					result.add(new ReturnLine(line.productId(), line.quantity(), 0, line.vatRate(), null, true));
				}
			}
			return result;
		}
	}

	/** Thuế suất có thể trống trong dữ liệu cũ: {@code null} là không rõ, khác với 0% (không chịu thuế). */
	private static Double rate(ResultSet rs, String column) throws SQLException {
		Object value = rs.getObject(column);
		return value == null ? null : ((Number) value).doubleValue();
	}

	/** Giá vốn từ thẻ kho; không có dòng thẻ kho hoặc có dòng giá vốn 0 (chưa từng nhập) coi như chưa có. */
	private static Double cost(ResultSet rs, String costColumn, String minColumn) throws SQLException {
		Object cost = rs.getObject(costColumn);
		Object min = rs.getObject(minColumn);
		if (cost == null || min == null || ((Number) min).doubleValue() <= 0) {
			return null;
		}
		return ((Number) cost).doubleValue();
	}

	// ---------------------------------------------------------------- số liệu phụ

	/** Tiền hoàn đã chuyển khoản trong kỳ (theo ngày chuyển). */
	double refundsTransferred(ReportPeriod period, ReportScope scope) {
		if (period.empty()) {
			return 0;
		}
		MapSqlParameterSource params = range(period).addValue("refunded", RefundStatus.REFUNDED.code());
		// Khoản hoàn qua cổng (MoMo) tính riêng ở refundsViaGateway.
		Double total = jdbc.queryForObject("""
				SELECT SUM(r.refund) FROM ReturnOrder r
				WHERE r.refundStatus = :refunded AND r.refundedAt >= :start AND r.refundedAt < :end%s
					AND NOT EXISTS (SELECT 1 FROM GatewayRefund g
						WHERE g.returnOrderID = r.returnOrderID AND g.status = 'SUCCEEDED')
				""".formatted(storeFilter(scope, "r.storeID", params)), params, Double.class);
		return total == null ? 0 : total;
	}

	/** Tiền đã hoàn qua cổng (MoMo) trong kỳ, theo ngày cổng xác nhận, cả khoản hoàn của giao dịch lệch. */
	double refundsViaGateway(ReportPeriod period, ReportScope scope) {
		if (period.empty()) {
			return 0;
		}
		MapSqlParameterSource params = range(period);
		Double total = jdbc.queryForObject("""
				SELECT SUM(g.amount) FROM GatewayRefund g JOIN PaymentAttempt a ON a.attemptID = g.attemptID
				WHERE g.status = 'SUCCEEDED' AND g.completedAt >= :start AND g.completedAt < :end%s
				""".formatted(storeFilter(scope, "a.storeID", params)), params, Double.class);
		return total == null ? 0 : total;
	}

	/** Đơn đổi trả đang chờ duyệt (hiện tại). */
	int pendingReturns(ReportScope scope) {
		MapSqlParameterSource params = new MapSqlParameterSource("pending", ReturnStatus.PENDING.code());
		Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM ReturnOrder r WHERE r.status = :pending"
				+ storeFilter(scope, "r.storeID", params), params, Integer.class);
		return count == null ? 0 : count;
	}

	Map<String, String> storeNames() {
		Map<String, String> result = new LinkedHashMap<>();
		jdbc.query("SELECT storeID, name FROM Store ORDER BY storeID",
				rs -> {
					result.put(rs.getString("storeID"), rs.getString("name"));
				});
		return result;
	}

	Map<String, EmployeeInfo> employees() {
		Map<String, EmployeeInfo> result = new HashMap<>();
		jdbc.query("SELECT e.employeeID, e.name, s.name AS storeName FROM Employee e"
				+ " LEFT JOIN Store s ON s.storeID = e.storeID", rs -> {
					String id = rs.getString("employeeID");
					result.put(id, new EmployeeInfo(id, rs.getString("name"), rs.getString("storeName")));
				});
		return result;
	}

	Map<String, ProductInfo> products() {
		Map<String, ProductInfo> result = new HashMap<>();
		jdbc.query("""
				SELECT p.productID, p.name, p.type, p.bookCategory, p.stationeryType, p.publisher, b.name AS brandName,
					p.costPrice
				FROM Product p LEFT JOIN Brand b ON b.brandID = p.brandID
				""", rs -> {
			String id = rs.getString("productID");
			result.put(id, new ProductInfo(id, rs.getString("name"), ordinal(ProductKind.values(), rs, "type"),
					ordinal(BookCategory.values(), rs, "bookCategory"),
					ordinal(StationeryType.values(), rs, "stationeryType"), rs.getString("publisher"),
					rs.getString("brandName"), rs.getDouble("costPrice")));
		});
		return result;
	}

	Map<String, PromotionInfo> promotions() {
		Map<String, PromotionInfo> result = new HashMap<>();
		jdbc.query("SELECT promotionID, name, promotionType FROM Promotion", rs -> {
			String id = rs.getString("promotionID");
			PromotionKind kind = Promotion.KindConverter.ORDER.equals(rs.getString("promotionType"))
					? PromotionKind.ORDER
					: PromotionKind.PRODUCT;
			result.put(id, new PromotionInfo(id, rs.getString("name"), kind));
		});
		return result;
	}

	/**
	 * Khách của các hoá đơn, đơn đổi trả trong kỳ, kèm lần mua đầu tiên trên toàn chuỗi (để biết khách mới).
	 */
	Map<String, CustomerInfo> customers(ReportPeriod period, ReportScope scope) {
		Map<String, CustomerInfo> result = new HashMap<>();
		if (period.empty()) {
			return result;
		}
		MapSqlParameterSource params = range(period);
		jdbc.query("""
				SELECT c.customerID, c.name, c.phoneNumber, c.score, c.gender, c.dateOfBirth,
					(SELECT MIN(f.orderAt) FROM Bill f WHERE f.status = true AND f.customerID = c.customerID)
						AS firstPurchaseAt
				FROM Customer c
				WHERE c.customerID IN (SELECT b.customerID FROM Bill b
						WHERE b.status = true AND b.orderAt >= :start AND b.orderAt < :end%s)
					OR c.customerID IN (SELECT b.customerID FROM ReturnOrder r JOIN Bill b ON b.orderID = r.orderID
						WHERE %s%s)
				""".formatted(storeFilter(scope, "b.storeID", params), RETURN_IN_PERIOD,
				storeFilter(scope, "r.storeID", params)), params, rs -> {
					String id = rs.getString("customerID");
					result.put(id, new CustomerInfo(id, rs.getString("name"), rs.getString("phoneNumber"),
							rs.getInt("score"), rs.getBoolean("gender"), rs.getObject("dateOfBirth", LocalDate.class),
							rs.getObject("firstPurchaseAt", LocalDateTime.class)));
				});
		return result;
	}

	/** Tồn bán được hiện tại theo sản phẩm, cộng các cửa hàng trong phạm vi. */
	Map<String, Integer> onHand(ReportScope scope) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		String filter = scope.allStores() ? "" : " WHERE s.storeID IN (:stores)";
		if (!scope.allStores()) {
			params.addValue("stores", scope.stores());
		}
		Map<String, Integer> result = new HashMap<>();
		jdbc.query("SELECT s.productID, SUM(s.onHand) AS onHand FROM StockLevel s" + filter + " GROUP BY s.productID",
				params, rs -> {
					result.put(rs.getString("productID"), rs.getInt("onHand"));
				});
		return result;
	}

	/**
	 * Một dòng tồn kho kèm lần bán, lần nhập gần nhất tại cửa hàng. Lần nhập là phiếu nhập hàng, nhận chuyển kho, hoặc
	 * tồn đầu kỳ có chứng từ. Tồn đầu kỳ V4 chép từ hệ thống cũ (không có chứng từ, ghi ngày chạy migration) không tính:
	 * nếu tính, mọi hàng cũ đều như vừa nhập và danh sách hàng chậm bán rỗng nhiều tháng sau khi nâng cấp.
	 */
	record StockRow(String storeId, String storeName, String productId, String name, ProductKind kind, int onHand,
			double costPrice, LocalDateTime lastSoldAt, LocalDateTime lastReceivedAt) {
	}

	/**
	 * Hàng còn tồn ở các cửa hàng trong phạm vi. Bán: hoá đơn đã thanh toán và hàng giao khi đổi. Nhập: tồn đầu kỳ,
	 * phiếu nhập kho, nhận chuyển kho.
	 */
	List<StockRow> stockWithLastMovements(ReportScope scope) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		String levelFilter = "";
		String billFilter = "";
		String movementFilter = "";
		if (!scope.allStores()) {
			params.addValue("stores", scope.stores());
			levelFilter = " AND s.storeID IN (:stores)";
			billFilter = " AND b.storeID IN (:stores)";
			movementFilter = " AND m.storeID IN (:stores)";
		}
		String sql = """
				WITH sold AS (
					SELECT storeID, productID, MAX(soldAt) AS lastSoldAt FROM (
						SELECT b.storeID, d.productID, b.orderAt AS soldAt
						FROM Bill b JOIN OrderDetail d ON d.orderID = b.orderID
						WHERE b.status = true AND b.storeID IS NOT NULL%s
						UNION ALL
						SELECT m.storeID, m.productID, m.createdAt FROM StockMovement m
						WHERE m.movementType = %d%s) x
					GROUP BY storeID, productID),
				received AS (
					SELECT m.storeID, m.productID, MAX(m.createdAt) AS lastReceivedAt FROM StockMovement m
					WHERE (m.movementType IN (%d, %d) OR (m.movementType = %d AND m.referenceID IS NOT NULL))%s
					GROUP BY m.storeID, m.productID)
				SELECT s.storeID, st.name AS storeName, s.productID, p.name, p.type, s.onHand, p.costPrice,
					sold.lastSoldAt, received.lastReceivedAt
				FROM StockLevel s
				JOIN Store st ON st.storeID = s.storeID
				JOIN Product p ON p.productID = s.productID
				LEFT JOIN sold ON sold.storeID = s.storeID AND sold.productID = s.productID
				LEFT JOIN received ON received.storeID = s.storeID AND received.productID = s.productID
				WHERE s.onHand > 0%s
				""".formatted(billFilter, EXCHANGE_OUT, movementFilter, MovementType.PURCHASE_RECEIPT.code(),
				MovementType.TRANSFER_IN.code(), MovementType.OPENING.code(), movementFilter, levelFilter);
		return jdbc.query(sql, params,
				(rs, row) -> new StockRow(rs.getString("storeID"), rs.getString("storeName"),
						rs.getString("productID"), rs.getString("name"), ordinal(ProductKind.values(), rs, "type"),
						rs.getInt("onHand"), rs.getDouble("costPrice"),
						rs.getObject("lastSoldAt", LocalDateTime.class),
						rs.getObject("lastReceivedAt", LocalDateTime.class)));
	}

	/**
	 * Một ca thu ngân trong kỳ (theo ngày làm việc của ca).
	 *
	 * @param variance chênh lệch khi kết ca ({@code null}: ca chưa kết)
	 */
	record SessionRow(String openedBy, String storeId, boolean closed, Double variance, double tolerance) {
	}

	List<SessionRow> cashSessions(ReportPeriod period, ReportScope scope) {
		if (period.empty()) {
			return List.of();
		}
		MapSqlParameterSource params = new MapSqlParameterSource().addValue("from", period.from())
				.addValue("to", period.effectiveTo());
		return jdbc.query("""
				SELECT cs.openedBy, cs.storeID, cs.status, cs.expectedCash, cs.countedCash, st.varianceTolerance
				FROM CashSession cs JOIN Store st ON st.storeID = cs.storeID
				WHERE cs.businessDate >= :from AND cs.businessDate <= :to%s
				""".formatted(storeFilter(scope, "cs.storeID", params)), params, (rs, row) -> {
			boolean closed = "CLOSED".equals(rs.getString("status"));
			Object expected = rs.getObject("expectedCash");
			Object counted = rs.getObject("countedCash");
			Double variance = closed && expected != null && counted != null
					? ((Number) counted).doubleValue() - ((Number) expected).doubleValue()
					: null;
			return new SessionRow(rs.getString("openedBy"), rs.getString("storeID"), closed, variance,
					rs.getDouble("varianceTolerance"));
		});
	}

	/**
	 * Số mã của một đợt voucher trong kỳ (giai đoạn 10). Số mã tính cho cả đợt, không chia theo cửa hàng: mã chỉ gắn
	 * với cửa hàng khi được dùng.
	 *
	 * @param state         trạng thái lưu của đợt (DRAFT, ACTIVE, STOPPED)
	 * @param inScope       đợt áp dụng ở ít nhất một cửa hàng trong phạm vi (đợt toàn chuỗi: mọi phạm vi)
	 * @param created       mã tạo trong kỳ
	 * @param issued        mã phát hành trong kỳ
	 * @param expiredUnused mã đã phát hành chưa dùng, hết hạn trong kỳ (ngày cuối dùng được trước hôm nay)
	 * @param cancelled     mã huỷ trong kỳ
	 */
	record VoucherBatchRow(String batchId, String name, String state, LocalDate endDate, boolean inScope, int created,
			int issued, int expiredUnused, int cancelled) {
	}

	/** Các đợt voucher kèm số mã tạo, phát hành, hết hạn chưa dùng, huỷ trong kỳ. */
	List<VoucherBatchRow> voucherBatches(ReportPeriod period, ReportScope scope, LocalDate today) {
		if (period.empty()) {
			return List.of();
		}
		MapSqlParameterSource params = range(period).addValue("fromDate", period.from())
				.addValue("toDate", period.effectiveTo()).addValue("today", today);
		String inScope = "true";
		if (!scope.allStores()) {
			params.addValue("stores", scope.stores());
			inScope = "(vb.allStores OR EXISTS (SELECT 1 FROM VoucherBatchStore s WHERE s.batchID = vb.batchID"
					+ " AND s.storeID IN (:stores)))";
		}
		return jdbc.query("""
				SELECT vb.batchID, vb.name, vb.status, vb.endDate, %s AS inScope,
					COUNT(vc.codeID) FILTER (WHERE vc.createdAt >= :start AND vc.createdAt < :end) AS created,
					COUNT(vc.codeID) FILTER (WHERE vc.issuedAt >= :start AND vc.issuedAt < :end) AS issued,
					COUNT(vc.codeID) FILTER (WHERE vc.status = 'ISSUED' AND vc.validTo >= :fromDate
						AND vc.validTo <= :toDate AND vc.validTo < :today) AS expiredUnused,
					COUNT(vc.codeID) FILTER (WHERE vc.cancelledAt >= :start AND vc.cancelledAt < :end) AS cancelled
				FROM VoucherBatch vb
				LEFT JOIN VoucherCode vc ON vc.batchID = vb.batchID
				GROUP BY vb.batchID, vb.name, vb.status, vb.endDate, vb.allStores
				ORDER BY vb.batchID
				""".formatted(inScope), params,
				(rs, row) -> new VoucherBatchRow(rs.getString("batchID"), rs.getString("name"), rs.getString("status"),
						rs.getObject("endDate", LocalDate.class), rs.getBoolean("inScope"), rs.getInt("created"),
						rs.getInt("issued"), rs.getInt("expiredUnused"), rs.getInt("cancelled")));
	}

	// ---------------------------------------------------------------- tiện ích

	private static MapSqlParameterSource range(ReportPeriod period) {
		return new MapSqlParameterSource().addValue("start", period.start()).addValue("end", period.end());
	}

	private static String storeFilter(ReportScope scope, String column, MapSqlParameterSource params) {
		if (scope.allStores()) {
			return "";
		}
		params.addValue("stores", scope.stores());
		return " AND " + column + " IN (:stores)";
	}

	private static <E extends Enum<E>> E ordinal(E[] values, ResultSet rs, String column) throws SQLException {
		int value = rs.getInt(column);
		return rs.wasNull() || value < 0 || value >= values.length ? null : values[value];
	}
}
