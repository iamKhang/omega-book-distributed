package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.omegabook.common.enums.PurchaseOrderStatus;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Đơn đặt hàng nhà cung cấp cho một cửa hàng.
 * <p>
 * Vòng đời: Nháp → Đã đặt → Đang nhận → Hoàn tất; Nháp/Đã đặt (chưa nhận lần nào) → Đã huỷ;
 * Đang nhận → Đã đóng (nhà cung cấp không giao nốt). Chỉ phiếu nhập kho làm tăng số đã nhận.
 */
@Entity
@Table(name = "PurchaseOrder")
public class PurchaseOrder {

	@Id
	@Column(name = "purchaseOrderID")
	private String purchaseOrderId;

	@Convert(converter = CodeConverters.PurchaseOrderStatusConverter.class)
	@Column(name = "status", nullable = false)
	private PurchaseOrderStatus status;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "supplierID")
	private Supplier supplier;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	/** Người lập đơn. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID")
	private Employee createdBy;

	@Column(name = "orderDate")
	private LocalDateTime createdAt;

	@Column(name = "orderedAt")
	private LocalDateTime orderedAt;

	/** Lần nhận hàng gần nhất. */
	@Column(name = "receiveDate")
	private LocalDateTime lastReceivedAt;

	@Column(name = "closedAt")
	private LocalDateTime closedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "closedBy")
	private Employee closedBy;

	@Column(name = "closeReason")
	private String closeReason;

	@Column(name = "note")
	private String note;

	@Column(name = "total", nullable = false)
	private double total;

	@OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<PurchaseOrderDetail> details = new ArrayList<>();

	protected PurchaseOrder() {
	}

	public static PurchaseOrder draft(String purchaseOrderId, Supplier supplier, Store store, Employee createdBy,
			LocalDateTime now) {
		PurchaseOrder order = new PurchaseOrder();
		order.purchaseOrderId = purchaseOrderId;
		order.status = PurchaseOrderStatus.DRAFT;
		order.supplier = supplier;
		order.store = store;
		order.createdBy = createdBy;
		order.createdAt = now;
		return order;
	}

	/** Một dòng muốn có trên đơn nháp. */
	public record LineSpec(Product product, int quantity, Double discountPercent, double unitCost) {
	}

	/**
	 * Thay các dòng của đơn nháp. Dòng cũ được sửa tại chỗ (không xoá rồi thêm lại cùng khoá trong một lần
	 * flush, vì Hibernate chạy lệnh INSERT trước DELETE).
	 */
	public void updateDraft(Supplier supplier, String note, List<LineSpec> lines) {
		this.supplier = supplier;
		this.note = note;
		Map<String, LineSpec> wanted = lines.stream().collect(Collectors.toMap(l -> l.product().getProductId(),
				Function.identity(), (a, b) -> b, LinkedHashMap::new));
		details.removeIf(detail -> !wanted.containsKey(detail.getProductId()));
		Map<String, PurchaseOrderDetail> existing = details.stream()
				.collect(Collectors.toMap(PurchaseOrderDetail::getProductId, Function.identity()));
		for (LineSpec line : wanted.values()) {
			PurchaseOrderDetail detail = existing.get(line.product().getProductId());
			if (detail == null) {
				details.add(new PurchaseOrderDetail(this, line.product(), line.quantity(), line.discountPercent(),
						line.unitCost()));
			} else {
				detail.update(line.quantity(), line.discountPercent(), line.unitCost());
			}
		}
		total = details.stream().mapToDouble(PurchaseOrderDetail::getLineTotal).sum();
	}

	public void place(LocalDateTime now) {
		status = PurchaseOrderStatus.ORDERED;
		orderedAt = now;
	}

	public boolean hasReceipts() {
		return details.stream().anyMatch(detail -> detail.getReceivedQuantity() > 0);
	}

	public void cancel(Employee employee, LocalDateTime now, String reason) {
		status = PurchaseOrderStatus.CANCELLED;
		closeBy(employee, now, reason);
	}

	public void close(Employee employee, LocalDateTime now, String reason) {
		status = PurchaseOrderStatus.CLOSED;
		closeBy(employee, now, reason);
	}

	private void closeBy(Employee employee, LocalDateTime now, String reason) {
		closedBy = employee;
		closedAt = now;
		closeReason = reason;
	}

	/** Ghi nhận một lần nhận hàng (số lượng đã được kiểm tra không vượt số còn lại). */
	public void recordReceipt(Map<String, Integer> acceptedByProduct, LocalDateTime now) {
		for (PurchaseOrderDetail detail : details) {
			detail.receive(acceptedByProduct.getOrDefault(detail.getProductId(), 0));
		}
		lastReceivedAt = now;
		boolean complete = details.stream().allMatch(detail -> detail.getRemainingQuantity() == 0);
		status = complete ? PurchaseOrderStatus.COMPLETED : PurchaseOrderStatus.RECEIVING;
	}

	public double receivedValue() {
		return details.stream().mapToDouble(d -> d.getReceivedQuantity() * d.getUnitCost()).sum();
	}

	public String getPurchaseOrderId() {
		return purchaseOrderId;
	}

	public PurchaseOrderStatus getStatus() {
		return status;
	}

	public Supplier getSupplier() {
		return supplier;
	}

	public Store getStore() {
		return store;
	}

	public Employee getCreatedBy() {
		return createdBy;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getOrderedAt() {
		return orderedAt;
	}

	public LocalDateTime getLastReceivedAt() {
		return lastReceivedAt;
	}

	public LocalDateTime getClosedAt() {
		return closedAt;
	}

	public Employee getClosedBy() {
		return closedBy;
	}

	public String getCloseReason() {
		return closeReason;
	}

	public String getNote() {
		return note;
	}

	public double getTotal() {
		return total;
	}

	public List<PurchaseOrderDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}
}
