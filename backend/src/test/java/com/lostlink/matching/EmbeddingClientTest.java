package com.lostlink.matching;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class EmbeddingClientTest {
    @Test
    void rejectsWrongDimensionsNonFiniteAndNonUnitData() {
        assertThrows(IllegalArgumentException.class, () -> EmbeddingClient.vector(new float[]{1},2));
        assertThrows(IllegalArgumentException.class, () -> EmbeddingClient.vector(new float[]{Float.NaN},1));
        assertThrows(IllegalArgumentException.class, () -> EmbeddingClient.vector(new float[]{0,0},2));
        assertEquals("[0.6, 0.8]",EmbeddingClient.vector(new float[]{.6f,.8f},2));
    }
}
