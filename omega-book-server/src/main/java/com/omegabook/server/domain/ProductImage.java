package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Một ảnh của sản phẩm (từ V10). Nội dung nằm trong file {@code {omega.storage.dir}/products/{productID}/{fileName}}
 * trên máy chủ, bảng chỉ giữ thông tin. Nội dung của một ảnh không bao giờ đổi: thay ảnh là xoá ảnh cũ, thêm ảnh
 * mới (mã mới), nên client được phép cache theo mã ảnh.
 * <p>
 * {@code position} bắt đầu từ 0 (ảnh chính), liên tục không có lỗ sau mỗi thao tác. Mọi thao tác ghi đều khoá dòng
 * sản phẩm trước nên đếm số ảnh và đánh lại vị trí không bị chen ngang.
 */
@Entity
@Table(name = "ProductImage")
public class ProductImage {

	@Id
	@Column(name = "imageID", length = 36)
	private String imageId;

	@Column(name = "productID", nullable = false, updatable = false)
	private String productId;

	/** Tên file trong thư mục của sản phẩm: {@code {imageId}.{đuôi}}. */
	@Column(name = "fileName", nullable = false, length = 100, updatable = false)
	private String fileName;

	@Column(name = "contentType", nullable = false, length = 50, updatable = false)
	private String contentType;

	@Column(name = "sizeBytes", nullable = false, updatable = false)
	private int sizeBytes;

	@Column(name = "width", updatable = false)
	private Integer width;

	@Column(name = "height", updatable = false)
	private Integer height;

	@Column(name = "position", nullable = false)
	private short position;

	@Column(name = "createdAt", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	/** Nhân viên tải ảnh lên; {@code null} với ảnh chuyển từ hệ thống cũ (V10). */
	@Column(name = "createdBy", updatable = false)
	private String createdBy;

	protected ProductImage() {
	}

	public ProductImage(String imageId, String productId, String fileName, String contentType, int sizeBytes,
			Integer width, Integer height, int position, LocalDateTime createdAt, String createdBy) {
		this.imageId = imageId;
		this.productId = productId;
		this.fileName = fileName;
		this.contentType = contentType;
		this.sizeBytes = sizeBytes;
		this.width = width;
		this.height = height;
		setPosition(position);
		this.createdAt = createdAt;
		this.createdBy = createdBy;
	}

	public String getImageId() {
		return imageId;
	}

	public String getProductId() {
		return productId;
	}

	public String getFileName() {
		return fileName;
	}

	public String getContentType() {
		return contentType;
	}

	public int getSizeBytes() {
		return sizeBytes;
	}

	public Integer getWidth() {
		return width;
	}

	public Integer getHeight() {
		return height;
	}

	public int getPosition() {
		return position;
	}

	/** Chỉ gọi khi đã khoá dòng sản phẩm. */
	public void setPosition(int position) {
		if (position < 0 || position > Short.MAX_VALUE) {
			throw new IllegalArgumentException("Vị trí ảnh không hợp lệ: " + position);
		}
		this.position = (short) position;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public String getCreatedBy() {
		return createdBy;
	}
}
