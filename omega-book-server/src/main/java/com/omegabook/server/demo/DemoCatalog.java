package com.omegabook.server.demo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.StationeryType;

/**
 * Danh mục của dữ liệu mẫu, đọc từ các file trong {@code src/main/resources/demo}: sách thật (tên, tác giả, nhà xuất
 * bản), văn phòng phẩm theo các dòng sản phẩm thật, thương hiệu, nhà cung cấp, và các danh sách để ghép họ tên, địa
 * chỉ. Họ tên khách hàng, nhân viên là ghép ngẫu nhiên, không phải người thật.
 */
final class DemoCatalog {

	record Book(String title, String author, String translator, String publisher, BookCategory category,
			boolean foreign, int year, int pages, int price, boolean hardCover) {
	}

	record Stationery(String name, String brand, StationeryType type, String color, double weight, String material,
			String origin, int price) {
	}

	record Brand(String name, String country) {
	}

	/** @param keywords nhà xuất bản hoặc thương hiệu mà nhà cung cấp này giao */
	record SupplierSeed(String name, String city, boolean books, double discount, int termDays, List<String> keywords) {
	}

	record Place(String city, String district, List<String> wards, List<String> streets) {
	}

	private static final Map<String, BookCategory> CATEGORIES = Map.of("LIT", BookCategory.LITERATURE, "ECO",
			BookCategory.ECONOMICS, "PSY", BookCategory.PSYCHOLOGY, "CHI", BookCategory.CHILDRENS_BOOK, "PAR",
			BookCategory.PARENTING, "BIO", BookCategory.BIOGRAPHY, "TXT", BookCategory.TEXTBOOK_REFERENCE, "LAN",
			BookCategory.LANGUAGE_LEARNING);

	private static final Map<String, StationeryType> TYPES = Map.of("PEN", StationeryType.PEN, "SCH",
			StationeryType.SCHOOL_SUPPLIES, "OFF", StationeryType.OFFICE_SUPPLIES, "DRW", StationeryType.DRAWING_TOOLS,
			"PAP", StationeryType.PAPER_PRODUCTS, "OTH", StationeryType.OTHER_PRODUCTS);

	final List<Book> books = new ArrayList<>();
	final List<Stationery> stationery = new ArrayList<>();
	final List<Brand> brands = new ArrayList<>();
	final List<SupplierSeed> suppliers = new ArrayList<>();
	final List<Place> places = new ArrayList<>();
	final List<String> surnames;
	final List<String> maleNames;
	final List<String> femaleNames;

	DemoCatalog() {
		for (String[] f : rows("books.csv", 10)) {
			books.add(new Book(f[0], f[1], f[2].isEmpty() ? null : f[2], f[3], category(f[4]), f[5].equals("F"),
					Integer.parseInt(f[6]), Integer.parseInt(f[7]), Integer.parseInt(f[8]), f[9].equals("H")));
		}
		for (String[] f : rows("stationery.csv", 8)) {
			StationeryType type = TYPES.get(f[2]);
			if (type == null) {
				throw new IllegalStateException("stationery.csv: loại không hợp lệ " + f[2]);
			}
			stationery.add(new Stationery(f[0], f[1], type, f[3], Double.parseDouble(f[4]), f[5], f[6],
					Integer.parseInt(f[7])));
		}
		for (String[] f : rows("brands.csv", 2)) {
			brands.add(new Brand(f[0], f[1]));
		}
		for (String[] f : rows("suppliers.csv", 6)) {
			suppliers.add(new SupplierSeed(f[0], f[1], f[2].equals("B"), Double.parseDouble(f[3]),
					Integer.parseInt(f[4]), f[5].isEmpty() ? List.of() : List.of(f[5].split(";"))));
		}
		for (String[] f : rows("places.csv", 4)) {
			places.add(new Place(f[0], f[1], List.of(f[2].split(";")), List.of(f[3].split(";"))));
		}
		surnames = lines("surnames.txt");
		maleNames = lines("male-names.txt");
		femaleNames = lines("female-names.txt");
	}

	List<Place> placesIn(String city) {
		return places.stream().filter(place -> place.city().equals(city)).toList();
	}

	/** Thương hiệu theo tên, giữ thứ tự trong file. */
	Map<String, Brand> brandsByName() {
		Map<String, Brand> map = new LinkedHashMap<>();
		brands.forEach(brand -> map.put(brand.name(), brand));
		return map;
	}

	private static BookCategory category(String code) {
		BookCategory category = CATEGORIES.get(code);
		if (category == null) {
			throw new IllegalStateException("books.csv: thể loại không hợp lệ " + code);
		}
		return category;
	}

	private static List<String[]> rows(String file, int columns) {
		List<String[]> rows = new ArrayList<>();
		for (String line : lines(file)) {
			String[] fields = line.split("\\|", -1);
			if (fields.length != columns) {
				throw new IllegalStateException(file + ": dòng không đủ " + columns + " cột: " + line);
			}
			for (int i = 0; i < fields.length; i++) {
				fields[i] = fields[i].strip();
			}
			rows.add(fields);
		}
		return rows;
	}

	private static List<String> lines(String file) {
		try (InputStream in = DemoCatalog.class.getResourceAsStream("/demo/" + file)) {
			if (in == null) {
				throw new IllegalStateException("Thiếu file dữ liệu mẫu demo/" + file);
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			List<String> lines = new ArrayList<>();
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				if (!line.isBlank() && !line.startsWith("#")) {
					lines.add(line.strip());
				}
			}
			return lines;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
