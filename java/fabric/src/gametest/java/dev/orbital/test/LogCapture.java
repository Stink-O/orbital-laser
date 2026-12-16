package dev.orbital.test;

import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** Collects every WARN and ERROR line any logger writes (from the root logger down) while a test is running. */
final class LogCapture extends AbstractAppender {
	record Line(String level, String logger, String message, String thrown) {}

	private final List<Line> lines = new ArrayList<>();
	private volatile boolean on;
	private static LogCapture instance;

	private LogCapture() {
		super("orbital-test-capture", null, null, true, Property.EMPTY_ARRAY);
	}

	static synchronized LogCapture install() {
		if (instance == null) {
			instance = new LogCapture();
			instance.start();
			((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).addAppender(instance);
		}
		return instance;
	}

	void begin() {
		synchronized (lines) {
			lines.clear();
		}
		on = true;
	}

	/** The lines since begin(); capture goes on (end() stops it). */
	List<Line> lines() {
		synchronized (lines) {
			return new ArrayList<>(lines);
		}
	}

	List<Line> end() {
		on = false;
		return lines();
	}

	@Override
	public void append(LogEvent e) {
		if (!on || !e.getLevel().isMoreSpecificThan(Level.WARN)) {
			return;
		}
		String thrown = e.getThrown() == null ? "" : e.getThrown().toString();
		synchronized (lines) {
			lines.add(new Line(e.getLevel().name(), e.getLoggerName(), e.getMessage().getFormattedMessage(), thrown));
		}
	}
}
