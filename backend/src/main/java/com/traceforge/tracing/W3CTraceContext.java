package com.traceforge.tracing;

import java.util.UUID;

/** Parsed W3C Trace Context carried by an incoming request. */
public record W3CTraceContext(UUID traceId, String parentSpanId, int traceFlags, String traceState) {
    /** Embeds the W3C 64-bit span ID in the low 64 bits of TraceForge's UUID span key. */
    public UUID storageParentSpanId() {
        return UUID.fromString("00000000-0000-0000-" + parentSpanId.substring(0, 4) + "-" + parentSpanId.substring(4));
    }

    public static W3CTraceContext parse(String traceParent, String traceState) {
        if (traceState != null && traceState.length() > 512) {
            throw new IllegalArgumentException("tracestate must not exceed 512 characters");
        }
        if (traceParent == null || traceParent.isBlank()) {
            if (traceState != null && !traceState.isBlank()) {
                throw new IllegalArgumentException("tracestate requires a traceparent header");
            }
            return null;
        }
        String[] fields = traceParent.trim().split("-", -1);
        if (fields.length < 4 || !hex(fields[0], 2) || fields[0].equals("ff")
                || !hex(fields[1], 32) || fields[1].equals("00000000000000000000000000000000")
                || !hex(fields[2], 16) || fields[2].equals("0000000000000000")
                || !hex(fields[3], 2)) {
            throw new IllegalArgumentException("traceparent is not a valid W3C Trace Context value");
        }
        int version = Integer.parseInt(fields[0], 16);
        if ((version == 0 && fields.length != 4) || (version != 0 && fields.length > 4
                && java.util.Arrays.stream(fields, 4, fields.length).anyMatch(String::isEmpty))) {
            throw new IllegalArgumentException("traceparent has invalid version-specific fields");
        }
        String trace = fields[1];
        UUID id = UUID.fromString(trace.substring(0, 8) + "-" + trace.substring(8, 12) + "-"
                + trace.substring(12, 16) + "-" + trace.substring(16, 20) + "-" + trace.substring(20));
        return new W3CTraceContext(id, fields[2], Integer.parseInt(fields[3], 16), traceState);
    }

    private static boolean hex(String value, int length) {
        return value.length() == length && value.matches("[0-9a-f]+");
    }
}

