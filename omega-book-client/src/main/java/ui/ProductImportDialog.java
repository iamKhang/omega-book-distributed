package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.catalog.ImportPreview;
import com.omegabook.client.catalog.ImportPreview.Filter;
import com.omegabook.client.catalog.ImportPreview.RowStatus;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.ImageFiles;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;

/**
 * Nhập sách và văn phòng phẩm từ file Excel theo mẫu (giai đoạn 9, docs/nghiep-vu-nhap-san-pham-excel.md): tải mẫu,
 * chọn file và tải lên để server kiểm tra, xem trước từng dòng (trạng thái, thông báo, ảnh), nhập các dòng hợp lệ, tải
 * file lỗi, huỷ lần nhập. Mọi lời gọi server chạy nền; trong lúc chờ các nút bị khoá và không đóng được hộp thoại.
 */
final class ProductImportDialog {

	private static final int THUMBNAIL = 120;
	private static final int TABLE_COLUMNS_MESSAGE = 6;

	private final OmegaBookApi api = ClientContext.api();
	private final JDialog dialog;
	private final JLabel lbl_file = Ui.bold("Chưa chọn file");
	private final JLabel lbl_summary = new JLabel(" ");
	private final JLabel lbl_hint = new JLabel(" ");
	private final JProgressBar progress = new JProgressBar();
	private final JLabel lbl_progress = new JLabel(" ");
	private final JButton btn_template = Ui.button("Tải file mẫu", "excel.svg");
	private final JButton btn_choose = Ui.primaryButton("Chọn file và kiểm tra...", "add.svg");
	private final JComboBox<Filter> cmb_filter = new JComboBox<>(Filter.values());
	private final JTabbedPane tabs = new JTabbedPane();
	private final SheetTable books = new SheetTable(ImportPreview.BOOK_SHEET, ProductKind.BOOK);
	private final SheetTable stationery = new SheetTable(ImportPreview.STATIONERY_SHEET, ProductKind.STATIONERY);
	private final JTextArea txa_messages = new JTextArea(5, 40);
	private final JLabel lbl_images = new JLabel("Ảnh");
	private final JPanel pnl_thumbnails = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
	private final JButton btn_commit = Ui.primaryButton("Nhập dòng hợp lệ", "check.svg");
	private final JButton btn_errors = Ui.button("Tải file lỗi", "excel.svg");
	private final JButton btn_cancelImport = Ui.button("Huỷ lần nhập", "close.svg");
	private final JButton btn_close = new JButton("Đóng");
	private final BusyGuard guard;

	/** Kết quả kiểm tra (hoặc kết quả ghi) đang hiển thị, {@code null} khi chưa tải file. */
	private ProductImportDto current;
	private boolean createdAny;
	private File lastDirectory = new File(System.getProperty("user.home"));
	/** Tăng mỗi lần chọn dòng khác, để bỏ qua ảnh của dòng cũ tải về muộn. */
	private int thumbnailRequest;
	/** Ảnh thu nhỏ đã tải (khoá: lần nhập/sheet/dòng/vị trí), giữ tối đa 300 ảnh. */
	private final Map<String, ImageIcon> thumbnails = new LinkedHashMap<>(64, 0.75f, true) {
		private static final long serialVersionUID = 1L;

		@Override
		protected boolean removeEldestEntry(Map.Entry<String, ImageIcon> eldest) {
			return size() > 300;
		}
	};

	private ProductImportDialog(Component parent) {
		Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		dialog = new JDialog(owner, "Nhập sản phẩm từ Excel", JDialog.ModalityType.APPLICATION_MODAL);
		guard = new BusyGuard(dialog, btn_template, btn_choose, btn_commit, btn_errors, btn_cancelImport, btn_close,
				cmb_filter);

		JPanel root = new JPanel(new BorderLayout(0, 8));
		root.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		root.add(header(), BorderLayout.NORTH);
		root.add(center(), BorderLayout.CENTER);
		root.add(footer(), BorderLayout.SOUTH);
		dialog.setContentPane(root);

		btn_template.addActionListener(e -> downloadTemplate());
		btn_choose.addActionListener(e -> chooseAndUpload());
		cmb_filter.addActionListener(e -> renderRows());
		btn_commit.addActionListener(e -> commit());
		btn_errors.addActionListener(e -> downloadErrors());
		btn_cancelImport.addActionListener(e -> cancelImport());
		btn_close.addActionListener(e -> close());
		dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		dialog.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				close();
			}
		});
		render();
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
	}

	/**
	 * Mở hộp thoại (chặn tới khi đóng).
	 *
	 * @return {@code true} nếu đã thêm ít nhất một sản phẩm (màn hình Sản phẩm tải lại danh sách)
	 */
	static boolean show(Component parent) {
		ProductImportDialog view = new ProductImportDialog(parent);
		view.dialog.setVisible(true);
		return view.createdAny;
	}

	// ------------------------------------------------------------------------------------------------ bố cục

	private JPanel header() {
		JPanel actions = Ui.row(btn_template, btn_choose, new JLabel("Lọc:"), cmb_filter);
		btn_template.setToolTipText("Mẫu có hai sheet Sach và VanPhongPham, danh sách chọn theo danh mục hiện tại");
		btn_choose.setToolTipText("File .xlsx theo mẫu, tối đa " + OmegaBookApi.megabytes(
				OmegaBookApi.MAX_IMPORT_FILE_BYTES) + ", tối đa 1.000 dòng; chưa thêm sản phẩm nào cho tới khi bấm Nhập");
		progress.setIndeterminate(true);
		progress.setVisible(false);
		progress.setPreferredSize(new Dimension(160, 16));
		JPanel status = Ui.row(progress, lbl_progress);

		JPanel info = new JPanel(new BorderLayout());
		JPanel lines = new JPanel(new java.awt.GridLayout(0, 1, 0, 2));
		lines.add(lbl_file);
		lines.add(lbl_summary);
		lines.add(lbl_hint);
		info.add(lines, BorderLayout.CENTER);
		info.add(status, BorderLayout.SOUTH);

		JPanel panel = new JPanel(new BorderLayout(0, 4));
		panel.add(actions, BorderLayout.NORTH);
		panel.add(info, BorderLayout.CENTER);
		return panel;
	}

	private JSplitPane center() {
		tabs.addTab("Sách", books.scroll);
		tabs.addTab("Văn phòng phẩm", stationery.scroll);
		tabs.addChangeListener(e -> showSelected());

		txa_messages.setEditable(false);
		txa_messages.setLineWrap(true);
		txa_messages.setWrapStyleWord(true);
		txa_messages.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Chọn một dòng để xem thông báo");
		JScrollPane messages = new JScrollPane(txa_messages);
		JScrollPane images = new JScrollPane(pnl_thumbnails);
		images.setPreferredSize(new Dimension(400, THUMBNAIL + 30));
		JPanel imagePanel = new JPanel(new BorderLayout());
		imagePanel.add(lbl_images, BorderLayout.NORTH);
		imagePanel.add(images, BorderLayout.CENTER);
		JPanel detail = new JPanel(new java.awt.GridLayout(1, 2, 8, 0));
		detail.add(Ui.titled("Thông báo của dòng", messages));
		detail.add(Ui.titled("Ảnh (ảnh đầu là ảnh chính)", imagePanel));
		detail.setPreferredSize(new Dimension(1100, THUMBNAIL + 70));

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, detail);
		split.setResizeWeight(1.0);
		tabs.setPreferredSize(new Dimension(1100, 400));
		return split;
	}

	private JPanel footer() {
		btn_errors.setToolTipText("Các dòng lỗi kèm ảnh và cột \"Lỗi\"; sửa rồi tải lên lại");
		btn_cancelImport.setToolTipText("Bỏ lần kiểm tra này (xoá ảnh tạm trên máy chủ), không thêm sản phẩm nào");
		JPanel panel = new JPanel(new BorderLayout());
		JLabel note = new JLabel("Chỉ thêm sản phẩm mới; tồn kho 0, giá vốn 0 như thêm tay. Dòng đã có (trùng ISBN, mã "
				+ "vạch) được bỏ qua.");
		note.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
		panel.add(note, BorderLayout.WEST);
		panel.add(Ui.row(btn_commit, btn_errors, btn_cancelImport, btn_close), BorderLayout.EAST);
		return panel;
	}

	// ------------------------------------------------------------------------------------------------ hiển thị

	/** Hiện {@code result} (kết quả kiểm tra hoặc ghi) lên mọi phần của hộp thoại. */
	private void show(ProductImportDto result) {
		current = result;
		render();
	}

	private void render() {
		ProductImportDto result = current;
		if (result == null) {
			lbl_file.setText("Chưa chọn file");
			lbl_summary.setText("Bấm \"Tải file mẫu\" để lấy mẫu, điền rồi bấm \"Chọn file và kiểm tra...\"");
			lbl_hint.setText(" ");
		} else {
			lbl_file.setText(result.fileName() + "  ·  " + result.importId() + "  ·  "
					+ result.status().displayName());
			lbl_summary.setText(ImportPreview.summary(result));
			lbl_hint.setText(hint(result));
		}
		boolean committable = ImportPreview.committable(result);
		btn_commit.setText(committable ? "Nhập " + result.validRows() + " dòng hợp lệ" : "Nhập dòng hợp lệ");
		btn_commit.setEnabled(committable);
		btn_errors.setEnabled(ImportPreview.hasErrors(result) && result.status() != ProductImportStatus.EXPIRED
				&& result.status() != ProductImportStatus.CANCELLED);
		btn_cancelImport.setEnabled(result != null && result.status() == ProductImportStatus.VALIDATED);
		renderRows();
	}

	private static String hint(ProductImportDto result) {
		List<String> parts = new ArrayList<>();
		if (result.status() == ProductImportStatus.VALIDATED && result.expiresAt() != null) {
			parts.add("Chưa thêm sản phẩm nào. Kết quả kiểm tra giữ tới " + Ui.format(result.expiresAt()));
		}
		if (result.sameFileImportId() != null) {
			parts.add("Lưu ý: đúng file này đã được nhập ở lần " + result.sameFileImportId()
					+ " (các dòng đã thêm khi đó sẽ bị bỏ qua)");
		}
		return parts.isEmpty() ? " " : String.join("  ·  ", parts);
	}

	private void renderRows() {
		Filter filter = (Filter) cmb_filter.getSelectedItem();
		books.show(ImportPreview.rows(current, ImportPreview.BOOK_SHEET, filter));
		stationery.show(ImportPreview.rows(current, ImportPreview.STATIONERY_SHEET, filter));
		tabs.setTitleAt(0, "Sách (" + books.rows.size() + ")");
		tabs.setTitleAt(1, "Văn phòng phẩm (" + stationery.rows.size() + ")");
		if (books.rows.isEmpty() && !stationery.rows.isEmpty()) {
			tabs.setSelectedIndex(1);
		}
		showSelected();
	}

	private SheetTable selectedSheet() {
		return tabs.getSelectedIndex() == 1 ? stationery : books;
	}

	/** Thông báo và ảnh của dòng đang chọn ở sheet đang mở. */
	private void showSelected() {
		ProductImportRowDto row = selectedSheet().selected();
		int request = ++thumbnailRequest;
		pnl_thumbnails.removeAll();
		if (row == null) {
			txa_messages.setText("");
			lbl_images.setText("Ảnh");
		} else {
			List<String> messages = ImportPreview.messages(row);
			txa_messages.setText(messages.isEmpty() ? "Dòng " + row.rowNumber() + ": không có lỗi, cảnh báo"
					: "Dòng " + row.rowNumber() + ":\n" + String.join("\n", messages));
			txa_messages.setCaretPosition(0);
			int count = row.images() == null ? 0 : row.images().size();
			lbl_images.setText(count == 0 ? "Dòng này không có ảnh hợp lệ" : count + " ảnh");
			if (current != null && count > 0 && thumbnailsAvailable(current)) {
				for (int position = 0; position < count; position++) {
					pnl_thumbnails.add(thumbnail(current.importId(), row, position, request));
				}
			} else if (count > 0) {
				lbl_images.setText(count + " ảnh (ảnh tạm đã bị xoá, không xem được)");
			}
		}
		pnl_thumbnails.revalidate();
		pnl_thumbnails.repaint();
	}

	/** Ảnh tạm còn trên server: lần nhập chưa hết hạn, chưa huỷ. */
	private static boolean thumbnailsAvailable(ProductImportDto result) {
		return result.status() == ProductImportStatus.VALIDATED || result.status() == ProductImportStatus.COMMITTED;
	}

	private JLabel thumbnail(String importId, ProductImportRowDto row, int position, int request) {
		JLabel label = new JLabel("...", SwingConstants.CENTER);
		label.setPreferredSize(new Dimension(THUMBNAIL, THUMBNAIL));
		label.setBorder(BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor") == null
				? Color.LIGHT_GRAY
				: UIManager.getColor("Component.borderColor")));
		label.setToolTipText(position == 0 ? "Ảnh chính" : "Ảnh " + (position + 1));
		String key = importId + "/" + row.sheet() + "/" + row.rowNumber() + "/" + position;
		ImageIcon cached = thumbnails.get(key);
		if (cached != null) {
			label.setText(null);
			label.setIcon(cached);
			return label;
		}
		Background.run(() -> {
			byte[] data = api.productImportImage(importId, row.sheet(), row.rowNumber(), position, THUMBNAIL * 2);
			java.awt.image.BufferedImage image = ImageFiles.decode(data, THUMBNAIL, THUMBNAIL);
			return image == null ? null : new ImageIcon(image);
		}, icon -> {
			if (icon == null) {
				label.setText("Không xem được");
				return;
			}
			thumbnails.put(key, icon);
			if (request == thumbnailRequest) {
				label.setText(null);
				label.setIcon(icon);
			}
		}, error -> {
			if (request == thumbnailRequest) {
				label.setText("Lỗi tải ảnh");
				label.setToolTipText(Toasts.message(error));
			}
		});
		return label;
	}

	// ------------------------------------------------------------------------------------------------ thao tác

	/** Chạy nền kèm thanh chờ và chữ mô tả; xong thì ẩn thanh chờ trước khi gọi callback. */
	private <T> void busy(String text, java.util.concurrent.Callable<T> work, java.util.function.Consumer<T> onSuccess,
			java.util.function.Consumer<Throwable> onError) {
		boolean started = guard.run(work, result -> {
			idle();
			onSuccess.accept(result);
		}, error -> {
			idle();
			onError.accept(error);
		});
		if (started) {
			progress.setVisible(true);
			lbl_progress.setText(text);
		}
	}

	private void idle() {
		progress.setVisible(false);
		lbl_progress.setText(" ");
		// BusyGuard trả lại trạng thái cũ của các nút; trạng thái đúng theo kết quả mới được đặt lại ở render()
	}

	private void downloadTemplate() {
		Path file = ExcelChooser.chooseSaveFile(dialog, "MauNhapSanPham.xlsx");
		if (file == null) {
			return;
		}
		busy("Đang tải file mẫu...", () -> {
			write(file, api.productImportTemplate());
			return file;
		}, saved -> info("Đã lưu file mẫu " + saved.getFileName()
				+ ". Điền sheet Sach và VanPhongPham, dán ảnh vào cột Ảnh rồi tải lên."), this::error);
	}

	private void chooseAndUpload() {
		if (current != null && current.status() == ProductImportStatus.VALIDATED && current.validRows() > 0
				&& JOptionPane.showConfirmDialog(dialog,
						"Lần kiểm tra hiện tại chưa được nhập. Chọn file khác thì lần này sẽ bị huỷ. Tiếp tục?",
						"Chọn file khác", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		JFileChooser chooser = new JFileChooser(lastDirectory);
		chooser.setDialogTitle("Chọn file Excel nhập sản phẩm");
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		chooser.setFileFilter(new FileNameExtensionFilter("Excel (*.xlsx)", "xlsx"));
		if (chooser.showOpenDialog(dialog) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		File selected = chooser.getSelectedFile();
		lastDirectory = selected.getParentFile();
		Path file = selected.toPath();
		long size = file.toFile().length();
		if (size > OmegaBookApi.MAX_IMPORT_FILE_BYTES) {
			JOptionPane.showMessageDialog(dialog, "File " + selected.getName() + " nặng " + OmegaBookApi.megabytes(size)
					+ ", tối đa " + OmegaBookApi.megabytes(OmegaBookApi.MAX_IMPORT_FILE_BYTES)
					+ ".\nHãy chia thành nhiều file hoặc giảm dung lượng ảnh (ảnh lớn hơn 1.600 px không cần thiết).",
					"File quá lớn", JOptionPane.WARNING_MESSAGE);
			return;
		}
		ProductImportDto previous = current;
		busy("Đang tải lên " + OmegaBookApi.megabytes(size) + " và kiểm tra (file nhiều ảnh có thể mất vài phút)...",
				() -> {
					ProductImportDto result = api.uploadProductImport(file);
					cancelQuietly(previous);
					return result;
				}, result -> {
					thumbnails.clear();
					cmb_filter.setSelectedItem(Filter.ALL);
					show(result);
				}, this::uploadFailed);
	}

	/** Huỷ lần kiểm tra cũ chưa nhập (chạy nền, lỗi bỏ qua: lần nhập tự hết hạn sau 24 giờ). */
	private void cancelQuietly(ProductImportDto previous) {
		if (previous != null && previous.status() == ProductImportStatus.VALIDATED) {
			try {
				api.cancelProductImport(previous.importId());
			} catch (RuntimeException e) {
				// Không sao: server tự dọn lần nhập quá hạn
			}
		}
	}

	private void uploadFailed(Throwable error) {
		if (error instanceof ApiException api && api.is(ApiErrorCode.IMPORT_FILE_INVALID)) {
			// Lỗi cả file (thiếu cột, sai mẫu...): server nối các vấn đề bằng "; "
			JOptionPane.showMessageDialog(dialog,
					"File không đúng mẫu, chưa kiểm tra được dòng nào:\n- " + api.getMessage().replace("; ", "\n- "),
					"File không đúng mẫu", JOptionPane.WARNING_MESSAGE);
			return;
		}
		if (error instanceof ApiException api && api.is(ApiErrorCode.FILE_TOO_LARGE)) {
			JOptionPane.showMessageDialog(dialog, api.getMessage(), "File quá lớn", JOptionPane.WARNING_MESSAGE);
			return;
		}
		error(error);
	}

	private void commit() {
		ProductImportDto result = current;
		if (!ImportPreview.committable(result)) {
			return;
		}
		String message = "Thêm " + result.validRows() + " sản phẩm mới từ file " + result.fileName() + "?";
		if (result.warningRows() > 0) {
			message += "\n" + result.warningRows() + " dòng có cảnh báo (có thể trùng sản phẩm đã có) vẫn được thêm.";
		}
		if (result.errorRows() + result.skippedRows() > 0) {
			message += "\nDòng lỗi (" + result.errorRows() + ") và dòng bỏ qua (" + result.skippedRows()
					+ ") không được thêm.";
		}
		if (JOptionPane.showConfirmDialog(dialog, message, "Nhập sản phẩm", JOptionPane.YES_NO_OPTION,
				JOptionPane.QUESTION_MESSAGE) != JOptionPane.YES_OPTION) {
			return;
		}
		String importId = result.importId();
		busy("Đang thêm " + result.validRows() + " sản phẩm...", () -> api.commitProductImport(importId),
				this::committed, error -> commitFailed(importId, error));
	}

	private void committed(ProductImportDto result) {
		show(result);
		if (result.createdRows() > 0) {
			createdAny = true;
		}
		String message = "Đã thêm " + result.createdRows() + " sản phẩm.";
		if (result.failedRows() > 0) {
			message += "\n" + result.failedRows() + " dòng lỗi khi ghi (ví dụ ISBN vừa được dùng cho sản phẩm khác).";
		}
		if (ImportPreview.hasErrors(result)) {
			message += "\nBấm \"Tải file lỗi\" để lấy các dòng lỗi, sửa rồi tải lên lại.";
		}
		JOptionPane.showMessageDialog(dialog, message, "Kết quả nhập",
				result.failedRows() > 0 ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
	}

	private void commitFailed(String importId, Throwable error) {
		if (error instanceof ApiException api && api.is(ApiErrorCode.IMPORT_ALREADY_COMMITTED)) {
			// Bấm hai lần hoặc máy khác đã ghi: xem lại kết quả thay vì báo lỗi
			busy("Đang tải kết quả...", () -> this.api.productImport(importId), result -> {
				show(result);
				createdAny |= result.createdRows() > 0;
				info("Lần nhập này đã được ghi rồi; đây là kết quả.");
			}, this::error);
			return;
		}
		if (error instanceof ApiException api && api.is(ApiErrorCode.IMPORT_NOT_COMMITTABLE)) {
			JOptionPane.showMessageDialog(dialog, api.getMessage(), "Không nhập được", JOptionPane.WARNING_MESSAGE);
			busy("Đang tải lại...", () -> this.api.productImport(importId), this::show, e -> {
				current = null;
				render();
			});
			return;
		}
		if (error instanceof ApiException api && api.status() == 0) {
			// Hết thời gian chờ hoặc mất kết nối: server có thể vẫn ghi xong, xem lại trạng thái trước khi bấm lại
			JOptionPane.showMessageDialog(dialog, api.getMessage()
					+ "\nBấm \"Đóng\" rồi mở lại, hoặc chờ một lát rồi tải lại kết quả.", "Chưa rõ kết quả",
					JOptionPane.WARNING_MESSAGE);
			busy("Đang tải lại kết quả...", () -> this.api.productImport(importId), result -> {
				show(result);
				createdAny |= result.createdRows() > 0;
			}, this::error);
			return;
		}
		error(error);
	}

	private void downloadErrors() {
		ProductImportDto result = current;
		if (!ImportPreview.hasErrors(result)) {
			return;
		}
		String base = result.fileName() == null ? "nhap-san-pham" : result.fileName().replaceFirst("(?i)\\.xlsx$", "");
		Path file = ExcelChooser.chooseSaveFile(dialog, base + "-loi.xlsx");
		if (file == null) {
			return;
		}
		String importId = result.importId();
		busy("Đang tạo file lỗi...", () -> {
			write(file, api.productImportErrors(importId));
			return file;
		}, saved -> info("Đã lưu file lỗi " + saved.getFileName() + " (cột \"Lỗi\" ghi lí do từng dòng)."),
				this::error);
	}

	private void cancelImport() {
		ProductImportDto result = current;
		if (result == null || result.status() != ProductImportStatus.VALIDATED) {
			return;
		}
		if (JOptionPane.showConfirmDialog(dialog, "Huỷ lần kiểm tra " + result.importId()
				+ "? Không sản phẩm nào được thêm, ảnh tạm trên máy chủ bị xoá.", "Huỷ lần nhập",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		String importId = result.importId();
		busy("Đang huỷ...", () -> {
			api.cancelProductImport(importId);
			return api.productImport(importId);
		}, this::show, error -> {
			if (error instanceof ApiException api && api.is(ApiErrorCode.IMPORT_NOT_COMMITTABLE)) {
				// Đã hết hạn, đã huỷ ở nơi khác: coi như xong
				current = null;
				render();
				return;
			}
			error(error);
		});
	}

	private void close() {
		if (guard.isBusy()) {
			info("Đang xử lí, vui lòng chờ xong rồi đóng.");
			return;
		}
		ProductImportDto result = current;
		if (result != null && result.status() == ProductImportStatus.VALIDATED && result.validRows() > 0) {
			int answer = JOptionPane.showConfirmDialog(dialog,
					"Chưa nhập " + result.validRows() + " dòng hợp lệ. Đóng và huỷ lần kiểm tra này?", "Đóng",
					JOptionPane.YES_NO_OPTION);
			if (answer != JOptionPane.YES_OPTION) {
				return;
			}
			// Huỷ nền, không chờ: lỗi bỏ qua vì lần nhập tự hết hạn sau 24 giờ
			Background.run(() -> {
				cancelQuietly(result);
				return null;
			}, ignored -> {
			}, ignored -> {
			});
		}
		dialog.dispose();
	}

	/** Ghi file tạm cạnh đích rồi đổi tên, để lỗi giữa chừng không làm hỏng file cũ. */
	private static void write(Path file, byte[] data) throws IOException {
		Path absolute = file.toAbsolutePath();
		Path temp = Files.createTempFile(absolute.getParent(), ".omega-import-", ".xlsx");
		try {
			Files.write(temp, data);
			Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	private void info(String message) {
		JOptionPane.showMessageDialog(dialog, message, "Nhập sản phẩm", JOptionPane.INFORMATION_MESSAGE);
	}

	private void error(Throwable error) {
		JOptionPane.showMessageDialog(dialog, Toasts.message(error), "Lỗi",
				JOptionPane.ERROR_MESSAGE);
	}

	// ------------------------------------------------------------------------------------------------ bảng

	/** Bảng các dòng của một sheet. */
	private final class SheetTable {

		private final ProductKind kind;
		private final DefaultTableModel model = Ui.readOnlyModel("Dòng", "Trạng thái", "Tên", "ISBN / Mã vạch",
				"Giá", "Ảnh", "Thông báo");
		private final JTable table = Ui.table(model);
		private final JScrollPane scroll = new JScrollPane(table);
		private List<ProductImportRowDto> rows = List.of();

		SheetTable(String sheet, ProductKind kind) {
			this.kind = kind;
			table.setName(sheet);
			Ui.columnWidths(table, 50, 150, 260, 160, 90, 50, 420);
			StatusRenderer renderer = new StatusRenderer();
			for (int column = 0; column < model.getColumnCount(); column++) {
				table.getColumnModel().getColumn(column).setCellRenderer(renderer);
			}
			table.getSelectionModel().addListSelectionListener(e -> {
				if (!e.getValueIsAdjusting()) {
					showSelected();
				}
			});
		}

		void show(List<ProductImportRowDto> list) {
			String selectedKey = key(selected());
			rows = list;
			model.setRowCount(0);
			ProductImportColumn price = kind == ProductKind.BOOK ? ProductImportColumn.BOOK_PRICE
					: ProductImportColumn.STATIONERY_PRICE;
			for (ProductImportRowDto row : list) {
				model.addRow(new Object[] { row.rowNumber(), ImportPreview.statusText(row), Ui.text(row.name()),
						ImportPreview.code(row), priceText(ImportPreview.cell(row, price)),
						row.images() == null ? 0 : row.images().size(), ImportPreview.messageSummary(row) });
			}
			for (int i = 0; i < list.size(); i++) {
				if (key(list.get(i)).equals(selectedKey)) {
					table.setRowSelectionInterval(i, i);
					return;
				}
			}
			if (!list.isEmpty()) {
				table.setRowSelectionInterval(0, 0);
			}
		}

		ProductImportRowDto selected() {
			int view = table.getSelectedRow();
			if (view < 0) {
				return null;
			}
			int index = table.convertRowIndexToModel(view);
			return index < rows.size() ? rows.get(index) : null;
		}

		private static String key(ProductImportRowDto row) {
			return row == null ? "" : row.sheet() + "/" + row.rowNumber();
		}

		/** Giá như đã đọc; số nguyên thì định dạng tiền cho dễ đọc. */
		private static String priceText(String value) {
			if (value.matches("\\d{1,12}")) {
				return Money.vnd(Double.parseDouble(value));
			}
			return value;
		}

		/** Màu chữ theo trạng thái dòng: lỗi đỏ, cảnh báo cam, bỏ qua xám, đã thêm xanh. */
		private final class StatusRenderer extends DefaultTableCellRenderer {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
					boolean hasFocus, int row, int column) {
				Component component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row,
						column);
				int index = table.convertRowIndexToModel(row);
				if (!isSelected && index < rows.size()) {
					component.setForeground(color(ImportPreview.status(rows.get(index))));
				}
				setToolTipText(column == TABLE_COLUMNS_MESSAGE && value != null && !value.toString().isEmpty()
						? "<html>" + escape(value.toString()).replace("; ", "<br>") + "</html>"
						: null);
				return component;
			}

			private Color color(RowStatus status) {
				return switch (status) {
				case ERROR, FAILED -> uiColor("Actions.Red", new Color(0xC6, 0x28, 0x28));
				case WARNING -> uiColor("Actions.Yellow", new Color(0xB2, 0x6A, 0x00));
				case SKIPPED -> uiColor("Label.disabledForeground", Color.GRAY);
				case CREATED -> uiColor("Actions.Green", new Color(0x2E, 0x7D, 0x32));
				case OK -> table.getForeground();
				};
			}
		}
	}

	private static Color uiColor(String key, Color fallback) {
		Color color = UIManager.getColor(key);
		return color == null ? fallback : color;
	}

	private static String escape(String text) {
		return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
