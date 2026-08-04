package com.omegabook.server.catalog;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Brand;
import com.omegabook.server.repository.BrandRepository;

import jakarta.persistence.EntityManager;

/** Quản lý thương hiệu. Bảng nhỏ nên tìm kiếm trả về toàn bộ kết quả, không phân trang. */
@Service
public class BrandService {

	private final BrandRepository brandRepository;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;

	public BrandService(BrandRepository brandRepository, CatalogMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager) {
		this.brandRepository = brandRepository;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
	}

	/** @param search mã bắt đầu bằng, hoặc tên/quốc gia chứa chuỗi này; rỗng để lấy tất cả */
	@Transactional(readOnly = true)
	public List<BrandDto> list(String search) {
		return brandRepository.findAll(Sort.by("brandId")).stream()
				.filter(brand -> matches(search, brand.getBrandId(), brand.getName(), brand.getCountry()))
				.map(mapper::toDto).toList();
	}

	@Transactional(readOnly = true)
	public BrandDto get(String brandId) {
		return mapper.toDto(find(brandId));
	}

	public BrandDto create(BrandRequest request) {
		return transactionRetry.execute(() -> {
			String prefix = CatalogIds.BRAND_PREFIX;
			String id = SequentialIds.next(prefix, brandRepository.findMaxId(prefix, CatalogIds.length(prefix)));
			Brand brand = new Brand(id, request.name().trim(), request.country().trim());
			entityManager.persist(brand);
			entityManager.flush();
			return mapper.toDto(brand);
		});
	}

	@Transactional
	public BrandDto update(String brandId, BrandRequest request) {
		Brand brand = find(brandId);
		brand.update(request.name().trim(), request.country().trim());
		return mapper.toDto(brand);
	}

	private Brand find(String brandId) {
		String id = Texts.normalizeId(brandId);
		return brandRepository.findById(id)
				.orElseThrow(() -> new ApiException(ApiErrorCode.BRAND_NOT_FOUND, "Không tìm thấy thương hiệu có mã " + id));
	}

	/**
	 * Mã bắt đầu bằng chuỗi tìm kiếm, hoặc một trong các trường còn lại chứa chuỗi đó (không phân biệt hoa thường và
	 * dấu tiếng Việt, giống tìm kiếm trong CSDL).
	 */
	static boolean matches(String search, String id, String... texts) {
		if (search == null || search.isBlank()) {
			return true;
		}
		String needle = Texts.fold(search.trim());
		if (Texts.fold(id).startsWith(needle)) {
			return true;
		}
		for (String text : texts) {
			if (text != null && Texts.fold(text).contains(needle)) {
				return true;
			}
		}
		return false;
	}
}
