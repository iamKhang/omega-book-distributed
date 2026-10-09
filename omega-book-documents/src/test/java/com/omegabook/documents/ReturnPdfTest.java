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
		PdfContent content = PdfContent.of(out.toByteArray()).isVietnameseA4();
		content.has("OMEGA BOOK", "PHIẾU ĐỔI HÀNG", "Số phiếu: HDT141220260000", "Hóa đơn gốc: HD141220260001",
				"Ngày lập: 14/12/2026 15:04", "Nhân viên lập: Trần Thị Bán", "Khách hàng: Trương Văn Tâm - 0565970622",
				"Lí do: Sách bị lỗi in", "Trạng thái: Đã xác nhận (Lê Hoàng Khang)", "Sản phẩm khách trả", "Nhập kho",
				"Tiền hoàn", "Sản phẩm khách nhận", "Đơn giá", "Thành tiền", "65.000 ₫", "Tiền hàng trả: 65.000 ₫",
				"Tiền hàng đổi: 20.000 ₫", "Tiền hoàn cho khách: 45.000 ₫",
				"Chuyển khoản tới: NGUYEN VAN A - 0123456789 - Vietcombank",
				"Omega Book sẽ chuyển khoản trước 21/12/2026 15:04.", "Điểm tích lũy: -450",
				"Tổng đài góp ý/khiếu nại: 1800 0000");
		assertEquals(List.of(), content.barcodes);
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
		PdfContent.of(out.toByteArray()).isVietnameseA4()
				.has("PHIẾU TRẢ HÀNG", "Số phiếu: HDT010120250000", "Nhân viên lập:", "Tiền hoàn cho khách: 100.000 ₫",
						"chuyển khoản sau khi phiếu được xác nhận")
				.lacks("Tiền hàng trả", "Sản phẩm khách nhận", "Chuyển khoản tới");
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
