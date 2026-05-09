package com.omegabook.server.inventory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.stereotype.Service;

import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.StockLevel;
import com.omegabook.server.domain.StockMovement;
import com.omegabook.server.repository.StockLevelRepository;
import com.omegabook.server.repository.StockTransferRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * Nơi duy nhất thay đổi tồn kho. Mỗi thay đổi: khoá dòng sản phẩm rồi dòng tồn (theo thứ tự mã để các giao dịch
 * song song không khoá chéo nhau), kiểm tra không âm, cập nhật tồn cửa hàng và tổng tồn của chuỗi, ghi một dòng
 * thẻ kho. Phải được gọi trong một transaction.
 */
@Service
public class StockService {

	/**
	 * Một thay đổi tồn.
	 *
	 * @param delta    dương: nhập, âm: xuất
	 * @param unitCost đơn giá ghi trên thẻ kho; {@code null} = giá vốn hiện tại
	 */
	public record Change(String storeId, String productId, StockBucket bucket, int delta, MovementType type,
			Double unitCost, String note) {

		public static Change of(String storeId, String productId, StockBucket bucket, int delta, MovementType type) {
			return new Change(storeId, productId, bucket, delta, type, null, null);
		}

		public static Change sellable(String storeId, String productId, int delta, MovementType type) {
			return of(storeId, productId, StockBucket.SELLABLE, delta, type);
		}
	}

	private final StockLevelRepository stockLevelRepository;
	private final StockTransferRepository transferRepository;
	private final StoreRepository storeRepository;
	private final EntityManager entityManager;

	public StockService(StockLevelRepository stockLevelRepository,
			StockTransferRepository transferRepository, StoreRepository storeRepository,
			EntityManager entityManager) {
		this.stockLevelRepository = stockLevelRepository;
		this.transferRepository = transferRepository;
		this.storeRepository = storeRepository;
		this.entityManager = entityManager;
	}

	/**
	 * Khoá các sản phẩm theo thứ tự mã tới hết transaction và đọc lại từ CSDL. Sản phẩm có thể đã nằm trong
	 * persistence context từ bước tính giá (đọc không khoá): nếu chỉ khoá mà không đọc lại thì tồn/giá vốn là số
	 * cũ và giao dịch song song sẽ bị ghi đè.
	 */
	public Map<String, Product> lockProducts(Collection<String> productIds) {
		Map<String, Product> products = new LinkedHashMap<>();
		for (String productId : new TreeSet<>(productIds)) {
			Product product = entityManager.find(Product.class, productId);
			if (product == null) {
				throw new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm có mã " + productId,
						Map.of("productId", productId));
			}
			lockFresh(product);
			products.put(productId, product);
		}
		return products;
	}

	/** Khoá dòng tồn (tạo mới nếu chưa có) và đọc lại số tồn hiện tại. Gọi sau khi đã khoá sản phẩm. */
	public StockLevel lockLevel(String storeId, String productId) {
		StockLevel level = entityManager.find(StockLevel.class, new StockLevel.Key(storeId, productId));
		if (level == null) {
			// Cửa hàng/sản phẩm chưa có dòng tồn (dữ liệu thêm ngoài hệ thống). Trùng khoá khi hai giao dịch
			// cùng tạo thì TransactionRetry chạy lại.
			level = new StockLevel(storeId, productId);
			entityManager.persist(level);
			entityManager.flush();
			return level;
		}
		lockFresh(level);
		return level;
	}

	/** Lần khoá đầu trong transaction: khoá và nạp lại trạng thái (đã khoá rồi thì trạng thái đang là mới nhất). */
	private void lockFresh(Object entity) {
		if (entityManager.getLockMode(entity) != LockModeType.PESSIMISTIC_WRITE) {
			entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
		}
	}

	public List<StockMovement> apply(List<Change> changes, String referenceId, Employee employee,
			LocalDateTime at) {
		if (changes.isEmpty()) {
			return List.of();
		}
		Map<String, Product> products = lockProducts(changes.stream().map(Change::productId).toList());
		List<Change> ordered = changes.stream().filter(change -> change.delta() != 0)
				.sorted(Comparator.comparing(Change::productId).thenComparing(Change::storeId)
						.thenComparing(change -> change.bucket().code()))
				.toList();
		Map<StockLevel.Key, StockLevel> levels = new HashMap<>();
		List<StockMovement> movements = new java.util.ArrayList<>();
		for (Change change : ordered) {
			Product product = products.get(change.productId());
			StockLevel level = levels.computeIfAbsent(new StockLevel.Key(change.storeId(), change.productId()),
					key -> lockLevel(change.storeId(), change.productId()));
			int available = level.quantity(change.bucket());
			if (available + change.delta() < 0) {
				throw insufficient(change.storeId(), product, change.bucket(), available);
			}
			level.add(change.bucket(), change.delta());
			if (change.bucket() == StockBucket.SELLABLE) {
				product.adjustInventory(change.delta());
			}
			StockMovement movement = new StockMovement(change.storeId(), product, change.type(), change.bucket(),
					change.delta(), level.quantity(change.bucket()),
					change.unitCost() == null ? product.getCostPrice() : change.unitCost(), referenceId, employee, at,
					change.note());
			entityManager.persist(movement);
			movements.add(movement);
		}
		entityManager.flush();
		return movements;
	}

	/**
	 * Giá vốn bình quân gia quyền sau khi nhập {@code quantity} với giá {@code unitCost}. Gọi TRƯỚC khi cộng
	 * tồn, khi sản phẩm đã được khoá. Số đang có gồm hàng bán được, hàng lỗi ở mọi cửa hàng và hàng đang chuyển.
	 */
	public void applyPurchaseCost(Product product, int quantity, double unitCost) {
		if (quantity <= 0) {
			return;
		}
		long owned = stockLevelRepository.ownedQuantity(product.getProductId())
				+ transferRepository.quantityWithStatus(product.getProductId(), TransferStatus.IN_TRANSIT);
		double cost = owned <= 0 ? unitCost
				: (owned * product.getCostPrice() + quantity * unitCost) / (owned + quantity);
		product.setCostPrice(BigDecimal.valueOf(cost).setScale(2, RoundingMode.HALF_UP).doubleValue());
	}

	/** Tạo dòng tồn (bằng 0) ở mọi cửa hàng cho sản phẩm mới. */
	public void initialize(Product product) {
		storeRepository.findAll().forEach(store -> entityManager
				.persist(new StockLevel(store.getStoreId(), product.getProductId())));
	}

	public static ApiException insufficient(String storeId, Product product, StockBucket bucket, int available) {
		String what = bucket == StockBucket.DAMAGED ? " hàng lỗi" : "";
		return new ApiException(ApiErrorCode.INSUFFICIENT_STOCK,
				"Sản phẩm " + product.getProductId() + " chỉ còn " + available + what + " trong kho",
				Map.of("productId", product.getProductId(), "available", available, "storeId", storeId,
						"bucket", bucket.name()));
	}
}
