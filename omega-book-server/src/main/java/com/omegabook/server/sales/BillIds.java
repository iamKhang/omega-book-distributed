package com.omegabook.server.sales;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.repository.BillRepository;

/** Mã hóa đơn: HD + ddMMyyyy + 4 chữ số (dùng chung cho hóa đơn đã thanh toán và đơn tạm). */
@Component
class BillIds {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("ddMMyyyy");

	private final BillRepository billRepository;

	BillIds(BillRepository billRepository) {
		this.billRepository = billRepository;
	}

	String next(LocalDateTime now) {
		String prefix = "HD" + DATE.format(now);
		List<String> last = billRepository.findIdsWithPrefix(prefix, Limit.of(1));
		return SequentialIds.next(prefix, last.isEmpty() ? null : last.get(0));
	}
}
