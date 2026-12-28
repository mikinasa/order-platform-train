package org.jeecg.modules.order.minio;

import io.minio.GetPresignedObjectUrlArgs;
import io.minio.http.Method;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.exception.JeecgBootException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioService {

    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;

    private final MinioClient minioClient;
    private final MinioProperties props;

    public String uploadProductImage(String productId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new JeecgBootException("上传文件不能为空", 400);
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new JeecgBootException("仅支持图片文件", 400);
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new JeecgBootException("图片大小不能超过 5MB", 400);
        }
        String ext = switch (contentType) {
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
        String object = "product/" + productId + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try (InputStream in = file.getInputStream()) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(props.getBucket())
                    .object(object)
                    .contentType(contentType)
                    .stream(in, file.getSize(), -1)
                    .build());
        } catch (Exception e) {
            throw new JeecgBootException("图片上传失败: " + e.getMessage(), 500);
        }
        return props.getEndpoint().replaceAll("/$", "") + "/" + props.getBucket() + "/" + object;
    }

    public String presignedUrl(String objectName) {
        try {
            return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(props.getBucket())
                    .object(objectName)
                    .expiry(3600)
                    .build());
        } catch (Exception e) {
            throw new JeecgBootException("生成预签名URL失败: " + e.getMessage(), 500);
        }
    }

    public void removeByUrl(String url) {
        if (url == null || !url.contains("/" + props.getBucket() + "/")) {
            return;
        }
        String object = url.substring(url.indexOf("/" + props.getBucket() + "/") + props.getBucket().length() + 2);
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(props.getBucket()).object(object).build());
        } catch (Exception e) {
            log.warn("MinIO object cleanup failed: {}", object, e);
        }
    }
}

