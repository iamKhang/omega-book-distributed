package com.omegabook.server.vouchers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.GenerateCodesRequest;
import com.omegabook.common.dto.voucher.ImportCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.UnlockVoucherEntryRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherUnlockResult;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.enums.VoucherAction;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class VoucherIntegrationTest extends IntegrationTest {

	private static final String BATCHES = "/api/voucher-batches";
	private static final String NEW_CUSTOMER = "KH199200002"; // 0 điểm: chưa có hạng
	private static final String PEN = "SP21010001"; // 20.000đ, tồn 100

	@Autowired
	private VoucherCodeService codeService;

	@Autowired
	private VoucherValidator validator;

	@Autowired
	private VoucherGuard guard;

	@Autowired
	private VoucherUsage usage;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private BillRepository billRepository;

	@Autowired
	private EmployeeRepository employeeRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private String admin;
	private String manager;
	private String staff;
	private LocalDate today;

	@BeforeEach
	void setUp() throws Exception {
		admin = login(ADMIN);
		manager = login(MANAGER);
		staff = login(STAFF);
		today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
	}

	// ----------------------------------------------------------------------------- helpers

	private VoucherBatchRequest request(String name, String prefix, DiscountType type, double discount, Double max,
			double minSubtotal, List<String> storeIds) {
		return new VoucherBatchRequest(name, null, prefix, type, discount, max, minSubtotal, false, null, false, false,
				false, null, today.plusDays(30), null, storeIds);
	}

	private VoucherBatchRequest simple(String name, List<String> storeIds) {
		return request(name, "", DiscountType.PRICE, 20_000, null, 100_000, storeIds);
	}

	private static String one(String batchId) {
		return BATCHES + "/" + batchId;
	}

	private VoucherBatchDetailDto create(String token, VoucherBatchRequest request) throws Exception {
		return read(postJson(token, BATCHES, request).andExpect(status().isCreated()).andReturn(),
				VoucherBatchDetailDto.class);
	}

	private String createId(String token, VoucherBatchRequest request) throws Exception {
		return create(token, request).batch().batchId();
	}

	private VoucherBatchDetailDto activate(String token, String batchId) throws Exception {
		return read(postJson(token, one(batchId) + "/activate", Map.of()).andExpect(status().isOk()).andReturn(),
				VoucherBatchDetailDto.class);
	}

	private VoucherCodesResult generate(String token, String batchId, int quantity) throws Exception {
		return result(postJson(token, one(batchId) + "/codes/generate", new GenerateCodesRequest(quantity)));
	}

	private VoucherCodesResult importCodes(String token, String batchId, List<String> codes) throws Exception {
		return result(postJson(token, one(batchId) + "/codes/import", new ImportCodesRequest(codes)));
	}

	private VoucherCodesResult issue(String token, String batchId, IssueCodesRequest request) throws Exception {
		return result(postJson(token, one(batchId) + "/codes/issue", request));
	}

	private VoucherCodesResult cancel(String token, String batchId, CancelCodesRequest request) throws Exception {
		return result(postJson(token, one(batchId) + "/codes/cancel", request));
	}

	private VoucherCodesResult result(ResultActions actions) throws Exception {
		return read(actions.andExpect(status().isOk()).andReturn(), VoucherCodesResult.class);
	}

	private PageResponse<VoucherCodeDto> codes(String token, String batchId, String query) throws Exception {
		return json.readValue(getWith(token, one(batchId) + "/codes?size=200&" + query).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray(), new TypeReference<PageResponse<VoucherCodeDto>>() {
				});
	}

	private PageResponse<VoucherBatchSummaryDto> batches(String token, String query) throws Exception {
		return json.readValue(getWith(token, BATCHES + "?" + query).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray(), new TypeReference<PageResponse<VoucherBatchSummaryDto>>() {
				});
	}

	private PageResponse<VoucherEventDto> events(String token, String batchId) throws Exception {
		return json.readValue(getWith(token, one(batchId) + "/events").andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray(), new TypeReference<PageResponse<VoucherEventDto>>() {
				});
	}

	private List<VoucherWarningDto> warnings(VoucherBatchRequest request) throws Exception {
		return json.readValue(postJson(manager, BATCHES + "/warnings", request).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray(), new TypeReference<List<VoucherWarningDto>>() {
				});
	}

	private VoucherLookupDto lookup(String token, String code) throws Exception {
		return read(getWith(token, "/api/voucher-codes/{code}", code).andExpect(status().isOk()).andReturn(),
				VoucherLookupDto.class);
	}

	private List<String> storedCodes(String batchId) {
		return jdbc.queryForList("select code from VoucherCode where batchID = ? order by codeID", String.class,
				batchId);
	}

	private String statusOf(long codeId) {
		return jdbc.queryForObject("select status from VoucherCode where codeID = ?", String.class, codeId);
	}

	private int count(String sql, Object... args) {
		return jdbc.queryForObject(sql, Integer.class, args);
	}

	private <T> T inTransaction(Supplier<T> action) {
		return new TransactionTemplate(transactionManager).execute(status -> action.get());
	}

	/** Hoá đơn khách lẻ mua một cây bút (20.000đ, trả ATM), chưa dùng voucher. */
	private String penBill() throws Exception {
		return read(postJson(manager, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 1)), null, PaymentMethod.ATM, null, null)).andExpect(status().isCreated())
				.andReturn(), BillDto.class).orderId();
	}

	/** Một mã đã phát hành (dạng hiển thị) của đợt toàn chuỗi đang chạy, giảm 5.000đ. */
	private String issuedCode(String batchId) throws Exception {
		generate(admin, batchId, 1);
		activate(admin, batchId);
		return issue(admin, batchId, IssueCodesRequest.allCodes(null)).codes().get(0).code();
	}

	private LocalDateTime now() {
		return LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
	}

	/** Dùng mã cho hoá đơn như thanh toán: xét mã dưới khoá rồi ghi lần dùng, trong một transaction. */
	private VoucherCheck redeem(String code, String orderId) {
		return inTransaction(() -> {
			VoucherCheck check = validator.check(MANAGER, STORE, code, null, true, true);
			if (check.applicable()) {
				Bill bill = billRepository.findById(orderId).orElseThrow();
				usage.redeem(check, bill, employeeRepository.findById(MANAGER).orElseThrow(), 5_000, now());
			}
			return check;
		});
	}

	private VoucherUsage.Restore restore(String orderId, String returnOrderId) {
		return inTransaction(() -> {
			Bill bill = billRepository.findById(orderId).orElseThrow();
			Employee employee = employeeRepository.findById(MANAGER).orElseThrow();
			return usage.restore(bill, returnOrderId, employee, STORE, today, now());
		});
	}

	/** Lí do mã không dùng được ({@code null} nếu dùng được) khi bán cho khách tại cửa hàng. */
	private VoucherRejectReason reason(String code, String storeId, String customerId) {
		return inTransaction(() -> {
			Customer customer = customerId == null ? null : customerRepository.findById(customerId).orElseThrow();
			boolean walkIn = customerId == null || DEFAULT_CUSTOMER.equals(customerId);
			return validator.resolve(code, storeId, customer, walkIn, today, false).reason();
		});
	}

	// ----------------------------------------------------------------------------- vòng đời đợt

	@Test
	void batchLifecycleAndEditRules() throws Exception {
		VoucherBatchDetailDto draft = create(admin,
				request("Tết 2027", "tet27", DiscountType.PERCENT, 10, 50_000.0, 200_000, List.of()));
		String id = draft.batch().batchId();
		assertThat(id).startsWith("VC");
		assertThat(draft.status()).isEqualTo(VoucherBatchStatus.DRAFT);
		assertThat(draft.batch().prefix()).isEqualTo("TET27");
		assertThat(draft.allStores()).isTrue();
		assertThat(draft.counts()).isEqualTo(VoucherCodeCounts.EMPTY);
		assertThat(draft.manageable()).isTrue();
		assertThat(draft.exportable()).isTrue();
		assertThat(draft.createdById()).isEqualTo(ADMIN);
		assertThat(draft.terms()).isNotEmpty().last().asString().contains("Không quy đổi thành tiền mặt");

		// Nháp: sửa được mọi thứ.
		VoucherBatchDetailDto edited = read(
				putJson(admin, one(id), request("Tết 2027", "TET", DiscountType.PRICE, 30_000, null, 300_000,
						List.of(STORE))).andExpect(status().isOk()).andReturn(),
				VoucherBatchDetailDto.class);
		assertThat(edited.batch().prefix()).isEqualTo("TET");
		assertThat(edited.batch().discountType()).isEqualTo(DiscountType.PRICE);
		assertThat(edited.allStores()).isFalse();
		assertThat(edited.stores()).extracting(store -> store.storeId()).containsExactly(STORE);

		generate(admin, id, 5);
		// Đã có mã: không đổi được tiền tố.
		putJson(admin, one(id), request("Tết 2027", "XMAS", DiscountType.PRICE, 30_000, null, 300_000,
				List.of(STORE))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.prefix").exists());

		VoucherBatchDetailDto active = activate(admin, id);
		assertThat(active.status()).isEqualTo(VoucherBatchStatus.ACTIVE);
		assertThat(active.counts().total()).isEqualTo(5);
		assertThat(active.counts().unissued()).isEqualTo(5);
		postJson(admin, one(id) + "/activate", Map.of()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VOUCHER_BATCH_NOT_EDITABLE"));

		// Đang chạy: mức giảm, cửa hàng... không sửa được.
		putJson(admin, one(id), request("Tết 2027", "TET", DiscountType.PRICE, 50_000, null, 300_000, List.of()))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VOUCHER_BATCH_NOT_EDITABLE"))
				.andExpect(jsonPath("$.fields[0]").value("Mức giảm"))
				.andExpect(jsonPath("$.fields[1]").value("Cửa hàng áp dụng"));
		// Tên, mô tả, ngày kết thúc thì sửa được.
		VoucherBatchRequest rename = new VoucherBatchRequest("Tết Đinh Mùi", "Tặng khách mua sách", "TET",
				DiscountType.PRICE, 30_000, null, 300_000, false, null, false, false, false, null, today.plusDays(60),
				null, List.of(STORE));
		VoucherBatchDetailDto renamed = read(putJson(admin, one(id), rename).andExpect(status().isOk()).andReturn(),
				VoucherBatchDetailDto.class);
		assertThat(renamed.batch().name()).isEqualTo("Tết Đinh Mùi");
		assertThat(renamed.description()).isEqualTo("Tặng khách mua sách");
		assertThat(renamed.batch().endDate()).isEqualTo(today.plusDays(60));
		putJson(admin, one(id), new VoucherBatchRequest("Tết Đinh Mùi", null, "TET", DiscountType.PRICE, 30_000, null,
				300_000, false, null, false, false, false, null, today.minusDays(1), null, List.of(STORE)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.endDate").exists());

		// Dừng: có hiệu lực ngay, không sửa, không xoá được nữa.
		VoucherBatchDetailDto stopped = read(postJson(admin, one(id) + "/stop", new ReasonRequest("Hết ngân sách"))
				.andExpect(status().isOk()).andReturn(), VoucherBatchDetailDto.class);
		assertThat(stopped.status()).isEqualTo(VoucherBatchStatus.STOPPED);
		assertThat(stopped.stopReason()).isEqualTo("Hết ngân sách");
		assertThat(stopped.stoppedByName()).isNotBlank();
		assertThat(stopped.warnings()).isEmpty();
		postJson(admin, one(id) + "/stop", new ReasonRequest("Lần nữa")).andExpect(status().isConflict());
		putJson(admin, one(id), rename).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VOUCHER_BATCH_NOT_EDITABLE"));
		deleteWith(admin, one(id)).andExpect(status().isConflict());
		postJson(admin, one(id) + "/codes/generate", new GenerateCodesRequest(1)).andExpect(status().isConflict());

		// Nhật ký đợt, mới nhất trước.
		assertThat(events(admin, id).content()).extracting(VoucherEventDto::action).containsExactly(
				VoucherAction.BATCH_STOPPED, VoucherAction.BATCH_UPDATED, VoucherAction.BATCH_ACTIVATED,
				VoucherAction.GENERATED, VoucherAction.BATCH_UPDATED, VoucherAction.BATCH_CREATED);
		assertThat(events(admin, id).content().get(1).detail()).contains("Tên: Tết 2027 → Tết Đinh Mùi");

		// Xoá nháp: xoá luôn mã chưa phát hành.
		String other = createId(admin, simple("Nháp bỏ", List.of()));
		generate(admin, other, 3);
		postJson(admin, one(other) + "/stop", new ReasonRequest("Không dùng")).andExpect(status().isConflict());
		deleteWith(admin, one(other)).andExpect(status().isNoContent());
		assertThat(count("select count(*) from VoucherCode where batchID = ?", other)).isZero();
		assertThat(count("select count(*) from VoucherEvent where batchID = ?", other)).isZero();
		getWith(admin, BATCHES + "/{id}", other).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("VOUCHER_BATCH_NOT_FOUND"));
	}

	@Test
	void batchTermsAreValidated() throws Exception {
		postJson(admin, BATCHES, request("Đồng giá", "", DiscountType.FIXED_PRICE, 10_000, null, 0, List.of()))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.discountType").exists());
		postJson(admin, BATCHES, request("Quá 100%", "", DiscountType.PERCENT, 120, null, 0, List.of()))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.discount").exists());
		postJson(admin, BATCHES, request("Giảm tiền có trần", "", DiscountType.PRICE, 10_000, 5_000.0, 0, List.of()))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.maxDiscount").exists());
		postJson(admin, BATCHES, request("Tiền tố dài", "ABCDEFG", DiscountType.PRICE, 10_000, null, 0, List.of()))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.prefix").exists());
		postJson(admin, BATCHES, request("Tiền tố kí tự lạ", "TET-0", DiscountType.PRICE, 10_000, null, 0,
				List.of())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.prefix").exists());
		postJson(admin, BATCHES, new VoucherBatchRequest("Không hạn", null, "", DiscountType.PRICE, 10_000, null, 0,
				false, null, false, false, false, null, null, null, List.of())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.endDate").exists());
		postJson(admin, BATCHES, simple("Cửa hàng lạ", List.of("ST999"))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
		// Chỉ có số ngày dùng: hợp lệ.
		VoucherBatchDetailDto byDays = create(admin, new VoucherBatchRequest("Theo ngày", null, "", DiscountType.PRICE,
				10_000, null, 0, false, null, false, false, false, null, null, 30, List.of()));
		assertThat(byDays.batch().validDays()).isEqualTo(30);
		assertThat(byDays.batch().endDate()).isNull();
	}

	@Test
	void deepDiscountsAreWarnedNotBlocked() throws Exception {
		assertThat(warnings(request("x", "", DiscountType.PERCENT, 60, null, 0, List.of(STORE))))
				.extracting(VoucherWarningDto::type).containsExactly(VoucherWarningDto.DEEP_DISCOUNT);
		assertThat(warnings(request("x", "", DiscountType.PRICE, 20_000, null, 100_000, List.of(STORE)))).isEmpty();
		assertThat(warnings(request("x", "", DiscountType.PRICE, 80_000, null, 100_000, List.of(STORE))))
				.hasSize(1);
		assertThat(warnings(new VoucherBatchRequest("x", null, "", DiscountType.PERCENT, 10, null, 0, false, null,
				true, false, false, null, today.plusDays(5), null, List.of()))).hasSize(1);
		postJson(staff, BATCHES + "/warnings", simple("x", List.of())).andExpect(status().isForbidden());

		VoucherBatchDetailDto detail = create(manager,
				request("Giảm sâu", "", DiscountType.PERCENT, 60, 100_000.0, 0, List.of(STORE)));
		assertThat(detail.warnings()).extracting(VoucherWarningDto::type)
				.containsExactly(VoucherWarningDto.DEEP_DISCOUNT);
	}

	// ----------------------------------------------------------------------------- phân quyền

	@Test
	void storeManagerOnlyManagesBatchesOfTheirStores() throws Exception {
		// Đợt toàn chuỗi hay của cửa hàng khác: cửa hàng trưởng ST001 không tạo được.
		postJson(manager, BATCHES, simple("Toàn chuỗi", List.of())).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
				.andExpect(jsonPath("$.storeIds[0]").value(OTHER_STORE));
		postJson(manager, BATCHES, simple("Lê Đức Thọ", List.of(OTHER_STORE))).andExpect(status().isForbidden());
		String own = createId(manager, simple("Nguyễn Văn Bảo", List.of(STORE)));
		String chain = createId(admin, simple("Toàn chuỗi", List.of()));
		String other = createId(admin, simple("Lê Đức Thọ", List.of(OTHER_STORE)));

		// Đợt toàn chuỗi: xem được, không thao tác được.
		VoucherBatchDetailDto chainDetail = read(
				getWith(manager, BATCHES + "/{id}", chain).andExpect(status().isOk()).andReturn(),
				VoucherBatchDetailDto.class);
		assertThat(chainDetail.manageable()).isFalse();
		assertThat(chainDetail.exportable()).isFalse();
		postJson(manager, one(chain) + "/codes/generate", new GenerateCodesRequest(1))
				.andExpect(status().isForbidden());
		postJson(manager, one(chain) + "/activate", Map.of()).andExpect(status().isForbidden());
		putJson(manager, one(chain), simple("Đổi tên", List.of())).andExpect(status().isForbidden());
		deleteWith(manager, one(chain)).andExpect(status().isForbidden());
		// Đợt của mình: không mở rộng ra toàn chuỗi được.
		putJson(manager, one(own), simple("Mở rộng", List.of())).andExpect(status().isForbidden());
		assertThat(read(getWith(manager, BATCHES + "/{id}", own).andExpect(status().isOk()).andReturn(),
				VoucherBatchDetailDto.class).manageable()).isTrue();
		// Đợt chỉ của cửa hàng khác: không xem được.
		getWith(manager, BATCHES + "/{id}", other).andExpect(status().isForbidden());
		getWith(manager, one(other) + "/codes").andExpect(status().isForbidden());
		getWith(manager, one(other) + "/events").andExpect(status().isForbidden());
		// Tra mã: cũng chỉ mã của đợt xem được.
		generate(admin, other, 1);
		getWith(manager, "/api/voucher-codes/{code}", storedCodes(other).get(0)).andExpect(status().isForbidden());
		getWith(admin, "/api/voucher-codes/{code}", storedCodes(other).get(0)).andExpect(status().isOk());

		// Danh sách: đợt của cửa hàng mình và đợt toàn chuỗi.
		assertThat(batches(manager, "").content()).extracting(summary -> summary.batch().batchId())
				.containsExactlyInAnyOrder(own, chain);
		assertThat(batches(admin, "").content()).hasSize(3);
		assertThat(batches(admin, "storeId=" + OTHER_STORE).content()).extracting(summary -> summary.batch().batchId())
				.containsExactlyInAnyOrder(chain, other);
		assertThat(batches(admin, "q=tho").content()).extracting(summary -> summary.batch().batchId())
				.containsExactly(other);
		activate(admin, chain);
		assertThat(batches(admin, "status=ACTIVE").content()).extracting(summary -> summary.batch().batchId())
				.containsExactly(chain);
		assertThat(batches(admin, "status=DRAFT").content()).hasSize(2);
		VoucherBatchSummaryDto ownSummary = batches(manager, "status=DRAFT").content().get(0);
		assertThat(ownSummary.storeNames()).containsExactly("OmegaBook Nguyễn Văn Bảo");
		assertThat(ownSummary.counts()).isEqualTo(VoucherCodeCounts.EMPTY);

		// Nhân viên bán hàng không có quyền voucher.
		getWith(staff, BATCHES).andExpect(status().isForbidden());
		postJson(staff, BATCHES, simple("Bán hàng", List.of(STORE))).andExpect(status().isForbidden());
	}

	@Test
	void codesAreMaskedWithoutExportPermission() throws Exception {
		String id = createId(manager, request("Khai trương", "KT", DiscountType.PRICE, 10_000, null, 0,
				List.of(STORE)));
		generate(manager, id, 3);
		activate(manager, id);

		PageResponse<VoucherCodeDto> masked = codes(manager, id, "");
		assertThat(masked.content()).hasSize(3).allSatisfy(code -> {
			assertThat(code.masked()).isTrue();
			assertThat(code.code()).matches("KT-\\*{4}-\\*{2}[0-9A-Z]{2}-[0-9A-Z]");
			assertThat(code.source()).isEqualTo(VoucherCodeSource.GENERATED);
			assertThat(code.status()).isEqualTo(VoucherCodeStatus.NEW);
		});
		getWith(manager, one(id) + "/codes/export").andExpect(status().isForbidden());

		List<String> stored = storedCodes(id);
		List<String> formatted = stored.stream().map(VoucherCodes::format).toList();
		PageResponse<VoucherCodeDto> full = codes(admin, id, "");
		assertThat(full.content()).allSatisfy(code -> assertThat(code.masked()).isFalse());
		assertThat(full.content()).extracting(VoucherCodeDto::code).containsExactlyElementsOf(formatted);
		// Tìm theo một phần mã (có gạch nối, chữ thường).
		String part = formatted.get(1).substring(3, 9).toLowerCase();
		assertThat(codes(admin, id, "q=" + part).content()).extracting(VoucherCodeDto::code)
				.contains(formatted.get(1));

		VoucherExportDto export = read(getWith(admin, one(id) + "/codes/export").andExpect(status().isOk())
				.andReturn(), VoucherExportDto.class);
		assertThat(export.codes()).extracting(VoucherCodeDto::code).containsExactlyElementsOf(formatted);
		assertThat(export.batch().terms()).isNotEmpty();
		assertThat(export.exportedAt()).isNotNull();
		assertThat(count("select count(*) from VoucherEvent where batchID = ? and action = 'EXPORTED'", id))
				.isEqualTo(1);

		// Phát hành: người không có quyền xuất mã nhận mã đã che.
		VoucherCodesResult issued = issue(manager, id, IssueCodesRequest.allCodes(null));
		assertThat(issued.affected()).isEqualTo(3);
		assertThat(issued.codes()).hasSize(3).allSatisfy(code -> assertThat(code.masked()).isTrue());
		assertThat(issued.counts().issued()).isEqualTo(3);
	}

	// ----------------------------------------------------------------------------- sinh, nhập mã

	@Test
	void generatedCodesAreUniqueAndWellFormed() throws Exception {
		String id = createId(admin, request("Sinh nhiều", "BEST", DiscountType.PRICE, 10_000, null, 0, List.of()));
		VoucherCodesResult result = generate(admin, id, 2_000);
		assertThat(result.affected()).isEqualTo(2_000);
		assertThat(result.counts().total()).isEqualTo(2_000);
		assertThat(result.counts().unissued()).isEqualTo(2_000);
		List<String> codes = storedCodes(id);
		assertThat(codes).hasSize(2_000).doesNotHaveDuplicates().allSatisfy(code -> {
			assertThat(code).startsWith("BEST").hasSize(13);
			assertThat(VoucherCodes.isWellFormed(code)).isTrue();
		});
		assertThat(count("select count(*) from VoucherEvent where batchID = ? and action = 'GENERATED' "
				+ "and codeID is null", id)).isEqualTo(1);
		postJson(admin, one(id) + "/codes/generate", new GenerateCodesRequest(0)).andExpect(status().isBadRequest());
		postJson(admin, one(id) + "/codes/generate", new GenerateCodesRequest(10_001))
				.andExpect(status().isBadRequest());
	}

	@Test
	void generationSkipsCodesThatAlreadyExist() throws Exception {
		String id = createId(admin, request("Trùng mã", "TEST", DiscountType.PRICE, 10_000, null, 0, List.of()));
		String partner = createId(admin, simple("Đối tác", List.of()));
		String taken = VoucherCodes.generate("TEST", new Random(7));
		importCodes(admin, partner, List.of(taken));

		// Nguồn ngẫu nhiên lặp lại: mã đầu tiên sinh ra trùng mã đã có, phải sinh mã khác thay.
		codeService.useRandom(new Random(7));
		try {
			assertThat(generate(admin, id, 3).affected()).isEqualTo(3);
		} finally {
			codeService.useRandom(new SecureRandom());
		}
		assertThat(storedCodes(id)).hasSize(3).doesNotContain(taken);
		assertThat(count("select count(*) from VoucherCode where code = ?", taken)).isEqualTo(1);
	}

	@Test
	void aBatchHoldsAtMostOneHundredThousandCodes() throws Exception {
		String id = createId(admin, simple("Giới hạn", List.of()));
		jdbc.update("insert into VoucherCode (batchID, code, status, source, createdAt) "
				+ "select ?, 'LIM' || lpad(g::text, 7, '0'), 'NEW', 'IMPORTED', localtimestamp "
				+ "from generate_series(1, 99999) g", id);
		postJson(admin, one(id) + "/codes/generate", new GenerateCodesRequest(2)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.quantity").value(containsString("100.000")));
		postJson(admin, one(id) + "/codes/import", new ImportCodesRequest(List.of("PARTNER01", "PARTNER02")))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.codes").exists());
		assertThat(generate(admin, id, 1).counts().total()).isEqualTo(100_000);
	}

	@Test
	void importIsAllOrNothingWithErrorsPerPosition() throws Exception {
		String id = createId(admin, simple("Đối tác", List.of()));
		VoucherCodesResult first = importCodes(admin, id, List.of("abcd1234", "PARTNER-0002"));
		assertThat(first.affected()).isEqualTo(2);
		assertThat(storedCodes(id)).containsExactly("ABCD1234", "PARTNER0002");
		assertThat(codes(admin, id, "").content()).allSatisfy(code -> {
			assertThat(code.source()).isEqualTo(VoucherCodeSource.IMPORTED);
			assertThat(code.code()).isIn("ABCD-1234", "PART-NER0-002");
		});

		postJson(admin, one(id) + "/codes/import", new ImportCodesRequest(List.of("GOOD0001", "ab", "good-0001",
				"ABCD 1234", "SP12345", "BAD!CODE", "NEW00002"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errorCount").value(5))
				.andExpect(jsonPath("$.errors['codes[1]']").value(containsString("dài từ 4 đến 20")))
				.andExpect(jsonPath("$.errors['codes[2]']").value(containsString("Trùng với mã thứ 1")))
				.andExpect(jsonPath("$.errors['codes[3]']").value(containsString("đã có trong hệ thống")))
				.andExpect(jsonPath("$.errors['codes[4]']").value(containsString("mã sản phẩm")))
				.andExpect(jsonPath("$.errors['codes[5]']").value(containsString("A-Z")))
				.andExpect(jsonPath("$.errors['codes[0]']").doesNotExist())
				.andExpect(jsonPath("$.errors['codes[6]']").doesNotExist());
		assertThat(storedCodes(id)).hasSize(2);
		assertThat(count("select count(*) from VoucherEvent where batchID = ? and action = 'IMPORTED'", id))
				.isEqualTo(1);
	}

	// ----------------------------------------------------------------------------- phát hành, huỷ

	@Test
	void issueAssignsTheValidityIntersection() throws Exception {
		// Đợt từ hôm nay + 2 tới hôm nay + 20, mỗi mã dùng 7 ngày: mã phát hành hôm nay dùng từ +2 tới +6.
		String id = createId(admin, new VoucherBatchRequest("Hạn dùng", null, "HD", DiscountType.PRICE, 10_000, null,
				0, false, null, false, false, false, today.plusDays(2), today.plusDays(20), 7, List.of()));
		generate(admin, id, 10);
		postJson(admin, one(id) + "/codes/issue", IssueCodesRequest.allCodes(null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VOUCHER_BATCH_NOT_EDITABLE"));
		activate(admin, id);
		List<VoucherCodeDto> all = codes(admin, id, "").content();

		// Dãy mã theo thứ tự tạo, tính cả hai đầu; nhập ngược chiều, chữ thường cũng được.
		VoucherCodesResult range = issue(admin, id,
				IssueCodesRequest.range(all.get(4).code().toLowerCase(), all.get(1).code(), "Phát cho CLB sách"));
		assertThat(range.affected()).isEqualTo(4);
		assertThat(range.skipped()).isZero();
		assertThat(range.codes()).extracting(VoucherCodeDto::codeId).containsExactly(all.get(1).codeId(),
				all.get(2).codeId(), all.get(3).codeId(), all.get(4).codeId());
		assertThat(range.codes()).allSatisfy(code -> {
			assertThat(code.status()).isEqualTo(VoucherCodeStatus.ISSUED);
			assertThat(code.validFrom()).isEqualTo(today.plusDays(2));
			assertThat(code.validTo()).isEqualTo(today.plusDays(6));
			assertThat(code.issueNote()).isEqualTo("Phát cho CLB sách");
			assertThat(code.issuedByName()).isNotBlank();
			assertThat(code.masked()).isFalse();
		});

		// Các mã đã chọn: mã đã phát hành thì bỏ qua.
		VoucherCodesResult chosen = issue(admin, id,
				IssueCodesRequest.codes(List.of(all.get(0).codeId(), all.get(2).codeId()), null));
		assertThat(chosen.affected()).isEqualTo(1);
		assertThat(chosen.skipped()).isEqualTo(1);
		// Tất cả mã còn lại.
		VoucherCodesResult rest = issue(admin, id, IssueCodesRequest.allCodes(null));
		assertThat(rest.affected()).isEqualTo(5);
		assertThat(rest.counts().issued()).isEqualTo(10);
		assertThat(rest.counts().unissued()).isZero();
		postJson(admin, one(id) + "/codes/issue", IssueCodesRequest.allCodes(null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VOUCHER_NO_CODE_AVAILABLE"));

		// Mỗi mã một dòng nhật ký, mỗi lần phát hành một dòng tóm tắt.
		assertThat(count("select count(*) from VoucherEvent where batchID = ? and action = 'ISSUED' "
				+ "and codeID is not null", id)).isEqualTo(10);
		assertThat(count("select count(*) from VoucherEvent where batchID = ? and action = 'ISSUED' "
				+ "and codeID is null", id)).isEqualTo(3);

		// Mã của đợt khác, cách chọn không rõ ràng.
		String other = createId(admin, simple("Đợt khác", List.of()));
		generate(admin, other, 1);
		long otherCode = codes(admin, other, "").content().get(0).codeId();
		postJson(admin, one(id) + "/codes/issue", IssueCodesRequest.codes(List.of(otherCode), null))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("VOUCHER_CODE_NOT_FOUND"));
		postJson(admin, one(id) + "/codes/issue", IssueCodesRequest.range("NOPE1234", all.get(0).code(), null))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("VOUCHER_CODE_NOT_FOUND"));
		postJson(admin, one(id) + "/codes/issue",
				new IssueCodesRequest(true, List.of(all.get(0).codeId()), null, null, null, null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.mode").exists());
		postJson(admin, one(id) + "/codes/issue", new IssueCodesRequest(false, null, all.get(0).code(), null, null,
				null)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.toCode").exists());
	}

	@Test
	void issueIsRefusedWhenTodaysCodesWouldHaveNoValidDay() throws Exception {
		// Đợt bắt đầu sau 10 ngày, mỗi mã dùng 3 ngày kể từ khi phát hành: phát hôm nay thì hết hạn trước khi dùng.
		String id = createId(admin, new VoucherBatchRequest("Chưa tới ngày", null, "", DiscountType.PRICE, 10_000,
				null, 0, false, null, false, false, false, today.plusDays(10), null, 3, List.of()));
		generate(admin, id, 1);
		activate(admin, id);
		postJson(admin, one(id) + "/codes/issue", IssueCodesRequest.allCodes(null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("VOUCHER_BATCH_NOT_EDITABLE"));
	}

	@Test
	void customerBoundBatchIssuesOneCodePerCustomer() throws Exception {
		String id = createId(manager, new VoucherBatchRequest("Tri ân", null, "TA", DiscountType.PRICE, 50_000, null,
				0, true, CustomerRank.SILVER, false, false, true, null, today.plusDays(30), 15, List.of(STORE)));
		generate(manager, id, 2);
		activate(manager, id);
		postJson(manager, one(id) + "/codes/issue", IssueCodesRequest.allCodes(null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.customerId").exists());
		postJson(manager, one(id) + "/codes/issue", IssueCodesRequest.customer(DEFAULT_CUSTOMER, null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.customerId").exists());
		postJson(manager, one(id) + "/codes/issue", IssueCodesRequest.customer("KH999999999", null))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));

		VoucherCodesResult issued = issue(manager, id, IssueCodesRequest.customer(SILVER_CUSTOMER, "Sinh nhật"));
		assertThat(issued.affected()).isEqualTo(1);
		VoucherCodeDto code = issued.codes().get(0);
		// Phát cho khách: trả mã đầy đủ để đưa khách, dù người phát không có quyền xuất mã.
		assertThat(code.masked()).isFalse();
		assertThat(code.code()).startsWith("TA-").doesNotContain("*");
		assertThat(code.customerId()).isEqualTo(SILVER_CUSTOMER);
		assertThat(code.customerName()).isEqualTo("Khách Hạng Bạc");
		assertThat(code.validFrom()).isEqualTo(today);
		assertThat(code.validTo()).isEqualTo(today.plusDays(14));

		assertThat(issue(manager, id, IssueCodesRequest.customer(NEW_CUSTOMER, null)).affected()).isEqualTo(1);
		postJson(manager, one(id) + "/codes/issue", IssueCodesRequest.customer(SILVER_CUSTOMER, null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VOUCHER_NO_CODE_AVAILABLE"));
		assertThat(jdbc.queryForList("select customerID from VoucherCode where batchID = ? order by codeID",
				String.class, id)).containsExactlyInAnyOrder(SILVER_CUSTOMER, NEW_CUSTOMER);
	}

	@Test
	void cancelSkipsUsedAndCancelledCodes() throws Exception {
		String id = createId(admin, simple("Huỷ mã", List.of()));
		generate(admin, id, 6);
		activate(admin, id);
		List<VoucherCodeDto> all = codes(admin, id, "").content();
		issue(admin, id, IssueCodesRequest.codes(List.of(all.get(0).codeId(), all.get(1).codeId()), null));
		jdbc.update("update VoucherCode set status = 'USED' where codeID = ?", all.get(1).codeId());

		postJson(admin, one(id) + "/codes/cancel", new CancelCodesRequest(List.of(all.get(0).codeId()), null, null,
				" ")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.reason").exists());
		postJson(admin, one(id) + "/codes/cancel", new CancelCodesRequest(List.of(all.get(0).codeId()),
				all.get(0).code(), all.get(1).code(), "Hai cách")).andExpect(status().isBadRequest());
		// Cửa hàng trưởng ST001 không huỷ được mã của đợt toàn chuỗi.
		postJson(manager, one(id) + "/codes/cancel", new CancelCodesRequest(List.of(all.get(0).codeId()), null, null,
				"In lỗi")).andExpect(status().isForbidden());

		VoucherCodesResult cancelled = cancel(admin, id,
				new CancelCodesRequest(null, all.get(0).code(), all.get(3).code(), "In lỗi"));
		assertThat(cancelled.affected()).isEqualTo(3); // 1 đã phát hành + 2 chưa phát hành; mã đã dùng giữ nguyên
		assertThat(cancelled.skipped()).isEqualTo(1);
		assertThat(cancelled.counts().cancelled()).isEqualTo(3);
		assertThat(cancelled.counts().used()).isEqualTo(1);
		assertThat(cancelled.counts().unissued()).isEqualTo(2);
		assertThat(List.of(statusOf(all.get(0).codeId()), statusOf(all.get(1).codeId()), statusOf(all.get(2).codeId()),
				statusOf(all.get(3).codeId()))).containsExactly("CANCELLED", "USED", "CANCELLED", "CANCELLED");
		assertThat(jdbc.queryForObject("select cancelReason from VoucherCode where codeID = ?", String.class,
				all.get(0).codeId())).isEqualTo("In lỗi");
		assertThat(count("select count(*) from VoucherEvent where batchID = ? and action = 'CANCELLED' "
				+ "and codeID is not null", id)).isEqualTo(3);
		postJson(admin, one(id) + "/codes/cancel", new CancelCodesRequest(
				List.of(all.get(0).codeId(), all.get(1).codeId()), null, null, "Lần nữa"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VOUCHER_NO_CODE_AVAILABLE"));

		// Lọc theo trạng thái; "Hết hạn" là mã đã phát hành mà quá hạn dùng.
		assertThat(codes(admin, id, "status=CANCELLED").totalElements()).isEqualTo(3);
		assertThat(codes(admin, id, "status=NEW").totalElements()).isEqualTo(2);
		jdbc.update("update VoucherCode set status = 'ISSUED', validFrom = ?, validTo = ? where codeID = ?",
				today.minusDays(10), today.minusDays(1), all.get(4).codeId());
		assertThat(codes(admin, id, "status=EXPIRED").content()).singleElement().satisfies(code -> {
			assertThat(code.codeId()).isEqualTo(all.get(4).codeId());
			assertThat(code.status()).isEqualTo(VoucherCodeStatus.EXPIRED);
		});
		assertThat(codes(admin, id, "status=ISSUED").totalElements()).isZero();
		VoucherBatchDetailDto detail = read(getWith(admin, BATCHES + "/{id}", id).andExpect(status().isOk())
				.andReturn(), VoucherBatchDetailDto.class);
		assertThat(detail.counts()).isEqualTo(new VoucherCodeCounts(6, 1, 0, 1, 1, 3));
	}

	// ----------------------------------------------------------------------------- tra mã

	@Test
	void lookupShowsTheWholeHistoryOfACode() throws Exception {
		String id = createId(admin, request("Tra mã", "TRA", DiscountType.PRICE, 10_000, null, 0, List.of()));
		generate(admin, id, 2);
		activate(admin, id);
		VoucherCodeDto first = codes(admin, id, "").content().get(0);
		issue(admin, id, IssueCodesRequest.allCodes("Phát tại quầy"));

		VoucherLookupDto lookup = lookup(manager, first.code().toLowerCase());
		assertThat(lookup.code().code()).isEqualTo(first.code());
		assertThat(lookup.code().masked()).isFalse();
		assertThat(lookup.code().status()).isEqualTo(VoucherCodeStatus.ISSUED);
		assertThat(lookup.batch().batch().batchId()).isEqualTo(id);
		assertThat(lookup.batch().manageable()).isFalse();
		assertThat(lookup.redemptions()).isEmpty();
		assertThat(lookup.history()).extracting(VoucherEventDto::action).containsExactly(VoucherAction.GENERATED,
				VoucherAction.ISSUED);
		assertThat(lookup.history().get(0).detail()).contains("Sinh 2 mã");
		assertThat(lookup.history().get(0).employeeId()).isEqualTo(ADMIN);
		assertThat(lookup.history().get(1).detail()).contains("Phát tại quầy");

		cancel(admin, id, new CancelCodesRequest(List.of(first.codeId()), null, null, "Khách báo mất"));
		VoucherLookupDto after = lookup(admin, first.code());
		assertThat(after.code().status()).isEqualTo(VoucherCodeStatus.CANCELLED);
		assertThat(after.code().cancelReason()).isEqualTo("Khách báo mất");
		assertThat(after.history()).extracting(VoucherEventDto::action).containsExactly(VoucherAction.GENERATED,
				VoucherAction.ISSUED, VoucherAction.CANCELLED);

		getWith(manager, "/api/voucher-codes/{code}", "ZZZZ-ZZZZ").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("VOUCHER_CODE_NOT_FOUND"));
		getWith(manager, "/api/voucher-codes/{code}", "a!").andExpect(status().isNotFound());
		getWith(staff, "/api/voucher-codes/{code}", first.code()).andExpect(status().isForbidden());
	}

	// ----------------------------------------------------------------------------- xét mã khi bán

	@Test
	void validatorExplainsWhyACodeCannotBeUsed() throws Exception {
		// Đợt ST001, chỉ thành viên từ hạng Bạc.
		String id = createId(admin, new VoucherBatchRequest("Thành viên", null, "TV", DiscountType.PRICE, 20_000, null,
				100_000, true, CustomerRank.SILVER, false, false, false, null, today.plusDays(30), null,
				List.of(STORE)));
		generate(admin, id, 6);
		List<VoucherCodeDto> all = codes(admin, id, "").content();
		String usable = all.get(0).code();
		jdbc.update("update VoucherCode set status = 'ISSUED', validFrom = ?, validTo = ? where codeID = ?", today,
				today.plusDays(5), all.get(0).codeId());
		assertThat(reason(usable, STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.BATCH_NOT_ACTIVE);

		activate(admin, id);
		issue(admin, id, IssueCodesRequest.codes(List.of(all.get(1).codeId(), all.get(2).codeId(),
				all.get(3).codeId(), all.get(4).codeId()), null));
		jdbc.update("update VoucherCode set status = 'USED' where codeID = ?", all.get(1).codeId());
		cancel(admin, id, new CancelCodesRequest(List.of(all.get(2).codeId()), null, null, "Mất"));
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where codeID = ?", today.plusDays(1),
				today.plusDays(5), all.get(3).codeId());
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where codeID = ?", today.minusDays(5),
				today.minusDays(1), all.get(4).codeId());

		assertThat(reason(usable, STORE, SILVER_CUSTOMER)).isNull();
		assertThat(reason(usable.toLowerCase().replace("-", " "), STORE, SILVER_CUSTOMER)).isNull();
		assertThat(reason("x!", STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.INVALID_FORMAT);
		assertThat(reason("NOPE1234", STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.NOT_FOUND);
		assertThat(reason(all.get(5).code(), STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.NOT_ISSUED);
		assertThat(reason(all.get(1).code(), STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.USED);
		assertThat(reason(all.get(2).code(), STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.CANCELLED);
		assertThat(reason(all.get(3).code(), STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.NOT_STARTED);
		assertThat(reason(all.get(4).code(), STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.EXPIRED);
		assertThat(reason(usable, OTHER_STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.OTHER_STORE);
		assertThat(reason(usable, STORE, DEFAULT_CUSTOMER)).isEqualTo(VoucherRejectReason.MEMBERS_ONLY);
		assertThat(reason(usable, STORE, null)).isEqualTo(VoucherRejectReason.MEMBERS_ONLY);
		assertThat(reason(usable, STORE, NEW_CUSTOMER)).isEqualTo(VoucherRejectReason.RANK);

		// Mã gắn với khách: khách khác, khách lẻ không dùng được.
		String bound = createId(admin, new VoucherBatchRequest("Gắn khách", null, "GK", DiscountType.PRICE, 20_000,
				null, 0, false, null, false, false, true, null, today.plusDays(30), null, List.of()));
		generate(admin, bound, 1);
		activate(admin, bound);
		String boundCode = issue(admin, bound, IssueCodesRequest.customer(SILVER_CUSTOMER, null)).codes().get(0)
				.code();
		assertThat(reason(boundCode, OTHER_STORE, SILVER_CUSTOMER)).isNull();
		assertThat(reason(boundCode, STORE, NEW_CUSTOMER)).isEqualTo(VoucherRejectReason.CUSTOMER_MISMATCH);
		assertThat(reason(boundCode, STORE, DEFAULT_CUSTOMER)).isEqualTo(VoucherRejectReason.CUSTOMER_MISMATCH);

		// Dừng đợt: mã chưa dùng không dùng được nữa.
		postJson(admin, one(id) + "/stop", new ReasonRequest("Hết ngân sách")).andExpect(status().isOk());
		assertThat(reason(usable, STORE, SILVER_CUSTOMER)).isEqualTo(VoucherRejectReason.BATCH_STOPPED);
	}

	@Test
	void repeatedWrongCodesLockTheEmployeeUntilAManagerUnlocks() throws Exception {
		for (int i = 0; i < 5; i++) {
			String input = "SAI" + i + "2345";
			VoucherCheck check = inTransaction(() -> validator.check(STAFF, STORE, input, null, true, false));
			assertThat(check.reason()).isEqualTo(VoucherRejectReason.NOT_FOUND);
			assertThat(check.detail()).isNotBlank();
		}
		assertThat(guard.isLocked(STAFF)).isTrue();
		assertThatThrownBy(() -> inTransaction(() -> validator.check(STAFF, STORE, "ABCD2345", null, true, false)))
				.isInstanceOfSatisfying(ApiException.class,
						error -> assertThat(error.getCode()).isEqualTo(ApiErrorCode.VOUCHER_ENTRY_LOCKED));
		// Lần bị chặn khi đang khoá không tính thêm.
		assertThat(count("select count(*) from VoucherFailedAttempt where employeeID = ?", STAFF)).isEqualTo(5);

		List<VoucherEntryLockDto> locks = json.readValue(getWith(manager, "/api/voucher-entry-locks?storeId=" + STORE)
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(),
				new TypeReference<List<VoucherEntryLockDto>>() {
				});
		assertThat(locks).singleElement().satisfies(lock -> {
			assertThat(lock.employeeId()).isEqualTo(STAFF);
			assertThat(lock.locked()).isTrue();
			assertThat(lock.failedAttempts()).isEqualTo(5);
			assertThat(lock.lockedUntil()).isNotNull();
			assertThat(lock.attempts()).hasSize(5);
		});
		getWith(staff, "/api/voucher-entry-locks").andExpect(status().isForbidden());
		postJson(staff, "/api/voucher-codes/unlock", new UnlockVoucherEntryRequest(STAFF))
				.andExpect(status().isForbidden());

		// Nhân viên ST002: cửa hàng trưởng ST001 không mở khoá được.
		inTransaction(() -> validator.check(OTHER_STORE_STAFF, OTHER_STORE, "SAI92345", null, true, false));
		postJson(manager, "/api/voucher-codes/unlock", new UnlockVoucherEntryRequest(OTHER_STORE_STAFF))
				.andExpect(status().isForbidden());
		postJson(manager, "/api/voucher-codes/unlock", new UnlockVoucherEntryRequest("NV999999999999"))
				.andExpect(status().isNotFound());

		VoucherUnlockResult unlocked = read(postJson(manager, "/api/voucher-codes/unlock",
				new UnlockVoucherEntryRequest(STAFF)).andExpect(status().isOk()).andReturn(),
				VoucherUnlockResult.class);
		assertThat(unlocked.clearedAttempts()).isEqualTo(5);
		assertThat(guard.isLocked(STAFF)).isFalse();
		assertThat(count("select count(*) from VoucherFailedAttempt where employeeID = ? and cleared "
				+ "and clearedBy = ?", STAFF, MANAGER)).isEqualTo(5);
		assertThat(inTransaction(() -> validator.check(STAFF, STORE, "SAI52345", null, true, false)).reason())
				.isEqualTo(VoucherRejectReason.NOT_FOUND);
	}

	@Test
	void parallelWrongCodesAreNotEvaluatedPastTheLimit() throws Exception {
		int tries = 12;
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(4);
		List<Future<VoucherRejectReason>> results = new ArrayList<>();
		try {
			for (int i = 0; i < tries; i++) {
				String input = "DOMA" + (char) ('A' + i) + "2345";
				results.add(pool.submit(() -> {
					start.await();
					try {
						return inTransaction(() -> validator.check(STAFF, STORE, input, null, true, false)).reason();
					} catch (ApiException e) {
						assertThat(e.getCode()).isEqualTo(ApiErrorCode.VOUCHER_ENTRY_LOCKED);
						return null;
					}
				}));
			}
			start.countDown();
			int evaluated = 0;
			for (Future<VoucherRejectReason> result : results) {
				if (result.get(60, TimeUnit.SECONDS) != null) {
					evaluated++;
				}
			}
			// Gửi cùng lúc cũng chỉ có 5 mã được xét, các lần còn lại bị chặn (429) và không ghi.
			assertThat(evaluated).isEqualTo(5);
		} finally {
			pool.shutdownNow();
		}
		assertThat(count("select count(*) from VoucherFailedAttempt where employeeID = ?", STAFF)).isEqualTo(5);
		assertThat(guard.isLocked(STAFF)).isTrue();
	}

	@Test
	void failedAttemptsAreKeptWhenTheRequestRollsBack() {
		TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
		readOnly.setReadOnly(true);
		readOnly.executeWithoutResult(status -> {
			assertThat(validator.check(STAFF, STORE, "KHONGCO2345", null, true, false).reason())
					.isEqualTo(VoucherRejectReason.NOT_FOUND);
			assertThat(validator.check(STAFF, STORE, "x!", null, true, false).reason())
					.isEqualTo(VoucherRejectReason.INVALID_FORMAT);
			status.setRollbackOnly();
		});
		assertThat(jdbc.queryForList("select reason from VoucherFailedAttempt where employeeID = ? order by attemptID",
				String.class, STAFF)).containsExactly("NOT_FOUND", "INVALID_FORMAT");
		assertThat(jdbc.queryForObject("select storeID from VoucherFailedAttempt where employeeID = ? limit 1",
				String.class, STAFF)).isEqualTo(STORE);
	}

	// ----------------------------------------------------------------------------- dùng mã, khôi phục mã

	@Test
	void usageMarksTheCodeUsedOnceAndRestoresItAfterAFullReturn() throws Exception {
		String id = createId(admin, request("Dùng mã", "DM", DiscountType.PRICE, 5_000, null, 0, List.of()));
		String code = issuedCode(id);
		long codeId = jdbc.queryForObject("select codeID from VoucherCode where batchID = ?", Long.class, id);
		String first = penBill();
		String second = penBill();

		assertThat(redeem(code, first).applicable()).isTrue();
		assertThat(statusOf(codeId)).isEqualTo("USED");
		assertThat(row("select voucherCodeID, voucherDiscount from Bill where orderID = ?", first))
				.containsEntry("voucherCodeID", codeId).containsEntry("voucherDiscount", 5_000.0);
		assertThat(row("select codeID, storeID, employeeID, discount, reversedAt from VoucherRedemption "
				+ "where orderID = ?", first)).containsEntry("codeID", codeId).containsEntry("storeID", STORE)
				.containsEntry("employeeID", MANAGER).containsEntry("discount", 5_000.0)
				.containsEntry("reversedAt", null);
		assertThat(row("select storeID, orderID from VoucherEvent where codeID = ? and action = 'USED'", codeId))
				.containsEntry("storeID", STORE).containsEntry("orderID", first);

		// Dùng lần hai: báo hoá đơn, cửa hàng đã dùng; không ghi thêm gì.
		VoucherCheck again = redeem(code, second);
		assertThat(again.reason()).isEqualTo(VoucherRejectReason.USED);
		assertThat(again.detail()).contains(first).contains("OmegaBook Nguyễn Văn Bảo");
		assertThat(count("select count(*) from VoucherRedemption where codeID = ?", codeId)).isEqualTo(1);
		assertThat(count("select count(*) from VoucherFailedAttempt where employeeID = ?", MANAGER)).isZero();

		VoucherLookupDto used = lookup(admin, code);
		assertThat(used.code().status()).isEqualTo(VoucherCodeStatus.USED);
		assertThat(used.code().usedOrderId()).isEqualTo(first);
		assertThat(used.redemptions()).singleElement().satisfies(redemption -> {
			assertThat(redemption.orderId()).isEqualTo(first);
			assertThat(redemption.discount()).isEqualTo(5_000);
			assertThat(redemption.reversedAt()).isNull();
		});
		assertThat(used.history()).extracting(VoucherEventDto::action).containsExactly(VoucherAction.GENERATED,
				VoucherAction.ISSUED, VoucherAction.USED);

		// Khách trả toàn bộ hoá đơn: mã dùng lại được.
		String returnId = read(postJson(manager, "/api/returns", new ReturnRequest(first, ReturnType.REFUND,
				"Khách đổi ý", List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(),
				new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A"))).andExpect(status().isCreated())
				.andReturn(), ReturnOrderDto.class).returnOrderId();
		assertThat(restore(first, returnId)).isEqualTo(VoucherUsage.Restore.RESTORED);
		assertThat(statusOf(codeId)).isEqualTo("ISSUED");
		assertThat(row("select returnOrderID from VoucherRedemption where orderID = ?", first))
				.containsEntry("returnOrderID", returnId);
		assertThat(count("select count(*) from VoucherEvent where codeID = ? and action = 'RESTORED' "
				+ "and orderID = ?", codeId, first)).isEqualTo(1);
		assertThat(restore(first, returnId)).isEqualTo(VoucherUsage.Restore.NO_VOUCHER);

		// Dùng lại ở hoá đơn khác; hoá đơn cũ vẫn giữ lịch sử.
		assertThat(redeem(code, second).applicable()).isTrue();
		assertThat(jdbc.queryForList("select orderID from Bill where voucherCodeID = ? order by orderID", String.class,
				codeId)).containsExactly(first, second);
		VoucherLookupDto twice = lookup(admin, code);
		assertThat(twice.redemptions()).extracting(redemption -> redemption.orderId()).containsExactly(first,
				second);
		assertThat(twice.code().usedOrderId()).isEqualTo(second);

		// Không khôi phục mã đã hết hạn, mã của đợt đã dừng, hoá đơn không dùng mã.
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where codeID = ?", today.minusDays(5),
				today.minusDays(1), codeId);
		assertThat(restore(second, null)).isEqualTo(VoucherUsage.Restore.EXPIRED);
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where codeID = ?", today, today, codeId);
		postJson(admin, one(id) + "/stop", new ReasonRequest("Hết ngân sách")).andExpect(status().isOk());
		assertThat(restore(second, null)).isEqualTo(VoucherUsage.Restore.BATCH_STOPPED);
		assertThat(statusOf(codeId)).isEqualTo("USED");
		assertThat(restore(penBill(), null)).isEqualTo(VoucherUsage.Restore.NO_VOUCHER);
	}

	@Test
	void aCodeLockedByACheckoutIsReadAsUsedByTheNextOne() throws Exception {
		String id = createId(admin, request("Hai quầy", "HQ", DiscountType.PRICE, 5_000, null, 0, List.of()));
		String code = issuedCode(id);
		String first = penBill();
		String second = penBill();
		CountDownLatch locked = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Future<VoucherCheck> a = pool.submit(() -> inTransaction(() -> {
				VoucherCheck check = validator.check(MANAGER, STORE, code, null, true, true);
				usage.redeem(check, billRepository.findById(first).orElseThrow(),
						employeeRepository.findById(MANAGER).orElseThrow(), 5_000, now());
				locked.countDown();
				try {
					Thread.sleep(500); // giữ khoá dòng mã một lúc rồi mới commit
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				return check;
			}));
			assertThat(locked.await(30, TimeUnit.SECONDS)).isTrue();
			// Quầy thứ hai đọc mã (chưa khoá) thấy còn dùng được, rồi chờ khoá, đọc lại thấy đã dùng.
			Future<VoucherCheck> b = pool.submit(() -> inTransaction(() -> {
				assertThat(validator.resolve(code, STORE, null, true, today, false).applicable()).isTrue();
				return validator.check(MANAGER, STORE, code, null, true, true);
			}));
			assertThat(a.get(30, TimeUnit.SECONDS).applicable()).isTrue();
			VoucherCheck lost = b.get(30, TimeUnit.SECONDS);
			assertThat(lost.reason()).isEqualTo(VoucherRejectReason.USED);
			assertThat(lost.detail()).contains(first);
		} finally {
			pool.shutdownNow();
		}
		assertThat(count("select count(*) from VoucherRedemption r join VoucherCode c on c.codeID = r.codeID "
				+ "where c.batchID = ?", id)).isEqualTo(1);
		assertThat(row("select voucherCodeID from Bill where orderID = ?", second)).containsEntry("voucherCodeID",
				null);
	}
}
