package com.omegabook.server.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.VoucherAction;
import com.omegabook.server.domain.VoucherEvent;

public interface VoucherEventRepository extends JpaRepository<VoucherEvent, Long> {

	/** Nhật ký của đợt (thao tác trên cả đợt và dòng tóm tắt thao tác trên nhiều mã). */
	Page<VoucherEvent> findByBatchIdAndCodeIdIsNull(String batchId, Pageable pageable);

	/** Nhật ký của một mã, cũ trước. */
	@Query("select e from VoucherEvent e left join fetch e.employee where e.codeId = :codeId "
			+ "order by e.occurredAt, e.id")
	List<VoucherEvent> findByCode(Long codeId);

	/** Dòng tóm tắt lần sinh hoặc nhập đã tạo ra mã (cùng thời điểm với {@code VoucherCode.createdAt}). */
	Optional<VoucherEvent> findFirstByBatchIdAndCodeIdIsNullAndActionInAndOccurredAt(String batchId,
			Collection<VoucherAction> actions, LocalDateTime occurredAt);

	@Modifying
	@Query("delete from VoucherEvent e where e.batchId = :batchId")
	int deleteByBatch(String batchId);
}
