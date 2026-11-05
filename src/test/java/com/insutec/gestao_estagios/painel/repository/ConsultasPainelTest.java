package com.insutec.gestao_estagios.painel.repository;

import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** Corre cada consulta na base real: apanha erros de JPQL e de tipos de parâmetros (datas nulas no PostgreSQL). */
@SpringBootTest
@Transactional
class ConsultasPainelTest {

    @Autowired private ConsultasPainel consultas;

    @Test
    void todasAsConsultasCorremComESemPeriodo() {
        Instant de = Instant.parse("2026-09-14T23:00:00Z");
        Instant ate = Instant.parse("2027-07-31T23:00:00Z");
        assertThatCode(() -> {
            assertThat(consultas.cursosAtivos(1L)).isNotNull();
            assertThat(consultas.empresas()).isNotNegative();
            assertThat(consultas.empresasAprovadas()).isNotNegative();
            assertThat(consultas.candidaturasPorEstado(1L, null, null)).isNotNull();
            assertThat(consultas.candidaturasPorEstado(1L, de, ate)).isNotNull();
            assertThat(consultas.candidaturasPorCurso(1L, null, null)).isNotNull();
            assertThat(consultas.candidaturasPorCurso(1L, de, ate)).isNotNull();
            assertThat(consultas.documentosPorEstado(1L, EstadoDocumento.PENDENTE)).isNotNegative();
            assertThat(consultas.estagiosSemOrientador(1L)).isNotNegative();
            assertThat(consultas.pedidosInterrupcao(1L)).isNotNegative();
            assertThat(consultas.estudantesAtivosPorCurso(1L)).isNotNull();
            assertThat(consultas.aptosPorCurso(1L)).isNotNull();
            assertThat(consultas.estagiosPorCurso(1L, null, null)).isNotNull();
            assertThat(consultas.estagiosPorCurso(1L, de, ate)).isNotNull();
        }).doesNotThrowAnyException();
    }

    @Autowired private jakarta.persistence.EntityManager em;

    @Test
    void empresasExternasNaoContam() {
        long antes = consultas.empresas();
        em.createNativeQuery("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa)
                values ('Externa Lda', '999000111', 'x@externa.ao', 'EXTERNA', false)""").executeUpdate();
        assertThat(consultas.empresas()).isEqualTo(antes);
    }
}
