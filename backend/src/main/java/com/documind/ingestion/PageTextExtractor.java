package com.documind.ingestion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import com.documind.document.DocumentReadException;
import com.documind.document.FileTypes;

@Component
public class PageTextExtractor {

	public List<PageText> extract(byte[] content, String contentType) {
		if (FileTypes.PDF.equals(contentType)) {
			return extractPdf(content);
		}
		return List.of(new PageText(1, normalize(new String(content, StandardCharsets.UTF_8))));
	}

	/**
	 * Keeps line and paragraph breaks. Runs of spaces or tabs become one space, and three or more
	 * newlines become a single blank line.
	 */
	static String normalize(String text) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
		normalized = normalized.replaceAll("[^\\S\\n]+", " ");
		normalized = normalized.replaceAll(" *\\n *", "\n");
		normalized = normalized.replaceAll("\\n{3,}", "\n\n");
		return normalized.trim();
	}

	private static List<PageText> extractPdf(byte[] content) {
		try (PDDocument document = Loader.loadPDF(content)) {
			int pageCount = document.getNumberOfPages();
			PDFTextStripper stripper = new PDFTextStripper();
			stripper.setLineSeparator("\n");
			stripper.setWordSeparator(" ");
			List<PageText> pages = new ArrayList<>();
			for (int page = 1; page <= pageCount; page++) {
				stripper.setStartPage(page);
				stripper.setEndPage(page);
				pages.add(new PageText(page, normalize(stripper.getText(document))));
			}
			return pages;
		}
		catch (IOException ex) {
			throw new DocumentReadException("Could not read this PDF.");
		}
	}
}
