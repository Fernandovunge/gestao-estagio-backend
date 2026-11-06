package com.insutec.gestao_estagios.vagas.dto;

import java.util.List;

/** Resposta 409: as alterações críticas pedem confirmação, porque há candidaturas ativas. */
public record AlteracoesCriticasResponse(String mensagem, List<String> camposCriticos, long candidatosAtivos) {
}
