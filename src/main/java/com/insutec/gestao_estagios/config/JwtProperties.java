package com.insutec.gestao_estagios.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.jwt")
@Validated
public class JwtProperties {
    private String issuer;
    private long expiracao = 3600;
    private String secret;
}
