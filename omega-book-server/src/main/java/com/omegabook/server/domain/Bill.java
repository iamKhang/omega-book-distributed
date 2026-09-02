package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.omegabook.common.enums.PaymentMethod;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * Hóa đơn. {@code status = false} là đơn lưu tạm, {@code true} là đã thanh toán.
 * <p>
 * Cột {@code accountingVoucherID} (gán khi kết toán) chưa thuộc phạm vi giai đoạn 1
 * nên không ánh xạ; hóa đơn mới để NULL như hệ thống cũ.
 */
@Entity
@Table(name = "Bill")
public class Bill {

	@Id
	@Column(name = "orderID")
	private String orderId;

	@Column(name = "orderAt")
	private LocalDateTime orderAt;

	@Column(name = "status", nullable = false)
	private boolean paid;

	@Column(name = "subTotal", nullable = false)
	private double subTotal;

	@Column(name = "totalDue", nullable = false)
	private double totalDue;

	/** Cột cũ: {@code true} = không phải tiền mặt (ATM, PayOS, MoMo), {@code false} = tiền mặt. */
	@Column(name = "payment", nullable = false)
	private boolean atmPayment;

	/** Hình thức thanh toán (V15). */
	@jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
	@Column(name = "paymentMethod", nullable = false)
	private PaymentMethod paymentMethod = PaymentMethod.CASH;

	@Column(name = "moneyGiven", nullable = false)
	private double moneyGiven;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "promotionID")
	private Promotion promotion;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "customerID")
	private Customer customer;

	/** Cửa hàng lúc bán (hoá đơn trước giai đoạn 7: cửa hàng của nhân viên bán lúc cập nhật). */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	/** Ca thu ngân nhận tiền hoá đơn ({@code null}: đơn tạm, hoá đơn trước giai đoạn 7). */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cashSessionID")
	private CashSession cashSession;

	/**
	 * Mã voucher đã dùng (giai đoạn 10), {@code null} nếu không dùng. Không duy nhất: mã được khôi phục khi khách trả
	 * toàn bộ hoá đơn thì dùng lại được ở hoá đơn khác, hoá đơn cũ vẫn giữ lịch sử.
	 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "voucherCodeID")
	private VoucherCode voucherCode;

	/**
	 * Tiền giảm của voucher (đồng chẵn), tách khỏi khuyến mãi hoá đơn: giảm giá hoá đơn = {@code subTotal − totalDue −
	 * voucherDiscount}. Hoá đơn cũ: 0.
	 */
	@Column(name = "voucherDiscount", nullable = false)
	private double voucherDiscount;

	/** Mã voucher đơn tạm nhớ (dạng chuẩn hoá), chỉ đơn tạm; không giữ chỗ mã. */
	@Column(name = "draftVoucherCode", length = 20)
	private String draftVoucherCode;

	@OneToMany(mappedBy = "bill", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id.productId")
	private List<OrderDetail> details = new ArrayList<>();

	protected Bill() {
	}

	public static Bill paid(String orderId, LocalDateTime orderAt, Employee employee, CashSession cashSession,
			Customer customer, Promotion promotion, double subTotal, double totalDue, PaymentMethod paymentMethod,
			double moneyGiven) {
		Bill bill = new Bill();
		bill.orderId = orderId;
		bill.cashSession = cashSession;
		bill.store = cashSession.getStore();
		bill.orderAt = orderAt;
		bill.paid = true;
		bill.employee = employee;
		bill.customer = customer;
		bill.promotion = promotion;
		bill.subTotal = subTotal;
		bill.totalDue = totalDue;
		bill.paymentMethod = paymentMethod;
		bill.atmPayment = !paymentMethod.isCash();
		bill.moneyGiven = moneyGiven;
		return bill;
	}

	public static Bill draft(String orderId, LocalDateTime createdAt, Employee employee, Customer customer) {
		Bill bill = new Bill();
		bill.orderId = orderId;
		bill.store = employee.getStore();
		bill.orderAt = createdAt;
		bill.paid = false;
		bill.employee = employee;
		bill.customer = customer;
		return bill;
	}

	/** @param promotion khuyến mãi sản phẩm đã áp dụng cho dòng, {@code null} nếu không có */
	public void addDetail(Product product, int quantity, double unitPrice, double vat, double discountAmount,
			double lineTotal, Promotion promotion) {
		details.add(new OrderDetail(this, product, quantity, unitPrice, vat, discountAmount, lineTotal, promotion));
	}

	/**
	 * Ghi voucher đã dùng cho hoá đơn đã thanh toán. Phần tiền của từng dòng ghi bằng
	 * {@link OrderDetail#setVoucherDiscount(double)}.
	 */
	public void applyVoucher(VoucherCode voucherCode, double voucherDiscount) {
		this.voucherCode = voucherCode;
		this.voucherDiscount = voucherDiscount;
	}

	/** Mã voucher đơn tạm nhớ (dạng chuẩn hoá), {@code null} = không có. */
	public void setDraftVoucherCode(String draftVoucherCode) {
		this.draftVoucherCode = draftVoucherCode;
	}

	/** Thay toàn bộ nội dung của đơn lưu tạm. */
	public void replaceDraftContent(Customer customer, Employee employee, LocalDateTime updatedAt) {
		this.customer = customer;
		this.employee = employee;
		this.orderAt = updatedAt;
		this.details.clear();
	}

	/** Tính lại tổng tiền của đơn tạm (đơn tạm không giữ khuyến mãi, voucher chỉ được nhớ mã). */
	public void recalculateDraftTotals() {
		double total = details.stream().mapToDouble(OrderDetail::getLineTotal).sum();
		this.subTotal = total;
		this.totalDue = total;
		this.promotion = null;
		this.voucherCode = null;
		this.voucherDiscount = 0;
		this.moneyGiven = 0;
		this.atmPayment = false;
		this.paymentMethod = PaymentMethod.CASH;
	}

	public String getOrderId() {
		return orderId;
	}

	public LocalDateTime getOrderAt() {
		return orderAt;
	}

	public boolean isPaid() {
		return paid;
	}

	public boolean isDraft() {
		return !paid;
	}

	public double getSubTotal() {
		return subTotal;
	}

	public double getTotalDue() {
		return totalDue;
	}

	public PaymentMethod getPaymentMethod() {
		return paymentMethod != null ? paymentMethod : atmPayment ? PaymentMethod.ATM : PaymentMethod.CASH;
	}

	public double getMoneyGiven() {
		return moneyGiven;
	}

	public Promotion getPromotion() {
		return promotion;
	}

	/** Cửa hàng của hoá đơn; hoá đơn thiếu thông tin thì là cửa hàng hiện tại của nhân viên bán. */
	public Store getStore() {
		return store != null ? store : employee == null ? null : employee.getStore();
	}

	public CashSession getCashSession() {
		return cashSession;
	}

	public Employee getEmployee() {
		return employee;
	}

	public Customer getCustomer() {
		return customer;
	}

	/** Mã voucher đã dùng, {@code null} nếu không dùng. */
	public VoucherCode getVoucherCode() {
		return voucherCode;
	}

	/** Tiền giảm của voucher (0 nếu không dùng, hoá đơn cũ). */
	public double getVoucherDiscount() {
		return voucherDiscount;
	}

	/** Tiền giảm của khuyến mãi hoá đơn (không gồm voucher). */
	public double getOrderDiscount() {
		return Math.max(0, subTotal - totalDue - voucherDiscount);
	}

	/** Mã voucher đơn tạm nhớ (dạng chuẩn hoá), {@code null} nếu không có. */
	public String getDraftVoucherCode() {
		return draftVoucherCode;
	}

	public List<OrderDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}
}
