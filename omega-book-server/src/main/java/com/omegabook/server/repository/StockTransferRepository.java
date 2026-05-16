package com.omegabook.server.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.common.enums.TransferStatus;
import com.omegabook.server.domain.StockTransfer;

import jakarta.persistence.LockModeType;

public interface StockTransferRepository extends JpaRepository<StockTransfer, String>,
		JpaSpecificationExecutor<StockTransfer> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from StockTransfer t where t.transferId = :transferId")
	Optional<StockTransfer> findForUpdate(String transferId);

	/** Số lượng một sản phẩm đang nằm trên các phiếu chuyển ở trạng thái {@code status}. */
	@Query("""
			select coalesce(sum(d.quantity), 0) from StockTransferDetail d
			where d.id.productId = :productId and d.transfer.status = :status
			""")
	long quantityWithStatus(String productId, TransferStatus status);
}
