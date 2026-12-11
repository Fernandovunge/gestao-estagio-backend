package com.insutec.gestao_estagios.estagios.dto;

import java.time.Instant;
import java.time.LocalDate;

/** Tarefa do plano marcada como feita, com o dia (Luanda) em que foi marcada — mostrada no diário. */
public record TarefaFeitaResponse(LocalDate data, Long atividadeId, String atividadeCodigo, String atividadeTitulo,
                                  Long tarefaId, String titulo, Instant feitaEm) {
}
