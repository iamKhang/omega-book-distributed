package com.omegabook.server.admin;

import static com.omegabook.common.enums.Permission.STORE_MANAGE;
import static com.omegabook.common.enums.Permission.SYSTEM_SETTINGS;

import java.util.List;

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
import com.omegabook.common.dto.admin.CatalogLimitsDto;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.CompanyInfoRequest;
import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreAuditDto;
import com.omegabook.common.dto.admin.StoreDeactivationDto;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.common.dto.admin.StoreStatusRequest;
import com.omegabook.common.dto.admin.SystemSettingAuditDto;
import com.omegabook.common.dto.admin.SystemSettingDto;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

/**
 * Quản trị hệ thống: cửa hàng ({@code STORE_MANAGE}), cài đặt hệ thống và thông tin doanh nghiệp
 * ({@code SYSTEM_SETTINGS}). Danh sách cửa hàng để chọn ({@code GET /api/stores}), thông tin doanh nghiệp để in và giới
 * hạn ảnh thì ai đăng nhập cũng đọc được.
 */
@RestController
public class AdminController {

	private final StoreAdminService stores;
	private final SystemSettingsService settings;

	public AdminController(StoreAdminService stores, SystemSettingsService settings) {
		this.stores = stores;
		this.settings = settings;
	}

	// ---------------------------------------------------------------- cửa hàng

	@RequiresPermission(STORE_MANAGE)
	@GetMapping(ApiPaths.ADMIN_STORES)
	public List<StoreAdminDto> stores() {
		return stores.list();
	}

	@RequiresPermission(STORE_MANAGE)
	@GetMapping(ApiPaths.ADMIN_STORES + "/{storeId}")
	public StoreAdminDto store(@PathVariable String storeId) {
		return stores.get(storeId);
	}

	@RequiresPermission(STORE_MANAGE)
	@PostMapping(ApiPaths.ADMIN_STORES)
	@ResponseStatus(HttpStatus.CREATED)
	public StoreAdminDto createStore(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StoreRequest request) {
		return stores.create(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(STORE_MANAGE)
	@PutMapping(ApiPaths.ADMIN_STORES + "/{storeId}")
	public StoreAdminDto updateStore(@AuthenticationPrincipal Jwt jwt, @PathVariable String storeId,
			@Valid @RequestBody StoreRequest request) {
		return stores.update(CurrentEmployee.from(jwt), storeId, request);
	}

	@RequiresPermission(STORE_MANAGE)
	@PutMapping(ApiPaths.ADMIN_STORES + "/{storeId}" + ApiPaths.STATUS)
	public StoreAdminDto setStoreStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String storeId,
			@Valid @RequestBody StoreStatusRequest request) {
		return stores.setStatus(CurrentEmployee.from(jwt), storeId, request);
	}

	@RequiresPermission(STORE_MANAGE)
	@GetMapping(ApiPaths.ADMIN_STORES + "/{storeId}" + ApiPaths.DEACTIVATION)
	public StoreDeactivationDto deactivation(@PathVariable String storeId) {
		return stores.deactivation(storeId);
	}

	@RequiresPermission(STORE_MANAGE)
	@GetMapping(ApiPaths.ADMIN_STORES + "/{storeId}" + ApiPaths.HISTORY)
	public List<StoreAuditDto> storeHistory(@PathVariable String storeId) {
		return stores.history(storeId);
	}

	// ---------------------------------------------------------------- cài đặt hệ thống

	@RequiresPermission(SYSTEM_SETTINGS)
	@GetMapping(ApiPaths.ADMIN_SETTINGS)
	public List<SystemSettingDto> settings() {
		return settings.list();
	}

	@RequiresPermission(SYSTEM_SETTINGS)
	@PutMapping(ApiPaths.ADMIN_SETTINGS)
	public List<SystemSettingDto> updateSettings(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody SystemSettingsRequest request) {
		return settings.update(CurrentEmployee.from(jwt), request);
	}

	@RequiresPermission(SYSTEM_SETTINGS)
	@GetMapping(ApiPaths.ADMIN_SETTINGS + ApiPaths.HISTORY)
	public PageResponse<SystemSettingAuditDto> settingsHistory(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return settings.history(page, size);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.CATALOG_LIMITS)
	public CatalogLimitsDto catalogLimits() {
		return settings.catalogLimits();
	}

	// ---------------------------------------------------------------- thông tin doanh nghiệp

	@AnyEmployee
	@GetMapping(ApiPaths.COMPANY)
	public CompanyInfoDto company() {
		return settings.company();
	}

	@RequiresPermission(SYSTEM_SETTINGS)
	@PutMapping(ApiPaths.COMPANY)
	public CompanyInfoDto updateCompany(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CompanyInfoRequest request) {
		return settings.updateCompany(CurrentEmployee.from(jwt), request);
	}
}
