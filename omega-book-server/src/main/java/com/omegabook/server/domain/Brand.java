package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Thương hiệu (nhãn hàng) của văn phòng phẩm. Mã dạng TH + 4 chữ số. */
@Entity
@Table(name = "Brand")
public class Brand {

	@Id
	@Column(name = "brandID")
	private String brandId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	@Column(name = "country", columnDefinition = "nvarchar(max)")
	private String country;

	protected Brand() {
	}

	public Brand(String brandId, String name, String country) {
		this.brandId = brandId;
		update(name, country);
	}

	public void update(String name, String country) {
		this.name = name;
		this.country = country;
	}

	public String getBrandId() {
		return brandId;
	}

	public String getName() {
		return name;
	}

	public String getCountry() {
		return country;
	}
}
