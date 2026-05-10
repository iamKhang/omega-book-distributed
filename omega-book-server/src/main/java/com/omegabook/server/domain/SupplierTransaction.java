package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.enums.SupplierTransactionType;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Một phát sinh trên sổ công nợ nhà cung cấp: nhập hàng (+), trả hàng (-), thanh toán (-). Chỉ thêm, không sửa.
 */
@Entity
@Table(name = "SupplierTransaction")
public class SupplierTransaction {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "transactionID")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "supplierID")
	private Supplier supplier;

	@Convert(converter = CodeConverters.SupplierTransactionTypeConverter.class)
	@Column(name = "transactionType", nullable = false)
	private SupplierTransactionType type;

	@Column(name = "referenceID", nullable = false)
	private String referenceId;

	@Column(name = "amount", nullable = false)
	private double amount;

	@Column(name = "dueDate")
	private LocalDate dueDate;

	@Convert(converter = CodeConverters.SupplierPaymentMethodConverter.class)
	@Column(name = "paymentMethod")
	private SupplierPaymentMethod paymentMethod;

	@Column(name = "paymentReference")
	private String paymentReference;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "note")
	private String note;

	protected SupplierTransaction() {
	}

	private SupplierTransaction(Supplier supplier, SupplierTransactionType type, String referenceId, double amount,
			Employee employee, LocalDateTime createdAt) {
		this.supplier = supplier;
		this.type = type;
		this.referenceId = referenceId;
		this.amount = amount;
		this.employee = employee;
		this.createdAt = createdAt;
	}

	public static SupplierTransaction purchase(Supplier supplier, String receiptId, double amount, LocalDate dueDate,
			Employee employee, LocalDateTime now) {
		SupplierTransaction tx = new SupplierTransaction(supplier, SupplierTransactionType.PURCHASE, receiptId, amount,
				employee, now);
		tx.dueDate = dueDate;
		return tx;
	}

	public static SupplierTransaction supplierReturn(Supplier supplier, String returnId, double amount,
			Employee employee, LocalDateTime now) {
		return new SupplierTransaction(supplier, SupplierTransactionType.RETURN, returnId, -amount, employee, now);
	}

	public static SupplierTransaction payment(Supplier supplier, String paymentId, double amount,
			SupplierPaymentMethod method, String reference, String note, Employee employee, LocalDateTime now) {
		SupplierTransaction tx = new SupplierTransaction(supplier, SupplierTransactionType.PAYMENT, paymentId, -amount,
				employee, now);
		tx.paymentMethod = method;
		tx.paymentReference = reference;
		tx.note = note;
		return tx;
	}

	public Long getId() {
		return id;
	}

	public Supplier getSupplier() {
		return supplier;
	}

	public SupplierTransactionType getType() {
		return type;
	}

	public String getReferenceId() {
		return referenceId;
	}

	public double getAmount() {
		return amount;
	}

	public LocalDate getDueDate() {
		return dueDate;
	}

	public SupplierPaymentMethod getPaymentMethod() {
		return paymentMethod;
	}

	public String getPaymentReference() {
		return paymentReference;
	}

	public Employee getEmployee() {
		return employee;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public String getNote() {
		return note;
	}
}
