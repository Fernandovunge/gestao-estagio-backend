package com.insutec.gestao_estagios.estagios.dto;

import java.util.List;

public record TarefaDetalheResponse(
        TarefaResponse tarefa,
        List<RegistoResponse> registos,
        List<HistoricoTarefaResponse> historico) {
}
