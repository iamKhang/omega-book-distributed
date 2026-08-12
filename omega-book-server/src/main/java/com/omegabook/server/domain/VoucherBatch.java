package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.VoucherBatchStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Đợt phát hành voucher: điều kiện dùng chung cho mọi mã của đợt. Xem {@code docs/nghiep-vu-voucher.md}.
 * <p>
 * Vòng đời: {@link State#DRAFT nháp} → {@link State#ACTIVE đang chạy} → có thể {@link State#STOPPED dừng} (mọi mã
 * chưa dùng mất hiệu lực ngay). "Hết hạn" suy ra từ ngày kết thúc ({@link #status(LocalDate)}).
 * <p>
 * Hạn của từng mã gán lúc phát hành: phần giao của [ngày bắt đầu, ngày kết thúc] của đợt và "N ngày kể từ ngày phát
 * hành" ({@link #validity(LocalDate)}). Sau đó mã giữ hạn riêng, kể cả khi ngày kết thúc của đợt được sửa.
 */
@Entity
@Table(name = "VoucherBatch")
public class VoucherBatch {

	/** Trạng thái lưu trong CSDL. */
	public enum State {
		DRAFT, ACTIVE, STOPPED
	}

	/** Hạn dùng của một mã (tính cả hai ngày). */
	public record Validity(LocalDate from, LocalDate to) {
	}

	@Id
	@Column(name = "batchID", length = 20)
	private String batchId;

	@Column(name = "name", nullable = false, length = 200)
	private String name;

	@Column(name = "description", length = 500)
	private String description;

	@Column(name = "prefix", nullable = false, length = 6)
	private String prefix = "";

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private State state;

	@Enumerated(EnumType.STRING)
	@Column(name = "discountMethod", nullable = false, length = 20)
	private DiscountType discountType;

	@Column(name = "discount", nullable = false)
	private double discount;

	@Column(name = "maxDiscount")
	private Double maxDiscount;

	@Column(name = "minSubtotal", nullable = false)
	private double minSubtotal;

	@Column(name = "membersOnly", nullable = false)
	private boolean membersOnly;

	/** Hạng tối thiểu (ORDINAL như {@code Promotion.condition}), chỉ có nghĩa khi {@link #membersOnly}. */
	@Enumerated(EnumType.ORDINAL)
	@Column(name = "minimumRank")
	private CustomerRank minimumRank;

	@Column(name = "combineWithOrderPromotion", nullable = false)
	private boolean combineWithOrderPromotion;

	@Column(name = "excludeDiscountedItems", nullable = false)
	private boolean excludeDiscountedItems;

	@Column(name = "customerBound", nullable = false)
	private boolean customerBound;

	@Column(name = "allStores", nullable = false)
	private boolean allStores = true;

	@ManyToMany(fetch = FetchType.LAZY)
	@JoinTable(name = "VoucherBatchStore", joinColumns = @JoinColumn(name = "batchID"),
			inverseJoinColumns = @JoinColumn(name = "storeID"))
	private Set<Store> stores = new LinkedHashSet<>();

	@Column(name = "startDate")
	private LocalDate startDate;

	@Column(name = "endDate")
	private LocalDate endDate;

	@Column(name = "validDays")
	private Integer validDays;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "createdBy", nullable = false)
	private Employee createdBy;

	@Column(name = "stoppedAt")
	private LocalDateTime stoppedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "stoppedBy")
	private Employee stoppedBy;

	@Column(name = "stopReason", length = 500)
	private String stopReason;

	protected VoucherBatch() {
	}

	/** Đợt mới ở trạng thái nháp. */
	public static VoucherBatch draft(String batchId, Employee createdBy, LocalDateTime now) {
		VoucherBatch batch = new VoucherBatch();
		batch.batchId = batchId;
		batch.state = State.DRAFT;
		batch.createdBy = createdBy;
		batch.createdAt = now;
		return batch;
	}

	/** Điều kiện của đợt (khi tạo, hoặc khi sửa đợt nháp). */
	public void define(String name, String description, String prefix, DiscountType discountType, double discount,
			Double maxDiscount, double minSubtotal, boolean membersOnly, CustomerRank minimumRank,
			boolean combineWithOrderPromotion, boolean excludeDiscountedItems, boolean customerBound,
			LocalDate startDate, LocalDate endDate, Integer validDays) {
		rename(name, description);
		this.prefix = prefix == null ? "" : prefix;
		this.discountType = discountType;
		this.discount = discount;
		this.maxDiscount = discountType == DiscountType.PERCENT ? maxDiscount : null;
		this.minSubtotal = minSubtotal;
		this.membersOnly = membersOnly;
		this.minimumRank = membersOnly ? minimumRank : null;
		this.combineWithOrderPromotion = combineWithOrderPromotion;
		this.excludeDiscountedItems = excludeDiscountedItems;
		this.customerBound = customerBound;
		this.startDate = startDate;
		this.endDate = endDate;
		this.validDays = validDays;
	}

	public void rename(String name, String description) {
		this.name = name;
		this.description = description;
	}

	public void setEndDate(LocalDate endDate) {
		this.endDate = endDate;
	}

	/** @param stores rỗng = toàn chuỗi */
	public void setStores(Collection<Store> stores) {
		this.allStores = stores.isEmpty();
		this.stores.clear();
		this.stores.addAll(stores);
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

	/** Trạng thái hiển thị: đợt đã kích hoạt mà qua ngày kết thúc là "Hết hạn". */
	public VoucherBatchStatus status(LocalDate today) {
		return switch (state) {
		case DRAFT -> VoucherBatchStatus.DRAFT;
		case STOPPED -> VoucherBatchStatus.STOPPED;
		case ACTIVE -> endDate != null && today.isAfter(endDate) ? VoucherBatchStatus.ENDED
				: VoucherBatchStatus.ACTIVE;
		};
	}

	/**
	 * Hạn dùng của mã phát hành hôm nay: từ max(ngày bắt đầu, hôm nay) đến min(ngày kết thúc, hôm nay + N − 1);
	 * {@code null} nếu khoảng này rỗng (đợt đã hết hạn).
	 */
	public Validity validity(LocalDate today) {
		LocalDate from = startDate != null && startDate.isAfter(today) ? startDate : today;
		LocalDate to = endDate;
		if (validDays != null) {
			LocalDate byDays = today.plusDays(validDays - 1L);
			to = to == null || byDays.isBefore(to) ? byDays : to;
		}
		return to == null || to.isBefore(from) ? null : new Validity(from, to);
	}

	/** Đợt áp dụng tại cửa hàng (toàn chuỗi hoặc có trong danh sách). */
	public boolean appliesAt(String storeId) {
		return allStores || stores.stream().anyMatch(store -> store.getStoreId().equals(storeId));
	}

	public String getBatchId() {
		return batchId;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public String getPrefix() {
		return prefix;
	}

	public State getState() {
		return state;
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

	public boolean isCombineWithOrderPromotion() {
		return combineWithOrderPromotion;
	}

	public boolean isExcludeDiscountedItems() {
		return excludeDiscountedItems;
	}

	public boolean isCustomerBound() {
		return customerBound;
	}

	public boolean isAllStores() {
		return allStores;
	}

	/** Cửa hàng áp dụng, theo mã; rỗng khi {@link #isAllStores() toàn chuỗi}. */
	public List<Store> getStores() {
		return stores.stream().sorted(Comparator.comparing(Store::getStoreId)).toList();
	}

	public LocalDate getStartDate() {
		return startDate;
	}

	public LocalDate getEndDate() {
		return endDate;
	}

	public Integer getValidDays() {
		return validDays;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public Employee getCreatedBy() {
		return createdBy;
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
}
