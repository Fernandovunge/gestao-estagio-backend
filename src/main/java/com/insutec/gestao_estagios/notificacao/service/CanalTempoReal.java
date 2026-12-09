package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.dto.ContagemResponse;
import com.insutec.gestao_estagios.notificacao.dto.NotificacaoResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Entrega os avisos em tempo real (SSE). As ligações ficam na memória desta instância do backend:
 * com várias instâncias seria preciso um canal partilhado (limitação registada no docs/07).
 */
@Component
public class CanalTempoReal {

    private static final Logger log = LoggerFactory.getLogger(CanalTempoReal.class);

    static final int MAXIMO_POR_UTILIZADOR = 5;
    static final Duration DURACAO = Duration.ofMinutes(30);

    private final Map<Long, Deque<SseEmitter>> ligacoes = new ConcurrentHashMap<>();
    private final ObjectMapper json;

    public CanalTempoReal(ObjectMapper json) {
        this.json = json;
    }

    /** Abre uma ligação; envia logo a contagem. A sexta ligação do mesmo utilizador fecha a mais antiga. */
    public SseEmitter ligar(Long usuarioId, long naoLidas) {
        SseEmitter emitter = novoEmitter();
        Runnable retirar = () -> retirar(usuarioId, emitter);
        emitter.onCompletion(retirar);
        emitter.onTimeout(retirar);
        emitter.onError(erro -> retirar.run());

        Deque<SseEmitter> doUtilizador = ligacoes.computeIfAbsent(usuarioId, id -> new ConcurrentLinkedDeque<>());
        synchronized (doUtilizador) {
            doUtilizador.addLast(emitter);
            while (doUtilizador.size() > MAXIMO_POR_UTILIZADOR) {
                SseEmitter antiga = doUtilizador.pollFirst();
                if (antiga != null) {
                    fechar(antiga);
                }
            }
        }
        enviarA(usuarioId, emitter, "contagem", new ContagemResponse(naoLidas));
        return emitter;
    }

    protected SseEmitter novoEmitter() {
        return new SseEmitter(DURACAO.toMillis());
    }

    public void enviar(Long usuarioId, NotificacaoResponse aviso) {
        sinal(usuarioId, "notificacao", aviso);
    }

    /**
     * Um evento sem aviso no sino, para as páginas abertas se atualizarem (ex.: "estagio" quando o estágio muda).
     * Sem ligações do utilizador não faz nada.
     */
    public void sinal(Long usuarioId, String evento, Object dados) {
        Deque<SseEmitter> doUtilizador = ligacoes.get(usuarioId);
        if (doUtilizador == null) {
            return;
        }
        for (SseEmitter emitter : doUtilizador) {
            enviarA(usuarioId, emitter, evento, dados);
        }
    }

    /** Mantém as ligações abertas atrás de proxies que fecham ligações paradas. */
    @Scheduled(fixedRate = 25_000)
    public void ping() {
        ligacoes.forEach((usuarioId, doUtilizador) -> {
            for (SseEmitter emitter : doUtilizador) {
                enviarA(usuarioId, emitter, "ping", "");
            }
        });
    }

    int ligacoes(Long usuarioId) {
        Deque<SseEmitter> doUtilizador = ligacoes.get(usuarioId);
        return doUtilizador == null ? 0 : doUtilizador.size();
    }

    private void enviarA(Long usuarioId, SseEmitter emitter, String evento, Object dados) {
        try {
            SseEmitter.SseEventBuilder e = SseEmitter.event().name(evento);
            if (dados instanceof String texto) {
                e.data(texto);
            } else {
                e.data(json.writeValueAsString(dados), MediaType.APPLICATION_JSON);
            }
            emitter.send(e);
        } catch (Exception ex) {
            // Ligação fechada pelo cliente ou já terminada: sai da lista.
            log.debug("Ligação SSE do utilizador {} retirada: {}", usuarioId, ex.getMessage());
            retirar(usuarioId, emitter);
            fechar(emitter);
        }
    }

    private void retirar(Long usuarioId, SseEmitter emitter) {
        ligacoes.computeIfPresent(usuarioId, (id, doUtilizador) -> {
            doUtilizador.remove(emitter);
            return doUtilizador.isEmpty() ? null : doUtilizador;
        });
    }

    private static void fechar(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (RuntimeException ignorada) {
            // já estava fechada
        }
    }
}
