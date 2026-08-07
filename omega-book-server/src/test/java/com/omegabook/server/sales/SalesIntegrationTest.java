package com.omegabook.server.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.server.common.IdPrefixes;
import com.omegabook.server.support.IntegrationTest;

class SalesIntegrationTest extends IntegrationTest {

	private static final String PROMO_BOOK = "SP11020001"; // 100.000đ, giảm tốt nhất 15.000đ/cuốn
	private static final String LOW_STOCK = "SP11020002"; // 50.000đ, còn 2
	private static final String EXPIRED_PROMO = "SP11020003"; // 30.000đ, khuyến mãi đã hết hạn
	private static final String PEN = "SP21010001"; // 20.000đ

	private String token;

	@BeforeEach
	void setUp() throws Exception {
		token = login(MANAGER);
	}

	private QuoteResponse quote(String customerId, String promotionId, CartItem... items) throws Exception {
		return read(postJson(token, "/api/sales/quote", new QuoteRequest(customerId, List.of(items), promotionId))
				.andExpect(status().isOk()).andReturn(), QuoteResponse.class);
	}

	@Test
	void quoteAppliesBestProductDiscountAndBestOrderPromotion() throws Exception {
		QuoteResponse quote = quote(SILVER_CUSTOMER, null, new CartItem(PROMO_BOOK, 2), new CartItem(PEN, 1));

		assertThat(quote.lines()).hasSize(2);
		var book = quote.lines().get(0);
		assertThat(book.unitDiscount()).isEqualTo(15_000); // max(10% của 100.000, 15.000)
		assertThat(book.discountAmount()).isEqualTo(30_000);
		assertThat(book.lineTotal()).isEqualTo(170_000);
		assertThat(quote.subTotal()).isEqualTo(190_000);

		// Hạng Bạc: được KM 5% (9.500đ) và KM 20.000đ -> tự chọn 20.000đ.
		// Không có KM hạng Vàng và KM chưa bắt đầu.
		assertThat(quote.availablePromotions()).extracting(o -> o.promotion().promotionId())
				.containsExactly("KM-HD-ALL-20K", "KM-HD-BAC-5PCT");
		assertThat(quote.appliedPromotion().promotion().promotionId()).isEqualTo("KM-HD-ALL-20K");
		assertThat(quote.orderDiscount()).isEqualTo(20_000);
		assertThat(quote.totalDue()).isEqualTo(170_000);
	}

	@Test
	void quoteHonoursManuallySelectedPromotionAndRejectsIneligibleOne() throws Exception {
		QuoteResponse quote = quote(SILVER_CUSTOMER, "KM-HD-BAC-5PCT", new CartItem(PROMO_BOOK, 2),
				new CartItem(PEN, 1));
		assertThat(quote.orderDiscount()).isEqualTo(9_500);
		assertThat(quote.totalDue()).isEqualTo(180_500);

		postJson(token, "/api/sales/quote",
				new QuoteRequest(SILVER_CUSTOMER, List.of(new CartItem(PEN, 1)), "KM-HD-VANG-50PCT"))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PROMOTION_NOT_APPLICABLE"));
	}

	@Test
	void defaultCustomerGetsProductDiscountsButNoOrderPromotion() throws Exception {
		QuoteResponse quote = quote(DEFAULT_CUSTOMER, null, new CartItem(PROMO_BOOK, 1),
				new CartItem(EXPIRED_PROMO, 1));

		assertThat(quote.customer().defaultCustomer()).isTrue();
		assertThat(quote.lines().get(0).lineTotal()).isEqualTo(85_000);
		assertThat(quote.lines().get(1).unitDiscount()).isZero(); // khuyến mãi đã hết hạn
		assertThat(quote.availablePromotions()).isEmpty();
		assertThat(quote.appliedPromotion()).isNull();
		assertThat(quote.totalDue()).isEqualTo(115_000);

		postJson(token, "/api/sales/quote",
				new QuoteRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)), "KM-HD-ALL-20K"))
				.andExpect(status().isUnprocessableContent());
	}

	@Test
	void typedLowerCaseIdsWorkInQuoteAndCheckout() throws Exception {
		// Mã gõ tay/quét chữ thường (khách hàng, sản phẩm, khuyến mãi): server đưa về chữ hoa như mọi mã đã lưu.
		QuoteResponse quote = quote(SILVER_CUSTOMER.toLowerCase(Locale.ROOT), "km-hd-bac-5pct",
				new CartItem(PROMO_BOOK.toLowerCase(Locale.ROOT), 2), new CartItem(" sp21010001 ", 1));
		assertThat(quote.customer().customerId()).isEqualTo(SILVER_CUSTOMER);
		assertThat(quote.lines()).extracting(QuoteLine::productId).containsExactly(PROMO_BOOK, PEN);
		assertThat(quote.appliedPromotion().promotion().promotionId()).isEqualTo("KM-HD-BAC-5PCT");
		assertThat(quote.totalDue()).isEqualTo(180_500);

		// Cùng sản phẩm gõ chữ hoa và chữ thường ở hai dòng là một sản phẩm.
		BillDto bill = read(postJson(token, "/api/sales/checkout", new CheckoutRequest(
				SILVER_CUSTOMER.toLowerCase(Locale.ROOT),
				List.of(new CartItem("sp21010001", 1), new CartItem(PEN, 2)), null, PaymentMethod.ATM, null, null))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(bill.customer().customerId()).isEqualTo(SILVER_CUSTOMER);
		assertThat(bill.lines()).extracting(BillLineDto::productId).containsExactly(PEN);
		assertThat(bill.lines().get(0).quantity()).isEqualTo(3);
		assertThat(row("select customerID from Bill where orderID = ?", bill.orderId()))
				.containsEntry("customerID", SILVER_CUSTOMER);
		assertThat(jdbc.queryForList("select productID from OrderDetail where orderID = ?", String.class,
				bill.orderId())).containsExactly(PEN);
		assertThat(inventoryOf(PEN)).isEqualTo(97);
	}

	@Test
	void quoteRejectsQuantityAboveStockAndUnknownProduct() throws Exception {
		postJson(token, "/api/sales/quote", new QuoteRequest(DEFAULT_CUSTOMER, List.of(new CartItem(LOW_STOCK, 3)), null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
				.andExpect(jsonPath("$.productId").value(LOW_STOCK)).andExpect(jsonPath("$.available").value(2));
		// Cùng sản phẩm ở 2 dòng được cộng dồn trước khi kiểm tra tồn kho.
		postJson(token, "/api/sales/quote", new QuoteRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(LOW_STOCK, 2), new CartItem(LOW_STOCK, 1)), null))
				.andExpect(status().isConflict());
		postJson(token, "/api/sales/quote", new QuoteRequest(DEFAULT_CUSTOMER, List.of(new CartItem("SP9", 1)), null))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
	}

	@Test
	void cashCheckoutPersistsBillDecreasesStockAndAddsPoints() throws Exception {
		CheckoutRequest request = new CheckoutRequest(SILVER_CUSTOMER,
				List.of(new CartItem(PROMO_BOOK, 2), new CartItem(PEN, 1)), null, PaymentMethod.CASH, 200_000.0, null);

		BillDto bill = read(postJson(token, "/api/sales/checkout", request).andExpect(status().isCreated()).andReturn(),
				BillDto.class);

		String today = DateTimeFormatter.ofPattern("ddMMyyyy").format(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
		assertThat(bill.orderId()).isEqualTo("HD" + today + "0000");
		assertThat(bill.totalDue()).isEqualTo(170_000);
		assertThat(bill.change()).isEqualTo(30_000);
		assertThat(bill.pointsEarned()).isEqualTo(1_700);
		assertThat(bill.employeeId()).isEqualTo(MANAGER);
		assertThat(bill.storeName()).isEqualTo("OmegaBook Nguyễn Văn Bảo");

		Map<String, Object> saved = row("select * from Bill where orderID = ?", bill.orderId());
		assertThat(saved).containsEntry("status", true).containsEntry("payment", false)
				.containsEntry("employeeID", MANAGER).containsEntry("customerID", SILVER_CUSTOMER)
				.containsEntry("promotionID", "KM-HD-ALL-20K").containsEntry("subTotal", 190_000.0)
				.containsEntry("totalDue", 170_000.0).containsEntry("moneyGiven", 200_000.0);
		Map<String, Object> line = row("select * from OrderDetail where orderID = ? and productID = ?", bill.orderId(),
				PROMO_BOOK);
		assertThat(line).containsEntry("quantity", 2).containsEntry("price", 100_000.0)
				.containsEntry("seasonalDiscount", 30_000.0).containsEntry("lineTotal", 170_000.0)
				.containsEntry("VAT", 10.0);

		assertThat(inventoryOf(PROMO_BOOK)).isEqualTo(8);
		assertThat(inventoryOf(PEN)).isEqualTo(99);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1_500 + 1_700);
	}

	@Test
	void atmCheckoutRecordsAmountDueAndDefaultCustomerEarnsNoPoints() throws Exception {
		BillDto bill = read(postJson(token, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 3)), null, PaymentMethod.ATM, null, null)).andExpect(status().isCreated())
				.andReturn(), BillDto.class);

		assertThat(bill.paymentMethod()).isEqualTo(PaymentMethod.ATM);
		assertThat(bill.moneyGiven()).isEqualTo(60_000);
		assertThat(bill.pointsEarned()).isZero();
		assertThat(row("select payment, moneyGiven from Bill where orderID = ?", bill.orderId()))
				.containsEntry("payment", true).containsEntry("moneyGiven", 60_000.0);
		assertThat(scoreOf(DEFAULT_CUSTOMER)).isZero();
	}

	@Test
	void failedCheckoutWritesNothing() throws Exception {
		postJson(token, "/api/sales/checkout", new CheckoutRequest(SILVER_CUSTOMER, List.of(new CartItem(PROMO_BOOK, 1)),
				null, PaymentMethod.CASH, 1_000.0, null)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("INSUFFICIENT_PAYMENT"));
		postJson(token, "/api/sales/checkout", new CheckoutRequest(SILVER_CUSTOMER, List.of(), null,
				PaymentMethod.ATM, null, null)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("EMPTY_CART"));

		assertThat(jdbc.queryForObject("select count(*) from Bill", Integer.class)).isZero();
		assertThat(inventoryOf(PROMO_BOOK)).isEqualTo(10);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1_500);
	}

	@Test
	void billIdsKeepIncreasingPastOneHundredPerDay() throws Exception {
		String today = DateTimeFormatter.ofPattern("ddMMyyyy").format(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
		jdbc.update("insert into Bill (orderID, orderAt, status, subTotal, totalDue, payment, moneyGiven, customerID, "
				+ "employeeID) values (?, localtimestamp, true, 0, 0, false, 0, ?, ?)", "HD" + today + "0099",
				DEFAULT_CUSTOMER, MANAGER);
		// Mã ngay ở cận trên của khoảng tìm (ký tự cuối của tiền tố + 1, tức cùng ngày tháng của năm sau) không được
		// tính là mã của hôm nay.
		jdbc.update("insert into Bill (orderID, orderAt, status, subTotal, totalDue, payment, moneyGiven, customerID, "
				+ "employeeID) values (?, localtimestamp, true, 0, 0, false, 0, ?, ?)",
				IdPrefixes.upperBound("HD" + today) + "0500", DEFAULT_CUSTOMER, MANAGER);

		BillDto bill = read(postJson(token, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 1)), null, PaymentMethod.ATM, null, null)).andExpect(status().isCreated())
				.andReturn(), BillDto.class);

		// Hệ thống cũ chỉ đọc 2 chữ số cuối nên sẽ sinh lại ...0000 và lỗi trùng khóa.
		assertThat(bill.orderId()).isEqualTo("HD" + today + "0100");
	}

	@Test
	void concurrentCheckoutsNeverOversell() throws Exception {
		String otherToken = login(STAFF);
		ExecutorService pool = Executors.newFixedThreadPool(5);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 5; i++) {
				String t = i % 2 == 0 ? token : otherToken;
				Callable<Integer> checkout = () -> postJson(t, "/api/sales/checkout",
						new CheckoutRequest(DEFAULT_CUSTOMER, List.of(new CartItem(LOW_STOCK, 1)), null,
								PaymentMethod.ATM, null, null)).andReturn().getResponse().getStatus();
				results.add(pool.submit(checkout));
			}
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> result : results) {
				statuses.add(result.get());
			}
			assertThat(statuses).filteredOn(s -> s == 201).hasSize(2);
			assertThat(statuses).filteredOn(s -> s != 201).allMatch(s -> s == 409);
		} finally {
			pool.shutdownNow();
		}
		assertThat(inventoryOf(LOW_STOCK)).isZero();
		assertThat(jdbc.queryForObject("select count(*) from Bill where status = true", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("select count(distinct orderID) from OrderDetail", Integer.class)).isEqualTo(2);
	}

	@Test
	void customerLookup() throws Exception {
		getWith(token, "/api/customers?phone=0901111111").andExpect(status().isOk())
				.andExpect(jsonPath("$.customerId").value(SILVER_CUSTOMER)).andExpect(jsonPath("$.rank").value("SILVER"))
				.andExpect(jsonPath("$.defaultCustomer").value(false));
		getWith(token, "/api/customers?phone=0999999999").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
		getWith(token, "/api/customers/default").andExpect(status().isOk())
				.andExpect(jsonPath("$.defaultCustomer").value(true));
		getWith(token, "/api/products/" + PEN).andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("STATIONERY"))
				.andExpect(jsonPath("$.inventory").value(100));
	}
}
