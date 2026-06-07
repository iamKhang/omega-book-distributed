package com.omegabook.server.access;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Kiểm tra quyền khai báo trên endpoint trước khi gọi controller. Mặc định cấm: endpoint của ứng dụng không khai
 * báo {@link RequiresPermission}, {@link AnyEmployee} hay {@link PublicEndpoint} thì bị từ chối.
 */
public class PermissionInterceptor implements HandlerInterceptor {

	private static final Logger LOGGER = LoggerFactory.getLogger(PermissionInterceptor.class);
	static final String APPLICATION_PACKAGE = "com.omegabook.server";

	private final AccessService accessService;

	public PermissionInterceptor(AccessService accessService) {
		this.accessService = accessService;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (!(handler instanceof HandlerMethod method)
				|| !method.getBeanType().getPackageName().startsWith(APPLICATION_PACKAGE)) {
			return true;
		}
		if (find(method, PublicEndpoint.class) != null) {
			return true;
		}
		RequiresPermission required = find(method, RequiresPermission.class);
		if (required == null && find(method, AnyEmployee.class) == null) {
			LOGGER.error("Endpoint {} chưa khai báo quyền", method);
			throw new ApiException(ApiErrorCode.ACCESS_DENIED, "Chức năng chưa được khai báo quyền");
		}
		CurrentEmployee current = currentEmployee();
		if (required != null) {
			accessService.require(current, required.value());
		}
		return true;
	}

	static <A extends java.lang.annotation.Annotation> A find(HandlerMethod method, Class<A> type) {
		A annotation = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), type);
		return annotation != null ? annotation : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), type);
	}

	private static CurrentEmployee currentEmployee() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
			throw new ApiException(ApiErrorCode.UNAUTHENTICATED);
		}
		return CurrentEmployee.from(jwt);
	}
}
