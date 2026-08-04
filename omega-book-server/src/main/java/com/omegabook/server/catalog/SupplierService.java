package com.omegabook.server.catalog;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Supplier;
import com.omegabook.server.repository.SupplierRepository;

import jakarta.persistence.EntityManager;

/** Quản lý nhà cung cấp. Thêm/sửa chỉ dành cho cửa hàng trưởng (xem SecurityConfig). */
@Service
public class SupplierService {

	private final SupplierRepository supplierRepository;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;

	public SupplierService(SupplierRepository supplierRepository, CatalogMapper mapper,
			TransactionRetry transactionRetry, EntityManager entityManager) {
		this.supplierRepository = supplierRepository;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
	}

	/** @param search mã bắt đầu bằng, hoặc tên/địa chỉ chứa chuỗi này; rỗng để lấy tất cả */
	@Transactional(readOnly = true)
	public List<SupplierDto> list(String search) {
		return supplierRepository.findAll(Sort.by("supplierId")).stream()
				.filter(supplier -> BrandService.matches(search, supplier.getSupplierId(), supplier.getName(),
						supplier.getAddress()))
				.map(mapper::toDto).toList();
	}

	@Transactional(readOnly = true)
	public SupplierDto get(String supplierId) {
		return mapper.toDto(find(supplierId));
	}

	public SupplierDto create(SupplierRequest request) {
		return transactionRetry.execute(() -> {
			String prefix = CatalogIds.SUPPLIER_PREFIX;
			String id = SequentialIds.next(prefix,
					supplierRepository.findMaxId(prefix, CatalogIds.length(prefix)));
			Supplier supplier = new Supplier(id);
			apply(supplier, request);
			entityManager.persist(supplier);
			entityManager.flush();
			return mapper.toDto(supplier);
		});
	}

	@Transactional
	public SupplierDto update(String supplierId, SupplierRequest request) {
		Supplier supplier = find(supplierId);
		apply(supplier, request);
		return mapper.toDto(supplier);
	}

	private static void apply(Supplier supplier, SupplierRequest request) {
		supplier.update(request.name().trim(), request.address().trim(), blankToNull(request.phone()),
				blankToNull(request.email()), blankToNull(request.taxCode()), request.defaultDiscount(),
				request.paymentTermDays());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private Supplier find(String supplierId) {
		String id = Texts.normalizeId(supplierId);
		return supplierRepository.findById(id).orElseThrow(
				() -> new ApiException(ApiErrorCode.SUPPLIER_NOT_FOUND, "Không tìm thấy nhà cung cấp có mã " + id));
	}
}
