package com.documind.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import com.documind.document.FileTypes;

class PageTextExtractorTest {

	private final PageTextExtractor extractor = new PageTextExtractor();

	@Test
	void plainTextKeepsLinesAndCollapsesRepeatedBreaks() {
		String raw = "Education\nNJIT GPA 3.5\n\n\nSkills  list";

		String text = extractor.extract(raw.getBytes(StandardCharsets.UTF_8), FileTypes.TEXT).get(0).text();

		assertThat(text).isEqualTo("Education\nNJIT GPA 3.5\n\nSkills list");
	}

	@Test
	void pdfKeepsALineBreakBetweenLines() throws Exception {
		byte[] pdf;
		try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			PDPage page = new PDPage();
			document.addPage(page);
			try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
				stream.beginText();
				stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
				stream.setLeading(14);
				stream.newLineAtOffset(50, 700);
				stream.showText("Education");
				stream.newLine();
				stream.showText("NJIT GPA 3.5");
				stream.endText();
			}
			document.save(out);
			pdf = out.toByteArray();
		}

		String text = extractor.extract(pdf, FileTypes.PDF).get(0).text();

		assertThat(text).contains("Education");
		assertThat(text).contains("NJIT GPA 3.5");
		assertThat(text).contains("\n");
	}
}
