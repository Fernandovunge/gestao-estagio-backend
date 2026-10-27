package com.insutec.gestao_estagios.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.server.RequestPath;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

import java.util.List;
import java.util.function.Supplier;

/**
 * Corresponde aos pedidos para os quais nenhum controller existe.
 * Esses pedidos são deixados passar sem token, para responderem 404
 * em vez de 401. As rotas que existem continuam protegidas.
 */
public class RotaInexistente implements RequestMatcher {

    private final Supplier<List<HandlerMapping>> mapeamentos;

    public RotaInexistente(List<HandlerMapping> mapeamentos) {
        this(() -> mapeamentos);
    }

    /** Os mapeamentos são obtidos só no primeiro pedido (já estão todos criados). */
    public RotaInexistente(Supplier<List<HandlerMapping>> mapeamentos) {
        this.mapeamentos = mapeamentos;
    }

    @Override
    public boolean matches(HttpServletRequest pedido) {
        RequestPath anterior = ServletRequestPathUtils.hasParsedRequestPath(pedido)
                ? ServletRequestPathUtils.getParsedRequestPath(pedido) : null;
        ServletRequestPathUtils.parseAndCache(pedido);
        try {
            for (HandlerMapping mapeamento : mapeamentos.get()) {
                try {
                    if (mapeamento.getHandler(pedido) != null) {
                        return false;
                    }
                } catch (Exception rotaExisteComOutroMetodoOuFormato) {
                    return false;
                }
            }
            return true;
        } finally {
            if (anterior == null) {
                ServletRequestPathUtils.clearParsedRequestPath(pedido);
            } else {
                ServletRequestPathUtils.setParsedRequestPath(anterior, pedido);
            }
        }
    }
}
