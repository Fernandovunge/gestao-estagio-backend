package com.insutec.gestao_estagios.estagios.repository;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.estagios.entity.EstadoPedido;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Os filtros da coordenação na pesquisa de estágios, na base de teste (cada teste desfaz o que insere). */
@SpringBootTest
@Transactional
class ConsultasCoordenacaoTest {

    private static final String BASE = "gestao_estagios_it_consultas_coordenacao";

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
    @Autowired private EstagioRepository estagios;
    @Autowired private PedidoInterrupcaoRepository pedidos;

    private static final LocalDate HOJE = LocalDate.of(2027, 2, 3);

    private long id(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private long usuario(String n, String nome) {
        return id("insert into usuario (email, hash_senha, nome_completo, instituicao_id) values ('" + n
                + "@coordc.ao', 'x', '" + nome + "', 1) returning id");
    }

    private long estudante(String numero, String nome, Long cursoId) {
        long u = usuario(numero, nome);
        em.createNativeQuery("insert into estudante (usuario_id, numero_estudante, instituicao_id, curso_id) values (" + u + ", '"
                + numero + "', 1, " + cursoId + ")").executeUpdate();
        return u;
    }

    private long orientador(String n) {
        long u = usuario(n, "Prof. " + n);
        em.createNativeQuery("insert into orientador (usuario_id) values (" + u + ")").executeUpdate();
        return u;
    }

    private long estagio(long estudante, Long orientador, String estado) {
        long empresa = id("insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa) values ('Empresa', '"
                + (5200000000L + System.nanoTime() % 899999999L) + "', 'x@e.ao', 'EXTERNA', false) returning id");
        return id("insert into estagio (estudante_id, empresa_id, orientador_id, estado, externo, data_inicio, data_fim, confirmado_em, criado_em, atualizado_em)"
                + " values (" + estudante + ", " + empresa + ", " + orientador + ", '" + estado + "', true, date '2027-01-04',"
                + " date '2027-06-30', now(), now(), now()) returning id");
    }

    private java.util.List<Long> pesquisar(Long orientadorId, boolean semOrientador, boolean interrupcao, String termo, Long cursoId) {
        return estagios.pesquisar(null, null, null, orientadorId, 1L, null, false, HOJE, semOrientador, interrupcao, termo, cursoId,
                null, false, java.time.Instant.EPOCH, java.time.Instant.parse("9999-01-01T00:00:00Z"), false, null, false, false, PageRequest.of(0, 50)).map(e -> e.getId()).getContent();
    }

    @Test
    void filtrosDaCoordenacao() {
        java.util.List<?> cursos = em.createNativeQuery("select id from curso where instituicao_id = 1 order by id limit 1").getResultList();
        Long curso = cursos.isEmpty() ? null : ((Number) cursos.get(0)).longValue();
        long ori = orientador("COORDC-O1");
        long semPrep = estagio(estudante("COORDC01", "Ana Silva", curso), null, "EM_PREPARACAO");
        long semCurso = estagio(estudante("COORDC02", "Bruno Costa", null), null, "EM_CURSO");
        long semFim = estagio(estudante("COORDC03", "Carla Mendes", null), null, "INTERROMPIDO");
        long comOri = estagio(estudante("COORDC04", "Dário Neto", null), ori, "EM_CURSO");
        long pedidoPor = usuario("COORDC-EMP", "Empresa");
        em.createNativeQuery("insert into pedido_interrupcao (estagio_id, pedido_por_id, origem, motivo, estado, criado_em) values ("
                + comOri + ", " + pedidoPor + ", 'EMPRESA', 'Motivo do pedido.', 'ABERTO', now())").executeUpdate();
        em.flush();
        em.clear();

        assertThat(pesquisar(null, true, false, null, null)).contains(semPrep, semCurso).doesNotContain(semFim, comOri);
        assertThat(pesquisar(null, false, true, null, null)).containsExactly(comOri);
        assertThat(pesquisar(null, false, false, "%ana s%", null)).containsExactly(semPrep);
        assertThat(pesquisar(null, false, false, "%coordc02%", null)).containsExactly(semCurso);
        assertThat(pesquisar(ori, false, false, null, null)).containsExactly(comOri);
        if (curso != null) {
            assertThat(pesquisar(null, false, false, "%coordc%", curso)).containsExactly(semPrep);
        }
    }

    @Test
    void cargaDosOrientadoresEFilaDosPedidos() {
        long ori = orientador("COORDC-O2");
        estagio(estudante("COORDC11", "Eva Pinto", null), ori, "EM_CURSO");
        estagio(estudante("COORDC12", "Filipe Sa", null), ori, "EM_PREPARACAO");
        estagio(estudante("COORDC13", "Gil Mota", null), ori, "CONCLUIDO");
        long interrompido = estagio(estudante("COORDC14", "Helena Ramos", null), ori, "INTERROMPIDO");
        long pedidoPor = usuario("COORDC-EMP2", "Empresa");
        em.createNativeQuery("insert into pedido_interrupcao (estagio_id, pedido_por_id, origem, motivo, estado, criado_em) values ("
                + interrompido + ", " + pedidoPor + ", 'EMPRESA', 'Motivo do pedido.', 'ABERTO', now())").executeUpdate();
        em.flush();
        em.clear();

        var carga = estagios.contarAtivosPorOrientador(java.util.List.of(ori));
        assertThat(carga).hasSize(1);
        assertThat(((Number) carga.get(0)[1]).longValue()).isEqualTo(2L);
        assertThat(pedidos.findByEstagio_Estudante_Instituicao_IdAndEstadoOrderByCriadoEm(1L,
                EstadoPedido.ABERTO))
                .extracting(p -> p.getEstagio().getId()).contains(interrompido);
        assertThat(pedidos.findByEstagio_Estudante_Instituicao_IdAndEstadoOrderByCriadoEm(999L,
                EstadoPedido.ABERTO)).isEmpty();
    }
}
