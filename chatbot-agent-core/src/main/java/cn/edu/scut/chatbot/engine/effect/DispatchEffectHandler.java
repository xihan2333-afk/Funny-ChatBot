package cn.edu.scut.chatbot.engine.effect;

import cn.edu.scut.chatbot.bootstrap.JsonMappers;
import cn.edu.scut.chatbot.engine.outbox.OutboxDO;
import cn.edu.scut.chatbot.engine.outbox.OutboxMapper;
import cn.edu.scut.chatbot.engine.outbox.StreamDispatcher;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * dispatch 处理器（指针语义）：effects_queue 按 (platform, bot_id, group_id, kind) 合并，
 * 同群短时间内连发多条消息时后一条会覆盖 payload 里的 outboxId。改为指针驱动：
 * 执行时按 id 升序扫出该群所有 pending outbox 行逐条投递；单行失败抛可重试异常，
 * 已投递行已 CAS 迁入 dispatching，下轮重试不会重复投递。
 */
@Component
public class DispatchEffectHandler implements EffectHandler {

    private final StreamDispatcher dispatcher;
    private final OutboxMapper outboxMapper;

    public DispatchEffectHandler(StreamDispatcher dispatcher) {
        this(dispatcher, null);
    }

    @Autowired
    public DispatchEffectHandler(StreamDispatcher dispatcher, OutboxMapper outboxMapper) {
        this.dispatcher = dispatcher;
        this.outboxMapper = outboxMapper;
    }

    @Override
    public String kind() {
        return EffectsQueueDO.KIND_DISPATCH;
    }

    @Override
    public void handle(EffectsQueueDO effect) throws Exception {
        if (outboxMapper != null) {
            List<OutboxDO> pending = outboxMapper.selectPendingByGroup(
                    effect.getPlatform(), effect.getBotId(), effect.getGroupId());
            for (OutboxDO outbox : pending) {
                dispatcher.dispatch(outbox.getId());
            }
            return;
        }
        JsonNode payload = JsonMappers.shared().readTree(effect.getPayload());
        long outboxId = payload.path("outboxId").asLong();
        dispatcher.dispatch(outboxId);
    }
}
