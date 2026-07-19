package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * Đơn đổi trả của một hóa đơn. Một hóa đơn có thể có nhiều đơn đổi trả (từ V3).
 * <p>
 * Vòng đời: {@link ReturnStatus#PENDING} → {@link ReturnStatus#APPROVED} (nhập kho hàng nguyên vẹn,
 * xuất kho hàng đổi, cộng/trừ điểm, mở khoản chờ hoàn tiền) hoặc {@link ReturnStatus#REJECTED}.
 * Khoản hoàn tiền: {@link RefundStatus#PENDING} → {@link RefundStatus#REFUNDED} khi kế toán chuyển khoản.
 */
@Entity
@Table(name = "ReturnOrder")
public class ReturnOrder {

	@Id
	@Column(name = "returnOrderID")
	private String returnOrderId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "orderID")
	private Bill bill;

	/** Nhân viên lập đơn. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	/** Cửa hàng lập đơn (đơn trước giai đoạn 7: cửa hàng của người lập lúc cập nhật). */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	/** Ca thu ngân thu tiền khách trả thêm ({@code null} khi không có tiền thu). */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cashSessionID")
	private CashSession cashSession;

	@Column(name = "orderDate")
	private LocalDateTime createdAt;

	@Convert(converter = ReturnStatusConverter.class)
	@Column(name = "status")
	private ReturnStatus status;

	/** Cột bit cũ: true = trả hàng (hoàn tiền), false = đổi hàng. */
	@Column(name = "type", nullable = false)
	private boolean refundType;

	@Column(name = "reason")
	private String reason;

	/** Số tiền cửa hàng phải hoàn cho khách. */
	@Column(name = "refund", nullable = false)
	private double refund;

	/** {@code null} ở đơn của hệ thống cũ. */
	@Column(name = "returnValue")
	private Double returnValue;

	@Column(name = "exchangeValue")
	private Double exchangeValue;

	/** Số tiền khách phải trả thêm khi đổi sang hàng đắt hơn. */
	@Column(name = "amountDue", nullable = false)
	private double amountDue;

	@Column(name = "amountDueAtm")
	private Boolean amountDueAtm;

	@Column(name = "bankName")
	private String bankName;

	@Column(name = "bankAccountNumber")
	private String bankAccountNumber;

	@Column(name = "bankAccountHolder")
	private String bankAccountHolder;

	@Convert(converter = RefundStatusConverter.class)
	@Column(name = "refundStatus", nullable = false)
	private RefundStatus refundStatus;

	@Column(name = "refundDueAt")
	private LocalDateTime refundDueAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "refundedBy")
	private Employee refundedBy;

	@Column(name = "refundedAt")
	private LocalDateTime refundedAt;

	@Column(name = "refundReference")
	private String refundReference;

	/** Người xác nhận hoặc từ chối đơn. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "decidedBy")
	private Employee decidedBy;

	@Column(name = "decidedAt")
	private LocalDateTime decidedAt;

	@Column(name = "pointsChange", nullable = false)
	private int pointsChange;

	@OneToMany(mappedBy = "returnOrder", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id.productId")
	private List<ReturnOrderDetail> details = new ArrayList<>();

	@OneToMany(mappedBy = "returnOrder", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id.productId")
	private List<ReturnExchangeItem> exchangeItems = new ArrayList<>();

	protected ReturnOrder() {
	}

	public static ReturnOrder pending(String returnOrderId, Bill bill, Employee employee, Store store,
			LocalDateTime createdAt, ReturnType type, String reason, double returnValue, double exchangeValue,
			double refund, double amountDue) {
		ReturnOrder order = new ReturnOrder();
		order.returnOrderId = returnOrderId;
		order.bill = bill;
		order.employee = employee;
		order.store = store;
		order.createdAt = createdAt;
		order.status = ReturnStatus.PENDING;
		order.refundType = type.legacyBit();
		order.reason = reason;
		order.returnValue = returnValue;
		order.exchangeValue = exchangeValue;
		order.refund = refund;
		order.amountDue = amountDue;
		order.refundStatus = RefundStatus.NONE;
		return order;
	}

	public void setBankAccount(String bankName, String accountNumber, String accountHolder) {
		this.bankName = bankName;
		this.bankAccountNumber = accountNumber;
		this.bankAccountHolder = accountHolder;
	}

	public void addDetail(Product product, int quantity, int restockQuantity, double amount) {
		details.add(new ReturnOrderDetail(this, product, quantity, restockQuantity, amount));
	}

	public void addExchangeItem(Product product, int quantity, double unitPrice, double unitDiscount,
			double lineTotal) {
		exchangeItems.add(new ReturnExchangeItem(this, product, quantity, unitPrice, unitDiscount, lineTotal));
	}

	/**
	 * Ghi nhận việc xác nhận đơn. Kho và điểm do tầng nghiệp vụ cập nhật trong cùng transaction.
	 *
	 * @param paymentMethod cách khách trả phần chênh lệch ({@code null} nếu không có)
	 * @param refundDueAt   hạn chót chuyển khoản hoàn tiền ({@code null} nếu không phải hoàn)
	 */
	public void approve(Employee decidedBy, LocalDateTime decidedAt, PaymentMethod paymentMethod,
			CashSession cashSession, int pointsChange, LocalDateTime refundDueAt) {
		this.status = ReturnStatus.APPROVED;
		this.cashSession = cashSession;
		this.decidedBy = decidedBy;
		this.decidedAt = decidedAt;
		this.amountDueAtm = paymentMethod == null ? null : paymentMethod == PaymentMethod.ATM;
		this.pointsChange = pointsChange;
		if (refund > 0) {
			this.refundStatus = RefundStatus.PENDING;
			this.refundDueAt = refundDueAt;
		}
	}

	public void reject(Employee decidedBy, LocalDateTime decidedAt) {
		this.status = ReturnStatus.REJECTED;
		this.decidedBy = decidedBy;
		this.decidedAt = decidedAt;
	}

	public void markRefunded(Employee refundedBy, LocalDateTime refundedAt, String reference) {
		this.refundStatus = RefundStatus.REFUNDED;
		this.refundedBy = refundedBy;
		this.refundedAt = refundedAt;
		this.refundReference = reference;
	}

	/** Đơn lập từ hệ thống cũ (trước V3): không có chi tiết giá trị, chỉ có số tiền hoàn. */
	public boolean isLegacy() {
		return returnValue == null;
	}

	public String getReturnOrderId() {
		return returnOrderId;
	}

	public Bill getBill() {
		return bill;
	}

	/** Cửa hàng lập đơn; đơn thiếu thông tin thì là cửa hàng hiện tại của người lập ({@code null} nếu không có). */
	public Store getStore() {
		return store != null ? store : employee == null ? null : employee.getStore();
	}

	public CashSession getCashSession() {
		return cashSession;
	}

	public Employee getEmployee() {
		return employee;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public ReturnStatus getStatus() {
		return status;
	}

	public ReturnType getType() {
		return ReturnType.fromLegacyBit(refundType);
	}

	public String getReason() {
		return reason;
	}

	public double getRefund() {
		return refund;
	}

	public double getReturnValue() {
		return returnValue == null ? 0 : returnValue;
	}

	public double getExchangeValue() {
		return exchangeValue == null ? 0 : exchangeValue;
	}

	public double getAmountDue() {
		return amountDue;
	}

	public PaymentMethod getAmountDuePaymentMethod() {
		return amountDueAtm == null ? null : amountDueAtm ? PaymentMethod.ATM : PaymentMethod.CASH;
	}

	public boolean hasBankAccount() {
		return bankAccountNumber != null && !bankAccountNumber.isBlank();
	}

	public String getBankName() {
		return bankName;
	}

	public String getBankAccountNumber() {
		return bankAccountNumber;
	}

	public String getBankAccountHolder() {
		return bankAccountHolder;
	}

	public RefundStatus getRefundStatus() {
		return refundStatus;
	}

	public LocalDateTime getRefundDueAt() {
		return refundDueAt;
	}

	public Employee getRefundedBy() {
		return refundedBy;
	}

	public LocalDateTime getRefundedAt() {
		return refundedAt;
	}

	public String getRefundReference() {
		return refundReference;
	}

	public Employee getDecidedBy() {
		return decidedBy;
	}

	public LocalDateTime getDecidedAt() {
		return decidedAt;
	}

	public int getPointsChange() {
		return pointsChange;
	}

	public List<ReturnOrderDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}

	public List<ReturnExchangeItem> getExchangeItems() {
		return Collections.unmodifiableList(exchangeItems);
	}
}
