package com.omegabook.server.catalog;

import static com.omegabook.common.enums.Permission.*;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;

import jakarta.validation.Valid;

@RestController
public class BrandController {

	private final BrandService brandService;

	public BrandController(BrandService brandService) {
		this.brandService = brandService;
	}

	@AnyEmployee
	@GetMapping(ApiPaths.BRANDS)
	public List<BrandDto> list(@RequestParam(required = false) String search) {
		return brandService.list(search);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.BRANDS + "/{brandId}")
	public BrandDto brand(@PathVariable String brandId) {
		return brandService.get(brandId);
	}

	@RequiresPermission(BRAND_EDIT)
	@PostMapping(ApiPaths.BRANDS)
	@ResponseStatus(HttpStatus.CREATED)
	public BrandDto create(@Valid @RequestBody BrandRequest request) {
		return brandService.create(request);
	}

	@RequiresPermission(BRAND_EDIT)
	@PutMapping(ApiPaths.BRANDS + "/{brandId}")
	public BrandDto update(@PathVariable String brandId, @Valid @RequestBody BrandRequest request) {
		return brandService.update(brandId, request);
	}
}
