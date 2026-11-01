package com.insutec.gestao_estagios.estagios.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Local do estágio: ponto e raio em metros (spec da Fase 5, §1). */
@Embeddable
public record LocalEstagio(
        @Column(name = "local_latitude") Double latitude,
        @Column(name = "local_longitude") Double longitude,
        @Column(name = "local_raio_metros") Integer raioMetros) {
}
