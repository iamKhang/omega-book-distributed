package com.omegabook.server.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.server.support.TestcontainersConfig;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tạo dữ liệu mẫu trên một CSDL trống (PostgreSQL thật, lưu file trên đĩa) rồi kiểm tra số lượng và tính nhất quán:
 * tồn kho khớp sổ kho, công nợ khớp chứng từ, tiền phải có của từng ca khớp công thức, chốt sổ khớp hoá đơn, điểm
 * khách hàng khớp hoá đơn, mã chứng từ khớp ngày, báo cáo có số liệu, chạy lại không tạo thêm, từ chối CSDL đã có
 * hoá đơn, nhân viên mẫu đăng nhập và bán được hàng.
 * <p>
 * Mặc định chạy thu nhỏ (ít ngày, ít hoá đơn) để {@code mvn verify} nhanh. Chạy đủ quy mô như bản triển khai:
 * {@code mvn -o verify -pl omega-book-server -am -Dtest=DemoDataSeederIntegrationTest -Ddemo.scale=1 -Ddemo.days=183
 * -Dsurefire.failIfNoSpecifiedTests=false}.
 */
@SpringBootTest(properties = { "spring.jpa.hibernate.ddl-auto=validate",
		"omega.security.jwt.secret=integration-test-secret-0123456789abcdef",
		"omega.sales.draft-cleanup.enabled=false", "omega.product-import.cleanup-enabled=false",
		"omega.initial-admin.enabled=true", "omega.demo-data.enabled=true",
		"omega.demo-data.scale=${demo.scale:0.25}", "omega.demo-data.days=${demo.days:21}" })
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DemoDataSeederIntegrationTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private DemoDataSeeder seeder;

	@Autowired
	private Clock clock;

	/** Ảnh sản phẩm mẫu lưu vào một thư mục tạm riêng, xoá khi JVM kết thúc. */
	@DynamicPropertySource
	static void storageDirectory(DynamicPropertyRegistry registry) throws IOException {
		Path directory = Files.createTempDirectory("omega-demo-data-test-");
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			try (Stream<Path> paths = Files.walk(directory)) {
				paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
			} catch (IOException e) {
				// Thư mục tạm: bỏ qua
			}
		}));
		registry.add("omega.storage.dir", directory::toString);
	}

	@Value("${omega.demo-data.scale}")
	private double scale;

	@Value("${omega.demo-data.days}")
	private int days;

	private int count(String sql, Object... args) {
		Integer result = jdbc.queryForObject(sql, Integer.class, args);
		return result == null ? 0 : result;
	}

	/** Số tối thiểu của loại chứng từ phát sinh theo ngày (không phụ thuộc lượng khách). */
	private int perDay(int fullScale) {
		return days >= 183 ? fullScale : Math.max(1, (int) (fullScale * days / 183.0 * 0.5));
	}

	/** Số tối thiểu của loại chứng từ phát sinh theo lượng bán (bản thu nhỏ: có thể là 0 với loại hiếm). */
	private int perSale(int fullScale) {
		return days >= 183 && scale >= 1 ? fullScale : (int) (fullScale * scale * days / 183.0 * 0.4);
	}

	private boolean fullScale() {
		return days >= 183 && scale >= 1;
	}

	@Test
	@Order(1)
	void seedingCompletedAndReportsItsTime() {
		Map<String, Object> run = jdbc.queryForMap("SELECT status, startedAt, finishedAt, summary FROM DemoDataRun");
		assertThat(run.get("status")).isEqualTo("COMPLETED");
		JsonNode summary = json.readTree((String) run.get("summary"));
		System.out.printf("%n=== Dữ liệu mẫu (tỉ lệ %s, %d ngày): tạo trong %d giây ===%n%s%n%n", scale, days,
				summary.get("seconds").asInt(), summary.toPrettyString());
		assertThat(summary.get("skipped").size()).as("việc bị quy tắc nghiệp vụ từ chối: %s", summary.get("skipped"))
				.isLessThanOrEqualTo(6);
		if (fullScale()) {
			assertThat(summary.get("seconds").asInt()).as("thời gian tạo dữ liệu mẫu (giây)").isLessThan(240);
		}
		// Đồng hồ nghiệp vụ trở lại giờ thật sau khi tạo xong.
		assertThat(Duration.between(LocalDateTime.now(clock), LocalDateTime.now(clock.getZone())).abs())
				.isLessThan(Duration.ofSeconds(5));
	}

	@Test
	@Order(2)
	void masterDataReachesTheMinimums() {
		assertThat(count("SELECT count(*) FROM Store")).isEqualTo(3);
		assertThat(jdbc.queryForList("SELECT count(*) FROM Register GROUP BY storeID", Integer.class))
				.hasSize(3).allMatch(registers -> registers >= 2 && registers <= 3);
		assertThat(count("SELECT count(*) FROM RegisterDevice")).isGreaterThanOrEqualTo(8);
		assertThat(count("SELECT count(*) FROM Employee")).isGreaterThanOrEqualTo(61);
		assertThat(count("SELECT count(*) FROM Employee WHERE NOT status")).isGreaterThanOrEqualTo(3);
		assertThat(count("SELECT count(DISTINCT employeeID) FROM PermissionOverride")).isGreaterThanOrEqualTo(3);
		assertThat(count("SELECT count(*) FROM SystemSettingAudit")).isGreaterThanOrEqualTo(5);
		assertThat(count("SELECT count(*) FROM Product")).isGreaterThanOrEqualTo(300);
		assertThat(count("SELECT count(*) FROM Product WHERE productID NOT IN (SELECT productID FROM ProductImage)"))
				.as("sản phẩm chưa có ảnh").isZero();
		assertThat(count("SELECT count(*) FROM (SELECT productID FROM ProductImage GROUP BY 1 HAVING count(*) > 1) x"))
				.isGreaterThanOrEqualTo(50);
		assertThat(count("SELECT count(*) FROM ProductImage WHERE width <> 600 OR height <> 900")).isZero();
		assertThat(count("SELECT count(*) FROM Brand")).isGreaterThanOrEqualTo(50);
		assertThat(count("SELECT count(*) FROM Supplier")).isGreaterThanOrEqualTo(50);
		assertThat(count("SELECT count(*) FROM Customer")).isGreaterThanOrEqualTo(500);
		assertThat(count("SELECT count(DISTINCT phoneNumber) FROM Customer")).isEqualTo(count("SELECT count(*) FROM Customer"));
		assertThat(count("SELECT count(*) FROM Promotion")).isGreaterThanOrEqualTo(50);
		assertThat(count("SELECT count(*) FROM VoucherBatch")).isGreaterThanOrEqualTo(50);
		assertThat(count("SELECT count(*) FROM VoucherCode")).isGreaterThanOrEqualTo(500);
		assertThat(count("SELECT count(*) FROM Shift")).isGreaterThanOrEqualTo(50);
		// Tài khoản Quản trị không bị đụng tới; tài khoản mẫu đều dùng chung một mật khẩu đã băm BCrypt.
		assertThat(count("SELECT count(DISTINCT password) FROM Account WHERE employeeID <> 'ADMIN'")).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT DISTINCT password FROM Account WHERE employeeID <> 'ADMIN'", String.class))
				.startsWith("{bcrypt}");
	}

	@Test
	@Order(3)
	void transactionsReachTheMinimums() {
		assertThat(count("SELECT count(*) FROM Bill")).isGreaterThanOrEqualTo(perSale(3000));
		assertThat(jdbc.queryForList("SELECT DISTINCT paymentMethod FROM Bill", String.class))
				.containsExactlyInAnyOrder("CASH", "ATM", "PAYOS", "MOMO");
		assertThat(count("SELECT max(n) FROM (SELECT count(*) n FROM OrderDetail GROUP BY orderID) x")).isBetween(2, 8);
		assertThat(count("SELECT count(*) FROM PaymentAttempt WHERE status = 'PAID' AND orderID IS NOT NULL"))
				.isEqualTo(count("SELECT count(*) FROM Bill WHERE paymentMethod IN ('PAYOS', 'MOMO')"));
		assertThat(count("SELECT count(*) FROM PaymentEvent")).isGreaterThan(count("SELECT count(*) FROM PaymentAttempt"));
		assertThat(count("SELECT count(*) FROM PurchaseOrder")).isGreaterThanOrEqualTo(60);
		assertThat(count("SELECT count(*) FROM GoodsReceipt")).isGreaterThanOrEqualTo(80);
		assertThat(count("SELECT count(*) FROM SupplierTransaction WHERE transactionType = 2"))
				.isGreaterThanOrEqualTo(perDay(60));
		assertThat(count("SELECT count(*) FROM SupplierReturn")).isGreaterThanOrEqualTo(perDay(50));
		assertThat(count("SELECT count(*) FROM StockTransfer")).isGreaterThanOrEqualTo(perDay(50));
		assertThat(count("SELECT count(*) FROM Stocktake")).isGreaterThanOrEqualTo(perDay(50));
		assertThat(count("SELECT count(*) FROM StockWriteOff")).isGreaterThanOrEqualTo(perDay(50));
		assertThat(count("SELECT count(*) FROM ReturnOrder")).isGreaterThanOrEqualTo(perSale(80));
		assertThat(count("SELECT count(*) FROM ReturnOrder WHERE refundStatus = 2")).isGreaterThanOrEqualTo(perSale(50));
		assertThat(count("SELECT count(*) FROM CashDrop")).isGreaterThanOrEqualTo(perSale(60));
		assertThat(count("SELECT count(*) FROM PettyCash")).isGreaterThanOrEqualTo(perDay(60));
		assertThat(count("SELECT count(*) FROM VoucherRedemption")).isGreaterThanOrEqualTo(perSale(50));
		if (fullScale()) {
			assertThat(count("SELECT count(DISTINCT status) FROM PurchaseOrder")).isGreaterThanOrEqualTo(5);
			assertThat(count("SELECT count(DISTINCT status) FROM StockTransfer")).isEqualTo(3);
			assertThat(count("SELECT count(DISTINCT status) FROM Stocktake")).isGreaterThanOrEqualTo(2);
			assertThat(count("SELECT count(DISTINCT status) FROM ReturnOrder")).isEqualTo(3);
			assertThat(count("SELECT count(*) FROM PettyCash WHERE status = 'VOIDED'")).isGreaterThanOrEqualTo(3);
			assertThat(count("SELECT count(*) FROM PettyCash WHERE approvedBy IS NOT NULL")).isGreaterThanOrEqualTo(10);
			assertThat(count("SELECT count(*) FROM CashSession WHERE reviewedAt IS NOT NULL")).isGreaterThanOrEqualTo(5);
			assertThat(count("SELECT count(*) FROM StocktakeLine WHERE countedQuantity <> systemQuantity"))
					.isGreaterThanOrEqualTo(20);
		}
	}

	@Test
	@Order(4)
	void stockNeverGoesNegativeAndEqualsTheLedger() {
		assertThat(count("SELECT count(*) FROM StockLevel WHERE onHand < 0 OR damaged < 0")).isZero();
		assertThat(count("SELECT count(*) FROM StockMovement WHERE balanceAfter < 0")).isZero();
		assertThat(count("""
				SELECT count(*) FROM (
					SELECT storeID, productID, bucket, sum(quantity) AS total FROM StockMovement GROUP BY 1, 2, 3
				) m FULL JOIN StockLevel l USING (storeID, productID)
				WHERE (m.bucket = 0 AND m.total <> l.onHand) OR (m.bucket = 1 AND m.total <> l.damaged)
					OR m.storeID IS NULL AND (l.onHand <> 0 OR l.damaged <> 0) OR l.storeID IS NULL
				""")).as("tồn kho lệch tổng sổ kho").isZero();
		// Số dư sau từng dòng sổ kho là tổng luỹ kế đúng thứ tự ghi.
		assertThat(count("""
				SELECT count(*) FROM (
					SELECT balanceAfter, sum(quantity) OVER (PARTITION BY storeID, productID, bucket ORDER BY movementID) AS running
					FROM StockMovement
				) x WHERE balanceAfter <> running
				""")).isZero();
		assertThat(count("""
				SELECT count(*) FROM (SELECT createdAt, lag(createdAt) OVER (ORDER BY movementID) AS previous FROM StockMovement) x
				WHERE createdAt < previous
				""")).as("sổ kho ghi lùi thời gian").isZero();
		// Giá vốn bình quân nằm giữa 0 và giá bán.
		assertThat(count("SELECT count(*) FROM StockMovement WHERE unitCost < 0")).isZero();
	}

	@Test
	@Order(5)
	void payablesReconcileWithDocuments() {
		assertThat(count("""
				SELECT count(*) FROM Supplier s WHERE abs(
					coalesce((SELECT sum(total) FROM GoodsReceipt g WHERE g.supplierID = s.supplierID), 0)
					- coalesce((SELECT sum(d.lineTotal) FROM SupplierReturnDetail d JOIN SupplierReturn r USING (supplierReturnID)
						WHERE r.supplierID = s.supplierID), 0)
					+ coalesce((SELECT sum(amount) FROM SupplierTransaction t
						WHERE t.supplierID = s.supplierID AND transactionType = 2), 0)
					- coalesce((SELECT sum(amount) FROM SupplierTransaction t WHERE t.supplierID = s.supplierID), 0)) > 0.01
				""")).as("công nợ lệch chứng từ").isZero();
		assertThat(count("""
				SELECT count(*) FROM (SELECT supplierID, sum(amount) AS balance FROM SupplierTransaction GROUP BY 1) x
				WHERE balance < -0.01
				""")).as("nhà cung cấp bị trả thừa").isZero();
		assertThat(count("SELECT count(*) FROM GoodsReceipt g WHERE abs(total - (SELECT sum(lineTotal) FROM "
				+ "GoodsReceiptDetail d WHERE d.receiptID = g.receiptID)) > 0.01")).isZero();
		if (fullScale()) {
			// Có khoản nợ đã quá hạn mà chưa trả hết.
			assertThat(count("""
					SELECT count(*) FROM (SELECT supplierID, sum(amount) AS balance, min(dueDate) FILTER (WHERE transactionType = 0
						AND dueDate < current_date) AS due FROM SupplierTransaction GROUP BY 1) x WHERE balance > 0 AND due IS NOT NULL
					""")).isPositive();
		}
	}

	@Test
	@Order(6)
	void everyClosedCashSessionMatchesTheFormula() {
		assertThat(count("SELECT count(*) FROM CashSession WHERE status = 'CLOSED'")).isGreaterThanOrEqualTo(perDay(500));
		// Tiền phải có = tiền đầu ca + bán tiền mặt + thu thêm đổi hàng bằng tiền mặt − nộp giữa ca − phiếu chi + phiếu thu.
		assertThat(count("""
				SELECT count(*) FROM CashSession s WHERE status = 'CLOSED' AND abs(expectedCash - (openingCounted
					+ coalesce((SELECT sum(totalDue) FROM Bill b WHERE b.cashSessionID = s.sessionID AND paymentMethod = 'CASH'), 0)
					+ coalesce((SELECT sum(amountDue) FROM ReturnOrder r WHERE r.cashSessionID = s.sessionID AND r.status = 1
						AND amountDueAtm IS NOT TRUE), 0)
					- coalesce((SELECT sum(amount) FROM CashDrop d WHERE d.sessionID = s.sessionID), 0)
					- coalesce((SELECT sum(amount) FROM PettyCash p WHERE p.sessionID = s.sessionID AND p.status = 'DONE'
						AND kind = 'CASH_OUT'), 0)
					+ coalesce((SELECT sum(amount) FROM PettyCash p WHERE p.sessionID = s.sessionID AND p.status = 'DONE'
						AND kind = 'CASH_IN'), 0))) > 0.01
				""")).as("ca có tiền phải có lệch công thức").isZero();
		assertThat(count("SELECT count(*) FROM CashSession s WHERE status = 'CLOSED' AND abs(countedCash - (SELECT "
				+ "sum(denomination * quantity) FROM CashSessionCount c WHERE c.sessionID = s.sessionID AND c.phase = 'CLOSING')) > 0.01"))
				.as("tiền đếm cuối ca lệch bảng kê tờ tiền").isZero();
		// Ca sau của một quầy mở đúng bằng tiền ca trước để lại.
		assertThat(count("""
				SELECT count(*) FROM (SELECT openingCounted, lag(keptFloat) OVER (PARTITION BY registerID ORDER BY openedAt) AS kept
					FROM CashSession) x WHERE kept IS NOT NULL AND abs(openingCounted - kept) > 0.01
				""")).isZero();
		// Mọi chênh lệch đều đã giải trình; chênh vượt ngưỡng đã được quản lý xem (ca của ngày đã chốt sổ).
		assertThat(count("""
				SELECT count(*) FROM CashSession s JOIN DayClose d USING (storeID, businessDate)
				WHERE abs(countedCash - expectedCash) >= 0.5 AND (explanation IS NULL OR needsReview AND reviewedAt IS NULL)
				""")).isZero();
		assertThat(count("SELECT count(*) FROM CashSession WHERE witnessID = closedBy")).isZero();
	}

	@Test
	@Order(7)
	void everyPastDayIsClosedAndMatchesItsBills() {
		Map<String, Object> run = jdbc.queryForMap("SELECT firstDay, lastDay FROM DemoDataRun");
		LocalDate first = ((java.sql.Date) run.get("firstDay")).toLocalDate();
		LocalDate last = ((java.sql.Date) run.get("lastDay")).toLocalDate();
		assertThat(java.time.temporal.ChronoUnit.DAYS.between(first, last)).isEqualTo(days);
		assertThat(count("SELECT count(*) FROM DayClose WHERE businessDate >= ? AND businessDate < ?", first, last))
				.as("mỗi cửa hàng một phiếu chốt sổ cho từng ngày đã qua").isEqualTo(3 * days);
		assertThat(count("""
				SELECT count(*) FROM DayClose d WHERE billCount <> (SELECT count(*) FROM Bill b JOIN CashSession s
						ON s.sessionID = b.cashSessionID WHERE s.storeID = d.storeID AND s.businessDate = d.businessDate)
					OR abs(cashSales - coalesce((SELECT sum(totalDue) FROM Bill b JOIN CashSession s ON s.sessionID = b.cashSessionID
						WHERE s.storeID = d.storeID AND s.businessDate = d.businessDate AND b.paymentMethod = 'CASH'), 0)) > 0.01
					OR abs(atmSales - coalesce((SELECT sum(totalDue) FROM Bill b JOIN CashSession s ON s.sessionID = b.cashSessionID
						WHERE s.storeID = d.storeID AND s.businessDate = d.businessDate AND b.paymentMethod = 'ATM'), 0)) > 0.01
					OR abs(payosSales + momoSales - coalesce((SELECT sum(totalDue) FROM Bill b JOIN CashSession s
						ON s.sessionID = b.cashSessionID WHERE s.storeID = d.storeID AND s.businessDate = d.businessDate
						AND b.paymentMethod IN ('PAYOS', 'MOMO')), 0)) > 0.01
					OR abs(drops - coalesce((SELECT sum(amount) FROM CashDrop c JOIN CashSession s USING (sessionID)
						WHERE s.storeID = d.storeID AND s.businessDate = d.businessDate), 0)) > 0.01
					OR abs(varianceTotal - (SELECT sum(countedCash - expectedCash) FROM CashSession s
						WHERE s.storeID = d.storeID AND s.businessDate = d.businessDate)) > 0.01
				""")).as("phiếu chốt sổ lệch hoá đơn / ca").isZero();
		// Mọi hoá đơn đều thuộc một ca của đúng cửa hàng, đúng ngày, trong giờ mở ca.
		assertThat(count("""
				SELECT count(*) FROM Bill b LEFT JOIN CashSession s ON s.sessionID = b.cashSessionID
				WHERE s.sessionID IS NULL OR s.storeID <> b.storeID OR b.orderAt < s.openedAt
					OR s.closedAt IS NOT NULL AND b.orderAt > s.closedAt
				""")).isZero();
		assertThat(count("SELECT count(*) FROM Bill WHERE orderAt::time < '07:30' OR orderAt::time > '22:00'")).isZero();
	}

	@Test
	@Order(8)
	void customerPointsMatchBillsAndReturns() {
		assertThat(count("""
				SELECT count(*) FROM Customer c WHERE c.customerID <> 'KH000000000' AND score <>
					coalesce((SELECT sum(floor(totalDue / 100 + 0.5)) FROM Bill b WHERE b.customerID = c.customerID), 0)
					+ coalesce((SELECT sum(pointsChange) FROM ReturnOrder r JOIN Bill b USING (orderID)
						WHERE b.customerID = c.customerID AND r.status = 1), 0)
				""")).as("khách hàng có điểm lệch hoá đơn").isZero();
		assertThat(count("SELECT score FROM Customer WHERE customerID = 'KH000000000'")).isZero();
		assertThat(count("SELECT count(*) FROM Customer WHERE score >= 1000")).isPositive();
		// Hoá đơn = tổng dòng − giảm giá hoá đơn − voucher (không âm, không vượt tạm tính).
		assertThat(count("SELECT count(*) FROM Bill WHERE totalDue < 0 OR totalDue > subTotal + 0.01 OR moneyGiven + 0.01 < totalDue"))
				.isZero();
		assertThat(count("SELECT count(*) FROM Bill b WHERE abs(subTotal - (SELECT sum(lineTotal) FROM OrderDetail d "
				+ "WHERE d.orderID = b.orderID)) > 0.01")).isZero();
		// Đổi trả: trong hạn 7 ngày, số lượng trả không vượt số đã mua; hoàn tiền xong có số tham chiếu.
		assertThat(count("SELECT count(*) FROM ReturnOrder r JOIN Bill b USING (orderID) WHERE r.orderDate < b.orderAt "
				+ "OR r.orderDate::date > b.orderAt::date + 7")).isZero();
		assertThat(count("""
				SELECT count(*) FROM (SELECT r.orderID, d.productID, sum(d.quantity) AS returned FROM ReturnOrderDetail d
					JOIN ReturnOrder r USING (returnOrderID) WHERE r.status <> 2 GROUP BY 1, 2) x
				JOIN OrderDetail o USING (orderID, productID) WHERE x.returned > o.quantity
				""")).isZero();
		assertThat(count("SELECT count(*) FROM ReturnOrder WHERE refundStatus = 2 AND (refundReference IS NULL OR refund <= 0 "
				+ "OR refundedAt < decidedAt)")).isZero();
		// Voucher: mỗi mã dùng một lần, trong hạn dùng.
		assertThat(count("SELECT count(*) FROM (SELECT codeID FROM VoucherRedemption WHERE reversedAt IS NULL GROUP BY 1 HAVING count(*) > 1) x")).isZero();
		assertThat(count("""
				SELECT count(*) FROM VoucherRedemption v JOIN VoucherCode c USING (codeID) JOIN Bill b ON b.orderID = v.orderID
				WHERE b.orderAt::date < c.validFrom OR b.orderAt::date > c.validTo
				""")).isZero();
		// Khuyến mãi: hoá đơn chỉ hưởng chương trình đang trong thời gian áp dụng.
		assertThat(count("SELECT count(*) FROM Bill b JOIN Promotion p USING (promotionID) WHERE b.orderAt::date < "
				+ "p.startedDate OR b.orderAt::date > p.endedDate")).isZero();
	}

	@Test
	@Order(9)
	void documentNumbersCarryTheirDateAndFollowTime() {
		record Doc(String table, String id, String at) {
		}
		for (Doc doc : List.of(new Doc("Bill", "orderID", "orderAt"), new Doc("GoodsReceipt", "receiptID", "receivedAt"),
				new Doc("PurchaseOrder", "purchaseOrderID", "orderDate"), new Doc("ReturnOrder", "returnOrderID", "orderDate"),
				new Doc("CashSession", "sessionID", "openedAt"), new Doc("CashDrop", "dropID", "createdAt"),
				new Doc("PettyCash", "pettyCashID", "createdAt"), new Doc("DayClose", "dayCloseID", "createdAt"),
				new Doc("PaymentAttempt", "attemptID", "createdAt"), new Doc("StockTransfer", "transferID", "createdAt"),
				new Doc("Stocktake", "stocktakeID", "createdAt"), new Doc("StockWriteOff", "writeOffID", "createdAt"),
				new Doc("SupplierReturn", "supplierReturnID", "createdAt"), new Doc("Promotion", "promotionID", "createdAt"),
				new Doc("VoucherBatch", "batchID", "createdAt"), new Doc("Shift", "shiftID", "startedAt"))) {
			assertThat(count("SELECT count(*) FROM " + doc.table() + " WHERE " + doc.id() + " ~ '^[A-Z]+[0-9]{12,}$' AND "
					+ "position(to_char(" + doc.at() + ", 'DDMMYYYY') in " + doc.id() + ") = 0"))
					.as("mã %s không mang ngày lập", doc.table()).isZero();
			// Mọi mã của bảng đều theo mẫu "tiền tố + ngày + số thứ tự" (bản thu nhỏ có thể chưa có chứng từ loại hiếm).
			assertThat(count("SELECT count(*) FROM " + doc.table() + " WHERE " + doc.id() + " ~ '^[A-Z]+[0-9]{12,}$'"))
					.as("số %s có mã theo ngày", doc.table()).isEqualTo(count("SELECT count(*) FROM " + doc.table()));
			assertThat(count("SELECT count(*) FROM " + doc.table() + " WHERE " + doc.at() + " > ?", LocalDateTime.now(clock)))
					.as("%s ghi ở tương lai", doc.table()).isZero();
		}
		// Số thứ tự trong ngày của hoá đơn tăng theo giờ bán.
		assertThat(count("""
				SELECT count(*) FROM (SELECT orderID, orderAt, lag(orderID) OVER (ORDER BY orderAt, orderID) AS previousId,
					lag(orderAt) OVER (ORDER BY orderAt, orderID) AS previousAt FROM Bill) x
				WHERE previousAt::date = orderAt::date AND previousId > orderID
				""")).isZero();
	}

	@Test
	@Order(10)
	void reportsAndListsReturnData() throws Exception {
		String token = login("admin", "admin");
		Map<String, Object> run = jdbc.queryForMap("SELECT firstDay, lastDay FROM DemoDataRun");
		String range = "?from=" + run.get("firstDay") + "&to=" + run.get("lastDay");
		JsonNode sales = getJson(token, ApiPaths.REPORTS_SALES + range);
		assertThat(sales.get("totals").get("billCount").asInt()).isEqualTo(count("SELECT count(*) FROM Bill"));
		assertThat(sales.get("totals").get("netRevenue").asDouble()).isPositive();
		assertThat(sales.get("totals").get("grossProfit").asDouble()).as("lãi gộp").isPositive()
				.isLessThan(sales.get("totals").get("netRevenue").asDouble());
		assertThat(sales.get("series").size()).isGreaterThanOrEqualTo(days);
		assertThat(sales.get("byStore").size()).isEqualTo(3);
		assertThat(getJson(token, ApiPaths.REPORTS_PRODUCTS + range).get("rows").size()).isGreaterThanOrEqualTo(50);
		assertThat(getJson(token, ApiPaths.REPORTS_CUSTOMERS + range).get("topCustomers").size()).isPositive();
		JsonNode employees = getJson(token, ApiPaths.REPORTS_EMPLOYEES + range);
		assertThat(employees.get("sellers").size()).isGreaterThanOrEqualTo(10);
		assertThat(employees.get("cashiers").size()).isGreaterThanOrEqualTo(10);
		assertThat(nonEmpty(getJson(token, ApiPaths.REPORTS_PROMOTIONS + range))).isTrue();
		assertThat(nonEmpty(getJson(token, ApiPaths.REPORTS_VOUCHERS + range))).isTrue();
		assertThat(nonEmpty(getJson(token, ApiPaths.REPORTS_DOCUMENTS + range))).isTrue();
		assertThat(nonEmpty(getJson(token, ApiPaths.STOCK_SUMMARY + range + "&storeId=ST001"))).isTrue();
		for (String list : List.of(ApiPaths.PRODUCTS, ApiPaths.CUSTOMERS, ApiPaths.BILLS, ApiPaths.RETURNS,
				ApiPaths.REFUNDS, ApiPaths.PURCHASE_ORDERS, ApiPaths.GOODS_RECEIPTS, ApiPaths.SUPPLIER_RETURNS,
				ApiPaths.PAYABLES, ApiPaths.TRANSFERS, ApiPaths.STOCKTAKES, ApiPaths.WRITE_OFFS, ApiPaths.PROMOTIONS,
				ApiPaths.VOUCHER_BATCHES, ApiPaths.CASH_SESSIONS, ApiPaths.DAY_CLOSES, ApiPaths.PETTY_CASH,
				ApiPaths.PAYMENT_TRANSACTIONS, ApiPaths.EMPLOYEES, ApiPaths.LOGIN_SESSIONS)) {
			JsonNode page = getJson(token, list);
			// Bản thu nhỏ có thể chưa phát sinh đổi trả, hoàn tiền; các danh sách khác luôn có dữ liệu.
			if (fullScale() || !List.of(ApiPaths.RETURNS, ApiPaths.REFUNDS).contains(list)) {
				assertThat(nonEmpty(page)).as("danh sách %s có dữ liệu", list).isTrue();
			}
		}
	}

	@Test
	@Order(11)
	void secondRunIsANoOp() {
		int bills = count("SELECT count(*) FROM Bill");
		int employees = count("SELECT count(*) FROM Employee");
		assertThat(seeder.run()).isEqualTo(DemoDataSeeder.Outcome.ALREADY_DONE);
		assertThat(count("SELECT count(*) FROM Bill")).isEqualTo(bills);
		assertThat(count("SELECT count(*) FROM Employee")).isEqualTo(employees);
		assertThat(count("SELECT count(*) FROM DemoDataRun")).isEqualTo(1);
	}

	@Test
	@Order(12)
	void refusesADatabaseThatHasBillsButNoMarker() {
		Map<String, Object> marker = jdbc.queryForMap("SELECT * FROM DemoDataRun");
		int bills = count("SELECT count(*) FROM Bill");
		int products = count("SELECT count(*) FROM Product");
		jdbc.update("DELETE FROM DemoDataRun");
		try {
			assertThat(seeder.run()).isEqualTo(DemoDataSeeder.Outcome.REFUSED);
			assertThat(count("SELECT count(*) FROM DemoDataRun")).isZero();
			assertThat(count("SELECT count(*) FROM Bill")).isEqualTo(bills);
			assertThat(count("SELECT count(*) FROM Product")).isEqualTo(products);
		} finally {
			jdbc.update("INSERT INTO DemoDataRun (runID, status, startedAt, finishedAt, scale, firstDay, lastDay, summary) "
					+ "VALUES (1, ?, ?, ?, ?, ?, ?, ?)", marker.get("status"), marker.get("startedAt"), marker.get("finishedAt"),
					marker.get("scale"), marker.get("firstDay"), marker.get("lastDay"), marker.get("summary"));
		}
	}

	@Test
	@Order(13)
	void seededCashierLogsInWithTheDemoPasswordAndSells() throws Exception {
		// Một thu ngân mẫu của cửa hàng đầu tiên hiện không giữ ca nào; Quầy 1 hôm nay để trống cho người xem.
		String cashier = jdbc.queryForObject("""
				SELECT e.employeeID FROM Employee e JOIN RoleAssignment ra ON ra.employeeID = e.employeeID
				WHERE e.status AND e.storeID = 'ST001' AND ra.roleID = 'SALES_STAFF'
					AND e.employeeID NOT IN (SELECT openedBy FROM CashSession WHERE status = 'OPEN')
				ORDER BY e.employeeID LIMIT 1
				""", String.class);
		assertThat(count("SELECT count(*) FROM CashSession WHERE registerID = 'ST001-Q1' AND status = 'OPEN'")).isZero();
		assertThat(loginStatus(cashier, "sai-mat-khau")).isEqualTo(401);
		String token = login(cashier, DemoDataSeeder.DEMO_PASSWORD);
		String inactive = jdbc.queryForObject("SELECT employeeID FROM Employee WHERE NOT status LIMIT 1", String.class);
		assertThat(loginStatus(inactive, DemoDataSeeder.DEMO_PASSWORD)).isNotEqualTo(200);

		double opening = jdbc.queryForObject("SELECT coalesce((SELECT keptFloat FROM CashSession WHERE registerID = "
				+ "'ST001-Q1' AND status = 'CLOSED' ORDER BY closedAt DESC LIMIT 1), 2000000)", Double.class);
		MvcResult opened = mvc.perform(post(ApiPaths.CASH_SESSIONS).header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
						new OpenCashSessionRequest("ST001-Q1", DemoDay.counts(opening, true), null))))
				.andReturn();
		assertThat(opened.getResponse().getStatus()).as(opened.getResponse().getContentAsString()).isEqualTo(201);

		Map<String, Object> product = jdbc.queryForMap("SELECT l.productID, l.onHand, p.price FROM StockLevel l JOIN Product p "
				+ "USING (productID) WHERE l.storeID = 'ST001' AND l.onHand >= 2 ORDER BY l.productID LIMIT 1");
		String productId = (String) product.get("productID");
		int bills = count("SELECT count(*) FROM Bill");
		MvcResult sold = mvc.perform(post(ApiPaths.SALES_CHECKOUT).header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new CheckoutRequest("KH000000000", List.of(new CartItem(productId, 1)), null,
						PaymentMethod.CASH, 1_000_000.0, null, "ST001-Q1", null))))
				.andReturn();
		assertThat(sold.getResponse().getStatus()).as(sold.getResponse().getContentAsString()).isEqualTo(201);
		BillDto bill = json.readValue(sold.getResponse().getContentAsByteArray(), BillDto.class);
		assertThat(bill.totalDue()).isPositive();
		assertThat(bill.orderAt()).isAfter(LocalDateTime.now(clock).minusMinutes(1));
		assertThat(count("SELECT count(*) FROM Bill")).isEqualTo(bills + 1);
		assertThat(count("SELECT onHand FROM StockLevel WHERE storeID = 'ST001' AND productID = ?", productId))
				.isEqualTo((Integer) product.get("onHand") - 1);
	}

	private int loginStatus(String id, String password) throws Exception {
		return mvc.perform(post(ApiPaths.AUTH_LOGIN).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(id, password, true)))).andReturn().getResponse().getStatus();
	}

	private String login(String id, String password) throws Exception {
		MvcResult result = mvc.perform(post(ApiPaths.AUTH_LOGIN).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(id, password, true)))).andReturn();
		assertThat(result.getResponse().getStatus()).as("đăng nhập %s", id).isEqualTo(200);
		return json.readValue(result.getResponse().getContentAsByteArray(), LoginResponse.class).accessToken();
	}

	private JsonNode getJson(String token, String url) throws Exception {
		MvcResult result = mvc.perform(get(url).header("Authorization", "Bearer " + token)).andReturn();
		assertThat(result.getResponse().getStatus()).as("GET %s: %s", url, result.getResponse().getContentAsString())
				.isEqualTo(200);
		return json.readTree(result.getResponse().getContentAsByteArray());
	}

	/** Phản hồi có ít nhất một danh sách không rỗng (trang kết quả hoặc bảng của báo cáo). */
	private static boolean nonEmpty(JsonNode node) {
		if (node.isArray()) {
			return !node.isEmpty();
		}
		for (JsonNode child : node) {
			if ((child.isArray() || child.isObject()) && nonEmpty(child)) {
				return true;
			}
		}
		return false;
	}
}
