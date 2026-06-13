package com.omegabook.server.staff;

import static com.omegabook.common.enums.Permission.ROLE_MANAGE;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.common.Paging;

@RestController
public class AccessAuditController {

	private final AccessAuditService service;

	public AccessAuditController(AccessAuditService service) {
		this.service = service;
	}

	/** @param employeeId lọc theo người bị thay đổi hoặc người thực hiện */
	@RequiresPermission(ROLE_MANAGE)
	@GetMapping(ApiPaths.ACCESS_AUDIT)
	public PageResponse<AccessAuditDto> search(@RequestParam(required = false) String employeeId,
			@RequestParam(required = false) String roleId, @RequestParam(required = false) AccessAuditAction action,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.search(employeeId, roleId, action, from, to, page, size);
	}
}
