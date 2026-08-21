package com.omegabook.fx.screens.orders;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.view.Choice;

/**
 * Câu chữ và màu của các màn hình Đơn bán, Đổi trả, Hoàn tiền (không phụ thuộc giao diện, kiểm thử được). Câu chữ giữ
 * như bản Swing ({@code OrderManagement_GUI}, {@code ReturnOrderManagemant_GUI}, {@code CreateReturnOrder_GUI},
 * {@code RefundManagement_GUI}).
 */
public final class OrderText {

	/** Khoảng số tiền khách trả để lọc hoá đơn: {@code min} ≤ tiền < {@code max}, đầu {@code null} là không giới hạn. */
	public record PriceRange(Double min, Double max) {
	}

	/** Số tiền nổi bật của một đơn đổi trả: hoàn cho khách, khách trả thêm hoặc không phát sinh tiền. */
	public record Headline(String label, double amount, Tone tone, String caption) {
	}

	private OrderText() {
	}

	/** Các khoảng tiền lọc hoá đơn của bản Swing. */
	public static List<Choice<PriceRange>> priceRanges() {
		return List.of(Choice.all("Tất cả"), new Choice<>("Dưới 100.000đ", new PriceRange(null, 100_000.0)),
				new Choice<>("Từ 100.000đ đến dưới 500.000đ", new PriceRange(100_000.0, 500_000.0)),
				new Choice<>("Từ 500.000đ đến dưới 1.000.000đ", new PriceRange(500_000.0, 1_000_000.0)),
				new Choice<>("Từ 1.000.000đ", new PriceRange(1_000_000.0, null)));
	}

	// ---------------------------------------------------------------- hoá đơn

	/** Mã voucher kèm tiền giảm, "Không" nếu hoá đơn không dùng voucher. */
	public static String voucherText(String code, double discount) {
		if (code == null && discount <= 0) {
			return "Không";
		}
		return (code == null ? "" : code + " ") + "(-" + Formats.money(discount) + ")";
	}

	/** Khuyến mãi hoá đơn kèm tiền giảm, "Không" nếu không có. */
	public static String promotionText(BillDto bill) {
		return bill.promotion() == null || bill.promotion().promotion() == null ? "Không"
				: bill.promotion().promotion().name() + " (-" + Formats.money(bill.orderDiscount()) + ")";
	}

	/** Ghi chú khuyến mãi của một dòng hoá đơn, rỗng nếu không có. */
	public static String lineNote(BillLineDto line) {
		return line.promotionName() == null ? ""
				: line.promotionName() + (line.returnable() ? "" : " - không đổi trả");
	}

	/** "Tên - số điện thoại" của khách. */
	public static String customer(CustomerDto customer) {
		if (customer == null) {
			return "";
		}
		return customer.name() + (customer.phoneNumber() == null || customer.phoneNumber().isBlank() ? ""
				: " - " + customer.phoneNumber());
	}

	public static String points(int points) {
		return points > 0 ? "+" + Formats.number(points) : points < 0 ? "−" + Formats.number(-points) : "0";
	}

	// ---------------------------------------------------------------- đơn đổi trả

	public static Tone statusTone(ReturnStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case PENDING -> Tone.WARNING;
		case APPROVED -> Tone.SUCCESS;
		case REJECTED -> Tone.DANGER;
		};
	}

	public static Tone typeTone(ReturnType type) {
		return type == ReturnType.EXCHANGE ? Tone.ACCENT : Tone.INFO;
	}

	public static Tone refundTone(RefundStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case PENDING -> Tone.WARNING;
		case REFUNDED -> Tone.SUCCESS;
		case NONE -> Tone.NEUTRAL;
		};
	}

	/** Cột "Hoàn tiền" của danh sách: rỗng khi đơn không có khoản hoàn. */
	public static String refundListText(RefundStatus status) {
		return status == null || status == RefundStatus.NONE ? "" : status.displayName();
	}

	/** Trạng thái hoàn tiền trong chi tiết đơn. */
	public static String refundDetail(ReturnOrderDto order) {
		RefundStatus status = order.refundStatus() == null ? RefundStatus.NONE : order.refundStatus();
		return switch (status) {
		case PENDING -> "Chờ kế toán chuyển khoản, hạn " + Formats.dateTime(order.refundDueAt());
		case REFUNDED -> "Đã chuyển khoản " + Formats.dateTime(order.refundedAt()) + " ("
				+ Formats.text(order.refundedByName()) + ", mã " + Formats.text(order.refundReference()) + ")";
		case NONE -> order.refund() > 0 ? "Mở khi đơn được xác nhận" : "Không";
		};
	}

	/** Ai xử lí đơn, lúc nào. */
	public static String decidedText(ReturnOrderDto order) {
		return order.decidedByName() == null ? "Chưa xử lí"
				: order.status().displayName() + " bởi " + order.decidedByName() + " lúc "
						+ Formats.dateTime(order.decidedAt());
	}

	/** Một dòng tóm tắt tiền như bản Swing: "Trả … / Đổi … → hoàn …", "→ khách trả thêm … (Tiền mặt)". */
	public static String moneySummary(ReturnOrderDto order) {
		StringBuilder money = new StringBuilder();
		if (order.legacy()) {
			return money.append("Hoàn ").append(Formats.money(order.refund())).append(" (đơn hệ thống cũ)")
					.toString();
		}
		money.append("Trả ").append(Formats.money(order.returnValue()));
		if (order.type() == ReturnType.EXCHANGE) {
			money.append(" / Đổi ").append(Formats.money(order.exchangeValue()));
		}
		if (order.refund() > 0) {
			money.append(" → hoàn ").append(Formats.money(order.refund()));
		}
		if (order.amountDue() > 0) {
			money.append(" → khách trả thêm ").append(Formats.money(order.amountDue()));
			if (order.amountDuePaymentMethod() != null) {
				money.append(" (").append(order.amountDuePaymentMethod().displayName()).append(")");
			}
		}
		return money.toString();
	}

	/** Số tiền nổi bật: hoàn cho khách (xanh), khách trả thêm (cam) hoặc không phát sinh tiền. */
	public static Headline headline(double refund, double amountDue) {
		if (refund > 0) {
			return new Headline("Hoàn cho khách", refund, Tone.SUCCESS,
					"Chuyển khoản: kế toán xử lí trong 7 ngày sau khi đơn được xác nhận");
		}
		if (amountDue > 0) {
			return new Headline("Khách trả thêm", amountDue, Tone.WARNING,
					"Thu tại quầy khi xác nhận đơn (tiền mặt hoặc ATM)");
		}
		return new Headline("Không phát sinh tiền", 0, Tone.ACCENT, "Giá trị hàng trả bằng giá trị hàng đổi");
	}

	/** Số tiền nổi bật của đơn đã lập (có thêm cách khách trả phần chênh lệch nếu đã xác nhận). */
	public static Headline headline(ReturnOrderDto order) {
		if (order.legacy()) {
			return new Headline("Hoàn cho khách", order.refund(), Tone.SUCCESS, "Đơn hệ thống cũ");
		}
		Headline headline = headline(order.refund(), order.amountDue());
		if (order.amountDue() > 0 && order.amountDuePaymentMethod() != null) {
			return new Headline(headline.label(), headline.amount(), headline.tone(),
					"Đã thu: " + order.amountDuePaymentMethod().displayName());
		}
		return headline;
	}

	/** Các việc sẽ xảy ra khi xác nhận đơn (hiện trong hộp thoại xác nhận). */
	public static List<String> approvalEffects(ReturnOrderDto order, PaymentMethod method) {
		List<String> effects = new ArrayList<>();
		int restock = order.lines().stream().mapToInt(ReturnLineDto::restockQuantity).sum();
		effects.add("Nhập lại kho " + restock + " sản phẩm còn nguyên vẹn");
		if (!order.exchangeItems().isEmpty()) {
			int given = order.exchangeItems().stream().mapToInt(ExchangeLineDto::quantity).sum();
			effects.add("Xuất kho " + given + " sản phẩm giao cho khách");
		}
		if (order.amountDue() > 0) {
			effects.add("Thu thêm " + Formats.money(order.amountDue())
					+ (method == null ? "" : " (" + method.displayName() + ")"));
		}
		if (order.refund() > 0) {
			effects.add("Chuyển " + Formats.money(order.refund())
					+ " cho kế toán hoàn tiền (không chi tiền mặt tại quầy)");
		}
		return effects;
	}

	/** Câu báo sau khi lập đơn (như hộp thoại của bản Swing). */
	public static String createdMessage(ReturnOrderDto created) {
		StringBuilder message = new StringBuilder("Đã tạo đơn ").append(created.returnOrderId())
				.append(", đang chờ xác nhận.");
		if (created.refund() > 0) {
			message.append("\nKhách được hoàn ").append(Formats.money(created.refund()))
					.append(" qua chuyển khoản (kế toán xử lí trong 7 ngày sau khi đơn được xác nhận).");
		}
		if (created.amountDue() > 0) {
			message.append("\nKhách cần trả thêm ").append(Formats.money(created.amountDue()))
					.append(" khi xác nhận đơn.");
		}
		message.append("\nXác nhận đơn tại \"Quản lí đơn đổi trả\".");
		return message.toString();
	}

	public static String bank(BankAccount bank) {
		return bank == null ? "" : bank.accountHolder() + " - " + bank.accountNumber() + " - " + bank.bankName();
	}

	// ---------------------------------------------------------------- hoàn tiền

	/** Dòng tóm tắt của danh sách hoàn tiền. */
	public static String refundSummary(RefundStatus status, long total, long overdueInPage) {
		return status == RefundStatus.REFUNDED ? Formats.number(total) + " khoản đã hoàn"
				: Formats.number(total) + " khoản chờ hoàn"
						+ (overdueInPage > 0 ? ", " + Formats.number(overdueInPage) + " khoản quá hạn trong trang" : "");
	}

	/** Câu hỏi khi ghi nhận đã chuyển khoản. */
	public static String completePrompt(RefundDto refund) {
		BankAccount bank = refund.bankAccount();
		return "Đã chuyển " + Formats.money(refund.amount()) + " cho khách " + refund.customerName()
				+ (bank == null ? "" : "\n(" + bank(bank) + ")") + "?";
	}
}
