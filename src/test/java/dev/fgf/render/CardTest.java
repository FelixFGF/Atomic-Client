package dev.fgf.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CardTest {
	@Test
	void levels() {
		assertEquals(2, Card.level("NVIDIA Corporation NVIDIA GeForce RTX 5080/PCIe/SSE2"));
		assertEquals(1, Card.level("ATI Technologies Inc. AMD Radeon RX 7800 XT"));
		assertEquals(1, Card.level("Intel Intel(R) UHD Graphics 770"));
		assertEquals(0, Card.level("Mesa llvmpipe (LLVM 19.1.0, 256 bits)"));
		assertEquals(0, Card.level("Microsoft Corporation Microsoft Basic Render Driver"));
	}
}
