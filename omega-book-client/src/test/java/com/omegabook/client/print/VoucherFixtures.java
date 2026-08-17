package com.omegabook.client.print;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;

/** Bản sao của VoucherFixtures trong test của client-core (test của hai module không dùng chung classpath).
 *
 *  Dữ liệu mẫu dùng chung cho các test voucher. */
public final class VoucherFixtures {

	private VoucherFixtures() {
	}

	public static VoucherBatchDto percentBatch() {
		return new VoucherBatchDto("VC151220260001", "Tết 2026", "TET26", DiscountType.PERCENT, 10, 30_000.0, 200_000,
				true, CustomerRank.GOLD, false, true, false, LocalDate.of(2026, 12, 15), LocalDate.of(2027, 2, 28),
				null);
	}

	public static VoucherBatchDto amountBatch() {
		return new VoucherBatchDto("VC151220260002", "Tri ân", "", DiscountType.PRICE, 50_000, null, 0, false, null,
				true, false, true, null, null, 30);
	}

	public static VoucherBatchDetailDto detail(VoucherBatchDto batch, List<String> terms) {
		return new VoucherBatchDetailDto(batch, "Mô tả", VoucherBatchStatus.ACTIVE, false,
				List.of(new StoreDto("CH1", "Omega Book Quận 1", "TP HCM")), VoucherCodeCounts.EMPTY, terms,
				LocalDateTime.of(2026, 12, 15, 8, 0), "NV1", "Lê Hoàng Khang", null, null, null, List.of(), true,
				true);
	}

	public static VoucherCodeDto code(long id, String code, VoucherCodeStatus status, boolean masked) {
		return new VoucherCodeDto(id, code, masked, VoucherCodeSource.GENERATED, status,
				status == VoucherCodeStatus.NEW ? null : LocalDate.of(2026, 12, 15),
				status == VoucherCodeStatus.NEW ? null : LocalDate.of(2027, 1, 14), null, null,
				LocalDateTime.of(2026, 12, 15, 8, 0), null, null, null, null, null, null, null, null, null);
	}
}
