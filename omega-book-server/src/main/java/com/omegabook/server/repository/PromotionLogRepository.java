package com.omegabook.server.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.PromotionLog;

public interface PromotionLogRepository extends JpaRepository<PromotionLog, Long> {

	/** Lịch sử của một chương trình, mới nhất trước. */
	@Query("""
			select l from PromotionLog l left join fetch l.employee
			where l.promotionId = :promotionId
			order by l.createdAt desc, l.id desc
			""")
	List<PromotionLog> findHistory(String promotionId);
}
