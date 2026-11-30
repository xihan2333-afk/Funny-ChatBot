package cn.edu.scut.chatbot.llm.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

/**
 * 基于本地共享存储卷的媒体读写实现：与接入层 {@code MediaTransferService} / {@code OutboundTranslator}
 * 共享同一存储根目录（容器部署下共挂 {@code /data/media}），按内容 SHA-256 两级分片寻址。
 */
public class LocalMediaStorage implements StoredMediaFetcher, StoredMediaStore {

    private static final Logger log = LoggerFactory.getLogger(LocalMediaStorage.class);

    private static final Map<String, String> EXT_TO_MIME = Map.ofEntries(
            Map.entry(".jpg", "image/jpeg"),
            Map.entry(".jpeg", "image/jpeg"),
            Map.entry(".png", "image/png"),
            Map.entry(".gif", "image/gif"),
            Map.entry(".webp", "image/webp"),
            Map.entry(".bmp", "image/bmp"),
            Map.entry(".svg", "image/svg+xml"),
            Map.entry(".mp3", "audio/mpeg"),
            Map.entry(".wav", "audio/wav"),
            Map.entry(".ogg", "audio/ogg"),
            Map.entry(".amr", "audio/amr"),
            Map.entry(".silk", "audio/silk"),
            Map.entry(".mp4", "video/mp4")
    );

    private static final Map<String, String> MIME_TO_EXT = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/gif", ".gif",
            "image/webp", ".webp",
            "image/bmp", ".bmp",
            "audio/mpeg", ".mp3",
            "audio/wav", ".wav",
            "audio/ogg", ".ogg",
            "video/mp4", ".mp4"
    );

    private final Path storeRoot;

    public LocalMediaStorage(String storeRoot) {
        this.storeRoot = Path.of(storeRoot).toAbsolutePath().normalize();
    }

    @Override
    public MediaBytes fetch(String storedRef) {
        if (storedRef == null || storedRef.isBlank()) {
            return null;
        }
        try {
            Path file = Path.of(storedRef).toAbsolutePath().normalize();
            if (!file.startsWith(storeRoot)) {
                log.warn("媒体路径超出存储根目录，拒绝读取 storedRef={} storeRoot={}", storedRef, storeRoot);
                return null;
            }
            if (!Files.isRegularFile(file)) {
                log.warn("媒体文件不存在或不可读 storedRef={}", storedRef);
                return null;
            }
            byte[] data = Files.readAllBytes(file);
            return new MediaBytes(data, detectMimeType(file));
        } catch (Exception e) {
            log.warn("读取媒体文件失败 storedRef={}", storedRef, e);
            return null;
        }
    }

    @Override
    public String store(byte[] data, String mimeType) {
        if (data == null || data.length == 0) {
            return null;
        }
        String hash = sha256Hex(data);
        String ext = extensionForMimeType(mimeType);
        Path target = storeRoot.resolve(hash.substring(0, 2))
                .resolve(hash.substring(2, 4))
                .resolve(hash + ext);
        try {
            Files.createDirectories(target.getParent());
            if (!Files.exists(target)) {
                Files.write(target, data);
            }
            return target.toString();
        } catch (IOException e) {
            log.warn("写入媒体文件失败 target={}", target, e);
            return null;
        }
    }

    private String detectMimeType(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            String mapped = EXT_TO_MIME.get(name.substring(dot));
            if (mapped != null) {
                return mapped;
            }
        }
        try {
            String probed = Files.probeContentType(file);
            if (probed != null && !probed.isBlank()) {
                return probed;
            }
        } catch (IOException ignored) {
            // 探测失败回退默认类型
        }
        return "application/octet-stream";
    }

    private String extensionForMimeType(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return ".bin";
        }
        String clean = mimeType.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        String mapped = MIME_TO_EXT.get(clean);
        if (mapped != null) {
            return mapped;
        }
        int slash = clean.indexOf('/');
        if (slash >= 0 && slash + 1 < clean.length()) {
            String subtype = clean.substring(slash + 1);
            if (subtype.matches("[a-z0-9]{1,8}")) {
                return "." + subtype;
            }
        }
        return ".bin";
    }

    private String sha256Hex(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
    }
}
