package com.omegabook.launcher;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Màn hình chờ nhỏ (Swing có sẵn trong Java, không cần JavaFX) và hộp thoại của trình cập nhật. */
public final class SwingUi implements LauncherUi {

	private JWindow window;
	private JLabel text;
	private JProgressBar bar;

	public SwingUi() {
		try {
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
		} catch (Exception e) {
			// giao diện mặc định
		}
	}

	private static void onEdt(Runnable work) {
		if (SwingUtilities.isEventDispatchThread()) {
			work.run();
			return;
		}
		try {
			SwingUtilities.invokeAndWait(work);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (InvocationTargetException e) {
			throw new IllegalStateException(e.getCause());
		}
	}

	@Override
	public void status(String message, double fraction) {
		onEdt(() -> {
			if (window == null) {
				window = new JWindow();
				JPanel panel = new JPanel(new BorderLayout(0, 12));
				panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEtchedBorder(),
						BorderFactory.createEmptyBorder(20, 24, 20, 24)));
				JLabel title = new JLabel("Omega Book");
				title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
				text = new JLabel(" ");
				bar = new JProgressBar(0, 1000);
				panel.add(title, BorderLayout.NORTH);
				panel.add(text, BorderLayout.CENTER);
				panel.add(bar, BorderLayout.SOUTH);
				window.setContentPane(panel);
				window.setSize(new Dimension(520, 140));
				window.setLocationRelativeTo(null);
				window.setVisible(true);
			}
			text.setText(message.length() > 90 ? message.substring(0, 87) + "…" : message);
			text.setToolTipText(message);
			bar.setIndeterminate(fraction < 0);
			if (fraction >= 0) {
				bar.setValue((int) Math.round(Math.min(1, fraction) * 1000));
			}
		});
	}

	@Override
	public void hide() {
		onEdt(() -> {
			if (window != null) {
				window.dispose();
				window = null;
			}
		});
	}

	@Override
	public Choice failure(String title, String message) {
		hide();
		AtomicReference<Choice> choice = new AtomicReference<>(Choice.QUIT);
		onEdt(() -> {
			Object[] options = { "Thử lại", "Đổi địa chỉ máy chủ", "Thoát" };
			int answer = JOptionPane.showOptionDialog(null, wrap(message), title, JOptionPane.DEFAULT_OPTION,
					JOptionPane.ERROR_MESSAGE, null, options, options[0]);
			choice.set(answer == 0 ? Choice.RETRY : answer == 1 ? Choice.CHANGE_SERVER : Choice.QUIT);
		});
		return choice.get();
	}

	@Override
	public URI askServer(URI current, String problem) {
		hide();
		AtomicReference<URI> result = new AtomicReference<>();
		onEdt(() -> {
			String error = problem;
			while (true) {
				String prompt = (error == null ? "" : error + "\n\n")
						+ "Nhập địa chỉ máy chủ Omega Book (hỏi quản trị), ví dụ http://192.168.1.10:8080";
				Object value = JOptionPane.showInputDialog(null, wrap(prompt), "Omega Book - lần chạy đầu",
						JOptionPane.QUESTION_MESSAGE, null, null, current == null ? "http://" : current.toString());
				if (value == null) {
					return;
				}
				try {
					result.set(LauncherSettings.parseUrl(value.toString()));
					return;
				} catch (IllegalArgumentException e) {
					error = e.getMessage();
				}
			}
		});
		return result.get();
	}

	private static JLabel wrap(String message) {
		String html = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
		return new JLabel("<html><body style='width: 380px'>" + html + "</body></html>");
	}
}
