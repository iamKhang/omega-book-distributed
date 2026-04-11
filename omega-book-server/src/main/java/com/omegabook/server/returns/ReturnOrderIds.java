package com.omegabook.server.returns;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.repository.ReturnOrderRepository;

/** Mã đơn đổi trả: HDT + ddMMyyyy + 4 chữ số (giống hệ thống cũ). */
@Component
class ReturnOrderIds {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("ddMMyyyy");

	private final ReturnOrderRepository returnOrderRepository;

	ReturnOrderIds(ReturnOrderRepository returnOrderRepository) {
		this.returnOrderRepository = returnOrderRepository;
	}

	String next(LocalDateTime now) {
		String prefix = "HDT" + DATE.format(now);
		List<String> last = returnOrderRepository.findIdsWithPrefix(prefix, Limit.of(1));
		return SequentialIds.next(prefix, last.isEmpty() ? null : last.get(0));
	}
}
