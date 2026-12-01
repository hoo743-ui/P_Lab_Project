package com.plab.backend.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/** BaseTimeEntity의 created_at, updated_at을 자동으로 채운다. */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
