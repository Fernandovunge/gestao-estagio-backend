package com.insutec.gestao_estagios.ia.compatibilidade.dto;

import java.util.List;

public record DetalheCompetencias(GrupoCompetencias obrigatorias, GrupoCompetencias desejaveis,
                                  List<AbaixoDoNivel> abaixoDoNivel) {
}
