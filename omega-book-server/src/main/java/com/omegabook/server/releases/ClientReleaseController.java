package com.omegabook.server.releases;

import static com.omegabook.common.enums.Permission.CLIENT_RELEASE_MANAGE;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.release.ClientPlatformPolicyDto;
import com.omegabook.common.dto.release.ClientReleaseAuditDto;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.dto.release.ClientReleaseDto;
import com.omegabook.common.dto.release.ClientReleaseOverviewDto;
import com.omegabook.common.dto.release.ClientUsageDto;
import com.omegabook.common.dto.release.MinimumVersionRequest;
import com.omegabook.common.dto.release.WithdrawReleaseRequest;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Paging;

import jakarta.validation.Valid;

/** Quản trị phiên bản máy quầy; mọi endpoint cần quyền {@code CLIENT_RELEASE_MANAGE}. */
@RestController
public class ClientReleaseController {

	private final ClientReleaseService service;

	public ClientReleaseController(ClientReleaseService service) {
		this.service = service;
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@GetMapping(ApiPaths.ADMIN_CLIENT_RELEASES)
	public List<ClientReleaseDto> list(@RequestParam(required = false) String platform) {
		return service.list(platform);
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@GetMapping(ApiPaths.ADMIN_CLIENT_RELEASES + "/{id:\\d+}")
	public ClientReleaseDetailDto get(@PathVariable long id) {
		return service.get(id);
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@PostMapping(path = ApiPaths.ADMIN_CLIENT_RELEASES, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public ClientReleaseDetailDto upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
		return service.upload(CurrentEmployee.from(jwt), file);
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@PostMapping(ApiPaths.ADMIN_CLIENT_RELEASES + "/{id:\\d+}" + ApiPaths.PUBLISH)
	public ClientReleaseDetailDto publish(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return service.publish(CurrentEmployee.from(jwt), id);
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@PostMapping(ApiPaths.ADMIN_CLIENT_RELEASES + "/{id:\\d+}" + ApiPaths.WITHDRAW)
	public ClientReleaseDetailDto withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@Valid @RequestBody WithdrawReleaseRequest request) {
		return service.withdraw(CurrentEmployee.from(jwt), id, request.reason());
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@DeleteMapping(ApiPaths.ADMIN_CLIENT_RELEASES + "/{id:\\d+}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		service.delete(CurrentEmployee.from(jwt), id);
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@GetMapping(ApiPaths.CLIENT_RELEASE_POLICY)
	public ClientReleaseOverviewDto overview() {
		return service.overview();
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@PutMapping(ApiPaths.CLIENT_RELEASE_MINIMUM + "/{platform}")
	public ClientPlatformPolicyDto setMinimum(@AuthenticationPrincipal Jwt jwt, @PathVariable String platform,
			@RequestBody MinimumVersionRequest request) {
		return service.setMinimum(CurrentEmployee.from(jwt), platform, request.minimumVersion());
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@GetMapping(ApiPaths.CLIENT_RELEASE_USAGE)
	public List<ClientUsageDto> usage() {
		return service.usage();
	}

	@RequiresPermission(CLIENT_RELEASE_MANAGE)
	@GetMapping(ApiPaths.CLIENT_RELEASE_HISTORY)
	public PageResponse<ClientReleaseAuditDto> history(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return service.history(page, size);
	}
}
