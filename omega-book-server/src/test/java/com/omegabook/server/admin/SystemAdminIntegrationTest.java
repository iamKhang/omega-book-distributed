package com.omegabook.server.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import com.omegabook.common.dto.admin.CatalogLimitsDto;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.CompanyInfoRequest;
import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreAuditDto;
import com.omegabook.common.dto.admin.StoreDeactivationDto;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.common.dto.admin.StoreStatusRequest;
import com.omegabook.common.dto.admin.SystemSettingDto;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.enums.StoreAuditAction;
import com.omegabook.common.enums.StoreBlocker;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.server.support.IntegrationTest;

class SystemAdminIntegrationTest extends IntegrationTest {

	private static final String PEN = "SP21010001"; // 20.000đ, 100 cái ở ST001
	private static final String BOOK = "SP11020001";
	private static final BankAccount BANK = new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A");
	/** Nhân viên bán hàng của cửa hàng mới (thêm bằng SQL trong test). */
	private static final String NEW_STAFF = "NV020032026901";

	private String admin;
	private String staff;
	private String manager;

	@BeforeEach
	void setUp() throws Exception {
		admin = login(ADMIN);
		staff = login(STAFF);
		manager = login(MANAGER);
	}

	// ----------------------------------------------------------------------------- helpers

	private StoreAdminDto createStore(String token, StoreRequest request) throws Exception {
		return read(postJson(token, "/api/admin/stores", request).andExpect(status().isCreated()).andReturn(),
				StoreAdminDto.class);
	}

	private StoreAdminDto setActive(String token, String storeId, boolean active) throws Exception {
		return read(putJson(token, "/api/admin/stores/" + storeId + "/status", new StoreStatusRequest(active, "Thử"))
				.andExpect(status().isOk()).andReturn(), StoreAdminDto.class);
	}

	private StoreDeactivationDto preview(String storeId) throws Exception {
		return read(getWith(admin, "/api/admin/stores/{id}/deactivation", storeId).andExpect(status().isOk())
				.andReturn(), StoreDeactivationDto.class);
	}

	private <T> T read(org.springframework.test.web.servlet.MvcResult result, TypeReference<T> type) throws Exception {
		return json.readValue(result.getResponse().getContentAsByteArray(),
				json.getTypeFactory().constructType(type.getType()));
	}

	/** Nhân viên bán hàng mới, cửa hàng gốc {@code storeId}, mật khẩu như các tài khoản test. */
	private void hireCashier(String employeeId, String storeId) {
		jdbc.update("INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, "
				+ "citizenIdentification, address, storeID) VALUES (?, 'Thu Ngân Mới', 'Nhân viên bán hàng', true, "
				+ "'2000-01-01', true, '0339999999', '079200009999', 'TP HCM', ?)", employeeId, storeId);
		jdbc.update("INSERT INTO Account (employeeID, password) SELECT ?, password FROM Account WHERE employeeID = ?",
				employeeId, STAFF);
		jdbc.update("INSERT INTO RoleAssignment (employeeID, roleID, storeID) VALUES (?, 'SALES_STAFF', ?)", employeeId,
				storeId);
		accessService.invalidate();
	}

	private static List<CashCountLine> counts() {
		return List.of(new CashCountLine(500_000, 2));
	}

	private void grantOverride(String employeeId, Permission permission) throws Exception {
		putJson(admin, "/api/employees/" + employeeId + "/access",
				new AccessRequest(List.of(new AssignmentRequest("SALES_STAFF", STORE)),
						List.of(new OverrideRequest(permission, null, true))))
				.andExpect(status().isOk());
	}

	// ----------------------------------------------------------------------------- thêm, sửa cửa hàng

	@Test
	void creatingAStoreSetsUpEverythingNeededToSell() throws Exception {
		StoreAdminDto created = createStore(admin,
				new StoreRequest(null, "  Omega Book Thủ Đức ", "1 Võ Văn Ngân, Thủ Đức", "02838123456"));
		assertThat(created.storeId()).isEqualTo("ST003");
		assertThat(created.name()).isEqualTo("Omega Book Thủ Đức");
		assertThat(created.active()).isTrue();
		assertThat(created.registers()).isEqualTo(1);
		assertThat(created.activeRegisters()).isEqualTo(1);
		assertThat(created.createdAt()).isNotNull();

		// Quầy 1, cài đặt quỹ mặc định như V7, dòng tồn kho cho mọi sản phẩm.
		List<RegisterDto> registers = read(getWith(admin, "/api/registers?storeId=ST003").andExpect(status().isOk())
				.andReturn(), new TypeReference<List<RegisterDto>>() {
				});
		assertThat(registers).extracting(RegisterDto::registerId, RegisterDto::name)
				.containsExactly(org.assertj.core.groups.Tuple.tuple("ST003-Q1", "Quầy 1"));
		CashSettingsDto cash = read(getWith(admin, "/api/cash-settings/ST003").andExpect(status().isOk()).andReturn(),
				CashSettingsDto.class);
		assertThat(cash.openingFloat()).isEqualTo(1_765_000);
		assertThat(cash.varianceTolerance()).isZero();
		assertThat(jdbc.queryForObject("select count(*) from StockLevel where storeID = 'ST003'", Integer.class))
				.isEqualTo(jdbc.queryForObject("select count(*) from Product", Integer.class));

		// Danh sách chung có cửa hàng mới với số điện thoại, đang hoạt động.
		List<StoreDto> stores = read(getWith(staff, "/api/stores").andExpect(status().isOk()).andReturn(),
				new TypeReference<List<StoreDto>>() {
				});
		assertThat(stores).extracting(StoreDto::storeId).containsExactly("ST001", "ST002", "ST003");
		assertThat(stores.get(2).phoneNumber()).isEqualTo("02838123456");
		assertThat(stores.get(2).operating()).isTrue();

		// Thu ngân của cửa hàng mới mở ca và bán được; hoá đơn có tên, địa chỉ, số điện thoại của cửa hàng.
		hireCashier(NEW_STAFF, "ST003");
		jdbc.update("update StockLevel set onHand = 5 where storeID = 'ST003' and productID = ?", PEN);
		jdbc.update("update Product set inventory = inventory + 5 where productID = ?", PEN);
		String cashier = login(NEW_STAFF);
		CashSessionDto session = read(postJson(cashier, "/api/cash-sessions",
				new OpenCashSessionRequest("ST003-Q1", counts(), null)).andExpect(status().isCreated()).andReturn(),
				CashSessionDto.class);
		assertThat(session.registerId()).isEqualTo("ST003-Q1");
		BillDto bill = read(postJson(cashier, "/api/sales/checkout",
				new CheckoutRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 2)), null, PaymentMethod.CASH, 50_000.0,
						null, "ST003-Q1")).andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(bill.storeName()).isEqualTo("Omega Book Thủ Đức");
		assertThat(bill.storeAddress()).isEqualTo("1 Võ Văn Ngân, Thủ Đức");
		assertThat(bill.storePhone()).isEqualTo("02838123456");
		assertThat(stockOf("ST003", PEN)).isEqualTo(3);

		List<StoreAuditDto> history = read(getWith(admin, "/api/admin/stores/ST003/history").andExpect(status().isOk())
				.andReturn(), new TypeReference<List<StoreAuditDto>>() {
				});
		assertThat(history).singleElement().satisfies(a -> {
			assertThat(a.action()).isEqualTo(StoreAuditAction.CREATED);
			assertThat(a.actorId()).isEqualTo(ADMIN);
			assertThat(a.actorName()).isEqualTo("Đỗ Chủ Chuỗi");
			assertThat(a.detail()).contains("ST003-Q1", "1.765.000đ");
		});
	}

	@Test
	void storeIdsAreGeneratedOrValidatedWhenTyped() throws Exception {
		jdbc.update("INSERT INTO Store (storeID, name, address) VALUES ('ST041', 'Cũ', 'Ở đâu đó'), "
				+ "('STXYZ', 'Mã lạ', 'Ở đâu đó')");
		assertThat(createStore(admin, new StoreRequest("", "Cửa hàng A", "Địa chỉ A", null)).storeId())
				.isEqualTo("ST042");
		assertThat(createStore(admin, new StoreRequest("hn01", "Cửa hàng Hà Nội", "Hà Nội", "")).storeId())
				.isEqualTo("HN01");
		postJson(admin, "/api/admin/stores", new StoreRequest("HN01", "Cửa hàng B", "Địa chỉ B", null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.storeId").exists());
		postJson(admin, "/api/admin/stores", new StoreRequest("H N", "Cửa hàng C", "Địa chỉ", null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.storeId").exists());
		postJson(admin, "/api/admin/stores", new StoreRequest(null, "cửa hàng a", "Địa chỉ", null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
		postJson(admin, "/api/admin/stores", new StoreRequest(null, " ", "", "123"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.address").exists()).andExpect(jsonPath("$.errors.phoneNumber").exists());
	}

	@Test
	void storesCreatedAtTheSameTimeGetDistinctIds() throws Exception {
		int threads = 4;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			List<Callable<StoreAdminDto>> tasks = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				int n = i;
				tasks.add(() -> createStore(admin, new StoreRequest(null, "Song song " + n, "Địa chỉ", null)));
			}
			List<String> ids = new ArrayList<>();
			for (Future<StoreAdminDto> future : pool.invokeAll(tasks)) {
				ids.add(future.get().storeId());
			}
			Collections.sort(ids);
			assertThat(ids).containsExactly("ST003", "ST004", "ST005", "ST006");
			assertThat(jdbc.queryForObject("select count(*) from Register where storeID in ('ST003','ST004','ST005','ST006')",
					Integer.class)).isEqualTo(4);
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	void twoPeopleAddingTheSameNameAtOnceGetOneStore() throws Exception {
		int threads = 4;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			List<Callable<Integer>> tasks = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				tasks.add(() -> postJson(admin, "/api/admin/stores",
						new StoreRequest(null, "Cùng một tên", "Địa chỉ", null)).andReturn().getResponse().getStatus());
			}
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> future : pool.invokeAll(tasks)) {
				statuses.add(future.get());
			}
			assertThat(statuses).containsOnly(201, 400).filteredOn(s -> s == 201).hasSize(1);
			assertThat(jdbc.queryForObject("select count(*) from Store where name = 'Cùng một tên'", Integer.class))
					.isEqualTo(1);
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	void updatingAStoreRecordsWhatChanged() throws Exception {
		StoreAdminDto updated = read(putJson(admin, "/api/admin/stores/st002",
				new StoreRequest("IGNORED", "OmegaBook Lê Đức Thọ", "240 Lê Đức Thọ, Gò Vấp", "0283333444"))
				.andExpect(status().isOk()).andReturn(), StoreAdminDto.class);
		assertThat(updated.storeId()).isEqualTo(OTHER_STORE);
		assertThat(updated.address()).isEqualTo("240 Lê Đức Thọ, Gò Vấp");
		putJson(admin, "/api/admin/stores/ST002", new StoreRequest(null, "omegabook nguyễn văn bảo", "x", null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists());
		List<StoreAuditDto> history = read(getWith(admin, "/api/admin/stores/ST002/history").andReturn(),
				new TypeReference<List<StoreAuditDto>>() {
				});
		assertThat(history).singleElement().satisfies(a -> {
			assertThat(a.action()).isEqualTo(StoreAuditAction.UPDATED);
			assertThat(a.detail()).contains("Địa chỉ: 237 Lê Đức Thọ, Gò Vấp → 240 Lê Đức Thọ, Gò Vấp",
					"Điện thoại: (trống) → 0283333444").doesNotContain("Tên");
		});
		putJson(admin, "/api/admin/stores/ST999", new StoreRequest(null, "A", "B", null))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
	}

	// ----------------------------------------------------------------------------- ngừng hoạt động

	@Test
	void deactivationIsBlockedByUnfinishedWorkAndExplainsIt() throws Exception {
		// ST002: ca CATEST0002 đang mở; thêm phiếu chuyển đang đi đường từ ST001 tới ST002, đơn đổi trả chờ xác nhận.
		jdbc.update("update StockLevel set onHand = 10 where storeID = 'ST001' and productID = ?", PEN);
		postJson(manager, "/api/transfers", new TransferRequest(OTHER_STORE, null,
				List.of(new StockLineRequest(PEN, 1, null)))).andExpect(status().isCreated());

		StoreDeactivationDto before = preview(OTHER_STORE);
		assertThat(before.allowed()).isFalse();
		assertThat(before.blockers()).extracting(b -> b.kind()).containsExactly(StoreBlocker.OPEN_CASH_SESSION,
				StoreBlocker.TRANSFER_IN_TRANSIT);
		assertThat(before.blockers().get(0).references()).containsExactly("CATEST0002");
		assertThat(before.activeEmployees()).isEqualTo(1);
		assertThat(before.employeesLosingLogin()).isEqualTo(1);
		assertThat(before.activeRegisters()).isEqualTo(1);

		putJson(admin, "/api/admin/stores/ST002/status", new StoreStatusRequest(false, null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STORE_DEACTIVATION_BLOCKED"))
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("CATEST0002")));
		assertThat(jdbc.queryForObject("select active from Store where storeID = 'ST002'", Boolean.class)).isTrue();

		// Ca đã kết nhưng ngày chưa kết toán, đơn đặt hàng nháp, kiểm kê mở, đơn đổi trả chờ: đều chặn.
		jdbc.update("update CashSession set status = 'CLOSED', closedAt = openedAt where sessionID = 'CATEST0002'");
		jdbc.update("update StockTransfer set status = 1");
		jdbc.update("INSERT INTO PurchaseOrder (purchaseOrderID, status, total, orderDate, employeeID, supplierID, storeID) "
				+ "VALUES ('DDH-TEST', 3, 0, now(), ?, 'NCC0001', 'ST002')", OTHER_STORE_STAFF);
		jdbc.update("INSERT INTO Stocktake (stocktakeID, storeID, status, scope, createdBy, createdAt) "
				+ "VALUES ('KK-TEST', 'ST002', 0, 'Tất cả', ?, now())", OTHER_STORE_STAFF);
		assertThat(preview(OTHER_STORE).blockers()).extracting(b -> b.kind()).containsExactly(StoreBlocker.UNCLOSED_DAY,
				StoreBlocker.PURCHASE_ORDER_OPEN, StoreBlocker.STOCKTAKE_OPEN);
	}

	@Test
	void anInactiveStoreRefusesNewWorkButStaysInHistory() throws Exception {
		jdbc.update("delete from CashSessionCount where sessionID = 'CATEST0002'");
		jdbc.update("delete from CashSession where sessionID = 'CATEST0002'");
		StoreAdminDto inactive = setActive(admin, OTHER_STORE, false);
		assertThat(inactive.active()).isFalse();
		assertThat(inactive.deactivatedAt()).isNotNull();

		// Danh sách chung vẫn có cửa hàng (cho lịch sử, thống kê), đánh dấu ngừng hoạt động.
		List<StoreDto> stores = read(getWith(staff, "/api/stores").andReturn(), new TypeReference<List<StoreDto>>() {
		});
		assertThat(stores).filteredOn(s -> s.storeId().equals(OTHER_STORE)).singleElement()
				.satisfies(s -> assertThat(s.operating()).isFalse());
		getWith(admin, "/api/reports/sales?storeId=ST002&from=" + LocalDate.now().minusDays(1) + "&to="
				+ LocalDate.now()).andExpect(status().isOk());
		getWith(admin, "/api/admin/stores").andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.storeId == 'ST002')].active").value(false));

		// Không chuyển hàng tới, không chọn cho khuyến mãi mới, không lấy làm cửa hàng gốc của nhân viên mới.
		jdbc.update("update StockLevel set onHand = 10 where storeID = 'ST001' and productID = ?", PEN);
		postJson(manager, "/api/transfers", new TransferRequest(OTHER_STORE, null,
				List.of(new StockLineRequest(PEN, 1, null)))).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("STORE_INACTIVE"));
		LocalDate today = LocalDate.now();
		postJson(admin, "/api/promotions", new PromotionRequest("KM cửa hàng đóng", null, PromotionKind.PRODUCT,
				DiscountType.PERCENT, 10, null, 0, false, null, false, true, today, today.plusDays(5),
				List.of(OTHER_STORE), List.of(BOOK))).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("STORE_INACTIVE"));

		// Nhân viên của cửa hàng: không đăng nhập được (không có phân công nào khác).
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
				.contentType(org.springframework.http.MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new com.omegabook.common.dto.auth.LoginRequest(OTHER_STORE_STAFF,
						PASSWORD, true))))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("STORE_INACTIVE"));

		// Người có cửa hàng gốc ở đó nhưng được phân công ở cửa hàng khác thì vẫn đăng nhập, nhưng không bán,
		// mở ca, lập chứng từ ở cửa hàng gốc.
		jdbc.update("INSERT INTO RoleAssignment (employeeID, roleID, storeID) VALUES (?, 'CHAIN_VIEWER', 'ST001')",
				OTHER_STORE_STAFF);
		accessService.invalidate();
		String other = login(OTHER_STORE_STAFF);
		postJson(other, "/api/cash-sessions", new OpenCashSessionRequest("ST002-Q1", counts(), null))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("STORE_INACTIVE"));
		postJson(other, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)), null,
				PaymentMethod.ATM, null, null, "ST002-Q1")).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("STORE_INACTIVE"));
		postJson(other, "/api/sales/drafts", new com.omegabook.common.dto.sales.DraftRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 1)))).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("STORE_INACTIVE"));

		// Hoạt động lại: nhân viên đăng nhập, mở ca được.
		StoreAdminDto reactivated = setActive(admin, OTHER_STORE, true);
		assertThat(reactivated.active()).isTrue();
		assertThat(reactivated.deactivatedAt()).isNull();
		login(OTHER_STORE_STAFF);
		List<StoreAuditDto> history = read(getWith(admin, "/api/admin/stores/ST002/history").andReturn(),
				new TypeReference<List<StoreAuditDto>>() {
				});
		assertThat(history).extracting(StoreAuditDto::action).containsExactly(StoreAuditAction.REACTIVATED,
				StoreAuditAction.DEACTIVATED);
		assertThat(history.get(1).detail()).contains("Lí do: Thử", "1 nhân viên");
	}

	@Test
	void purchaseOrdersAndReturnsCannotBeStartedAtAnInactiveStore() throws Exception {
		BillDto bill = read(postJson(staff, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 1)), null, PaymentMethod.ATM, null, null, "ST001-Q1"))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		// Cửa hàng trưởng ST001 kiêm Xem toàn chuỗi: vẫn đăng nhập sau khi ST001 ngừng hoạt động.
		jdbc.update("update CashSession set status = 'CLOSED', closedAt = openedAt where storeID = 'ST001'");
		jdbc.update("INSERT INTO DayClose (dayCloseID, storeID, businessDate, createdAt, createdBy, billCount, cashSales, "
				+ "atmSales, cashExchange, atmExchange, drops, varianceTotal, cashToDeposit, atmSettlement) "
				+ "SELECT 'KT-TEST', 'ST001', businessDate, now(), ?, 0, 0, 0, 0, 0, 0, 0, 0, 0 FROM CashSession "
				+ "WHERE sessionID = 'CATEST0001'", MANAGER);
		assertThat(preview(STORE).blockers()).isEmpty();
		// Quản trị (cửa hàng gốc ST001) có phân công toàn chuỗi nên được tự ngừng hoạt động cửa hàng gốc.
		setActive(admin, STORE, false);
		postJson(manager, "/api/purchase-orders", new PurchaseOrderRequest("NCC0001", null,
				List.of(new PurchaseOrderLineRequest(BOOK, 1, null, null)))).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("STORE_INACTIVE"));
		postJson(manager, "/api/returns", new ReturnRequest(bill.orderId(), ReturnType.REFUND, "Đổi ý",
				List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(), BANK))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("STORE_INACTIVE"));
	}

	@Test
	void newVoucherBatchesEmployeesAndReceiptsSkipInactiveStores() throws Exception {
		// Phiếu chuyển tạo khi ST002 còn hoạt động; ngừng hoạt động bằng SQL (giả lập chạy đua) thì không nhận được.
		jdbc.update("update StockLevel set onHand = 10 where storeID = 'ST001' and productID = ?", PEN);
		var transfer = read(postJson(manager, "/api/transfers", new TransferRequest(OTHER_STORE, null,
				List.of(new StockLineRequest(PEN, 1, null)))).andExpect(status().isCreated()).andReturn(),
				com.omegabook.common.dto.inventory.TransferDto.class);
		jdbc.update("INSERT INTO PermissionOverride (employeeID, permission, storeID, isGrant) "
				+ "VALUES (?, 'TRANSFER_RECEIVE', 'ST002', true)", OTHER_STORE_STAFF);
		accessService.invalidate();
		String receiver = login(OTHER_STORE_STAFF);
		jdbc.update("update Store set active = false where storeID = 'ST002'");
		postJson(receiver, "/api/transfers/" + transfer.transferId() + "/receive",
				new com.omegabook.common.dto.inventory.ReceiveTransferRequest(null,
						List.of(new com.omegabook.common.dto.inventory.ReceiveLineRequest(PEN, 1, null))))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("STORE_INACTIVE"));

		LocalDate today = LocalDate.now();
		postJson(admin, "/api/voucher-batches", new com.omegabook.common.dto.voucher.VoucherBatchRequest("Đợt thử",
				null, "", DiscountType.PRICE, 5_000, null, 0, false, null, false, false, false, today,
				today.plusDays(10), null, List.of(STORE, OTHER_STORE))).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("STORE_INACTIVE"));
		postJson(admin, "/api/voucher-batches", new com.omegabook.common.dto.voucher.VoucherBatchRequest("Đợt thử",
				null, "", DiscountType.PRICE, 5_000, null, 0, false, null, false, false, false, today,
				today.plusDays(10), null, List.of(STORE))).andExpect(status().isCreated());

		var employee = new com.omegabook.common.dto.staff.EmployeeRequest("Nhân Viên Mới", null, true,
				LocalDate.of(2001, 1, 1), "0339990000", "079201009999", null, OTHER_STORE, true);
		postJson(admin, "/api/employees", employee).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.storeId").exists());
		var move = new com.omegabook.common.dto.staff.EmployeeRequest("Trần Thị Bán", null, false,
				LocalDate.of(2003, 2, 2), "0331118973", "079203000002", "TP HCM", OTHER_STORE, true);
		putJson(admin, "/api/employees/" + STAFF, move).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.storeId").exists());
	}

	@Test
	void aStoreManagerWithoutOtherAssignmentsCannotLockThemselvesOut() throws Exception {
		jdbc.update("delete from CashSessionCount where sessionID = 'CATEST0002'");
		jdbc.update("delete from CashSession where sessionID = 'CATEST0002'");
		jdbc.update("INSERT INTO Role (roleID, name, isAdmin) VALUES ('VT-STORE', 'Quản lý cửa hàng (thử)', false)");
		jdbc.update("INSERT INTO RolePermission (roleID, permission) VALUES ('VT-STORE', 'STORE_MANAGE')");
		jdbc.update("INSERT INTO RoleAssignment (employeeID, roleID, storeID) VALUES (?, 'VT-STORE', 'ST002')",
				OTHER_STORE_STAFF);
		accessService.invalidate();
		String other = login(OTHER_STORE_STAFF);
		putJson(other, "/api/admin/stores/ST002/status", new StoreStatusRequest(false, null))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SELF_ACCESS_CHANGE"));
		// Ngừng hoạt động cửa hàng khác thì được.
		createStore(other, new StoreRequest(null, "Cửa hàng phụ", "Địa chỉ", null));
		setActive(other, "ST003", false);
	}

	// ----------------------------------------------------------------------------- quyền

	@Test
	void adminScreensNeedTheirPermissionAndAPersonalGrantIsEnough() throws Exception {
		getWith(staff, "/api/admin/stores").andExpect(status().isForbidden());
		postJson(staff, "/api/admin/stores", new StoreRequest(null, "X", "Y", null)).andExpect(status().isForbidden());
		putJson(staff, "/api/admin/stores/ST002/status", new StoreStatusRequest(false, null))
				.andExpect(status().isForbidden());
		getWith(manager, "/api/admin/stores/ST002/deactivation").andExpect(status().isForbidden());
		getWith(manager, "/api/admin/settings").andExpect(status().isForbidden());
		putJson(manager, "/api/admin/settings", new SystemSettingsRequest(Map.of(SystemSettingKey.REFUND_DAYS, 3)))
				.andExpect(status().isForbidden());
		putJson(staff, "/api/company", new CompanyInfoRequest("X", null, null, null, null, null, null))
				.andExpect(status().isForbidden());
		// Ai đăng nhập cũng đọc được thông tin doanh nghiệp, giới hạn ảnh.
		getWith(staff, "/api/company").andExpect(status().isOk());
		getWith(staff, "/api/catalog-limits").andExpect(status().isOk());

		// Vai trò mẫu không có hai quyền mới, chỉ Quản trị (ngầm có mọi quyền).
		assertThat(jdbc.queryForObject("select count(*) from RolePermission where permission in "
				+ "('STORE_MANAGE', 'SYSTEM_SETTINGS')", Integer.class)).isZero();

		// Nhân viên bán hàng được cộng riêng quyền: làm được.
		grantOverride(STAFF, Permission.STORE_MANAGE);
		getWith(staff, "/api/admin/stores").andExpect(status().isOk());
		createStore(staff, new StoreRequest(null, "Do nhân viên thêm", "Địa chỉ", null));
		getWith(staff, "/api/admin/settings").andExpect(status().isForbidden());
		grantOverride(STAFF, Permission.SYSTEM_SETTINGS);
		getWith(staff, "/api/admin/settings").andExpect(status().isOk());
		putJson(staff, "/api/admin/settings", new SystemSettingsRequest(Map.of(SystemSettingKey.REFUND_DAYS, 3)))
				.andExpect(status().isOk());
	}

	// ----------------------------------------------------------------------------- cài đặt hệ thống

	@Test
	void settingsShowDefaultsValidateRangesAndKeepHistory() throws Exception {
		List<SystemSettingDto> settings = read(getWith(admin, "/api/admin/settings").andExpect(status().isOk())
				.andReturn(), new TypeReference<List<SystemSettingDto>>() {
				});
		assertThat(settings).hasSize(SystemSettingKey.values().length);
		assertThat(settings).filteredOn(s -> s.key() == SystemSettingKey.RETURN_WINDOW_DAYS).singleElement()
				.satisfies(s -> {
					assertThat(s.value()).isEqualTo(7);
					assertThat(s.defaultValue()).isEqualTo(7);
					assertThat(s.unit()).isEqualTo("ngày");
					assertThat(s.updatedAt()).isNull();
				});
		assertThat(settings).filteredOn(s -> s.key() == SystemSettingKey.DRAFT_MAX_AGE_HOURS).singleElement()
				.satisfies(s -> assertThat(s.value()).isEqualTo(24));
		assertThat(settings).filteredOn(s -> s.key() == SystemSettingKey.MAX_IMAGE_MEGABYTES).singleElement()
				.satisfies(s -> assertThat(s.value()).isEqualTo(5));

		putJson(admin, "/api/admin/settings", new SystemSettingsRequest(Map.of(SystemSettingKey.RETURN_WINDOW_DAYS,
				400, SystemSettingKey.REFUND_DAYS, 3))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.RETURN_WINDOW_DAYS").value("Hạn đổi trả phải từ 0 đến 365 ngày"));
		assertThat(systemSettings.refundDays()).as("sai một ô thì không đổi gì").isEqualTo(7);

		List<SystemSettingDto> saved = read(putJson(admin, "/api/admin/settings", new SystemSettingsRequest(
				Map.of(SystemSettingKey.REFUND_DAYS, 3, SystemSettingKey.MAX_IMAGES_PER_PRODUCT, 10)))
				.andExpect(status().isOk()).andReturn(), new TypeReference<List<SystemSettingDto>>() {
				});
		assertThat(saved).filteredOn(s -> s.key() == SystemSettingKey.REFUND_DAYS).singleElement().satisfies(s -> {
			assertThat(s.value()).isEqualTo(3);
			assertThat(s.updatedBy()).isEqualTo(ADMIN);
			assertThat(s.updatedByName()).isEqualTo("Đỗ Chủ Chuỗi");
		});
		var history = read(getWith(admin, "/api/admin/settings/history").andExpect(status().isOk()).andReturn(),
				new TypeReference<com.omegabook.common.dto.common.PageResponse<com.omegabook.common.dto.admin.SystemSettingAuditDto>>() {
				});
		assertThat(history.content()).singleElement().satisfies(a -> {
			assertThat(a.key()).isEqualTo("REFUND_DAYS");
			assertThat(a.label()).isEqualTo("Hạn hoàn tiền chuyển khoản");
			assertThat(a.oldValue()).isEqualTo("7");
			assertThat(a.newValue()).isEqualTo("3");
		});
		assertThat(read(getWith(staff, "/api/catalog-limits").andReturn(), CatalogLimitsDto.class).maxImageBytes())
				.isEqualTo(5L * 1024 * 1024);
	}

	@Test
	void aLongerReturnWindowTakesEffectWithoutRestart() throws Exception {
		BillDto bill = read(postJson(staff, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 1)), null, PaymentMethod.ATM, null, null, "ST001-Q1"))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		jdbc.update("update Bill set orderAt = orderAt - interval '9 days' where orderID = ?", bill.orderId());
		ReturnRequest request = new ReturnRequest(bill.orderId(), ReturnType.REFUND, "Đổi ý",
				List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(), BANK);
		postJson(staff, "/api/returns", request).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("RETURN_WINDOW_EXPIRED"));

		putJson(admin, "/api/admin/settings", new SystemSettingsRequest(Map.of(SystemSettingKey.RETURN_WINDOW_DAYS, 10)))
				.andExpect(status().isOk());
		postJson(staff, "/api/returns", request).andExpect(status().isCreated());
	}

	@Test
	void fewerDraftsAndVoucherAttemptsApplyImmediately() throws Exception {
		putJson(admin, "/api/admin/settings", new SystemSettingsRequest(Map.of(SystemSettingKey.MAX_DRAFTS_PER_EMPLOYEE,
				1, SystemSettingKey.VOUCHER_MAX_FAILED_ATTEMPTS, 1))).andExpect(status().isOk());
		assertThat(systemSettings.maxDraftsPerEmployee()).isEqualTo(1);
		var draft = new com.omegabook.common.dto.sales.DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)),
				null);
		postJson(staff, "/api/sales/drafts", draft).andExpect(status().isCreated());
		postJson(staff, "/api/sales/drafts", draft).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DRAFT_LIMIT_REACHED"));
	}

	// ----------------------------------------------------------------------------- thông tin doanh nghiệp

	@Test
	void companyInfoIsSeededEditableAndAudited() throws Exception {
		CompanyInfoDto seeded = read(getWith(staff, "/api/company").andExpect(status().isOk()).andReturn(),
				CompanyInfoDto.class);
		assertThat(seeded).isEqualTo(CompanyInfoDto.DEFAULT);

		putJson(admin, "/api/company", new CompanyInfoRequest("Omega", null, "12345", null, null, "x", null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.taxCode").exists())
				.andExpect(jsonPath("$.errors.website").exists());
		CompanyInfoDto saved = read(putJson(admin, "/api/company", new CompanyInfoRequest("Công ty Omega Book",
				" ", "0312345678", "1 Lê Lợi, Quận 1", "1900 1234", "omegabook.vn", "Hẹn gặp lại!"))
				.andExpect(status().isOk()).andReturn(), CompanyInfoDto.class);
		assertThat(saved.slogan()).isNull();
		assertThat(saved.heading()).isEqualTo("CÔNG TY OMEGA BOOK");
		assertThat(read(getWith(staff, "/api/company").andReturn(), CompanyInfoDto.class)).isEqualTo(saved);
		assertThat(jdbc.queryForList("select settingKey from SystemSettingAudit order by settingKey", String.class))
				.containsExactly("COMPANY.address", "COMPANY.hotline", "COMPANY.name", "COMPANY.receiptFooter",
						"COMPANY.slogan", "COMPANY.taxCode", "COMPANY.website");
	}
}
