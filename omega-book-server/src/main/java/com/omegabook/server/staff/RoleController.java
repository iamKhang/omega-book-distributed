package com.omegabook.server.staff;

import static com.omegabook.common.enums.Permission.ACCESS_ASSIGN;
import static com.omegabook.common.enums.Permission.ROLE_MANAGE;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

import jakarta.validation.Valid;

@RestController
public class RoleController {

	private final RoleService service;

	public RoleController(RoleService service) {
		this.service = service;
	}

	/** Người phân công cũng cần xem danh sách vai trò để chọn. */
	@RequiresPermission({ ROLE_MANAGE, ACCESS_ASSIGN })
	@GetMapping(ApiPaths.ROLES)
	public List<RoleDto> list() {
		return service.list();
	}

	@RequiresPermission({ ROLE_MANAGE, ACCESS_ASSIGN })
	@GetMapping(ApiPaths.ROLES + "/{roleId}")
	public RoleDto get(@PathVariable String roleId) {
		return service.get(roleId);
	}

	@RequiresPermission(ROLE_MANAGE)
	@PostMapping(ApiPaths.ROLES)
	@ResponseStatus(HttpStatus.CREATED)
	public RoleDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RoleRequest request) {
		return service.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(ROLE_MANAGE)
	@PutMapping(ApiPaths.ROLES + "/{roleId}")
	public RoleDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String roleId,
			@Valid @RequestBody RoleRequest request) {
		return service.update(CurrentEmployee.from(jwt), roleId, request);
	}

	@RequiresPermission(ROLE_MANAGE)
	@DeleteMapping(ApiPaths.ROLES + "/{roleId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String roleId) {
		service.delete(CurrentEmployee.from(jwt), roleId);
	}
}
