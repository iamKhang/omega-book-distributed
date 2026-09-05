package com.omegabook.documents;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

class ReturnPdfTest {

	private static final CustomerDto CUSTOMER = new CustomerDto("KH1", "Trương Văn Tâm", "0565970622", 2150,
			CustomerRank.SILVER, false, Gender.MALE, LocalDate.of(1990, 1, 1), "TP HCM");

	@Test
	void writesSlipForApprovedExchangeWithRefundByTransfer() throws Exception {
		ReturnOrderDto order = approvedExchange();

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ReturnPdf.write(order, Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
	}

	@Test
	void writesSlipForLegacyPendingRefund() throws Exception {
		LocalDateTime createdAt = LocalDateTime.of(2025, 1, 1, 9, 0);
		ReturnOrderDto order = new ReturnOrderDto("HDT010120250000", "HD010120250000", createdAt, null, null,
				CUSTOMER, ReturnType.REFUND, ReturnStatus.PENDING, null,
				List.of(new ReturnLineDto("SP1", "Sách", 1, 0, 100_000)), List.of(), 0, 0, 100_000, 0, null, null,
				RefundStatus.NONE, null, null, null, null, null, null, null, null, 0, true);

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ReturnPdf.write(order, Letterhead.DEFAULT, out);

		assertEquals("%PDF", new String(out.toByteArray(), 0, 4, StandardCharsets.US_ASCII));
	}

	static ReturnOrderDto approvedExchange() {
		LocalDateTime now = LocalDateTime.of(2026, 12, 14, 15, 4);
		return new ReturnOrderDto("HDT141220260000", "HD141220260001", now, "NV1", "Trần Thị Bán",
				CUSTOMER, ReturnType.EXCHANGE, ReturnStatus.APPROVED, "Sách bị lỗi in",
				List.of(new ReturnLineDto("SP1", "Sách", 1, 0, 65_000)),
				List.of(new ExchangeLineDto("SP2", "Bút", 1, 20_000, 0, 20_000)), 65_000, 20_000, 45_000, 0, null,
				new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A"), RefundStatus.PENDING, now.plusDays(7),
				"NV2", "Lê Hoàng Khang", now, null, null, null, null, -450, false);
	}
}
