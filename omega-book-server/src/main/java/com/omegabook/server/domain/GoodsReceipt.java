package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/** Phiếu nhập kho: một lần nhận hàng theo đơn đặt hàng. Đã lập thì không sửa, không huỷ. */
@Entity
@Table(name = "GoodsReceipt")
public class GoodsReceipt {

	@Id
	@Column(name = "receiptID")
	private String receiptId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "purchaseOrderID")
	private PurchaseOrder purchaseOrder;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "supplierID")
	private Supplier supplier;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Column(name = "receivedAt", nullable = false)
	private LocalDateTime receivedAt;

	@Column(name = "supplierDocument")
	private String supplierDocument;

	@Column(name = "note")
	private String note;

	@Column(name = "total", nullable = false)
	private double total;

	@OneToMany(mappedBy = "receipt", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<GoodsReceiptDetail> details = new ArrayList<>();

	protected GoodsReceipt() {
	}

	public GoodsReceipt(String receiptId, PurchaseOrder purchaseOrder, Employee employee, LocalDateTime receivedAt,
			String supplierDocument, String note) {
		this.receiptId = receiptId;
		this.purchaseOrder = purchaseOrder;
		this.store = purchaseOrder.getStore();
		this.supplier = purchaseOrder.getSupplier();
		this.employee = employee;
		this.receivedAt = receivedAt;
		this.supplierDocument = supplierDocument;
		this.note = note;
	}

	public void addDetail(Product product, int accepted, int rejected, double unitCost, String note) {
		GoodsReceiptDetail detail = new GoodsReceiptDetail(this, product, accepted, rejected, unitCost, note);
		details.add(detail);
		total += detail.getLineTotal();
	}

	public String getReceiptId() {
		return receiptId;
	}

	public PurchaseOrder getPurchaseOrder() {
		return purchaseOrder;
	}

	public Store getStore() {
		return store;
	}

	public Supplier getSupplier() {
		return supplier;
	}

	public Employee getEmployee() {
		return employee;
	}

	public LocalDateTime getReceivedAt() {
		return receivedAt;
	}

	public String getSupplierDocument() {
		return supplierDocument;
	}

	public String getNote() {
		return note;
	}

	public double getTotal() {
		return total;
	}

	public int rejectedQuantity() {
		return details.stream().mapToInt(GoodsReceiptDetail::getRejectedQuantity).sum();
	}

	public List<GoodsReceiptDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}
}
