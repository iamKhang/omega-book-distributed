package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Chương trình khuyến mãi. Bảng Promotion dùng chung cho hai loại, phân biệt bằng cột {@code promotionType} như hệ
 * thống cũ: khuyến mãi sản phẩm (giảm trên từng sản phẩm trong danh sách) và khuyến mãi hoá đơn (giảm trên tổng).
 * <p>
 * Vòng đời: {@link State#DRAFT nháp} → {@link State#ACTIVE đã kích hoạt} (hiệu lực theo ngày bắt đầu, kết thúc,
 * tính cả hai ngày) → có thể {@link State#STOPPED dừng sớm} (hiệu lực ngay lập tức).
 */
@Entity
@Table(name = "Promotion")
public class Promotion {

	/** Trạng thái lưu trong CSDL; trạng thái hiển thị ({@link PromotionStatus}) suy ra thêm từ ngày. */
	public enum State {
		DRAFT, ACTIVE, STOPPED
	}

	@Id
	@Column(name = "promotionID")
	private String promotionId;

	@Convert(converter = KindConverter.class)
	@Column(name = "promotionType", nullable = false, updatable = false, length = 31)
	private PromotionKind kind;

	@Column(name = "name", nullable = false, columnDefinition = "nvarchar(200)")
	private String name;

	@Column(name = "description", columnDefinition = "nvarchar(500)")
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private State state;

	@Column(name = "startedDate")
	private LocalDate startedDate;

	@Column(name = "endedDate")
	private LocalDate endedDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "discountMethod", nullable = false, length = 20)
	private DiscountType discountType;

	/** Cột cũ cho các màn hình RMI: 0 = phần trăm, 1 = số tiền (đồng giá cũng ghi 1). */
	@Column(name = "typeDiscount")
	private Short legacyDiscountType;

	@Column(name = "discount", nullable = false)
	private double discount;

	@Column(name = "maxDiscount")
	private Double maxDiscount;

	@Column(name = "minSubtotal", nullable = false)
	private double minSubtotal;

	@Column(name = "membersOnly", nullable = false)
	private boolean membersOnly;

	/** Hạng thành viên tối thiểu, chỉ có nghĩa với khuyến mãi hoá đơn {@link #membersOnly chỉ thành viên}. */
	@Enumerated(EnumType.ORDINAL)
	@Column(name = "condition")
	private CustomerRank minimumRank;

	@Column(name = "excludeDiscountedItems", nullable = false)
	private boolean excludeDiscountedItems;

	@Column(name = "allowReturns", nullable = false)
	private boolean allowReturns;

	@Column(name = "allStores", nullable = false)
	private boolean allStores;

	@ManyToMany(fetch = FetchType.LAZY)
	@JoinTable(name = "PromotionStore", joinColumns = @JoinColumn(name = "promotionID"),
			inverseJoinColumns = @JoinColumn(name = "storeID"))
	private Set<Store> stores = new LinkedHashSet<>();

	@OneToMany(mappedBy = "promotion", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ProductPromotionDetail> details = new ArrayList<>();

	@Column(name = "createdAt")
	private LocalDateTime createdAt;

	@Column(name = "stoppedAt")
	private LocalDateTime stoppedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "stoppedBy")
	private Employee stoppedBy;

	@Column(name = "stopReason", columnDefinition = "nvarchar(500)")
	private String stopReason;

	protected Promotion() {
	}

	/** Chương trình mới ở trạng thái nháp. */
	public static Promotion draft(String promotionId, PromotionKind kind, LocalDateTime now) {
		Promotion promotion = new Promotion();
		promotion.promotionId = promotionId;
		promotion.kind = kind;
		promotion.state = State.DRAFT;
		promotion.createdAt = now;
		return promotion;
	}

	/** Nội dung chương trình (gọi khi tạo, hoặc khi sửa chương trình chưa bắt đầu). */
	public void define(String name, String description, DiscountType discountType, double discount,
			Double maxDiscount, double minSubtotal, boolean membersOnly, CustomerRank minimumRank,
			boolean excludeDiscountedItems, boolean allowReturns, LocalDate startedDate, LocalDate endedDate) {
		rename(name, description);
		this.discountType = discountType;
		this.legacyDiscountType = (short) (discountType == DiscountType.PERCENT ? 0 : 1);
		this.discount = discount;
		this.maxDiscount = maxDiscount;
		this.minSubtotal = minSubtotal;
		this.membersOnly = membersOnly;
		this.minimumRank = membersOnly ? minimumRank : null;
		this.excludeDiscountedItems = excludeDiscountedItems;
		this.allowReturns = allowReturns;
		this.startedDate = startedDate;
		this.endedDate = endedDate;
	}

	public void rename(String name, String description) {
		this.name = name;
		this.description = description;
	}

	public void setEndedDate(LocalDate endedDate) {
		this.endedDate = endedDate;
	}

	public void setAllowReturns(boolean allowReturns) {
		this.allowReturns = allowReturns;
	}

	/** @param stores rỗng = toàn chuỗi */
	public void setStores(Collection<Store> stores) {
		this.allStores = stores.isEmpty();
		this.stores.clear();
		this.stores.addAll(stores);
	}

	/** Thay danh sách sản phẩm, giữ nguyên dòng của sản phẩm vẫn còn trong danh sách. */
	public void setProducts(Collection<Product> products) {
		Set<String> wanted = new LinkedHashSet<>();
		products.forEach(product -> wanted.add(product.getProductId()));
		details.removeIf(detail -> !wanted.contains(detail.getProductId()));
		Set<String> present = new LinkedHashSet<>();
		details.forEach(detail -> present.add(detail.getProductId()));
		for (Product product : products) {
			if (present.add(product.getProductId())) {
				details.add(new ProductPromotionDetail(this, product));
			}
		}
	}

	public void activate() {
		this.state = State.ACTIVE;
	}

	public void stop(Employee employee, String reason, LocalDateTime now) {
		this.state = State.STOPPED;
		this.stoppedBy = employee;
		this.stopReason = reason;
		this.stoppedAt = now;
	}

	public PromotionStatus status(LocalDate today) {
		return switch (state) {
		case DRAFT -> PromotionStatus.DRAFT;
		case STOPPED -> PromotionStatus.STOPPED;
		case ACTIVE -> {
			if (endedDate == null || today.isAfter(endedDate)) {
				yield PromotionStatus.ENDED;
			}
			yield startedDate != null && today.isBefore(startedDate) ? PromotionStatus.SCHEDULED
					: PromotionStatus.RUNNING;
		}
		};
	}

	public boolean appliesAt(String storeId) {
		return allStores || stores.stream().anyMatch(store -> store.getStoreId().equals(storeId));
	}

	public String getPromotionId() {
		return promotionId;
	}

	public PromotionKind getKind() {
		return kind;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public State getState() {
		return state;
	}

	public LocalDate getStartedDate() {
		return startedDate;
	}

	public LocalDate getEndedDate() {
		return endedDate;
	}

	public DiscountType getDiscountType() {
		return discountType;
	}

	public double getDiscount() {
		return discount;
	}

	public Double getMaxDiscount() {
		return maxDiscount;
	}

	public double getMinSubtotal() {
		return minSubtotal;
	}

	public boolean isMembersOnly() {
		return membersOnly;
	}

	public CustomerRank getMinimumRank() {
		return minimumRank;
	}

	public boolean isExcludeDiscountedItems() {
		return excludeDiscountedItems;
	}

	public boolean isAllowReturns() {
		return allowReturns;
	}

	public boolean isAllStores() {
		return allStores;
	}

	/** Cửa hàng áp dụng, theo mã; rỗng khi {@link #isAllStores() toàn chuỗi}. */
	public List<Store> getStores() {
		return stores.stream().sorted(Comparator.comparing(Store::getStoreId)).toList();
	}

	public List<ProductPromotionDetail> getDetails() {
		return details;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getStoppedAt() {
		return stoppedAt;
	}

	public Employee getStoppedBy() {
		return stoppedBy;
	}

	public String getStopReason() {
		return stopReason;
	}

	/** Giá trị cột {@code promotionType} của hệ thống cũ. */
	@Converter
	public static class KindConverter implements AttributeConverter<PromotionKind, String> {

		public static final String ORDER = "PromotionForOrder";
		public static final String PRODUCT = "PromotionForProduct";

		@Override
		public String convertToDatabaseColumn(PromotionKind kind) {
			return kind == null ? null : kind == PromotionKind.ORDER ? ORDER : PRODUCT;
		}

		@Override
		public PromotionKind convertToEntityAttribute(String value) {
			return value == null ? null : ORDER.equals(value) ? PromotionKind.ORDER : PromotionKind.PRODUCT;
		}
	}
}
