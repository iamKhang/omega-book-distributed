package com.omegabook.server.catalog;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.ProductRepository;

import java.util.Map;

/** Tra cứu sản phẩm và khách hàng cho màn hình bán hàng. */
@RestController
@Transactional(readOnly = true)
public class CatalogController {

	private final ProductRepository productRepository;
	private final CustomerRepository customerRepository;
	private final CatalogMapper mapper;
	private final String defaultCustomerId;

	public CatalogController(ProductRepository productRepository, CustomerRepository customerRepository,
			CatalogMapper mapper, OmegaProperties properties) {
		this.productRepository = productRepository;
		this.customerRepository = customerRepository;
		this.mapper = mapper;
		this.defaultCustomerId = properties.sales().defaultCustomerId();
	}

	@GetMapping(ApiPaths.PRODUCTS + "/{productId}")
	public ProductDto product(@PathVariable String productId) {
		String id = productId.trim();
		return productRepository.findById(id).map(product -> mapper.toDto(product, null))
				.orElseThrow(() -> new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND,
						"Không tìm thấy sản phẩm có mã " + id, Map.of("productId", id)));
	}

	@GetMapping(value = ApiPaths.CUSTOMERS, params = "phone")
	public CustomerDto customerByPhone(@RequestParam String phone) {
		String normalized = phone.replaceAll("\\D", "");
		return customerRepository.findFirstByPhoneNumberOrderByCustomerIdAsc(normalized).map(mapper::toDto)
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND,
						"Không tìm thấy khách hàng có số điện thoại \"" + normalized + "\""));
	}

	@GetMapping(ApiPaths.CUSTOMERS_DEFAULT)
	public CustomerDto defaultCustomer() {
		return customerRepository.findById(defaultCustomerId).map(mapper::toDto)
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND,
						"CSDL chưa có khách hàng mặc định " + defaultCustomerId));
	}
}
