package com.omegabook.server.domain;

import java.io.Serializable;
import java.util.Objects;

import com.omegabook.common.enums.StockBucket;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Tồn của một sản phẩm tại một cửa hàng. Chỉ {@code StockService} được thay đổi số lượng (khoá dòng, ghi thẻ
 * kho trong cùng transaction).
 */
@Entity
@Table(name = "StockLevel")
public class StockLevel {

	@EmbeddedId
	private Key key;

	@Column(name = "onHand", nullable = false)
	private int onHand;

	@Column(name = "damaged", nullable = false)
	private int damaged;

	@Column(name = "minQuantity", nullable = false)
	private int minQuantity;

	/** Chỉ để truy vấn (tên, loại sản phẩm); khoá ngoại nằm trong {@link #key}. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID", insertable = false, updatable = false)
	private Product product;

	protected StockLevel() {
	}

	public StockLevel(String storeId, String productId) {
		this.key = new Key(storeId, productId);
	}

	public String getStoreId() {
		return key.storeId;
	}

	public String getProductId() {
		return key.productId;
	}

	public Product getProduct() {
		return product;
	}

	public int getOnHand() {
		return onHand;
	}

	public int getDamaged() {
		return damaged;
	}

	public int getMinQuantity() {
		return minQuantity;
	}

	public int quantity(StockBucket bucket) {
		return bucket == StockBucket.DAMAGED ? damaged : onHand;
	}

	/** Cộng (trừ khi âm) số lượng; người gọi đã kiểm tra không âm. */
	public void add(StockBucket bucket, int delta) {
		if (bucket == StockBucket.DAMAGED) {
			damaged += delta;
		} else {
			onHand += delta;
		}
		if (onHand < 0 || damaged < 0) {
			throw new IllegalStateException("Tồn kho âm: " + key.storeId + "/" + key.productId);
		}
	}

	public void setMinQuantity(int minQuantity) {
		this.minQuantity = minQuantity;
	}

	@Embeddable
	public static class Key implements Serializable {
		private static final long serialVersionUID = 1L;

		@Column(name = "storeID")
		private String storeId;

		@Column(name = "productID")
		private String productId;

		protected Key() {
		}

		public Key(String storeId, String productId) {
			this.storeId = storeId;
			this.productId = productId;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Key other && Objects.equals(storeId, other.storeId)
					&& Objects.equals(productId, other.productId);
		}

		@Override
		public int hashCode() {
			return Objects.hash(storeId, productId);
		}
	}
}
