package com.insutec.gestao_estagios.estagios.repository;

import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.junit.jupiter.api.AfterAll;
import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.avaliacao.entity.TipoRelatorio;
import com.insutec.gestao_estagios.avaliacao.repository.AvaliacaoRepository;
import com.insutec.gestao_estagios.avaliacao.repository.RelatorioEstagioRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** As consultas em lote do acompanhamento do orientador, na base de teste (cada teste desfaz o que insere). */
@SpringBootTest
@Transactional
class ConsultasAcompanhamentoTest {

    private static final String BASE = "gestao_estagios_it_consultas_acompanhamento";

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
    @Autowired private RegistoDiarioRepository registos;
    @Autowired private DiaEspecialRepository dias;
    @Autowired private AtividadeRepository atividades;
    @Autowired private AvaliacaoRepository avaliacoes;
    @Autowired private RelatorioEstagioRepository relatorios;
    @Autowired private PedidoInterrupcaoRepository pedidosRepo;
    @Autowired private com.insutec.gestao_estagios.avaliacao.repository.FichaEmpresaRepository fichas;

    private long id(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private long usuario(String n) {
        return id("insert into usuario (email, hash_senha, nome_completo, instituicao_id) values ('" + n
                + "@acomp.ao', 'x', 'Pessoa " + n + "', 1) returning id");
    }

    private long estudante(String n) {
        long u = usuario(n);
        em.createNativeQuery("insert into estudante (usuario_id, numero_estudante, instituicao_id) values (" + u + ", '" + n + "', 1)").executeUpdate();
        return u;
    }

    private long estagio(long estudante, long orientador, String inicio) {
        long empresa = id("insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa) values ('Externa', '"
                + (5100000000L + System.nanoTime() % 899999999L) + "', 'x@e.ao', 'EXTERNA', false) returning id");
        return id("insert into estagio (estudante_id, empresa_id, orientador_id, estado, externo, data_inicio, data_fim, confirmado_em, criado_em, atualizado_em)"
                + " values (" + estudante + ", " + empresa + ", " + orientador + ", 'EM_CURSO', true, date '" + inicio
                + "', date '2027-06-30', now(), now(), now()) returning id");
    }

    @Test
    void consultasEmLoteDoOrientador() {
        long ori = usuario("ACOMP-O1");
        em.createNativeQuery("insert into orientador (usuario_id) values (" + ori + ")").executeUpdate();
        long e1 = estagio(estudante("ACOMP-A1"), ori, "2027-02-01");
        long e2 = estagio(estudante("ACOMP-B1"), ori, "2027-01-04");
        em.createNativeQuery("insert into registo_diario (estagio_id, data, atividades, horas, estado, no_prazo, submetido_em) values ("
                + e1 + ", date '2027-02-02', 'Trabalho do dia.', 8, 'SUBMETIDO', true, now()), ("
                + e2 + ", date '2027-01-05', 'Trabalho do dia.', 8, 'VALIDADO', true, now())").executeUpdate();
        long av = id("insert into avaliacao (estagio_id, estado, criada_em) values (" + e2 + ", 'EM_CURSO', now()) returning id");
        long f = id("insert into ficheiro (caminho_relativo, dono_usuario_id, hash_sha256, nome_original, tamanho_bytes, tipo_conteudo)"
                + " values ('t/acomp.pdf', " + ori + ", 'h', 'r.pdf', 1, 'application/pdf') returning id");
        em.createNativeQuery("insert into relatorio_estagio (avaliacao_id, tipo, ficheiro_id, entregue_em, no_prazo) values ("
                + av + ", 'FINAL', " + f + ", now(), true)").executeUpdate();
        em.flush();
        em.clear();

        var lista = estagios.findByOrientador_IdOrderByDataInicio(ori);
        assertThat(lista).extracting(e -> e.getId()).containsExactly(e2, e1);
        // Sem uma consulta por estágio: o estudante, a conta, o curso e a empresa vêm na mesma consulta.
        assertThat(lista).allSatisfy(e -> {
            assertThat(Hibernate.isInitialized(e.getEstudante())).isTrue();
            assertThat(Hibernate.isInitialized(e.getEstudante().getUsuario())).isTrue();
            assertThat(Hibernate.isInitialized(e.getEmpresa())).isTrue();
        });
        assertThat(registos.findByEstagio_IdIn(List.of(e1, e2))).hasSize(2);
        assertThat(dias.findByEstagio_IdIn(List.of(e1, e2))).isEmpty();
        assertThat(atividades.findByEstagio_IdIn(List.of(e1, e2))).isEmpty();
        assertThat(avaliacoes.findByEstagio_IdIn(List.of(e1, e2))).hasSize(1);
        assertThat(relatorios.findByAvaliacao_IdInAndTipo(List.of(av), TipoRelatorio.FINAL)).hasSize(1);
    }

    @Test
    void consultasDoSupervisor() {
        long ori = usuario("ACOMP-O2");
        em.createNativeQuery("insert into orientador (usuario_id) values (" + ori + ")").executeUpdate();
        long e1 = estagio(estudante("ACOMP-C1"), ori, "2027-02-01");
        long empresa = id("select empresa_id from estagio where id = " + e1);
        long sup = usuario("ACOMP-S1");
        em.createNativeQuery("insert into supervisor (usuario_id, empresa_id) values (" + sup + ", " + empresa + ")").executeUpdate();
        em.createNativeQuery("update estagio set supervisor_id = " + sup + " where id = " + e1).executeUpdate();
        long av = id("insert into avaliacao (estagio_id, estado, criada_em) values (" + e1 + ", 'EM_CURSO', now()) returning id");
        em.createNativeQuery("insert into ficha_empresa (avaliacao_id, atualizada_em) values (" + av + ", now())").executeUpdate();
        em.createNativeQuery("insert into registo_diario (estagio_id, data, atividades, horas, estado, no_prazo, submetido_em) values ("
                + e1 + ", date '2027-02-02', 'Trabalho do dia.', 8, 'SUBMETIDO', true, now()), ("
                + e1 + ", date '2027-02-03', 'Trabalho do dia.', 8, 'VALIDADO', true, now())").executeUpdate();
        em.flush();
        em.clear();

        var lista = estagios.findBySupervisor_IdOrderByDataInicio(sup);
        assertThat(lista).extracting(e -> e.getId()).containsExactly(e1);
        assertThat(Hibernate.isInitialized(lista.get(0).getEstudante().getUsuario())).isTrue();
        assertThat(Hibernate.isInitialized(lista.get(0).getEmpresa())).isTrue();
        assertThat(fichas.findByAvaliacao_IdIn(List.of(av))).hasSize(1);
        var fila = registos.findByEstadoAndEstagio_Supervisor_IdOrderByDataAscIdAsc(
                com.insutec.gestao_estagios.estagios.entity.EstadoRegisto.SUBMETIDO, sup);
        assertThat(fila).extracting(r -> r.getData()).containsExactly(java.time.LocalDate.of(2027, 2, 2));
        assertThat(registos.findByEstadoAndEstagio_Supervisor_IdOrderByDataAscIdAsc(
                com.insutec.gestao_estagios.estagios.entity.EstadoRegisto.SUBMETIDO, ori)).isEmpty();
        // O estágio é externo: o orientador também o vê na sua fila.
        assertThat(registos.findByEstadoAndEstagio_ExternoTrueAndEstagio_Orientador_IdOrderByDataAscIdAsc(
                com.insutec.gestao_estagios.estagios.entity.EstadoRegisto.SUBMETIDO, ori)).hasSize(1);
    }

    @Test
    void consultasDaEmpresa() {
        long ori = usuario("ACOMP-O3");
        em.createNativeQuery("insert into orientador (usuario_id) values (" + ori + ")").executeUpdate();
        long externo = estagio(estudante("ACOMP-E1"), ori, "2027-02-01");
        long empresa = id("select empresa_id from estagio where id = " + externo);
        long bruno = estudante("ACOMP-E2");
        long vaga = id("insert into vaga (empresa_id, titulo, descricao, area_formacao, modalidade, data_limite_candidatura)"
                + " values (" + empresa + ", 'Vaga', 'd', 'Informática', 'REMOTO', date '2027-01-01') returning id");
        long candidatura = id("insert into candidatura (estudante_id, vaga_id, estado) values (" + bruno + ", " + vaga + ", 'CONFIRMADA') returning id");
        long normal = id("insert into estagio (estudante_id, empresa_id, vaga_id, candidatura_id, estado, externo, data_inicio, data_fim, confirmado_em, criado_em, atualizado_em)"
                + " values (" + bruno + ", " + empresa + ", " + vaga + ", " + candidatura + ", 'EM_CURSO', false, date '2027-02-01', date '2027-06-30', now(), now(), now()) returning id");
        long pedidoPor = usuario("ACOMP-E-RH");
        em.createNativeQuery("insert into pedido_interrupcao (estagio_id, pedido_por_id, origem, motivo, estado, criado_em) values ("
                + normal + ", " + pedidoPor + ", 'EMPRESA', 'Motivo do pedido.', 'ABERTO', now())").executeUpdate();
        em.flush();
        em.clear();

        assertThat(estagios.findByEmpresa_IdAndExternoFalseOrderByDataInicio(empresa)).extracting(e -> e.getId()).containsExactly(normal);
        assertThat(pedidosRepo.findByEstagio_IdInAndEstado(List.of(normal, externo),
                com.insutec.gestao_estagios.estagios.entity.EstadoPedido.ABERTO)).hasSize(1);
    }
}
