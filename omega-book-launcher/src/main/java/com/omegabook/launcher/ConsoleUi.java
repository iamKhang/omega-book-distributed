package com.omegabook.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/** Không có màn hình (máy chủ, chạy thử, {@code -Djava.awt.headless=true}): ghi ra stderr, đọc địa chỉ từ stdin. */
public final class ConsoleUi implements LauncherUi {

	private final PrintStream out;

	public ConsoleUi(PrintStream out) {
		this.out = out;
	}

	@Override
	public void status(String text, double fraction) {
		out.println("[Omega Book] " + text);
	}

	@Override
	public void hide() {
	}

	@Override
	public Choice failure(String title, String message) {
		out.println("[Omega Book] " + title + ": " + message);
		return Choice.QUIT;
	}

	@Override
	public URI askServer(URI current, String problem) {
		if (System.console() == null) {
			out.println("[Omega Book] Chưa có địa chỉ máy chủ: chạy với -Domega.server.url=http://máy-chủ:8080");
			return null;
		}
		out.print("Địa chỉ máy chủ Omega Book" + (current == null ? "" : " [" + current + "]") + ": ");
		out.flush();
		try {
			String line = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
			if (line == null) {
				return null;
			}
			return line.isBlank() ? current : LauncherSettings.parseUrl(line);
		} catch (IOException | IllegalArgumentException e) {
			out.println(e.getMessage());
			return null;
		}
	}
}
