package com.omegabook.server.domain;

import java.io.Serializable;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductKind;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * Một dòng có dữ liệu của file nhập sản phẩm (kể cả dòng lỗi, dòng bỏ qua). Các cột jsonb được lưu nguyên chuỗi
 * JSON; service đọc, ghi bằng Jackson (xem {@code catalog.imports.ImportRows}).
 */
@Entity
@Table(name = "ProductImportRow")
public class ProductImportRow {

	@EmbeddedId
	private Key key;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, length = 20)
	private ProductKind kind;

	/** Giá trị ô đã chuẩn hoá và yêu cầu thêm sản phẩm dựng từ dòng: {@code {"cells": {...}, "request": {...}}}. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "data", nullable = false)
	private String data;

	@Enumerated(EnumType.STRING)
	@Column(name = "outcome", nullable = false, length = 20)
	private ProductImportOutcome outcome;

	/** Lỗi theo khoá cột: {@code {"price": ["..."], "row": ["..."]}}; {@code null} nếu không có. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "errors")
	private String errors;

	/** Cảnh báo theo khoá cột, cùng dạng với {@link #errors}. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "warnings")
	private String warnings;

	/** Sản phẩm đã có (dòng bỏ qua) hoặc sản phẩm vừa thêm (sau khi ghi). */
	@Column(name = "productID")
	private String productId;

	/** Các ảnh của dòng theo thứ tự trái sang phải (file tạm, kích thước, lỗi của từng ảnh). */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "images")
	private String images;

	protected ProductImportRow() {
	}

	public ProductImportRow(String importId, String sheet, int rowNumber, ProductKind kind, String data,
			ProductImportOutcome outcome) {
		this.key = new Key(importId, sheet, rowNumber);
		this.kind = kind;
		this.data = data;
		this.outcome = outcome;
	}

	public String getImportId() {
		return key.importId;
	}

	public String getSheet() {
		return key.sheet;
	}

	public int getRowNumber() {
		return key.rowNumber;
	}

	public ProductKind getKind() {
		return kind;
	}

	public String getData() {
		return data;
	}

	public ProductImportOutcome getOutcome() {
		return outcome;
	}

	public void setOutcome(ProductImportOutcome outcome) {
		this.outcome = outcome;
	}

	public String getErrors() {
		return errors;
	}

	public void setErrors(String errors) {
		this.errors = errors;
	}

	public String getWarnings() {
		return warnings;
	}

	public void setWarnings(String warnings) {
		this.warnings = warnings;
	}

	public String getProductId() {
		return productId;
	}

	public void setProductId(String productId) {
		this.productId = productId;
	}

	public String getImages() {
		return images;
	}

	public void setImages(String images) {
		this.images = images;
	}

	@Embeddable
	public static class Key implements Serializable {

		private static final long serialVersionUID = 1L;

		@Column(name = "importID", length = 20)
		private String importId;

		@Column(name = "sheet", length = 20)
		private String sheet;

		@Column(name = "rowNumber")
		private int rowNumber;

		protected Key() {
		}

		public Key(String importId, String sheet, int rowNumber) {
			this.importId = importId;
			this.sheet = sheet;
			this.rowNumber = rowNumber;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Key key && rowNumber == key.rowNumber && Objects.equals(importId, key.importId)
					&& Objects.equals(sheet, key.sheet);
		}

		@Override
		public int hashCode() {
			return Objects.hash(importId, sheet, rowNumber);
		}
	}
}
