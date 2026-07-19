package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "Store")
public class Store {

	@Id
	@Column(name = "storeID")
	private String storeId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	@Column(name = "address", columnDefinition = "nvarchar(max)")
	private String address;

	/** Tiền lẻ để lại trong két cho ca sau. */
	@Column(name = "openingFloat", nullable = false)
	private double openingFloat;

	/** Chênh lệch quỹ vượt số này thì cần quản lý xác nhận. */
	@Column(name = "varianceTolerance", nullable = false)
	private double varianceTolerance;

	protected Store() {
	}

	public String getStoreId() {
		return storeId;
	}

	public String getName() {
		return name;
	}

	public String getAddress() {
		return address;
	}

	public double getOpeningFloat() {
		return openingFloat;
	}

	public double getVarianceTolerance() {
		return varianceTolerance;
	}

	public void updateCashSettings(double openingFloat, double varianceTolerance) {
		this.openingFloat = openingFloat;
		this.varianceTolerance = varianceTolerance;
	}
}
