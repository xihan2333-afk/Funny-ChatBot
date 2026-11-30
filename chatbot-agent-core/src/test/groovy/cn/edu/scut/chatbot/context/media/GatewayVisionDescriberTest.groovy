package cn.edu.scut.chatbot.context.media

import cn.edu.scut.chatbot.llm.gateway.CallOnceResult
import cn.edu.scut.chatbot.llm.gateway.ModelGateway
import cn.edu.scut.chatbot.llm.slot.ModelCatalog
import cn.edu.scut.chatbot.loop.GenerationParams
import spock.lang.Specification

class GatewayVisionDescriberTest extends Specification {

    def gateway = Mock(ModelGateway)
    def describer = new GatewayVisionDescriber(gateway)

    def "视觉描述调用预留充足输出token上限（防止推理模型耗尽256上限触发空输出溢出）"() {
        given:
        GenerationParams capturedParams = null
        gateway.callOnce(ModelCatalog.SLOT_VISION_DESC, _, _, _, _) >> { args ->
            capturedParams = args[4] as GenerationParams
            return CallOnceResult.success("一只戴墨镜的橘猫表情包", null)
        }

        when:
        String desc = describer.describe("/data/media/cat.jpg")

        then:
        desc == "一只戴墨镜的橘猫表情包"
        capturedParams != null
        capturedParams.maxOutputTokens() >= 1024
    }

    def "视觉描述模型调用失败时返回null由投影降级占位行"() {
        given:
        gateway.callOnce(ModelCatalog.SLOT_VISION_DESC, _, _, _, _) >>
                CallOnceResult.failure("llm.context_overflow", "空输出且以长度原因停止")

        expect:
        describer.describe("/data/media/cat.jpg") == null
    }
}
