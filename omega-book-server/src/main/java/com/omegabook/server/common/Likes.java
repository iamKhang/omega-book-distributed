package com.omegabook.server.common;

import org.hibernate.query.criteria.HibernateCriteriaBuilder;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/**
 * Tạo mẫu cho LIKE từ chuỗi người dùng nhập. Các kí tự đặc biệt của LIKE trên PostgreSQL ({@code % _} và chính kí
 * tự escape {@code \}) được escape bằng {@link #ESCAPE} để tìm đúng nguyên văn ({@code [} không còn đặc biệt như trên
 * SQL Server). Câu truy vấn phải ghi {@code ESCAPE '\'}.
 * <p>
 * Tìm theo chữ (tên, nhà xuất bản...) không phân biệt hoa thường và dấu tiếng Việt ("sach" thấy "Sách", "dang" thấy
 * "Đặng"): {@code omega_fold(cột) LIKE omega_fold(:mẫu) ESCAPE '\'} ({@link #foldedContains}). Hàm
 * {@code omega_fold} trong CSDL (V1) chỉ bỏ dấu và chuyển chữ thường, không đụng tới {@code % _ \}, nên mẫu đã escape
 * vẫn đúng sau khi gấp. Index trigram của V9 dựng trên đúng biểu thức {@code omega_fold(cột)}.
 */
public final class Likes {

	public static final char ESCAPE = '\\';

	/**
	 * Kí tự mà {@code unaccent} (trong {@code omega_fold}) đổi thành {@code % _ \} (dạng toàn chiều rộng, nhỏ...):
	 * phải escape trước, nếu không sau khi gấp chúng thành kí tự đại diện của LIKE.
	 */
	static final String FOLDS_TO_SPECIAL = "\uFF05\uFE6A\uFF3F\uFF3C\uFE68\u2216";

	/** Tên hàm gấp chữ (bỏ dấu, chữ thường) trong CSDL. */
	public static final String FOLD_FUNCTION = "omega_fold";

	private Likes() {
	}

	public static String prefix(String text) {
		return escape(Texts.nfc(text)) + "%";
	}

	public static String contains(String text) {
		return "%" + escape(Texts.nfc(text)) + "%";
	}

	/**
	 * {@code omega_fold(column) LIKE omega_fold('%text%') ESCAPE '\'}: cột chứa chuỗi, không phân biệt hoa thường và
	 * dấu. Mẫu được truyền dạng tham số (không ghép vào câu SQL).
	 */
	public static Predicate foldedContains(CriteriaBuilder cb, Expression<String> column, String text) {
		return cb.like(fold(cb, column), fold(cb, bound(cb, contains(text.trim()))), ESCAPE);
	}

	/** {@code omega_fold(expression)}. */
	public static Expression<String> fold(CriteriaBuilder cb, Expression<String> expression) {
		return cb.function(FOLD_FUNCTION, String.class, expression);
	}

	/** Giá trị dạng tham số bind (với Hibernate, {@code cb.literal} sẽ ghi thẳng giá trị vào câu SQL). */
	private static Expression<String> bound(CriteriaBuilder cb, String value) {
		return cb instanceof HibernateCriteriaBuilder hibernate ? hibernate.value(value) : cb.literal(value);
	}

	static String escape(String text) {
		StringBuilder result = new StringBuilder(text.length());
		for (char c : text.toCharArray()) {
			if (c == ESCAPE || c == '%' || c == '_' || FOLDS_TO_SPECIAL.indexOf(c) >= 0) {
				result.append(ESCAPE);
			}
			result.append(c);
		}
		return result.toString();
	}
}
