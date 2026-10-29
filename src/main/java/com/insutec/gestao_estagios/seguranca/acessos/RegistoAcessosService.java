package com.insutec.gestao_estagios.seguranca.acessos;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

    private static final int TAMANHO_MAXIMO = 100;
    // Datas de "sem filtro": evitam parâmetros null de tipo incerto no PostgreSQL.
    private static final Instant SEM_INICIO = Instant.EPOCH;
    private static final Instant SEM_FIM = Instant.parse("2999-01-01T00:00:00Z");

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

    /**
     * Para quem já está numa transação que deve gravar o registo junto
     * (ex.: reposição de senha): não pede uma segunda ligação à base.
     */
    @Transactional
    public void registarNaTransacaoAtual(EventoAcesso evento, Long usuarioId, String identificador) {
        registar(evento, usuarioId, identificador);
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

    /** Mais recentes primeiro; no máximo 100 por página. */
    @Transactional(readOnly = true)
    public Page<RegistoAcessoResponse> pesquisar(Long usuarioId, String identificador, EventoAcesso evento,
                                                 String ip, Instant desde, Instant ate, Pageable pageable) {
        Pageable pagina = PageRequest.of(pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), TAMANHO_MAXIMO),
                Sort.by(Sort.Direction.DESC, "criadoEm"));
        return repositorio.pesquisar(usuarioId, vazioSeNull(identificador), evento, vazioSeNull(ip),
                desde == null ? SEM_INICIO : desde, ate == null ? SEM_FIM : ate, pagina);
    }

    private static String vazioSeNull(String texto) {
        return texto == null ? "" : texto.trim();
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
