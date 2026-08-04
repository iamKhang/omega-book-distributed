package com.omegabook.server.payables;

import static com.omegabook.server.inventory.DocumentAccess.blankToNull;
import static com.omegabook.server.inventory.DocumentAccess.name;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.enums.SupplierTransactionType;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Supplier;
import com.omegabook.server.domain.SupplierTransaction;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.SupplierRepository;
import com.omegabook.server.repository.SupplierTransactionRepository;

import jakarta.persistence.EntityManager;

/**
 * Công nợ phải trả nhà cung cấp. Mỗi phiếu nhập ghi tăng nợ (hạn trả = ngày nhập + số ngày được nợ), phiếu trả
 * hàng và phiếu chi ghi giảm. Tiền trả được trừ vào các khoản nợ cũ nhất trước (FIFO) để tính phần quá hạn.
 */
@Service
public class PayableService {

	/** Sai số khi so sánh số tiền kiểu double. */
	private static final double EPSILON = 0.005;

	private final SupplierTransactionRepository transactionRepository;
	private final SupplierRepository supplierRepository;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	PayableService(SupplierTransactionRepository transactionRepository, SupplierRepository supplierRepository,
			StoreContext storeContext, DocumentIds documentIds, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock) {
		this.transactionRepository = transactionRepository;
		this.supplierRepository = supplierRepository;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	/** Công nợ của các nhà cung cấp; {@code outstandingOnly} chỉ lấy nhà cung cấp còn nợ. */
	@Transactional(readOnly = true)
	public List<SupplierBalanceDto> balances(String query, boolean outstandingOnly) {
		Map<String, List<SupplierTransaction>> bySupplier = new HashMap<>();
		for (SupplierTransaction tx : transactionRepository.findAllForBalances()) {
			bySupplier.computeIfAbsent(tx.getSupplier().getSupplierId(), id -> new ArrayList<>()).add(tx);
		}
		LocalDate today = LocalDate.now(clock);
		// Không phân biệt hoa thường và dấu tiếng Việt, giống tìm kiếm trong CSDL.
		String text = query == null || query.isBlank() ? null : Texts.fold(query.trim());
		List<SupplierBalanceDto> result = new ArrayList<>();
		for (Supplier supplier : supplierRepository.findAll(Sort.by("supplierId"))) {
			if (text != null && !Texts.fold(supplier.getSupplierId()).startsWith(text)
					&& (supplier.getName() == null || !Texts.fold(supplier.getName()).contains(text))) {
				continue;
			}
			SupplierBalanceDto balance = balance(supplier,
					bySupplier.getOrDefault(supplier.getSupplierId(), List.of()), today);
			if (!outstandingOnly || balance.balance() > EPSILON) {
				result.add(balance);
			}
		}
		return result;
	}

	@Transactional(readOnly = true)
	public SupplierBalanceDto balance(String supplierId) {
		Supplier supplier = supplier(supplierId);
		return balance(supplier, transactionRepository.findLedger(supplier.getSupplierId()), LocalDate.now(clock));
	}

	/** Sổ chi tiết công nợ, mới nhất trước, kèm số dư sau từng phát sinh. */
	@Transactional(readOnly = true)
	public PageResponse<SupplierTransactionDto> transactions(String supplierId, int page, int size) {
		Supplier supplier = supplier(supplierId);
		List<SupplierTransaction> ledger = transactionRepository.findLedger(supplier.getSupplierId());
		List<SupplierTransactionDto> rows = new ArrayList<>(ledger.size());
		double running = 0;
		for (SupplierTransaction tx : ledger) {
			running += tx.getAmount();
			rows.add(toDto(tx, running));
		}
		Collections.reverse(rows);
		var pageable = Paging.of(page, size, Sort.unsorted());
		int fromIndex = (int) Math.min(pageable.getOffset(), rows.size());
		int toIndex = Math.min(fromIndex + pageable.getPageSize(), rows.size());
		int totalPages = rows.isEmpty() ? 0 : (rows.size() + pageable.getPageSize() - 1) / pageable.getPageSize();
		return new PageResponse<>(rows.subList(fromIndex, toIndex), pageable.getPageNumber(),
				pageable.getPageSize(), rows.size(), totalPages);
	}

	/** Ghi nhận một lần trả tiền nhà cung cấp; không được trả vượt số đang nợ. */
	public SupplierTransactionDto pay(CurrentEmployee current, String supplierId, SupplierPaymentRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Supplier supplier = supplierRepository.findForUpdate(Texts.normalizeId(supplierId))
					.orElseThrow(() -> notFound(supplierId));
			double balance = transactionRepository.balance(supplier.getSupplierId());
			double amount = request.amount();
			if (amount > balance + EPSILON) {
				throw new ApiException(ApiErrorCode.PAYMENT_EXCEEDS_BALANCE,
						"Số tiền trả vượt số đang nợ nhà cung cấp",
						Map.of("supplierId", supplier.getSupplierId(), "balance", Math.max(balance, 0)));
			}
			LocalDateTime now = LocalDateTime.now(clock);
			SupplierTransaction tx = SupplierTransaction.payment(supplier,
					documentIds.next(DocumentIds.Type.SUPPLIER_PAYMENT, now), amount, request.method(),
					blankToNull(request.reference()), blankToNull(request.note()), employee, now);
			entityManager.persist(tx);
			entityManager.flush();
			return toDto(tx, balance - amount);
		});
	}

	/** Số dư, phần quá hạn và hạn trả gần nhất: tiền giảm nợ trừ dần vào các khoản nợ cũ nhất. */
	static SupplierBalanceDto balance(Supplier supplier, List<SupplierTransaction> ledger, LocalDate today) {
		Deque<double[]> open = new ArrayDeque<>(); // [hạn trả (epoch day), số còn nợ]
		double credit = 0;
		double balance = 0;
		for (SupplierTransaction tx : ledger) {
			balance += tx.getAmount();
			if (tx.getAmount() > 0) {
				double remaining = tx.getAmount();
				double used = Math.min(credit, remaining);
				credit -= used;
				remaining -= used;
				if (remaining > EPSILON) {
					LocalDate due = tx.getDueDate() == null ? tx.getCreatedAt().toLocalDate() : tx.getDueDate();
					open.addLast(new double[] { due.toEpochDay(), remaining });
				}
			} else {
				double amount = -tx.getAmount();
				while (amount > EPSILON && !open.isEmpty()) {
					double[] oldest = open.peekFirst();
					double used = Math.min(amount, oldest[1]);
					oldest[1] -= used;
					amount -= used;
					if (oldest[1] <= EPSILON) {
						open.removeFirst();
					}
				}
				credit += Math.max(amount, 0);
			}
		}
		double overdue = 0;
		LocalDate nextDue = null;
		for (double[] item : open) {
			LocalDate due = LocalDate.ofEpochDay((long) item[0]);
			if (due.isBefore(today)) {
				overdue += item[1];
			} else if (nextDue == null || due.isBefore(nextDue)) {
				nextDue = due;
			}
		}
		return new SupplierBalanceDto(supplier.getSupplierId(), supplier.getName(), supplier.getPaymentTermDays(),
				round(balance), round(overdue), nextDue);
	}

	private static double round(double value) {
		return Math.round(value * 100) / 100.0;
	}

	private static SupplierTransactionDto toDto(SupplierTransaction tx, double balanceAfter) {
		return new SupplierTransactionDto(tx.getId(), tx.getCreatedAt(), tx.getType(), tx.getReferenceId(),
				tx.getAmount(), round(balanceAfter),
				tx.getType() == SupplierTransactionType.PURCHASE ? tx.getDueDate() : null, tx.getPaymentMethod(),
				tx.getPaymentReference(), name(tx.getEmployee()), tx.getNote());
	}

	private Supplier supplier(String supplierId) {
		return supplierRepository.findById(Texts.normalizeId(supplierId)).orElseThrow(() -> notFound(supplierId));
	}

	private static ApiException notFound(String supplierId) {
		String id = supplierId.trim();
		return new ApiException(ApiErrorCode.SUPPLIER_NOT_FOUND, "Không tìm thấy nhà cung cấp có mã " + id,
				Map.of("supplierId", id));
	}
}
