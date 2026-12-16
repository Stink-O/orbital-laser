package dev.orbital.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The names in tools/build_shader.py's top-level lists, sets and dicts (`PASSES = [...]`, `HALF = {...}`, `SPLIT = {"k": ...}`), read
 * as text: the strings at the first level of the literal (for a dict, its keys). Enough for the script's own one-line literals; a
 * name the test can't find fails the test rather than reading as empty.
 */
final class PyNames {
	private PyNames() {}

	static final Path BUILD_SHADER = Path.of("tools/build_shader.py");

	static String source() throws IOException {
		return Files.readString(BUILD_SHADER);
	}

	/** The first-level strings (a list or set) or keys (a dict) of `NAME = ...` at the start of a line. */
	static Set<String> names(String src, String name) {
		int at = -1;
		for (int i = src.indexOf(name + " = "); i >= 0; i = src.indexOf(name + " = ", i + 1)) {
			if (i == 0 || src.charAt(i - 1) == '\n') {
				at = i;
				break;
			}
		}
		if (at < 0) {
			throw new IllegalStateException("tools/build_shader.py has no top-level " + name);
		}
		int open = -1;
		for (int i = at + name.length() + 3; i < src.length(); i++) {
			char c = src.charAt(i);
			if (c == '[' || c == '{') {
				open = i;
				break;
			}
			if (c == '\n') {
				break;
			}
		}
		if (open < 0) {
			throw new IllegalStateException("tools/build_shader.py's " + name + " is not a one-line list, set or dict");
		}
		Set<String> out = new LinkedHashSet<>();
		boolean dict = false;
		int depth = 0;
		for (int i = open; i < src.length(); i++) {
			char c = src.charAt(i);
			if (c == '"' || c == '\'') {
				int end = src.indexOf(c, i + 1);
				String s = src.substring(i + 1, end);
				int after = end + 1;
				while (after < src.length() && src.charAt(after) == ' ') {
					after++;
				}
				boolean key = after < src.length() && src.charAt(after) == ':';
				if (depth == 1) {
					if (key) {
						dict = true;
					}
					if (key || !dict) {
						out.add(s);
					}
				}
				i = end;
			} else if (c == '[' || c == '{' || c == '(') {
				depth++;
			} else if (c == ']' || c == '}' || c == ')') {
				depth--;
				if (depth == 0) {
					return out;
				}
			} else if (c == '#') {
				i = src.indexOf('\n', i);
			}
		}
		throw new IllegalStateException("tools/build_shader.py's " + name + " does not close");
	}
}
