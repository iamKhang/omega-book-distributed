package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.StockBucket;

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

/** Một dòng thẻ kho. Chỉ thêm, không sửa. */
@Entity
@Table(name = "StockMovement")
public class StockMovement {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "movementID")
	private Long id;

	@Column(name = "storeID", nullable = false)
	private String storeId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "productID")
	private Product product;

	@Convert(converter = CodeConverters.MovementTypeConverter.class)
	@Column(name = "movementType", nullable = false)
	private MovementType type;

	@Convert(converter = CodeConverters.StockBucketConverter.class)
	@Column(name = "bucket", nullable = false)
	private StockBucket bucket;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	@Column(name = "balanceAfter", nullable = false)
	private int balanceAfter;

	@Column(name = "unitCost", nullable = false)
	private double unitCost;

	@Column(name = "referenceID")
	private String referenceId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "note")
	private String note;

	protected StockMovement() {
	}

	public StockMovement(String storeId, Product product, MovementType type, StockBucket bucket, int quantity,
			int balanceAfter, double unitCost, String referenceId, Employee employee, LocalDateTime createdAt,
			String note) {
		this.storeId = storeId;
		this.product = product;
		this.type = type;
		this.bucket = bucket;
		this.quantity = quantity;
		this.balanceAfter = balanceAfter;
		this.unitCost = unitCost;
		this.referenceId = referenceId;
		this.employee = employee;
		this.createdAt = createdAt;
		this.note = note;
	}

	public Long getId() {
		return id;
	}

	public String getStoreId() {
		return storeId;
	}

	public Product getProduct() {
		return product;
	}

	public MovementType getType() {
		return type;
	}

	public StockBucket getBucket() {
		return bucket;
	}

	public int getQuantity() {
		return quantity;
	}

	public int getBalanceAfter() {
		return balanceAfter;
	}

	public double getUnitCost() {
		return unitCost;
	}

	public String getReferenceId() {
		return referenceId;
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
