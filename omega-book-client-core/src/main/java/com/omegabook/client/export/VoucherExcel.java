package com.omegabook.client.export;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;

/** Danh sách mã voucher của một đợt để gửi nhà in hoặc trộn thư (mã đầy đủ, theo thứ tự tạo). */
public final class VoucherExcel {

	static final List<String> COLUMNS = List.of("STT", "Mã", "Trạng thái", "Nguồn", "Dùng từ ngày", "Dùng đến ngày",
			"Mã khách hàng", "Khách hàng", "Phát hành lúc", "Ghi chú phát hành", "Dùng lúc", "Hoá đơn",
			"Cửa hàng dùng", "Huỷ lúc", "Lí do huỷ");

	private VoucherExcel() {
	}

	public static ExcelTable table(VoucherExportDto export) {
		List<List<Object>> rows = new ArrayList<>();
		int index = 0;
		for (VoucherCodeDto code : export.codes()) {
			rows.add(Arrays.asList(++index, code.code(), code.status() == null ? "" : code.status().displayName(),
					code.source() == null ? "" : code.source().displayName(), code.validFrom(), code.validTo(),
					code.customerId(), code.customerName(), code.issuedAt(), code.issueNote(), code.usedAt(),
					code.usedOrderId(), code.usedStoreName(), code.cancelledAt(), code.cancelReason()));
		}
		String batchId = export.batch().batch().batchId();
		return new ExcelTable("Mã voucher đợt " + batchId + " - " + export.batch().batch().name(), COLUMNS, rows);
	}

	/** Tên file gợi ý, ví dụ "Voucher_VC151220260001.xlsx". */
	public static String fileName(String batchId) {
		return "Voucher_" + batchId + ".xlsx";
	}
}
