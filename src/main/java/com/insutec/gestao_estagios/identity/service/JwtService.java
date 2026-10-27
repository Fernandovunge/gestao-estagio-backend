package com.insutec.gestao_estagios.identity.service;

import com.insutec.gestao_estagios.config.JwtProperties;
import com.insutec.gestao_estagios.identity.entity.Usuario;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class JwtService {
    private final JwtEncoder jwtEncoder;
    private final JwtProperties propriedades;

    public JwtService(
            JwtEncoder jwtEncoder,
            JwtProperties propriedades) {
        this.jwtEncoder = jwtEncoder;
        this.propriedades = propriedades;
    }


    public String gerarToken(Usuario usuario){
        Instant agora = Instant.now();
        Instant expiracao = agora.plusSeconds(propriedades.getExpiracao());

        Set<String> papeis = usuario.getPapeis()
                .stream()
                .map(papel -> papel.getNome())
                .collect(Collectors.toSet());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(propriedades.getIssuer())
                .issuedAt(agora)
                .expiresAt(expiracao)
                .subject(usuario.getId().toString())
                .claim("papeis", papeis)
                .claim("alteracaoSenhaObrigatoria",usuario.getAlteracaoSenhaObrigatoria())
                .build();

        JwsHeader cabecalho = JwsHeader
                .with(MacAlgorithm.HS256)
                .build();

        return  jwtEncoder.encode(
                JwtEncoderParameters
                        .from(cabecalho, claims))
                .getTokenValue();
    }
}
