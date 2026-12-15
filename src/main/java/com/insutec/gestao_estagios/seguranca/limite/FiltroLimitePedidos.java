package com.insutec.gestao_estagios.seguranca.limite;

import com.insutec.gestao_estagios.seguranca.acessos.EventoAcesso;
import com.insutec.gestao_estagios.seguranca.acessos.RegistoAcessosService;
import com.insutec.gestao_estagios.shared.exception.ErroApiHandler.MensagemEspera;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Limita os pedidos por IP ao login e à troca de senha. Os pedidos a mais
 * recebem 429 com Retry-After. Criado no SecurityConfig (não é @Component,
 * para não ser registado duas vezes).
 */
public class FiltroLimitePedidos extends OncePerRequestFilter {

    static final String MENSAGEM = "Demasiadas tentativas. Tente novamente dentro de instantes.";

    private static final Set<String> ROTAS = Set.of("/api/auth/login", "/api/auth/alterar-senha", "/api/auth/redefinir-senha",
            "/api/auth/confirmar-email");

    /**
     * Caminho já descodificado e sem ";...", como o Spring MVC o compara.
     * Com o URI em bruto, "/api/auth/%6Cogin" chegava ao login sem contar.
     */
    private static final UrlPathHelper CAMINHOS = new UrlPathHelper();

    private final LimitadorPorIp limitador;
    private final RegistoAcessosService registoAcessos;
    private final ObjectMapper json;

    public FiltroLimitePedidos(LimitadorPorIp limitador, RegistoAcessosService registoAcessos, ObjectMapper json) {
        this.limitador = limitador;
        this.registoAcessos = registoAcessos;
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest pedido) {
        return !"POST".equals(pedido.getMethod()) || !ROTAS.contains(caminho(pedido));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        String ip = pedido.getRemoteAddr();
        LimitadorPorIp.Resultado resultado = limitador.tentar(ip + "|" + caminho(pedido));

        if (resultado.permitido()) {
            cadeia.doFilter(pedido, resposta);
            return;
        }

        if (resultado.primeiraRecusa()) {
            registoAcessos.registar(EventoAcesso.LIMITE_IP, null, null, ip, pedido.getHeader("User-Agent"));
        }

        resposta.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        resposta.setHeader("Retry-After", String.valueOf(resultado.segundosEspera()));
        resposta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resposta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resposta.getWriter().write(json.writeValueAsString(new MensagemEspera(MENSAGEM, resultado.segundosEspera())));
    }

    private static String caminho(HttpServletRequest pedido) {
        return CAMINHOS.getPathWithinApplication(pedido);
    }
}
