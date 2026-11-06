package com.insutec.gestao_estagios.vagas.repository;

import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** O histórico das alterações das vagas, na base de teste (cada teste desfaz o que insere). */
@SpringBootTest
@Transactional
class ConsultasVagaAlteracaoTest {

    @Autowired private EntityManager em;
    @Autowired private VagaAlteracaoRepository alteracoes;

    private long id(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    long vaga() {
        long empresa = id("insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa) values ('Vagas SA', '"
                + (5200000000L + System.nanoTime() % 899999999L) + "', 'v@e.ao', 'APROVADA', true) returning id");
        return id("insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura, estado)"
                + " values (" + empresa + ", 'Vaga', 'd', 'Informática', 'REMOTO', date '2099-01-01', 'PUBLICADA') returning id");
    }

    @Test
    void historicoDoMaisRecenteParaOMaisAntigoComQuemAlterou() {
        long v = vaga();
        long u = id("insert into usuario (email, hash_senha, nome_completo) values ('alt@vagas.ao', 'x', 'Rita RH') returning id");
        em.createNativeQuery("insert into vaga_alteracao (vaga_id, alterado_por, alterado_em, campo, antes, depois) values ("
                + v + ", " + u + ", now() - interval '1 day', 'descricao', 'a', 'b'), ("
                + v + ", " + u + ", now(), 'modalidade', 'REMOTO', 'PRESENCIAL')").executeUpdate();
        em.flush();
        em.clear();

        var lista = alteracoes.findByVaga_IdOrderByAlteradoEmDescIdDesc(v);
        assertThat(lista).extracting(a -> a.getCampo()).containsExactly("modalidade", "descricao");
        assertThat(Hibernate.isInitialized(lista.get(0).getAlteradoPor())).isTrue();
        assertThat(lista.get(0).getAlteradoPor().getNomeCompleto()).isEqualTo("Rita RH");
    }
}
