package com.omegabook.server.openapi;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;

/** Các record DTO của {@code omega-book-common} (đọc một lần khi dựng tài liệu OpenAPI). */
final class RecordTypes {

	private static final String DTO_PACKAGE = "com.omegabook.common.dto";
	private static volatile List<Class<?>> cache;

	private RecordTypes() {
	}

	static List<Class<?>> scan() {
		List<Class<?>> current = cache;
		if (current != null) {
			return current;
		}
		var scanner = new ClassPathScanningCandidateComponentProvider(false) {
			@Override
			protected boolean isCandidateComponent(
					org.springframework.beans.factory.annotation.AnnotatedBeanDefinition definition) {
				return definition.getMetadata().isIndependent();
			}
		};
		scanner.addIncludeFilter(new AssignableTypeFilter(Record.class));
		List<Class<?>> types = new ArrayList<>();
		for (BeanDefinition definition : scanner.findCandidateComponents(DTO_PACKAGE)) {
			try {
				types.add(ClassUtils.forName(definition.getBeanClassName(), RecordTypes.class.getClassLoader()));
			} catch (ClassNotFoundException | LinkageError e) {
				// bỏ qua lớp không nạp được
			}
		}
		cache = List.copyOf(types);
		return cache;
	}
}
