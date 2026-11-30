package cn.edu.scut.chatbot.llm.gateway

import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Files
import java.nio.file.Path

/**
 * 本地共享存储卷媒体读写测试：覆盖内容寻址落盘、按 storedRef 读取与 MIME 识别、路径逃逸拦截。
 */
class LocalMediaStorageTest extends Specification {

    @TempDir
    Path tempDir

    def "store 写入内容寻址文件后 fetch 可原样读回字节与 MIME"() {
        given:
        def storage = new LocalMediaStorage(tempDir.toString())
        byte[] payload = [0x89, 0x50, 0x4E, 0x47, 1, 2, 3] as byte[]

        when:
        String storedRef = storage.store(payload, "image/png")
        StoredMediaFetcher.MediaBytes fetched = storage.fetch(storedRef)

        then:
        storedRef != null
        storedRef.endsWith(".png")
        Files.exists(Path.of(storedRef))
        fetched != null
        fetched.data() == payload
        fetched.mimeType() == "image/png"
    }

    def "fetch 可读取接入层按两级分片写入的图片并识别 jpg 类型"() {
        given:
        def storage = new LocalMediaStorage(tempDir.toString())
        Path mediaFile = tempDir.resolve("cc/4b/cc4b97518e021bdeef267ddbd4e733337464b2a23d866150d66e559fc27a0f92.jpg")
        Files.createDirectories(mediaFile.getParent())
        byte[] jpgBytes = [-1, -40, -1, -32] as byte[]
        Files.write(mediaFile, jpgBytes)

        when:
        def fetched = storage.fetch(mediaFile.toString())

        then:
        fetched != null
        fetched.data() == jpgBytes
        fetched.mimeType() == "image/jpeg"
    }

    def "路径逃逸出存储根目录或文件不存在时返回 null 不抛异常"() {
        given:
        Path storeRoot = tempDir.resolve("media")
        Files.createDirectories(storeRoot)
        Path outsideFile = tempDir.resolve("secret.jpg")
        Files.write(outsideFile, [1, 2, 3] as byte[])
        def storage = new LocalMediaStorage(storeRoot.toString())

        expect:
        storage.fetch(outsideFile.toString()) == null
        storage.fetch(storeRoot.resolve("../secret.jpg").toString()) == null
        storage.fetch(storeRoot.resolve("missing/file.jpg").toString()) == null
        storage.fetch(null) == null
        storage.fetch("   ") == null
        storage.store(null, "image/png") == null
        storage.store([] as byte[], "image/png") == null
    }
}
