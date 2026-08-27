package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Một điểm của biểu đồ (không dính giao diện): tên nhóm trên trục, giá trị, chú thích khi di chuột, chỉ số của dòng
 * số liệu gốc (để bấm vào cột mở đúng chứng từ).
 *
 * @param index chỉ số của dòng số liệu gốc, {@code -1} nếu không bấm được
 */
public record ChartPoint(String category, double value, String tooltip, int index) {

	public ChartPoint(String category, double value, String tooltip) {
		this(category, value, tooltip, -1);
	}

	/**
	 * Tên nhóm không trùng nhau (trục nhóm của biểu đồ gộp các nhóm trùng tên thành một): tên lặp lại được thêm
	 * " (2)", " (3)"... theo thứ tự xuất hiện.
	 */
	public static List<ChartPoint> uniqueCategories(List<ChartPoint> points) {
		Set<String> used = new HashSet<>();
		Map<String, Integer> seen = new HashMap<>();
		List<ChartPoint> result = new ArrayList<>(points.size());
		for (ChartPoint point : points) {
			String name = point.category() == null || point.category().isBlank() ? "Không rõ" : point.category();
			String candidate = name;
			int n = seen.getOrDefault(name, 1);
			while (used.contains(candidate)) {
				n++;
				candidate = name + " (" + n + ")";
			}
			seen.put(name, n);
			used.add(candidate);
			result.add(new ChartPoint(candidate, point.value(), point.tooltip(), point.index()));
		}
		return result;
	}

	/** {@code limit} điểm đầu (danh sách đã sắp), kèm số điểm bị bỏ để ghi chú. */
	public static List<ChartPoint> top(List<ChartPoint> points, int limit) {
		return points.size() <= limit ? points : List.copyOf(points.subList(0, limit));
	}
}
