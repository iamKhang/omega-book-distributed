package com.omegabook.server.cash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.cash.NoteRequest;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.server.support.IntegrationTest;

class CashSessionIntegrationTest extends IntegrationTest {

	private static final String SEEDED_SESSION = "CATEST0001"; // ST001-Q1, Trần Thị Bán mở, đầu ca 1.000.000đ
	private static final String OTHER_STORE_SESSION = "CATEST0002";
	private static final String REGISTER_1 = "ST001-Q1";
	private static final String REGISTER_2 = "ST001-Q2"; // chưa mở ca
	private static final String PEN = "SP21010001"; // 20.000đ
	private static final String BOOK = "SP11020001"; // 100.000đ, giảm còn 85.000đ

	@Autowired
	private Clock clock;

	private String manager;
	private String staff;
	private String accountant;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
		accountant = login(ACCOUNTANT);
	}

	// ----------------------------------------------------------------------------- helpers

	private static List<CashCountLine> counts(int... denominationQuantityPairs) {
		List<CashCountLine> lines = new ArrayList<>();
		for (int i = 0; i < denominationQuantityPairs.length; i += 2) {
			lines.add(new CashCountLine(denominationQuantityPairs[i], denominationQuantityPairs[i + 1]));
		}
		return lines;
	}

	private static Confirmation by(String employeeId) {
		return new Confirmation(employeeId, PASSWORD);
	}

	private CashSessionDto open(String token, String registerId, List<CashCountLine> counts) throws Exception {
		return read(postJson(token, "/api/cash-sessions", new OpenCashSessionRequest(registerId, counts, null))
				.andExpect(status().isCreated()).andReturn(), CashSessionDto.class);
	}

	private CashSessionDto get(String token, String sessionId) throws Exception {
		return read(getWith(token, "/api/cash-sessions/{id}", sessionId).andExpect(status().isOk()).andReturn(),
				CashSessionDto.class);
	}

	private ResultActions closeRequest(String token, String sessionId, List<CashCountLine> counts, double kept,
			Confirmation witness) throws Exception {
		return postJson(token, "/api/cash-sessions/" + sessionId + "/close",
				new CloseCashSessionRequest(counts, kept, null, witness));
	}

	private CashSessionDto close(String token, String sessionId, List<CashCountLine> counts, double kept,
			String witness) throws Exception {
		return read(closeRequest(token, sessionId, counts, kept, by(witness)).andExpect(status().isOk()).andReturn(),
				CashSessionDto.class);
	}

	private ResultActions checkoutRequest(String token, String registerId, PaymentMethod method, Double moneyGiven,
			CartItem... items) throws Exception {
		return postJson(token, "/api/sales/checkout",
				new CheckoutRequest(DEFAULT_CUSTOMER, List.of(items), null, method, moneyGiven, null, registerId));
	}

	private BillDto checkout(String registerId, PaymentMethod method, Double moneyGiven, CartItem... items)
			throws Exception {
		return read(checkoutRequest(staff, registerId, method, moneyGiven, items).andExpect(status().isCreated())
				.andReturn(), BillDto.class);
	}

	private String cashSessionOfBill(String orderId) {
		return jdbc.queryForObject("select cashSessionID from Bill where orderID = ?", String.class, orderId);
	}

	// ----------------------------------------------------------------------------- ca thu ngân

	@Test
	void cashierCountsBlindAndSeesTheVarianceOnlyAfterClosing() throws Exception {
		CashSessionDto opened = open(staff, REGISTER_2, counts(500_000, 1, 200_000, 1, 50_000, 1));
		assertThat(opened.sessionId()).matches("CA\\d{8}\\d{4}");
		assertThat(opened.status()).isEqualTo(CashSessionStatus.OPEN);
		assertThat(opened.registerId()).isEqualTo(REGISTER_2);
		assertThat(opened.openedById()).isEqualTo(STAFF);
		assertThat(opened.openingCounted()).isEqualTo(750_000);
		// Đếm mù: thu ngân không thấy số ca trước để lại hay tiền thu theo sổ.
		assertThat(opened.blind()).isTrue();
		assertThat(opened.openingExpected()).isNull();
		assertThat(opened.totals()).isNull();
		// Quầy chưa có ca trước: so với tiền lẻ đầu ca của cửa hàng.
		assertThat(get(manager, opened.sessionId()).openingExpected()).isEqualTo(1_765_000);

		BillDto cash = checkout(REGISTER_2, PaymentMethod.CASH, 50_000.0, new CartItem(PEN, 2));
		BillDto atm = checkout(REGISTER_2, PaymentMethod.ATM, null, new CartItem(BOOK, 1));
		assertThat(cashSessionOfBill(cash.orderId())).isEqualTo(opened.sessionId());
		assertThat(cashSessionOfBill(atm.orderId())).isEqualTo(opened.sessionId());
		assertThat(row("select storeID from Bill where orderID = ?", cash.orderId())).containsEntry("storeID", STORE);
		// Hai quầy đang mở ca: máy phải chọn quầy.
		checkoutRequest(staff, null, PaymentMethod.ATM, null, new CartItem(PEN, 1))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("REGISTER_REQUIRED"));

		CashSessionDto blind = read(getWith(staff, "/api/registers/{id}/session", REGISTER_2)
				.andExpect(status().isOk()).andReturn(), CashSessionDto.class);
		assertThat(blind.blind()).isTrue();
		assertThat(blind.totals()).isNull();
		CashSessionDto full = get(manager, opened.sessionId());
		assertThat(full.blind()).isFalse();
		assertThat(full.totals().billCount()).isEqualTo(2);
		assertThat(full.totals().cashSales()).isEqualTo(40_000);
		assertThat(full.totals().atmSales()).isEqualTo(85_000);

		// Nộp tiền giữa ca: quản lý xác nhận bằng mật khẩu của mình.
		String drops = "/api/cash-sessions/" + opened.sessionId() + "/drops";
		postJson(staff, drops, new CashDropRequest(counts(500_000, 1), null, by(ACCOUNTANT)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));
		postJson(staff, drops, new CashDropRequest(counts(500_000, 1), null, new Confirmation(MANAGER, "Sai123456")))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMATION_FAILED"));
		CashDropDto drop = read(postJson(staff, drops,
				new CashDropRequest(counts(500_000, 1), "Két quá nhiều tiền", by(MANAGER)))
				.andExpect(status().isCreated()).andReturn(), CashDropDto.class);
		assertThat(drop.dropId()).matches("NT\\d{8}\\d{4}");
		assertThat(drop.amount()).isEqualTo(500_000);
		assertThat(drop.approvedById()).isEqualTo(MANAGER);

		// Kết ca: người đồng kiểm là người khác, cùng cửa hàng, đang làm việc, đúng mật khẩu.
		String id = opened.sessionId();
		List<CashCountLine> closing = counts(200_000, 1, 50_000, 1, 20_000, 1, 10_000, 1); // 280.000đ
		closeRequest(staff, id, closing, 300_000, by(ACCOUNTANT)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.keptFloat").exists());
		closeRequest(staff, id, closing, 200_000, by(STAFF)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));
		closeRequest(staff, id, closing, 200_000, by(OTHER_STORE_STAFF)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));
		closeRequest(staff, id, closing, 200_000, by(INACTIVE)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CONFIRMER_NOT_ALLOWED"));
		closeRequest(staff, id, counts(300, 1), 0, by(ACCOUNTANT)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.counts").exists());

		CashSessionDto closed = close(staff, id, closing, 200_000, ACCOUNTANT);
		assertThat(closed.status()).isEqualTo(CashSessionStatus.CLOSED);
		assertThat(closed.blind()).isFalse();
		// 750.000 đầu ca + 40.000 tiền mặt bán hàng − 500.000 đã nộp.
		assertThat(closed.expected()).isEqualTo(290_000);
		assertThat(closed.counted()).isEqualTo(280_000);
		assertThat(closed.variance()).isEqualTo(-10_000);
		assertThat(closed.handedOver()).isEqualTo(80_000);
		assertThat(closed.witnessId()).isEqualTo(ACCOUNTANT);
		assertThat(closed.closedOnBehalf()).isFalse();
		assertThat(closed.closingCounts()).extracting(CashCountLine::denomination)
				.containsExactly(200_000, 50_000, 20_000, 10_000);
		assertThat(closed.drops()).hasSize(1);
		// Ngưỡng mặc định 0đ và người đồng kiểm không có quyền quản lý quỹ: chờ quản lý xác nhận.
		assertThat(closed.needsReview()).isTrue();
		assertThat(closed.reviewedByName()).isNull();

		closeRequest(staff, id, closing, 200_000, by(ACCOUNTANT)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_NOT_OPEN"));
		checkoutRequest(staff, REGISTER_2, PaymentMethod.ATM, null, new CartItem(PEN, 1))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		// Người tham gia ca xem lại được kết quả; nhân viên cửa hàng khác thì không.
		assertThat(get(staff, id).variance()).isEqualTo(-10_000);
		getWith(login(OTHER_STORE_STAFF), "/api/cash-sessions/{id}", id).andExpect(status().isForbidden());

		// Giải trình rồi quản lý mới xác nhận.
		String review = "/api/cash-sessions/" + id + "/review";
		postJson(manager, review, new NoteRequest("Đã kiểm tra camera")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));
		CashSessionDto explained = read(putJson(staff, "/api/cash-sessions/" + id + "/explanation",
				new NoteRequest("Thối nhầm cho khách")).andExpect(status().isOk()).andReturn(), CashSessionDto.class);
		assertThat(explained.explanation()).isEqualTo("Thối nhầm cho khách");
		postJson(staff, review, new NoteRequest("Tự duyệt")).andExpect(status().isForbidden());
		CashSessionDto reviewed = read(postJson(manager, review, new NoteRequest("Đã kiểm tra camera"))
				.andExpect(status().isOk()).andReturn(), CashSessionDto.class);
		assertThat(reviewed.reviewedByName()).isEqualTo("Lê Hoàng Khang");
		assertThat(reviewed.reviewNote()).isEqualTo("Đã kiểm tra camera");

		// Ca sau của quầy so với tiền ca này để lại.
		CashSessionDto next = open(staff, REGISTER_2, counts(200_000, 1));
		assertThat(get(manager, next.sessionId()).openingExpected()).isEqualTo(200_000);
	}

	@Test
	void managerClosesOnBehalfAndAManagerWitnessApprovesTheVarianceRightAway() throws Exception {
		checkout(null, PaymentMethod.CASH, 20_000.0, new CartItem(PEN, 1)); // quầy duy nhất đang mở ca

		postJson(login(OTHER_STORE_STAFF), "/api/cash-sessions/" + SEEDED_SESSION + "/close",
				new CloseCashSessionRequest(counts(500_000, 2), 0, null, by(STAFF)))
				.andExpect(status().isForbidden());
		postJson(accountant, "/api/cash-sessions/" + SEEDED_SESSION + "/close",
				new CloseCashSessionRequest(counts(500_000, 2), 0, null, by(STAFF)))
				.andExpect(status().isForbidden());

		// Thiếu 5.000đ, người đồng kiểm là Quản trị (có quyền quản lý quỹ).
		CashSessionDto closed = close(manager, SEEDED_SESSION, counts(500_000, 2, 10_000, 1, 5_000, 1), 1_000_000,
				ADMIN);
		assertThat(closed.closedOnBehalf()).isTrue();
		assertThat(closed.closedById()).isEqualTo(MANAGER);
		assertThat(closed.expected()).isEqualTo(1_020_000);
		assertThat(closed.variance()).isEqualTo(-5_000);
		assertThat(closed.needsReview()).isTrue();
		assertThat(closed.reviewedByName()).isEqualTo("Đỗ Chủ Chuỗi");
		assertThat(closed.handedOver()).isEqualTo(15_000);
	}

	@Test
	void varianceWithinToleranceNeedsAnExplanationButNoReview() throws Exception {
		putJson(staff, "/api/cash-settings/" + STORE, new CashSettingsRequest(1_000_000, 10_000))
				.andExpect(status().isForbidden());
		putJson(manager, "/api/cash-settings/" + STORE, new CashSettingsRequest(1_000_000, 10_000))
				.andExpect(status().isOk()).andExpect(jsonPath("$.varianceTolerance").value(10_000));
		getWith(staff, "/api/cash-settings/" + STORE).andExpect(status().isOk())
				.andExpect(jsonPath("$.openingFloat").value(1_000_000));

		CashSessionDto closed = close(staff, SEEDED_SESSION, counts(500_000, 1, 200_000, 2, 50_000, 1, 20_000, 2,
				5_000, 1), 900_000, ACCOUNTANT); // 995.000đ
		assertThat(closed.variance()).isEqualTo(-5_000);
		assertThat(closed.needsReview()).isFalse();

		DayClosePreviewDto preview = read(getWith(manager, "/api/day-closes/preview?storeId=" + STORE + "&date="
				+ closed.businessDate()).andExpect(status().isOk()).andReturn(), DayClosePreviewDto.class);
		assertThat(preview.blockers()).singleElement(InstanceOfAssertFactories.STRING).contains("chưa ghi lí do chênh lệch");
		// Chưa giải trình thì người đồng kiểm hay quản lý đều ghi được lí do; người ngoài thì không.
		putJson(login(OTHER_STORE_STAFF), "/api/cash-sessions/" + SEEDED_SESSION + "/explanation",
				new NoteRequest("Không biết")).andExpect(status().isForbidden());
		putJson(accountant, "/api/cash-sessions/" + SEEDED_SESSION + "/explanation", new NoteRequest("Rơi tiền lẻ"))
				.andExpect(status().isOk());
	}

	@Test
	void openingRules() throws Exception {
		postJson(staff, "/api/cash-sessions", new OpenCashSessionRequest(REGISTER_1, counts(500_000, 1), null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CASH_SESSION_ALREADY_OPEN"))
				.andExpect(jsonPath("$.sessionId").value(SEEDED_SESSION));
		postJson(staff, "/api/cash-sessions", new OpenCashSessionRequest("ST002-Q1", counts(500_000, 1), null))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("OTHER_STORE"));
		postJson(staff, "/api/cash-sessions", new OpenCashSessionRequest(REGISTER_2, counts(500_000, 1, 500_000, 1),
				null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.counts").exists());
		postJson(accountant, "/api/cash-sessions", new OpenCashSessionRequest(REGISTER_2, counts(500_000, 1), null))
				.andExpect(status().isForbidden());

		putJson(manager, "/api/registers/" + REGISTER_1, new RegisterRequest(STORE, "Quầy 1", false))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CASH_SESSION_ALREADY_OPEN"));
		putJson(manager, "/api/registers/" + REGISTER_2, new RegisterRequest(STORE, "Quầy cửa sau", false))
				.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
		postJson(staff, "/api/cash-sessions", new OpenCashSessionRequest(REGISTER_2, counts(500_000, 1), null))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("REGISTER_INACTIVE"));
	}

	@Test
	void registers() throws Exception {
		RegisterDto[] registers = read(getWith(staff, "/api/registers").andExpect(status().isOk()).andReturn(),
				RegisterDto[].class);
		assertThat(registers).extracting(RegisterDto::registerId).containsExactly(REGISTER_1, REGISTER_2);
		assertThat(registers[0].openSessionId()).isEqualTo(SEEDED_SESSION);
		assertThat(registers[0].openedByName()).isEqualTo("Trần Thị Bán");
		assertThat(registers[1].openSessionId()).isNull();
		getWith(login(OTHER_STORE_STAFF), "/api/registers?storeId=" + STORE).andExpect(status().isForbidden());
		getWith(accountant, "/api/registers?storeId=" + OTHER_STORE).andExpect(status().isOk());

		postJson(staff, "/api/registers", new RegisterRequest(STORE, "Quầy 3", true)).andExpect(status().isForbidden());
		postJson(manager, "/api/registers", new RegisterRequest(OTHER_STORE, "Quầy 3", true))
				.andExpect(status().isForbidden());
		postJson(manager, "/api/registers", new RegisterRequest(STORE, "Quầy 3", true))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.registerId").value("ST001-Q3"));
		postJson(manager, "/api/registers", new RegisterRequest(STORE, "quầy 3", true))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
	}

	@Test
	void everyPaymentNeedsAnOpenSessionAtTheStore() throws Exception {
		jdbc.update("update CashSession set status = 'CLOSED', closedAt = localtimestamp where sessionID = ?",
				OTHER_STORE_SESSION);
		postJson(login(OTHER_STORE_STAFF), "/api/sales/checkout",
				new CheckoutRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)), null, PaymentMethod.ATM, null,
						null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		// Quầy của cửa hàng khác.
		checkoutRequest(staff, "ST002-Q1", PaymentMethod.ATM, null, new CartItem(PEN, 1))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.registerId").exists());
	}

	// ----------------------------------------------------------------------------- kết toán ngày

	@Test
	void dayCloseNeedsEverySessionClosedAndFreezesTheDay() throws Exception {
		LocalDate today = LocalDate.now(clock);
		String preview = "/api/day-closes/preview?storeId=" + STORE + "&date=" + today;
		DayClosePreviewDto blocked = read(getWith(manager, preview).andExpect(status().isOk()).andReturn(),
				DayClosePreviewDto.class);
		assertThat(blocked.blockers()).singleElement(InstanceOfAssertFactories.STRING).contains("chưa kết ca");
		postJson(manager, "/api/day-closes", new DayCloseRequest(STORE, today, 0, null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DAY_CLOSE_BLOCKED"));

		checkout(null, PaymentMethod.CASH, 20_000.0, new CartItem(PEN, 1));
		checkout(null, PaymentMethod.ATM, null, new CartItem(BOOK, 1));
		close(staff, SEEDED_SESSION, counts(500_000, 2, 20_000, 1), 1_000_000, ACCOUNTANT);

		DayClosePreviewDto ready = read(getWith(accountant, preview).andExpect(status().isOk()).andReturn(),
				DayClosePreviewDto.class);
		assertThat(ready.blockers()).isEmpty();
		assertThat(ready.sessions()).hasSize(1);
		assertThat(ready.totals().billCount()).isEqualTo(2);
		assertThat(ready.totals().cashSales()).isEqualTo(20_000);
		assertThat(ready.totals().atmSales()).isEqualTo(85_000);
		assertThat(ready.varianceTotal()).isZero();
		assertThat(ready.cashToDeposit()).isEqualTo(20_000);

		postJson(staff, "/api/day-closes", new DayCloseRequest(STORE, today, 85_000, null))
				.andExpect(status().isForbidden());
		postJson(accountant, "/api/day-closes", new DayCloseRequest(STORE, today, 85_000, null))
				.andExpect(status().isForbidden());
		DayCloseDto dayClose = read(postJson(manager, "/api/day-closes",
				new DayCloseRequest(STORE, today, 80_000, "POS lệch do giao dịch treo"))
				.andExpect(status().isCreated()).andReturn(), DayCloseDto.class);
		assertThat(dayClose.dayCloseId()).matches("KTN\\d{8}\\d{4}");
		assertThat(dayClose.atmDifference()).isEqualTo(-5_000);
		assertThat(dayClose.cashToDeposit()).isEqualTo(20_000);
		assertThat(dayClose.sessions()).hasSize(1);

		postJson(manager, "/api/day-closes", new DayCloseRequest(STORE, today, 85_000, null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DAY_ALREADY_CLOSED"));
		postJson(staff, "/api/cash-sessions", new OpenCashSessionRequest(REGISTER_2, counts(500_000, 1), null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DAY_ALREADY_CLOSED"));
		getWith(accountant, "/api/day-closes?storeId=" + STORE).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1));
		getWith(accountant, "/api/day-closes/" + dayClose.dayCloseId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.sessions.length()").value(1))
				.andExpect(jsonPath("$.totals.atmSales").value(85_000));
		assertThat(read(getWith(manager, preview).andExpect(status().isOk()).andReturn(), DayClosePreviewDto.class)
				.dayCloseId()).isEqualTo(dayClose.dayCloseId());
	}

	@Test
	void cashViewIsNeededToListSessions() throws Exception {
		getWith(staff, "/api/cash-sessions").andExpect(status().isForbidden());
		getWith(staff, "/api/day-closes/preview").andExpect(status().isForbidden());
		getWith(accountant, "/api/cash-sessions?status=OPEN").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2));
		getWith(manager, "/api/cash-sessions?storeId=" + STORE).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].sessionId").value(SEEDED_SESSION));
		// Thu ngân xem ca đang mở ở cửa hàng mình theo kiểu đếm mù.
		assertThat(get(staff, SEEDED_SESSION).blind()).isTrue();
		getWith(staff, "/api/cash-sessions/{id}", OTHER_STORE_SESSION).andExpect(status().isForbidden());
	}

	@Test
	void migrationMovesCashReportToCashViewAndGivesManagersCashManage() {
		assertThat(jdbc.queryForObject("select count(*) from RolePermission where permission = 'CASH_REPORT'",
				Integer.class)).isZero();
		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'STORE_MANAGER'"
				+ " and permission like 'CASH%'", String.class)).containsExactlyInAnyOrder("CASH_VIEW", "CASH_MANAGE");
		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'SALES_STAFF'"
				+ " and permission like 'CASH%'", String.class)).isEmpty();
		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'ACCOUNTANT'"
				+ " and permission like 'CASH%'", String.class)).containsExactly("CASH_VIEW");
	}

	// ----------------------------------------------------------------------------- phiếu hệ thống cũ

	@Test
	void legacyCashDocumentsAreReadOnlyAndReprintDenominationAmounts() throws Exception {
		jdbc.update("""
				INSERT INTO CashCountSheet (cashCountSheetID, createdDate, endedDate, total, difference)
				VALUES ('KTI010120240001', '2024-01-01T08:00:00', '2024-01-01T08:10:00', 1815000, 50000)
				""");
		jdbc.update("""
				INSERT INTO CashCount (cashCountSheetID, value, quantity) VALUES
				  ('KTI010120240001', 500000, 3), ('KTI010120240001', 100000, 3), ('KTI010120240001', 5000, 3)
				""");
		jdbc.update("""
				INSERT INTO CashCountSheetDetail (cashCountSheetID, employeeID, isChecker) VALUES
				  ('KTI010120240001', ?, true), ('KTI010120240001', ?, false)
				""", STAFF, MANAGER);
		jdbc.update("""
				INSERT INTO AcountingVoucher (accountingVoucherID, createdDate, endedDate, sale, payViaATM, withDraw,
				  difference, cashCountSheetID)
				VALUES ('KTO010120240001', '2024-01-01T07:00:00', '2024-01-01T08:10:00', 300000, 250000, 50000, 0,
				  'KTI010120240001')
				""");

		getWith(staff, "/api/legacy/cash-counts").andExpect(status().isForbidden());
		getWith(accountant, "/api/legacy/cash-counts?from=2024-01-01&to=2024-01-01").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].counterName").value("Trần Thị Bán"))
				.andExpect(jsonPath("$.content[0].witnessName").value("Lê Hoàng Khang"));
		LegacyCashCountDto sheet = read(getWith(accountant, "/api/legacy/cash-counts/kti010120240001")
				.andExpect(status().isOk()).andReturn(), LegacyCashCountDto.class);
		assertThat(sheet.counts()).extracting(CashCountLine::amount).containsExactly(1_500_000.0, 300_000.0,
				15_000.0);
		LegacyAccountingDto voucher = read(getWith(manager, "/api/legacy/accounting-vouchers/KTO010120240001")
				.andExpect(status().isOk()).andReturn(), LegacyAccountingDto.class);
		assertThat(voucher.payViaAtm()).isEqualTo(250_000);
		assertThat(voucher.cashCount().total()).isEqualTo(1_815_000);
		getWith(manager, "/api/legacy/accounting-vouchers?to=2023-12-31").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(0));
		getWith(manager, "/api/legacy/accounting-vouchers/KTO000000000000").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("LEGACY_CASH_DOCUMENT_NOT_FOUND"));
	}
}
