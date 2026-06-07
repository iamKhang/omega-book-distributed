package com.omegabook.server.catalog;

import static com.omegabook.common.enums.Permission.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.server.common.Paging;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;

import jakarta.validation.Valid;

@RestController
public class CustomerController {

	private final CustomerService customerService;

	public CustomerController(CustomerService customerService) {
		this.customerService = customerService;
	}

	@AnyEmployee
	@GetMapping(value = ApiPaths.CUSTOMERS, params = "!phone")
	public PageResponse<CustomerDto> search(@RequestParam(required = false) String search,
			@RequestParam(required = false) Gender gender, @RequestParam(required = false) CustomerRank rank,
			@RequestParam(required = false) AgeGroup ageGroup, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return customerService.search(new CustomerFilter(search, gender, rank, ageGroup), page, size);
	}

	/** Tra cứu chính xác theo số điện thoại (màn hình bán hàng). */
	@AnyEmployee
	@GetMapping(value = ApiPaths.CUSTOMERS, params = "phone")
	public CustomerDto customerByPhone(@RequestParam String phone) {
		return customerService.findByPhone(phone);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.CUSTOMERS_DEFAULT)
	public CustomerDto defaultCustomer() {
		return customerService.defaultCustomer();
	}

	@AnyEmployee
	@GetMapping(ApiPaths.CUSTOMERS + "/{customerId}")
	public CustomerDto customer(@PathVariable String customerId) {
		return customerService.get(customerId);
	}

	@RequiresPermission(CUSTOMER_EDIT)
	@PostMapping(ApiPaths.CUSTOMERS)
	@ResponseStatus(HttpStatus.CREATED)
	public CustomerDto create(@Valid @RequestBody CustomerRequest request) {
		return customerService.create(request);
	}

	@RequiresPermission(CUSTOMER_EDIT)
	@PutMapping(ApiPaths.CUSTOMERS + "/{customerId}")
	public CustomerDto update(@PathVariable String customerId, @Valid @RequestBody CustomerRequest request) {
		return customerService.update(customerId, request);
	}
}
