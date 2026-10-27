package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import java.util.List;

public record GrupoCompetencias(int total, List<String> possui, List<String> faltam) {
}
