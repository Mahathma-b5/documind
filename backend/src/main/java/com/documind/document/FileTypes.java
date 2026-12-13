package com.documind.document;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Locale;

public final class FileTypes {

	public static final String PDF = "application/pdf";

	public static final String TEXT = "text/plain";

	public static final String MARKDOWN = "text/markdown";

	private FileTypes() {
	}

	public static String detect(byte[] bytes, String filename) {
		if (isPdf(bytes)) {
			return PDF;
		}
		if (isUtf8Text(bytes)) {
			String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
			if (name.endsWith(".md") || name.endsWith(".markdown")) {
				return MARKDOWN;
			}
			return TEXT;
		}
		throw new UnsupportedDocumentException("Upload a PDF, text, or Markdown file.");
	}

	public static String filename(String original) {
		if (original == null || original.isBlank()) {
			throw new UnsupportedDocumentException("The file needs a name.");
		}
		String cleaned = Paths.get(original.replace('\\', '/')).getFileName().toString().replaceAll("[\\r\\n\\u0000]",
				"");
		if (cleaned.isBlank() || cleaned.length() > 255 || ".".equals(cleaned) || "..".equals(cleaned)) {
			throw new UnsupportedDocumentException("The file name is not valid.");
		}
		return cleaned;
	}

	static boolean isPdf(byte[] bytes) {
		return bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F'
				&& bytes[4] == '-';
	}

	private static boolean isUtf8Text(byte[] bytes) {
		if (bytes.length == 0) {
			return false;
		}
		for (byte value : bytes) {
			if (value == 0) {
				return false;
			}
		}
		CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT);
		try {
			decoder.decode(ByteBuffer.wrap(bytes));
			return true;
		}
		catch (CharacterCodingException ex) {
			return false;
		}
	}
}
