package cn.edu.scut.chatbot.bootstrap;

import org.slf4j.MDC;

/**
 * 业务线程 MDC 链路标识绑定工具（javaagent 缺席时的双流日志兜底）：
 * 从 W3C traceparent（00-&lt;32hex traceId&gt;-&lt;16hex spanId&gt;-&lt;flags&gt;）提取 traceId / spanId，
 * 连同 groupId / turnId 一并写入 SLF4J MDC；try-with-resources 退出时仅清理本次新增键，
 * 防止虚拟线程或线程池复用时串味。
 */
public final class TraceMdcScope implements AutoCloseable {

    public static final String KEY_TRACE_ID = "traceId";
    public static final String KEY_SPAN_ID = "spanId";
    public static final String KEY_GROUP_ID = "groupId";
    public static final String KEY_TURN_ID = "turnId";

    private final boolean clearTrace;
    private final boolean clearSpan;
    private final boolean clearGroup;
    private final boolean clearTurn;

    private TraceMdcScope(boolean clearTrace, boolean clearSpan, boolean clearGroup, boolean clearTurn) {
        this.clearTrace = clearTrace;
        this.clearSpan = clearSpan;
        this.clearGroup = clearGroup;
        this.clearTurn = clearTurn;
    }

    public static TraceMdcScope bind(String traceContext, String groupId, Long turnId) {
        return bindWithFallback(traceContext, groupId, turnId, null);
    }

    public static TraceMdcScope bindWithFallback(String traceContext, String groupId, Long turnId,
                                                 String traceFallback) {
        String[] parsed = parseTraceparent(traceContext);
        String traceId = parsed[0] != null ? parsed[0] : traceFallback;
        String spanId = parsed[1];

        boolean wroteTrace = false;
        if (isBlank(MDC.get(KEY_TRACE_ID)) && !isBlank(traceId)) {
            MDC.put(KEY_TRACE_ID, traceId);
            wroteTrace = true;
        }
        boolean wroteSpan = false;
        if (isBlank(MDC.get(KEY_SPAN_ID)) && !isBlank(spanId)) {
            MDC.put(KEY_SPAN_ID, spanId);
            wroteSpan = true;
        }
        boolean wroteGroup = false;
        if (isBlank(MDC.get(KEY_GROUP_ID)) && !isBlank(groupId)) {
            MDC.put(KEY_GROUP_ID, groupId);
            wroteGroup = true;
        }
        boolean wroteTurn = false;
        if (isBlank(MDC.get(KEY_TURN_ID)) && turnId != null) {
            MDC.put(KEY_TURN_ID, String.valueOf(turnId));
            wroteTurn = true;
        }
        return new TraceMdcScope(wroteTrace, wroteSpan, wroteGroup, wroteTurn);
    }

    /**
     * 解析 W3C traceparent（00-&lt;32hex traceId&gt;-&lt;16hex spanId&gt;-&lt;flags&gt;）或裸 32hex traceId。
     * 返回长度为 2 的数组：[traceId, spanId]，未匹配元素为 null。
     */
    public static String[] parseTraceparent(String traceContext) {
        if (isBlank(traceContext)) {
            return new String[]{null, null};
        }
        String trimmed = traceContext.trim();
        if (trimmed.contains("-")) {
            String[] parts = trimmed.split("-");
            if (parts.length >= 3 && parts[1].length() == 32 && parts[2].length() == 16) {
                return new String[]{parts[1], parts[2]};
            }
            if (parts.length >= 2 && parts[1].length() == 32) {
                return new String[]{parts[1], null};
            }
        }
        if (trimmed.length() == 32) {
            return new String[]{trimmed, null};
        }
        return new String[]{null, null};
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    @Override
    public void close() {
        if (clearTrace) {
            MDC.remove(KEY_TRACE_ID);
        }
        if (clearSpan) {
            MDC.remove(KEY_SPAN_ID);
        }
        if (clearGroup) {
            MDC.remove(KEY_GROUP_ID);
        }
        if (clearTurn) {
            MDC.remove(KEY_TURN_ID);
        }
    }
}
