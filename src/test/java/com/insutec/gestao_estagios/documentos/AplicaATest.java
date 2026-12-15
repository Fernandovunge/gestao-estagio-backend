package com.insutec.gestao_estagios.documentos;

import com.insutec.gestao_estagios.documentos.entity.AplicaA;
import org.junit.jupiter.api.Test;

import static com.insutec.gestao_estagios.documentos.service.FaseEstudante.Fase.*;
import com.insutec.gestao_estagios.documentos.service.FaseEstudante;
import static org.assertj.core.api.Assertions.assertThat;

/** A tabela da spec: a quem se aplica cada opção, por fase do estudante. */
class AplicaATest {

    @Test
    void todosAplicaSempre() {
        for (var f : FaseEstudante.Fase.values()) {
            assertThat(AplicaA.TODOS.aplica(f)).isTrue();
        }
    }

    @Test
    void ateAoInicioSoSemEstagioOuEmPreparacao() {
        assertThat(AplicaA.ATE_INICIO.aplica(SEM_ESTAGIO)).isTrue();
        assertThat(AplicaA.ATE_INICIO.aplica(PREPARACAO)).isTrue();
        assertThat(AplicaA.ATE_INICIO.aplica(CURSO)).isFalse();
        assertThat(AplicaA.ATE_INICIO.aplica(CONCLUIDO)).isFalse();
    }

    @Test
    void semEstagioSoSemEstagio() {
        assertThat(AplicaA.SEM_ESTAGIO.aplica(SEM_ESTAGIO)).isTrue();
        assertThat(AplicaA.SEM_ESTAGIO.aplica(PREPARACAO)).isFalse();
        assertThat(AplicaA.SEM_ESTAGIO.aplica(CURSO)).isFalse();
        assertThat(AplicaA.SEM_ESTAGIO.aplica(CONCLUIDO)).isFalse();
    }

    @Test
    void alcanceCresceDeSemEstagioParaTodos() {
        assertThat(AplicaA.SEM_ESTAGIO.alcance()).isLessThan(AplicaA.ATE_INICIO.alcance());
        assertThat(AplicaA.ATE_INICIO.alcance()).isLessThan(AplicaA.TODOS.alcance());
    }
}
