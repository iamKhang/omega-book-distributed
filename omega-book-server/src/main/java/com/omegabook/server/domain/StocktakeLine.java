package com.omegabook.server.domain;

import java.time.LocalDateTime;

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
@Table(name = "StocktakeLine")
public class StocktakeLine {

	@EmbeddedId
	@AttributeOverride(name = "documentId", column = @Column(name = "stocktakeID"))
	private LineId id;

	@MapsId("documentId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "stocktakeID")
	private Stocktake stocktake;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	/** Tồn hệ thống lúc nhập số đếm. */
	@Column(name = "systemQuantity")
	private Integer systemQuantity;

	@Column(name = "countedQuantity")
	private Integer countedQuantity;

	@Column(name = "reason")
	private String reason;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "countedBy")
	private Employee countedBy;

	@Column(name = "countedAt")
	private LocalDateTime countedAt;

	protected StocktakeLine() {
	}

	StocktakeLine(Stocktake stocktake, Product product) {
		this.id = new LineId(stocktake.getStocktakeId(), product.getProductId());
		this.stocktake = stocktake;
		this.product = product;
	}

	public void count(Integer counted, int systemQuantity, String reason, Employee employee, LocalDateTime now) {
		this.countedQuantity = counted;
		this.systemQuantity = counted == null ? null : systemQuantity;
		this.reason = reason;
		this.countedBy = counted == null ? null : employee;
		this.countedAt = counted == null ? null : now;
	}

	public boolean isCounted() {
		return countedQuantity != null;
	}

	public Integer difference() {
		return countedQuantity == null ? null : countedQuantity - systemQuantity;
	}

	public String getProductId() {
		return id.getProductId();
	}

	public Product getProduct() {
		return product;
	}

	public Integer getSystemQuantity() {
		return systemQuantity;
	}

	public Integer getCountedQuantity() {
		return countedQuantity;
	}

	public String getReason() {
		return reason;
	}

	public Employee getCountedBy() {
		return countedBy;
	}

	public LocalDateTime getCountedAt() {
		return countedAt;
	}
}
