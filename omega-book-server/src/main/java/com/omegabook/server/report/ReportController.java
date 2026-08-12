package com.omegabook.server.report;

import static com.omegabook.common.enums.Permission.REPORT_VIEW;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.ProductReportDto;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.ReportDocumentsDto;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.SlowMoversDto;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

/**
 * Thống kê. Bỏ trống {@code storeId} là mọi cửa hàng người xem có quyền; {@code from}, {@code to} là ngày (tính cả
 * hai đầu), tối đa {@value ReportPeriod#MAX_DAYS} ngày.
 */
@RestController
@RequiresPermission(REPORT_VIEW)
public class ReportController {

	private final ReportService service;

	public ReportController(ReportService service) {
		this.service = service;
	}

	@GetMapping(ApiPaths.REPORTS_SALES)
	public SalesReportDto sales(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "NONE") ReportCompare compare,
			@RequestParam(defaultValue = "DAY") ReportGrouping grouping) {
		return service.sales(CurrentEmployee.from(jwt), storeId, from, to, compare, grouping);
	}

	@GetMapping(ApiPaths.REPORTS_DOCUMENTS)
	public ReportDocumentsDto documents(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.documents(CurrentEmployee.from(jwt), storeId, from, to);
	}

	@GetMapping(ApiPaths.REPORTS_PRODUCTS)
	public ProductReportDto products(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.products(CurrentEmployee.from(jwt), storeId, from, to);
	}

	@GetMapping(ApiPaths.REPORTS_SLOW_MOVERS)
	public SlowMoversDto slowMovers(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId,
			@RequestParam(defaultValue = "90") int days) {
		return service.slowMovers(CurrentEmployee.from(jwt), storeId, days);
	}

	@GetMapping(ApiPaths.REPORTS_PROMOTIONS)
	public PromotionReportDto promotions(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.promotions(CurrentEmployee.from(jwt), storeId, from, to);
	}

	@GetMapping(ApiPaths.REPORTS_CUSTOMERS)
	public CustomerReportDto customers(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "NONE") ReportCompare compare) {
		return service.customers(CurrentEmployee.from(jwt), storeId, from, to, compare);
	}

	@GetMapping(ApiPaths.REPORTS_EMPLOYEES)
	public EmployeeReportDto employees(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.employees(CurrentEmployee.from(jwt), storeId, from, to);
	}

	/** Báo cáo voucher (giai đoạn 10): số liệu từng đợt, hoá đơn có và không có mã, tiền giảm theo thuế suất. */
	@GetMapping(ApiPaths.REPORTS_VOUCHERS)
	public VoucherReportDto vouchers(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return service.vouchers(CurrentEmployee.from(jwt), storeId, from, to);
	}
}
