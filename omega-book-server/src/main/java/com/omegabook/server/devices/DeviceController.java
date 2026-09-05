package com.omegabook.server.devices;

import static com.omegabook.common.enums.Permission.DEVICE_MANAGE;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.device.CurrentDeviceDto;
import com.omegabook.common.dto.device.DeviceDto;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Máy quầy web (trình duyệt được đăng kí làm một quầy thu ngân). */
@RestController
public class DeviceController {

	private final DeviceService service;

	public DeviceController(DeviceService service) {
		this.service = service;
	}

	@RequiresPermission(DEVICE_MANAGE)
	@GetMapping(ApiPaths.DEVICES)
	@Operation(summary = "Máy quầy web của các cửa hàng được quản lý (mặc định chưa thu hồi)")
	public List<DeviceDto> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String storeId,
			@RequestParam(defaultValue = "false") boolean includeRevoked) {
		return service.list(CurrentEmployee.from(jwt), storeId, includeRevoked);
	}

	@RequiresPermission(DEVICE_MANAGE)
	@PostMapping(ApiPaths.DEVICES)
	@Operation(summary = "Đăng kí trình duyệt đang gọi làm một quầy", description = "Máy chủ đặt cookie mã máy "
			+ "(HttpOnly, SameSite=Strict, Path=/api); mã không có trong thân trả về.")
	public ResponseEntity<DeviceDto> register(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody RegisterDeviceRequest request, HttpServletRequest http) {
		DeviceService.Registration registration = service.register(CurrentEmployee.from(jwt), request,
				service.token(http), http.getHeader(HttpHeaders.USER_AGENT));
		return ResponseEntity.status(HttpStatus.CREATED).header(HttpHeaders.SET_COOKIE,
				service.cookie(registration.token())).body(registration.device());
	}

	@RequiresPermission(DEVICE_MANAGE)
	@PostMapping(ApiPaths.DEVICES + "/{deviceId}" + ApiPaths.REVOKE)
	@Operation(summary = "Thu hồi máy quầy web (mã máy không dùng được nữa)")
	public DeviceDto revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable long deviceId) {
		return service.revoke(CurrentEmployee.from(jwt), deviceId);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.DEVICES_CURRENT)
	@Operation(summary = "Máy quầy của trình duyệt đang gọi (theo cookie mã máy)")
	public CurrentDeviceDto current(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
		return service.current(CurrentEmployee.from(jwt), http);
	}
}
