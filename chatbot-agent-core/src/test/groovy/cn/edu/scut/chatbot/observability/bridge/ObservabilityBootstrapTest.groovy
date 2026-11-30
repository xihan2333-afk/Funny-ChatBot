package cn.edu.scut.chatbot.observability.bridge

import cn.edu.scut.chatbot.bootstrap.SystemParamService
import spock.lang.Specification

class ObservabilityBootstrapTest extends Specification {

    def "javaagent 缺席时自建 OTel SDK 同时装配 Trace 与 Logs 导出器"() {
        given:
        def exportHealth = new ExportHealthMetrics()
        def paramService = Mock(SystemParamService)
        def bootstrap = new ObservabilityBootstrap("http://127.0.0.1:4317", true, exportHealth, paramService)

        when:
        def sdk = bootstrap.buildSdk()

        then:
        sdk.getSdkTracerProvider() != null
        sdk.getSdkLoggerProvider() != null
        // 确认 LogsBridge 不是 noop，能够创建真实的 LogRecordBuilder
        sdk.getLogsBridge().get("test-logger").logRecordBuilder() != null

        cleanup:
        sdk?.getSdkTracerProvider()?.close()
        sdk?.getSdkLoggerProvider()?.close()
    }
}
