package com.tainted.bff.id;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** {@link UuidIdGenerator} 가 파싱 가능한 고유 UUID 를 생성하는지 검증. */
class UuidIdGeneratorTest {

    private final IdGenerator generator = new UuidIdGenerator();

    @Test
    void newIdProducesParsableUuid() {
        String id = generator.newId();
        assertDoesNotThrow(() -> UUID.fromString(id));
    }

    @Test
    void newIdProducesDistinctValues() {
        assertNotEquals(generator.newId(), generator.newId());
    }
}
