package com.omegabook.fx.screens.catalog.products;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import com.omegabook.client.session.ClientContext;
import com.omegabook.fx.concurrent.FxExecutor;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.CatalogFiles;
import com.omegabook.fx.screens.catalog.ImageCache;
import com.omegabook.fx.screens.catalog.ImageCheck;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Ui;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Thư viện ảnh của một sản phẩm: ảnh xem lớn, hàng ảnh thu nhỏ (ảnh đầu là ảnh chính). Ảnh tải và giải mã lần lượt ở
 * luồng nền, giữ bản đã giải mã trong bộ nhớ đệm theo mã ảnh (nội dung một mã ảnh không đổi).
 * <p>
 * Chế độ sửa: thêm ảnh bằng nút hoặc kéo thả file vào, kéo ảnh thu nhỏ để đổi thứ tự, đặt ảnh chính, chuyển trái
 * phải, xoá. Mọi thay đổi chỉ nằm trên máy cho tới khi biểu mẫu được lưu ({@link ProductSaver}). Chỉ dùng trên luồng
 * JavaFX (trừ phần đọc file, giải mã chạy nền).
 */
final class ProductGallery extends VBox {

	/** Ảnh đã giải mã theo "mã sản phẩm/mã ảnh". */
	static final ImageCache CACHE = new ImageCache(30);
	static final int THUMBNAIL = 128;
	static final int PREVIEW = 560;
	private static final DataFormat INDEX = dataFormat("application/x-omegabook-gallery-index");

	/** Một ảnh trên thư viện: đã lưu (có mã ảnh) hoặc mới chọn (có nội dung, chưa gửi). */
	static final class Item {
		private String imageId;
		private final String fileName;
		private byte[] data;
		private Image thumbnail;
		private Image preview;
		private String problem;

		Item(String imageId, String fileName, byte[] data) {
			this.imageId = imageId;
			this.fileName = fileName;
			this.data = data;
		}

		boolean isNew() {
			return imageId == null;
		}

		String imageId() {
			return imageId;
		}

		String fileName() {
			return fileName;
		}

		byte[] data() {
			return data;
		}

		boolean loaded() {
			return preview != null;
		}

		String problem() {
			return problem;
		}
	}

	/** Kết quả đọc các file người dùng chọn (ở luồng nền). */
	record ReadResult(List<Item> accepted, List<String> rejected, int skipped) {
	}

	private final boolean editable;
	private final double previewWidth;
	private final double previewHeight;
	private final double thumbSize;
	private final List<Item> items = new ArrayList<>();
	private final StackPane preview = new StackPane();
	private final ImageView previewView = new ImageView();
	private final Label caption = Ui.label("", "ob-gallery-caption");
	private final Label notice = Ui.label("", "ob-field-error");
	private final FlowPane thumbs = new FlowPane();
	private final Button add = Ui.button("Thêm ảnh", Icons.ADD);
	private final Button main = Ui.button("Đặt làm ảnh chính", Material2OutlinedMZ.STAR_OUTLINE);
	private final Button left = Ui.iconButton(Icons.PREVIOUS, "Chuyển ảnh đang chọn sang trái");
	private final Button right = Ui.iconButton(Icons.NEXT, "Chuyển ảnh đang chọn sang phải");
	private final Button delete = Ui.iconButton(Icons.DELETE, "Xoá ảnh đang chọn");
	private final BooleanProperty reading = new SimpleBooleanProperty(this, "reading", false);

	private String productId;
	private List<String> savedIds = List.of();
	private int selected = -1;
	/** Ảnh đang được kéo để đổi chỗ ({@code -1}: không kéo). Không dựa vào ô nguồn vì hàng ảnh có thể vẽ lại giữa chừng. */
	private int dragFrom = -1;
	/** Tăng mỗi lần đổi bộ ảnh hoặc dừng, để bỏ kết quả tải muộn. */
	private int generation;
	private boolean loadingChain;
	private Runnable onChange = () -> {
	};

	ProductGallery(boolean editable, double previewWidth, double previewHeight, double thumbSize) {
		this.editable = editable;
		this.previewWidth = previewWidth;
		this.previewHeight = previewHeight;
		this.thumbSize = thumbSize;
		getStyleClass().add("ob-gallery");
		setId(editable ? "gallery-editor" : "gallery");

		previewView.setPreserveRatio(true);
		previewView.setSmooth(true);
		previewView.setFitWidth(previewWidth - 16);
		previewView.setFitHeight(previewHeight - 16);
		preview.getStyleClass().add("ob-gallery-preview");
		preview.setPrefSize(previewWidth, previewHeight);
		preview.setMinSize(previewWidth, previewHeight);
		preview.setMaxSize(previewWidth, previewHeight);
		thumbs.getStyleClass().add("ob-thumbs");
		thumbs.setPrefWrapLength(previewWidth);
		notice.setWrapText(true);
		notice.setId("gallery-notice");
		Ui.show(false, notice);
		getChildren().addAll(preview, caption, thumbs);

		if (editable) {
			add.setId("gallery-add");
			main.setId("gallery-main");
			left.setId("gallery-left");
			right.setId("gallery-right");
			delete.setId("gallery-delete");
			add.setOnAction(e -> chooseFiles());
			main.setOnAction(e -> move(selected, 0));
			left.setOnAction(e -> move(selected, selected - 1));
			right.setOnAction(e -> move(selected, selected + 1));
			delete.setOnAction(e -> remove(selected));
			add.disableProperty().bind(reading);
			HBox bar = Ui.row(Ui.SPACE_2, add, main, Ui.spacer(), left, right, delete);
			getChildren().addAll(bar, notice);
			installFileDrop();
		}
		sceneProperty().addListener((obs, old, scene) -> {
			if (scene == null) {
				stop();
			} else if (old == null) {
				loadNext();
			}
		});
		render();
	}

	private static DataFormat dataFormat(String mime) {
		DataFormat existing = DataFormat.lookupMimeType(mime);
		return existing != null ? existing : new DataFormat(mime);
	}

	/** Gọi khi bộ ảnh thay đổi (thêm, xoá, đổi thứ tự). */
	void setOnChange(Runnable action) {
		onChange = action == null ? () -> {
		} : action;
	}

	/** Hiện ảnh đúng như trên server, bỏ thay đổi chưa lưu. */
	void setImages(String product, List<String> imageIds) {
		generation++;
		loadingChain = false;
		productId = product;
		savedIds = List.copyOf(imageIds);
		items.clear();
		for (String imageId : imageIds) {
			Item item = new Item(imageId, null, null);
			ImageCache.Decoded cached = CACHE.get(key(product, imageId));
			if (cached != null) {
				item.thumbnail = cached.thumbnail();
				item.preview = cached.preview();
			}
			items.add(item);
		}
		selected = items.isEmpty() ? -1 : 0;
		Ui.show(false, notice);
		render();
		loadNext();
	}

	/** Dừng tải ảnh (đóng biểu mẫu, rời màn hình). */
	void stop() {
		generation++;
		loadingChain = false;
	}

	static String key(String productId, String imageId) {
		return productId + "/" + imageId;
	}

	List<Item> items() {
		return List.copyOf(items);
	}

	List<String> savedIds() {
		return savedIds;
	}

	int selectedIndex() {
		return selected;
	}

	BooleanProperty readingProperty() {
		return reading;
	}

	/** Bộ ảnh khác với ảnh đã lưu trên server (thêm, xoá hoặc đổi thứ tự). */
	boolean hasChanges() {
		if (items.size() != savedIds.size()) {
			return true;
		}
		for (int i = 0; i < items.size(); i++) {
			if (!Objects.equals(items.get(i).imageId, savedIds.get(i))) {
				return true;
			}
		}
		return false;
	}

	/** Các ảnh cần lưu theo thứ tự; {@code onlyNew}: chỉ ảnh mới chọn (thêm sản phẩm mới). */
	List<ProductSaver.Slot> slots(boolean onlyNew) {
		return items.stream().filter(item -> !onlyNew || item.isNew())
				.map(item -> new ProductSaver.Slot(item.imageId, item.fileName, item.data)).toList();
	}

	/**
	 * Sau khi lưu: ảnh mới đã tải lên nhận mã ảnh, bỏ nội dung gốc, bản đã giải mã vào bộ nhớ đệm để khỏi tải lại.
	 *
	 * @param sent các ảnh đã gửi, cùng thứ tự với {@code imageIds}
	 */
	static void remember(String productId, List<Item> sent, String[] imageIds) {
		for (int i = 0; i < sent.size() && i < imageIds.length; i++) {
			Item item = sent.get(i);
			if (imageIds[i] != null && item.isNew()) {
				item.imageId = imageIds[i];
				item.data = null;
				if (item.preview != null) {
					CACHE.put(key(productId, imageIds[i]), new ImageCache.Decoded(item.thumbnail, item.preview));
				}
			}
		}
	}

	// ---------------------------------------------------------------- tải ảnh đã lưu

	private void loadNext() {
		if (loadingChain || getScene() == null) {
			return;
		}
		Item next = items.stream().filter(item -> item.imageId != null && item.preview == null && item.problem == null)
				.findFirst().orElse(null);
		if (next == null) {
			return;
		}
		loadingChain = true;
		int request = generation;
		String product = productId;
		String imageId = next.imageId;
		FxExecutor.io().execute(() -> {
			ImageCache.Decoded decoded = null;
			String problem;
			try {
				decoded = CACHE.load(key(product, imageId), () -> ClientContext.api().productImage(product, imageId),
						THUMBNAIL, PREVIEW);
				problem = decoded == null ? "Không đọc được hình ảnh" : null;
			} catch (Exception e) {
				problem = "Không tải được hình ảnh";
			}
			ImageCache.Decoded result = decoded;
			String error = problem;
			Platform.runLater(() -> {
				if (request != generation) {
					return;
				}
				loadingChain = false;
				if (items.contains(next)) {
					if (result != null) {
						next.thumbnail = result.thumbnail();
						next.preview = result.preview();
					} else {
						next.problem = error;
					}
				}
				render();
				loadNext();
			});
		});
	}

	// ---------------------------------------------------------------- thêm ảnh

	private void chooseFiles() {
		List<Path> files = CatalogFiles.picker().openImages(this);
		if (!files.isEmpty()) {
			addFiles(files);
		}
	}

	/** Đọc, kiểm tra và giải mã các file ở luồng nền rồi thêm vào cuối (chưa gửi lên server). */
	void addFiles(List<Path> files) {
		if (!editable || files.isEmpty()) {
			return;
		}
		int room = ImageCheck.maxImages() - items.size();
		if (room <= 0) {
			showNotice("Mỗi sản phẩm có tối đa " + ImageCheck.maxImages() + " ảnh, hãy xoá bớt ảnh trước khi thêm");
			return;
		}
		List<Path> copy = List.copyOf(files);
		Tasks.call(() -> read(copy, room)).busy(reading).onSuccess(this::added)
				.onError(error -> showNotice("Không đọc được ảnh: " + error.getMessage())).start();
	}

	/** <b>Chạy trên luồng nền.</b> */
	static ReadResult read(List<Path> files, int room) {
		List<Item> accepted = new ArrayList<>();
		List<String> rejected = new ArrayList<>();
		int skipped = 0;
		for (Path file : files) {
			if (accepted.size() >= room) {
				skipped++;
				continue;
			}
			String name = file.getFileName() == null ? file.toString() : file.getFileName().toString();
			String problem;
			byte[] data = null;
			try {
				if (!Files.isRegularFile(file)) {
					problem = "không phải file";
				} else if (Files.size(file) > ImageCheck.maxBytes()) {
					problem = ImageCheck.tooLarge();
				} else {
					data = Files.readAllBytes(file);
					problem = ImageCheck.problem(data);
				}
			} catch (IOException | RuntimeException e) {
				problem = "không đọc được file (" + e.getMessage() + ")";
			}
			ImageCache.Decoded decoded = problem == null ? ImageCache.decode(data, THUMBNAIL, PREVIEW) : null;
			if (problem == null && decoded == null) {
				problem = "không đọc được nội dung ảnh";
			}
			if (problem != null) {
				rejected.add(name + ": " + problem);
			} else {
				Item item = new Item(null, name, data);
				item.thumbnail = decoded.thumbnail();
				item.preview = decoded.preview();
				accepted.add(item);
			}
		}
		return new ReadResult(accepted, rejected, skipped);
	}

	private void added(ReadResult result) {
		int room = Math.max(0, ImageCheck.maxImages() - items.size());
		List<Item> accepted = result.accepted().subList(0, Math.min(room, result.accepted().size()));
		int skipped = result.skipped() + result.accepted().size() - accepted.size();
		List<String> messages = new ArrayList<>();
		if (!result.rejected().isEmpty()) {
			messages.add("Không thêm được " + result.rejected().size() + " ảnh. " + String.join("; ", result.rejected()));
		}
		if (skipped > 0) {
			messages.add("Mỗi sản phẩm có tối đa " + ImageCheck.maxImages() + " ảnh, đã bỏ qua " + skipped + " ảnh");
		}
		if (!accepted.isEmpty()) {
			selected = items.size();
			items.addAll(accepted);
			render();
			onChange.run();
		}
		if (messages.isEmpty()) {
			Ui.show(false, notice);
		} else {
			showNotice(String.join("\n", messages));
		}
	}

	private void showNotice(String text) {
		notice.setText(text);
		Ui.show(true, notice);
	}

	private void installFileDrop() {
		setOnDragOver(e -> {
			if (e.getGestureSource() == null && e.getDragboard().hasFiles() && !reading.get()) {
				e.acceptTransferModes(TransferMode.COPY);
				if (!getStyleClass().contains("drag-over")) {
					getStyleClass().add("drag-over");
				}
			}
			e.consume();
		});
		setOnDragExited(e -> getStyleClass().remove("drag-over"));
		setOnDragDropped(e -> {
			Dragboard board = e.getDragboard();
			boolean ok = board.hasFiles();
			if (ok) {
				addFiles(board.getFiles().stream().map(java.io.File::toPath).toList());
			}
			getStyleClass().remove("drag-over");
			e.setDropCompleted(ok);
			e.consume();
		});
	}

	// ---------------------------------------------------------------- sắp xếp, xoá

	/** Chuyển ảnh ở {@code from} tới vị trí {@code to}; vị trí 0 là ảnh chính. */
	void move(int from, int to) {
		if (from < 0 || from >= items.size() || to < 0 || to >= items.size() || from == to) {
			return;
		}
		items.add(to, items.remove(from));
		selected = to;
		render();
		onChange.run();
	}

	/** Bỏ ảnh khỏi thư viện; ảnh đã lưu chỉ bị xoá trên server khi lưu. */
	void remove(int index) {
		if (index < 0 || index >= items.size()) {
			return;
		}
		items.remove(index);
		selected = Math.min(index, items.size() - 1);
		render();
		onChange.run();
	}

	void select(int index) {
		if (index >= 0 && index < items.size()) {
			selected = index;
			render();
		}
	}

	// ---------------------------------------------------------------- vẽ

	private void render() {
		Item current = selected >= 0 && selected < items.size() ? items.get(selected) : null;
		if (current != null && current.preview != null) {
			previewView.setImage(current.preview);
			preview.getChildren().setAll(previewView);
		} else {
			previewView.setImage(null);
			preview.getChildren().setAll(placeholder(current));
		}
		thumbs.getChildren().clear();
		for (int i = 0; i < items.size(); i++) {
			thumbs.getChildren().add(thumb(items.get(i), i));
		}
		Ui.show(!items.isEmpty() && (editable || items.size() > 1), thumbs);
		String text = current == null ? (editable ? "Chưa có ảnh" : "")
				: "Ảnh " + (selected + 1) + "/" + items.size() + (selected == 0 ? " · ảnh chính" : "")
						+ (current.isNew() ? " · ảnh mới" : "");
		caption.setText(editable && hasChanges() ? text + " (chưa lưu, lưu khi bấm nút lưu)" : text);
		Ui.show(!caption.getText().isEmpty(), caption);
		if (editable) {
			boolean has = current != null;
			main.setDisable(!has || selected == 0);
			left.setDisable(!has || selected == 0);
			right.setDisable(!has || selected >= items.size() - 1);
			delete.setDisable(!has);
		}
	}

	private Node placeholder(Item current) {
		if (current == null) {
			if (!editable) {
				VBox empty = new VBox(Ui.SPACE_2, Icons.of(Icons.IMAGE), Ui.label("Chưa có ảnh", "text-muted"));
				empty.setAlignment(Pos.CENTER);
				return empty;
			}
			Label title = Ui.label("Kéo thả ảnh vào đây", "ob-dropzone-title");
			Label text = Ui.label("hoặc bấm \"Thêm ảnh\" · JPEG, PNG, GIF tối đa " + ImageCheck.maxBytes() / (1024 * 1024)
					+ " MB · tối đa " + ImageCheck.maxImages() + " ảnh, ảnh đầu là ảnh chính", "ob-dropzone-text");
			text.setWrapText(true);
			VBox zone = new VBox(Icons.of(Material2OutlinedAL.ADD_PHOTO_ALTERNATE, 28), title, text);
			zone.getStyleClass().add("ob-dropzone");
			zone.setId("gallery-dropzone");
			zone.setMaxSize(previewWidth - 16, previewHeight - 16);
			return zone;
		}
		if (current.problem != null) {
			VBox box = new VBox(Ui.SPACE_2, Icons.of(Icons.WARNING), Ui.label(current.problem, "text-muted"));
			box.setAlignment(Pos.CENTER);
			return box;
		}
		return Skeleton.line(previewWidth - 48, previewHeight - 48);
	}

	private Node thumb(Item item, int index) {
		StackPane tile = new StackPane();
		tile.getStyleClass().add("ob-thumb");
		tile.setId("gallery-thumb-" + index);
		tile.setPrefSize(thumbSize, thumbSize);
		tile.setMinSize(thumbSize, thumbSize);
		tile.setMaxSize(thumbSize, thumbSize);
		if (index == selected) {
			tile.getStyleClass().add("selected");
		}
		if (item.thumbnail != null) {
			ImageView view = new ImageView(item.thumbnail);
			view.setPreserveRatio(true);
			view.setSmooth(true);
			view.setFitWidth(thumbSize - 8);
			view.setFitHeight(thumbSize - 8);
			tile.getChildren().add(view);
		} else if (item.problem != null) {
			tile.getChildren().add(Icons.of(Icons.WARNING, 18));
		} else {
			tile.getChildren().add(Skeleton.line(thumbSize - 12, thumbSize - 12));
		}
		if (index == 0 || item.isNew() || item.problem != null) {
			Label badge = Ui.label(index == 0 ? "Chính" : item.problem != null ? "Lỗi" : "Mới", "ob-thumb-badge");
			if (index != 0) {
				badge.getStyleClass().add(item.problem != null ? "problem" : "new");
			}
			StackPane.setAlignment(badge, Pos.TOP_LEFT);
			tile.getChildren().add(badge);
		}
		Tooltip.install(tile, new Tooltip("Ảnh " + (index + 1) + (index == 0 ? " (ảnh chính)" : "")
				+ (item.isNew() ? " – ảnh mới chưa lưu: " + item.fileName : "")
				+ (item.problem == null ? "" : " – " + item.problem) + (editable ? "\nKéo để đổi thứ tự" : "")));
		tile.setOnMouseClicked(e -> select(index));
		if (editable) {
			tile.setOnDragDetected(e -> {
				Dragboard board = tile.startDragAndDrop(TransferMode.MOVE);
				dragFrom = index;
				ClipboardContent content = new ClipboardContent();
				content.put(INDEX, index);
				board.setContent(content);
				if (item.thumbnail != null) {
					board.setDragView(item.thumbnail);
				}
				e.consume();
			});
			tile.setOnDragOver(e -> {
				if (dragFrom >= 0 && e.getDragboard().hasContent(INDEX)) {
					e.acceptTransferModes(TransferMode.MOVE);
					if (!tile.getStyleClass().contains("drop-target")) {
						tile.getStyleClass().add("drop-target");
					}
					e.consume();
				}
			});
			tile.setOnDragExited(e -> tile.getStyleClass().remove("drop-target"));
			tile.setOnDragDone(e -> dragFrom = -1);
			tile.setOnDragDropped(e -> {
				int from = dragFrom;
				boolean ok = from >= 0;
				if (ok) {
					move(from, index);
				}
				e.setDropCompleted(ok);
				e.consume();
			});
		}
		return tile;
	}
}
