package com.omegabook.server.domain;

import com.omegabook.common.enums.StockBucket;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "SupplierReturnDetail")
public class SupplierReturnDetail implements StockOutDocument.Line {

	@EmbeddedId
	@AttributeOverride(name = "documentId", column = @Column(name = "supplierReturnID"))
	private BucketLineId id;

	@MapsId("documentId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "supplierReturnID")
	private SupplierReturn supplierReturn;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	@Column(name = "unitCost", nullable = false)
	private double unitCost;

	@Column(name = "lineTotal", nullable = false)
	private double lineTotal;

	protected SupplierReturnDetail() {
	}

	SupplierReturnDetail(SupplierReturn supplierReturn, Product product, StockBucket bucket, int quantity,
			double unitCost) {
		this.id = new BucketLineId(supplierReturn.getSupplierReturnId(), product.getProductId(), bucket.code());
		this.supplierReturn = supplierReturn;
		this.product = product;
		this.quantity = quantity;
		this.unitCost = unitCost;
		this.lineTotal = quantity * unitCost;
	}

	@Override
	public String getProductId() {
		return id.getProductId();
	}

	@Override
	public Product getProduct() {
		return product;
	}

	@Override
	public StockBucket getBucket() {
		return StockBucket.fromCode(id.getBucket());
	}

	@Override
	public int getQuantity() {
		return quantity;
	}

	@Override
	public double getUnitCost() {
		return unitCost;
	}

	@Override
	public double getLineTotal() {
		return lineTotal;
	}
}
