package com.omegabook.server.access;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.omegabook.common.api.ApiPaths;

@Configuration
public class AccessWebConfig implements WebMvcConfigurer {

	private final AccessService accessService;

	public AccessWebConfig(AccessService accessService) {
		this.accessService = accessService;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new PermissionInterceptor(accessService)).addPathPatterns(ApiPaths.API + "/**");
	}
}
