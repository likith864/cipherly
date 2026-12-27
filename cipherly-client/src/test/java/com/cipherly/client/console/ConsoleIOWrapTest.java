package com.cipherly.client.console;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ConsoleIOWrapTest {

    @Test
    void shortTextStaysOnOneLine() {
        assertThat(ConsoleIO.wrap("hello there", 20)).containsExactly("hello there");
    }

    @Test
    void wrapsAtTheLastSpaceThatFits() {
        assertThat(ConsoleIO.wrap("the quick brown fox jumps", 11))
                .containsExactly("the quick", "brown fox", "jumps");
    }

    @Test
    void noLineIsWiderThanTheLimit() {
        List<String> lines = ConsoleIO.wrap("a message that is long enough to need several lines", 12);

        assertThat(lines).hasSizeGreaterThan(1).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(12));
    }

    @Test
    void cutsAWordLongerThanTheLimit() {
        assertThat(ConsoleIO.wrap("abcdefghij", 4)).containsExactly("abcd", "efgh", "ij");
    }

    @Test
    void keepsDoubleSpacesInsideALine() {
        assertThat(ConsoleIO.wrap("yes  10:42 #13", 30)).containsExactly("yes  10:42 #13");
    }

    @Test
    void foldsAMultiLineErrorIntoOneLine() {
        assertThat(ConsoleIO.oneLine("Validation failed\n  email: invalid\n  password: too short"))
                .isEqualTo("Validation failed · email: invalid · password: too short");
    }

    @Test
    void countsAnEmojiAsTwoColumns() {
        assertThat(ConsoleIO.wrap("hi 🙂 there", 5)).containsExactly("hi 🙂", "there");
    }
}
