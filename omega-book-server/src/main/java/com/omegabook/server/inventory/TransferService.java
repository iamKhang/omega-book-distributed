package com.omegabook.server.inventory;

import static com.omegabook.server.inventory.DocumentAccess.blankToNull;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.ReceiveLineRequest;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.StockTransfer;
import com.omegabook.server.domain.StockTransferDetail;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.StockTransferRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Chuyển kho giữa các cửa hàng. Lập phiếu là xuất hàng khỏi cửa hàng gửi (hàng "đang chuyển"); cửa hàng nhận
 * kiểm đếm và xác nhận số thực nhận, phần thiếu phải ghi lý do. Phiếu đang chuyển có thể huỷ để trả hàng về.
 */
@Service
public class TransferService {

	private final StockTransferRepository transferRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final InventoryMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;

	public TransferService(StockTransferRepository transferRepository, StockService stockService, StoreContext storeContext,
			DocumentIds documentIds, InventoryMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accessService = accessService;
		this.transferRepository = transferRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	public TransferDto create(CurrentEmployee current, TransferRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Store from = storeContext.storeOf(employee);
			Store to = storeContext.find(request.toStoreId());
			if (from.getStoreId().equals(to.getStoreId())) {
				throw FieldErrors.invalid("toStoreId", "Cửa hàng nhận phải khác cửa hàng gửi");
			}
			// Khoá theo thứ tự mã để hai phiếu ngược chiều không khoá chéo nhau.
			boolean fromFirst = from.getStoreId().compareTo(to.getStoreId()) < 0;
			storeContext.lockActive(fromFirst ? from : to);
			storeContext.lockActive(fromFirst ? to : from);
			List<StockLineRequest> lines = request.lines();
			DocumentAccess.requireDistinct(lines, line -> Texts.normalizeId(line.productId()), "lines");
			for (int i = 0; i < lines.size(); i++) {
				if (lines.get(i).bucket() != StockBucket.SELLABLE) {
					throw FieldErrors.invalid("lines[" + i + "].bucket", "Chỉ chuyển được hàng bán được");
				}
			}
			LocalDateTime now = LocalDateTime.now(clock);
			Map<String, Product> products = stockService
					.lockProducts(lines.stream().map(line -> Texts.normalizeId(line.productId())).toList());
			StockTransfer transfer = new StockTransfer(documentIds.next(DocumentIds.Type.TRANSFER, now), from, to,
					employee, now, blankToNull(request.note()));
			List<StockService.Change> changes = new ArrayList<>();
			for (StockLineRequest line : lines) {
				Product product = products.get(Texts.normalizeId(line.productId()));
				transfer.addDetail(product, line.quantity());
				changes.add(StockService.Change.sellable(from.getStoreId(), product.getProductId(), -line.quantity(),
						MovementType.TRANSFER_OUT));
			}
			entityManager.persist(transfer);
			entityManager.flush();
			stockService.apply(changes, transfer.getTransferId(), employee, now);
			return mapper.toDto(transfer, true);
		});
	}

	/** Cửa hàng nhận xác nhận số thực nhận; sản phẩm không gửi kèm dòng nào coi như nhận đủ. */
	public TransferDto receive(CurrentEmployee current, String transferId, ReceiveTransferRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			StockTransfer transfer = lockInTransit(transferId);
			accessService.requireHome(current, Permission.TRANSFER_RECEIVE, transfer.getToStore());
			StoreContext.requireActive(transfer.getToStore());
			Map<String, StockTransferDetail> details = new HashMap<>();
			transfer.getDetails().forEach(detail -> details.put(detail.getProductId(), detail));
			List<ReceiveLineRequest> lines = request.lines();
			DocumentAccess.requireDistinct(lines, line -> Texts.normalizeId(line.productId()), "lines");
			Map<String, ReceiveLineRequest> byProduct = new HashMap<>();
			for (int i = 0; i < lines.size(); i++) {
				ReceiveLineRequest line = lines.get(i);
				String productId = Texts.normalizeId(line.productId());
				StockTransferDetail detail = details.get(productId);
				if (detail == null) {
					throw FieldErrors.invalid("lines[" + i + "].productId",
							"Sản phẩm " + productId + " không có trong phiếu " + transfer.getTransferId());
				}
				if (line.receivedQuantity() > detail.getQuantity()) {
					throw FieldErrors.invalid("lines[" + i + "].receivedQuantity",
							"Số nhận không được vượt số đã gửi (" + detail.getQuantity() + ")");
				}
				if (line.receivedQuantity() < detail.getQuantity() && blankToNull(line.note()) == null) {
					throw FieldErrors.invalid("lines[" + i + "].note",
							"Cần ghi lý do thiếu hàng cho sản phẩm " + productId);
				}
				byProduct.put(productId, line);
			}
			LocalDateTime now = LocalDateTime.now(clock);
			String storeId = transfer.getToStore().getStoreId();
			List<StockService.Change> changes = new ArrayList<>();
			for (StockTransferDetail detail : transfer.getDetails()) {
				ReceiveLineRequest line = byProduct.get(detail.getProductId());
				int received = line == null ? detail.getQuantity() : line.receivedQuantity();
				detail.receive(received, line == null ? null : blankToNull(line.note()));
				changes.add(new StockService.Change(storeId, detail.getProductId(), StockBucket.SELLABLE, received,
						MovementType.TRANSFER_IN, null,
						received < detail.getQuantity() ? "Thiếu " + (detail.getQuantity() - received) : null));
			}
			transfer.receive(employee, now, blankToNull(request.note()));
			stockService.apply(changes, transfer.getTransferId(), employee, now);
			return mapper.toDto(transfer, true);
		});
	}

	/** Huỷ phiếu đang chuyển: hàng quay về cửa hàng gửi. */
	public TransferDto cancel(CurrentEmployee current, String transferId, String reason) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			StockTransfer transfer = lockInTransit(transferId);
			accessService.requireAt(current, Permission.TRANSFER_CANCEL, transfer.getFromStore().getStoreId());
			LocalDateTime now = LocalDateTime.now(clock);
			List<StockService.Change> changes = transfer.getDetails().stream()
					.map(detail -> StockService.Change.sellable(transfer.getFromStore().getStoreId(),
							detail.getProductId(), detail.getQuantity(), MovementType.TRANSFER_CANCEL))
					.toList();
			transfer.cancel(employee, now, reason.trim());
			stockService.apply(changes, transfer.getTransferId(), employee, now);
			return mapper.toDto(transfer, true);
		});
	}

	@Transactional(readOnly = true)
	public PageResponse<TransferDto> search(CurrentEmployee current, String query, TransferStatus status,
			String storeId, LocalDate from, LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.TRANSFER_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		Specification<StockTransfer> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("fromStore", JoinType.LEFT);
				root.fetch("toStore", JoinType.LEFT);
				root.fetch("createdBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrictEither(predicates, cb, root.get("fromStore").get("storeId"), root.get("toStore").get("storeId"));
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (query != null && !query.isBlank()) {
				predicates.add(cb.like(cb.upper(root.get("transferId")),
						Likes.prefix(query.trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(transferRepository.findAll(spec, pageable),
				transfers -> transfers.stream().map(t -> mapper.toDto(t, false)).toList());
	}

	@Transactional(readOnly = true)
	public TransferDto get(CurrentEmployee current, String transferId) {
		StockTransfer transfer = transferRepository.findById(normalize(transferId))
				.orElseThrow(() -> notFound(transferId));
		// Xem được nếu có quyền ở cửa hàng gửi hoặc cửa hàng nhận.
		if (!accessService.canAt(current, Permission.TRANSFER_VIEW, transfer.getFromStore().getStoreId())) {
			accessService.requireAt(current, Permission.TRANSFER_VIEW, transfer.getToStore().getStoreId());
		}
		return mapper.toDto(transfer, true);
	}

	private StockTransfer lockInTransit(String transferId) {
		StockTransfer transfer = transferRepository.findForUpdate(normalize(transferId))
				.orElseThrow(() -> notFound(transferId));
		if (transfer.getStatus() != TransferStatus.IN_TRANSIT) {
			throw new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS,
					"Phiếu " + transfer.getTransferId() + " đang ở trạng thái \"" + transfer.getStatus().displayName()
							+ "\", không thực hiện được thao tác này",
					Map.of("transferId", transfer.getTransferId(), "status", transfer.getStatus().name()));
		}
		return transfer;
	}

	private static String normalize(String id) {
		return id.trim().toUpperCase(Locale.ROOT);
	}

	private static ApiException notFound(String transferId) {
		String id = normalize(transferId);
		return new ApiException(ApiErrorCode.TRANSFER_NOT_FOUND, "Không tìm thấy phiếu chuyển kho " + id,
				Map.of("transferId", id));
	}
}
