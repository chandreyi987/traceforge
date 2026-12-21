package com.traceforge.tracing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class W3CTraceContextTest {
    @Test void parsesW3CTraceParentAndKeepsTraceState() {
        var context = W3CTraceContext.parse(
                "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01", "vendor=value");
        assertEquals("4bf92f35-77b3-4da6-a3ce-929d0e0e4736", context.traceId().toString());
        assertEquals("00f067aa0ba902b7", context.parentSpanId());
        assertEquals("00000000-0000-0000-00f0-67aa0ba902b7", context.storageParentSpanId().toString());
        assertEquals(1, context.traceFlags());
        assertEquals("vendor=value", context.traceState());
    }

    @Test void rejectsInvalidOrAmbiguousContext() {
        assertThrows(IllegalArgumentException.class, () -> W3CTraceContext.parse(
                "00-00000000000000000000000000000000-00f067aa0ba902b7-01", null));
        assertThrows(IllegalArgumentException.class, () -> W3CTraceContext.parse("not-a-traceparent", null));
        assertThrows(IllegalArgumentException.class, () -> W3CTraceContext.parse(null, "vendor=value"));
        assertThrows(IllegalArgumentException.class, () -> W3CTraceContext.parse(
                "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01-extra", null));
    }
}

