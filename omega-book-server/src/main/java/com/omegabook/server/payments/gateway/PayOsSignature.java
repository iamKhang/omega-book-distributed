package com.omegabook.server.payments.gateway;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.JsonNode;

/**
 * Chữ kí của payOS, làm đúng như thư viện chính thức (payos-lib-golang, {@code internal/crypto}):
 * <ul>
 * <li>Tạo link: HMAC-SHA256 hex của
 * {@code amount=..&cancelUrl=..&description=..&orderCode=..&returnUrl=..} (không mã hoá URL).</li>
 * <li>Webhook và dữ liệu trả về ({@code data}): các khoá xếp theo bảng chữ cái, nối {@code khoá=giá trị} bằng
 * {@code &}; {@code null} thành chuỗi rỗng, số in như Go {@code FormatFloat(v,'f',-1)}, chuỗi giữ nguyên, mảng / đối
 * tượng in JSON như Go {@code json.Marshal} (khoá xếp theo bảng chữ cái, escape {@code < > &}).</li>
 * </ul>
 */
public final class PayOsSignature {

	private PayOsSignature() {
	}

	public static String paymentRequest(String checksumKey, long amount, String cancelUrl, String description,
			long orderCode, String returnUrl) {
		String data = "amount=" + amount + "&cancelUrl=" + cancelUrl + "&description=" + description + "&orderCode="
				+ orderCode + "&returnUrl=" + returnUrl;
		return Hmac.sha256Hex(checksumKey, data);
	}

	/** Chuỗi được kí của một đối tượng {@code data}. */
	public static String sortedData(JsonNode data) {
		List<String> keys = new ArrayList<>(data.propertyNames());
		keys.sort(null);
		StringBuilder out = new StringBuilder();
		for (String key : keys) {
			if (!out.isEmpty()) {
				out.append('&');
			}
			JsonNode value = data.get(key);
			out.append(key).append('=');
			if (value == null || value.isNull() || value.isMissingNode()) {
				continue;
			}
			if (value.isString()) {
				out.append(value.asString());
			} else if (value.isNumber()) {
				out.append(number(value.decimalValue()));
			} else {
				goJson(value, out);
			}
		}
		return out.toString();
	}

	public static String sign(String checksumKey, JsonNode data) {
		return Hmac.sha256Hex(checksumKey, sortedData(data));
	}

	/** Như Go {@code strconv.FormatFloat(v, 'f', -1, 64)} (Go đọc mọi số JSON thành float64). */
	static String number(BigDecimal value) {
		double asDouble = value.doubleValue();
		BigDecimal shortest = new BigDecimal(Double.toString(asDouble));
		String plain = shortest.stripTrailingZeros().toPlainString();
		return plain.equals("-0") ? "0" : plain;
	}

	/** Như Go {@code json.Marshal} của giá trị đã đọc thành {@code interface{}}. */
	static void goJson(JsonNode node, StringBuilder out) {
		if (node == null || node.isNull() || node.isMissingNode()) {
			out.append("null");
		} else if (node.isObject()) {
			List<Map.Entry<String, JsonNode>> entries = new ArrayList<>(node.properties());
			entries.sort(Map.Entry.comparingByKey());
			out.append('{');
			boolean first = true;
			for (Map.Entry<String, JsonNode> entry : entries) {
				if (!first) {
					out.append(',');
				}
				first = false;
				goString(entry.getKey(), out);
				out.append(':');
				goJson(entry.getValue(), out);
			}
			out.append('}');
		} else if (node.isArray()) {
			out.append('[');
			for (int i = 0; i < node.size(); i++) {
				if (i > 0) {
					out.append(',');
				}
				goJson(node.get(i), out);
			}
			out.append(']');
		} else if (node.isString()) {
			goString(node.asString(), out);
		} else if (node.isNumber()) {
			out.append(goFloat(node.doubleValue()));
		} else if (node.isBoolean()) {
			out.append(node.booleanValue());
		} else {
			out.append(node.toString());
		}
	}

	/** Go json.Marshal của float64: dạng thập phân khi 1e-6 <= |v| < 1e21, ngược lại dạng mũ. */
	private static String goFloat(double v) {
		double abs = Math.abs(v);
		if (abs != 0 && (abs < 1e-6 || abs >= 1e21)) {
			// Không gặp trong dữ liệu payOS (tiền, mã đơn đều là số nguyên nhỏ hơn 2^53); dạng mũ gần đúng của Go.
			return new BigDecimal(Double.toString(v)).stripTrailingZeros().toString().replace("E", "e");
		}
		return number(BigDecimal.valueOf(v));
	}

	private static void goString(String value, StringBuilder out) {
		out.append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
			case '"' -> out.append("\\\"");
			case '\\' -> out.append("\\\\");
			case '\n' -> out.append("\\n");
			case '\r' -> out.append("\\r");
			case '\t' -> out.append("\\t");
			case '<' -> out.append("\\u003c");
			case '>' -> out.append("\\u003e");
			case '&' -> out.append("\\u0026");
			case '\u2028' -> out.append("\\u2028");
			case '\u2029' -> out.append("\\u2029");
			default -> {
				if (c < 0x20) {
					out.append(String.format("\\u%04x", (int) c));
				} else {
					out.append(c);
				}
			}
			}
		}
		out.append('"');
	}
}
