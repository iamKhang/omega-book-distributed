package com.omegabook.fx.screens.orders;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.enums.RefundStatus;

/** Bảng Excel của danh sách hoá đơn và danh sách hoàn tiền (cùng cột như bản Swing). */
public final class OrderExcel {

	private OrderExcel() {
	}

	public static ExcelTable bills(List<BillSummaryDto> list) {
		List<List<Object>> rows = new ArrayList<>();
		for (BillSummaryDto bill : list) {
			rows.add(Arrays.asList(bill.orderId(), bill.orderAt(), bill.employeeId(), bill.employeeName(),
					bill.customerId(), bill.customerName(), bill.customerPhone(), bill.subTotal(), bill.totalDue(),
					bill.paymentMethod() == null ? "" : bill.paymentMethod().displayName(), bill.returnCount(),
					bill.voucherCode() == null ? "" : bill.voucherCode(), bill.voucherDiscount()));
		}
		return new ExcelTable("Danh sách hóa đơn",
				List.of("Mã hóa đơn", "Ngày mua", "Mã nhân viên", "Nhân viên", "Mã khách hàng", "Khách hàng",
						"Số điện thoại", "Tạm tính", "Khách trả", "Hình thức thanh toán", "Số đơn đổi trả", "Voucher",
						"Giảm voucher"),
				rows);
	}

	public static ExcelTable refunds(List<RefundDto> list, RefundStatus status) {
		List<List<Object>> rows = new ArrayList<>();
		for (RefundDto refund : list) {
			BankAccount bank = refund.bankAccount();
			rows.add(Arrays.asList(refund.returnOrderId(), refund.orderId(), refund.customerName(),
					refund.customerPhone(), refund.amount(), bank == null ? null : bank.bankName(),
					bank == null ? null : bank.accountNumber(), bank == null ? null : bank.accountHolder(),
					refund.approvedAt(), refund.dueAt(), refund.overdue() ? "Quá hạn" : "", refund.refundedAt(),
					refund.refundedByName(), refund.reference(),
					com.omegabook.fx.screens.orders.refunds.RefundsView.channel(refund)));
		}
		return new ExcelTable(status == RefundStatus.PENDING ? "Khoản chờ hoàn tiền" : "Khoản đã hoàn tiền",
				List.of("Mã đơn đổi trả", "Mã hóa đơn", "Khách hàng", "Số điện thoại", "Số tiền", "Ngân hàng",
						"Số tài khoản", "Chủ tài khoản", "Xác nhận lúc", "Hạn chót", "Quá hạn", "Hoàn lúc",
						"Người hoàn", "Mã giao dịch", "Hoàn qua"),
				rows);
	}

	public static String refundFileName(RefundStatus status) {
		return status == RefundStatus.REFUNDED ? "DaHoanTien.xlsx" : "ChoHoanTien.xlsx";
	}

	/** "Mã - tên" người xuất file, ghi vào đầu bảng. */
	public static String printedBy() {
		EmployeeDto employee = ClientContext.employee();
		return employee == null ? null : employee.employeeId() + " - " + employee.name();
	}
}
