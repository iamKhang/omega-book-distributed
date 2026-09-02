package com.omegabook.server.payments.gateway;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.json.JsonMapper;

/** Bỏ chữ kí, khoá khỏi nội dung trước khi ghi nhật ký. */
public final class Sanitizer {

	private static final Set<String> SECRET_KEYS = Set.of("signature", "accesskey", "secretkey", "checksumkey",
			"apikey", "x-api-key", "x-client-id", "clientid", "password", "token");

	private Sanitizer() {
	}

	public static Map<String, Object> clean(Map<String, ?> map) {
		Map<String, Object> result = new LinkedHashMap<>();
		if (map == null) {
			return result;
		}
		map.forEach((key, value) -> {
			if (SECRET_KEYS.contains(key.toLowerCase(Locale.ROOT))) {
				result.put(key, "***");
			} else {
				result.put(key, cleanValue(value));
			}
		});
		return result;
	}

	@SuppressWarnings("unchecked")
	private static Object cleanValue(Object value) {
		if (value instanceof Map<?, ?> map) {
			return clean((Map<String, ?>) map);
		}
		if (value instanceof List<?> list) {
			return list.stream().map(Sanitizer::cleanValue).toList();
		}
		return value;
	}

	public static String json(JsonMapper json, Map<String, ?> map) {
		try {
			return json.writeValueAsString(clean(map));
		} catch (RuntimeException e) {
			return "{}";
		}
	}
}
