package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Quầy thu ngân (một két tiền) của cửa hàng. */
@Entity
@Table(name = "Register")
public class Register {

	@Id
	@Column(name = "registerID")
	private String registerId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@Column(name = "name", nullable = false, length = 100)
	private String name;

	@Column(name = "active", nullable = false)
	private boolean active;

	protected Register() {
	}

	public Register(String registerId, Store store, String name) {
		this.registerId = registerId;
		this.store = store;
		this.name = name;
		this.active = true;
	}

	public void update(String name, boolean active) {
		this.name = name;
		this.active = active;
	}

	public String getRegisterId() {
		return registerId;
	}

	public Store getStore() {
		return store;
	}

	public String getName() {
		return name;
	}

	public boolean isActive() {
		return active;
	}
}
