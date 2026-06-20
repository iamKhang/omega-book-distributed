package main;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.extras.FlatAnimatedLafChange;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import com.formdev.flatlaf.fonts.roboto.FlatRobotoFont;
import com.formdev.flatlaf.themes.FlatMacLightLaf;
import com.omegabook.client.config.ClientConfig;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.common.dto.auth.LoginResponse;

import entity.Employee;
import gui.menu.Menu;
import raven.toast.Notifications;
import ui.Login_GUI;
import ui.MainView;
import ui.Welcome_GUI;
import utilities.RMIService;

/**
 *
 * @author Raven
 */
public class Application extends javax.swing.JFrame {

	private static final long serialVersionUID = -2088519052512921965L;
	private static final Logger LOGGER = Logger.getLogger(Application.class.getName());
	private static final int ACCESS_REFRESH_MILLIS = 60_000;

	public static Application app;
	private final MainView mainForm;
	/**
	 * Entity nhân viên của hệ thống cũ, chỉ để các màn hình chưa chuyển sang REST
	 * tiếp tục hoạt động. Phiên đăng nhập thật nằm ở {@link ClientContext}.
	 */
	public static Employee employee = null;
	private final Login_GUI loginForm;

	public Application() {
		initComponents();
		setExtendedState(JFrame.MAXIMIZED_BOTH);
		setLocationRelativeTo(null);
		setSize(new Dimension(1366, 768));
		setTitle("Omega Book");
		setIconImage(new FlatSVGIcon(new File("resources/imgs/icon.svg")).getImage());
		mainForm = new MainView();
		loginForm = new Login_GUI();
		setContentPane(loginForm);
		Notifications.getInstance().setJFrame(this);

		// Server báo phiên không còn hiệu lực (hết hạn hoặc bị đăng nhập ở máy khác)
		ClientContext.api().client()
				.setSessionExpiredListener(() -> SwingUtilities.invokeLater(Application::onSessionExpired));

		this.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
		this.addWindowListener(new java.awt.event.WindowAdapter() {
			@Override
			public void windowClosing(java.awt.event.WindowEvent windowEvent) {
				if (JOptionPane.showConfirmDialog(null, "Bạn có thật sự muốn tắt OmegaBook?", "Đóng ứng dụng?",
						JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
					close();
				}
			}
		});
	}

	public static void showForm(Component component) {
		component.applyComponentOrientation(app.getComponentOrientation());
		app.mainForm.showForm(component);
	}

	public static void refreshMainView() {
		app.mainForm.refreshSalesForm();
	}

	public static void setSelectedMenu(int index, int subIndex) {
		app.mainForm.setSelectedMenu(index, subIndex);
	}

	/**
	 * Vào màn hình chính sau khi server đã xác thực và mở ca làm việc.
	 *
	 * @param session        kết quả đăng nhập từ server
	 * @param legacyEmployee entity nhân viên cho các màn hình cũ (RMI)
	 */
	public static void login(LoginResponse session, Employee legacyEmployee) {
		// Cập nhật trạng thái trước để menu phân quyền đúng ngay khi hiển thị
		ClientContext.startSession(session);
		Application.employee = legacyEmployee;
		MainView.rerenderMenuByEmployee();

		FlatAnimatedLafChange.showSnapshot();
		app.setContentPane(app.mainForm);
		app.mainForm.applyComponentOrientation(app.getComponentOrientation());
		app.mainForm.hideMenu();
		// Người không bán hàng (như kế toán) vào thẳng chức năng đầu tiên mình dùng được.
		int[] first = Menu.firstAllowed();
		setSelectedMenu(first[0], first[1]);
		accessRefresh.restart();
		SwingUtilities.updateComponentTreeUI(app.mainForm);
		FlatAnimatedLafChange.hideSnapshotWithAnimation();
		Notifications.getInstance().show(Notifications.Type.SUCCESS, "Đăng nhập vào hệ thống thành công");
	}

	/** Đăng xuất: đóng ca trên server rồi quay về màn hình đăng nhập. */
	public static void logout() {
		// Lấy token trước khi chuyển màn hình (showLoginForm xóa token khỏi client)
		String token = ClientContext.api().client().accessToken();
		showLoginForm();
		Background.run(() -> {
			ClientContext.api().logout(token);
			return null;
		}, ignored -> Notifications.getInstance().show(Notifications.Type.INFO, "Đăng xuất khỏi hệ thống thành công"),
				error -> {
					LOGGER.log(Level.WARNING, "Không đóng được ca làm việc trên server", error);
					Notifications.getInstance().show(Notifications.Type.WARNING,
							"Đã đăng xuất, nhưng không báo được cho máy chủ: " + error.getMessage());
				});
	}

	private static void onSessionExpired() {
		if (!ClientContext.isLoggedIn()) {
			return;
		}
		showLoginForm();
		JOptionPane.showMessageDialog(app,
				"Phiên đăng nhập đã kết thúc (hết hạn hoặc tài khoản vừa đăng nhập ở máy khác).\nVui lòng đăng nhập lại.",
				"Hết phiên đăng nhập", JOptionPane.WARNING_MESSAGE);
	}

	/**
	 * Quyền có thể được đổi trong lúc đang làm việc: thỉnh thoảng hỏi lại server để menu khớp quyền mới. Phiên bị
	 * đóng (thôi việc, đặt lại mật khẩu) cũng được phát hiện ở đây.
	 */
	private static final Timer accessRefresh = new Timer(ACCESS_REFRESH_MILLIS, e -> refreshAccess());

	private static void refreshAccess() {
		if (!ClientContext.isLoggedIn()) {
			accessRefresh.stop();
			return;
		}
		Background.run(() -> ClientContext.api().me(), session -> {
			if (ClientContext.isLoggedIn() && session.access() != null
					&& !session.access().equals(ClientContext.access())) {
				ClientContext.updateAccess(session.access());
				MainView.rerenderMenuByEmployee();
				Notifications.getInstance().show(Notifications.Type.INFO,
						"Quyền của bạn vừa được thay đổi, menu đã được cập nhật");
			}
		}, error -> LOGGER.log(Level.FINE, "Không cập nhật được quyền", error));
	}

	private static void showLoginForm() {
		accessRefresh.stop();
		ClientContext.endSession();
		Application.employee = null;
		app.mainForm.resetSalesForm();

		FlatAnimatedLafChange.showSnapshot();
		app.setContentPane(app.loginForm);
		app.loginForm.applyComponentOrientation(app.getComponentOrientation());
		app.loginForm.reset();
		SwingUtilities.updateComponentTreeUI(app.loginForm);
		FlatAnimatedLafChange.hideSnapshotWithAnimation();
	}

	/** Thoát ứng dụng; nếu đang đăng nhập thì cố gắng đóng ca trên server (tối đa 3 giây). */
	public static void close() {
		if (ClientContext.isLoggedIn()) {
			try {
				CompletableFuture.runAsync(() -> ClientContext.api().logout()).get(3, TimeUnit.SECONDS);
			} catch (Exception ex) {
				LOGGER.log(Level.WARNING, "Không đóng được ca làm việc khi thoát", ex);
			}
		}
		System.exit(0);
	}

	// <editor-fold defaultstate="collapsed" desc="Generated
	// Code">//GEN-BEGIN:initComponents
	private void initComponents() {

		setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
		setTitle("Omega Book");
		setMinimumSize(new java.awt.Dimension(550, 768));
		setPreferredSize(new java.awt.Dimension(1366, 768));
		addKeyListener(new java.awt.event.KeyAdapter() {
			public void keyTyped(java.awt.event.KeyEvent evt) {
				formKeyTyped(evt);
			}
		});

		javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
		getContentPane().setLayout(layout);
		layout.setHorizontalGroup(
				layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING).addGap(0, 719, Short.MAX_VALUE));
		layout.setVerticalGroup(
				layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING).addGap(0, 521, Short.MAX_VALUE));

		pack();
	}// </editor-fold>//GEN-END:initComponents

	private void formKeyTyped(java.awt.event.KeyEvent evt) {// GEN-FIRST:event_formKeyTyped

	}// GEN-LAST:event_formKeyTyped

	public static void main(String args[]) {
		ClientConfig config = ClientConfig.load();
		ClientContext.init(config);
		// Các màn hình chưa chuyển sang REST vẫn gọi RMI server cũ
		RMIService.setPU(config.rmiPort(), config.rmiUrl());
		LOGGER.info(() -> "REST server: " + config.serverUrl() + " | RMI server: " + config.rmiUrl() + config.rmiPort());

		FlatRobotoFont.install();
		FlatLaf.registerCustomDefaultsSource("theme");
		UIManager.put("defaultFont", new Font(FlatRobotoFont.FAMILY, Font.PLAIN, 15));
		FlatMacLightLaf.setup();

		java.awt.EventQueue.invokeLater(() -> {
			// Màn hình chào trong lúc khởi tạo giao diện
			new Welcome_GUI().setVisible(true);
			app = new Application();
			Timer timer = new Timer(2500, (ActionEvent evt) -> app.setVisible(true));
			timer.setRepeats(false);
			timer.start();
		});
	}

	// Variables declaration - do not modify//GEN-BEGIN:variables
	// End of variables declaration//GEN-END:variables
}