package com.omegabook.server.orders;

import static com.omegabook.common.enums.Permission.*;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.server.common.Paging;
import com.omegabook.server.access.RequiresPermission;

@RestController
public class BillController {

	private final BillService billService;

	public BillController(BillService billService) {
		this.billService = billService;
	}

	@RequiresPermission(BILL_VIEW)
	@GetMapping(ApiPaths.BILLS)
	public PageResponse<BillSummaryDto> search(@RequestParam(required = false) String orderId,
			@RequestParam(required = false) String customer, @RequestParam(required = false) String employeeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) Double minTotal, @RequestParam(required = false) Double maxTotal,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return billService.search(new BillFilter(orderId, customer, employeeId, from, to, minTotal, maxTotal), page,
				size);
	}

	@RequiresPermission(BILL_VIEW)
	@GetMapping(ApiPaths.BILLS + "/{orderId}")
	public BillDto bill(@PathVariable String orderId) {
		return billService.get(orderId);
	}
}
