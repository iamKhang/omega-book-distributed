package com.omegabook.server.catalog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.ProductImage;
import com.omegabook.server.repository.ProductImageRepository;
import com.omegabook.server.repository.ProductRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * Ảnh sản phẩm (1..n ảnh, ảnh vị trí 0 là ảnh chính). Nội dung nằm trong nơi lưu file của server: thư mục trên máy chủ
 * hoặc bucket S3 ({@link ProductImageFiles}), thông tin trong bảng ProductImage.
 * <p>
 * Thêm, xoá, sắp xếp đều khoá dòng sản phẩm (PESSIMISTIC_WRITE) trước, nên giới hạn số ảnh và thứ tự liên tục
 * 0..n-1 luôn đúng dù nhiều máy thao tác cùng lúc.
 */
@Service
public class ProductImageService {

	private static final Logger log = LoggerFactory.getLogger(ProductImageService.class);

	/** Ảnh lớn hơn 40 megapixel bị từ chối (giải mã để hiển thị sẽ tốn quá nhiều bộ nhớ). */
	public static final long MAX_PIXELS = 40_000_000L;

	/** Nội dung một ảnh để trả về client. */
	public record ImageContent(byte[] data, MediaType mediaType) {
	}

	/**
	 * Ảnh có sẵn trong một file trên máy chủ (ảnh tạm của lần nhập Excel), chờ gắn vào sản phẩm. File được SAO CHÉP:
	 * file nguồn giữ nguyên (nhiều dòng có thể dùng chung một file, file lỗi cũng cần nó).
	 * {@code contentType}, {@code width}, {@code height}: thông tin đã ghi nhận lúc kiểm tra, nội dung file phải khớp.
	 */
	public record SourceImage(Path file, String contentType, int width, int height) {
	}

	/** Ảnh tải lên đã qua kiểm tra. */
	private record CheckedImage(byte[] data, MediaType type, ImageFormats.Dimensions dimensions) {
	}

	private final ProductImageRepository imageRepository;
	private final ProductRepository productRepository;
	private final ProductImageFiles files;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final SystemSettings settings;

	public ProductImageService(ProductImageRepository imageRepository, ProductRepository productRepository,
			ProductImageFiles files, CatalogMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock, SystemSettings settings) {
		this.imageRepository = imageRepository;
		this.productRepository = productRepository;
		this.files = files;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.settings = settings;
	}

	/** Dung lượng tối đa của một ảnh (byte). */
	public int maxImageBytes() {
		return (int) Math.min(Integer.MAX_VALUE - 8, settings.maxImageBytes());
	}

	/** Thông báo khi ảnh vượt dung lượng cho phép. */
	public ApiException tooLarge() {
		return new ApiException(ApiErrorCode.INVALID_IMAGE,
				"Hình ảnh không được lớn hơn " + formatSize(maxImageBytes()));
	}

	// ------------------------------------------------------------------------------------------------ Đọc

	@Transactional(readOnly = true)
	public List<ProductImageDto> list(String productId) {
		Product product = find(productId);
		return imageRepository.findByProductIdOrderByPositionAscImageIdAsc(product.getProductId()).stream()
				.map(mapper::toDto).toList();
	}

	@Transactional(readOnly = true)
	public ImageContent content(String productId, String imageId) {
		String id = Texts.normalizeId(productId);
		ProductImage image = imageRepository.findByProductIdAndImageId(id, imageId).orElseThrow(() -> {
			find(id); // sản phẩm không có thì báo không tìm thấy sản phẩm
			return new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND,
					"Không tìm thấy ảnh " + imageId + " của sản phẩm " + id,
					Map.of("productId", id, "imageId", imageId));
		});
		return load(image);
	}

	/** Ảnh chính (vị trí 0). */
	@Transactional(readOnly = true)
	public ImageContent mainImage(String productId) {
		String id = Texts.normalizeId(productId);
		ProductImage image = imageRepository.findFirstByProductIdOrderByPositionAscImageIdAsc(id).orElseThrow(() -> {
			find(id);
			return new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND);
		});
		return load(image);
	}

	/**
	 * Ảnh có được trả bằng địa chỉ tạm trên S3 không ({@code omega.storage.type=s3}); không thì server tự trả nội dung.
	 */
	public boolean linksAvailable() {
		return files.linksAvailable();
	}

	/**
	 * Địa chỉ tạm (có chữ ký, hết hạn sau {@code ttl}) của một ảnh trên S3, để trình duyệt tải thẳng. Lỗi không tìm
	 * thấy như {@link #content}.
	 *
	 * @return rỗng khi ảnh lưu trên đĩa máy chủ
	 */
	@Transactional(readOnly = true)
	public Optional<URI> link(String productId, String imageId, Duration ttl) {
		String id = Texts.normalizeId(productId);
		ProductImage image = imageRepository.findByProductIdAndImageId(id, imageId).orElseThrow(() -> {
			find(id);
			return new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND,
					"Không tìm thấy ảnh " + imageId + " của sản phẩm " + id,
					Map.of("productId", id, "imageId", imageId));
		});
		return files.presignedUrl(image.getProductId(), image.getFileName(), ttl);
	}

	/** Như {@link #link} cho ảnh chính (vị trí 0). */
	@Transactional(readOnly = true)
	public Optional<URI> mainImageLink(String productId, Duration ttl) {
		String id = Texts.normalizeId(productId);
		ProductImage image = imageRepository.findFirstByProductIdOrderByPositionAscImageIdAsc(id).orElseThrow(() -> {
			find(id);
			return new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND);
		});
		return files.presignedUrl(image.getProductId(), image.getFileName(), ttl);
	}

	/**
	 * Mã ảnh của nhiều sản phẩm bằng một câu truy vấn (cho một trang danh sách sản phẩm).
	 *
	 * @return mã ảnh theo thứ tự hiển thị của từng sản phẩm; sản phẩm không có ảnh không có trong map
	 */
	public Map<String, List<String>> imageIds(Collection<String> productIds) {
		if (productIds.isEmpty()) {
			return Map.of();
		}
		return imageRepository.findImageIds(Set.copyOf(productIds)).stream()
				.collect(Collectors.groupingBy(row -> (String) row[0], LinkedHashMap::new,
						Collectors.mapping(row -> (String) row[1], Collectors.toList())));
	}

	// ------------------------------------------------------------------------------------------------ Ghi

	/**
	 * Thêm ảnh vào cuối danh sách. Nội dung được kiểm tra (định dạng theo nội dung, dung lượng, kích thước) trước
	 * khi khoá sản phẩm.
	 */
	public ProductImageDto add(CurrentEmployee current, String productId, byte[] data) {
		CheckedImage checked = check(data);
		return transactionRetry.execute(() -> {
			Product product = lock(productId);
			String id = product.getProductId();
			long count = imageRepository.countByProductId(id);
			int maxImagesPerProduct = settings.maxImagesPerProduct();
			if (count >= maxImagesPerProduct) {
				throw new ApiException(ApiErrorCode.TOO_MANY_IMAGES,
						"Mỗi sản phẩm có tối đa " + maxImagesPerProduct + " ảnh",
						Map.of("productId", id, "max", maxImagesPerProduct));
			}
			String imageId = UUID.randomUUID().toString();
			String fileName = imageId + "." + ImageFormats.extension(checked.type());
			files.writeNew(id, fileName, checked.data(), checked.type().toString());
			ProductImage image = new ProductImage(imageId, id, fileName, checked.type().toString(),
					checked.data().length, checked.dimensions().width(), checked.dimensions().height(), (int) count,
					LocalDateTime.now(clock), current.employeeId());
			entityManager.persist(image);
			entityManager.flush();
			return mapper.toDto(image);
		});
	}

	/**
	 * Gắn các ảnh có sẵn trên máy chủ vào cuối danh sách ảnh của sản phẩm, theo đúng thứ tự (sản phẩm chưa có ảnh
	 * thì ảnh đầu là ảnh chính). Dùng khi nhập sản phẩm từ Excel, trong CÙNG transaction thêm sản phẩm.
	 * <p>
	 * Mỗi file được đọc lại và kiểm tra theo đúng quy tắc của {@link #add} (định dạng theo nội dung, dung lượng, kích
	 * thước, chỉ đọc phần đầu file, không giải mã), rồi ghi bản sao như {@link #add}: file tạm, đổi tên nguyên tử vào
	 * thư mục của sản phẩm, transaction rollback thì file bị xoá. Transaction chạy lại (TransactionRetry) thì ghi lại
	 * từ đầu với mã ảnh mới.
	 *
	 * @param createdBy người nhập (ProductImage.createdBy)
	 * @throws ApiException {@code TOO_MANY_IMAGES}, {@code INVALID_IMAGE} (file tạm không còn, hỏng hoặc khác ghi
	 *                      nhận); transaction bị đánh dấu rollback
	 * @throws org.springframework.transaction.IllegalTransactionStateException nếu không có transaction
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public List<ProductImageDto> addCopies(String productId, List<SourceImage> images, String createdBy) {
		if (images.isEmpty()) {
			return List.of();
		}
		Product product = lock(productId);
		String id = product.getProductId();
		long count = imageRepository.countByProductId(id);
		int maxImagesPerProduct = settings.maxImagesPerProduct();
		if (count + images.size() > maxImagesPerProduct) {
			throw new ApiException(ApiErrorCode.TOO_MANY_IMAGES,
					"Mỗi sản phẩm có tối đa " + maxImagesPerProduct + " ảnh",
					Map.of("productId", id, "max", maxImagesPerProduct));
		}
		List<ProductImageDto> added = new ArrayList<>(images.size());
		for (SourceImage source : images) {
			CheckedImage checked = check(readSource(source.file()));
			if (!checked.type().toString().equals(source.contentType())
					|| checked.dimensions().width() != source.width()
					|| checked.dimensions().height() != source.height()) {
				log.warn("Ảnh tạm {} khác thông tin đã kiểm tra ({}, {}x{})", source.file(), source.contentType(),
						source.width(), source.height());
				throw new ApiException(ApiErrorCode.INVALID_IMAGE,
						"Ảnh tạm của dòng này đã thay đổi trên máy chủ, hãy tải file lên lại");
			}
			String imageId = UUID.randomUUID().toString();
			String fileName = imageId + "." + ImageFormats.extension(checked.type());
			files.writeNew(id, fileName, checked.data(), checked.type().toString());
			ProductImage image = new ProductImage(imageId, id, fileName, checked.type().toString(),
					checked.data().length, checked.dimensions().width(), checked.dimensions().height(),
					(int) count + added.size(), LocalDateTime.now(clock), createdBy);
			entityManager.persist(image);
			added.add(mapper.toDto(image));
		}
		entityManager.flush();
		return added;
	}

	/** Đọc file ảnh nguồn, không đọc quá dung lượng tối đa của một ảnh. */
	private byte[] readSource(Path file) {
		try {
			if (Files.size(file) > maxImageBytes()) {
				throw tooLarge();
			}
			return Files.readAllBytes(file);
		} catch (NoSuchFileException e) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE,
					"Ảnh tạm của dòng này không còn trên máy chủ, hãy tải file lên lại");
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được ảnh tạm " + file, e);
		}
	}

	/** Xoá ảnh, các ảnh sau dồn lên (xoá ảnh chính thì ảnh kế tiếp thành ảnh chính). File bị xoá sau khi commit. */
	public void delete(String productId, String imageId) {
		transactionRetry.execute(() -> {
			Product product = lock(productId);
			String id = product.getProductId();
			ProductImage image = imageRepository.findByProductIdAndImageId(id, imageId)
					.orElseThrow(() -> new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND,
							"Không tìm thấy ảnh " + imageId + " của sản phẩm " + id,
							Map.of("productId", id, "imageId", imageId)));
			entityManager.remove(image);
			entityManager.flush();
			List<ProductImage> rest = imageRepository.findByProductIdOrderByPositionAscImageIdAsc(id);
			for (int i = 0; i < rest.size(); i++) {
				rest.get(i).setPosition(i);
			}
			entityManager.flush();
			files.deleteAfterCommit(id, image.getFileName());
			return null;
		});
	}

	/**
	 * Sắp xếp lại ảnh.
	 *
	 * @param imageIds đúng tất cả ảnh hiện có của sản phẩm, mỗi ảnh một lần, theo thứ tự mới
	 * @throws ApiException {@code IMAGE_LIST_CHANGED} nếu danh sách không khớp (thường do máy khác vừa thêm/xoá ảnh)
	 */
	public List<ProductImageDto> reorder(String productId, List<String> imageIds) {
		return transactionRetry.execute(() -> {
			Product product = lock(productId);
			String id = product.getProductId();
			Map<String, ProductImage> images = imageRepository.findByProductIdOrderByPositionAscImageIdAsc(id)
					.stream().collect(Collectors.toMap(ProductImage::getImageId, Function.identity()));
			Set<String> requested = new HashSet<>(imageIds);
			if (requested.size() != imageIds.size() || !requested.equals(images.keySet())) {
				throw new ApiException(ApiErrorCode.IMAGE_LIST_CHANGED,
						ApiErrorCode.IMAGE_LIST_CHANGED.defaultMessage(), Map.of("productId", id));
			}
			for (int i = 0; i < imageIds.size(); i++) {
				images.get(imageIds.get(i)).setPosition(i);
			}
			entityManager.flush();
			return imageIds.stream().map(images::get).map(mapper::toDto).toList();
		});
	}

	// ------------------------------------------------------------------------------------------------

	private CheckedImage check(byte[] data) {
		if (data == null || data.length == 0) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE, "Chưa có nội dung hình ảnh");
		}
		if (data.length > maxImageBytes()) {
			throw tooLarge();
		}
		MediaType type = ImageFormats.detect(data);
		if (type == null) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE, "Chỉ nhận hình ảnh JPEG, PNG hoặc GIF");
		}
		ImageFormats.Dimensions dimensions = ImageFormats.dimensions(data)
				.orElseThrow(() -> new ApiException(ApiErrorCode.INVALID_IMAGE,
						"Không đọc được hình ảnh (file hỏng hoặc không đúng định dạng)"));
		if (dimensions.pixels() > MAX_PIXELS) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE, "Hình ảnh quá lớn (" + dimensions.width() + " x "
					+ dimensions.height() + " pixel), tối đa " + MAX_PIXELS / 1_000_000 + " megapixel");
		}
		return new CheckedImage(data, type, dimensions);
	}

	private ImageContent load(ProductImage image) {
		byte[] data = files.read(image.getProductId(), image.getFileName()).orElseThrow(() -> {
			log.warn("Thiếu file ảnh {} của sản phẩm {} trong nơi lưu file ({})", image.getFileName(),
					image.getProductId(), files.describe());
			return new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND,
					"File ảnh không còn trên máy chủ, vui lòng báo quản trị khôi phục thư mục lưu trữ",
					Map.of("productId", image.getProductId(), "imageId", image.getImageId()));
		});
		return new ImageContent(data, mediaType(image.getContentType()));
	}

	private static MediaType mediaType(String contentType) {
		try {
			return MediaType.parseMediaType(contentType);
		} catch (InvalidMediaTypeException e) {
			return MediaType.APPLICATION_OCTET_STREAM;
		}
	}

	/** Mã sản phẩm gõ/quét được đưa về chữ hoa (mọi mã sản phẩm đều là chữ hoa), như {@link ProductService}. */
	private Product find(String productId) {
		String id = Texts.normalizeId(productId);
		return productRepository.findById(id).orElseThrow(() -> notFound(id));
	}

	/** Khoá dòng sản phẩm tới hết transaction (mã sản phẩm được chuẩn hoá như {@link #find}). */
	private Product lock(String productId) {
		String id = Texts.normalizeId(productId);
		Product product = entityManager.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
		if (product == null) {
			throw notFound(id);
		}
		return product;
	}

	private static ApiException notFound(String productId) {
		return new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm có mã " + productId,
				Map.of("productId", productId));
	}

	static String formatSize(long bytes) {
		if (bytes >= 1024 * 1024 && bytes % (1024 * 1024) == 0) {
			return bytes / (1024 * 1024) + " MB";
		}
		if (bytes >= 1024 && bytes % 1024 == 0) {
			return bytes / 1024 + " KB";
		}
		return bytes + " byte";
	}
}
