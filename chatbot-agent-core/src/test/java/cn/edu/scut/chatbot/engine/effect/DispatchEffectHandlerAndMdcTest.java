package cn.edu.scut.chatbot.engine.effect;

import cn.edu.scut.chatbot.bootstrap.TraceMdcScope;
import cn.edu.scut.chatbot.engine.outbox.OutboxDO;
import cn.edu.scut.chatbot.engine.outbox.OutboxMapper;
import cn.edu.scut.chatbot.engine.outbox.StreamDispatcher;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DispatchEffectHandlerAndMdcTest {

    @Test
    void dispatchEffectDispatchesAllPendingOutboxesInGroup() throws Exception {
        StreamDispatcher dispatcher = mock(StreamDispatcher.class);
        OutboxMapper outboxMapper = mock(OutboxMapper.class);

        OutboxDO first = new OutboxDO();
        first.setId(101L);
        OutboxDO second = new OutboxDO();
        second.setId(102L);
        when(outboxMapper.selectPendingByGroup("onebot-v11", "10000", "80001"))
                .thenReturn(List.of(first, second));

        DispatchEffectHandler handler = new DispatchEffectHandler(dispatcher, outboxMapper);
        EffectsQueueDO effect = new EffectsQueueDO();
        effect.setPlatform("onebot-v11");
        effect.setBotId("10000");
        effect.setGroupId("80001");
        effect.setKind(EffectsQueueDO.KIND_DISPATCH);
        effect.setPayload("{\"outboxId\":102}");

        handler.handle(effect);

        verify(dispatcher).dispatch(101L);
        verify(dispatcher).dispatch(102L);
    }

    @Test
    void traceMdcScopeParsesTraceparentAndCleansUpOnClose() {
        String traceparent = "00-8993ccaf2ea6441c996cb7a4a38f0387-50be3a99c4c57e8c-01";
        try (TraceMdcScope ignored = TraceMdcScope.bind(traceparent, "867060717", 42L)) {
            assertEquals("8993ccaf2ea6441c996cb7a4a38f0387", MDC.get("traceId"));
            assertEquals("50be3a99c4c57e8c", MDC.get("spanId"));
            assertEquals("867060717", MDC.get("groupId"));
            assertEquals("42", MDC.get("turnId"));
        }
        assertNull(MDC.get("traceId"));
        assertNull(MDC.get("spanId"));
        assertNull(MDC.get("groupId"));
        assertNull(MDC.get("turnId"));
    }
}
