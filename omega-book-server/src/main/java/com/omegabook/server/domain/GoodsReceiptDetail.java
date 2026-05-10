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

/** Một dòng phiếu nhập kho: số nhận đạt (nhập kho) và số hỏng/thiếu (biên bản với nhà cung cấp). */
@Entity
@Table(name = "GoodsReceiptDetail")
public class GoodsReceiptDetail {

	@EmbeddedId
	@AttributeOverride(name = "documentId", column = @Column(name = "receiptID"))
	private LineId id;

	@MapsId("documentId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "receiptID")
	private GoodsReceipt receipt;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	@Column(name = "acceptedQuantity", nullable = false)
	private int acceptedQuantity;

	@Column(name = "rejectedQuantity", nullable = false)
	private int rejectedQuantity;

	@Column(name = "unitCost", nullable = false)
	private double unitCost;

	@Column(name = "lineTotal", nullable = false)
	private double lineTotal;

	@Column(name = "note")
	private String note;

	protected GoodsReceiptDetail() {
	}

	GoodsReceiptDetail(GoodsReceipt receipt, Product product, int acceptedQuantity, int rejectedQuantity,
			double unitCost, String note) {
		this.id = new LineId(receipt.getReceiptId(), product.getProductId());
		this.receipt = receipt;
		this.product = product;
		this.acceptedQuantity = acceptedQuantity;
		this.rejectedQuantity = rejectedQuantity;
		this.unitCost = unitCost;
		this.lineTotal = acceptedQuantity * unitCost;
		this.note = note;
	}

	public String getProductId() {
		return id.getProductId();
	}

	public Product getProduct() {
		return product;
	}

	public int getAcceptedQuantity() {
		return acceptedQuantity;
	}

	public int getRejectedQuantity() {
		return rejectedQuantity;
	}

	public double getUnitCost() {
		return unitCost;
	}

	public double getLineTotal() {
		return lineTotal;
	}

	public String getNote() {
		return note;
	}
}
