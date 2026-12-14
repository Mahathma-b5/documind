package com.documind.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class TextChunkerTest {

	@Test
	void overlapsAndKeepsPageNumbers() {
		TextChunker chunker = new TextChunker(4, 1);
		List<ChunkPiece> pieces = chunker.split(List.of(new PageText(1, "a b c d e f g h"), new PageText(2, "w x y z")));

		assertThat(pieces).extracting(ChunkPiece::content).containsExactly("a b c d", "d e f g", "g h", "w x y z");
		assertThat(pieces).extracting(ChunkPiece::pageNumber).containsExactly(1, 1, 1, 2);
		assertThat(pieces).extracting(ChunkPiece::chunkIndex).containsExactly(0, 1, 2, 3);
	}

	@Test
	void emptyInputProducesNoChunks() {
		TextChunker chunker = new TextChunker(8, 2);

		assertThat(chunker.split(List.of())).isEmpty();
		assertThat(chunker.split(List.of(new PageText(1, "   "), new PageText(2, "")))).isEmpty();
	}

	@Test
	void splitsAVeryLongPageWithoutLosingThePageNumber() {
		TextChunker chunker = new TextChunker(8, 2);
		String text = IntStream.range(0, 20).mapToObj(i -> "t" + i).collect(Collectors.joining(" "));

		List<ChunkPiece> pieces = chunker.split(List.of(new PageText(4, text)));

		assertThat(pieces).hasSize(3);
		assertThat(pieces).allMatch(piece -> piece.pageNumber() == 4);
		assertThat(pieces.get(0).content()).isEqualTo("t0 t1 t2 t3 t4 t5 t6 t7");
		assertThat(pieces.get(1).content()).startsWith("t6 ");
		assertThat(pieces.get(2).content()).endsWith("t19");
		assertThat(pieces).extracting(ChunkPiece::chunkIndex).containsExactly(0, 1, 2);
	}

	@Test
	void keepsLineBreaksAndTheSameWordWindows() {
		TextChunker chunker = new TextChunker(4, 1);
		String structured = "Education\nNJIT GPA 3.5\n\nSkills\nPython Java";
		String flat = "Education NJIT GPA 3.5 Skills Python Java";

		List<ChunkPiece> kept = chunker.split(List.of(new PageText(1, structured)));
		List<ChunkPiece> collapsed = chunker.split(List.of(new PageText(1, flat)));

		assertThat(kept).extracting(ChunkPiece::content).containsExactly("Education\nNJIT GPA 3.5", "3.5\n\nSkills\nPython Java");
		assertThat(kept).hasSameSizeAs(collapsed);
		for (int i = 0; i < kept.size(); i++) {
			assertThat(kept.get(i).content().split("\\s+")).containsExactly(collapsed.get(i).content().split("\\s+"));
			assertThat(kept.get(i).chunkIndex()).isEqualTo(collapsed.get(i).chunkIndex());
		}
	}

	@Test
	void collapsesRepeatedSpacesButKeepsAParagraphBreak() {
		TextChunker chunker = new TextChunker(10, 0);

		List<ChunkPiece> pieces = chunker.split(List.of(new PageText(1, "a   b\t\tc\n\n\nd")));

		assertThat(pieces).containsExactly(new ChunkPiece(1, 0, "a b c\n\nd"));
	}

	@Test
	void skipsBlankPagesAndKeepsTheNextPageNumber() {
		TextChunker chunker = new TextChunker(10, 0);

		List<ChunkPiece> pieces = chunker.split(List.of(new PageText(1, " \n "), new PageText(3, "hello there")));

		assertThat(pieces).containsExactly(new ChunkPiece(3, 0, "hello there"));
	}
}
