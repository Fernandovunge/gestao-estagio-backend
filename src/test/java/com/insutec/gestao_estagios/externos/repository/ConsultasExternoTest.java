package com.insutec.gestao_estagios.externos.repository;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.documentos.entity.EstadoDocumento;
import com.insutec.gestao_estagios.documentos.repository.DocumentoEstudanteRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Consultas do estágio externo na base de teste (cada teste desfaz o que insere). */
@SpringBootTest
@Transactional
class ConsultasExternoTest {

    private static final String BASE = "gestao_estagios_it_consultas_externo";

    /** Base própria: nunca a de desenvolvimento (ver TestesUsamBaseTemporariaTest). */
    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
        registo.add("app.bootstrap-admin.nome", () -> "");
        registo.add("app.bootstrap-admin.email", () -> "");
        registo.add("app.bootstrap-admin.senha", () -> "");
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private EntityManager em;
    @Autowired private PedidoEstagioExternoRepository pedidos;
    @Autowired private DocumentoEstudanteRepository documentos;

    private long id(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private long estudante(String n) {
        long u = id("insert into usuario (email, hash_senha, nome_completo, instituicao_id) values ('" + n
                + "@teste.ao', 'x', 'Estudante " + n + "', 1) returning id");
        em.createNativeQuery("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (" + u + ", '"
                + n + "', 1)").executeUpdate();
        return u;
    }

    private long ficheiro(long dono) {
        return id("insert into ficheiro (caminho_relativo, dono_usuario_id, hash_sha256, nome_original, tamanho_bytes, tipo_conteudo)"
                + " values ('t/" + dono + "-" + System.nanoTime() + ".pdf', " + dono + ", 'h', 'a.pdf', 1, 'application/pdf') returning id");
    }

    private long empresa() {
        return id("insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa)"
                + " values ('Externa', '" + (5000000000L + System.nanoTime() % 999999999L) + "', 'x@e.ao', 'EXTERNA', false) returning id");
    }

    private long estagioExterno(long estudante, String estado) {
        return id("insert into estagio (estudante_id, empresa_id, estado, externo, confirmado_em, criado_em, atualizado_em)"
                + " values (" + estudante + ", " + empresa() + ", '" + estado + "', true, now(), now(), now()) returning id");
    }

    private void pedidoAprovado(long estudante, Long estagio) {
        em.createNativeQuery("insert into pedido_estagio_externo (estudante_id, estado, empresa_nome, empresa_nif, empresa_contacto,"
                + " data_inicio, data_fim, modalidade, dias_trabalho, hora_entrada, hora_saida, comprovativo_ficheiro_id, estagio_id, criado_em)"
                + " values (" + estudante + ", 'APROVADO', 'Externa', '5417000999', 'x@e.ao', date '2027-02-01', date '2027-04-30',"
                + " 'REMOTO', 'MONDAY', time '09:00', time '17:00', " + ficheiro(estudante) + ", " + estagio + ", now())").executeUpdate();
    }

    @Test
    void estagioExternoConcluidoDeixaDeContarComoAtivo() {
        long ana = estudante("EXT-A1");
        pedidoAprovado(ana, estagioExterno(ana, "CONCLUIDO"));
        assertThat(pedidos.ativoDoEstudante(ana)).isFalse();
        assertThat(pedidos.ativosDoEstudante(ana)).isEmpty();

        long bruno = estudante("EXT-B1");
        pedidoAprovado(bruno, estagioExterno(bruno, "EM_CURSO"));
        assertThat(pedidos.ativoDoEstudante(bruno)).isTrue();
    }

    @Test
    void filaDosDocumentosPoeAFrenteQuemTemEstagioExternoAprovado() {
        long tipo = id("insert into tipo_documento (instituicao_id, nome, obrigatorio) values (1, 'Carta teste', false) returning id");
        long antigo = estudante("EXT-C1");
        long externo = estudante("EXT-D1");
        em.createNativeQuery("insert into documento_estudante (estudante_id, tipo_documento_id, ficheiro_id, estado, submetido_em) values ("
                + antigo + ", " + tipo + ", " + ficheiro(antigo) + ", 'PENDENTE', now() - interval '3 days')").executeUpdate();
        em.createNativeQuery("insert into documento_estudante (estudante_id, tipo_documento_id, ficheiro_id, estado, submetido_em) values ("
                + externo + ", " + tipo + ", " + ficheiro(externo) + ", 'PENDENTE', now())").executeUpdate();
        pedidoAprovado(externo, null);

        var fila = documentos.fila(EstadoDocumento.PENDENTE, 1L, tipo, PageRequest.of(0, 10)).getContent();
        assertThat(fila).extracting(d -> d.getEstudante().getId()).containsExactly(externo, antigo);
    }

    @Test
    void estagioNormalPrecisaDeVagaECandidatura() {
        long ana = estudante("EXT-E1");
        long empresa = empresa();
        long vaga = id("insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura)"
                + " values (" + empresa + ", 'Vaga', 'd', 'Informática', 'REMOTO', date '2027-01-01') returning id");
        long candidatura = id("insert into candidatura (estudante_id, vaga_id, estado) values (" + ana + ", " + vaga + ", 'CONFIRMADA') returning id");
        assertThatThrownBy(() -> {
            em.createNativeQuery("insert into estagio (estudante_id, empresa_id, candidatura_id, estado, externo, confirmado_em, criado_em, atualizado_em)"
                    + " values (" + ana + ", " + empresa + ", " + candidatura + ", 'EM_PREPARACAO', false, now(), now(), now())").executeUpdate();
            em.flush();
        }).hasMessageContaining("ck_estagio_origem");
    }
}
