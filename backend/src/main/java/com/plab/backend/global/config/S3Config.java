package com.plab.backend.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * 공용 파일. 업로드 기능은 이 S3Client를 주입받아 쓴다.
 * 접근 키는 쓰지 않는다. EC2에서는 인스턴스 역할(IAM)로 자동 인증된다.
 * 버킷 이름은 storage.s3.bucket (환경변수 S3_BUCKET). 로컬은 비어 있다.
 */
@Configuration
public class S3Config {

    @Bean(destroyMethod = "close")
    public S3Client s3Client(@Value("${storage.s3.region:ap-northeast-2}") String region) {
        return S3Client.builder()
                .region(Region.of(region))
                .build();
    }
}
