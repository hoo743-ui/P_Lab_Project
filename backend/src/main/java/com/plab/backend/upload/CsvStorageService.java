
package com.plab.backend.upload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Service
public class CsvStorageService {

    private final S3Client s3Client;
    private final String bucket;

    private final Path localRoot = Path.of(
        System.getProperty("user.home"),
        ".plab",
        "uploads"
    ).toAbsolutePath().normalize();

    public CsvStorageService(
        S3Client s3Client,
        @Value("${storage.s3.bucket:}") String bucket
    ) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    public String save(
        Long sessionId,
        Long equipmentId,
        byte[] content
    ) throws IOException {

        String fileKey = "uploads/"
            + sessionId + "/"
            + equipmentId + "/"
            + UUID.randomUUID() + ".csv";

        if (bucket.isBlank()) {

            Path target = resolveLocalPath(fileKey);

            Files.createDirectories(target.getParent());

            Files.write(
                target,
                content,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE
            );

        } else {

            PutObjectRequest request =
                PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(fileKey)
                    .contentType("text/csv")
                    .build();

            s3Client.putObject(
                request,
                RequestBody.fromBytes(content)
            );
        }

        return fileKey;
    }

    public byte[] read(String fileKey) throws IOException {

        if (bucket.isBlank()) {
            return Files.readAllBytes(
                resolveLocalPath(fileKey)
            );
        }

        GetObjectRequest request =
            GetObjectRequest.builder()
                .bucket(bucket)
                .key(fileKey)
                .build();

        return s3Client.getObjectAsBytes(request)
            .asByteArray();
    }

    private Path resolveLocalPath(String fileKey) {

        Path resolved = localRoot.resolve(fileKey)
            .normalize();

        if (!resolved.startsWith(localRoot)) {
            throw new IllegalArgumentException(
                "Invalid file path"
            );
        }

        return resolved;
    }
}
