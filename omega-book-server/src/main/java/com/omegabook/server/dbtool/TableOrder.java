package com.omegabook.server.dbtool;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Thứ tự chép bảng theo khoá ngoại: bảng cha trước bảng con, để mọi dòng chèn vào đều thấy dòng cha đã có (khoá ngoại
 * PostgreSQL kiểm tra ngay từng câu lệnh). Hai bảng không phụ thuộc nhau xếp theo tên cho kết quả ổn định.
 * <p>
 * Chu trình (A tham chiếu B, B tham chiếu A, hoặc bảng tự tham chiếu) không xếp được thứ tự an toàn: trả về danh sách
 * chu trình để lệnh báo lỗi. Schema hiện tại không có chu trình nào.
 */
final class TableOrder {

	/** Khoá ngoại: bảng {@code child} tham chiếu bảng {@code parent}. */
	record Edge(String child, String parent) {
	}

	/**
	 * @param order  bảng không nằm trong chu trình, cha trước con
	 * @param cycles mỗi phần tử là các bảng của một chu trình (thành phần liên thông mạnh), đã sắp xếp
	 */
	record Result(List<String> order, List<List<String>> cycles) {
	}

	private TableOrder() {
	}

	/** Cạnh tới bảng ngoài danh sách {@code tables} bị bỏ qua. */
	static Result sort(Collection<String> tables, Collection<Edge> edges) {
		Set<String> nodes = new TreeSet<>(tables);
		Map<String, Set<String>> parents = new TreeMap<>();
		Map<String, Set<String>> children = new TreeMap<>();
		for (String t : nodes) {
			parents.put(t, new TreeSet<>());
			children.put(t, new TreeSet<>());
		}
		for (Edge e : edges) {
			if (nodes.contains(e.child()) && nodes.contains(e.parent())) {
				parents.get(e.child()).add(e.parent());
				children.get(e.parent()).add(e.child());
			}
		}

		// Kahn: lấy dần bảng không còn bảng cha chưa xếp; hàng đợi theo tên để thứ tự ổn định.
		Map<String, Integer> waiting = new HashMap<>();
		TreeSet<String> ready = new TreeSet<>();
		for (String t : nodes) {
			waiting.put(t, parents.get(t).size());
			if (parents.get(t).isEmpty()) {
				ready.add(t);
			}
		}
		List<String> order = new ArrayList<>();
		while (!ready.isEmpty()) {
			String t = ready.pollFirst();
			order.add(t);
			for (String child : children.get(t)) {
				if (waiting.merge(child, -1, Integer::sum) == 0) {
					ready.add(child);
				}
			}
		}
		if (order.size() == nodes.size()) {
			return new Result(order, List.of());
		}

		// Còn lại: bảng nằm trong chu trình hoặc phụ thuộc vào chu trình. Báo các chu trình thật (Tarjan).
		Set<String> rest = new TreeSet<>(nodes);
		order.forEach(rest::remove);
		List<List<String>> cycles = new ArrayList<>();
		for (List<String> component : stronglyConnected(rest, parents)) {
			String only = component.get(0);
			if (component.size() > 1 || parents.get(only).contains(only)) {
				cycles.add(component);
			}
		}
		cycles.sort(Comparator.comparing(c -> c.get(0)));
		return new Result(order, cycles);
	}

	/** Thuật toán Tarjan (không đệ quy) trên đồ thị con → cha, giới hạn trong {@code nodes}. */
	private static List<List<String>> stronglyConnected(Set<String> nodes, Map<String, Set<String>> parents) {
		Map<String, Integer> index = new HashMap<>();
		Map<String, Integer> low = new HashMap<>();
		Deque<String> stack = new ArrayDeque<>();
		Set<String> onStack = new java.util.HashSet<>();
		List<List<String>> result = new ArrayList<>();
		int[] counter = { 0 };
		for (String start : nodes) {
			if (index.containsKey(start)) {
				continue;
			}
			Deque<Object[]> work = new ArrayDeque<>();
			work.push(new Object[] { start, new ArrayList<>(parents.get(start)).iterator() });
			index.put(start, counter[0]);
			low.put(start, counter[0]++);
			stack.push(start);
			onStack.add(start);
			while (!work.isEmpty()) {
				Object[] frame = work.peek();
				String v = (String) frame[0];
				@SuppressWarnings("unchecked")
				java.util.Iterator<String> it = (java.util.Iterator<String>) frame[1];
				boolean descended = false;
				while (it.hasNext()) {
					String w = it.next();
					if (!nodes.contains(w)) {
						continue;
					}
					if (!index.containsKey(w)) {
						index.put(w, counter[0]);
						low.put(w, counter[0]++);
						stack.push(w);
						onStack.add(w);
						work.push(new Object[] { w, new ArrayList<>(parents.get(w)).iterator() });
						descended = true;
						break;
					}
					if (onStack.contains(w)) {
						low.put(v, Math.min(low.get(v), index.get(w)));
					}
				}
				if (descended) {
					continue;
				}
				work.pop();
				if (!work.isEmpty()) {
					String parent = (String) work.peek()[0];
					low.put(parent, Math.min(low.get(parent), low.get(v)));
				}
				if (low.get(v).equals(index.get(v))) {
					List<String> component = new ArrayList<>();
					String w;
					do {
						w = stack.pop();
						onStack.remove(w);
						component.add(w);
					} while (!w.equals(v));
					component.sort(null);
					result.add(component);
				}
			}
		}
		return result;
	}
}
