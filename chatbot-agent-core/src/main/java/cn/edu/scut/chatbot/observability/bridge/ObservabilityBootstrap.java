package cn.edu.scut.chatbot.observability.bridge;

import cn.edu.scut.chatbot.bootstrap.SystemParamService;
import cn.edu.scut.chatbot.contract.error.ErrorCodes;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.exporter.otlp.logs.OtlpGrpcLogRecordExporter;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.logs.SdkLoggerProvider;
import io.opentelemetry.sdk.logs.export.BatchLogRecordProcessor;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Collection;

/**
 * OTel 初始化（observability-bridge 契约第 1 节、research R1、T013）：双层分工的唯一
 * 代码路径——javaagent 在场（或既有 SDK 已注册——IT 测试基建）复用全局实例不重复 set；
 * 缺席则自建 SdkOpenTelemetry（BatchSpanProcessor + OtlpGrpcSpanExporter，OTLP 地址可配、
 * 可关为 noop）并注册全局。观测代码永远经全局入口取 Tracer，两层拿到同一个 SDK。
 *
 * <p>失败语义（FR-026 可丢不可卡）：初始化失败降级 noop + ERROR 日志带 errorCode
 * observe.init_failed，不阻断应用启动；导出失败由 {@link ExportHealthMetrics} 计数
 * （BatchSpanProcessor 自带退避重试与队列上限——观测允许丢、主流程不受影响）。
 */
@Component
public class ObservabilityBootstrap {

    private static final Logger log = LoggerFactory.getLogger(ObservabilityBootstrap.class);

    private final String otlpEndpoint;

    private final boolean otlpEnabled;

    private final ExportHealthMetrics exportHealth;

    private final SystemParamService systemParamService;

    /**
     * 已注册的自建 provider（应用关闭时 shutdown——BatchSpanProcessor / BatchLogRecordProcessor 的批量线程随进程收尾）
     */
    private SdkTracerProvider selfBuiltProvider;

    private SdkLoggerProvider selfBuiltLoggerProvider;

    private io.opentelemetry.api.OpenTelemetry selfBuiltSdk;

    public ObservabilityBootstrap(@Value("${observe.otlp-endpoint:}") String otlpEndpoint,
                                  @Value("${observe.otlp-enabled:true}") boolean otlpEnabled,
                                  ExportHealthMetrics exportHealth,
                                  SystemParamService systemParamService) {
        this.otlpEndpoint = otlpEndpoint == null ? "" : otlpEndpoint.trim();
        this.otlpEnabled = otlpEnabled;
        this.exportHealth = exportHealth;
        this.systemParamService = systemParamService;
    }

    @PostConstruct
    void initialize() {
        try {
            if (!otlpEnabled || otlpEndpoint.isBlank()) {
                // 观测导出关闭：保持全局 noop——事件桥拿到的 Tracer 一律无效 Span（零开销降级）
                log.info("OTLP 导出未启用（observe.otlp-enabled={}，endpoint 已{}配置），自建 SDK 保持 noop",
                        otlpEnabled, otlpEndpoint.isBlank() ? "未" : "");
                return;
            }
            // 注意：绝不能在 GlobalOpenTelemetry.set 之前调用 GlobalOpenTelemetry.get()，
            // 否则 OTel API 会把全局实例永久锁定为 noop，导致后续 set() 抛 IllegalStateException。
            // 若 javaagent 或测试基建已在场，set() 会抛 IllegalStateException，捕获后复用即可。
            OpenTelemetrySdk sdk = buildSdk();
            selfBuiltProvider = sdk.getSdkTracerProvider();
            selfBuiltLoggerProvider = sdk.getSdkLoggerProvider();
            selfBuiltSdk = sdk;
            GlobalOpenTelemetry.set(sdk);
            log.info("事件桥自建 OTel SDK 就绪（javaagent 缺席兜底，含 Trace+Logs）otlp={}", otlpEndpoint);
        } catch (IllegalStateException alreadyInstalled) {
            log.info("全局 OTel 已被并发注册（javaagent premain 或测试基建），日志导出器将直接使用自建/全局实例");
        } catch (Exception e) {
            // 初始化失败不阻断启动（观测管道缺席不拖垮业务——FR-026）
            log.error("OTel 初始化失败，观测降级 noop errorCode={} traceId=n/a",
                    ErrorCodes.OBSERVE_INIT_FAILED, e);
        }
    }

    public io.opentelemetry.api.OpenTelemetry getSelfBuiltSdk() {
        return selfBuiltSdk;
    }

    OpenTelemetrySdk buildSdk() {
        io.opentelemetry.sdk.resources.Resource resource = io.opentelemetry.sdk.resources.Resource.getDefault().merge(
                io.opentelemetry.sdk.resources.Resource.create(
                        io.opentelemetry.api.common.Attributes.of(
                                io.opentelemetry.api.common.AttributeKey.stringKey("service.name"),
                                "agent-core")));
        SdkTracerProvider provider = SdkTracerProvider.builder()
                .setResource(resource)
                .addSpanProcessor(BatchSpanProcessor.builder(
                                new HealthTrackingSpanExporter(
                                        OtlpGrpcSpanExporter.builder()
                                                .setEndpoint(otlpEndpoint)
                                                .build(),
                                        exportHealth))
                        .build())
                .build();
        SdkLoggerProvider loggerProvider = SdkLoggerProvider.builder()
                .setResource(resource)
                .addLogRecordProcessor(BatchLogRecordProcessor.builder(
                                OtlpGrpcLogRecordExporter.builder()
                                        .setEndpoint(otlpEndpoint)
                                        .build())
                        .build())
                .build();
        return OpenTelemetrySdk.builder()
                .setTracerProvider(provider)
                .setLoggerProvider(loggerProvider)
                .build();
    }

    @javax.annotation.PreDestroy
    void shutdown() {
        if (selfBuiltProvider != null) {
            selfBuiltProvider.shutdown().join(3000, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
        if (selfBuiltLoggerProvider != null) {
            selfBuiltLoggerProvider.shutdown().join(3000, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }

    /**
     * 导出失败计数包装器：OTLP 导出的异步结果回调里记失败数（Collector 不可达信号；
     * 不参与控制流——重试与队列上限是 BatchSpanProcessor 的职责）
     */
    static final class HealthTrackingSpanExporter implements SpanExporter {

        private final SpanExporter delegate;

        private final ExportHealthMetrics health;

        HealthTrackingSpanExporter(SpanExporter delegate, ExportHealthMetrics health) {
            this.delegate = delegate;
            this.health = health;
        }

        @Override
        public CompletableResultCode export(Collection<io.opentelemetry.sdk.trace.data.SpanData> spans) {
            return track(delegate.export(spans));
        }

        private CompletableResultCode track(CompletableResultCode result) {
            result.whenComplete(() -> {
                if (!result.isSuccess()) {
                    health.recordExportFailure();
                }
            });
            return result;
        }

        @Override
        public CompletableResultCode flush() {
            return delegate.flush();
        }

        @Override
        public CompletableResultCode shutdown() {
            return delegate.shutdown();
        }
    }
}
