package com.omegabook.server.report;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Dữ liệu chứng từ của một kỳ, đã tính sẵn tiền khách thực trả từng dòng và giá vốn. Mọi báo cáo gom từ đây nên cùng
 * một cách tính.
 */
record ReportFacts(List<BillFact> bills, List<ReturnFact> returns) {

	/** Thuế GTGT trong một số tiền đã gồm thuế; không rõ thuế suất ({@code null}) thì không tách được, coi như 0. */
	static double vatOf(double amount, Double rate) {
		return rate == null || rate <= 0 ? 0 : amount * rate / (100 + rate);
	}

	/**
	 * Một dòng hoá đơn.
	 *
	 * @param productId       {@code null} với phần không gắn sản phẩm: hoá đơn cũ không còn dòng (cả hoá đơn là một
	 *                        dòng), hoặc phần chênh giữa tiền khách trả và tổng các dòng còn lại
	 * @param grossAmount     giá niêm yết × số lượng
	 * @param productDiscount giảm giá sản phẩm của cả dòng
	 * @param lineTotal       thành tiền sau giảm giá sản phẩm
	 * @param net             tiền khách thực trả (đã chia giảm giá hoá đơn và trừ phần voucher), gồm VAT
	 * @param vatRate         thuế suất (%); {@code null} khi không rõ (phần không gắn sản phẩm, dữ liệu cũ thiếu)
	 * @param cost            giá vốn lúc bán; {@code null} khi không có (trước khi có thẻ kho, sản phẩm chưa nhập)
	 * @param promotionId     khuyến mãi sản phẩm của dòng
	 * @param voucherDiscount phần voucher của dòng (giai đoạn 10; 0 nếu hoá đơn không dùng voucher)
	 */
	record SaleLine(String productId, int quantity, double grossAmount, double productDiscount, double lineTotal,
			double net, Double vatRate, Double cost, String promotionId, double voucherDiscount) {

		/** Phần khuyến mãi hoá đơn của dòng (không gồm voucher). */
		double orderDiscount() {
			return lineTotal - net - voucherDiscount;
		}

		double vat() {
			return vatOf(net, vatRate);
		}
	}

	/**
	 * Một hoá đơn đã thanh toán.
	 *
	 * @param storeId         {@code null} với hoá đơn cũ không rõ cửa hàng
	 * @param promotionId     khuyến mãi hoá đơn
	 * @param voucherDiscount tiền voucher giảm (0 nếu không dùng)
	 * @param voucherBatchId  đợt của mã voucher đã dùng, {@code null} nếu không dùng
	 * @param voucherLive     lần dùng mã còn hiệu lực (chưa bị huỷ do khách trả toàn bộ hoá đơn và mã được khôi phục)
	 */
	record BillFact(String orderId, String storeId, LocalDateTime at, String employeeId, String customerId,
			PaymentMethod paymentMethod, double totalDue, String promotionId, List<SaleLine> lines,
			double voucherDiscount, String voucherBatchId, boolean voucherLive) {

		/** Không trả tiền mặt (ATM, PayOS, MoMo). */
		boolean atm() {
			return !paymentMethod.isCash();
		}

		/** Giảm giá hoá đơn (khuyến mãi hoá đơn, không gồm voucher). */
		double orderDiscount() {
			return lines.stream().mapToDouble(SaleLine::orderDiscount).sum();
		}

		boolean hasVoucher() {
			return voucherBatchId != null;
		}

		boolean costed() {
			return lines.stream().allMatch(line -> line.cost() != null);
		}
	}

	/**
	 * Một dòng của đơn đổi trả: hàng khách trả lại hoặc hàng giao khi đổi.
	 *
	 * @param exchange {@code true}: hàng giao cho khách (cộng doanh thu); {@code false}: hàng trả lại (trừ doanh thu)
	 * @param amount   giá trị gồm VAT (số dương)
	 * @param cost     giá vốn (số dương); hàng trả lấy đúng giá vốn lúc bán; {@code null} khi không có
	 */
	record ReturnLine(String productId, int quantity, double amount, Double vatRate, Double cost, boolean exchange) {

		int sign() {
			return exchange ? 1 : -1;
		}

		double vat() {
			return vatOf(amount, vatRate);
		}
	}

	/**
	 * Một đơn đổi trả đã duyệt, tính vào ngày duyệt ở cửa hàng lập đơn.
	 *
	 * @param employeeId   người lập đơn
	 * @param sellerId     người bán hoá đơn gốc
	 * @param customerId   khách của hoá đơn gốc
	 * @param amountDue    tiền khách trả thêm khi đổi
	 * @param amountDueAtm khách trả thêm bằng ATM
	 */
	record ReturnFact(String returnOrderId, String orderId, String storeId, LocalDateTime at, String employeeId,
			String sellerId, String customerId, double amountDue, boolean amountDueAtm, List<ReturnLine> lines) {

		boolean costed() {
			return lines.stream().allMatch(line -> line.cost() != null);
		}
	}

	/** Thông tin khách để thống kê khách hàng. */
	record CustomerInfo(String customerId, String name, String phone, int score, boolean male, LocalDate dateOfBirth,
			LocalDateTime firstPurchaseAt) {
	}

	record ProductInfo(String productId, String name, ProductKind kind, BookCategory bookCategory,
			StationeryType stationeryType, String publisher, String brandName, double costPrice) {
	}

	record PromotionInfo(String promotionId, String name, PromotionKind kind) {
	}

	record EmployeeInfo(String employeeId, String name, String storeName) {
	}
}
