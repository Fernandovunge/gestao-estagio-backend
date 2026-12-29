package com.insutec.gestao_estagios.config;

import com.insutec.gestao_estagios.identity.repository.UsuarioRepository;
import com.insutec.gestao_estagios.seguranca.SegurancaProperties;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.seguranca.limite.FiltroLimitePedidos;
import com.insutec.gestao_estagios.seguranca.limite.LimitadorPorIp;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;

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
            ObjectProvider<RequestMappingInfoHandlerMapping> mapeamentosDeControllers,
            SegurancaProperties seguranca,
            Clock relogio,
            RegistoAcessosService registoAcessos,
            ObjectMapper json) {

        // Rotas sem controller respondem 404 em vez de 401.
        RotaInexistente rotaInexistente = new RotaInexistente(() ->
                mapeamentosDeControllers.orderedStream().map(m -> (HandlerMapping) m).toList());

        // Limite de pedidos por IP ao login e à troca de senha (429).
        FiltroLimitePedidos limitePedidos = new FiltroLimitePedidos(
                new LimitadorPorIp(relogio, seguranca.getLimiteIpPorMinuto()), registoAcessos, json);

        http
                .addFilterBefore(limitePedidos, BearerTokenAuthenticationFilter.class)
                .csrf( csrf -> csrf.disable())

                .sessionManagement( sessao -> sessao
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(autorizacao -> autorizacao
                        // A página de erro interna (ex.: 404) não exige token. O despacho ASYNC é a
                        // continuação de um pedido já autenticado (SSE das notificações, Fase 6).
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                        .requestMatchers(rotaInexistente).permitAll()
                .requestMatchers(
                        "/api/auth/login").permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/empresas",
                                "/api/empresas/ativar-conta",
                                "/api/auth/redefinir-senha",
                                "/api/auth/confirmar-email"
                        ).permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        // Verificação pública da carta de estágio (spec 2026-12-06): a entidade lê o QR sem conta.
                        .requestMatchers(HttpMethod.GET, "/api/publico/cartas/**").permitAll()
                        // O logótipo da instituição aparece na página de entrada, antes do login.
                        .requestMatchers(HttpMethod.GET, "/api/publico/identidade", "/api/publico/logotipo").permitAll()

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
