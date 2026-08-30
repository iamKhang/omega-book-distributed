package com.omegabook.server.vouchers;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherRedemptionDto;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.domain.VoucherCode;
import com.omegabook.server.domain.VoucherEvent;
import com.omegabook.server.domain.VoucherRedemption;
import com.omegabook.server.repository.VoucherCodeRepository;

/** Chuyển đợt, mã, nhật ký voucher sang DTO. */
@Component
public class VoucherMapper {

	private final VoucherCodeRepository codeRepository;

	VoucherMapper(VoucherCodeRepository codeRepository) {
		this.codeRepository = codeRepository;
	}

	public static VoucherBatchDto toDto(VoucherBatch batch) {
		return new VoucherBatchDto(batch.getBatchId(), batch.getName(), batch.getPrefix(), batch.getDiscountType(),
				batch.getDiscount(), batch.getMaxDiscount(), batch.getMinSubtotal(), batch.isMembersOnly(),
				batch.getMinimumRank(), batch.isCombineWithOrderPromotion(), batch.isExcludeDiscountedItems(),
				batch.isCustomerBound(), batch.getStartDate(), batch.getEndDate(), batch.getValidDays());
	}

	/** Số mã theo trạng thái của các đợt (đợt chưa có mã: {@link VoucherCodeCounts#EMPTY}). */
	public Map<String, VoucherCodeCounts> counts(Collection<String> batchIds, LocalDate today) {
		Map<String, VoucherCodeCounts> counts = new HashMap<>();
		if (batchIds.isEmpty()) {
			return counts;
		}
		for (Object[] row : codeRepository.countByStatus(batchIds, today)) {
			counts.put((String) row[0], new VoucherCodeCounts(number(row[1]), number(row[2]), number(row[3]),
					number(row[4]), number(row[5]), number(row[6])));
		}
		return counts;
	}

	public VoucherCodeCounts counts(String batchId, LocalDate today) {
		return counts(List.of(batchId), today).getOrDefault(batchId, VoucherCodeCounts.EMPTY);
	}

	VoucherBatchSummaryDto toSummary(VoucherBatch batch, VoucherCodeCounts counts, LocalDate today) {
		Employee createdBy = batch.getCreatedBy();
		return new VoucherBatchSummaryDto(toDto(batch), batch.status(today), batch.isAllStores(),
				batch.getStores().stream().map(Store::getName).toList(), counts, batch.getCreatedAt(),
				createdBy == null ? null : createdBy.getName());
	}

	VoucherBatchDetailDto toDetail(VoucherBatch batch, VoucherCodeCounts counts, boolean manageable,
			boolean exportable, LocalDate today) {
		VoucherBatchStatus status = batch.status(today);
		VoucherTerms terms = VoucherTerms.of(batch);
		List<VoucherWarningDto> warnings = status == VoucherBatchStatus.STOPPED || status == VoucherBatchStatus.ENDED
				? List.of()
				: terms.warnings();
		List<Store> stores = batch.getStores();
		Employee createdBy = batch.getCreatedBy();
		Employee stoppedBy = batch.getStoppedBy();
		return new VoucherBatchDetailDto(toDto(batch), batch.getDescription(), status, batch.isAllStores(),
				stores.stream().map(store -> new StoreDto(store.getStoreId(), store.getName(), store.getAddress(), store.getPhoneNumber(), store.isActive()))
						.toList(),
				counts, terms.lines(stores.stream().map(Store::getName).toList()), batch.getCreatedAt(),
				createdBy == null ? null : createdBy.getEmployeeId(), createdBy == null ? null : createdBy.getName(),
				batch.getStoppedAt(), stoppedBy == null ? null : stoppedBy.getName(), batch.getStopReason(), warnings,
				manageable, exportable);
	}

	/**
	 * @param masked           che mã (người xem không có quyền xem toàn bộ mã)
	 * @param activeRedemption lần dùng còn hiệu lực, {@code null} nếu chưa dùng
	 */
	static VoucherCodeDto toDto(VoucherCode code, boolean masked, VoucherRedemption activeRedemption,
			LocalDate today) {
		Customer customer = code.getCustomer();
		Employee issuedBy = code.getIssuedBy();
		Employee cancelledBy = code.getCancelledBy();
		Store usedStore = activeRedemption == null ? null : activeRedemption.getStore();
		return new VoucherCodeDto(code.getId(), masked ? code.masked() : code.formatted(), masked, code.getSource(),
				code.status(today), code.getValidFrom(), code.getValidTo(),
				customer == null ? null : customer.getCustomerId(), customer == null ? null : customer.getName(),
				code.getCreatedAt(), code.getIssuedAt(), issuedBy == null ? null : issuedBy.getName(),
				code.getIssueNote(), activeRedemption == null ? null : activeRedemption.getUsedAt(),
				activeRedemption == null ? null : activeRedemption.getBill().getOrderId(),
				usedStore == null ? null : usedStore.getName(), code.getCancelledAt(),
				cancelledBy == null ? null : cancelledBy.getName(), code.getCancelReason());
	}

	static VoucherEventDto toDto(VoucherEvent event) {
		Employee employee = event.getEmployee();
		return new VoucherEventDto(event.getId(), event.getOccurredAt(), event.getAction(),
				employee == null ? null : employee.getEmployeeId(), employee == null ? null : employee.getName(),
				event.getStoreId(), event.getOrderId(), event.getDetail());
	}

	static VoucherRedemptionDto toDto(VoucherRedemption redemption) {
		Store store = redemption.getStore();
		Employee employee = redemption.getEmployee();
		return new VoucherRedemptionDto(redemption.getBill().getOrderId(), redemption.getUsedAt(),
				store == null ? null : store.getStoreId(), store == null ? null : store.getName(),
				employee == null ? null : employee.getEmployeeId(), employee == null ? null : employee.getName(),
				redemption.getDiscount(), redemption.getReversedAt(), redemption.getReturnOrderId());
	}

	private static int number(Object value) {
		return value == null ? 0 : ((Number) value).intValue();
	}
}
