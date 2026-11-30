package cn.edu.scut.chatbot.llm;

import cn.edu.scut.chatbot.llm.gateway.LocalMediaStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * llm 域装配：方言注册表（@Component 收集两翻译器）、网关与转存媒体端口的 Bean 面。
 * 凭证池由 JdbcCredentialPool @Component 装配（多 key 轮转、反馈式冷却、鉴权停用）。
 *
 * <p>装配链就位后 EngineConfiguration 的 unavailableStreamFn 桩
 * （@ConditionalOnMissingBean(StreamFn)）自动退位——真 StreamFn 上线对循环内核零感知。
 */
@Configuration
public class LlmConfiguration {

    /**
     * 本地共享媒体卷读写端口（同时实现 {@code StoredMediaFetcher} 与 {@code StoredMediaStore}），
     * 从共享媒体卷读取入方向图片字节，并将生图/合成语音产物落盘返回 storedRef。
     */
    @Bean
    public LocalMediaStorage localMediaStorage(
            @Value("${agent.media.store-root:${ACCESS_MEDIA_STORE_ROOT:./data/media}}") String storeRoot) {
        return new LocalMediaStorage(storeRoot);
    }

}
