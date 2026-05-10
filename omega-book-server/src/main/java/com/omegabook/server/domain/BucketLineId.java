package com.omegabook.server.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Khoá dòng chứng từ xuất kho có phân loại tồn: (mã chứng từ, mã sản phẩm, mã loại tồn). */
@Embeddable
public class BucketLineId implements Serializable {
	private static final long serialVersionUID = 1L;

	@Column(name = "documentID")
	private String documentId;

	@Column(name = "productID")
	private String productId;

	/** {@link com.omegabook.common.enums.StockBucket#code()}. */
	@Column(name = "bucket")
	private int bucket;

	protected BucketLineId() {
	}

	public BucketLineId(String documentId, String productId, int bucket) {
		this.documentId = documentId;
		this.productId = productId;
		this.bucket = bucket;
	}

	public String getDocumentId() {
		return documentId;
	}

	public String getProductId() {
		return productId;
	}

	public int getBucket() {
		return bucket;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof BucketLineId other && Objects.equals(documentId, other.documentId)
				&& Objects.equals(productId, other.productId) && bucket == other.bucket;
	}

	@Override
	public int hashCode() {
		return Objects.hash(documentId, productId, bucket);
	}
}
