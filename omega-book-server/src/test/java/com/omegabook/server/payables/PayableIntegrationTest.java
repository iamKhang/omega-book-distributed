package com.omegabook.server.payables;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.enums.SupplierTransactionType;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class PayableIntegrationTest extends IntegrationTest {

	private static final String KIM_DONG = "NCC0001"; // nợ 30 ngày

	@Autowired
	private Clock clock;

	private String manager;
	private String accountant;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		accountant = login(ACCOUNTANT);
	}

	/** Đặt và nhận đủ một dòng hàng; trả về mã phiếu nhập. */
	private String purchase(String productId, int quantity, double unitCost) throws Exception {
		PurchaseOrderDto order = read(postJson(manager, "/api/purchase-orders", new PurchaseOrderRequest(KIM_DONG, null,
				List.of(new PurchaseOrderLineRequest(productId, quantity, unitCost, null))))
				.andExpect(status().isCreated()).andReturn(), PurchaseOrderDto.class);
		postJson(manager, "/api/purchase-orders/" + order.purchaseOrderId() + "/place", Map.of())
				.andExpect(status().isOk());
		return read(postJson(manager, "/api/goods-receipts", new GoodsReceiptRequest(order.purchaseOrderId(), null, null,
				List.of(new ReceiptLineRequest(productId, quantity, 0, null)))).andExpect(status().isCreated())
				.andReturn(), GoodsReceiptDto.class).receiptId();
	}

	private SupplierBalanceDto balance() throws Exception {
		return read(getWith(accountant, "/api/payables/" + KIM_DONG).andExpect(status().isOk()).andReturn(),
				SupplierBalanceDto.class);
	}

	@Test
	void accountantPaysOldestDebtsFirst() throws Exception {
		LocalDate today = LocalDate.now(clock);
		String old = purchase("SP11020001", 10, 70_000); // 700.000
		purchase("SP21010001", 50, 10_000); // 500.000, hạn sau 30 ngày
		// Phiếu nhập đầu tiên đã quá hạn.
		jdbc.update("update SupplierTransaction set createdAt = createdAt - interval '40 days', "
				+ "dueDate = current_date - 10 where referenceID = ?", old);

		SupplierBalanceDto before = balance();
		assertThat(before.balance()).isEqualTo(1_200_000);
		assertThat(before.overdueAmount()).isEqualTo(700_000);
		assertThat(before.nextDueDate()).isEqualTo(today.plusDays(30));
		List<SupplierBalanceDto> outstanding = json.readValue(getWith(manager, "/api/payables?outstandingOnly=true")
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(),
				new TypeReference<List<SupplierBalanceDto>>() {
				});
		assertThat(outstanding).extracting(SupplierBalanceDto::supplierId).containsExactly(KIM_DONG);
		// Tìm theo tên (omega_fold: không phân biệt hoa thường, dấu) hoặc mã bắt đầu bằng.
		for (String q : List.of("kim dong", "KIM ĐỒNG", "ncc0001")) {
			List<SupplierBalanceDto> found = json.readValue(getWith(manager, "/api/payables?q={q}", q)
					.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(),
					new TypeReference<List<SupplierBalanceDto>>() {
					});
			assertThat(found).as(q).extracting(SupplierBalanceDto::supplierId).containsExactly(KIM_DONG);
		}
		getWith(login(STAFF), "/api/payables").andExpect(status().isForbidden());

		postJson(manager, "/api/payables/" + KIM_DONG + "/payments",
				new SupplierPaymentRequest(100_000.0, SupplierPaymentMethod.CASH, null, null))
				.andExpect(status().isForbidden());
		SupplierTransactionDto payment = read(postJson(accountant, "/api/payables/" + KIM_DONG + "/payments",
				new SupplierPaymentRequest(300_000.0, SupplierPaymentMethod.BANK_TRANSFER, "UNC-0001", "Trả đợt 1"))
				.andExpect(status().isCreated()).andReturn(), SupplierTransactionDto.class);
		assertThat(payment.referenceId()).startsWith("PCN");
		assertThat(payment.type()).isEqualTo(SupplierTransactionType.PAYMENT);
		assertThat(payment.amount()).isEqualTo(-300_000);
		assertThat(payment.balanceAfter()).isEqualTo(900_000);
		assertThat(payment.employeeName()).isEqualTo("Võ Kế Toán");

		SupplierBalanceDto after = balance();
		assertThat(after.balance()).isEqualTo(900_000);
		assertThat(after.overdueAmount()).isEqualTo(400_000); // tiền trả trừ vào khoản quá hạn trước

		postJson(accountant, "/api/payables/" + KIM_DONG + "/payments",
				new SupplierPaymentRequest(900_001.0, SupplierPaymentMethod.CASH, null, null))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PAYMENT_EXCEEDS_BALANCE")).andExpect(jsonPath("$.balance").value(900_000.0));
		postJson(accountant, "/api/payables/" + KIM_DONG + "/payments",
				new SupplierPaymentRequest(0.0, SupplierPaymentMethod.CASH, null, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.amount").exists());
		postJson(accountant, "/api/payables/NCC9999/payments",
				new SupplierPaymentRequest(1.0, SupplierPaymentMethod.CASH, null, null)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("SUPPLIER_NOT_FOUND"));

		PageResponse<SupplierTransactionDto> ledger = json.readValue(getWith(accountant,
				"/api/payables/" + KIM_DONG + "/transactions").andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray(), new TypeReference<PageResponse<SupplierTransactionDto>>() {
				});
		assertThat(ledger.totalElements()).isEqualTo(3);
		assertThat(ledger.content()).extracting(SupplierTransactionDto::type).containsExactly(
				SupplierTransactionType.PAYMENT, SupplierTransactionType.PURCHASE, SupplierTransactionType.PURCHASE);
		assertThat(ledger.content()).extracting(SupplierTransactionDto::balanceAfter).containsExactly(900_000.0,
				1_200_000.0, 700_000.0);
		assertThat(ledger.content().get(0).method()).isEqualTo(SupplierPaymentMethod.BANK_TRANSFER);
		assertThat(ledger.content().get(0).paymentReference()).isEqualTo("UNC-0001");

		getWith(accountant, "/api/payables/NCC0002").andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(0.0)).andExpect(jsonPath("$.paymentTermDays").value(45));
	}
}
