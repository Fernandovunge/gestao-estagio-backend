package com.insutec.gestao_estagios.config;

import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder(){
        return  new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filtroDeSeguranca(
            HttpSecurity http,
            UsuarioRepository usuarioRepository,
            ObjectProvider<RequestMappingInfoHandlerMapping> mapeamentosDeControllers) {

        // Rotas sem controller respondem 404 em vez de 401.
        RotaInexistente rotaInexistente = new RotaInexistente(() ->
                mapeamentosDeControllers.orderedStream().map(m -> (HandlerMapping) m).toList());

        http
                .csrf( csrf -> csrf.disable())

                .sessionManagement( sessao -> sessao
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(autorizacao -> autorizacao
                        // A página de erro interna (ex.: 404) não exige token.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(rotaInexistente).permitAll()
                .requestMatchers(
                        "/api/auth/login").permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/empresas",
                                "/api/empresas/ativar-conta"
                        ).permitAll()
                        .requestMatchers("/actuator/health").permitAll()

                        .requestMatchers(
                        HttpMethod.POST,
                        "/api/auth/alterar-senha"
                ).authenticated()
                .anyRequest().access((authentication, context) -> {
                    var utilizador = authentication.get();

                    if (!(utilizador instanceof JwtAuthenticationToken jwtAuth)) {
                        return new AuthorizationDecision(false);
                    }

                    boolean alteracaoPendente = Boolean.TRUE.equals(
                            jwtAuth.getToken().getClaim(
                                    "alteracaoSenhaObrigatoria"
                            )
                    );

                    if(alteracaoPendente){
                        return  new AuthorizationDecision(false);
                    }

                            Long usuarioId;

                            try {
                                usuarioId = Long.valueOf(
                                        jwtAuth.getToken().getSubject()
                                );
                            } catch (NumberFormatException ex) {
                                return new AuthorizationDecision(false);
                            }

                            // Consultar o estado actual da conta na base de dados.
                            return new AuthorizationDecision(
                                    usuarioRepository.findById(usuarioId)
                                            .filter(usuario ->
                                                    Boolean.TRUE.equals(
                                                            usuario.getContaAtiva()
                                                    )
                                                            && Boolean.TRUE.equals(
                                                            usuario.getContaNaoBloqueada()
                                                    )
                                            )
                                            .isPresent()
                            );
                }))

                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt( jwt -> jwt.jwtAuthenticationConverter(
                                conversorAutenticaoJwt()
                        )));

        return  http.build();
    }

    @Bean
    public JwtAuthenticationConverter conversorAutenticaoJwt(){
        JwtGrantedAuthoritiesConverter conversorPapeis = new JwtGrantedAuthoritiesConverter();

        conversorPapeis.setAuthoritiesClaimName("papeis");
        conversorPapeis.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
        conversor.setJwtGrantedAuthoritiesConverter(conversorPapeis);

        return conversor;
    }

}
