package com.omegabook.server.orders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.support.IntegrationTest;

class BillIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001";
	private static final String PEN = "SP21010001";

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	private BillDto checkout(String token, String customerId, PaymentMethod method, Double moneyGiven,
			CartItem... items) throws Exception {
		return read(postJson(token, "/api/sales/checkout",
				new CheckoutRequest(customerId, List.of(items), null, method, moneyGiven, null))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
	}

	@Test
	void searchListsPaidBillsOnlyNewestFirstWithFilters() throws Exception {
		BillDto silver = checkout(manager, SILVER_CUSTOMER, PaymentMethod.CASH, 200_000.0, new CartItem(BOOK, 2),
				new CartItem(PEN, 1));
		BillDto walkIn = checkout(staff, DEFAULT_CUSTOMER, PaymentMethod.ATM, null, new CartItem(PEN, 1));
		postJson(staff, "/api/sales/drafts", new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 3))))
				.andExpect(status().isCreated());

		getWith(staff, "/api/bills").andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].orderId").value(walkIn.orderId()))
				.andExpect(jsonPath("$.content[1].orderId").value(silver.orderId()))
				.andExpect(jsonPath("$.content[1].customerName").value("Khách Hạng Bạc"))
				.andExpect(jsonPath("$.content[1].employeeId").value(MANAGER))
				.andExpect(jsonPath("$.content[1].totalDue").value(170_000))
				.andExpect(jsonPath("$.content[1].returnCount").value(0));

		getWith(staff, "/api/bills?customer={c}", "0901").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].orderId").value(silver.orderId()));
		getWith(staff, "/api/bills?customer={c}", "hạng bạc").andExpect(jsonPath("$.totalElements").value(1));
		getWith(staff, "/api/bills?employeeId={e}", STAFF).andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].orderId").value(walkIn.orderId()));
		getWith(staff, "/api/bills?minTotal=100000").andExpect(jsonPath("$.totalElements").value(1));
		getWith(staff, "/api/bills?maxTotal=100000").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].paymentMethod").value("ATM"));
		getWith(staff, "/api/bills?orderId={o}", silver.orderId()).andExpect(jsonPath("$.totalElements").value(1));
		getWith(staff, "/api/bills?from=2026-02-01&to=2026-01-01").andExpect(status().isBadRequest());
		getWith(staff, "/api/bills?size=0").andExpect(status().isBadRequest());
	}

	@Test
	void returnCountIncludesPendingAndApprovedReturns() throws Exception {
		BillDto bill = checkout(manager, SILVER_CUSTOMER, PaymentMethod.ATM, null, new CartItem(BOOK, 2));
		postJson(staff, "/api/returns", new ReturnRequest(bill.orderId(), ReturnType.REFUND, "Khách đổi ý",
				List.of(new ReturnLineRequest(BOOK, 1, 1)), List.of(),
				new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A"))).andExpect(status().isCreated());

		getWith(staff, "/api/bills").andExpect(jsonPath("$.content[0].returnCount").value(1));
	}

	@Test
	void billDetailCanBeReloadedForReprint() throws Exception {
		BillDto bill = checkout(manager, SILVER_CUSTOMER, PaymentMethod.CASH, 200_000.0, new CartItem(BOOK, 2),
				new CartItem(PEN, 1));

		getWith(staff, "/api/bills/{id}", bill.orderId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.orderId").value(bill.orderId()))
				.andExpect(jsonPath("$.storeName").value("OmegaBook Nguyễn Văn Bảo"))
				.andExpect(jsonPath("$.lines.length()").value(2))
				.andExpect(jsonPath("$.subTotal").value(190_000))
				.andExpect(jsonPath("$.promotion.promotion.promotionId").value("KM-HD-ALL-20K"))
				.andExpect(jsonPath("$.orderDiscount").value(20_000))
				.andExpect(jsonPath("$.totalDue").value(170_000))
				.andExpect(jsonPath("$.change").value(30_000))
				.andExpect(jsonPath("$.pointsEarned").value(1_700));
		getWith(staff, "/api/bills/{id}", "HD000").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("BILL_NOT_FOUND"));
	}
}
