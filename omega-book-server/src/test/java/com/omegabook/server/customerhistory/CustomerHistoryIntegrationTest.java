package com.omegabook.server.customerhistory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.omegabook.common.dto.customerhistory.CustomerPurchaseSummaryDto;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.support.IntegrationTest;

class CustomerHistoryIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001";
	private static final String PEN = "SP21010001";
	private static final String NEW_CUSTOMER = "KH199200002";
	private static final BankAccount BANK = new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A");

	@Autowired
	private Clock clock;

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

	private ReturnOrderDto refund(String orderId, String productId, int quantity) throws Exception {
		return read(postJson(staff, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND, "Khách đổi ý",
				List.of(new ReturnLineRequest(productId, quantity, quantity)), List.of(), BANK))
				.andExpect(status().isCreated()).andReturn(), ReturnOrderDto.class);
	}

	private CustomerPurchaseSummaryDto summary(String query) throws Exception {
		return read(getWith(staff, "/api/customers/" + SILVER_CUSTOMER + "/history-summary" + query)
				.andExpect(status().isOk()).andReturn(), CustomerPurchaseSummaryDto.class);
	}

	@Test
	void summaryAddsUpPaidBillsOfTheCustomerOnly() throws Exception {
		BillDto first = checkout(manager, SILVER_CUSTOMER, PaymentMethod.CASH, 200_000.0, new CartItem(BOOK, 2),
				new CartItem(PEN, 1));
		BillDto second = checkout(staff, SILVER_CUSTOMER, PaymentMethod.ATM, null, new CartItem(PEN, 1));
		// Không tính: hoá đơn của khách khác, đơn lưu tạm của chính khách
		checkout(staff, DEFAULT_CUSTOMER, PaymentMethod.ATM, null, new CartItem(BOOK, 3));
		postJson(staff, "/api/sales/drafts", new DraftRequest(SILVER_CUSTOMER, List.of(new CartItem(BOOK, 5))))
				.andExpect(status().isCreated());

		CustomerPurchaseSummaryDto summary = summary("");
		double total = first.totalDue() + second.totalDue();
		assertThat(summary.customerId()).isEqualTo(SILVER_CUSTOMER);
		assertThat(summary.billCount()).isEqualTo(2);
		assertThat(summary.totalSpent()).isEqualTo(total);
		assertThat(summary.averageBill()).isEqualTo(Math.round(total / 2));
		assertThat(summary.itemCount()).isEqualTo(4);
		assertThat(summary.firstPurchaseAt()).isCloseTo(first.orderAt(), within(1, ChronoUnit.MILLIS));
		assertThat(summary.lastPurchaseAt()).isCloseTo(second.orderAt(), within(1, ChronoUnit.MILLIS));
		assertThat(summary.returnCount()).isZero();
		assertThat(summary.refunded()).isZero();
		assertThat(summary.netSpent()).isEqualTo(total);
		// Cùng số lượng (2 sách, 2 bút): thành tiền lớn hơn đứng trước
		assertThat(summary.topProducts()).extracting("productId").containsExactly(BOOK, PEN);
		assertThat(summary.topProducts().get(0).quantity()).isEqualTo(2);
		assertThat(summary.topProducts().get(0).billCount()).isEqualTo(1);
		assertThat(summary.topProducts().get(1).name()).isEqualTo("Bút bi");
		assertThat(summary.topProducts().get(1).billCount()).isEqualTo(2);
		assertThat(summary.topProducts().get(1).lastBoughtAt())
				.isCloseTo(second.orderAt(), within(1, ChronoUnit.MILLIS));

		// Khách chưa mua gì
		getWith(staff, "/api/customers/{id}/history-summary", NEW_CUSTOMER).andExpect(status().isOk())
				.andExpect(jsonPath("$.billCount").value(0)).andExpect(jsonPath("$.averageBill").value(0))
				.andExpect(jsonPath("$.lastPurchaseAt").doesNotExist())
				.andExpect(jsonPath("$.topProducts.length()").value(0));
	}

	@Test
	void billsAreNewestFirstWithItemCountsStoreAndReturns() throws Exception {
		BillDto first = checkout(manager, SILVER_CUSTOMER, PaymentMethod.CASH, 200_000.0, new CartItem(BOOK, 2),
				new CartItem(PEN, 1));
		BillDto second = checkout(staff, SILVER_CUSTOMER, PaymentMethod.ATM, null, new CartItem(PEN, 1));
		checkout(staff, DEFAULT_CUSTOMER, PaymentMethod.ATM, null, new CartItem(PEN, 1));
		refund(first.orderId(), BOOK, 1);

		getWith(staff, "/api/customers/{id}/bills", SILVER_CUSTOMER.toLowerCase()).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].orderId").value(second.orderId()))
				.andExpect(jsonPath("$.content[0].paymentMethod").value("ATM"))
				.andExpect(jsonPath("$.content[0].itemCount").value(1))
				.andExpect(jsonPath("$.content[0].returnCount").value(0))
				.andExpect(jsonPath("$.content[1].orderId").value(first.orderId()))
				.andExpect(jsonPath("$.content[1].itemCount").value(3))
				.andExpect(jsonPath("$.content[1].lineCount").value(2))
				.andExpect(jsonPath("$.content[1].totalDue").value(170_000))
				.andExpect(jsonPath("$.content[1].storeId").value(STORE))
				.andExpect(jsonPath("$.content[1].storeName").value("OmegaBook Nguyễn Văn Bảo"))
				.andExpect(jsonPath("$.content[1].employeeName").value("Lê Hoàng Khang"))
				.andExpect(jsonPath("$.content[1].returnCount").value(1));
		getWith(staff, "/api/customers/{id}/bills?size=1&page=1", SILVER_CUSTOMER)
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.content[0].orderId").value(first.orderId()));

		String today = LocalDate.now(clock).toString();
		String tomorrow = LocalDate.now(clock).plusDays(1).toString();
		getWith(staff, "/api/customers/{id}/bills?from={f}&to={t}", SILVER_CUSTOMER, today, today)
				.andExpect(jsonPath("$.totalElements").value(2));
		getWith(staff, "/api/customers/{id}/bills?from={f}", SILVER_CUSTOMER, tomorrow)
				.andExpect(jsonPath("$.totalElements").value(0));
		getWith(staff, "/api/customers/{id}/history-summary?from={f}", SILVER_CUSTOMER, tomorrow)
				.andExpect(jsonPath("$.billCount").value(0)).andExpect(jsonPath("$.returnCount").value(0));
		getWith(staff, "/api/customers/{id}/bills?from={f}&to={t}", SILVER_CUSTOMER, tomorrow, today)
				.andExpect(status().isBadRequest());
		getWith(staff, "/api/customers/{id}/bills?size=0", SILVER_CUSTOMER).andExpect(status().isBadRequest());
		getWith(staff, "/api/customers/{id}/bills", "KH-KHONG-CO").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
	}

	@Test
	void returnsOfTheCustomerCountPendingAndApprovedAndRefundedMoney() throws Exception {
		BillDto bill = checkout(manager, SILVER_CUSTOMER, PaymentMethod.ATM, null, new CartItem(BOOK, 2),
				new CartItem(PEN, 2));
		ReturnOrderDto approved = refund(bill.orderId(), BOOK, 1);
		read(postJson(staff, "/api/returns/" + approved.returnOrderId() + "/approve", new ApproveReturnRequest(null))
				.andExpect(status().isOk()).andReturn(), ReturnOrderDto.class);
		ReturnOrderDto pending = refund(bill.orderId(), PEN, 1);
		BillDto other = checkout(staff, DEFAULT_CUSTOMER, PaymentMethod.ATM, null, new CartItem(PEN, 1));
		refund(other.orderId(), PEN, 1);

		getWith(staff, "/api/customers/{id}/returns", SILVER_CUSTOMER).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].returnOrderId").value(pending.returnOrderId()))
				.andExpect(jsonPath("$.content[0].status").value("PENDING"))
				.andExpect(jsonPath("$.content[0].orderId").value(bill.orderId()))
				.andExpect(jsonPath("$.content[0].customerName").value("Khách Hạng Bạc"))
				.andExpect(jsonPath("$.content[1].returnOrderId").value(approved.returnOrderId()))
				.andExpect(jsonPath("$.content[1].status").value("APPROVED"))
				.andExpect(jsonPath("$.content[1].type").value("REFUND"));

		CustomerPurchaseSummaryDto summary = summary("");
		assertThat(summary.returnCount()).isEqualTo(2);
		assertThat(summary.pendingReturnCount()).isEqualTo(1);
		assertThat(summary.refunded()).isEqualTo(approved.refund());
		assertThat(summary.netSpent()).isEqualTo(bill.totalDue() - approved.refund());
	}

	@Test
	void historyFollowsBillAndReturnViewPermissions() throws Exception {
		getWith(null, "/api/customers/{id}/bills", SILVER_CUSTOMER).andExpect(status().isUnauthorized());
		jdbc.update("insert into PermissionOverride (employeeID, permission, storeID, isGrant) values (?, ?, null, false)",
				STAFF, "BILL_VIEW");
		accessService.invalidate();
		getWith(staff, "/api/customers/{id}/history-summary", SILVER_CUSTOMER).andExpect(status().isForbidden());
		getWith(staff, "/api/customers/{id}/bills", SILVER_CUSTOMER).andExpect(status().isForbidden());
		getWith(staff, "/api/customers/{id}/returns", SILVER_CUSTOMER).andExpect(status().isOk());

		jdbc.update("insert into PermissionOverride (employeeID, permission, storeID, isGrant) values (?, ?, null, false)",
				STAFF, "RETURN_VIEW");
		accessService.invalidate();
		getWith(staff, "/api/customers/{id}/returns", SILVER_CUSTOMER).andExpect(status().isForbidden());
		getWith(manager, "/api/customers/{id}/returns", SILVER_CUSTOMER).andExpect(status().isOk());
	}
}
