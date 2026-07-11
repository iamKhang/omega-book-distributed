package com.omegabook.server.promotions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PromotionAction;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class PromotionIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001"; // 100.000đ, giá vốn 65.000đ, có KM-SP-10PCT và KM-SP-15K
	private static final String CHEAP_BOOK = "SP11020002"; // 50.000đ, tồn 2
	private static final String PEN = "SP21010001"; // 20.000đ, giá vốn 12.000đ, không có khuyến mãi

	private String admin;
	private String manager;
	private LocalDate today;

	@BeforeEach
	void setUp() throws Exception {
		admin = login(ADMIN);
		manager = login(MANAGER);
		today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
	}

	// ----------------------------------------------------------------------------- helpers

	private PromotionRequest productPromotion(String name, DiscountType type, double value, boolean allowReturns,
			List<String> storeIds, String... productIds) {
		return new PromotionRequest(name, null, PromotionKind.PRODUCT, type, value, null, 0, false, null, false,
				allowReturns, today.minusDays(1), today.plusDays(10), storeIds, List.of(productIds));
	}

	private PromotionRequest orderPromotion(String name, DiscountType type, double value, Double maxDiscount,
			double minSubtotal, boolean excludeDiscountedItems) {
		return new PromotionRequest(name, null, PromotionKind.ORDER, type, value, maxDiscount, minSubtotal, false,
				null, excludeDiscountedItems, false, today.minusDays(1), today.plusDays(10), List.of(), List.of());
	}

	private PromotionDetailDto create(String token, PromotionRequest request) throws Exception {
		return read(postJson(token, "/api/promotions", request).andExpect(status().isCreated()).andReturn(),
				PromotionDetailDto.class);
	}

	private PromotionDetailDto activate(String token, String promotionId) throws Exception {
		return read(postJson(token, "/api/promotions/" + promotionId + "/activate", Map.of())
				.andExpect(status().isOk()).andReturn(), PromotionDetailDto.class);
	}

	private PromotionDetailDto running(PromotionRequest request) throws Exception {
		return activate(admin, create(admin, request).promotion().promotionId());
	}

	private QuoteResponse quote(String token, String customerId, CartItem... items) throws Exception {
		return read(postJson(token, "/api/sales/quote", new QuoteRequest(customerId, List.of(items), null))
				.andExpect(status().isOk()).andReturn(), QuoteResponse.class);
	}

	private static QuoteLine lineOf(QuoteResponse quote, String productId) {
		return quote.lines().stream().filter(line -> line.productId().equals(productId)).findFirst().orElseThrow();
	}

	private BillDto checkout(String customerId, CartItem... items) throws Exception {
		return read(postJson(manager, "/api/sales/checkout",
				new CheckoutRequest(customerId, List.of(items), null, PaymentMethod.ATM, null, null))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
	}

	private ReturnableBillDto returnable(String orderId) throws Exception {
		return read(getWith(manager, "/api/bills/{id}/returnable", orderId).andExpect(status().isOk()).andReturn(),
				ReturnableBillDto.class);
	}

	private static ReturnableLineDto lineOf(ReturnableBillDto bill, String productId) {
		return bill.lines().stream().filter(line -> line.productId().equals(productId)).findFirst().orElseThrow();
	}

	private PageResponse<PromotionSummaryDto> search(String query, Object... uriVariables) throws Exception {
		return json.readValue(getWith(manager, "/api/promotions?" + query, uriVariables).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray(), new TypeReference<PageResponse<PromotionSummaryDto>>() {
				});
	}

	// ----------------------------------------------------------------------------- vòng đời

	@Test
	void draftAppliesOnlyAfterActivationAndHistoryIsRecorded() throws Exception {
		PromotionDetailDto draft = create(manager,
				productPromotion("Bút giảm 25%", DiscountType.PERCENT, 25, false, List.of(STORE), PEN));

		String date = DateTimeFormatter.ofPattern("ddMMyyyy").format(today);
		assertThat(draft.promotion().promotionId()).isEqualTo("KM" + date + "0000");
		assertThat(draft.status()).isEqualTo(PromotionStatus.DRAFT);
		assertThat(draft.allStores()).isFalse();
		assertThat(draft.stores()).extracting(store -> store.storeId()).containsExactly(STORE);
		assertThat(draft.products()).singleElement().satisfies(product -> {
			assertThat(product.productId()).isEqualTo(PEN);
			assertThat(product.promotionPrice()).isEqualTo(15_000);
			assertThat(product.costPrice()).isEqualTo(12_000);
		});
		assertThat(lineOf(quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 1)), PEN).unitDiscount()).isZero();

		PromotionDetailDto active = activate(manager, draft.promotion().promotionId());
		assertThat(active.status()).isEqualTo(PromotionStatus.RUNNING);
		assertThat(active.history()).extracting(log -> log.action())
				.containsExactly(PromotionAction.ACTIVATED, PromotionAction.CREATED);
		assertThat(active.history().get(0).employeeId()).isEqualTo(MANAGER);

		QuoteLine pen = lineOf(quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 2)), PEN);
		assertThat(pen.unitDiscount()).isEqualTo(5_000);
		assertThat(pen.lineTotal()).isEqualTo(30_000);
		assertThat(pen.promotionId()).isEqualTo(draft.promotion().promotionId());
		assertThat(pen.promotionName()).isEqualTo("Bút giảm 25%");
		assertThat(pen.returnable()).isFalse();

		// Kích hoạt lần nữa: không còn là nháp.
		postJson(manager, "/api/promotions/" + draft.promotion().promotionId() + "/activate", Map.of())
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PROMOTION_NOT_EDITABLE"));
	}

	@Test
	void stoppingTakesEffectImmediatelyAndLocksThePromotion() throws Exception {
		String id = running(productPromotion("Bút đồng giá", DiscountType.FIXED_PRICE, 12_000, false, List.of(), PEN))
				.promotion().promotionId();
		assertThat(lineOf(quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 1)), PEN).unitDiscount())
				.isEqualTo(8_000);

		PromotionDetailDto stopped = read(postJson(admin, "/api/promotions/" + id + "/stop",
				new ReasonRequest("Nhập nhầm giá")).andExpect(status().isOk()).andReturn(), PromotionDetailDto.class);

		assertThat(stopped.status()).isEqualTo(PromotionStatus.STOPPED);
		assertThat(stopped.stoppedByName()).isEqualTo("Đỗ Chủ Chuỗi");
		assertThat(stopped.stopReason()).isEqualTo("Nhập nhầm giá");
		assertThat(stopped.history().get(0).action()).isEqualTo(PromotionAction.STOPPED);
		assertThat(lineOf(quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 1)), PEN).unitDiscount()).isZero();

		putJson(admin, "/api/promotions/" + id,
				productPromotion("Đổi tên", DiscountType.FIXED_PRICE, 12_000, false, List.of(), PEN))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PROMOTION_NOT_EDITABLE"));
		postJson(admin, "/api/promotions/" + id + "/stop", new ReasonRequest("Lần nữa"))
				.andExpect(status().isConflict());
		postJson(admin, "/api/promotions/" + id + "/stop", new ReasonRequest(" "))
				.andExpect(status().isBadRequest());
	}

	@Test
	void runningPromotionOnlyAllowsNameDescriptionEndDateAndReturns() throws Exception {
		PromotionRequest request = productPromotion("Bút giảm 2.000đ", DiscountType.PRICE, 2_000, false, List.of(),
				PEN);
		String id = running(request).promotion().promotionId();

		putJson(admin, "/api/promotions/" + id,
				productPromotion("Bút giảm 3.000đ", DiscountType.PRICE, 3_000, false, List.of(), PEN, BOOK))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PROMOTION_NOT_EDITABLE"))
				.andExpect(jsonPath("$.fields[0]").value("Mức giảm"))
				.andExpect(jsonPath("$.fields[1]").value("Sản phẩm"));

		PromotionRequest extended = new PromotionRequest("Bút giảm 2.000đ (gia hạn)", "Thêm 5 ngày", request.kind(),
				request.discountType(), request.discount(), null, 0, false, null, false, true, request.startedDate(),
				request.endedDate().plusDays(5), List.of(), List.of(PEN));
		PromotionDetailDto updated = read(putJson(admin, "/api/promotions/" + id, extended)
				.andExpect(status().isOk()).andReturn(), PromotionDetailDto.class);
		assertThat(updated.promotion().name()).isEqualTo("Bút giảm 2.000đ (gia hạn)");
		assertThat(updated.promotion().endedDate()).isEqualTo(request.endedDate().plusDays(5));
		assertThat(updated.promotion().allowReturns()).isTrue();
		assertThat(updated.history().get(0).action()).isEqualTo(PromotionAction.UPDATED);
		assertThat(updated.history().get(0).detail()).contains("Tên: Bút giảm 2.000đ → Bút giảm 2.000đ (gia hạn)")
				.contains("Cho đổi trả: Không → Có");

		PromotionRequest endsYesterday = new PromotionRequest(extended.name(), null, request.kind(),
				request.discountType(), request.discount(), null, 0, false, null, false, true, request.startedDate(),
				today.minusDays(1), List.of(), List.of(PEN));
		putJson(admin, "/api/promotions/" + id, endsYesterday).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void scheduledPromotionIsFullyEditableAndDraftCanBeDeleted() throws Exception {
		PromotionRequest later = new PromotionRequest("Tuần lễ bút", null, PromotionKind.PRODUCT,
				DiscountType.PERCENT, 10, null, 0, false, null, false, false, today.plusDays(5), today.plusDays(12),
				List.of(), List.of(PEN));
		String id = running(later).promotion().promotionId();
		assertThat(search("status=SCHEDULED").content()).extracting(s -> s.promotion().promotionId())
				.containsExactlyInAnyOrder(id, "KM-HD-FUTURE");

		PromotionRequest changed = new PromotionRequest("Tuần lễ bút", null, PromotionKind.PRODUCT,
				DiscountType.PERCENT, 20, null, 0, false, null, false, false, today.plusDays(6), today.plusDays(12),
				List.of(), List.of(PEN, BOOK));
		PromotionDetailDto updated = read(putJson(admin, "/api/promotions/" + id, changed).andExpect(status().isOk())
				.andReturn(), PromotionDetailDto.class);
		assertThat(updated.promotion().discount()).isEqualTo(20);
		assertThat(updated.products()).hasSize(2);
		assertThat(updated.history().get(0).detail()).contains("Sản phẩm: thêm 1 sản phẩm [" + BOOK + "]");

		// Đã kích hoạt: không xoá được, phải dừng.
		deleteWith(admin, "/api/promotions/" + id).andExpect(status().isConflict());

		String draft = create(admin, later).promotion().promotionId();
		deleteWith(admin, "/api/promotions/" + draft).andExpect(status().isNoContent());
		getWith(admin, "/api/promotions/{id}", draft).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PROMOTION_NOT_FOUND"));
	}

	@Test
	void requestsAreValidated() throws Exception {
		postJson(admin, "/api/promotions", productPromotion("Quá 100%", DiscountType.PERCENT, 120, false, List.of(),
				PEN)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.discount").exists());
		postJson(admin, "/api/promotions", orderPromotion("Đồng giá hoá đơn", DiscountType.FIXED_PRICE, 10_000,
				null, 0, false)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.discountType").exists());
		postJson(admin, "/api/promotions", orderPromotion("Tối đa với giảm tiền", DiscountType.PRICE, 10_000,
				5_000.0, 0, false)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.maxDiscount").exists());
		postJson(admin, "/api/promotions", productPromotion("Không sản phẩm", DiscountType.PERCENT, 10, false,
				List.of())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.productIds").exists());
		postJson(admin, "/api/promotions", productPromotion("Sản phẩm lạ", DiscountType.PERCENT, 10, false,
				List.of(), "SP9")).andExpect(status().isBadRequest());
		postJson(admin, "/api/promotions", new PromotionRequest("Ngày ngược", null, PromotionKind.PRODUCT,
				DiscountType.PERCENT, 10, null, 0, false, null, false, false, today.plusDays(3), today.plusDays(1),
				List.of(), List.of(PEN))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.endedDate").exists());
		postJson(admin, "/api/promotions", new PromotionRequest(" ", null, PromotionKind.PRODUCT,
				DiscountType.PERCENT, 10, null, 0, false, null, false, false, today, today, List.of(), List.of(PEN)))
				.andExpect(status().isBadRequest());
	}

	// ----------------------------------------------------------------------------- phân quyền, cửa hàng

	@Test
	void storeManagerManagesPromotionsOfOwnStoreOnly() throws Exception {
		// Cửa hàng trưởng ST001: không tạo được chương trình toàn chuỗi hay cho ST002.
		postJson(manager, "/api/promotions", productPromotion("Toàn chuỗi", DiscountType.PERCENT, 10, false,
				List.of(), PEN)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
				.andExpect(jsonPath("$.storeIds[0]").value(OTHER_STORE));
		postJson(manager, "/api/promotions", productPromotion("Cửa hàng khác", DiscountType.PERCENT, 10, false,
				List.of(OTHER_STORE), PEN)).andExpect(status().isForbidden());
		postJson(manager, "/api/promotions", productPromotion("Hai cửa hàng", DiscountType.PERCENT, 10, false,
				List.of(STORE, OTHER_STORE), PEN)).andExpect(status().isForbidden());

		// Nhân viên bán hàng không có quyền quản lí khuyến mãi, nhưng xem được.
		String staff = login(STAFF);
		postJson(staff, "/api/promotions", productPromotion("Nhân viên", DiscountType.PERCENT, 10, false,
				List.of(STORE), PEN)).andExpect(status().isForbidden());
		getWith(staff, "/api/promotions").andExpect(status().isOk());

		// Chương trình toàn chuỗi do Quản trị tạo: cửa hàng trưởng không sửa, không dừng được.
		String chainWide = running(productPromotion("Toàn chuỗi", DiscountType.PERCENT, 10, false, List.of(), PEN))
				.promotion().promotionId();
		postJson(manager, "/api/promotions/" + chainWide + "/stop", new ReasonRequest("Thử"))
				.andExpect(status().isForbidden());
		assertThat(row("select status from Promotion where promotionID = ?", chainWide))
				.containsEntry("status", "ACTIVE");
	}

	@Test
	void promotionAppliesOnlyAtItsStores() throws Exception {
		running(productPromotion("Bút ST002", DiscountType.PERCENT, 50, false, List.of(OTHER_STORE), PEN));
		setStock(OTHER_STORE, PEN, 5);

		assertThat(lineOf(quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 1)), PEN).unitDiscount()).isZero();
		String otherStore = login(OTHER_STORE_STAFF);
		assertThat(lineOf(quote(otherStore, DEFAULT_CUSTOMER, new CartItem(PEN, 1)), PEN).unitDiscount())
				.isEqualTo(10_000);

		assertThat(search("storeId=" + STORE + "&kind=PRODUCT&status=RUNNING").content())
				.extracting(s -> s.promotion().promotionId()).containsExactlyInAnyOrder("KM-SP-10PCT", "KM-SP-15K");
		PageResponse<PromotionSummaryDto> atOther = search("storeId=" + OTHER_STORE + "&kind=PRODUCT&status=RUNNING");
		assertThat(atOther.content()).hasSize(3);
		assertThat(atOther.content()).filteredOn(s -> !s.allStores()).singleElement().satisfies(summary -> {
			assertThat(summary.storeNames()).containsExactly("OmegaBook Lê Đức Thọ");
			assertThat(summary.productCount()).isEqualTo(1);
		});
	}

	@Test
	void searchStatusFollowsDatesAndState() throws Exception {
		assertThat(search("status=ENDED").content()).extracting(s -> s.promotion().promotionId())
				.containsExactly("KM-SP-EXPIRED");
		assertThat(search("status=RUNNING&kind=ORDER").content()).extracting(s -> s.promotion().promotionId())
				.containsExactlyInAnyOrder("KM-HD-BAC-5PCT", "KM-HD-ALL-20K", "KM-HD-VANG-50PCT");
		assertThat(search("q={q}", "vàng").content()).extracting(s -> s.promotion().promotionId())
				.containsExactly("KM-HD-VANG-50PCT");
		assertThat(search("q=km-sp").totalElements()).isEqualTo(3);
	}

	// ----------------------------------------------------------------------------- tính tiền

	@Test
	void orderPromotionForEveryoneHasMinimumCapAndHints() throws Exception {
		String id = running(orderPromotion("Đơn từ 40.000đ giảm 10%", DiscountType.PERCENT, 10, 5_000.0, 40_000,
				false)).promotion().promotionId();

		// Khách lẻ được hưởng chương trình "mọi khách"; chưa đủ đơn tối thiểu thì chỉ có gợi ý.
		QuoteResponse small = quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 1));
		assertThat(small.availablePromotions()).isEmpty();
		assertThat(small.promotionHints()).singleElement().satisfies(hint -> {
			assertThat(hint.promotion().promotionId()).isEqualTo(id);
			assertThat(hint.missingAmount()).isEqualTo(20_000);
			assertThat(hint.discountAmount()).isEqualTo(4_000);
		});

		QuoteResponse big = quote(manager, DEFAULT_CUSTOMER, new CartItem(PEN, 3));
		assertThat(big.appliedPromotion().promotion().promotionId()).isEqualTo(id);
		assertThat(big.orderDiscount()).isEqualTo(5_000); // 10% của 60.000đ = 6.000đ, tối đa 5.000đ
		assertThat(big.totalDue()).isEqualTo(55_000);
		assertThat(big.promotionHints()).isEmpty();

		// Thành viên vẫn chỉ nhận một khuyến mãi hoá đơn: cái giảm nhiều nhất.
		QuoteResponse member = quote(manager, SILVER_CUSTOMER, new CartItem(PEN, 3));
		assertThat(member.availablePromotions()).extracting(o -> o.promotion().promotionId())
				.containsExactlyInAnyOrder(id, "KM-HD-BAC-5PCT", "KM-HD-ALL-20K");
		assertThat(member.appliedPromotion().promotion().promotionId()).isEqualTo("KM-HD-ALL-20K");
	}

	@Test
	void excludedDiscountedItemsAreLeftOutOfMinimumDiscountAndRefund() throws Exception {
		String id = running(orderPromotion("Giảm 10.000đ hàng nguyên giá", DiscountType.PRICE, 10_000, null, 50_000,
				true)).promotion().promotionId();

		// Sách đang giảm giá (85.000đ) không tính vào đơn tối thiểu.
		QuoteResponse notEnough = quote(manager, DEFAULT_CUSTOMER, new CartItem(BOOK, 1), new CartItem(PEN, 1));
		assertThat(notEnough.appliedPromotion()).isNull();
		assertThat(notEnough.promotionHints()).singleElement()
				.satisfies(hint -> assertThat(hint.missingAmount()).isEqualTo(30_000));

		BillDto bill = checkout(DEFAULT_CUSTOMER, new CartItem(BOOK, 1), new CartItem(PEN, 3));
		assertThat(bill.promotion().promotion().promotionId()).isEqualTo(id);
		assertThat(bill.totalDue()).isEqualTo(135_000);

		// Khi trả hàng, 10.000đ chỉ chia cho 3 cây bút: bút 50.000đ, sách giữ nguyên 85.000đ.
		ReturnableBillDto returnable = returnable(bill.orderId());
		assertThat(lineOf(returnable, BOOK).unitRefund()).isEqualTo(85_000);
		assertThat(lineOf(returnable, PEN).unitRefund()).isEqualTo(16_667);
	}

	// ----------------------------------------------------------------------------- đổi trả

	@Test
	void promotionItemIsRecordedPerLineAndCannotBeReturned() throws Exception {
		String id = running(productPromotion("Bút giảm 5.000đ", DiscountType.PRICE, 5_000, false, List.of(), PEN))
				.promotion().promotionId();

		BillDto bill = checkout(SILVER_CUSTOMER, new CartItem(PEN, 2), new CartItem(BOOK, 1));
		var penLine = bill.lines().stream().filter(line -> line.productId().equals(PEN)).findFirst().orElseThrow();
		assertThat(penLine.promotionName()).isEqualTo("Bút giảm 5.000đ");
		assertThat(penLine.returnable()).isFalse();
		var bookLine = bill.lines().stream().filter(line -> line.productId().equals(BOOK)).findFirst().orElseThrow();
		assertThat(bookLine.promotionName()).isEqualTo("Giảm 15.000đ sách");
		assertThat(bookLine.returnable()).isTrue(); // chương trình của sách cho đổi trả
		assertThat(row("select promotionID, returnable from OrderDetail where orderID = ? and productID = ?",
				bill.orderId(), PEN)).containsEntry("promotionID", id).containsEntry("returnable", false);
		assertThat(getWith(manager, "/api/bills/{id}", bill.orderId()).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString()).contains("\"returnable\":false");

		ReturnableLineDto pen = lineOf(returnable(bill.orderId()), PEN);
		assertThat(pen.defectExchangeOnly()).isTrue();
		assertThat(pen.promotionName()).isEqualTo("Bút giảm 5.000đ");
		assertThat(lineOf(returnable(bill.orderId()), BOOK).defectExchangeOnly()).isFalse();

		// Không trả lấy tiền được, không đổi sang hàng khác được.
		postJson(manager, "/api/returns", new ReturnRequest(bill.orderId(), ReturnType.REFUND, "Khách đổi ý",
				List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(), null))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PROMOTION_ITEM_NOT_RETURNABLE"))
				.andExpect(jsonPath("$.productId").value(PEN));
		postJson(manager, "/api/returns", new ReturnRequest(bill.orderId(), ReturnType.EXCHANGE, "Bút hỏng",
				List.of(new ReturnLineRequest(PEN, 2, 0)), List.of(new CartItem(CHEAP_BOOK, 1)), null))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PROMOTION_ITEM_NOT_RETURNABLE"));
		postJson(manager, "/api/returns", new ReturnRequest(bill.orderId(), ReturnType.EXCHANGE, "Bút hỏng",
				List.of(new ReturnLineRequest(PEN, 2, 0)), List.of(new CartItem(PEN, 1)), null))
				.andExpect(status().isUnprocessableContent());
		// Hàng đổi vì lỗi nên không nhập lại kho bán được.
		postJson(manager, "/api/returns", new ReturnRequest(bill.orderId(), ReturnType.EXCHANGE, "Bút hỏng",
				List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(new CartItem(PEN, 1)), null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['lines[0].restockQuantity']").exists());
	}

	@Test
	void defectivePromotionItemIsSwappedOneForOneWithoutMoney() throws Exception {
		String id = running(productPromotion("Bút giảm 5.000đ", DiscountType.PRICE, 5_000, false, List.of(), PEN))
				.promotion().promotionId();
		BillDto bill = checkout(SILVER_CUSTOMER, new CartItem(PEN, 2));
		int stockBefore = stockOf(STORE, PEN);

		// Sau khi bán, chương trình dừng: giá hiện tại 20.000đ nhưng đổi 1-1 không phát sinh tiền.
		postJson(admin, "/api/promotions/" + id + "/stop", new ReasonRequest("Hết đợt"))
				.andExpect(status().isOk());

		ReturnOrderDto order = read(postJson(manager, "/api/returns", new ReturnRequest(bill.orderId(),
				ReturnType.EXCHANGE, "Bút không ra mực", List.of(new ReturnLineRequest(PEN, 2, 0)),
				List.of(new CartItem(PEN, 2)), null)).andExpect(status().isCreated()).andReturn(),
				ReturnOrderDto.class);

		assertThat(order.returnValue()).isEqualTo(order.exchangeValue());
		assertThat(order.refund()).isZero();
		assertThat(order.amountDue()).isZero();
		assertThat(order.exchangeItems()).singleElement().satisfies(item -> {
			assertThat(item.unitPrice()).isEqualTo(20_000);
			assertThat(item.lineTotal()).isEqualTo(order.returnValue());
		});

		read(postJson(manager, "/api/returns/" + order.returnOrderId() + "/approve", new ApproveReturnRequest(null))
				.andExpect(status().isOk()).andReturn(), ReturnOrderDto.class);
		assertThat(stockOf(STORE, PEN)).isEqualTo(stockBefore - 2);
		assertThat(damagedOf(STORE, PEN)).isEqualTo(2);
	}

	// ----------------------------------------------------------------------------- cảnh báo

	@Test
	void warnsAboutOverlappingPromotionsAndSellingBelowCost() throws Exception {
		PromotionDetailDto draft = create(admin,
				productPromotion("Sách đồng giá 50.000đ", DiscountType.FIXED_PRICE, 50_000, false, List.of(), BOOK));

		assertThat(draft.warnings()).extracting(w -> w.type()).containsExactlyInAnyOrder(PromotionService.OVERLAP,
				PromotionService.OVERLAP, PromotionService.BELOW_COST);
		assertThat(draft.warnings()).filteredOn(w -> w.type().equals(PromotionService.BELOW_COST)).singleElement()
				.satisfies(w -> assertThat(w.message()).contains("50.000đ").contains("65.000đ"));
		assertThat(draft.warnings()).filteredOn(w -> w.type().equals(PromotionService.OVERLAP))
				.extracting(w -> w.message()).anySatisfy(message -> assertThat(message).contains("Giảm 10% sách"));

		// Đồng giá 50.000đ giảm 50.000đ/cuốn, tốt hơn hai chương trình đang chạy.
		activate(admin, draft.promotion().promotionId());
		QuoteLine book = lineOf(quote(manager, DEFAULT_CUSTOMER, new CartItem(BOOK, 1)), BOOK);
		assertThat(book.unitDiscount()).isEqualTo(50_000);
		assertThat(book.promotionName()).isEqualTo("Sách đồng giá 50.000đ");
	}
}
