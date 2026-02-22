package com.omegabook.server.domain;

import com.omegabook.common.enums.ProductKind;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Sản phẩm (sách hoặc văn phòng phẩm, cùng bảng Product).
 * <p>
 * Giai đoạn 1 chỉ cần đọc giá/tồn kho nên không ánh xạ kế thừa Book/Stationery
 * và cột ảnh (varbinary lớn). Tồn kho chỉ được giảm bằng câu lệnh UPDATE có điều
 * kiện, xem ProductRepository#decreaseInventory.
 */
@Entity
@Table(name = "Product")
public class Product {

	@Id
	@Column(name = "productID")
	private String productId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	/** Giá bán (đã gồm VAT). */
	@Column(name = "price")
	private Double price;

	@Column(name = "VAT")
	private Double vat;

	@Column(name = "inventory")
	private Integer inventory;

	@Enumerated(EnumType.ORDINAL)
	@Column(name = "type")
	private ProductKind kind;

	protected Product() {
	}

	public String getProductId() {
		return productId;
	}

	public String getName() {
		return name;
	}

	public double getPrice() {
		return price == null ? 0 : price;
	}

	public double getVat() {
		return vat == null ? 0 : vat;
	}

	public int getInventory() {
		return inventory == null ? 0 : inventory;
	}

	public ProductKind getKind() {
		return kind;
	}
}
