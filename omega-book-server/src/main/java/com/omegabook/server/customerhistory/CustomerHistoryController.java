package com.omegabook.server.customerhistory;

import static com.omegabook.common.enums.Permission.*;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.customerhistory.CustomerBillDto;
import com.omegabook.common.dto.customerhistory.CustomerPurchaseSummaryDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.common.Paging;

/**
 * Lịch sử mua hàng của khách (chỉ bản web). Cùng quyền với tra cứu hoá đơn ({@code BILL_VIEW}) và xem đơn đổi trả
 * ({@code RETURN_VIEW}); như hai danh sách đó, xem được hoá đơn của mọi cửa hàng.
 */
@RestController
public class CustomerHistoryController {

	private final CustomerHistoryService service;

	public CustomerHistoryController(CustomerHistoryService service) {
		this.service = service;
	}

	@RequiresPermission(BILL_VIEW)
	@GetMapping(ApiPaths.CUSTOMERS + "/{customerId}" + ApiPaths.CUSTOMER_HISTORY_SUMMARY)
	public CustomerPurchaseSummaryDto historySummary(@PathVariable String customerId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.summary(customerId, from, to);
	}

	@RequiresPermission(BILL_VIEW)
	@GetMapping(ApiPaths.CUSTOMERS + "/{customerId}" + ApiPaths.CUSTOMER_BILLS)
	public PageResponse<CustomerBillDto> customerBills(@PathVariable String customerId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.bills(customerId, from, to, page, size);
	}

	@RequiresPermission(RETURN_VIEW)
	@GetMapping(ApiPaths.CUSTOMERS + "/{customerId}" + ApiPaths.CUSTOMER_RETURNS)
	public PageResponse<ReturnOrderSummaryDto> customerReturns(@PathVariable String customerId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.returns(customerId, from, to, page, size);
	}
}
