package com.omegabook.server.staff;

import static com.omegabook.common.enums.Permission.ACCESS_ASSIGN;
import static com.omegabook.common.enums.Permission.EMPLOYEE_MANAGE;
import static com.omegabook.common.enums.Permission.EMPLOYEE_VIEW;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.EmployeeSummaryDto;
import com.omegabook.common.dto.staff.PasswordResetDto;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

@RestController
public class EmployeeController {

	private final EmployeeService employeeService;
	private final EmployeeAccessService accessService;

	public EmployeeController(EmployeeService employeeService, EmployeeAccessService accessService) {
		this.employeeService = employeeService;
		this.accessService = accessService;
	}

	/** @param active {@code true} đang làm việc, {@code false} đã thôi việc, bỏ trống = tất cả */
	@RequiresPermission(EMPLOYEE_VIEW)
	@GetMapping(ApiPaths.EMPLOYEES)
	public PageResponse<EmployeeSummaryDto> search(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String q, @RequestParam(required = false) String storeId,
			@RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return employeeService.search(CurrentEmployee.from(jwt), q, storeId, active, page, size);
	}

	/** Ai cũng xem được hồ sơ của mình; hồ sơ người khác cần quyền xem nhân viên (kiểm tra trong service). */
	@AnyEmployee
	@GetMapping(ApiPaths.EMPLOYEES + "/{employeeId}")
	public EmployeeDetailDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String employeeId) {
		return employeeService.get(CurrentEmployee.from(jwt), employeeId);
	}

	@RequiresPermission(EMPLOYEE_MANAGE)
	@PostMapping(ApiPaths.EMPLOYEES)
	@ResponseStatus(HttpStatus.CREATED)
	public EmployeeCreatedDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EmployeeRequest request) {
		return employeeService.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(EMPLOYEE_MANAGE)
	@PutMapping(ApiPaths.EMPLOYEES + "/{employeeId}")
	public EmployeeDetailDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String employeeId,
			@Valid @RequestBody EmployeeRequest request) {
		return employeeService.update(CurrentEmployee.from(jwt), employeeId, request);
	}

	@RequiresPermission(EMPLOYEE_MANAGE)
	@PostMapping(ApiPaths.EMPLOYEES + "/{employeeId}" + ApiPaths.RESET_PASSWORD)
	public PasswordResetDto resetPassword(@AuthenticationPrincipal Jwt jwt, @PathVariable String employeeId) {
		return employeeService.resetPassword(CurrentEmployee.from(jwt), employeeId);
	}

	/** Ai cũng xem được quyền của mình; của người khác cần quyền xem nhân viên hoặc phân công (kiểm tra trong service). */
	@AnyEmployee
	@GetMapping(ApiPaths.EMPLOYEES + "/{employeeId}" + ApiPaths.ACCESS)
	public EmployeeAccessDto access(@AuthenticationPrincipal Jwt jwt, @PathVariable String employeeId) {
		return accessService.get(CurrentEmployee.from(jwt), employeeId);
	}

	@RequiresPermission(ACCESS_ASSIGN)
	@PutMapping(ApiPaths.EMPLOYEES + "/{employeeId}" + ApiPaths.ACCESS)
	public EmployeeAccessDto updateAccess(@AuthenticationPrincipal Jwt jwt, @PathVariable String employeeId,
			@Valid @RequestBody AccessRequest request) {
		return accessService.update(CurrentEmployee.from(jwt), employeeId, request);
	}
}
