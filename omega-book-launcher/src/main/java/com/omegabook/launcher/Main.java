package com.omegabook.launcher;

import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.List;

import com.omegabook.common.release.ReleasePlatform;

/**
 * Điểm vào. Không có lệnh: cập nhật rồi mở ứng dụng máy quầy (mọi tham số chuyển cho ứng dụng). Lệnh của người phát
 * hành: {@code keygen}, {@code release-bundle}, {@code release-verify} (xem {@link ReleaseTool}), {@code --version}.
 */
public final class Main {

	private Main() {
	}

	public static void main(String[] args) {
		System.exit(run(Arrays.asList(args)));
	}

	static int run(List<String> args) {
		String command = args.isEmpty() ? "" : args.get(0);
		ReleaseTool tool = new ReleaseTool(System.out);
		try {
			switch (command) {
			case "keygen" -> {
				tool.keygen(ReleaseTool.options(args.subList(1, args.size())));
				return 0;
			}
			case "release-bundle" -> {
				tool.bundle(ReleaseTool.options(args.subList(1, args.size())));
				return 0;
			}
			case "release-verify" -> {
				tool.verify(ReleaseTool.options(args.subList(1, args.size())));
				return 0;
			}
			case "--version" -> {
				System.out.println("omega-book-launcher " + LauncherApp.version() + " (giao thức "
						+ com.omegabook.common.release.ReleaseProtocol.LAUNCHER_PROTOCOL + ")");
				return 0;
			}
			case "--help", "help" -> {
				System.out.println(USAGE);
				return 0;
			}
			default -> {
				LauncherUi ui = GraphicsEnvironment.isHeadless() ? new ConsoleUi(System.err) : new SwingUi();
				return new LauncherApp(LauncherSettings.detect(), ui, ReleasePlatform.current()).run(args);
			}
			}
		} catch (Exception e) {
			System.err.println("Lỗi: " + e.getMessage());
			return 2;
		}
	}

	static final String USAGE = """
			Omega Book launcher
			  (không lệnh)            cập nhật từ máy chủ rồi mở ứng dụng máy quầy
			  keygen --out-dir DIR    sinh cặp khoá Ed25519 (release-private-key.txt, release-public-key.txt)
			  release-bundle --jar FX.jar --lib LIB_DIR --version X.Y.Z --platform win|mac|mac-aarch64|linux|linux-aarch64
			                 --private-key FILE --out FILE.zip [--notes FILE] [--rollback-from A,B]
			  release-verify --bundle FILE.zip --public-key FILE
			  --version""";
}
