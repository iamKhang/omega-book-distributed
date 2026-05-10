package com.omegabook.server.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Khoá của một dòng chứng từ: (mã chứng từ, mã sản phẩm). Tên cột mã chứng từ được đặt lại ở từng entity
 * bằng {@code @AttributeOverride(name = "documentId", ...)}.
 */
@Embeddable
public class LineId implements Serializable {
	private static final long serialVersionUID = 1L;

	@Column(name = "documentID")
	private String documentId;

	@Column(name = "productID")
	private String productId;

	protected LineId() {
	}

	public LineId(String documentId, String productId) {
		this.documentId = documentId;
		this.productId = productId;
	}

	public String getDocumentId() {
		return documentId;
	}

	public String getProductId() {
		return productId;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof LineId other && Objects.equals(documentId, other.documentId)
				&& Objects.equals(productId, other.productId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(documentId, productId);
	}
}
