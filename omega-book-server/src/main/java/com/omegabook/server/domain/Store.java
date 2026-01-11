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
}
