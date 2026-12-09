package com.agentgate.agentgate.gateway.result;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TruncationFilterTest {

    @Test
    void cutsWithoutSplittingMultiByteCharacters() {
        String bangla = "আমার সোনার বাংলা";
        String cut = TruncationFilter.cut(bangla, 10);
        assertTrue(cut.getBytes(StandardCharsets.UTF_8).length <= 10);
        assertTrue(bangla.startsWith(cut));
        assertEquals("abc", TruncationFilter.cut("abcdef", 3));
    }
}
