package com.insutec.gestao_estagios.cartas;

import com.insutec.gestao_estagios.apoio.BaseTemporaria;
import com.insutec.gestao_estagios.avaliacao.controller.AvaliacaoController;
import com.insutec.gestao_estagios.avaliacao.service.ConsultaAvaliacaoService;
import com.insutec.gestao_estagios.cartas.controller.CoordenadorCursoEstudantesController;
import com.insutec.gestao_estagios.cartas.service.CoordenadorCursoService;
import com.insutec.gestao_estagios.documentos.controller.ValidacaoDocumentoController;
import com.insutec.gestao_estagios.estagios.service.ConsultaEstagioService;
import com.insutec.gestao_estagios.estagios.service.RegistoService;
import com.insutec.gestao_estagios.estagios.service.ResumoService;
import com.insutec.gestao_estagios.estudantes.controller.EstudanteController;
import com.insutec.gestao_estagios.estudantes.dto.EstudanteResponse;
import com.insutec.gestao_estagios.shared.exception.RecursoNaoEncontradoException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.bootstrap-admin.nome=", "app.bootstrap-admin.email=", "app.bootstrap-admin.senha="})
class CoordenadorCursoConsultaIntegracaoTest {

    private static final String BASE = "gestao_estagios_it_coordenador_consulta";

    @DynamicPropertySource
    static void baseTemporaria(DynamicPropertyRegistry registo) {
        String url = BaseTemporaria.criar(BASE);
        registo.add("spring.datasource.url", () -> url);
    }

    @AfterAll
    static void apagarBase() {
        BaseTemporaria.apagar(BASE);
    }

    @Autowired private CoordenadorCursoService coordenadores;
    @Autowired private CoordenadorCursoEstudantesController consulta;
    @Autowired private ConsultaEstagioService estagios;
    @Autowired private ResumoService resumo;
    @Autowired private RegistoService registos;
    @Autowired private ConsultaAvaliacaoService avaliacoes;
    @Autowired private AvaliacaoController avaliacaoController;
    @Autowired private EstudanteController estudanteController;
    @Autowired private ValidacaoDocumentoController validacao;
    @Autowired private JdbcTemplate jdbc;

    private DadosCartas d;
    private long civil, doCivil, deGestao, estagioDoCurso, estagioAlheio;

    private long estagio(long estudante) {
        long empresa = jdbc.queryForObject("""
                insert into empresa (nome, nif, email_contacto, estado_aprovacao, conta_ativa, criado_em, atualizado_em)
                values ('Kianda', ?, ?, 'EXTERNA', true, now(), now()) returning id""", Long.class, "5" + estudante, "k" + estudante + "@x.ao");
        long id = jdbc.queryForObject("""
                insert into estagio (estudante_id, empresa_id, orientador_id, estado, data_inicio, data_fim, externo, confirmado_em, criado_em, atualizado_em)
                values (?, ?, ?, 'EM_CURSO', '2026-11-02', '2027-02-28', true, now(), now(), now()) returning id""", Long.class, estudante, empresa, d.orientador);
        jdbc.update("insert into avaliacao (estagio_id, estado, criada_em) values (?, 'EM_CURSO', now())", id);
        return id;
    }

    @BeforeEach
    void preparar() {
        d = new DadosCartas(jdbc, coordenadores);
        civil = d.curso("Engenharia Civil");
        jdbc.update("insert into coordenador_curso_curso (coordenador_id, curso_id) values (?, ?)", d.coordenador, civil);
        doCivil = d.estudante(civil, "Bruno Civil");
        deGestao = d.estudante(d.curso("Gestão de Empresas"), "Gil Gestão");
        estagioDoCurso = estagio(d.estudante);
        estagioAlheio = estagio(deGestao);
        SecurityContextHolder.getContext().setAuthentication(d.coord);
    }

    @Test
    void listaSoDosSeusCursos() {
        assertThat(consulta.listar(null, PageRequest.of(0, 20), d.coord).getContent()).extracting(EstudanteResponse::id)
                .containsExactlyInAnyOrder(d.estudante, doCivil);
        assertThat(consulta.listar("bruno", PageRequest.of(0, 20), d.coord).getContent()).extracting(EstudanteResponse::id)
                .containsExactly(doCivil);
    }

    @Test
    void fichaEPerfilEDocumentosEEstagios() {
        assertThat(consulta.obter(d.estudante, d.coord).nomeCompleto()).isEqualTo("Ana Lemos");
        assertThat(consulta.perfil(d.estudante, d.coord)).isNotNull();
        assertThat(consulta.documentos(d.estudante, d.coord)).isNotNull();
        assertThat(consulta.estagios(d.estudante, d.coord)).extracting(e -> e.id()).containsExactly(estagioDoCurso);
        assertThat(consulta.cartas(d.estudante, d.coord)).isEmpty();
        assertThat(consulta.candidaturas(d.estudante, d.coord)).isEmpty();
    }

    @Test
    void estudanteDeOutroCurso404() {
        assertThatThrownBy(() -> consulta.obter(deGestao, d.coord)).isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessage("Estudante não encontrado.");
        assertThatThrownBy(() -> consulta.perfil(deGestao, d.coord)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> consulta.documentos(deGestao, d.coord)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void estagioDoSeuCurso() {
        assertThat(estagios.detalhe(estagioDoCurso, d.coord).id()).isEqualTo(estagioDoCurso);
        assertThat(resumo.resumo(estagioDoCurso, d.coord)).isNotNull();
        assertThat(registos.listar(estagioDoCurso, null, null, null, PageRequest.of(0, 10), d.coord)).isNotNull();
        assertThat(avaliacaoController.detalhe(estagioDoCurso, d.coord)).isNotNull();
    }

    @Test
    void estagioDeOutroCurso404() {
        assertThatThrownBy(() -> estagios.detalhe(estagioAlheio, d.coord)).isInstanceOf(RecursoNaoEncontradoException.class);
        assertThatThrownBy(() -> avaliacoes.detalhe(estagioAlheio, d.coord)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void desativadoDeixaDeVer() {
        jdbc.update("update usuario set conta_ativa = false where id = ?", d.coordenador);
        assertThatThrownBy(() -> estagios.detalhe(estagioDoCurso, d.coord)).isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void escritasRecusadas() {
        assertThatThrownBy(() -> estudanteController.atualizarEstudante(d.estudante, null)).isInstanceOf(AuthorizationDeniedException.class);
        assertThatThrownBy(() -> validacao.rejeitar(1L, null, d.coord)).isInstanceOf(AuthorizationDeniedException.class);
        assertThatThrownBy(() -> avaliacaoController.reabrir(estagioDoCurso, null, d.coord)).isInstanceOf(AuthorizationDeniedException.class);
        assertThatThrownBy(() -> avaliacaoController.fechar(estagioDoCurso, null, d.coord)).isInstanceOf(AuthorizationDeniedException.class);
    }
}
