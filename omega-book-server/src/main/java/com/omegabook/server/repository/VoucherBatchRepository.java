package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.VoucherBatch;

import jakarta.persistence.LockModeType;

public interface VoucherBatchRepository
		extends JpaRepository<VoucherBatch, String>, JpaSpecificationExecutor<VoucherBatch> {

	/** Khoá ghi dòng đợt: sửa, kích hoạt, dừng, xoá, sinh và nhập mã (đếm số mã của đợt). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from VoucherBatch b where b.batchId = :batchId")
	Optional<VoucherBatch> findForUpdate(String batchId);

	/**
	 * Khoá đọc dòng đợt ({@code FOR SHARE}): phát hành, huỷ mã và thanh toán có dùng mã. Nhiều giao dịch cùng giữ
	 * được, nhưng chờ (và chặn) giao dịch đang sửa hay dừng đợt.
	 */
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select b from VoucherBatch b where b.batchId = :batchId")
	Optional<VoucherBatch> findForShare(String batchId);
}
