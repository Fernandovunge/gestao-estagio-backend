package com.insutec.gestao_estagios.estudantes.dto;

import java.util.List;

public record CompletudeResponse(int percentagem, List<String> emFalta) {
}
