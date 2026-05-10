package com.omegabook.server.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/** Một dòng đơn đặt hàng. Cột {@code costPrice} của bảng cũ là giá nhập của dòng. */
@Entity
@Table(name = "PurchaseOrderDetail")
public class PurchaseOrderDetail {

	@EmbeddedId
	@AttributeOverride(name = "documentId", column = @Column(name = "purchaseOrderID"))
	private LineId id;

	@MapsId("documentId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "purchaseOrderID")
	private PurchaseOrder purchaseOrder;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	@Column(name = "discountPercent")
	private Double discountPercent;

	@Column(name = "costPrice", nullable = false)
	private double unitCost;

	@Column(name = "lineTotal", nullable = false)
	private double lineTotal;

	@Column(name = "receivedQuantity", nullable = false)
	private int receivedQuantity;

	protected PurchaseOrderDetail() {
	}

	PurchaseOrderDetail(PurchaseOrder purchaseOrder, Product product, int quantity, Double discountPercent,
			double unitCost) {
		this.id = new LineId(purchaseOrder.getPurchaseOrderId(), product.getProductId());
		this.purchaseOrder = purchaseOrder;
		this.product = product;
		update(quantity, discountPercent, unitCost);
	}

	void update(int quantity, Double discountPercent, double unitCost) {
		this.quantity = quantity;
		this.discountPercent = discountPercent;
		this.unitCost = unitCost;
		this.lineTotal = quantity * unitCost;
	}

	void receive(int accepted) {
		receivedQuantity += accepted;
	}

	public String getProductId() {
		return id.getProductId();
	}

	public Product getProduct() {
		return product;
	}

	public int getQuantity() {
		return quantity;
	}

	public Double getDiscountPercent() {
		return discountPercent;
	}

	public double getUnitCost() {
		return unitCost;
	}

	public double getLineTotal() {
		return lineTotal;
	}

	public int getReceivedQuantity() {
		return receivedQuantity;
	}

	public int getRemainingQuantity() {
		return Math.max(quantity - receivedQuantity, 0);
	}
}
