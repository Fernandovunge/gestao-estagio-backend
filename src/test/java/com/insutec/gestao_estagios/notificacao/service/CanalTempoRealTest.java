package com.insutec.gestao_estagios.notificacao.service;

import com.insutec.gestao_estagios.notificacao.dto.NotificacaoResponse;
import com.insutec.gestao_estagios.notificacao.entity.TipoNotificacao;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class CanalTempoRealTest {

    /** Emitter falso: guarda o texto de cada evento enviado e se foi fechado. */
    static class EmitterFalso extends SseEmitter {
        final List<String> eventos = new ArrayList<>();
        boolean fechado;
        boolean quebrado;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (quebrado) {
                throw new IOException("ligação quebrada");
            }
            eventos.add(builder.build().stream().map(d -> String.valueOf(d.getData())).collect(Collectors.joining()));
        }

        @Override
        public void complete() {
            fechado = true;
        }
    }

    private final List<EmitterFalso> criados = new ArrayList<>();

    private final CanalTempoReal canal = new CanalTempoReal(JsonMapper.builder().build()) {
        @Override
        protected SseEmitter novoEmitter() {
            EmitterFalso e = new EmitterFalso();
            criados.add(e);
            return e;
        }
    };

    private static NotificacaoResponse resposta() {
        return new NotificacaoResponse(1L, TipoNotificacao.CANDIDATURA_NOVA, "Nova tarefa", "«Relatório»", null, false,
                Instant.parse("2026-11-04T10:00:00Z"));
    }

    @Test
    void ligarEnviaContagem() {
        canal.ligar(1L, 3);

        assertThat(criados.getFirst().eventos.getFirst()).contains("event:contagem").contains("\"naoLidas\":3");
    }

    @Test
    void sextaLigacaoFechaAMaisAntiga() {
        for (int i = 0; i < 6; i++) {
            canal.ligar(1L, 0);
        }

        assertThat(canal.ligacoes(1L)).isEqualTo(5);
        assertThat(criados.getFirst().fechado).isTrue();
        assertThat(criados.get(1).fechado).isFalse();
    }

    @Test
    void enviarChegaATodasAsLigacoesDoUtilizador() {
        canal.ligar(1L, 0);
        canal.ligar(1L, 0);
        canal.ligar(2L, 0);

        canal.enviar(1L, resposta());

        assertThat(criados.get(0).eventos).anyMatch(t -> t.contains("event:notificacao") && t.contains("CANDIDATURA_NOVA"));
        assertThat(criados.get(1).eventos).anyMatch(t -> t.contains("event:notificacao"));
        assertThat(criados.get(2).eventos).noneMatch(t -> t.contains("event:notificacao"));
    }

    @Test
    void ligacaoQuebradaSaiDaLista() {
        canal.ligar(1L, 0);
        canal.ligar(2L, 0);
        criados.getFirst().quebrado = true;

        canal.enviar(1L, resposta());

        assertThat(canal.ligacoes(1L)).isZero();
        assertThat(canal.ligacoes(2L)).isEqualTo(1);
    }

    @Test
    void pingChegaATodas() {
        canal.ligar(1L, 0);
        canal.ligar(2L, 0);

        canal.ping();

        assertThat(criados).allMatch(e -> e.eventos.stream().anyMatch(t -> t.contains("event:ping")));
    }

    @Test
    void sinalChegaSoAoUtilizadorComONomeDoEvento() {
        canal.ligar(1L, 0);
        canal.ligar(2L, 0);

        canal.sinal(1L, "estagio", java.util.Map.of("id", 9L));

        assertThat(criados.get(0).eventos.getLast()).contains("event:estagio").contains("\"id\":9");
        assertThat(criados.get(1).eventos).hasSize(1);
        canal.sinal(7L, "estagio", java.util.Map.of("id", 9L));
    }

    @Test
    void enviarSemLigacoesNaoFalha() {
        canal.enviar(7L, resposta());

        assertThat(canal.ligacoes(7L)).isZero();
    }
}
