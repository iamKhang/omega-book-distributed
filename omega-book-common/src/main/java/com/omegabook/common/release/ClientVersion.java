package com.omegabook.common.release;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phiên bản của ứng dụng máy quầy: {@code MAJOR.MINOR[.PATCH[.BUILD]]} kèm nhãn thử nghiệm tuỳ chọn
 * ({@code 2.1.0-rc1}, {@code 2.1.0-SNAPSHOT}), hoặc {@value #DEV_TEXT} cho bản build từ mã nguồn không đặt phiên bản.
 * <p>
 * So sánh: theo từng số (thiếu số thì coi là 0, nên {@code 2.1 == 2.1.0}); bản có nhãn đứng trước bản không nhãn cùng
 * số ({@code 2.1.0-rc1 < 2.1.0}); nhãn so như SemVer (từng phần cách bằng dấu chấm, phần số so theo số và đứng trước
 * phần chữ). Bản {@code dev} không so được với bản phát hành ({@link #isDev()}): nơi gọi tự quyết định (máy chủ theo cờ
 * cho phép bản dev, trình cập nhật không bao giờ cài bản dev).
 */
public final class ClientVersion implements Comparable<ClientVersion> {

	public static final String DEV_TEXT = "dev";
	public static final int MAX_LENGTH = 40;
	public static final ClientVersion DEV = new ClientVersion(DEV_TEXT, new int[0], null);

	private static final Pattern RELEASE = Pattern
			.compile("(\\d{1,9})((?:\\.\\d{1,9}){1,3})(?:-([0-9A-Za-z]+(?:\\.[0-9A-Za-z]+)*))?");

	private final String text;
	private final int[] numbers;
	private final String label;

	private ClientVersion(String text, int[] numbers, String label) {
		this.text = text;
		this.numbers = numbers;
		this.label = label;
	}

	/**
	 * Đọc một phiên bản.
	 *
	 * @throws IllegalArgumentException nếu không đúng dạng (thông báo tiếng Việt)
	 */
	public static ClientVersion parse(String text) {
		if (text == null || text.isBlank()) {
			throw new IllegalArgumentException("Phiên bản trống");
		}
		String value = text.strip();
		if (value.equalsIgnoreCase(DEV_TEXT)) {
			return DEV;
		}
		if (value.length() > MAX_LENGTH) {
			throw new IllegalArgumentException("Phiên bản dài quá " + MAX_LENGTH + " kí tự");
		}
		Matcher matcher = RELEASE.matcher(value);
		if (!matcher.matches()) {
			throw new IllegalArgumentException(
					"Phiên bản \"" + value + "\" không đúng dạng số.số[.số] (ví dụ 2.1.0 hoặc 2.1.0-rc1)");
		}
		List<Integer> parts = new ArrayList<>();
		parts.add(Integer.parseInt(matcher.group(1)));
		for (String part : matcher.group(2).substring(1).split("\\.")) {
			parts.add(Integer.parseInt(part));
		}
		int[] numbers = parts.stream().mapToInt(Integer::intValue).toArray();
		return new ClientVersion(value, numbers, matcher.group(3));
	}

	/** Như {@link #parse(String)} nhưng trả {@code null} khi trống hoặc sai dạng. */
	public static ClientVersion tryParse(String text) {
		try {
			return text == null || text.isBlank() ? null : parse(text);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Bản build từ mã nguồn, chưa đặt phiên bản phát hành. */
	public boolean isDev() {
		return numbers.length == 0;
	}

	/** Bản có nhãn thử nghiệm ({@code -rc1}, {@code -SNAPSHOT}). */
	public boolean isPreRelease() {
		return label != null;
	}

	/** {@code true} nếu bản này mới hơn hẳn {@code other} (bản dev không mới hơn và không cũ hơn bản nào). */
	public boolean isNewerThan(ClientVersion other) {
		return !isDev() && other != null && !other.isDev() && compareTo(other) > 0;
	}

	public boolean isOlderThan(ClientVersion other) {
		return !isDev() && other != null && !other.isDev() && compareTo(other) < 0;
	}

	/**
	 * Thứ tự phiên bản; bản dev đứng trước mọi bản phát hành (chỉ để sắp xếp, đừng dùng để quyết định cập nhật).
	 */
	@Override
	public int compareTo(ClientVersion other) {
		if (isDev() || other.isDev()) {
			return Boolean.compare(!isDev(), !other.isDev());
		}
		int length = Math.max(numbers.length, other.numbers.length);
		for (int i = 0; i < length; i++) {
			int a = i < numbers.length ? numbers[i] : 0;
			int b = i < other.numbers.length ? other.numbers[i] : 0;
			if (a != b) {
				return Integer.compare(a, b);
			}
		}
		if (label == null || other.label == null) {
			return Boolean.compare(label == null, other.label == null);
		}
		return compareLabels(label, other.label);
	}

	private static int compareLabels(String a, String b) {
		String[] left = a.split("\\.");
		String[] right = b.split("\\.");
		for (int i = 0; i < Math.min(left.length, right.length); i++) {
			boolean leftNumber = left[i].chars().allMatch(Character::isDigit);
			boolean rightNumber = right[i].chars().allMatch(Character::isDigit);
			int result;
			if (leftNumber && rightNumber) {
				result = new java.math.BigInteger(left[i]).compareTo(new java.math.BigInteger(right[i]));
			} else if (leftNumber != rightNumber) {
				result = leftNumber ? -1 : 1;
			} else {
				result = left[i].toUpperCase(Locale.ROOT).compareTo(right[i].toUpperCase(Locale.ROOT));
			}
			if (result != 0) {
				return result;
			}
		}
		return Integer.compare(left.length, right.length);
	}

	/** Cùng phiên bản theo thứ tự ({@code 2.1} bằng {@code 2.1.0}). */
	public boolean sameAs(ClientVersion other) {
		return other != null && isDev() == other.isDev() && compareTo(other) == 0;
	}

	@Override
	public boolean equals(Object obj) {
		return obj instanceof ClientVersion other && sameAs(other);
	}

	@Override
	public int hashCode() {
		if (isDev()) {
			return 1;
		}
		int length = numbers.length;
		while (length > 1 && numbers[length - 1] == 0) {
			length--;
		}
		int hash = Objects.hash(label == null ? null : label.toUpperCase(Locale.ROOT));
		for (int i = 0; i < length; i++) {
			hash = hash * 31 + numbers[i];
		}
		return hash;
	}

	/** Chữ đúng như lúc đọc (đã bỏ khoảng trắng hai đầu). */
	@Override
	public String toString() {
		return text;
	}
}
