package com.insutec.gestao_estagios.estagios;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Prazos e regras do estágio (spec da Fase 4, §12). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.estagios")
public class EstagiosProperties {
    /** Dias depois da data em que ainda se pode registar esse dia. */
    private int prazoRegistoDias = 3;
    /** Dias para corrigir um registo devolvido. */
    private int prazoCorrecaoDias = 3;
    /** Dias em que o supervisor pode reabrir uma tarefa concluída pelo estudante. */
    private int prazoReabrirTarefaDias = 3;
    private int prazoEditarObservacaoHoras = 24;
    private int duracaoMaximaMeses = 12;
    /** Minutos de tolerância antes de ATRASO / SAIDA_ANTECIPADA (Fase 5). */
    private int toleranciaMinutos = 15;
}
