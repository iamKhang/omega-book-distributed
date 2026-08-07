package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class BrandSupplierIntegrationTest extends IntegrationTest {

	private <T> List<T> list(String token, String path, TypeReference<List<T>> type, Object... uriVariables)
			throws Exception {
		byte[] body = getWith(token, path, uriVariables).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray();
		return json.readValue(body, type);
	}

	@Test
	void brandsCanBeCreatedSearchedAndUpdatedByStaff() throws Exception {
		String token = login(STAFF);

		// Hệ thống cũ dùng câu SQL trong HQL nên mã luôn là "TH" và không thêm được thương hiệu nào.
		BrandDto created = read(postJson(token, "/api/brands", new BrandRequest(" Hồng Hà ", "Việt Nam"))
				.andExpect(status().isCreated()).andReturn(), BrandDto.class);
		assertThat(created).isEqualTo(new BrandDto("TH0003", "Hồng Hà", "Việt Nam"));

		TypeReference<List<BrandDto>> brands = new TypeReference<>() {
		};
		assertThat(list(token, "/api/brands", brands)).extracting(BrandDto::brandId).containsExactly("TH0001",
				"TH0002", "TH0003");
		assertThat(list(token, "/api/brands?search={s}", brands, "việt nam")).extracting(BrandDto::brandId)
				.containsExactly("TH0001", "TH0003");
		assertThat(list(token, "/api/brands?search={s}", brands, "th0002")).extracting(BrandDto::brandId)
				.containsExactly("TH0002");

		putJson(token, "/api/brands/TH0002", new BrandRequest("Deli Group", "Trung Quốc")).andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Deli Group"));
		getWith(token, "/api/brands/TH0002").andExpect(jsonPath("$.name").value("Deli Group"));

		getWith(token, "/api/brands/TH9999").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("BRAND_NOT_FOUND"));
		postJson(token, "/api/brands", new BrandRequest("", " ")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").exists()).andExpect(jsonPath("$.errors.country").exists());
	}

	/**
	 * Danh sách nhỏ cũng tìm bằng omega_fold của CSDL: chữ unaccent gấp được mà bỏ dấu kiểu Java không gấp được
	 * (Ð U+00D0 trong dữ liệu cũ đi qua code page 1252, Œ, ß, Ł, Ø) vẫn tìm thấy; mã bắt đầu bằng, không phân biệt hoa
	 * thường; kí tự % và _ được tìm nguyên văn.
	 */
	@Test
	void brandAndSupplierSearchUsesTheDatabaseFoldForEveryLatinLetter() throws Exception {
		jdbc.update("insert into Brand (brandID, name, country) values ('TH0101', ?, 'Pháp'), ('TH0102', ?, ?)",
				"\u00D0en Œuvre", "Łódź Øre", "Straße 50%");
		jdbc.update("insert into Supplier (supplierID, name, address) values ('NCC0101', ?, 'TP HCM')", "\u00D0ông Á");
		String token = login(MANAGER);
		TypeReference<List<BrandDto>> brands = new TypeReference<>() {
		};
		TypeReference<List<SupplierDto>> suppliers = new TypeReference<>() {
		};

		assertThat(list(token, "/api/brands?search={s}", brands, "den oeuvre")).extracting(BrandDto::brandId)
				.containsExactly("TH0101");
		assertThat(list(token, "/api/brands?search={s}", brands, "lodz ore")).extracting(BrandDto::brandId)
				.containsExactly("TH0102");
		assertThat(list(token, "/api/brands?search={s}", brands, "strasse 50%")).extracting(BrandDto::brandId)
				.containsExactly("TH0102");
		assertThat(list(token, "/api/brands?search={s}", brands, "_")).isEmpty();
		assertThat(list(token, "/api/brands?search={s}", brands, "th010")).extracting(BrandDto::brandId)
				.containsExactly("TH0101", "TH0102");
		assertThat(list(token, "/api/suppliers?search={s}", suppliers, "dong a")).extracting(SupplierDto::supplierId)
				.containsExactly("NCC0101");
		assertThat(list(token, "/api/suppliers?search={s}", suppliers, "ĐÔNG Á")).extracting(SupplierDto::supplierId)
				.containsExactly("NCC0101");
		assertThat(list(token, "/api/suppliers?search={s}", suppliers, "ncc010")).extracting(SupplierDto::supplierId)
				.containsExactly("NCC0101");
	}

	@Test
	void brandIdsKeepCountingPastNinetyNine() throws Exception {
		jdbc.update("insert into Brand (brandID, name, country) values ('TH0123', 'Cũ', 'Nhật Bản')");
		BrandDto created = read(postJson(login(STAFF), "/api/brands", new BrandRequest("Mới", "Nhật Bản"))
				.andExpect(status().isCreated()).andReturn(), BrandDto.class);
		assertThat(created.brandId()).isEqualTo("TH0124");
	}

	@Test
	void onlyStoreManagerCanChangeSuppliers() throws Exception {
		String staff = login(STAFF);
		postJson(staff, "/api/suppliers", new SupplierRequest("Fahasa", "TP HCM")).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		putJson(staff, "/api/suppliers/NCC0001", new SupplierRequest("Đổi tên", "Hà Nội"))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		assertThat(list(staff, "/api/suppliers", new TypeReference<List<SupplierDto>>() {
		})).hasSize(2);
		assertThat(row("select name from Supplier where supplierID = 'NCC0001'")).containsEntry("name", "Kim Đồng");
	}

	@Test
	void managerCreatesSuppliersEvenAfterLegacyBadId() throws Exception {
		// Hệ thống cũ lưu nhà cung cấp đầu tiên với mã "NCC" (không có số thứ tự).
		jdbc.update("insert into Supplier (supplierID, name, address) values ('NCC', 'Mã lỗi', 'TP HCM')");
		String manager = login(MANAGER);

		SupplierDto created = read(postJson(manager, "/api/suppliers", new SupplierRequest("Fahasa", "TP HCM"))
				.andExpect(status().isCreated()).andReturn(), SupplierDto.class);
		assertThat(created).isEqualTo(new SupplierDto("NCC0003", "Fahasa", "TP HCM", null, null, null, 0, 30));

		putJson(manager, "/api/suppliers/NCC0003", new SupplierRequest("Fahasa", "60 Lê Lợi, TP HCM"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.address").value("60 Lê Lợi, TP HCM"));
		assertThat(list(manager, "/api/suppliers?search={s}", new TypeReference<List<SupplierDto>>() {
		}, "lê lợi")).extracting(SupplierDto::supplierId).containsExactly("NCC0003");

		postJson(manager, "/api/suppliers", new SupplierRequest(" ", "TP HCM")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.name").exists());
		putJson(manager, "/api/suppliers/NCC9999", new SupplierRequest("Không có", "TP HCM"))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SUPPLIER_NOT_FOUND"));
	}

	@Test
	void supplierKeepsContactTaxCodeAndTerms() throws Exception {
		String manager = login(MANAGER);
		SupplierRequest request = new SupplierRequest("Phương Nam", "TP HCM", "028 3822 1234", "sales@phuongnam.vn",
				"0301234567", 25.0, 60);
		SupplierDto created = read(postJson(manager, "/api/suppliers", request).andExpect(status().isCreated())
				.andReturn(), SupplierDto.class);
		assertThat(created.taxCode()).isEqualTo("0301234567");
		assertThat(created.defaultDiscount()).isEqualTo(25.0);
		assertThat(created.paymentTermDays()).isEqualTo(60);

		postJson(manager, "/api/suppliers", new SupplierRequest("Sai", "TP HCM", "abc", "không-phải-email", "123",
				120.0, 400)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.phone").exists())
				.andExpect(jsonPath("$.errors.email").exists()).andExpect(jsonPath("$.errors.taxCode").exists())
				.andExpect(jsonPath("$.errors.defaultDiscount").exists())
				.andExpect(jsonPath("$.errors.paymentTermDays").exists());
	}
}
