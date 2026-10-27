package com.insutec.gestao_estagios.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

@Configuration
public class JwtConfig {

    @Bean
    public SecretKey secretKey(JwtProperties propriedades){
        byte [] chave;

        try {
            chave = Base64.getDecoder().decode(propriedades.getSecret());
        } catch (Exception e) {
            throw new IllegalStateException("O JWT_SECRET deve conter uma chave codificada em Base64", e);
        }

        if(chave.length< 32){
            throw  new IllegalStateException("O JWT_SECRET deve ter pelo menos 32 bytes");
        }
        return new SecretKeySpec(chave, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey){
        return new NimbusJwtEncoder(
                new ImmutableSecret<>(jwtSecretKey)
        );
    }

    @Bean
    public JwtDecoder JwtDecoder(SecretKey jwtSecretKey, JwtProperties propriedades){
       NimbusJwtDecoder decoder =  NimbusJwtDecoder
                .withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

       decoder.setJwtValidator(
               org.springframework.security.oauth2.jwt.JwtValidators.createDefaultWithIssuer(propriedades.getIssuer())
       );
       return decoder;
    }


}
