package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Brand;

public interface BrandRepository extends JpaRepository<Brand, String>, JpaSpecificationExecutor<Brand> {

	@Query("select max(b.brandId) from Brand b where b.brandId like concat(:prefix, '%') "
			+ "and length(b.brandId) = :length")
	String findMaxId(String prefix, int length);
}
