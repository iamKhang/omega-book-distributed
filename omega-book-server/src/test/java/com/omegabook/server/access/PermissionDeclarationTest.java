package com.omegabook.server.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Mọi endpoint của ứng dụng phải khai báo quyền. Endpoint quên khai báo vẫn bị {@link PermissionInterceptor} chặn
 * lúc chạy, test này bắt lỗi đó sớm.
 */
class PermissionDeclarationTest {

	@Test
	void everyEndpointDeclaresItsPermission() throws Exception {
		var scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
		List<String> endpoints = new ArrayList<>();
		List<String> undeclared = new ArrayList<>();
		for (BeanDefinition definition : scanner.findCandidateComponents(PermissionInterceptor.APPLICATION_PACKAGE)) {
			Class<?> type = ClassUtils.forName(definition.getBeanClassName(), getClass().getClassLoader());
			for (Method method : type.getDeclaredMethods()) {
				if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) {
					continue;
				}
				endpoints.add(type.getSimpleName() + "." + method.getName());
				if (!declared(method, type)) {
					undeclared.add(type.getSimpleName() + "." + method.getName());
				}
			}
		}

		assertThat(endpoints).hasSizeGreaterThan(50);
		assertThat(undeclared).as("Endpoint chưa khai báo quyền").isEmpty();
	}

	private static boolean declared(Method method, Class<?> type) {
		for (var annotation : List.of(RequiresPermission.class, AnyEmployee.class, PublicEndpoint.class)) {
			if (AnnotatedElementUtils.hasAnnotation(method, annotation)
					|| AnnotatedElementUtils.hasAnnotation(type, annotation)) {
				return true;
			}
		}
		return false;
	}
}
