package com.insutec.gestao_estagios.seguranca.acessos;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;

/**
 * Grava os acessos ao login e à senha. Cada registo tem a sua própria
 * transação: fica gravado mesmo quando o pedido acaba em erro.
 */
@Service
public class RegistoAcessosService {

    private final RegistoAcessoRepository repositorio;
    private final Clock relogio;

    public RegistoAcessosService(RegistoAcessoRepository repositorio, Clock relogio) {
        this.repositorio = repositorio;
        this.relogio = relogio;
    }

    /** IP e navegador vêm do pedido HTTP atual, se houver. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registar(EventoAcesso evento, Long usuarioId, String identificador) {
        HttpServletRequest pedido = pedidoAtual();
        registar(evento, usuarioId, identificador,
                pedido == null ? null : pedido.getRemoteAddr(),
                pedido == null ? null : pedido.getHeader("User-Agent"));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registar(EventoAcesso evento, Long usuarioId, String identificador,
                         String ip, String userAgent) {
        RegistoAcesso registo = new RegistoAcesso();
        registo.setEvento(evento);
        registo.setUsuarioId(usuarioId);
        registo.setIdentificador(cortar(identificador, 254));
        registo.setIp(cortar(ip, 45));
        registo.setUserAgent(cortar(userAgent, 300));
        registo.setCriadoEm(Instant.now(relogio));
        repositorio.save(registo);
    }

    @Transactional
    public int apagarAnteriores(Instant limite) {
        return repositorio.apagarAnteriores(limite);
    }

    private static HttpServletRequest pedidoAtual() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a
                ? a.getRequest() : null;
    }

    private static String cortar(String texto, int maximo) {
        if (texto == null || texto.length() <= maximo) {
            return texto;
        }
        return texto.substring(0, maximo);
    }
}
