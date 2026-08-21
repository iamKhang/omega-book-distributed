package com.omegabook.fx.screens.orders;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

/** Dữ liệu mẫu cho test Đơn bán, Đổi trả, Hoàn tiền. */
public final class OrdersData {

	public static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 30);
	/** Tiền hoàn của một sản phẩm theo mã (máy chủ giả dùng để tính tiền). */
	public static final Map<String, Double> UNIT_REFUND = Map.of("SP001", 80_000.0, "SP002", 18_000.0, "SP003",
			50_000.0);
	/** Giá bán hiện tại của hàng đổi. */
	public static final Map<String, Double> PRICE = Map.of("SP001", 86_000.0, "SP002", 18_000.0, "SP009",
			120_000.0, "SP010", 30_000.0);

	private OrdersData() {
	}

	public static CustomerDto customer() {
		return new CustomerDto("KH0001", "Trần Thị Bình", "0901234567", 1500, CustomerRank.SILVER, false,
				Gender.FEMALE, LocalDate.of(1995, 5, 20), "Quận 1");
	}

	public static List<BillSummaryDto> bills(int count) {
		List<BillSummaryDto> list = new ArrayList<>();
		for (int i = 1; i <= count; i++) {
			list.add(new BillSummaryDto(String.format("HD%04d", i), NOW.minusHours(i), "NV0001", "Nguyễn Văn An",
					"KH0001", "Trần Thị Bình", "0901234567", 200_000 + i, 190_000 + i,
					i % 2 == 0 ? PaymentMethod.ATM : PaymentMethod.CASH, i % 5 == 0 ? 1 : 0, null, 0));
		}
		return list;
	}

	public static BillDto bill(String id) {
		return new BillDto(id, NOW, "NV0001", "Nguyễn Văn An", "Omega Quận 1", "12 Nguyễn Văn Bảo", customer(),
				List.of(new BillLineDto("SP001", "Sách A", 2, 86_000, 5, 6_000, 160_000, null, true),
						new BillLineDto("SP002", "Bút bi", 2, 20_000, 10, 4_000, 32_000, "Giảm 20% bút", false)),
				192_000, null, 0, 182_000, PaymentMethod.CASH, 200_000, 18_000, 1820, "VC-ABCD-EFGH", 10_000);
	}

	public static ReturnableBillDto returnable(String id, boolean returnable) {
		return new ReturnableBillDto(id, NOW, customer(), 192_000, 182_000, NOW.toLocalDate().plusDays(6),
				returnable, returnable ? null : "Hóa đơn đã quá hạn đổi trả (hạn cuối 16/12/2026)",
				List.of(new ReturnableLineDto("SP001", "Sách A", 3, 0, 3, 86_000, 80_000, null, false),
						new ReturnableLineDto("SP002", "Bút bi", 2, 0, 2, 20_000, 18_000, "Giảm 20% bút", true),
						new ReturnableLineDto("SP003", "Sổ tay", 1, 1, 0, 50_000, 50_000, null, false)));
	}

	/** Tính tiền như server (đơn giản): hoàn theo {@link #UNIT_REFUND}, hàng đổi theo {@link #PRICE}. */
	public static ReturnQuoteDto quote(ReturnQuoteRequest request) {
		List<ReturnLineDto> lines = new ArrayList<>();
		double returnValue = 0;
		for (ReturnLineRequest line : request.lines()) {
			double amount = UNIT_REFUND.getOrDefault(line.productId(), 0.0) * line.quantity();
			returnValue += amount;
			lines.add(new ReturnLineDto(line.productId(), "Tên " + line.productId(), line.quantity(),
					line.restockQuantity(), amount));
		}
		List<ExchangeLineDto> items = new ArrayList<>();
		double exchangeValue = 0;
		for (CartItem item : request.exchangeItems() == null ? List.<CartItem>of() : request.exchangeItems()) {
			double price = PRICE.getOrDefault(item.productId(), 10_000.0);
			exchangeValue += price * item.quantity();
			items.add(new ExchangeLineDto(item.productId(), "Hàng " + item.productId(), item.quantity(), price, 0,
					price * item.quantity()));
		}
		return new ReturnQuoteDto(lines, items, returnValue, exchangeValue, Math.max(0, returnValue - exchangeValue),
				Math.max(0, exchangeValue - returnValue));
	}

	public static ReturnOrderDto returnOrder(String id, ReturnType type, ReturnStatus status, double refund,
			double amountDue, boolean legacy) {
		List<ExchangeLineDto> exchange = type == ReturnType.EXCHANGE
				? List.of(new ExchangeLineDto("SP009", "Sách đắt", 1, 120_000, 0, 120_000))
				: List.of();
		boolean decided = status != ReturnStatus.PENDING;
		RefundStatus refundStatus = refund > 0 && status == ReturnStatus.APPROVED ? RefundStatus.PENDING
				: RefundStatus.NONE;
		return new ReturnOrderDto(id, "HD0001", NOW, "NV0001", "Nguyễn Văn An", customer(), type, status,
				"Sách bị rách bìa", List.of(new ReturnLineDto("SP001", "Sách A", 2, 1, 160_000)), exchange,
				160_000, type == ReturnType.EXCHANGE ? 120_000 : 0, refund, amountDue,
				decided && amountDue > 0 ? PaymentMethod.ATM : null,
				refund > 0 ? new BankAccount("Vietcombank", "0123456789", "TRAN THI BINH") : null, refundStatus,
				refundStatus == RefundStatus.PENDING ? NOW.plusDays(7) : null, decided ? "NV0002" : null,
				decided ? "Lê Quản Lý" : null, decided ? NOW.plusHours(1) : null, null, null, null, null,
				decided && status == ReturnStatus.APPROVED ? -1600 : 0, legacy);
	}

	public static ReturnOrderSummaryDto summary(ReturnOrderDto order) {
		return new ReturnOrderSummaryDto(order.returnOrderId(), order.orderId(), order.createdAt(), order.type(),
				order.status(), order.customer().name(), order.employeeName(), order.refund(), order.amountDue(),
				order.refundStatus());
	}

	public static RefundDto refund(String id, boolean overdue, RefundStatus status) {
		boolean done = status == RefundStatus.REFUNDED;
		return new RefundDto(id, "HD0001", "Trần Thị Bình", "0901234567", 160_000,
				new BankAccount("Vietcombank", "0123456789", "TRAN THI BINH"), NOW.minusDays(overdue ? 9 : 1),
				NOW.plusDays(overdue ? -2 : 6), overdue && !done, status, done ? NOW : null,
				done ? "Phạm Kế Toán" : null, done ? "FT2612" : null);
	}
}
