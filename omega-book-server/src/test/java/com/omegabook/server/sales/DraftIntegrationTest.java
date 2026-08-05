package com.omegabook.server.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.server.support.IntegrationTest;

class DraftIntegrationTest extends IntegrationTest {

	private String manager;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
	}

	private DraftDto createDraft(String token, String customerId, CartItem... items) throws Exception {
		return read(postJson(token, "/api/sales/drafts", new DraftRequest(customerId, List.of(items)))
				.andExpect(status().isCreated()).andReturn(), DraftDto.class);
	}

	@Test
	void draftIsStoredAsUnpaidBillWithoutDiscounts() throws Exception {
		DraftDto draft = createDraft(manager, SILVER_CUSTOMER, new CartItem("SP11020001", 2));

		assertThat(draft.lines()).singleElement().satisfies(line -> assertThat(line.quantity()).isEqualTo(2));
		assertThat(row("select status, promotionID, subTotal, totalDue from Bill where orderID = ?", draft.orderId()))
				.containsEntry("status", false).containsEntry("promotionID", null)
				.containsEntry("subTotal", 200_000.0).containsEntry("totalDue", 200_000.0);
		assertThat(row("select seasonalDiscount, lineTotal from OrderDetail where orderID = ?", draft.orderId()))
				.containsEntry("seasonalDiscount", 0.0).containsEntry("lineTotal", 200_000.0);
		// Lưu tạm không trừ kho, không cộng điểm.
		assertThat(inventoryOf("SP11020001")).isEqualTo(10);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1_500);
	}

	@Test
	void draftsAreSharedWithinStoreOnly() throws Exception {
		DraftDto draft = createDraft(manager, DEFAULT_CUSTOMER, new CartItem("SP21010001", 1));
		String colleague = login(STAFF);
		String otherStore = login(OTHER_STORE_STAFF);

		getWith(colleague, "/api/sales/drafts").andExpect(status().isOk())
				.andExpect(jsonPath("$[0].orderId").value(draft.orderId()))
				.andExpect(jsonPath("$[0].employeeId").value(MANAGER)).andExpect(jsonPath("$[0].itemCount").value(1));
		getWith(colleague, "/api/sales/drafts/" + draft.orderId()).andExpect(status().isOk());

		getWith(otherStore, "/api/sales/drafts").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
		getWith(otherStore, "/api/sales/drafts/" + draft.orderId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));
		deleteWith(otherStore, "/api/sales/drafts/" + draft.orderId()).andExpect(status().isNotFound());
	}

	@Test
	void draftLimitIsPerEmployee() throws Exception {
		for (int i = 0; i < 5; i++) {
			createDraft(manager, DEFAULT_CUSTOMER, new CartItem("SP21010001", 1));
		}
		postJson(manager, "/api/sales/drafts", new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem("SP21010001", 1))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DRAFT_LIMIT_REACHED"));

		// Đồng nghiệp vẫn lưu tạm được (hệ thống cũ giới hạn chung 5 đơn cho cả hệ thống).
		createDraft(login(STAFF), DEFAULT_CUSTOMER, new CartItem("SP21010001", 1));
	}

	@Test
	void checkoutFromDraftRemovesDraftAndCannotBeRepeated() throws Exception {
		DraftDto draft = createDraft(manager, SILVER_CUSTOMER, new CartItem("SP11020001", 1));
		CheckoutRequest checkout = new CheckoutRequest(SILVER_CUSTOMER, List.of(new CartItem("SP11020001", 1)), null,
				PaymentMethod.ATM, null, draft.orderId());

		postJson(manager, "/api/sales/checkout", checkout).andExpect(status().isCreated())
				// Khuyến mãi được tính lại lúc thanh toán: 100.000 - 15.000 - 20.000
				.andExpect(jsonPath("$.totalDue").value(65_000.0));

		// Đơn tạm bị xóa trong cùng giao dịch (mã hóa đơn mới có thể dùng lại mã của đơn tạm).
		assertThat(jdbc.queryForObject("select count(*) from Bill where status = false", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("select count(*) from Bill where status = true", Integer.class)).isEqualTo(1);

		postJson(manager, "/api/sales/checkout", checkout).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));
		assertThat(inventoryOf("SP11020001")).isEqualTo(9);
	}

	@Test
	void updateReplacesDraftContent() throws Exception {
		DraftDto draft = createDraft(manager, DEFAULT_CUSTOMER, new CartItem("SP11020001", 1));

		DraftDto updated = read(putJson(manager, "/api/sales/drafts/" + draft.orderId(),
				new DraftRequest(SILVER_CUSTOMER, List.of(new CartItem("SP21010001", 4), new CartItem("SP11020001", 2))))
				.andExpect(status().isOk()).andReturn(), DraftDto.class);

		assertThat(updated.orderId()).isEqualTo(draft.orderId());
		assertThat(updated.customer().customerId()).isEqualTo(SILVER_CUSTOMER);
		assertThat(updated.lines()).extracting(l -> l.productId() + "x" + l.quantity())
				.containsExactlyInAnyOrder("SP21010001x4", "SP11020001x2");
		assertThat(row("select subTotal from Bill where orderID = ?", draft.orderId())).containsEntry("subTotal",
				280_000.0);
	}

	@Test
	void deleteMineOnlyDeletesOwnDrafts() throws Exception {
		String colleague = login(STAFF);
		createDraft(manager, DEFAULT_CUSTOMER, new CartItem("SP21010001", 1));
		createDraft(manager, DEFAULT_CUSTOMER, new CartItem("SP21010001", 2));
		DraftDto colleagueDraft = createDraft(colleague, DEFAULT_CUSTOMER, new CartItem("SP21010001", 3));

		deleteWith(manager, "/api/sales/drafts/mine").andExpect(status().isOk())
				.andExpect(jsonPath("$.deleted").value(2));

		assertThat(jdbc.queryForList("select orderID from Bill", String.class))
				.containsExactly(colleagueDraft.orderId());
	}
}
