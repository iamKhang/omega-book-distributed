package com.omegabook.server.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.omegabook.common.enums.ProductImportStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Một lần nhập sản phẩm từ Excel (V11): file đã đọc và kiểm tra, chờ ghi tối đa 24 giờ. Lần nhập đã ghi được giữ lại
 * để tra cứu ai đã thêm sản phẩm nào, từ file nào. Các dòng nằm ở {@link ProductImportRow}.
 */
@Entity
@Table(name = "ProductImport")
public class ProductImport {

	@Id
	@Column(name = "importID", length = 20)
	private String importId;

	/** Người tải file lên (cũng là người ghi). */
	@Column(name = "employeeID", nullable = false)
	private String employeeId;

	/** Tên file người dùng tải lên, chỉ để hiển thị (không dùng làm đường dẫn). */
	@Column(name = "fileName", nullable = false, length = 255)
	private String fileName;

	/** SHA-256 của nội dung file (hex chữ thường), để nhận ra một file đã được nhập trước đó. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "sha256", nullable = false, length = 64)
	private String sha256;

	@Column(name = "uploadedAt", nullable = false)
	private LocalDateTime uploadedAt;

	@Column(name = "committedAt")
	private LocalDateTime committedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private ProductImportStatus status;

	@Column(name = "totalRows", nullable = false)
	private int totalRows;

	@Column(name = "validRows", nullable = false)
	private int validRows;

	@Column(name = "errorRows", nullable = false)
	private int errorRows;

	@Column(name = "skippedRows", nullable = false)
	private int skippedRows;

	@Column(name = "warningRows", nullable = false)
	private int warningRows;

	@Column(name = "createdRows", nullable = false)
	private int createdRows;

	@Column(name = "failedRows", nullable = false)
	private int failedRows;

	protected ProductImport() {
	}

	public ProductImport(String importId, String employeeId, String fileName, String sha256,
			LocalDateTime uploadedAt) {
		this.importId = importId;
		this.employeeId = employeeId;
		this.fileName = fileName;
		this.sha256 = sha256;
		this.uploadedAt = uploadedAt;
		this.status = ProductImportStatus.VALIDATED;
	}

	/** Số dòng theo kết quả kiểm tra. */
	public void setValidationCounts(int totalRows, int validRows, int errorRows, int skippedRows, int warningRows) {
		this.totalRows = totalRows;
		this.validRows = validRows;
		this.errorRows = errorRows;
		this.skippedRows = skippedRows;
		this.warningRows = warningRows;
	}

	/** Số dòng đã thêm, lỗi khi ghi. */
	public void setCommitCounts(int createdRows, int failedRows) {
		this.createdRows = createdRows;
		this.failedRows = failedRows;
	}

	public void setStatus(ProductImportStatus status) {
		this.status = status;
	}

	public void setCommittedAt(LocalDateTime committedAt) {
		this.committedAt = committedAt;
	}

	public String getImportId() {
		return importId;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getFileName() {
		return fileName;
	}

	public String getSha256() {
		return sha256;
	}

	public LocalDateTime getUploadedAt() {
		return uploadedAt;
	}

	public LocalDateTime getCommittedAt() {
		return committedAt;
	}

	public ProductImportStatus getStatus() {
		return status;
	}

	public int getTotalRows() {
		return totalRows;
	}

	public int getValidRows() {
		return validRows;
	}

	public int getErrorRows() {
		return errorRows;
	}

	public int getSkippedRows() {
		return skippedRows;
	}

	public int getWarningRows() {
		return warningRows;
	}

	public int getCreatedRows() {
		return createdRows;
	}

	public int getFailedRows() {
		return failedRows;
	}
}
