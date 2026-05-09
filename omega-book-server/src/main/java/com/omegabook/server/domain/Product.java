package com.omegabook.server.domain;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Formula;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Sản phẩm (sách hoặc văn phòng phẩm, cùng bảng Product theo kiểu SINGLE_TABLE của hệ thống cũ).
 * <p>
 * Ánh xạ mọi cột trong một entity thay vì kế thừa Book/Stationery, cột {@code productType} được ghi đúng
 * giá trị hệ thống cũ dùng ("Book", "Stationary") để các màn hình RMI chưa chuyển vẫn đọc được.
 * <p>
 * Cột ảnh (varbinary lớn) cố ý KHÔNG ánh xạ để danh sách sản phẩm không tải ảnh; ảnh được đọc/ghi riêng
 * qua {@code ProductImageStore}.
 * <p>
 * Từ V4, tồn kho nằm ở bảng StockLevel theo từng cửa hàng; cột {@code inventory} là tổng tồn bán được của cả
 * chuỗi (cho các màn hình RMI chưa chuyển). Tồn và giá vốn chỉ được {@code StockService} thay đổi, sau khi
 * khoá dòng sản phẩm; {@link DynamicUpdate} chỉ ghi các cột thay đổi.
 */
@Entity
@Table(name = "Product")
@DynamicUpdate
public class Product {

	/** Giá trị cột phân biệt {@code productType} của hệ thống cũ (giữ nguyên lỗi chính tả "Stationary"). */
	public static final String BOOK_DISCRIMINATOR = "Book";
	public static final String STATIONERY_DISCRIMINATOR = "Stationary";

	@Id
	@Column(name = "productID")
	private String productId;

	@Column(name = "productType", nullable = false, updatable = false)
	private String discriminator;

	@Enumerated(EnumType.ORDINAL)
	@Column(name = "type", updatable = false)
	private ProductKind kind;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	@Column(name = "costPrice")
	private Double costPrice;

	/** Giá bán (đã gồm VAT). */
	@Column(name = "price")
	private Double price;

	@Column(name = "VAT")
	private Double vat;

	@Column(name = "inventory")
	private Integer inventory;

	/** 1 nếu có ảnh. Tính ở CSDL để không phải tải cột ảnh. */
	@Formula("(case when image is null then 0 else 1 end)")
	private Integer imageFlag;

	// ---- Sách ----
	@Column(name = "author", columnDefinition = "nvarchar(max)")
	private String author;

	@Column(name = "publisher", columnDefinition = "nvarchar(max)")
	private String publisher;

	@Column(name = "publishYear")
	private Integer publishYear;

	@Column(name = "description", columnDefinition = "nvarchar(max)")
	private String description;

	@Column(name = "pageQuantity")
	private Integer pageQuantity;

	@Column(name = "isHardCover")
	private Boolean hardCover;

	@Column(name = "language", columnDefinition = "nvarchar(max)")
	private String language;

	@Column(name = "translator", columnDefinition = "nvarchar(max)")
	private String translator;

	@Enumerated(EnumType.ORDINAL)
	@Column(name = "bookOrigin")
	private BookOrigin bookOrigin;

	@Enumerated(EnumType.ORDINAL)
	@Column(name = "bookCategory")
	private BookCategory bookCategory;

	// ---- Văn phòng phẩm ----
	@Column(name = "color", columnDefinition = "nvarchar(255)")
	private String color;

	@Column(name = "weight")
	private Double weight;

	@Column(name = "material", columnDefinition = "nvarchar(max)")
	private String material;

	@Column(name = "origin", columnDefinition = "nvarchar(max)")
	private String origin;

	@Enumerated(EnumType.ORDINAL)
	@Column(name = "stationeryType")
	private StationeryType stationeryType;

	@Column(name = "brandID")
	private String brandId;

	protected Product() {
	}

	public static Product newBook(String productId, BookFields book) {
		Product product = new Product(productId, ProductKind.BOOK, BOOK_DISCRIMINATOR);
		product.applyBook(book);
		return product;
	}

	public static Product newStationery(String productId, StationeryFields stationery) {
		Product product = new Product(productId, ProductKind.STATIONERY, STATIONERY_DISCRIMINATOR);
		product.applyStationery(stationery);
		return product;
	}

	private Product(String productId, ProductKind kind, String discriminator) {
		this.productId = productId;
		this.kind = kind;
		this.discriminator = discriminator;
	}

	/** Thông tin chung; giá bán đã gồm VAT (sách: giá bìa). */
	public void setCommon(String name, double vat, double price) {
		this.name = name;
		this.vat = vat;
		this.price = price;
	}

	/** Sản phẩm mới: chưa có hàng, chưa có giá vốn (giá vốn có từ phiếu nhập đầu tiên). */
	public void initStock() {
		this.inventory = 0;
		this.costPrice = 0.0;
	}

	/** Chỉ StockService gọi, khi đã khoá dòng sản phẩm. */
	public void adjustInventory(int delta) {
		this.inventory = getInventory() + delta;
	}

	/** Chỉ StockService gọi, khi đã khoá dòng sản phẩm. */
	public void setCostPrice(double costPrice) {
		this.costPrice = costPrice;
	}

	public void applyBook(BookFields book) {
		this.author = book.author();
		this.publisher = book.publisher();
		this.publishYear = book.publishYear();
		this.description = book.description();
		this.pageQuantity = book.pageQuantity();
		this.hardCover = book.hardCover();
		this.language = book.language();
		this.translator = book.translator();
		this.bookOrigin = book.origin();
		this.bookCategory = book.category();
	}

	public void applyStationery(StationeryFields stationery) {
		this.color = stationery.color();
		this.weight = stationery.weight();
		this.material = stationery.material();
		this.origin = stationery.origin();
		this.stationeryType = stationery.type();
		this.brandId = stationery.brandId();
	}

	public record BookFields(String author, String publisher, int publishYear, String description, int pageQuantity,
			boolean hardCover, String language, String translator, BookOrigin origin, BookCategory category) {
	}

	public record StationeryFields(String color, double weight, String material, String origin,
			StationeryType type, String brandId) {
	}

	public String getProductId() {
		return productId;
	}

	public ProductKind getKind() {
		return kind;
	}

	public String getName() {
		return name;
	}

	public double getCostPrice() {
		return costPrice == null ? 0 : costPrice;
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

	public boolean hasImage() {
		return imageFlag != null && imageFlag == 1;
	}

	public String getAuthor() {
		return author;
	}

	public String getPublisher() {
		return publisher;
	}

	public Integer getPublishYear() {
		return publishYear;
	}

	public String getDescription() {
		return description;
	}

	public Integer getPageQuantity() {
		return pageQuantity;
	}

	public boolean isHardCover() {
		return Boolean.TRUE.equals(hardCover);
	}

	public String getLanguage() {
		return language;
	}

	public String getTranslator() {
		return translator;
	}

	public BookOrigin getBookOrigin() {
		return bookOrigin;
	}

	public BookCategory getBookCategory() {
		return bookCategory;
	}

	public String getColor() {
		return color;
	}

	public Double getWeight() {
		return weight;
	}

	public String getMaterial() {
		return material;
	}

	public String getOrigin() {
		return origin;
	}

	public StationeryType getStationeryType() {
		return stationeryType;
	}

	public String getBrandId() {
		return brandId;
	}
}
